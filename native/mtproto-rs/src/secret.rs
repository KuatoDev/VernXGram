//! Per-chat auto-delete timer and spoiler / self-destruct media sends.
//!
//! The vendored client exposes the TL types and the upload staging, receipt
//! journal, and result mapping helpers, but its send options carry no media
//! spoiler or `ttl_seconds`, and it has no `messages.setHistoryTTL` entry
//! point. Like `bot_menu` and `contacts`, this lives in the app layer and
//! drives the public TL layer directly:
//! - https://core.telegram.org/method/messages.setHistoryTTL
//! - https://core.telegram.org/method/messages.getPeerDialogs
//! - https://core.telegram.org/constructor/inputMediaUploadedPhoto
//! - https://core.telegram.org/constructor/inputMediaUploadedDocument

use std::path::Path;

use mono_proto::latest::api::{
    Dialog, Document, DocumentAttribute, DocumentAttributeFilenameConstructor,
    DocumentAttributeVideoConstructor, InputDialogPeer, InputDialogPeerConstructor,
    InputDocument, InputDocumentConstructor, InputFile, InputMedia, InputMediaDocumentConstructor,
    InputMediaPhotoConstructor, InputMediaUploadedDocumentConstructor,
    InputMediaUploadedPhotoConstructor, InputPhoto, InputPhotoConstructor, InputSingleMedia,
    InputSingleMediaConstructor, MessageMedia, MessagesGetPeerDialogsRequest,
    MessagesPeerDialogs, MessagesSendMediaRequest, MessagesSendMultiMediaRequest,
    MessagesSetHistoryTtlRequest, MessagesUploadMediaRequest, Photo, True, TrueConstructor,
    Updates, Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_interactive_client_mut};
use mono_proto_client::dispatch::{
    UploadActivity, UploadOwner, check_upload_owner, save_items_staged,
};
use mono_proto_client::media_download::with_peer_refresh;
use mono_proto_client::persist::{expired_session_lease, session_lease_valid};
use mono_proto_runtime::scheduler;
use mono_proto_client::registry::get_client;
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_messages::messages_mapping::input_reply_to_thread;
use mono_proto_messages::messages_send_result::{album_send_results, implicit_ack, send_result};
use mono_proto_messages::upload_rpc::{staged_input_file, validate_album};
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_runtime::rpc::enqueue_response;
use mono_proto_types::message_entities::input_entities_from_json;
use mono_proto_types::peers::{input_peer_from_cached, require_usable_peer, vector_boxed_items};

use crate::{MtprotoError, OutgoingMessageResult, SendOptions, UploadItemDto};

/// `dialog.ttl_period` for this chat in seconds; 0 means auto-delete is off.
pub fn get_chat_history_ttl(handle: u64, chat_id: i64) -> Result<i32, MtprotoError> {
    with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        with_peer_refresh(state, chat_id, |state| {
            scheduler::with_class(scheduler::RequestClass::InteractiveRead, || {
                get_chat_history_ttl_inner(state, chat_id)
            })
        })
    })
}

fn get_chat_history_ttl_inner(state: &mut ClientState, chat_id: i64) -> Result<i32, MtprotoError> {
        let cached = require_usable_peer(&state.peers, chat_id)?;
        let peer = input_peer_from_cached(cached);
        let response: MessagesPeerDialogs = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetPeerDialogsRequest {
                    peers: Box::new(Vector::Vector(VectorConstructor {
                        field_0: 1,
                        field_1: vec![Box::new(InputDialogPeer::InputDialogPeer(
                            InputDialogPeerConstructor {
                                peer: Box::new(peer.clone()),
                            },
                        ))],
                    })),
                },
            )
        })?;
        let MessagesPeerDialogs::MessagesPeerDialogs(dialogs) = response;
        for dialog in vector_boxed_items(&dialogs.dialogs) {
            let Dialog::Dialog(dialog) = dialog else {
                continue;
            };
            if mono_proto_types::peers::peer_chat_id(&dialog.peer) == chat_id {
                return Ok(dialog.ttl_period.unwrap_or(0));
            }
        }
        Err(MtprotoError::Message(
            "messages.getPeerDialogs returned no dialog for this chat".into(),
        ))
}

