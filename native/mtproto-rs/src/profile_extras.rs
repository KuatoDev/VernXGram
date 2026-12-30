//! Saved GIFs, sticker-pack management, emoji status, and self-profile
//! extras (birthday, personal channel, profile music, name/profile colors,
//! collectible usernames, profile video).
//!
//! The vendored client exposes the read catalogs (`getSavedGifs`,
//! `getAllStickers`) but none of these write/management entry points, so
//! they live in the app layer like `contacts` and `bot_menu`; the TL
//! request types and client access helpers are public. The full-set and
//! suggestion reads also live here because the vendored DTOs drop the
//! Premium sticker marker: `stickerSet` has no Premium flag, a Premium
//! sticker is a document carrying a `videoSize` of `type=f`
//! (https://core.telegram.org/api/stickers), and only the document-level
//! reads can report it.
//! Method references: https://core.telegram.org/method/messages.saveGif
//! https://core.telegram.org/api/stickers
//! https://core.telegram.org/api/emoji-status
//! https://core.telegram.org/api/profile

use mono_proto::codec::{Boxed, BoxedDecode, TlEncode};
use mono_proto::latest::api::{
    AccountGetCollectibleEmojiStatusesRequest, AccountGetDefaultBackgroundEmojisRequest,
    AccountGetDefaultEmojiStatusesRequest,
    AccountGetRecentEmojiStatusesRequest, AccountReorderUsernamesRequest,
    AccountSaveMusicRequest, AccountToggleUsernameRequest, AccountUpdateBirthdayRequest,
    AccountUpdateColorRequest, AccountUpdateEmojiStatusRequest,
    AccountUpdatePersonalChannelRequest, Birthday, BirthdayConstructor, Bool, BoolFalseConstructor,
    BoolTrueConstructor, Chat, Document, DocumentAttribute, EmojiStatus,
    EmojiStatusConstructor, EmojiStatusEmptyConstructor, InputEmojiStatusCollectibleConstructor,
    InputChannel, InputChannelConstructor, InputChannelEmptyConstructor, InputDocument,
    InputDocumentConstructor, InputPeer, InputPeerSelfConstructor, InputStickerSet,
    InputStickerSetIdConstructor, InputUser, InputUserSelfConstructor, Message, MessageMedia,
    MessagesArchivedStickers, MessagesFaveStickerRequest, MessagesFavedStickers,
    MessagesFeaturedStickers, MessagesGetArchivedStickersRequest,
    MessagesGetFavedStickersRequest, MessagesGetFeaturedStickersRequest,
    MessagesGetSavedGifsRequest, MessagesGetStickerSetRequest, MessagesGetStickersRequest,
    MessagesInstallStickerSetRequest, MessagesMessages, MessagesSaveGifRequest, MessagesSavedGifs,
    MessagesSearchRequest, MessagesStickerSet, MessagesStickerSetInstallResult, MessagesStickers,
    MessagesToggleStickerSetsRequest, MessagesUninstallStickerSetRequest, PeerColor,
    PeerColorConstructor, Photo, PhotosPhoto, PhotosUploadProfilePhotoRequest,
    StickerPack as TlStickerPack, StickerSet, StickerSetCovered, True, TrueConstructor, User,
    UsersGetFullUserRequest, UsersUserFull, Vector, VectorConstructor, VideoSize,
};
use mono_proto_client::access::{ensure_ready, with_client_mut, with_interactive_client_mut};
use mono_proto_client::persist::{expired_session_lease, persist};
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_media::media_index::{
    avatar_cache_key, document_metrics, fetch_custom_emoji, index_avatar, insert_media,
    media_ref_from_document, media_ref_from_photo,
};
use mono_proto_media::media_location::{MediaLocation, MediaRefreshSource};
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items, vector_items};

use crate::{MtprotoError, SavedGifDto, StickerPackDto, UploadItemDto};

#[derive(uniffi::Record)]
pub struct ManagedStickerPackDto {
    pub pack: StickerPackDto,
    pub archived: bool,
    pub installed: bool,
    /// A cover document is a Premium sticker, so the pack holds Premium stickers.
    pub premium: bool,
}

#[derive(uniffi::Record)]
pub struct FavoriteStickerDto {
    pub document_id: i64,
    pub alt: String,
    pub premium: bool,
}

/// One fully loaded sticker set (`messages.getStickerSet`) with the Premium
/// sticker documents named; catalog rows keep the vendored `StickerPackDto`
/// because `messages.allStickers` carries no documents to judge.
#[derive(uniffi::Record)]
pub struct StickerPackDetailDto {
    pub id: i64,
    pub access_hash: i64,
    pub title: String,
    pub short_name: String,
    pub count: i32,
    pub is_emoji: bool,
    pub preview_document_ids: Vec<i64>,
    pub premium_document_ids: Vec<i64>,
}

/// Sticker suggestions for one emoticon (`messages.getStickers`).
#[derive(uniffi::Record)]
pub struct StickerSuggestionListDto {
    pub hash: i64,
    pub not_modified: bool,
    pub document_ids: Vec<i64>,
    pub premium_document_ids: Vec<i64>,
}

#[derive(uniffi::Record)]
pub struct EmojiStatusOptionDto {
    pub document_id: i64,
    pub collectible_id: Option<i64>,
    pub until: Option<i32>,
}

#[derive(uniffi::Record)]
pub struct ProfileMusicTrackDto {
    pub document_id: i64,
    pub title: String,
    pub performer: String,
    pub duration: i32,
}

#[derive(uniffi::Record)]
pub struct AccountUsernameDto {
    pub username: String,
    pub active: bool,
    pub editable: bool,
}

