//! Media creation surface the vendored client does not expose: voice
//! transcription, Premium message effects, sticker-set creation from an
//! uploaded photo, recorded voice / video notes, and real upload progress.
//!
//! Everything here is built from the public TL types of the vendored layer
//! plus the vendored client's public access, staging, and send-result
//! helpers, the same way `contacts` and `bot_menu` do. Upload progress is
//! reported after each acknowledged `upload.saveFilePart` /
//! `upload.saveBigFilePart` batch, so a percentage always reflects parts the
//! server has accepted, never an estimate.

use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};

use mono_proto::latest::api::{
    AvailableEffect, Document, DocumentAttribute, DocumentAttributeFilenameConstructor,
    DocumentAttributeStickerConstructor, DocumentAttributeVideoConstructor, InputDocument,
    InputDocumentConstructor, InputFile, InputMedia, InputMediaDocumentConstructor,
    InputMediaPhotoConstructor, InputMediaUploadedDocumentConstructor, InputPhoto,
    InputMediaWebPageConstructor, InputPhotoConstructor, InputSingleMedia,
    InputSingleMediaConstructor,
    InputPeer, InputPeerSelfConstructor, InputStickerSet, InputStickerSetIdConstructor,
    InputStickerSetItem, InputStickerSetItemConstructor, InputStickerSetShortNameConstructor,
    InputUser, InputUserSelfConstructor, MessageMedia, MessagesAvailableEffects,
    MessagesGetAvailableEffectsRequest, MessagesGetStickerSetRequest, MessagesSendMediaRequest,
    MessagesSendMessageRequest, MessagesSendMultiMediaRequest, Photo,
    MessagesStickerSet, MessagesTranscribeAudioRequest, MessagesTranscribedAudio,
    MessagesUploadMediaRequest, StickerSet, StickersAddStickerToSetRequest,
    StickersCreateStickerSetRequest, True, TrueConstructor, Updates, Vector, VectorConstructor,
};
use mono_proto_client::access::{
    ensure_ready, with_client_mut, with_client_transport, with_interactive_client_mut,
};
use mono_proto_client::bind_temp::ensure_main_temp;
use mono_proto_client::client::Client;
use mono_proto_client::lanes::{
    lock_request_lane, lock_upload_lane_checked, schedule_file_cleanup,
};
use mono_proto_client::media_download::with_peer_refresh;
use mono_proto_client::persist::{
    expired_session_lease, persist_updates_data, session_lease_valid,
};
use mono_proto_client::registry::get_client;
use mono_proto_client::session::{
    call_with_migrate, expire_temporary_lane, mark_lane_session_dead, sync_upload_snapshot,
    temporary_key_retry_error,
};
use mono_proto_client::state::ClientState;
use mono_proto_media::download::{check_transfer_flood, note_transfer_flood, TransferClass};
use mono_proto_messages::messages::mapping::{
    input_reply_to_thread, outgoing_random_id, send_message_request,
};
use mono_proto_messages::messages::read::{set_chat_activity, ChatActivity};
use mono_proto_messages::messages_send_result::{album_send_results, implicit_ack, send_result};
use mono_proto_messages::upload_rpc::{
    open_staging_with_rtt, save_streaming_with_progress, send_album_with_options,
    staged_input_file, validate_album, UploadProgress, UploadStaging, MAX_PARTS_IN_FLIGHT,
};
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_runtime::scheduler;
use mono_proto_session::Snapshot;
use mono_proto_types::message_entities::input_entities_from_json;
use mono_proto_types::peers::{input_peer_from_cached, require_usable_peer, vector_boxed_items};

use crate::{MessageDto, MtprotoError, UploadItemDto};

#[derive(uniffi::Record)]
pub struct TranscriptionDto {
    pub text: String,
    pub pending: bool,
    pub trial_remains: Option<i32>,
}

#[derive(uniffi::Record)]
pub struct MessageEffectDto {
    pub id: i64,
    pub emoticon: String,
    pub premium_required: bool,
    pub effect_sticker_id: i64,
}

#[derive(uniffi::Record)]
pub struct CreatedStickerSetDto {
    pub id: i64,
    pub access_hash: i64,
    pub title: String,
    pub short_name: String,
    pub count: i32,
    pub emojis: bool,
}

#[uniffi::export(callback_interface)]
pub trait UploadProgressListener: Send + Sync {
    fn on_upload_progress(
        &self,
        random_id: i64,
        uploaded_parts: i32,
        total_parts: i32,
        item_index: i32,
        item_count: i32,
    );
}

fn progress_listeners() -> &'static Mutex<HashMap<u64, Arc<dyn UploadProgressListener>>> {
    static LISTENERS: OnceLock<Mutex<HashMap<u64, Arc<dyn UploadProgressListener>>>> =
        OnceLock::new();
    LISTENERS.get_or_init(|| Mutex::new(HashMap::new()))
}

/// Register the upload-progress listener for one account handle only, so a
/// second account can never replace or receive another account's percent.
#[uniffi::export]
pub fn set_upload_progress_listener(
    handle: u64,
    listener: Option<Box<dyn UploadProgressListener>>,
) {
    let mut listeners = progress_listeners()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    match listener {
        Some(listener) => {
            listeners.insert(handle, Arc::from(listener));
        }
        None => {
            listeners.remove(&handle);
        }
    }
}

fn report_progress(
    handle: u64,
    random_id: i64,
    uploaded: i32,
    total: i32,
    index: i32,
    count: i32,
) {
    let listener = progress_listeners()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
        .get(&handle)
        .cloned();
    if let Some(listener) = listener {
        listener.on_upload_progress(random_id, uploaded, total, index, count);
    }
}

/// Account generation + home session captured before staging. An upload
/// must never stage or send under a newer generation than the one captured:
/// `session_lease_valid` also rejects a dead session.
#[derive(Clone, Copy)]
struct UploadOwner {
    generation: i64,
    session_id: i64,
}

fn capture_upload_owner(
    client: &Client,
    require_admission: bool,
) -> Result<(UploadOwner, i32), MtprotoError> {
    let data = client.data.lock();
    if data.user_id.is_none() || !session_lease_valid(&data, data.home_session_id) {
        return Err(expired_session_lease());
    }
    if require_admission && !data.journal.admission_open() {
        return Err(MtprotoError::Message(
            "outgoing receipt journal requires acknowledgment".into(),
        ));
    }
    Ok((
        UploadOwner {
            generation: data.journal.account_generation,
            session_id: data.home_session_id,
        },
        data.api_id,
    ))
}

