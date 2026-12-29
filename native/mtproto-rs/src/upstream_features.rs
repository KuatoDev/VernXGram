//! UniFFI surface for the upstream mono-rs feature APIs (stories views,
//! story albums, Saved Messages sublists, archive unread count, cloud
//! password hint) plus peer profile music.
//!
//! The vendor client owns the RPCs; this module only maps its DTOs onto
//! UniFFI records. Peer profile music is the exception: saving a track
//! (`account.saveMusic`) needs the document file reference, which the
//! vendor `get_saved_music` DTO does not carry, so the read runs here over
//! `users.getSavedMusic` and indexes each document, which is what the
//! existing `set_profile_music` export resolves.

use mono_proto::latest::api::{
    Document, InputUser, InputUserConstructor, InputUserSelfConstructor, UsersGetSavedMusicRequest,
    UsersSavedMusic,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{require_usable_peer, vector_boxed_items};

use crate::{HistoryPageDto, MtprotoError, ProfileMusicTrackDto, StoryDto};

/// One viewer of an own story (`stories.getStoryViewsList`).
#[derive(uniffi::Record)]
pub struct StoryViewerDto {
    pub user_id: i64,
    pub date: i32,
    /// Emoticon of the viewer's reaction, empty for a custom-emoji reaction
    /// or no reaction.
    pub reaction_emoticon: Option<String>,
    pub reaction_document_id: i64,
    pub blocked: bool,
    pub title: Option<String>,
    pub username: Option<String>,
    /// `avatar:{peer}:{photo}[:video]` cache key for the viewer poster.
    pub avatar_cache_key: Option<String>,
}

#[derive(uniffi::Record)]
pub struct StoryViewsListDto {
    pub count: i32,
    pub views_count: i32,
    pub forwards_count: i32,
    pub reactions_count: i32,
    pub viewers: Vec<StoryViewerDto>,
    pub next_offset: Option<String>,
}

/// Viewers of one own story, paged by `offset` (empty for the first page).
/// `peer_id` 0 means the signed-in account itself.
#[uniffi::export]
pub fn get_story_views_list(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    offset: String,
    limit: i32,
    just_contacts: bool,
    reactions_first: bool,
    forwards_first: bool,
) -> Result<StoryViewsListDto, MtprotoError> {
    let page = mono_proto_client::stories::get_story_views_list(
        handle,
        peer_id,
        story_id,
        &offset,
        limit,
        just_contacts,
        reactions_first,
        forwards_first,
        None,
    )?;
    Ok(StoryViewsListDto {
        count: page.count,
        views_count: page.views_count,
        forwards_count: page.forwards_count,
        reactions_count: page.reactions_count,
        viewers: page
            .viewers
            .into_iter()
            .map(|viewer| StoryViewerDto {
                user_id: viewer.user_id,
                date: viewer.date,
                reaction_emoticon: viewer
                    .reaction
                    .as_ref()
                    .map(|reaction| reaction.emoticon.clone())
                    .filter(|emoticon| !emoticon.is_empty()),
                reaction_document_id: viewer
                    .reaction
                    .map(|reaction| reaction.document_id)
                    .unwrap_or(0),
                blocked: viewer.blocked,
                title: viewer.title,
                username: viewer.username,
                avatar_cache_key: viewer.avatar_cache_key,
            })
            .collect(),
        next_offset: page.next_offset,
    })
}

/// One story album on a peer profile (`stories.getAlbums`).
#[derive(uniffi::Record)]
pub struct StoryAlbumDto {
    pub id: i32,
    pub title: String,
    pub icon_photo_id: Option<i64>,
}

#[uniffi::export]
pub fn get_story_albums(
    handle: u64,
    peer_id: i64,
) -> Result<Vec<StoryAlbumDto>, MtprotoError> {
    let albums = mono_proto_client::profile_extras::get_story_albums(handle, peer_id)?;
    Ok(albums
        .into_iter()
        .map(|album| StoryAlbumDto {
            id: album.id,
            title: album.title,
            icon_photo_id: album.icon_photo_id,
        })
        .collect())
}

/// Saved-music tracks on a peer profile (`users.getSavedMusic`).
/// `peer_id` 0 means the signed-in account itself. Documents are indexed
/// so `set_profile_music` can save or remove a listed track.
#[uniffi::export]
pub fn get_peer_profile_music(
    handle: u64,
    peer_id: i64,
    offset: i32,
    limit: i32,
) -> Result<Vec<ProfileMusicTrackDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let input = if peer_id == 0 || Some(peer_id) == state.user_id {
            InputUser::InputUserSelf(InputUserSelfConstructor {})
        } else {
            let cached = require_usable_peer(&state.peers, peer_id)?;
            InputUser::InputUser(InputUserConstructor {
                user_id: cached.id,
                access_hash: cached.access_hash,
            })
        };
        let response: UsersSavedMusic = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                UsersGetSavedMusicRequest {
                    id: Box::new(input.clone()),
                    offset: offset.max(0),
                    limit: limit.clamp(1, 100),
                    hash: 0,
                },
            )
        })?;
        let UsersSavedMusic::UsersSavedMusic(page) = response else {
            return Ok(Vec::new());
        };
        let mut tracks = Vec::new();
        for doc in vector_boxed_items(&page.documents) {
            let Document::Document(doc) = doc else {
                continue;
            };
            crate::profile_extras::index_document(state, doc);
            tracks.push(crate::profile_extras::music_track(doc));
        }
        Ok(tracks)
    })
}