#[derive(uniffi::Record)]
pub struct SelfProfileExtrasDto {
    pub birthday_day: Option<i32>,
    pub birthday_month: Option<i32>,
    pub birthday_year: Option<i32>,
    pub personal_channel_id: Option<i64>,
    pub personal_channel_title: Option<String>,
    pub saved_music: Option<ProfileMusicTrackDto>,
    pub emoji_status_document_id: Option<i64>,
    pub emoji_status_collectible_id: Option<i64>,
    pub name_color: Option<i32>,
    pub name_background_emoji_id: Option<i64>,
    pub name_collectible_accent_color: Option<i32>,
    pub profile_color: Option<i32>,
    pub profile_background_emoji_id: Option<i64>,
    pub profile_collectible_accent_color: Option<i32>,
    pub usernames: Vec<AccountUsernameDto>,
}

fn invoke<Req, Res>(state: &mut ClientState, request: Req) -> Result<Res, MtprotoError>
where
    Req: TlEncode + Boxed + Clone,
    Res: BoxedDecode,
{
    call_with_migrate(state, |state| {
        invoke_api(&mut state.snapshot, state.api_id, request.clone())
    })
}

fn bool_value(value: Bool, method: &str) -> Result<bool, MtprotoError> {
    match value {
        Bool::BoolTrue(_) => Ok(true),
        Bool::BoolFalse(_) => Err(MtprotoError::Message(format!("{method} returned false"))),
    }
}

fn bool_box(value: bool) -> Box<Bool> {
    if value {
        Box::new(Bool::BoolTrue(BoolTrueConstructor {}))
    } else {
        Box::new(Bool::BoolFalse(BoolFalseConstructor {}))
    }
}

fn true_box() -> Box<True> {
    Box::new(True::True(TrueConstructor {}))
}

fn input_document(id: i64, access_hash: i64, file_reference: Vec<u8>) -> Box<InputDocument> {
    Box::new(InputDocument::InputDocument(InputDocumentConstructor {
        id,
        access_hash,
        file_reference,
    }))
}

fn indexed_input_document(
    state: &ClientState,
    document_id: i64,
) -> Option<Box<InputDocument>> {
    let media = state.media.get(&(document_id, 0))?;
    match &media.location {
        MediaLocation::Document {
            id,
            access_hash,
            file_reference,
            ..
        } if *id == document_id => Some(input_document(*id, *access_hash, file_reference.clone())),
        _ => None,
    }
}

fn document_input(doc: &mono_proto::latest::api::DocumentConstructor) -> Box<InputDocument> {
    input_document(doc.id, doc.access_hash, doc.file_reference.clone())
}

pub(crate) fn index_document(state: &mut ClientState, doc: &mono_proto::latest::api::DocumentConstructor) {
    insert_media(
        &mut state.media,
        (doc.id, 0),
        media_ref_from_document(doc),
    );
}

fn sticker_alt(doc: &mono_proto::latest::api::DocumentConstructor) -> String {
    for attribute in vector_boxed_items(doc.attributes.as_ref()) {
        if let DocumentAttribute::DocumentAttributeSticker(sticker) = attribute {
            return sticker.alt.clone();
        }
    }
    String::new()
}

pub(crate) fn music_track(doc: &mono_proto::latest::api::DocumentConstructor) -> ProfileMusicTrackDto {
    let mut title = String::new();
    let mut performer = String::new();
    let mut duration = 0;
    for attribute in vector_boxed_items(doc.attributes.as_ref()) {
        match attribute {
            DocumentAttribute::DocumentAttributeAudio(audio) => {
                duration = audio.duration;
                if let Some(value) = &audio.title {
                    title = value.clone();
                }
                if let Some(value) = &audio.performer {
                    performer = value.clone();
                }
            }
            DocumentAttribute::DocumentAttributeFilename(file) if title.is_empty() => {
                title = file.file_name.clone();
            }
            _ => {}
        }
    }
    ProfileMusicTrackDto {
        document_id: doc.id,
        title,
        performer,
        duration,
    }
}

/// Documents from a `messages.search` in Saved Messages for one media filter,
/// indexed so a later save/fave call can resolve the `InputDocument`.
fn saved_messages_documents(
    state: &mut ClientState,
    filter: mono_proto::latest::api::MessagesFilter,
    limit: i32,
) -> Result<Vec<mono_proto::latest::api::DocumentConstructor>, MtprotoError> {
    let response: MessagesMessages = invoke(
        state,
        MessagesSearchRequest {
            flags: 0,
            peer: Box::new(InputPeer::InputPeerSelf(InputPeerSelfConstructor {})),
            q: String::new(),
            from_id: None,
            saved_peer_id: None,
            saved_reaction: None,
            top_msg_id: None,
            filter: Box::new(filter),
            min_date: 0,
            max_date: 0,
            offset_id: 0,
            add_offset: 0,
            limit,
            max_id: 0,
            min_id: 0,
            hash: 0,
        },
    )?;
    let messages = match &response {
        MessagesMessages::MessagesMessages(body) => &body.messages,
        MessagesMessages::MessagesMessagesSlice(body) => &body.messages,
        MessagesMessages::MessagesChannelMessages(body) => &body.messages,
        MessagesMessages::MessagesMessagesNotModified(_) => return Ok(Vec::new()),
    };
    let mut out = Vec::new();
    for message in vector_boxed_items(messages.as_ref()) {
        let Message::Message(message) = message else {
            continue;
        };
        let Some(media) = &message.media else {
            continue;
        };
        if let MessageMedia::MessageMediaDocument(media) = media.as_ref() {
            if let Some(document) = &media.document {
                if let Document::Document(doc) = document.as_ref() {
                    if !out.iter().any(|seen: &mono_proto::latest::api::DocumentConstructor| seen.id == doc.id) {
                        out.push(doc.clone());
                    }
                }
            }
        }
    }
    for doc in &out {
        index_document(state, doc);
    }
    if !out.is_empty() {
        persist(state)?;
    }
    Ok(out)
}