fn check_upload_owner(client: &Client, owner: UploadOwner) -> Result<(), MtprotoError> {
    let data = client.data.lock();
    if data.journal.account_generation != owner.generation
        || !session_lease_valid(&data, owner.session_id)
    {
        return Err(expired_session_lease());
    }
    Ok(())
}

/// Owner check against the live send state as well: generation, dead
/// session, and (for message sends) journal admission.
fn check_send_owner(
    client: &Client,
    state: &ClientState,
    owner: UploadOwner,
    require_admission: bool,
) -> Result<(), MtprotoError> {
    check_upload_owner(client, owner)?;
    if state.journal.account_generation != owner.generation
        || state.session_dead
        || (require_admission && !state.journal.admission_open())
    {
        return Err(MtprotoError::Message(
            "outgoing upload ownership changed".into(),
        ));
    }
    Ok(())
}

fn true_flag() -> Option<Box<True>> {
    Some(Box::new(True::True(TrueConstructor {})))
}

/// `messages.transcribeAudio`: server-side transcription of a voice message.
/// `pending` means the server is still working; callers poll this same method.
#[uniffi::export]
pub fn transcribe_audio(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<TranscriptionDto, MtprotoError> {
    if message_id <= 0 {
        return Err(MtprotoError::Message("message id required".into()));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let cached = require_usable_peer(&state.peers, chat_id)?.clone();
        let response: MessagesTranscribedAudio = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesTranscribeAudioRequest {
                    peer: Box::new(input_peer_from_cached(&cached)),
                    msg_id: message_id,
                },
            )
        })?;
        let MessagesTranscribedAudio::MessagesTranscribedAudio(value) = response;
        Ok(TranscriptionDto {
            text: value.text,
            pending: value.pending.is_some(),
            trial_remains: value.trial_remains_num,
        })
    })
}

/// `messages.getAvailableEffects` with hash 0, so the full list always returns.
#[uniffi::export]
pub fn get_available_effects(handle: u64) -> Result<Vec<MessageEffectDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesAvailableEffects = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetAvailableEffectsRequest { hash: 0 },
            )
        })?;
        match response {
            MessagesAvailableEffects::MessagesAvailableEffects(value) => Ok(
                vector_boxed_items(&value.effects)
                    .filter_map(|effect| match effect {
                        AvailableEffect::AvailableEffect(effect) => Some(MessageEffectDto {
                            id: effect.id,
                            emoticon: effect.emoticon.clone(),
                            premium_required: effect.premium_required.is_some(),
                            effect_sticker_id: effect.effect_sticker_id,
                        }),
                    })
                    .collect(),
            ),
            MessagesAvailableEffects::MessagesAvailableEffectsNotModified(_) => Err(
                MtprotoError::Message("available effects not modified for hash 0".into()),
            ),
        }
    })
}

/// `messages.sendMessage` with the Premium `effect` field set. Mirrors the
/// vendored plain text send (no journal staging, same as `send_text_message`).
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_text_with_effect(
    handle: u64,
    chat_id: i64,
    text: String,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
    random_id: i64,
    effect_id: i64,
    webpage_url: Option<String>,
) -> Result<MessageDto, MtprotoError> {
    if text.trim().is_empty() || effect_id == 0 {
        return Err(MtprotoError::Message("effect send requires text and effect".into()));
    }
    with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        let outgoing_id = outgoing_random_id(random_id);
        let result = call_with_migrate(state, |state| {
            let cached = require_usable_peer(&state.peers, chat_id)?.clone();
            let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
            let (entities_flag, entities) =
                input_entities_from_json(entities_json.as_deref(), &state.peers)?;
            let peer = Box::new(input_peer_from_cached(&cached));
            let updates: Updates = if let Some(url) = webpage_url
                .as_deref()
                .map(str::trim)
                .filter(|url| !url.is_empty())
            {
                // Same webpage-preview route as the vendored plain text send,
                // with the Premium effect field set on sendMedia.
                invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesSendMediaRequest {
                        flags: reply_flag
                            | entities_flag
                            | MessagesSendMediaRequest::EFFECT_FLAG,
                        silent: None,
                        background: None,
                        clear_draft: None,
                        noforwards: None,
                        update_stickersets_order: None,
                        invert_media: None,
                        allow_paid_floodskip: None,
                        peer,
                        reply_to,
                        media: Box::new(InputMedia::InputMediaWebPage(
                            InputMediaWebPageConstructor {
                                flags: InputMediaWebPageConstructor::OPTIONAL_FLAG,
                                force_large_media: None,
                                force_small_media: None,
                                optional: true_flag(),
                                url: url.to_string(),
                            },
                        )),
                        message: text.clone(),
                        random_id: outgoing_id,
                        reply_markup: None,
                        entities,
                        schedule_date: None,
                        schedule_repeat_period: None,
                        send_as: None,
                        quick_reply_shortcut: None,
                        effect: Some(effect_id),
                        allow_paid_stars: None,
                        suggested_post: None,
                    },
                )?
            } else {
                let mut request = send_message_request(
                    reply_flag | entities_flag | MessagesSendMessageRequest::EFFECT_FLAG,
                    peer,
                    reply_to,
                    text.clone(),
                    outgoing_id,
                    entities,
                );
                request.effect = Some(effect_id);
                invoke_api(&mut state.snapshot, state.api_id, request)?
            };
            let mapped = send_result(
                updates.clone(),
                chat_id,
                &text,
                outgoing_id,
                &state.peers,
                &mut state.media,
            );
            if let Ok(ref result) = mapped
                && let Some(ack) = implicit_ack(&updates, result, outgoing_id)
            {
                mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &ack)?;
            }
            mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &updates)?;
            mapped
        })?;
        match result {
            crate::OutgoingMessageResult::Sent { message } => Ok(message),
            crate::OutgoingMessageResult::Scheduled { .. } => Err(MtprotoError::Message(
                "unexpected scheduled result for effect send".into(),
            )),
        }
    })
}