/// `messages.setHistoryTTL`: period 0 turns the auto-delete timer off.
/// A CHAT_NOT_MODIFIED answer means the server already holds this period
/// and is a success, matching the selector's same-period no-op.
pub fn set_chat_history_ttl(
    handle: u64,
    chat_id: i64,
    period_seconds: i32,
) -> Result<(), MtprotoError> {
    if period_seconds < 0 {
        return Err(MtprotoError::Message("invalid auto-delete period".into()));
    }
    with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        with_peer_refresh(state, chat_id, |state| {
            scheduler::with_class(scheduler::RequestClass::InteractiveWrite, || {
                let cached = require_usable_peer(&state.peers, chat_id)?;
                let peer = input_peer_from_cached(cached);
                let updates: Updates = match call_with_migrate(state, |state| {
                    invoke_api(
                        &mut state.snapshot,
                        state.api_id,
                        MessagesSetHistoryTtlRequest {
                            peer: Box::new(peer.clone()),
                            period: period_seconds,
                        },
                    )
                }) {
                    Ok(updates) => updates,
                    Err(error) if error.to_string().contains("CHAT_NOT_MODIFIED") => {
                        return Ok(());
                    }
                    Err(error) => return Err(error),
                };
                enqueue_response(state.snapshot.dc_id, &updates)
            })
        })
    })
}

fn true_flag() -> Option<Box<True>> {
    Some(Box::new(True::True(TrueConstructor {})))
}

fn file_name(item: &UploadItemDto) -> String {
    if !item.file_name.trim().is_empty() {
        return item.file_name.clone();
    }
    Path::new(&item.path)
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or("file")
        .to_string()
}

fn mime_type(item: &UploadItemDto) -> String {
    if !item.mime_type.trim().is_empty() {
        return item.mime_type.clone();
    }
    match item.kind.as_str() {
        "photo" => "image/jpeg".into(),
        "video" => "video/mp4".into(),
        _ => "application/octet-stream".into(),
    }
}