/// GIF documents in Saved Messages that can be added to Saved GIFs.
#[uniffi::export]
pub fn get_gif_candidates(handle: u64) -> Result<Vec<SavedGifDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let docs = saved_messages_documents(
            state,
            mono_proto::latest::api::MessagesFilter::InputMessagesFilterGif(
                mono_proto::latest::api::InputMessagesFilterGifConstructor {},
            ),
            100,
        )?;
        Ok(docs
            .iter()
            .map(|doc| {
                let media = media_ref_from_document(doc);
                let metrics = document_metrics(doc);
                SavedGifDto {
                    document_id: doc.id,
                    cache_key: media.cache_key,
                    thumb_cache_key: media.thumb_cache_key,
                    width: metrics.width,
                    height: metrics.height,
                    size: media.file_size,
                }
            })
            .collect())
    })
}

/// `messages.saveGif`: save (`unsave = false`) or remove a Saved GIF.
#[uniffi::export]
pub fn set_saved_gif(handle: u64, document_id: i64, unsave: bool) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let input = match indexed_input_document(state, document_id) {
            Some(input) => input,
            None if unsave => {
                // The panel may not have loaded this session; fetch the saved
                // list once to recover the document identity.
                let response: MessagesSavedGifs = invoke(
                    state,
                    MessagesGetSavedGifsRequest { hash: 0 },
                )?;
                let mut found = None;
                if let MessagesSavedGifs::MessagesSavedGifs(body) = &response {
                    for doc in vector_boxed_items(body.gifs.as_ref()) {
                        if let Document::Document(doc) = doc {
                            let mut media = media_ref_from_document(doc);
                            media.refresh_source = Some(MediaRefreshSource::SavedGifs);
                            insert_media(&mut state.media, (doc.id, 0), media);
                            if doc.id == document_id {
                                found = Some(document_input(doc));
                            }
                        }
                    }
                }
                found.ok_or_else(|| {
                    MtprotoError::Message("GIF is not in Saved GIFs".into())
                })?
            }
            None => {
                return Err(MtprotoError::Message(
                    "GIF document is unavailable; open Saved Messages GIFs first".into(),
                ));
            }
        };
        let response: Bool = invoke(
            state,
            MessagesSaveGifRequest {
                id: input,
                unsave: bool_box(unsave),
            },
        )?;
        bool_value(response, "messages.saveGif")
    })
}

fn pack_dto(set: &mono_proto::latest::api::StickerSetConstructor, previews: Vec<i64>) -> StickerPackDto {
    StickerPackDto {
        id: set.id,
        access_hash: set.access_hash,
        title: set.title.clone(),
        short_name: set.short_name.clone(),
        count: set.count,
        is_emoji: set.emojis.is_some(),
        preview_document_ids: previews,
    }
}

/// A Premium sticker carries its full-screen effect as a `videoSize` of
/// `type=f` on the sticker document (https://core.telegram.org/api/stickers).
fn is_premium_sticker(doc: &mono_proto::latest::api::DocumentConstructor) -> bool {
    let Some(video_thumbs) = doc.video_thumbs.as_ref() else {
        return false;
    };
    vector_boxed_items(video_thumbs.as_ref()).any(|thumb| match thumb {
        VideoSize::VideoSize(size) => size.type_ == "f",
        _ => false,
    })
}

/// Index the cover documents of one covered set so their preview ids are
/// downloadable; without this the ids named by `covered_pack` have no
/// native file location and every preview download fails.
fn index_covered_documents(state: &mut ClientState, covered: &StickerSetCovered) {
    match covered {
        StickerSetCovered::StickerSetCovered(body) => {
            if let Document::Document(doc) = body.cover.as_ref() {
                index_document(state, doc);
            }
        }
        StickerSetCovered::StickerSetMultiCovered(body) => {
            for doc in vector_boxed_items(body.covers.as_ref()) {
                if let Document::Document(doc) = doc {
                    index_document(state, doc);
                }
            }
        }
        StickerSetCovered::StickerSetFullCovered(body) => {
            for doc in vector_boxed_items(body.documents.as_ref()) {
                if let Document::Document(doc) = doc {
                    index_document(state, doc);
                }
            }
        }
        StickerSetCovered::StickerSetNoCovered(_) => {}
    }
}