fn uploaded_media(
    item: &UploadItemDto,
    file: InputFile,
    waveform: Option<&[u8]>,
) -> Result<InputMedia, MtprotoError> {
    let file_name = if item.file_name.trim().is_empty() {
        std::path::Path::new(&item.path)
            .file_name()
            .and_then(|name| name.to_str())
            .unwrap_or("file")
            .to_string()
    } else {
        item.file_name.clone()
    };
    let filename_attribute = Box::new(DocumentAttribute::DocumentAttributeFilename(
        DocumentAttributeFilenameConstructor { file_name },
    ));
    let document = |mime_type: String,
                    attributes: Vec<Box<DocumentAttribute>>,
                    force_file: bool|
     -> InputMedia {
        InputMedia::InputMediaUploadedDocument(InputMediaUploadedDocumentConstructor {
            flags: if force_file {
                InputMediaUploadedDocumentConstructor::FORCE_FILE_FLAG
            } else {
                0
            },
            nosound_video: None,
            force_file: if force_file { true_flag() } else { None },
            spoiler: None,
            file: Box::new(file.clone()),
            thumb: None,
            mime_type,
            attributes: Box::new(Vector::Vector(VectorConstructor {
                field_0: attributes.len() as u32,
                field_1: attributes,
            })),
            stickers: None,
            video_cover: None,
            video_timestamp: None,
            ttl_seconds: None,
        })
    };
    let mime = |fallback: &str| {
        if item.mime_type.trim().is_empty() {
            fallback.to_string()
        } else {
            item.mime_type.clone()
        }
    };
    match item.kind.as_str() {
        "photo" => Ok(InputMedia::InputMediaUploadedPhoto(
            mono_proto::latest::api::InputMediaUploadedPhotoConstructor {
                flags: 0,
                spoiler: None,
                live_photo: None,
                file: Box::new(file),
                stickers: None,
                ttl_seconds: None,
                video: None,
            },
        )),
        "video" | "video_note" => {
            let round = item.kind == "video_note";
            let mut flags = DocumentAttributeVideoConstructor::SUPPORTS_STREAMING_FLAG;
            if round {
                flags |= DocumentAttributeVideoConstructor::ROUND_MESSAGE_FLAG;
            }
            Ok(document(
                mime("video/mp4"),
                vec![
                    filename_attribute,
                    Box::new(DocumentAttribute::DocumentAttributeVideo(
                        DocumentAttributeVideoConstructor {
                            flags,
                            round_message: if round { true_flag() } else { None },
                            supports_streaming: true_flag(),
                            nosound: None,
                            duration: f64::from(item.duration.max(0)),
                            w: item.width.max(0),
                            h: item.height.max(0),
                            preload_prefix_size: None,
                            video_start_ts: None,
                            video_codec: None,
                        },
                    )),
                ],
                false,
            ))
        }
        "voice" => Ok(document(
            mime("audio/ogg"),
            vec![
                filename_attribute,
                Box::new(DocumentAttribute::DocumentAttributeAudio(
                    mono_proto::latest::api::DocumentAttributeAudioConstructor {
                        flags: mono_proto::latest::api::DocumentAttributeAudioConstructor::VOICE_FLAG
                            | if waveform.is_some_and(|bytes| !bytes.is_empty()) {
                                mono_proto::latest::api::DocumentAttributeAudioConstructor::WAVEFORM_FLAG
                            } else {
                                0
                            },
                        voice: true_flag(),
                        duration: item.duration.max(0),
                        title: None,
                        performer: None,
                        waveform: waveform
                            .filter(|bytes| !bytes.is_empty())
                            .map(|bytes| bytes.to_vec()),
                    },
                )),
            ],
            false,
        )),
        "document" => Ok(document(
            mime("application/octet-stream"),
            vec![filename_attribute],
            true,
        )),
        other => Err(MtprotoError::Message(format!(
            "unsupported upload kind {other}"
        ))),
    }
}

/// Send one media item or an album (2..=10 photo/video/document items),
/// reporting real per-part upload progress through
/// [`set_upload_progress_listener`]. Single items and albums may carry a
/// Premium `effect_id` (`messages.sendMedia` / `messages.sendMultiMedia`).
/// Kinds: `photo`, `video`, `document`, `voice`, `video_note` (round video).
#[uniffi::export]
pub fn send_media_items(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    effect_id: Option<i64>,
    waveform: Option<Vec<u8>>,
) -> Result<Vec<MessageDto>, MtprotoError> {
    send_media_items_inner(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
        effect_id,
        waveform,
        &crate::SendOptions::default(),
        false,
        None,
    )?
    .into_iter()
    .map(|result| match result {
        crate::OutgoingMessageResult::Sent { message } => Ok(message),
        crate::OutgoingMessageResult::Scheduled { .. } => Err(MtprotoError::Message(
            "unexpected scheduled result for media send".into(),
        )),
    })
    .collect()
}

/// Same real-progress media/album send with silent/schedule options, for the
/// queued outgoing-media path. Returns scheduled results instead of failing.
#[uniffi::export]
pub fn send_media_items_with_options(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    effect_id: Option<i64>,
    options: crate::SendOptions,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    send_media_items_inner(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
        effect_id,
        None,
        &options,
        true,
        None,
    )
}

/// Same queued media/album send with a per-message `send_as` peer from
/// `channels.getSendAs` (`messages.sendMedia`/`sendMultiMedia`).
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_media_items_send_as(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    options: crate::SendOptions,
    send_as_id: i64,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    send_media_items_inner(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
        None,
        None,
        &options,
        true,
        Some(send_as_id),
    )
}