/// Uploaded photo/video media carrying the spoiler flag and self-destruct
/// timer. `ttl_seconds` of `i32::MAX` is view-once; the server rejects or
/// drops the timer outside private chats and that error is surfaced as-is.
fn secret_input_media(
    item: &UploadItemDto,
    file: InputFile,
    spoiler: bool,
    ttl_seconds: Option<i32>,
) -> Result<InputMedia, MtprotoError> {
    match item.kind.as_str() {
        "photo" => Ok(InputMedia::InputMediaUploadedPhoto(
            InputMediaUploadedPhotoConstructor {
                flags: if spoiler {
                    InputMediaUploadedPhotoConstructor::SPOILER_FLAG
                } else {
                    0
                } | if ttl_seconds.is_some() {
                    InputMediaUploadedPhotoConstructor::TTL_SECONDS_FLAG
                } else {
                    0
                },
                spoiler: if spoiler { true_flag() } else { None },
                live_photo: None,
                file: Box::new(file),
                stickers: None,
                ttl_seconds,
                video: None,
            },
        )),
        "video" => {
            let attributes = vec![
                Box::new(DocumentAttribute::DocumentAttributeFilename(
                    DocumentAttributeFilenameConstructor {
                        file_name: file_name(item),
                    },
                )),
                Box::new(DocumentAttribute::DocumentAttributeVideo(
                    DocumentAttributeVideoConstructor {
                        flags: DocumentAttributeVideoConstructor::SUPPORTS_STREAMING_FLAG,
                        round_message: None,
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
            ];
            Ok(InputMedia::InputMediaUploadedDocument(
                InputMediaUploadedDocumentConstructor {
                    flags: if spoiler {
                        InputMediaUploadedDocumentConstructor::SPOILER_FLAG
                    } else {
                        0
                    } | if ttl_seconds.is_some() {
                        InputMediaUploadedDocumentConstructor::TTL_SECONDS_FLAG
                    } else {
                        0
                    },
                    nosound_video: None,
                    force_file: None,
                    spoiler: if spoiler { true_flag() } else { None },
                    file: Box::new(file),
                    thumb: None,
                    mime_type: mime_type(item),
                    attributes: Box::new(Vector::Vector(VectorConstructor {
                        field_0: attributes.len() as u32,
                        field_1: attributes,
                    })),
                    stickers: None,
                    video_cover: None,
                    video_timestamp: None,
                    ttl_seconds,
                },
            ))
        }
        other => Err(MtprotoError::Message(format!(
            "spoiler/self-destruct media does not support kind {other}"
        ))),
    }
}

fn validate_secret_send(
    items: &[UploadItemDto],
    options: &SendOptions,
    ttl_seconds: Option<i32>,
) -> Result<(), MtprotoError> {
    if items.is_empty() || items.len() > 10 {
        return Err(MtprotoError::Message("invalid media count".into()));
    }
    if ttl_seconds.is_some_and(|ttl| ttl <= 0) {
        return Err(MtprotoError::Message("invalid media ttl".into()));
    }
    if ttl_seconds.is_some() && items.len() != 1 {
        return Err(MtprotoError::Message(
            "self-destruct media is single-item only".into(),
        ));
    }
    let ids = items
        .iter()
        .map(|item| item.random_id)
        .collect::<std::collections::HashSet<_>>();
    if ids.contains(&0) || ids.len() != items.len() {
        return Err(MtprotoError::Message(
            "media send requires distinct persisted random ids".into(),
        ));
    }
    for item in items {
        options.validate(item.random_id)?;
        if !matches!(item.kind.as_str(), "photo" | "video") {
            return Err(MtprotoError::Message(format!(
                "spoiler/self-destruct media does not support kind {}",
                item.kind
            )));
        }
    }
    Ok(())
}

/// Stage the upload, announce it to the peer, then run `send` on the client
/// and journal the outgoing receipts exactly like the vendored options send:
/// session lease ownership, streaming save (parallel lanes for albums),
/// peer refresh, and the interactive scheduler class around the metadata RPC.
fn run_secret_send<T>(
    handle: u64,
    chat_id: i64,
    items: &[UploadItemDto],
    top_msg_id: i32,
    album: bool,
    mut send: impl FnMut(
        &mut ClientState,
        &[mono_proto_messages::upload_rpc::UploadStaging],
    ) -> Result<Vec<OutgoingMessageResult>, MtprotoError>,
    map: impl FnOnce(Vec<OutgoingMessageResult>) -> Result<T, MtprotoError>,
) -> Result<T, MtprotoError> {
    let client = get_client(handle)?;
    let (owner, api_id) = {
        let data = client.data.lock();
        if !session_lease_valid(&data, data.home_session_id) {
            return Err(expired_session_lease());
        }
        if !data.journal.admission_open() {
            return Err(MtprotoError::Message(
                "outgoing receipt journal requires acknowledgment".into(),
            ));
        }
        for item in items {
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
    // Single sends stream upload progress percent to the peer like the
    // vendored options send; albums never announce activity.
    let mut activity = UploadActivity::new(
        &client,
        api_id,
        chat_id,
        top_msg_id,
        &items[0].kind,
        !album,
    );
    let staging = if !album && activity.announces() {
        save_items_staged(&client, items, Some(owner), None, |snapshot, staging, check| {
            mono_proto_messages::upload_rpc::save_streaming_with_progress(
                snapshot,
                api_id,
                staging,
                check,
                Some(&mut activity),
            )
        })?
    } else {
        save_items_staged(
            &client,
            items,
            Some(owner),
            album.then_some(api_id),
            |snapshot, staging, check| {
                mono_proto_messages::upload_rpc::save_streaming(snapshot, api_id, staging, check)
            },
        )?
    };
    let (results, session_id) = with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        check_upload_owner(&client, owner)?;
        if state.journal.account_generation != owner.generation || !state.journal.admission_open() {
            return Err(MtprotoError::Message(
                "outgoing upload ownership changed".into(),
            ));
        }
        let results = mono_proto_runtime::rpc::with_rpc_timeout_secs(300, || {
            call_with_migrate(state, |state| {
                check_upload_owner(&client, owner)?;
                with_peer_refresh(state, chat_id, |state| {
                    check_upload_owner(&client, owner)?;
                    scheduler::with_class(scheduler::RequestClass::InteractiveRead, || {
                        send(state, &staging)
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
        let session_id =
            mono_proto_client::updates::stage_outgoing_results(&client, owner.generation, receipts)?;
        Ok((results, session_id))
    })?;
    mono_proto_client::persist::persist_journal_sync(&client, session_id)?;
    map(results)
}

/// Single photo/video with spoiler and/or self-destruct timer, via
/// `messages.sendMedia`.
#[allow(clippy::too_many_arguments)]
pub fn send_uploaded_media_secret(
    handle: u64,
    chat_id: i64,
    item: UploadItemDto,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
    options: SendOptions,
    spoiler: bool,
    ttl_seconds: Option<i32>,
) -> Result<OutgoingMessageResult, MtprotoError> {
    validate_secret_send(std::slice::from_ref(&item), &options, ttl_seconds)?;
    if !spoiler && ttl_seconds.is_none() {
        return Err(MtprotoError::Message(
            "secret media send requires spoiler or ttl".into(),
        ));
    }
    let caption = item.caption.clone();
    let random_id = item.random_id;
    run_secret_send(
        handle,
        chat_id,
        std::slice::from_ref(&item),
        top_msg_id,
        false,
        |state, staging| {
            let cached = require_usable_peer(&state.peers, chat_id)?;
            let media = secret_input_media(
                &item,
                staged_input_file(&item, &staging[0]),
                spoiler,
                ttl_seconds,
            )?;
            let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
            let (_, entities) = input_entities_from_json(entities_json.as_deref(), &state.peers)?;
            let entities_flag = if entities.is_some() {
                MessagesSendMediaRequest::ENTITIES_FLAG
            } else {
                0
            };
            let mut request = MessagesSendMediaRequest {
                flags: reply_flag | entities_flag,
                silent: None,
                background: None,
                clear_draft: None,
                noforwards: None,
                update_stickersets_order: None,
                invert_media: None,
                allow_paid_floodskip: None,
                peer: Box::new(input_peer_from_cached(cached)),
                reply_to,
                media: Box::new(media),
                message: caption.clone(),
                random_id,
                reply_markup: None,
                entities,
                schedule_date: None,
                schedule_repeat_period: None,
                send_as: None,
                quick_reply_shortcut: None,
                effect: None,
                allow_paid_stars: None,
                suggested_post: None,
            };
            options.apply_media(&mut request);
            let updates: Updates = invoke_api(&mut state.snapshot, state.api_id, request)?;
            let mapped = send_result(
                updates.clone(),
                chat_id,
                &caption,
                random_id,
                &state.peers,
                &mut state.media,
            );
            if let Ok(ref result) = mapped
                && let Some(ack) = implicit_ack(&updates, result, random_id)
            {
                enqueue_response(state.snapshot.dc_id, &ack)?;
            }
            enqueue_response(state.snapshot.dc_id, &updates)?;
            let mut result = mapped?;
            let dto = match &mut result {
                OutgoingMessageResult::Sent { message } => message,
                OutgoingMessageResult::Scheduled { message } => &mut message.message,
            };
            if dto.entities_json.is_none() {
                dto.entities_json = entities_json.clone();
            }
            Ok(vec![result])
        },
        |mut results| {
            results
                .pop()
                .ok_or_else(|| MtprotoError::Message("upload result missing".into()))
        },
    )
}

/// Album where every item carries the spoiler flag, via
/// `messages.uploadMedia` + `messages.sendMultiMedia`. Self-destruct timers
/// are single-item only and never reach this path.
pub fn send_uploaded_album_spoiler(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    options: SendOptions,
) -> Result<Vec<OutgoingMessageResult>, MtprotoError> {
    validate_secret_send(&items, &options, None)?;
    validate_album(
        &items
            .iter()
            .map(|item| item.kind.as_str())
            .collect::<Vec<_>>(),
    )?;
    run_secret_send(
        handle,
        chat_id,
        &items,
        top_msg_id,
        true,
        |state, staging| {
            let cached = require_usable_peer(&state.peers, chat_id)?;
            let peer = input_peer_from_cached(cached);
            let mut multi = Vec::with_capacity(items.len());
            for (item, staged) in items.iter().zip(staging) {
                let uploaded =
                    secret_input_media(item, staged_input_file(item, staged), false, None)?;
                let committed: MessageMedia = invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesUploadMediaRequest {
                        flags: 0,
                        business_connection_id: None,
                        peer: Box::new(peer.clone()),
                        media: Box::new(uploaded),
                    },
                )?;
                let media = match &committed {
                    MessageMedia::MessageMediaPhoto(p) => {
                        let Some(Photo::Photo(ph)) = p.photo.as_ref().map(|inner| inner.as_ref())
                        else {
                            return Err(MtprotoError::Message("MEDIA_INVALID".into()));
                        };
                        InputMedia::InputMediaPhoto(InputMediaPhotoConstructor {
                            flags: InputMediaPhotoConstructor::SPOILER_FLAG,
                            spoiler: true_flag(),
                            live_photo: None,
                            id: Box::new(InputPhoto::InputPhoto(InputPhotoConstructor {
                                id: ph.id,
                                access_hash: ph.access_hash,
                                file_reference: ph.file_reference.clone(),
                            })),
                            ttl_seconds: None,
                            video: None,
                        })
                    }
                    MessageMedia::MessageMediaDocument(d) => {
                        let Some(Document::Document(doc)) =
                            d.document.as_ref().map(|inner| inner.as_ref())
                        else {
                            return Err(MtprotoError::Message("MEDIA_INVALID".into()));
                        };
                        InputMedia::InputMediaDocument(InputMediaDocumentConstructor {
                            flags: InputMediaDocumentConstructor::SPOILER_FLAG,
                            spoiler: true_flag(),
                            id: Box::new(InputDocument::InputDocument(
                                InputDocumentConstructor {
                                    id: doc.id,
                                    access_hash: doc.access_hash,
                                    file_reference: doc.file_reference.clone(),
                                },
                            )),
                            video_cover: None,
                            video_timestamp: None,
                            ttl_seconds: None,
                            query: None,
                        })
                    }
                    _ => return Err(MtprotoError::Message("MEDIA_INVALID".into())),
                };
                let (_, entities) =
                    input_entities_from_json(item.entities_json.as_deref(), &state.peers)?;
                multi.push(Box::new(InputSingleMedia::InputSingleMedia(
                    InputSingleMediaConstructor {
                        flags: if entities.is_some() {
                            InputSingleMediaConstructor::ENTITIES_FLAG
                        } else {
                            0
                        },
                        media: Box::new(media),
                        random_id: item.random_id,
                        message: item.caption.clone(),
                        entities,
                    },
                )));
            }
            let identities: Vec<_> = multi
                .iter()
                .zip(&items)
                .map(|(entry, item)| {
                    let InputSingleMedia::InputSingleMedia(value) = entry.as_ref();
                    (value.random_id, item.caption.as_str())
                })
                .collect();
            let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
            let mut request = MessagesSendMultiMediaRequest {
                flags: reply_flag,
                silent: None,
                background: None,
                clear_draft: None,
                noforwards: None,
                update_stickersets_order: None,
                invert_media: None,
                allow_paid_floodskip: None,
                peer: Box::new(peer),
                reply_to,
                multi_media: Box::new(Vector::Vector(VectorConstructor {
                    field_0: multi.len() as u32,
                    field_1: multi,
                })),
                schedule_date: None,
                send_as: None,
                quick_reply_shortcut: None,
                effect: None,
                allow_paid_stars: None,
            };
            options.apply_album(&mut request);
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
                        enqueue_response(state.snapshot.dc_id, &ack)?;
                    }
                }
            }
            enqueue_response(state.snapshot.dc_id, &updates)?;
            mapped
        },
        Ok,
    )
}