fn covered_pack(covered: &StickerSetCovered) -> ManagedStickerPackDto {
    let (set, previews, premium) = match covered {
        StickerSetCovered::StickerSetCovered(body) => {
            let StickerSet::StickerSet(set) = body.set.as_ref();
            let (previews, premium) = match body.cover.as_ref() {
                Document::Document(doc) => (vec![doc.id], is_premium_sticker(doc)),
                Document::DocumentEmpty(_) => (Vec::new(), false),
            };
            (set, previews, premium)
        }
        StickerSetCovered::StickerSetMultiCovered(body) => {
            let StickerSet::StickerSet(set) = body.set.as_ref();
            let docs: Vec<_> = vector_boxed_items(body.covers.as_ref())
                .filter_map(|doc| match doc {
                    Document::Document(doc) => Some(doc),
                    Document::DocumentEmpty(_) => None,
                })
                .collect();
            let premium = docs.iter().any(|doc| is_premium_sticker(doc));
            (set, docs.iter().map(|doc| doc.id).collect(), premium)
        }
        StickerSetCovered::StickerSetFullCovered(body) => {
            let StickerSet::StickerSet(set) = body.set.as_ref();
            let docs: Vec<_> = vector_boxed_items(body.documents.as_ref())
                .filter_map(|doc| match doc {
                    Document::Document(doc) => Some(doc),
                    Document::DocumentEmpty(_) => None,
                })
                .collect();
            let premium = docs.iter().any(|doc| is_premium_sticker(doc));
            (set, docs.iter().map(|doc| doc.id).collect(), premium)
        }
        StickerSetCovered::StickerSetNoCovered(body) => {
            let StickerSet::StickerSet(set) = body.set.as_ref();
            (set, Vec::new(), false)
        }
    };
    let mut previews = previews;
    if previews.is_empty() {
        if let Some(id) = set.thumb_document_id {
            previews.push(id);
        }
    }
    ManagedStickerPackDto {
        archived: set.archived.is_some(),
        installed: set.installed_date.is_some(),
        premium,
        pack: pack_dto(set, previews),
    }
}

fn input_sticker_set(set_id: i64, access_hash: i64) -> Box<InputStickerSet> {
    Box::new(InputStickerSet::InputStickerSetId(
        InputStickerSetIdConstructor {
            id: set_id,
            access_hash,
        },
    ))
}

fn sticker_set_detail(
    state: &mut ClientState,
    set_id: i64,
    access_hash: i64,
) -> Result<StickerPackDetailDto, MtprotoError> {
    let response: MessagesStickerSet = invoke(
        state,
        MessagesGetStickerSetRequest {
            stickerset: input_sticker_set(set_id, access_hash),
            hash: 0,
        },
    )?;
    let MessagesStickerSet::MessagesStickerSet(pack) = response else {
        return Err(MtprotoError::Message("sticker set not modified".into()));
    };
    let StickerSet::StickerSet(set) = pack.set.as_ref();
    let mut previews = Vec::new();
    let mut premium = Vec::new();
    for boxed in vector_items(pack.documents.as_ref()) {
        let Document::Document(doc) = boxed.as_ref() else {
            continue;
        };
        if !previews.contains(&doc.id) {
            previews.push(doc.id);
        }
        if is_premium_sticker(doc) && !premium.contains(&doc.id) {
            premium.push(doc.id);
        }
        index_document(state, doc);
    }
    if previews.is_empty() {
        if let Some(id) = set.thumb_document_id {
            previews.push(id);
        }
        for row in vector_boxed_items(pack.packs.as_ref()) {
            let TlStickerPack::StickerPack(row) = row;
            for id in vector_items(row.documents.as_ref()).iter().copied() {
                if !previews.contains(&id) {
                    previews.push(id);
                }
            }
        }
    }
    Ok(StickerPackDetailDto {
        id: set.id,
        access_hash: set.access_hash,
        title: set.title.clone(),
        short_name: set.short_name.clone(),
        count: set.count,
        is_emoji: set.emojis.is_some(),
        preview_document_ids: previews,
        premium_document_ids: premium,
    })
}

/// `messages.getStickerSet`, with Premium sticker documents named.
#[uniffi::export]
pub fn get_sticker_set(
    handle: u64,
    set_id: i64,
    access_hash: i64,
) -> Result<StickerPackDetailDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let dto = sticker_set_detail(state, set_id, access_hash)?;
        // Pack documents are the only file locations for stickers that have no message id.
        persist(state)?;
        Ok(dto)
    })
}

/// The sticker set one document belongs to (`messages.getStickerSet`).
#[uniffi::export]
pub fn get_sticker_pack(
    handle: u64,
    document_id: i64,
) -> Result<StickerPackDetailDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let indexed = state.media.values().find_map(|item| match &item.location {
            MediaLocation::Document { id, .. } if *id == document_id => {
                match (item.sticker_set_id, item.sticker_set_access_hash) {
                    (Some(id), Some(hash)) => Some((id, hash)),
                    _ => None,
                }
            }
            _ => None,
        });
        let (set_id, access_hash) = match indexed {
            Some(pair) => pair,
            None => {
                let fetched = call_with_migrate(state, |state| {
                    fetch_custom_emoji(&mut state.snapshot, state.api_id, document_id)
                })?;
                match (fetched.sticker_set_id, fetched.sticker_set_access_hash) {
                    (Some(id), Some(hash)) => (id, hash),
                    _ => {
                        return Err(MtprotoError::Message(
                            "document has no sticker set".into(),
                        ));
                    }
                }
            }
        };
        let dto = sticker_set_detail(state, set_id, access_hash)?;
        persist(state)?;
        Ok(dto)
    })
}

/// `messages.getStickers` suggestions for one emoticon, Premium named.
#[uniffi::export]
pub fn get_stickers(
    handle: u64,
    emoticon: String,
    hash: i64,
) -> Result<StickerSuggestionListDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesStickers = invoke(
            state,
            MessagesGetStickersRequest { emoticon, hash },
        )?;
        match response {
            MessagesStickers::MessagesStickersNotModified(_) => Ok(StickerSuggestionListDto {
                hash,
                not_modified: true,
                document_ids: Vec::new(),
                premium_document_ids: Vec::new(),
            }),
            MessagesStickers::MessagesStickers(body) => {
                let mut document_ids = Vec::new();
                let mut premium_document_ids = Vec::new();
                for boxed in vector_items(body.stickers.as_ref()) {
                    let Document::Document(doc) = boxed.as_ref() else {
                        continue;
                    };
                    if !document_ids.contains(&doc.id) {
                        document_ids.push(doc.id);
                    }
                    if is_premium_sticker(doc) && !premium_document_ids.contains(&doc.id) {
                        premium_document_ids.push(doc.id);
                    }
                    index_document(state, doc);
                }
                Ok(StickerSuggestionListDto {
                    hash: body.hash,
                    not_modified: false,
                    document_ids,
                    premium_document_ids,
                })
            }
        }
    })
}