fn send_media_items_inner(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    effect_id: Option<i64>,
    waveform: Option<Vec<u8>>,
    options: &crate::SendOptions,
    options_route: bool,
    send_as_id: Option<i64>,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    // Front validation mirrors the vendored routes this replaces, before any
    // part is staged: the options route requires persisted nonzero random
    // ids and photo/video/document kinds; albums pass validate_album.
    if items.is_empty() || items.len() > 10 {
        return Err(MtprotoError::Message(
            "upload options require distinct persisted random ids".into(),
        ));
    }
    if options_route && items.iter().any(|item| item.random_id == 0) {
        return Err(MtprotoError::Message(
            "upload options require distinct persisted random ids".into(),
        ));
    }
    for item in &items {
        let kind_ok = if options_route {
            matches!(item.kind.as_str(), "photo" | "video" | "document")
        } else {
            matches!(
                item.kind.as_str(),
                "photo" | "video" | "document" | "voice" | "video_note"
            )
        };
        if !kind_ok {
            return Err(MtprotoError::Message(format!(
                "unsupported upload kind {}",
                item.kind
            )));
        }
    }
    if items.len() > 1 {
        validate_album(
            &items
                .iter()
                .map(|item| item.kind.as_str())
                .collect::<Vec<_>>(),
        )?;
    }
    let mut items = items;
    if !options_route {
        for item in &mut items {
            if item.random_id == 0 {
                item.random_id = mono_proto_messages::messages::mapping::random_id();
            }
        }
    }
    let ids = items
        .iter()
        .map(|item| item.random_id)
        .collect::<std::collections::HashSet<_>>();
    if ids.len() != items.len() || ids.contains(&0) {
        return Err(MtprotoError::Message(
            "upload options require distinct persisted random ids".into(),
        ));
    }
    for item in &items {
        options.validate(item.random_id)?;
    }
    let client = get_client(handle)?;
    // Capture the upload owner before any part is staged, exactly like the
    // vendored options route: lease (including session_dead) and journal
    // admission are checked here, then rechecked during staging and send.
    let (owner, api_id) = {
        let data = client.data.lock();
        if data.user_id.is_none() || !session_lease_valid(&data, data.home_session_id) {
            return Err(expired_session_lease());
        }
        if !data.journal.admission_open() {
            return Err(MtprotoError::Message(
                "outgoing receipt journal requires acknowledgment".into(),
            ));
        }
        for item in &items {
            input_entities_from_json(item.entities_json.as_deref(), &data.peers)?;
        }
        (
            UploadOwner {
                generation: data.journal.account_generation,
                session_id: data.home_session_id,
            },
            data.api_id,
        )
    };
    let staging = stage_items_with_progress(
        handle,
        &client,
        api_id,
        owner,
        chat_id,
        top_msg_id,
        &items,
    )?;
    let (results, session_id) = with_interactive_client_mut(handle, |state| {
        check_send_owner(&client, state, owner, true)?;
        let results = mono_proto_runtime::rpc::with_rpc_timeout_secs(300, || {
            call_with_migrate(state, |state| {
                check_send_owner(&client, state, owner, true)?;
                with_peer_refresh(state, chat_id, |state| {
                    check_send_owner(&client, state, owner, true)?;
                    scheduler::with_class(scheduler::RequestClass::InteractiveRead, || {
                        send_staged_media(
                            &client,
                            state,
                            owner,
                            chat_id,
                            &items,
                            &staging,
                            reply_to_msg_id,
                            top_msg_id,
                            effect_id,
                            waveform.as_deref(),
                            options,
                            send_as_id,
                        )
                    })
                })
            })
        })?;
        if results.len() != items.len() {
            return Err(MtprotoError::Message(
                "upload receipt count mismatch".into(),
            ));
        }
        check_upload_owner(&client, owner)?;
        let receipts = items
            .iter()
            .zip(&results)
            .map(|(item, result)| (item.random_id, result.clone()))
            .collect();
        let session_id = mono_proto_client::updates::stage_outgoing_results(
            &client,
            owner.generation,
            receipts,
        )?;
        Ok((results, session_id))
    })?;
    mono_proto_client::persist::persist_journal_sync(&client, session_id)?;
    Ok(results)
}

#[allow(clippy::too_many_arguments)]
fn send_staged_media(
    client: &Client,
    state: &mut ClientState,
    owner: UploadOwner,
    chat_id: i64,
    items: &[UploadItemDto],
    staging: &[UploadStaging],
    reply_to_msg_id: i32,
    top_msg_id: i32,
    effect_id: Option<i64>,
    waveform: Option<&[u8]>,
    options: &crate::SendOptions,
    send_as_id: Option<i64>,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    check_send_owner(client, state, owner, true)?;
    if items.len() > 1 {
        let inputs: Vec<InputFile> = items
            .iter()
            .zip(staging)
            .map(|(item, staged)| staged_input_file(item, staged))
            .collect();
        if effect_id.is_some() || send_as_id.is_some() {
            return send_album_custom(
                client,
                state,
                owner,
                chat_id,
                items,
                &inputs,
                reply_to_msg_id,
                top_msg_id,
                effect_id,
                options,
                send_as_id,
            );
        }
        check_send_owner(client, state, owner, true)?;
        return send_album_with_options(
            &mut state.snapshot,
            state.api_id,
            &state.peers,
            &mut state.media,
            chat_id,
            items,
            &inputs,
            reply_to_msg_id,
            top_msg_id,
            options,
        );
    }
    let item = &items[0];
    let cached = require_usable_peer(&state.peers, chat_id)?.clone();
    let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
    let (entities_flag, entities) =
        input_entities_from_json(item.entities_json.as_deref(), &state.peers)?;
    let effect_flag = if effect_id.is_some() {
        MessagesSendMediaRequest::EFFECT_FLAG
    } else {
        0
    };
    let send_as = match send_as_id {
        Some(send_as_id) => Some(Box::new(input_peer_from_cached(
            require_usable_peer(&state.peers, send_as_id)?,
        ))),
        None => None,
    };
    let send_as_flag = if send_as.is_some() {
        MessagesSendMediaRequest::SEND_AS_FLAG
    } else {
        0
    };
    let mut request = MessagesSendMediaRequest {
        flags: reply_flag | entities_flag | effect_flag | send_as_flag,
        silent: None,
        background: None,
        clear_draft: None,
        noforwards: None,
        update_stickersets_order: None,
        invert_media: None,
        allow_paid_floodskip: None,
        peer: Box::new(input_peer_from_cached(&cached)),
        reply_to,
        media: Box::new(uploaded_media(
            item,
            staged_input_file(item, &staging[0]),
            waveform,
        )?),
        message: item.caption.clone(),
        random_id: outgoing_random_id(item.random_id),
        reply_markup: None,
        entities,
        schedule_date: None,
        schedule_repeat_period: None,
        send_as,
        quick_reply_shortcut: None,
        effect: effect_id,
        allow_paid_stars: None,
        suggested_post: None,
    };
    options.apply_media(&mut request);
    check_send_owner(client, state, owner, true)?;
    let updates: Updates = invoke_api(&mut state.snapshot, state.api_id, request)?;
    let mapped = send_result(
        updates.clone(),
        chat_id,
        &item.caption,
        outgoing_random_id(item.random_id),
        &state.peers,
        &mut state.media,
    );
    if let Ok(ref result) = mapped
        && let Some(ack) = implicit_ack(&updates, result, outgoing_random_id(item.random_id))
    {
        mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &ack)?;
    }
    mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &updates)?;
    Ok(vec![mapped?])
}