/// One Saved Messages sublist (`messages.getSavedDialogs`).
#[derive(uniffi::Record)]
pub struct SavedDialogDto {
    pub peer_id: i64,
    pub title: String,
    pub pinned: bool,
    pub top_message: i32,
    pub top_message_date: i32,
    pub unread_count: i32,
    pub last_message_preview: Option<String>,
    pub avatar_cache_key: Option<String>,
}

#[derive(uniffi::Record)]
pub struct SavedDialogsPageDto {
    pub count: i32,
    pub dialogs: Vec<SavedDialogDto>,
    /// Pagination cursor; `has_next` is false on the last page.
    pub has_next: bool,
    pub next_offset_date: i32,
    pub next_offset_id: i32,
    pub next_offset_peer_id: i64,
    pub not_modified: bool,
}

fn saved_page(
    page: mono_proto_types::dto::SavedDialogsPageDto,
) -> SavedDialogsPageDto {
    let cursor = page.next_cursor;
    SavedDialogsPageDto {
        count: page.count,
        dialogs: page
            .dialogs
            .into_iter()
            .map(|dialog| SavedDialogDto {
                peer_id: dialog.peer_id,
                title: dialog.title,
                pinned: dialog.pinned,
                top_message: dialog.top_message,
                top_message_date: dialog.top_message_date,
                unread_count: dialog.unread_count,
                last_message_preview: dialog.last_message_preview,
                avatar_cache_key: dialog.avatar_cache_key,
            })
            .collect(),
        has_next: cursor.is_some(),
        next_offset_date: cursor.as_ref().map(|c| c.offset_date).unwrap_or(0),
        next_offset_id: cursor.as_ref().map(|c| c.offset_id).unwrap_or(0),
        next_offset_peer_id: cursor.map(|c| c.offset_peer_id).unwrap_or(0),
        not_modified: page.not_modified,
    }
}

/// Saved Messages sublists, paged by the cursor of the previous page
/// (all-zero cursor for the first page).
#[uniffi::export]
pub fn get_saved_dialogs(
    handle: u64,
    offset_date: i32,
    offset_id: i32,
    offset_peer_id: i64,
    limit: i32,
) -> Result<SavedDialogsPageDto, MtprotoError> {
    let page = mono_proto_client::dispatch::get_saved_dialogs(
        handle,
        None,
        offset_date,
        offset_id,
        offset_peer_id,
        limit,
    )?;
    Ok(saved_page(page))
}

/// History of one Saved Messages sublist peer.
#[uniffi::export]
pub fn get_saved_history(
    handle: u64,
    peer_id: i64,
    limit: i32,
    offset_id: i32,
) -> Result<HistoryPageDto, MtprotoError> {
    let page = mono_proto_client::dispatch::get_saved_history(
        handle,
        None,
        peer_id,
        limit,
        offset_id,
        0,
        0,
    )?;
    Ok(HistoryPageDto::from(page))
}

#[uniffi::export]
pub fn toggle_saved_dialog_pin(
    handle: u64,
    peer_id: i64,
    pinned: bool,
) -> Result<bool, MtprotoError> {
    mono_proto_client::dispatch::toggle_saved_dialog_pin(handle, peer_id, pinned)
}

/// Reorders pinned Saved Messages sublists to `peer_ids` order.
#[uniffi::export]
pub fn reorder_pinned_saved_dialogs(
    handle: u64,
    peer_ids: Vec<i64>,
) -> Result<bool, MtprotoError> {
    mono_proto_client::dispatch::reorder_pinned_saved_dialogs(handle, &peer_ids, false)
}

/// Deletes the whole Saved Messages sublist history of one peer.
#[uniffi::export]
pub fn delete_saved_history(handle: u64, peer_id: i64) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::delete_saved_history(handle, peer_id)
}

/// Unread archived chats as reported by the server `dialogFolder` entry;
/// `None` when the server did not report it (never a fabricated zero).
#[uniffi::export]
pub fn get_archive_unread_chats(handle: u64) -> Result<Option<i32>, MtprotoError> {
    mono_proto_client::dispatch::get_archive_unread_chats(handle)
}

/// Cloud password hint for the 2FA login step; `None` when unset.
#[uniffi::export]
pub fn get_password_hint(handle: u64) -> Result<Option<String>, MtprotoError> {
    mono_proto_client::auth::get_password_hint(handle)
}

/// Stories inside one album of a peer profile.
#[uniffi::export]
pub fn get_album_stories(
    handle: u64,
    peer_id: i64,
    album_id: i32,
) -> Result<Vec<StoryDto>, MtprotoError> {
    crate::stories::get_album_stories(handle, peer_id, album_id)
}