/// `messages.installStickerSet`; `archived` installs straight into the archive.
#[uniffi::export]
pub fn install_sticker_set(
    handle: u64,
    set_id: i64,
    access_hash: i64,
    archived: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesStickerSetInstallResult = invoke(
            state,
            MessagesInstallStickerSetRequest {
                stickerset: input_sticker_set(set_id, access_hash),
                archived: bool_box(archived),
            },
        )?;
        match response {
            MessagesStickerSetInstallResult::MessagesStickerSetInstallResultSuccess(_) => Ok(true),
            MessagesStickerSetInstallResult::MessagesStickerSetInstallResultArchive(body) => {
                let titles: Vec<String> = vector_boxed_items(body.sets.as_ref())
                    .map(|covered| covered_pack(covered).pack.title)
                    .collect();
                Err(MtprotoError::Message(format!(
                    "sticker pack limit reached; archive one of: {}",
                    titles.join(", ")
                )))
            }
        }
    })
}

/// `messages.uninstallStickerSet`.
#[uniffi::export]
pub fn uninstall_sticker_set(
    handle: u64,
    set_id: i64,
    access_hash: i64,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = invoke(
            state,
            MessagesUninstallStickerSetRequest {
                stickerset: input_sticker_set(set_id, access_hash),
            },
        )?;
        bool_value(response, "messages.uninstallStickerSet")
    })
}

/// `messages.toggleStickerSets` with exactly one of archive/unarchive.
#[uniffi::export]
pub fn set_sticker_set_archived(
    handle: u64,
    set_id: i64,
    access_hash: i64,
    archived: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let flags = if archived {
            MessagesToggleStickerSetsRequest::ARCHIVE_FLAG
        } else {
            MessagesToggleStickerSetsRequest::UNARCHIVE_FLAG
        };
        let response: Bool = invoke(
            state,
            MessagesToggleStickerSetsRequest {
                flags,
                uninstall: None,
                archive: archived.then(true_box),
                unarchive: (!archived).then(true_box),
                stickersets: Box::new(Vector::Vector(VectorConstructor {
                    field_0: 1,
                    field_1: vec![input_sticker_set(set_id, access_hash)],
                })),
            },
        )?;
        bool_value(response, "messages.toggleStickerSets")
    })
}

/// `messages.getFeaturedStickers` (trending packs).
#[uniffi::export]
pub fn get_trending_sticker_sets(
    handle: u64,
) -> Result<Vec<ManagedStickerPackDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesFeaturedStickers = invoke(
            state,
            MessagesGetFeaturedStickersRequest { hash: 0 },
        )?;
        match response {
            MessagesFeaturedStickers::MessagesFeaturedStickers(body) => {
                let sets: Vec<_> = vector_boxed_items(body.sets.as_ref()).collect();
                for covered in sets.iter().copied() {
                    index_covered_documents(state, covered);
                }
                persist(state)?;
                Ok(sets.into_iter().map(covered_pack).collect())
            }
            MessagesFeaturedStickers::MessagesFeaturedStickersNotModified(_) => Ok(Vec::new()),
        }
    })
}

/// `messages.getArchivedStickers`, paging by the last set id until the
/// server-reported count is collected.
#[uniffi::export]
pub fn get_archived_sticker_sets(
    handle: u64,
) -> Result<Vec<ManagedStickerPackDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut out: Vec<ManagedStickerPackDto> = Vec::new();
        let mut offset_id = 0i64;
        for _ in 0..20 {
            let response: MessagesArchivedStickers = invoke(
                state,
                MessagesGetArchivedStickersRequest {
                    flags: 0,
                    masks: None,
                    emojis: None,
                    offset_id,
                    limit: 100,
                },
            )?;
            let MessagesArchivedStickers::MessagesArchivedStickers(body) = response;
            let sets: Vec<_> = vector_boxed_items(body.sets.as_ref()).collect();
            for covered in sets.iter().copied() {
                index_covered_documents(state, covered);
            }
            persist(state)?;
            let page: Vec<ManagedStickerPackDto> =
                sets.into_iter().map(covered_pack).collect();
            if page.is_empty() {
                break;
            }
            offset_id = page.last().map(|row| row.pack.id).unwrap_or(0);
            let total = body.count.max(0) as usize;
            out.extend(page);
            if out.len() >= total {
                break;
            }
        }
        Ok(out)
    })
}

/// `messages.getFavedStickers`; documents are indexed for unfave.
#[uniffi::export]
pub fn get_favorite_stickers(handle: u64) -> Result<Vec<FavoriteStickerDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesFavedStickers = invoke(
            state,
            MessagesGetFavedStickersRequest { hash: 0 },
        )?;
        let mut out = Vec::new();
        if let MessagesFavedStickers::MessagesFavedStickers(body) = &response {
            for doc in vector_boxed_items(body.stickers.as_ref()) {
                if let Document::Document(doc) = doc {
                    index_document(state, doc);
                    out.push(FavoriteStickerDto {
                        document_id: doc.id,
                        alt: sticker_alt(doc),
                        premium: is_premium_sticker(doc),
                    });
                }
            }
        }
        if !out.is_empty() {
            persist(state)?;
        }
        Ok(out)
    })
}