/// Upload-activity announce, mirroring the vendored `UploadActivity`:
/// single photo/video/document uploads announce their real percent to the
/// peer at most every four seconds; a failed announce stops announcing.
struct UploadActivity {
    api_id: i32,
    peer: i64,
    topic: i32,
    peers: mono_proto_types::collections::HashMap<i64, mono_proto_types::peers::CachedPeer>,
    action: Option<fn(i32) -> ChatActivity>,
    last_sent: Option<std::time::Instant>,
}

impl UploadActivity {
    fn new(
        client: &Client,
        api_id: i32,
        peer: i64,
        topic: i32,
        kind: &str,
        announce: bool,
    ) -> Self {
        let action: Option<fn(i32) -> ChatActivity> = if announce {
            match kind {
                "photo" => Some(ChatActivity::UploadPhoto),
                "video" => Some(ChatActivity::UploadVideo),
                "document" => Some(ChatActivity::UploadFile),
                _ => None,
            }
        } else {
            None
        };
        let mut peers = mono_proto_types::collections::HashMap::default();
        if action.is_some()
            && let Some(cached) = client.data.lock().peers.get(&peer)
        {
            peers.insert(peer, cached.clone());
        }
        Self {
            api_id,
            peer,
            topic,
            peers,
            action,
            last_sent: None,
        }
    }

    fn refresh_due(&self) -> bool {
        self.action.is_some()
            && self
                .last_sent
                .is_none_or(|sent| sent.elapsed().as_secs() >= 4)
    }

    fn report(&mut self, snapshot: &mut Snapshot, offset: i32, parts_total: i32) {
        if !self.refresh_due() {
            return;
        }
        let Some(action) = self.action else {
            return;
        };
        self.last_sent = Some(std::time::Instant::now());
        let progress = (i64::from(offset) * 100 / i64::from(parts_total.max(1))) as i32;
        let result = mono_proto_runtime::rpc::with_rpc_timeout_secs(1, || {
            mono_proto_runtime::api_invoke::with_invoke_without_updates(|| {
                set_chat_activity(
                    snapshot,
                    self.api_id,
                    &self.peers,
                    self.peer,
                    self.topic,
                    action(progress),
                )
            })
        });
        if result.is_err() {
            self.action = None;
        }
    }
}

/// Real percent for the UI plus the peer announce, fed by
/// `save_streaming_with_progress` at drained-window boundaries, so a
/// reported offset always counts parts the server has accepted.
struct UploadReporter {
    handle: u64,
    random_id: i64,
    item_index: i32,
    item_count: i32,
    activity: UploadActivity,
    last_percent: std::time::Instant,
    parts_total: i32,
}

impl UploadProgress for UploadReporter {
    fn refresh_due(&self) -> bool {
        // Stop refilling briefly so percent (and the announce) can be
        // reported at a drained boundary instead of only at completion.
        self.activity.refresh_due()
            || self.last_percent.elapsed() >= std::time::Duration::from_millis(250)
    }

    fn report(&mut self, snapshot: &mut Snapshot, offset: i32, parts_total: i32) {
        self.last_percent = std::time::Instant::now();
        self.parts_total = parts_total;
        if offset > 0 {
            report_progress(
                self.handle,
                self.random_id,
                offset,
                parts_total,
                self.item_index,
                self.item_count,
            );
        }
        self.activity.report(snapshot, offset, parts_total);
    }
}

/// Stage upload parts on the vendored upload lanes with real progress.
/// Mirrors the vendored `save_items_staged`: transfer policy bound, owner
/// checked before/after temp-key setup and during staging, albums staged
/// on two parallel lanes only when PFS is available (each lane limited to
/// half the in-flight parts, policy rebound on the worker).
#[allow(clippy::too_many_arguments)]
fn stage_items_with_progress(
    handle: u64,
    client: &Arc<Client>,
    api_id: i32,
    owner: UploadOwner,
    chat_id: i64,
    top_msg_id: i32,
    items: &[UploadItemDto],
) -> Result<Vec<UploadStaging>, MtprotoError> {
    let _policy = mono_proto_runtime::transfer_policy::bind(Arc::clone(&client.policy));
    let (home, pfs) = {
        let _gate = client.main_gate.acquire(scheduler::current_class())?;
        let mut main = lock_request_lane(&client.main, "lane_wait.upload_home")?;
        check_upload_owner(client, owner)?;
        ensure_main_temp(client, &mut main, false)?;
        check_upload_owner(client, owner)?;
        (
            main.snapshot.clone(),
            main.temp_expires_at != 0 || main.perm_key.is_some(),
        )
    };
    check_transfer_flood(home.dc_id, TransferClass::Upload)?;
    let item_count = items.len() as i32;
    if pfs && items.len() > 1 {
        let request = mono_proto_runtime::request_control::current_id();
        let timeout = mono_proto_runtime::rpc::rpc_timeout_secs();
        let class = scheduler::current_class();
        let stopped = AtomicBool::new(false);
        let failure_lane = std::sync::atomic::AtomicU8::new(0);
        let (first, second) = items.split_at(items.len().div_ceil(2));
        let run = |half: &[UploadItemDto], index_offset: usize, lane: u8| {
            let result = {
                let _policy =
                    mono_proto_runtime::transfer_policy::bind(Arc::clone(&client.policy));
                mono_proto_runtime::request_control::with_shared_binding(request, || {
                    mono_proto_runtime::rpc::with_rpc_timeout_secs(timeout, || {
                        scheduler::with_class(class, || {
                            stage_items_on_lane(
                                handle,
                                client,
                                api_id,
                                owner,
                                chat_id,
                                top_msg_id,
                                half,
                                index_offset,
                                item_count,
                                &home,
                                true,
                                &|| stopped.load(Ordering::Acquire),
                                Some(MAX_PARTS_IN_FLIGHT / 2),
                            )
                        })
                    })
                })
            };
            if result.is_err() {
                stopped.store(true, Ordering::Release);
                let _ =
                    failure_lane.compare_exchange(0, lane, Ordering::AcqRel, Ordering::Acquire);
            }
            result
        };
        return std::thread::scope(|scope| {
            let worker = std::thread::Builder::new()
                .spawn_scoped(scope, || run(second, first.len(), 2))
                .map_err(|error| {
                    MtprotoError::Message(format!("album staging worker: {error}"))
                })?;
            let first_result = run(first, 0, 1);
            let second_result = worker.join().map_err(|_| {
                MtprotoError::Message("album staging worker panicked".into())
            })?;
            if failure_lane.load(Ordering::Acquire) == 2 {
                return second_result;
            }
            let mut staged = first_result?;
            staged.extend(second_result?);
            Ok(staged)
        });
    }
    stage_items_on_lane(
        handle,
        client,
        api_id,
        owner,
        chat_id,
        top_msg_id,
        items,
        0,
        item_count,
        &home,
        pfs,
        &|| false,
        None,
    )
}

#[allow(clippy::too_many_arguments)]
fn stage_items_on_lane(
    handle: u64,
    client: &Arc<Client>,
    api_id: i32,
    owner: UploadOwner,
    chat_id: i64,
    top_msg_id: i32,
    items: &[UploadItemDto],
    index_offset: usize,
    item_count: i32,
    home: &Snapshot,
    pfs: bool,
    stopped: &dyn Fn() -> bool,
    limit_in_flight: Option<usize>,
) -> Result<Vec<UploadStaging>, MtprotoError> {
    let check = || {
        if stopped() {
            return Err(MtprotoError::Message("album staging stopped".into()));
        }
        check_upload_owner(client, owner)
    };
    let mut io = lock_upload_lane_checked(client, pfs, check)?;
    check()?;
    ensure_main_temp(client, &mut io, pfs)?;
    check()?;
    if pfs && (io.temp_expires_at == 0 || io.perm_key.is_none()) {
        return Err(expired_session_lease());
    }
    if io.temp_expires_at == 0
        && io.perm_key.is_none()
        && sync_upload_snapshot(&mut io.snapshot, home)
    {
        io.transport = None;
    }
    let mut transport = io.transport.take();
    let announce = item_count == 1 && chat_id != 0;
    let saved = scheduler::with_class(scheduler::RequestClass::InteractiveMedia, || {
        with_client_transport(client, &mut transport, || {
            let mut out = Vec::with_capacity(items.len());
            let mut measured = client
                .policy
                .upload_rtt
                .lock()
                .is_some_and(|(dc, at, _)| dc == home.dc_id && at.elapsed().as_secs() < 60);
            for (index, item) in items.iter().enumerate() {
                check()?;
                let rtt = client
                    .policy
                    .upload_rtt
                    .lock()
                    .filter(|(dc, at, _)| *dc == home.dc_id && at.elapsed().as_secs() < 60)
                    .map(|(_, _, rtt)| rtt);
                let mut staging = open_staging_with_rtt(item, rtt)?;
                if let Some(limit) = limit_in_flight {
                    staging.limit_in_flight(limit);
                }
                let dc_id = io.snapshot.dc_id;
                let measure = !measured && staging.has_large_part();
                let mut reporter = UploadReporter {
                    handle,
                    random_id: item.random_id,
                    item_index: (index_offset + index) as i32 + 1,
                    item_count,
                    activity: UploadActivity::new(
                        client,
                        api_id,
                        chat_id,
                        top_msg_id,
                        &item.kind,
                        announce,
                    ),
                    last_percent: std::time::Instant::now(),
                    parts_total: 0,
                };
                let result = save_streaming_with_progress(
                    &mut io.snapshot,
                    api_id,
                    &mut staging,
                    || {
                        check()?;
                        check_transfer_flood(dc_id, TransferClass::Upload)
                    },
                    Some(&mut reporter),
                );
                if result.is_ok() && reporter.parts_total > 0 {
                    // Every part is acknowledged now; the drained-window
                    // reports stop short of the total.
                    report_progress(
                        handle,
                        item.random_id,
                        reporter.parts_total,
                        reporter.parts_total,
                        reporter.item_index,
                        item_count,
                    );
                }
                if result.is_ok() && measure {
                    measured = true;
                    if let Ok(Some(rtt)) =
                        mono_proto_runtime::rpc::ping_existing_rtt(&mut io.snapshot)
                    {
                        *client.policy.upload_rtt.lock() =
                            Some((dc_id, std::time::Instant::now(), rtt));
                    }
                }
                if let Err(error) = &result {
                    note_transfer_flood(dc_id, TransferClass::Upload, error);
                }
                result?;
                out.push(staging);
            }
            Ok(out)
        })
    });
    let temporary = saved
        .as_ref()
        .err()
        .is_some_and(|error| expire_temporary_lane(client, &mut io, error));
    io.transport = if saved.is_ok() { transport } else { None };
    drop(io);
    if !temporary
        && saved
            .as_ref()
            .err()
            .is_some_and(|error| mark_lane_session_dead(client, owner.session_id, error))
    {
        let _ = persist_updates_data(client, owner.session_id);
    }
    schedule_file_cleanup(client);
    if temporary {
        Err(temporary_key_retry_error())
    } else {
        saved
    }
}

fn commit_album_media(
    client: &Client,
    state: &mut ClientState,
    owner: UploadOwner,
    chat_id: i64,
    uploaded: InputMedia,
) -> Result<InputMedia, MtprotoError> {
    check_send_owner(client, state, owner, true)?;
    let cached = require_usable_peer(&state.peers, chat_id)?.clone();
    let media: MessageMedia = invoke_api(
        &mut state.snapshot,
        state.api_id,
        MessagesUploadMediaRequest {
            flags: 0,
            business_connection_id: None,
            peer: Box::new(input_peer_from_cached(&cached)),
            media: Box::new(uploaded),
        },
    )?;
    match &media {
        MessageMedia::MessageMediaPhoto(value) => {
            let Some(Photo::Photo(photo)) = value.photo.as_ref().map(|inner| inner.as_ref())
            else {
                return Err(MtprotoError::Message("MEDIA_INVALID".into()));
            };
            Ok(InputMedia::InputMediaPhoto(InputMediaPhotoConstructor {
                flags: 0,
                spoiler: None,
                live_photo: None,
                id: Box::new(InputPhoto::InputPhoto(InputPhotoConstructor {
                    id: photo.id,
                    access_hash: photo.access_hash,
                    file_reference: photo.file_reference.clone(),
                })),
                ttl_seconds: None,
                video: None,
            }))
        }
        MessageMedia::MessageMediaDocument(value) => {
            let Some(Document::Document(document)) =
                value.document.as_ref().map(|inner| inner.as_ref())
            else {
                return Err(MtprotoError::Message("MEDIA_INVALID".into()));
            };
            Ok(InputMedia::InputMediaDocument(
                InputMediaDocumentConstructor {
                    flags: 0,
                    spoiler: None,
                    id: Box::new(InputDocument::InputDocument(InputDocumentConstructor {
                        id: document.id,
                        access_hash: document.access_hash,
                        file_reference: document.file_reference.clone(),
                    })),
                    video_cover: None,
                    video_timestamp: None,
                    ttl_seconds: None,
                    query: None,
                },
            ))
        }
        _ => Err(MtprotoError::Message("MEDIA_INVALID".into())),
    }
}