/// Sticker documents in Saved Messages that can be added to favorites.
#[uniffi::export]
pub fn get_sticker_candidates(handle: u64) -> Result<Vec<FavoriteStickerDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let docs = saved_messages_documents(
            state,
            mono_proto::latest::api::MessagesFilter::InputMessagesFilterDocument(
                mono_proto::latest::api::InputMessagesFilterDocumentConstructor {},
            ),
            100,
        )?;
        Ok(docs
            .iter()
            .filter(|doc| !sticker_alt(doc).is_empty() || doc.mime_type.contains("webp") || doc.mime_type.contains("tgs") || doc.mime_type.contains("webm"))
            .map(|doc| FavoriteStickerDto {
                document_id: doc.id,
                alt: sticker_alt(doc),
                premium: is_premium_sticker(doc),
            })
            .collect())
    })
}

/// `messages.faveSticker`: favorite (`unfave = false`) or unfavorite a sticker.
#[uniffi::export]
pub fn set_favorite_sticker(
    handle: u64,
    document_id: i64,
    unfave: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let input = indexed_input_document(state, document_id).ok_or_else(|| {
            MtprotoError::Message(
                "sticker document is unavailable; open the sticker list first".into(),
            )
        })?;
        let response: Bool = invoke(
            state,
            MessagesFaveStickerRequest {
                id: input,
                unfave: bool_box(unfave),
            },
        )?;
        bool_value(response, "messages.faveSticker")
    })
}

fn emoji_status_option(status: &EmojiStatus) -> Option<EmojiStatusOptionDto> {
    match status {
        EmojiStatus::EmojiStatusEmpty(_) => None,
        EmojiStatus::EmojiStatus(body) => Some(EmojiStatusOptionDto {
            document_id: body.document_id,
            collectible_id: None,
            until: body.until,
        }),
        EmojiStatus::EmojiStatusCollectible(body) => Some(EmojiStatusOptionDto {
            document_id: body.document_id,
            collectible_id: Some(body.collectible_id),
            until: body.until,
        }),
        EmojiStatus::InputEmojiStatusCollectible(_) => None,
    }
}

fn emoji_statuses(
    response: mono_proto::latest::api::AccountEmojiStatuses,
) -> Vec<EmojiStatusOptionDto> {
    match response {
        mono_proto::latest::api::AccountEmojiStatuses::AccountEmojiStatuses(body) => {
            vector_boxed_items(body.statuses.as_ref())
                .filter_map(emoji_status_option)
                .collect()
        }
        mono_proto::latest::api::AccountEmojiStatuses::AccountEmojiStatusesNotModified(_) => {
            Vec::new()
        }
    }
}

/// Default + recent + collectible emoji statuses the account can pick from.
#[uniffi::export]
pub fn get_emoji_status_options(
    handle: u64,
) -> Result<Vec<EmojiStatusOptionDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut out: Vec<EmojiStatusOptionDto> = Vec::new();
        let mut push = |rows: Vec<EmojiStatusOptionDto>| {
            for row in rows {
                if !out.iter().any(|seen| {
                    seen.document_id == row.document_id
                        && seen.collectible_id == row.collectible_id
                }) {
                    out.push(row);
                }
            }
        };
        let recent: mono_proto::latest::api::AccountEmojiStatuses = invoke(
            state,
            AccountGetRecentEmojiStatusesRequest { hash: 0 },
        )?;
        push(emoji_statuses(recent));
        let default: mono_proto::latest::api::AccountEmojiStatuses = invoke(
            state,
            AccountGetDefaultEmojiStatusesRequest { hash: 0 },
        )?;
        push(emoji_statuses(default));
        let collectible: mono_proto::latest::api::AccountEmojiStatuses = invoke(
            state,
            AccountGetCollectibleEmojiStatusesRequest { hash: 0 },
        )?;
        push(emoji_statuses(collectible));
        Ok(out)
    })
}

/// `account.updateEmojiStatus`; `document_id = 0` clears the status.
/// A collectible status is sent as `inputEmojiStatusCollectible`, keyed by
/// collectible id with its expiry preserved.
#[uniffi::export]
pub fn set_emoji_status(
    handle: u64,
    document_id: i64,
    collectible_id: Option<i64>,
    until: Option<i32>,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let status = if document_id == 0 {
            EmojiStatus::EmojiStatusEmpty(EmojiStatusEmptyConstructor {})
        } else if let Some(collectible_id) = collectible_id {
            EmojiStatus::InputEmojiStatusCollectible(
                InputEmojiStatusCollectibleConstructor {
                    flags: if until.is_some() {
                        InputEmojiStatusCollectibleConstructor::UNTIL_FLAG
                    } else {
                        0
                    },
                    collectible_id,
                    until,
                },
            )
        } else {
            EmojiStatus::EmojiStatus(EmojiStatusConstructor {
                flags: if until.is_some() {
                    EmojiStatusConstructor::UNTIL_FLAG
                } else {
                    0
                },
                document_id,
                until,
            })
        };
        let response: Bool = invoke(
            state,
            AccountUpdateEmojiStatusRequest {
                emoji_status: Box::new(status),
            },
        )?;
        bool_value(response, "account.updateEmojiStatus")
    })
}

/// Palette color id, background emoji id, and collectible accent RGB are
/// separate values: a collectible accent is an RGB color, never a palette id.
fn peer_color_parts(
    color: Option<&PeerColor>,
) -> (Option<i32>, Option<i64>, Option<i32>) {
    match color {
        Some(PeerColor::PeerColor(body)) => (body.color, body.background_emoji_id, None),
        Some(PeerColor::PeerColorCollectible(body)) => {
            (None, Some(body.background_emoji_id), Some(body.accent_color))
        }
        Some(PeerColor::InputPeerColorCollectible(_)) | None => (None, None, None),
    }
}

/// Editable self-profile extras from `users.getFullUser(inputUserSelf)`.
#[uniffi::export]
pub fn get_self_profile_extras(handle: u64) -> Result<SelfProfileExtrasDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: UsersUserFull = invoke(
            state,
            UsersGetFullUserRequest {
                id: Box::new(InputUser::InputUserSelf(InputUserSelfConstructor {})),
            },
        )?;
        let UsersUserFull::UsersUserFull(full) = response;
        let mono_proto::latest::api::UserFull::UserFull(info) = full.full_user.as_ref();
        let self_id = info.id;
        let birthday = info.birthday.as_deref().map(|value| match value {
            Birthday::Birthday(body) => (body.day, body.month, body.year),
        });
        let personal_channel_title = info.personal_channel_id.and_then(|channel_id| {
            vector_boxed_items(full.chats.as_ref()).find_map(|chat| match chat {
                Chat::Channel(channel) if channel.id == channel_id => {
                    Some(channel.title.clone())
                }
                _ => None,
            })
        });
        let saved_music = info.saved_music.as_deref().and_then(|document| match document {
            Document::Document(doc) => {
                index_document(state, doc);
                Some(music_track(doc))
            }
            Document::DocumentEmpty(_) => None,
        });
        let mut emoji_status_document_id = None;
        let mut emoji_status_collectible_id = None;
        let mut name_color = None;
        let mut name_background_emoji_id = None;
        let mut name_collectible_accent_color = None;
        let mut profile_color = None;
        let mut profile_background_emoji_id = None;
        let mut profile_collectible_accent_color = None;
        let mut usernames = Vec::new();
        for user in vector_boxed_items(full.users.as_ref()) {
            let User::User(user) = user else { continue };
            if user.id != self_id {
                continue;
            }
            if let Some(status) = user.emoji_status.as_deref() {
                if let Some(option) = emoji_status_option(status) {
                    emoji_status_document_id = Some(option.document_id);
                    emoji_status_collectible_id = option.collectible_id;
                }
            }
            (name_color, name_background_emoji_id, name_collectible_accent_color) =
                peer_color_parts(user.color.as_deref());
            (
                profile_color,
                profile_background_emoji_id,
                profile_collectible_accent_color,
            ) = peer_color_parts(user.profile_color.as_deref());
            if let Some(rows) = &user.usernames {
                for row in vector_boxed_items(rows.as_ref()) {
                    let mono_proto::latest::api::Username::Username(row) = row;
                    usernames.push(AccountUsernameDto {
                        username: row.username.clone(),
                        active: row.active.is_some(),
                        editable: row.editable.is_some(),
                    });
                }
            }
        }
        if saved_music.is_some() {
            persist(state)?;
        }
        Ok(SelfProfileExtrasDto {
            birthday_day: birthday.map(|value| value.0),
            birthday_month: birthday.map(|value| value.1),
            birthday_year: birthday.and_then(|value| value.2),
            personal_channel_id: info.personal_channel_id,
            personal_channel_title,
            saved_music,
            emoji_status_document_id,
            emoji_status_collectible_id,
            name_color,
            name_background_emoji_id,
            name_collectible_accent_color,
            profile_color,
            profile_background_emoji_id,
            profile_collectible_accent_color,
            usernames,
        })
    })
}

/// `account.updateBirthday`; `day = 0` clears the birthday.
#[uniffi::export]
pub fn set_birthday(
    handle: u64,
    day: i32,
    month: i32,
    year: Option<i32>,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let (flags, birthday) = if day == 0 {
            (0, None)
        } else {
            (
                AccountUpdateBirthdayRequest::BIRTHDAY_FLAG,
                Some(Box::new(Birthday::Birthday(BirthdayConstructor {
                    flags: if year.is_some() {
                        BirthdayConstructor::YEAR_FLAG
                    } else {
                        0
                    },
                    day,
                    month,
                    year,
                }))),
            )
        };
        let response: Bool = invoke(
            state,
            AccountUpdateBirthdayRequest { flags, birthday },
        )?;
        bool_value(response, "account.updateBirthday")
    })
}

/// `account.updatePersonalChannel`; `channel_id = 0` clears it. The channel
/// must be a broadcast channel owned by the account; the server validates.
#[uniffi::export]
pub fn set_personal_channel(handle: u64, channel_id: i64) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let channel = if channel_id == 0 {
            InputChannel::InputChannelEmpty(InputChannelEmptyConstructor {})
        } else {
            let cached = require_usable_peer(&state.peers, channel_id)?;
            if cached.kind != PeerKind::Channel {
                return Err(MtprotoError::Message(
                    "personal channel must be a channel".into(),
                ));
            }
            InputChannel::InputChannel(InputChannelConstructor {
                channel_id: cached.id,
                access_hash: cached.access_hash,
            })
        };
        let response: Bool = invoke(
            state,
            AccountUpdatePersonalChannelRequest {
                channel: Box::new(channel),
            },
        )?;
        bool_value(response, "account.updatePersonalChannel")
    })
}

/// Audio documents in Saved Messages that can be saved as profile music.
#[uniffi::export]
pub fn get_music_candidates(handle: u64) -> Result<Vec<ProfileMusicTrackDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let docs = saved_messages_documents(
            state,
            mono_proto::latest::api::MessagesFilter::InputMessagesFilterMusic(
                mono_proto::latest::api::InputMessagesFilterMusicConstructor {},
            ),
            100,
        )?;
        Ok(docs.iter().map(music_track).collect())
    })
}