/// `messages.sendMultiMedia` with the Premium `effect` field and/or a
/// per-message `send_as` peer. The vendored album helper always sends both
/// as `None`, so the same upload-commit and result mapping steps are
/// repeated here with them set.
#[allow(clippy::too_many_arguments)]
fn send_album_custom(
    client: &Client,
    state: &mut ClientState,
    owner: UploadOwner,
    chat_id: i64,
    items: &[UploadItemDto],
    inputs: &[InputFile],
    reply_to_msg_id: i32,
    top_msg_id: i32,
    effect_id: Option<i64>,
    options: &crate::SendOptions,
    send_as_id: Option<i64>,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    let mut multi = Vec::with_capacity(items.len());
    for (item, input) in items.iter().zip(inputs) {
        let uploaded = uploaded_media(item, input.clone(), None)?;
        let media = commit_album_media(client, state, owner, chat_id, uploaded)?;
        let (_, entities) = input_entities_from_json(item.entities_json.as_deref(), &state.peers)?;
        multi.push(Box::new(InputSingleMedia::InputSingleMedia(
            InputSingleMediaConstructor {
                flags: if entities.is_some() {
                    InputSingleMediaConstructor::ENTITIES_FLAG
                } else {
                    0
                },
                media: Box::new(media),
                random_id: outgoing_random_id(item.random_id),
                message: item.caption.clone(),
                entities,
            },
        )));
    }
    let cached = require_usable_peer(&state.peers, chat_id)?.clone();
    let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
    let identities: Vec<(i64, &str)> = items
        .iter()
        .map(|item| (outgoing_random_id(item.random_id), item.caption.as_str()))
        .collect();
    let send_as = match send_as_id {
        Some(send_as_id) => Some(Box::new(input_peer_from_cached(
            require_usable_peer(&state.peers, send_as_id)?,
        ))),
        None => None,
    };
    let mut request = MessagesSendMultiMediaRequest {
        flags: reply_flag
            | if effect_id.is_some() {
                MessagesSendMultiMediaRequest::EFFECT_FLAG
            } else {
                0
            }
            | if send_as.is_some() {
                MessagesSendMultiMediaRequest::SEND_AS_FLAG
            } else {
                0
            },
        silent: None,
        background: None,
        clear_draft: None,
        noforwards: None,
        update_stickersets_order: None,
        invert_media: None,
        allow_paid_floodskip: None,
        peer: Box::new(input_peer_from_cached(&cached)),
        reply_to,
        multi_media: Box::new(Vector::Vector(VectorConstructor {
            field_0: multi.len() as u32,
            field_1: multi,
        })),
        schedule_date: None,
        send_as,
        quick_reply_shortcut: None,
        effect: effect_id,
        allow_paid_stars: None,
    };
    options.apply_album(&mut request);
    check_send_owner(client, state, owner, true)?;
    let updates: Updates = invoke_api(&mut state.snapshot, state.api_id, request)?;
    let mapped = album_send_results(
        updates.clone(),
        chat_id,
        &identities,
        &state.peers,
        &mut state.media,
    );
    if let Ok(ref results) = mapped {
        for ((random_id, _), result) in identities.iter().zip(results) {
            if let Some(ack) = implicit_ack(&updates, result, *random_id) {
                mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &ack)?;
            }
        }
    }
    mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &updates)?;
    mapped
}

#[allow(clippy::too_many_arguments)]
fn upload_sticker_document(
    handle: u64,
    client: &Arc<Client>,
    api_id: i32,
    owner: UploadOwner,
    path: &str,
    mime_type: &str,
    emoji: &str,
    random_id: i64,
) -> Result<InputDocument, MtprotoError> {
    let item = UploadItemDto {
        path: path.to_string(),
        kind: "document".into(),
        mime_type: mime_type.to_string(),
        file_name: std::path::Path::new(path)
            .file_name()
            .and_then(|name| name.to_str())
            .unwrap_or("sticker.png")
            .to_string(),
        caption: String::new(),
        entities_json: None,
        duration: 0,
        width: 512,
        height: 512,
        random_id,
        spoiler: false,
        ttl_seconds: None,
    };
    check_upload_owner(client, owner)?;
    let staging = stage_items_with_progress(
        handle,
        client,
        api_id,
        owner,
        0,
        0,
        std::slice::from_ref(&item),
    )?;
    let file = staged_input_file(&item, &staging[0]);
    let media = InputMedia::InputMediaUploadedDocument(InputMediaUploadedDocumentConstructor {
        flags: 0,
        nosound_video: None,
        force_file: None,
        spoiler: None,
        file: Box::new(file),
        thumb: None,
        mime_type: mime_type.to_string(),
        attributes: Box::new(Vector::Vector(VectorConstructor {
            field_0: 1,
            field_1: vec![Box::new(DocumentAttribute::DocumentAttributeSticker(
                DocumentAttributeStickerConstructor {
                    flags: 0,
                    mask: None,
                    alt: emoji.to_string(),
                    stickerset: Box::new(InputStickerSet::InputStickerSetEmpty(
                        mono_proto::latest::api::InputStickerSetEmptyConstructor {},
                    )),
                    mask_coords: None,
                },
            ))],
        })),
        stickers: None,
        video_cover: None,
        video_timestamp: None,
        ttl_seconds: None,
    });
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        check_send_owner(client, state, owner, false)?;
        let response: MessageMedia = call_with_migrate(state, |state| {
            check_send_owner(client, state, owner, false)?;
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesUploadMediaRequest {
                    flags: 0,
                    business_connection_id: None,
                    peer: Box::new(InputPeer::InputPeerSelf(InputPeerSelfConstructor {})),
                    media: Box::new(media.clone()),
                },
            )
        })?;
        check_upload_owner(client, owner)?;
        match response {
            MessageMedia::MessageMediaDocument(value) => match value.document.as_deref() {
                Some(Document::Document(document)) => Ok(InputDocument::InputDocument(
                    InputDocumentConstructor {
                        id: document.id,
                        access_hash: document.access_hash,
                        file_reference: document.file_reference.clone(),
                    },
                )),
                _ => Err(MtprotoError::Message(
                    "sticker upload returned no document".into(),
                )),
            },
            _ => Err(MtprotoError::Message(
                "sticker upload returned unexpected media".into(),
            )),
        }
    })
}

fn sticker_set_dto(response: MessagesStickerSet) -> Result<CreatedStickerSetDto, MtprotoError> {
    match response {
        MessagesStickerSet::MessagesStickerSet(value) => match *value.set {
            StickerSet::StickerSet(set) => Ok(CreatedStickerSetDto {
                id: set.id,
                access_hash: set.access_hash,
                title: set.title,
                short_name: set.short_name,
                count: set.count,
                emojis: set.emojis.is_some(),
            }),
        },
        MessagesStickerSet::MessagesStickerSetNotModified(_) => Err(MtprotoError::Message(
            "sticker set response not modified".into(),
        )),
    }
}

fn sticker_item(document: InputDocument, emoji: &str) -> InputStickerSetItem {
    InputStickerSetItem::InputStickerSetItem(InputStickerSetItemConstructor {
        flags: 0,
        document: Box::new(document),
        emoji: emoji.to_string(),
        mask_coords: None,
        keywords: None,
    })
}

/// Create a sticker pack (or custom emoji pack when `emojis` is set) from one
/// already-rendered 512px sticker image at `path` (`image/png` or
/// `image/webp`). `stickers.createStickerSet`.
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn create_sticker_set(
    handle: u64,
    title: String,
    short_name: String,
    path: String,
    mime_type: String,
    emoji: String,
    emojis: bool,
    random_id: i64,
) -> Result<CreatedStickerSetDto, MtprotoError> {
    if title.trim().is_empty() || short_name.trim().is_empty() || emoji.trim().is_empty() {
        return Err(MtprotoError::Message(
            "sticker set requires title, short name, and emoji".into(),
        ));
    }
    let client = get_client(handle)?;
    let (owner, api_id) = capture_upload_owner(&client, false)?;
    let document = upload_sticker_document(
        handle,
        &client,
        api_id,
        owner,
        &path,
        &mime_type,
        &emoji,
        random_id,
    )?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        check_send_owner(&client, state, owner, false)?;
        let response: MessagesStickerSet = call_with_migrate(state, |state| {
            check_send_owner(&client, state, owner, false)?;
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StickersCreateStickerSetRequest {
                    flags: if emojis {
                        StickersCreateStickerSetRequest::EMOJIS_FLAG
                    } else {
                        0
                    },
                    masks: None,
                    emojis: if emojis { true_flag() } else { None },
                    text_color: None,
                    user_id: Box::new(InputUser::InputUserSelf(InputUserSelfConstructor {})),
                    title: title.clone(),
                    short_name: short_name.clone(),
                    thumb: None,
                    stickers: Box::new(Vector::Vector(VectorConstructor {
                        field_0: 1,
                        field_1: vec![Box::new(sticker_item(document.clone(), &emoji))],
                    })),
                    software: None,
                },
            )
        })?;
        check_upload_owner(&client, owner)?;
        sticker_set_dto(response)
    })
}

/// Add one sticker image to an existing pack the user owns. `emojis` states
/// the pack type the user selected; the destination pack is fetched and its
/// type validated before anything is uploaded, so a custom-emoji image is
/// never added to a sticker pack or the reverse.
/// `stickers.addStickerToSet`.
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn add_sticker_to_set(
    handle: u64,
    set_id: i64,
    set_access_hash: i64,
    short_name: String,
    path: String,
    mime_type: String,
    emoji: String,
    emojis: bool,
    random_id: i64,
) -> Result<CreatedStickerSetDto, MtprotoError> {
    if emoji.trim().is_empty() || (set_id == 0 && short_name.trim().is_empty()) {
        return Err(MtprotoError::Message(
            "add sticker requires a set and an emoji".into(),
        ));
    }
    let client = get_client(handle)?;
    let (owner, api_id) = capture_upload_owner(&client, false)?;
    let stickerset = if set_id != 0 {
        InputStickerSet::InputStickerSetId(InputStickerSetIdConstructor {
            id: set_id,
            access_hash: set_access_hash,
        })
    } else {
        InputStickerSet::InputStickerSetShortName(InputStickerSetShortNameConstructor {
            short_name: short_name.clone(),
        })
    };
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        check_send_owner(&client, state, owner, false)?;
        let response: MessagesStickerSet = call_with_migrate(state, |state| {
            check_send_owner(&client, state, owner, false)?;
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetStickerSetRequest {
                    stickerset: Box::new(stickerset.clone()),
                    hash: 0,
                },
            )
        })?;
        check_upload_owner(&client, owner)?;
        if let MessagesStickerSet::MessagesStickerSet(value) = &response
            && let StickerSet::StickerSet(set) = value.set.as_ref()
            && set.masks.is_some()
        {
            return Err(MtprotoError::Message(format!(
                "FAILED: pack @{} is a mask pack",
                set.short_name
            )));
        }
        let existing = sticker_set_dto(response)?;
        let label = if short_name.trim().is_empty() {
            existing.short_name.clone()
        } else {
            short_name.clone()
        };
        if existing.emojis != emojis {
            return Err(MtprotoError::Message(format!(
                "FAILED: pack @{label} is {}, but the selected type is {}",
                if existing.emojis {
                    "a custom emoji pack"
                } else {
                    "a sticker pack"
                },
                if emojis {
                    "custom emoji pack"
                } else {
                    "sticker pack"
                },
            )));
        }
        Ok(())
    })?;
    let document = upload_sticker_document(
        handle,
        &client,
        api_id,
        owner,
        &path,
        &mime_type,
        &emoji,
        random_id,
    )?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        check_send_owner(&client, state, owner, false)?;
        let response: MessagesStickerSet = call_with_migrate(state, |state| {
            check_send_owner(&client, state, owner, false)?;
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StickersAddStickerToSetRequest {
                    stickerset: Box::new(stickerset.clone()),
                    sticker: Box::new(sticker_item(document.clone(), &emoji)),
                },
            )
        })?;
        check_upload_owner(&client, owner)?;
        let created = sticker_set_dto(response)?;
        if created.emojis != emojis {
            return Err(MtprotoError::Message(format!(
                "FAILED: pack @{} type changed during add",
                created.short_name
            )));
        }
        Ok(created)
    })
}