/// `account.saveMusic`: save (`unsave = false`) or remove profile music.
#[uniffi::export]
pub fn set_profile_music(
    handle: u64,
    document_id: i64,
    unsave: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let input = indexed_input_document(state, document_id).ok_or_else(|| {
            MtprotoError::Message(
                "music document is unavailable; open the music list first".into(),
            )
        })?;
        let response: Bool = invoke(
            state,
            AccountSaveMusicRequest {
                flags: if unsave {
                    AccountSaveMusicRequest::UNSAVE_FLAG
                } else {
                    0
                },
                unsave: unsave.then(true_box),
                id: input,
                after_id: None,
            },
        )?;
        bool_value(response, "account.saveMusic")
    })
}

/// `account.updateColor` for the name color (`for_profile = false`) or the
/// profile color (`for_profile = true`); `color = None` resets to default.
#[uniffi::export]
pub fn set_profile_color(
    handle: u64,
    for_profile: bool,
    color: Option<i32>,
    background_emoji_id: Option<i64>,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut flags = 0;
        if for_profile {
            flags |= AccountUpdateColorRequest::FOR_PROFILE_FLAG;
        }
        let peer_color = color.map(|color| {
            flags |= AccountUpdateColorRequest::COLOR_FLAG;
            let mut color_flags = PeerColorConstructor::COLOR_FLAG;
            if background_emoji_id.is_some() {
                color_flags |= PeerColorConstructor::BACKGROUND_EMOJI_ID_FLAG;
            }
            Box::new(PeerColor::PeerColor(PeerColorConstructor {
                flags: color_flags,
                color: Some(color),
                background_emoji_id,
            }))
        });
        let response: Bool = invoke(
            state,
            AccountUpdateColorRequest {
                flags,
                for_profile: for_profile.then(true_box),
                color: peer_color,
            },
        )?;
        bool_value(response, "account.updateColor")
    })
}

/// `account.getDefaultBackgroundEmojis`: custom emoji ids offered as
/// name/profile color backgrounds.
#[uniffi::export]
pub fn get_default_background_emojis(handle: u64) -> Result<Vec<i64>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: mono_proto::latest::api::EmojiList = invoke(
            state,
            AccountGetDefaultBackgroundEmojisRequest { hash: 0 },
        )?;
        match response {
            mono_proto::latest::api::EmojiList::EmojiList(body) => Ok(
                mono_proto_types::peers::vector_items(body.document_id.as_ref()).to_vec(),
            ),
            mono_proto::latest::api::EmojiList::EmojiListNotModified(_) => Ok(Vec::new()),
        }
    })
}

/// `account.toggleUsername` for a collectible username.
#[uniffi::export]
pub fn set_username_active(
    handle: u64,
    username: String,
    active: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = invoke(
            state,
            AccountToggleUsernameRequest {
                username,
                active: bool_box(active),
            },
        )?;
        bool_value(response, "account.toggleUsername")
    })
}

/// `account.reorderUsernames` with the full username order.
#[uniffi::export]
pub fn reorder_usernames(handle: u64, order: Vec<String>) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let count = order.len() as u32;
        let response: Bool = invoke(
            state,
            AccountReorderUsernamesRequest {
                order: Box::new(Vector::Vector(VectorConstructor {
                    field_0: count,
                    field_1: order,
                })),
            },
        )?;
        bool_value(response, "account.reorderUsernames")
    })
}

/// `photos.uploadProfilePhoto` with a video instead of a still photo,
/// mirroring the vendored still-photo upload staging.
#[uniffi::export]
pub fn upload_self_profile_video(
    handle: u64,
    item: UploadItemDto,
) -> Result<(), MtprotoError> {
    let client = mono_proto_client::registry::get_client(handle)?;
    let (api_id, user_id) = {
        let data = client.data.lock();
        let user_id = data.user_id.ok_or_else(expired_session_lease)?;
        (data.api_id, user_id)
    };
    let staging = mono_proto_client::dispatch::save_items_with(
        &client,
        api_id,
        std::slice::from_ref(&item),
        |snapshot, batch| {
            mono_proto_runtime::rpc::with_rpc_timeout_secs(15, || {
                mono_proto_messages::upload_rpc::save_batch(snapshot, api_id, batch)
            })
        },
    )?;
    let staged = &staging[0];
    with_interactive_client_mut(handle, |state| {
        mono_proto_runtime::rpc::with_rpc_timeout_secs(12, || {
            call_with_migrate(state, |state| {
                if state.user_id != Some(user_id) {
                    return Err(expired_session_lease());
                }
                let file = mono_proto_messages::upload_rpc::staged_input_file(&item, staged);
                let PhotosPhoto::PhotosPhoto(result) = invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    PhotosUploadProfilePhotoRequest {
                        flags: PhotosUploadProfilePhotoRequest::VIDEO_FLAG,
                        fallback: None,
                        bot: None,
                        file: None,
                        video: Some(Box::new(file)),
                        video_start_ts: None,
                        video_emoji_markup: None,
                    },
                )?;
                let Photo::Photo(photo) = result.photo.as_ref() else {
                    return Err(MtprotoError::Message(
                        "Unexpected profile video response".into(),
                    ));
                };
                if let Some(avatar) = media_ref_from_photo(
                    result.photo.as_ref(),
                    avatar_cache_key(user_id, photo.id, false),
                ) {
                    index_avatar(&mut state.media, user_id, avatar);
                }
                Ok(())
            })
        })
    })
}

#[cfg(test)]
#[path = "../tests/unit/profile_extras_tests.rs"]
mod tests;
