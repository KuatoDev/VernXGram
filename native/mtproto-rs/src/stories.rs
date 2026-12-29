//! Stories (https://core.telegram.org/api/stories).
//!
//! The vendored client exposes no story entry points, so this lives in the
//! app layer, like `bot_menu` and `contacts`; the TL types (layer 233, the
//! `latest` module the native client is built against) and the client access
//! helpers it needs are public. Story media is kept in a process-local cache
//! keyed by (handle, peer, story) instead of the message media index, whose
//! (chat, message) keys would collide with real messages.

use std::collections::HashMap;
use std::path::Path;
use std::sync::Mutex;

use mono_proto::latest::api::{
    Bool, BoolFalseConstructor, BoolTrueConstructor, Chat, DocumentAttribute,
    DocumentAttributeFilenameConstructor, DocumentAttributeVideoConstructor, InputFile,
    InputMedia, InputMediaUploadedDocumentConstructor, InputMediaUploadedPhotoConstructor,
    InputPeer, InputPeerSelfConstructor, InputPrivacyRule,
    InputPrivacyValueAllowAllConstructor, InputPrivacyValueAllowCloseFriendsConstructor,
    InputPrivacyValueAllowContactsConstructor, InputPrivacyValueAllowUsersConstructor, InputReplyTo,
    InputReplyToStoryConstructor, InputUser, InputUserConstructor, MessageMedia,
    MessagesSendMessageRequest, PeerStories, PhoneGetGroupCallStreamRtmpUrlRequest,
    PhoneGroupCallStreamRtmpUrl, PrivacyRule, Reaction, ReactionEmojiConstructor,
    ReactionEmptyConstructor, StoriesAllStories, StoriesDeleteStoriesRequest,
    StoriesGetAllStoriesRequest, StoriesGetPeerStoriesRequest, StoriesGetPinnedStoriesRequest,
    StoriesGetStoriesArchiveRequest,
    StoriesPeerStories, StoriesReadStoriesRequest, StoriesSendReactionRequest,
    StoriesSendStoryRequest, StoriesStartLiveRequest, StoriesStories, StoriesTogglePinnedRequest,
    StoryItem, StoryItemConstructor, True, TrueConstructor, Update, Updates, User, Vector,
    VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::registry::get_client;
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_media::index::extract_from_media;
use mono_proto_media::location::MediaRef;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{
    PeerKind, input_peer_from_cached, peer_chat_id, require_usable_peer, vector_boxed_items,
    vector_items,
};

use crate::{
    LiveRtmpUrlDto, MtprotoError, PeerStoriesDto, StoriesFeedDto, StoryArchiveDto, StoryDto,
};

static STORY_MEDIA: Mutex<Option<HashMap<(u64, i64, i32), MediaRef>>> = Mutex::new(None);

fn remember_media(handle: u64, peer_id: i64, story_id: i32, media: MediaRef) {
    if let Ok(mut guard) = STORY_MEDIA.lock() {
        let map = guard.get_or_insert_with(HashMap::new);
        if map.len() > 512 {
            map.clear();
        }
        map.insert((handle, peer_id, story_id), media);
    }
}

fn cached_media(handle: u64, peer_id: i64, story_id: i32) -> Option<MediaRef> {
    STORY_MEDIA
        .lock()
        .ok()
        .and_then(|guard| guard.as_ref().and_then(|map| map.get(&(handle, peer_id, story_id)).cloned()))
}

fn boxed_vector<T>(items: Vec<Box<T>>) -> Box<Vector<Box<T>>> {
    Box::new(Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items,
    }))
}

fn int_vector(items: Vec<i32>) -> Box<Vector<i32>> {
    Box::new(Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items,
    }))
}

fn true_flag() -> Option<Box<True>> {
    Some(Box::new(True::True(TrueConstructor {})))
}

fn random_id() -> i64 {
    use std::collections::hash_map::DefaultHasher;
    use std::hash::{Hash, Hasher};
    let mut hasher = DefaultHasher::new();
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0)
        .hash(&mut hasher);
    std::process::id().hash(&mut hasher);
    let value = hasher.finish() as i64;
    if value == 0 { 1 } else { value }
}

/// `peer_id` 0 means the signed-in account itself (`inputPeerSelf`).
pub(crate) fn input_peer(state: &ClientState, peer_id: i64) -> Result<InputPeer, MtprotoError> {
    if peer_id == 0 || Some(peer_id) == state.user_id {
        return Ok(InputPeer::InputPeerSelf(InputPeerSelfConstructor {}));
    }
    Ok(input_peer_from_cached(require_usable_peer(
        &state.peers,
        peer_id,
    )?))
}

fn privacy_rules(
    state: &ClientState,
    privacy: &str,
    selected_peer_ids: &[i64],
) -> Result<Box<Vector<Box<InputPrivacyRule>>>, MtprotoError> {
    let rule = match privacy {
        "everyone" => InputPrivacyRule::InputPrivacyValueAllowAll(
            InputPrivacyValueAllowAllConstructor {},
        ),
        "contacts" => InputPrivacyRule::InputPrivacyValueAllowContacts(
            InputPrivacyValueAllowContactsConstructor {},
        ),
        "close_friends" => InputPrivacyRule::InputPrivacyValueAllowCloseFriends(
            InputPrivacyValueAllowCloseFriendsConstructor {},
        ),
        "selected" => {
            if selected_peer_ids.is_empty() {
                return Err(MtprotoError::Message(
                    "selected story privacy needs at least one contact".into(),
                ));
            }
            let mut users = Vec::with_capacity(selected_peer_ids.len());
            for peer_id in selected_peer_ids {
                let cached = require_usable_peer(&state.peers, *peer_id)?;
                if cached.kind != PeerKind::User {
                    return Err(MtprotoError::Message(
                        "selected story privacy only accepts users".into(),
                    ));
                }
                users.push(Box::new(InputUser::InputUser(InputUserConstructor {
                    user_id: cached.id,
                    access_hash: cached.access_hash,
                })));
            }
            InputPrivacyRule::InputPrivacyValueAllowUsers(InputPrivacyValueAllowUsersConstructor {
                users: boxed_vector(users),
            })
        }
        other => {
            return Err(MtprotoError::Message(format!(
                "unknown story privacy {other}"
            )));
        }
    };
    Ok(boxed_vector(vec![Box::new(rule)]))
}

fn privacy_name(item: &StoryItemConstructor) -> String {
    let Some(rules) = item.privacy.as_ref() else {
        return String::new();
    };
    for rule in vector_boxed_items(rules) {
        return match rule {
            PrivacyRule::PrivacyValueAllowAll(_) => "everyone".into(),
            PrivacyRule::PrivacyValueAllowContacts(_) => "contacts".into(),
            PrivacyRule::PrivacyValueAllowCloseFriends(_) => "close_friends".into(),
            PrivacyRule::PrivacyValueAllowUsers(_) => "selected".into(),
            _ => String::new(),
        };
    }
    String::new()
}

pub(crate) fn story_dto(handle: u64, peer_id: i64, item: &StoryItem) -> Option<StoryDto> {
    let StoryItem::StoryItem(body) = item else {
        return None;
    };
    let (media_kind, width, height, duration, live_call_id, live_call_access_hash) =
        match body.media.as_ref() {
            MessageMedia::MessageMediaVideoStream(stream) => {
                let (id, access_hash) = match stream.call.as_ref() {
                    mono_proto::latest::api::InputGroupCall::InputGroupCall(call) => {
                        (call.id, call.access_hash)
                    }
                    _ => (0, 0),
                };
                ("live".to_string(), 0, 0, 0, id, access_hash)
            }
            media => match extract_from_media(media) {
                Some((media_ref, metrics)) => {
                    remember_media(handle, peer_id, body.id, media_ref.clone());
                    (
                        media_ref.kind.clone(),
                        metrics.width.unwrap_or(0),
                        metrics.height.unwrap_or(0),
                        metrics.duration.unwrap_or(0),
                        0,
                        0,
                    )
                }
                None => ("unsupported".to_string(), 0, 0, 0, 0, 0),
            },
        };
    let (views_count, reactions_count) = match body.views.as_ref() {
        Some(views) => {
            let mono_proto::latest::api::StoryViews::StoryViews(views) = views.as_ref();
            (views.views_count, views.reactions_count.unwrap_or(0))
        }
        None => (0, 0),
    };
    let sent_reaction = match body.sent_reaction.as_deref() {
        Some(Reaction::ReactionEmoji(reaction)) => Some(reaction.emoticon.clone()),
        _ => None,
    };
    Some(StoryDto {
        peer_id,
        story_id: body.id,
        date: body.date,
        expire_date: body.expire_date,
        caption: body.caption.clone(),
        media_kind,
        width,
        height,
        duration,
        views_count,
        reactions_count,
        sent_reaction,
        pinned: body.pinned.is_some(),
        public: body.public.is_some(),
        close_friends: body.close_friends.is_some(),
        out: body.out.is_some(),
        privacy: privacy_name(body),
        live_call_id,
        live_call_access_hash,
    })
}

fn peer_title(
    peer_id: i64,
    users: &[Box<User>],
    chats: &[Box<Chat>],
) -> (String, Option<String>) {
    for user in users {
        if let User::User(user) = user.as_ref()
            && user.id == peer_id
        {
            let title = [user.first_name.as_deref(), user.last_name.as_deref()]
                .into_iter()
                .flatten()
                .filter(|part| !part.is_empty())
                .collect::<Vec<_>>()
                .join(" ");
            return (title, user.username.clone());
        }
    }
    for chat in chats {
        match chat.as_ref() {
            Chat::Chat(chat) if -chat.id == peer_id => return (chat.title.clone(), None),
            Chat::Channel(channel)
                if mono_proto_types::peers::chat_id_for_channel(channel.id) == peer_id =>
            {
                return (channel.title.clone(), channel.username.clone());
            }
            _ => {}
        }
    }
    (String::new(), None)
}

fn peer_stories_dto(
    handle: u64,
    peer_stories: &PeerStories,
    users: &[Box<User>],
    chats: &[Box<Chat>],
) -> PeerStoriesDto {
    let PeerStories::PeerStories(body) = peer_stories;
    let peer_id = peer_chat_id(&body.peer);
    let (title, username) = peer_title(peer_id, users, chats);
    PeerStoriesDto {
        peer_id,
        title,
        username,
        max_read_id: body.max_read_id.unwrap_or(0),
        stories: vector_boxed_items(&body.stories)
            .filter_map(|item| story_dto(handle, peer_id, item))
            .collect(),
    }
}

/// Cache access hashes from a stories response so later per-peer calls
/// (read, reaction, reply) can build an `InputPeer`.
pub(crate) fn cache_peers(state: &mut ClientState, users: &[Box<User>], chats: &[Box<Chat>]) {
    let peers = state.peers.make_mut();
    for user in users {
        if let User::User(user) = user.as_ref()
            && let Some(access_hash) = user.access_hash
        {
            mono_proto_types::peers::upsert_cached_peer(
                peers,
                user.id,
                PeerKind::User,
                user.id,
                access_hash,
                user.min.is_some(),
            );
        }
    }
    for chat in chats {
        if let Chat::Channel(channel) = chat.as_ref()
            && let Some(access_hash) = channel.access_hash
        {
            mono_proto_types::peers::upsert_cached_peer(
                peers,
                mono_proto_types::peers::chat_id_for_channel(channel.id),
                PeerKind::Channel,
                channel.id,
                access_hash,
                channel.min.is_some(),
            );
        }
    }
}

pub fn get_all_stories(
    handle: u64,
    state_token: Option<String>,
    hidden: bool,
) -> Result<StoriesFeedDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut flags = 0;
        if state_token.is_some() {
            flags |= StoriesGetAllStoriesRequest::NEXT_FLAG;
        }
        if hidden {
            flags |= StoriesGetAllStoriesRequest::HIDDEN_FLAG;
        }
        if state_token.is_some() {
            flags |= StoriesGetAllStoriesRequest::STATE_FLAG;
        }
        let response: StoriesAllStories = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesGetAllStoriesRequest {
                    flags,
                    next: state_token.as_ref().and_then(|_| true_flag()),
                    hidden: if hidden { true_flag() } else { None },
                    state: state_token.clone(),
                },
            )
        })?;
        match response {
            StoriesAllStories::StoriesAllStoriesNotModified(_) => Ok(StoriesFeedDto {
                state: state_token.unwrap_or_default(),
                has_more: false,
                peers: Vec::new(),
            }),
            StoriesAllStories::StoriesAllStories(body) => {
                let users = vector_items(&body.users).to_vec();
                let chats = vector_items(&body.chats).to_vec();
                cache_peers(state, &users, &chats);
                Ok(StoriesFeedDto {
                    state: body.state.clone(),
                    has_more: body.has_more.is_some(),
                    peers: vector_boxed_items(&body.peer_stories)
                        .map(|peer_stories| peer_stories_dto(handle, peer_stories, &users, &chats))
                        .collect(),
                })
            }
        }
    })
}

pub fn get_peer_stories(handle: u64, peer_id: i64) -> Result<PeerStoriesDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let response: StoriesPeerStories = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesGetPeerStoriesRequest {
                    peer: Box::new(peer.clone()),
                },
            )
        })?;
        let StoriesPeerStories::StoriesPeerStories(body) = response;
        let users = vector_items(&body.users).to_vec();
        let chats = vector_items(&body.chats).to_vec();
        cache_peers(state, &users, &chats);
        Ok(peer_stories_dto(handle, &body.stories, &users, &chats))
    })
}

pub fn read_stories(handle: u64, peer_id: i64, max_id: i32) -> Result<Vec<i32>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let response: Vector<i32> = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesReadStoriesRequest {
                    peer: Box::new(peer.clone()),
                    max_id,
                },
            )
        })?;
        Ok(vector_items(&response).to_vec())
    })
}

pub fn download_story_media(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    dest_path: String,
) -> Result<String, MtprotoError> {
    if cached_media(handle, peer_id, story_id).is_none() {
        // Cold cache (process restart): refetch the peer's stories, which
        // repopulates the media cache, then retry once.
        let _ = get_peer_stories(handle, peer_id)?;
    }
    let media = cached_media(handle, peer_id, story_id).ok_or_else(|| {
        MtprotoError::Message(format!("no downloadable media for story {story_id}"))
    })?;
    let client = get_client(handle)?;
    let (api_id, home) = with_client_mut(handle, |state| {
        ensure_ready(state)?;
        Ok((state.api_id, state.snapshot.clone()))
    })?;
    mono_proto_client::media_download::download_media_on_lane(
        handle,
        &client,
        &home,
        api_id,
        &media,
        Path::new(&dest_path),
    )
}

#[allow(clippy::too_many_arguments)]
pub fn send_story(
    handle: u64,
    peer_id: i64,
    path: String,
    kind: String,
    mime_type: String,
    file_name: String,
    caption: String,
    privacy: String,
    selected_peer_ids: Vec<i64>,
    period: i32,
    pinned: bool,
    noforwards: bool,
    width: i32,
    height: i32,
    duration: i32,
) -> Result<StoryDto, MtprotoError> {
    if kind != "photo" && kind != "video" {
        return Err(MtprotoError::Message(format!(
            "story media kind must be photo or video, got {kind}"
        )));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        input_peer(state, peer_id)?;
        privacy_rules(state, &privacy, &selected_peer_ids)?;
        Ok(())
    })?;
    let item = mono_proto_client::UploadItemDto {
        path,
        kind: kind.clone(),
        mime_type: mime_type.clone(),
        file_name: file_name.clone(),
        caption: caption.clone(),
        entities_json: None,
        duration,
        width,
        height,
        random_id: random_id(),
        spoiler: false,
        ttl_seconds: None,
    };
    let client = get_client(handle)?;
    let api_id = client.data.lock().api_id;
    let staging = mono_proto_client::dispatch::save_items(&client, api_id, std::slice::from_ref(&item))?;
    let input_file: InputFile =
        mono_proto_messages::upload_rpc::staged_input_file(&item, &staging[0]);
    let media = if kind == "photo" {
        InputMedia::InputMediaUploadedPhoto(InputMediaUploadedPhotoConstructor {
            flags: 0,
            spoiler: None,
            live_photo: None,
            file: Box::new(input_file),
            stickers: None,
            ttl_seconds: None,
            video: None,
        })
    } else {
        let attributes = vec![
            Box::new(DocumentAttribute::DocumentAttributeFilename(
                DocumentAttributeFilenameConstructor {
                    file_name: if file_name.is_empty() {
                        "story.mp4".into()
                    } else {
                        file_name.clone()
                    },
                },
            )),
            Box::new(DocumentAttribute::DocumentAttributeVideo(
                DocumentAttributeVideoConstructor {
                    flags: DocumentAttributeVideoConstructor::SUPPORTS_STREAMING_FLAG,
                    round_message: None,
                    supports_streaming: true_flag(),
                    nosound: None,
                    duration: f64::from(duration.max(0)),
                    w: width.max(0),
                    h: height.max(0),
                    preload_prefix_size: None,
                    video_start_ts: None,
                    video_codec: None,
                },
            )),
        ];
        InputMedia::InputMediaUploadedDocument(InputMediaUploadedDocumentConstructor {
            flags: 0,
            nosound_video: None,
            force_file: None,
            spoiler: None,
            file: Box::new(input_file),
            thumb: None,
            mime_type: if mime_type.is_empty() {
                "video/mp4".into()
            } else {
                mime_type.clone()
            },
            attributes: boxed_vector(attributes),
            stickers: None,
            video_cover: None,
            video_timestamp: None,
            ttl_seconds: None,
        })
    };
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let rules = privacy_rules(state, &privacy, &selected_peer_ids)?;
        let mut flags = 0;
        if pinned {
            flags |= StoriesSendStoryRequest::PINNED_FLAG;
        }
        if noforwards {
            flags |= StoriesSendStoryRequest::NOFORWARDS_FLAG;
        }
        if !caption.is_empty() {
            flags |= StoriesSendStoryRequest::CAPTION_FLAG;
        }
        if period > 0 {
            flags |= StoriesSendStoryRequest::PERIOD_FLAG;
        }
        let request = StoriesSendStoryRequest {
            flags,
            pinned: if pinned { true_flag() } else { None },
            noforwards: if noforwards { true_flag() } else { None },
            fwd_modified: None,
            peer: Box::new(peer),
            media: Box::new(media),
            media_areas: None,
            caption: if caption.is_empty() {
                None
            } else {
                Some(caption.clone())
            },
            entities: None,
            privacy_rules: rules,
            random_id: item.random_id,
            period: if period > 0 { Some(period) } else { None },
            fwd_from_id: None,
            fwd_from_story: None,
            albums: None,
            music: None,
        };
        let updates: Updates = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, request.clone())
        })?;
        story_from_updates(handle, state, peer_id, &updates)
    })
}

fn story_from_updates(
    handle: u64,
    state: &mut ClientState,
    peer_id: i64,
    updates: &Updates,
) -> Result<StoryDto, MtprotoError> {
    mono_proto_client::management::cache_response_peers(state, updates);
    let (update_list, users, chats) = match updates {
        Updates::Updates(body) => (
            vector_items(&body.updates).to_vec(),
            vector_items(&body.users).to_vec(),
            vector_items(&body.chats).to_vec(),
        ),
        Updates::UpdatesCombined(body) => (
            vector_items(&body.updates).to_vec(),
            vector_items(&body.users).to_vec(),
            vector_items(&body.chats).to_vec(),
        ),
        _ => (Vec::new(), Vec::new(), Vec::new()),
    };
    cache_peers(state, &users, &chats);
    for update in &update_list {
        if let Update::UpdateStory(body) = update.as_ref() {
            let owner = peer_chat_id(&body.peer);
            if let Some(dto) = story_dto(handle, owner, &body.story) {
                return Ok(dto);
            }
        }
    }
    Err(MtprotoError::Message(format!(
        "stories request for peer {peer_id} returned no updateStory"
    )))
}

pub fn send_story_reaction(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    emoticon: String,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let removing = emoticon.is_empty();
        let reaction = if removing {
            Reaction::ReactionEmpty(ReactionEmptyConstructor {})
        } else {
            Reaction::ReactionEmoji(ReactionEmojiConstructor { emoticon })
        };
        let request = StoriesSendReactionRequest {
            flags: if removing {
                0
            } else {
                StoriesSendReactionRequest::ADD_TO_RECENT_FLAG
            },
            add_to_recent: if removing { None } else { true_flag() },
            peer: Box::new(peer),
            story_id,
            reaction: Box::new(reaction),
        };
        let _updates: Updates = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, request.clone())
        })?;
        Ok(())
    })
}

pub fn reply_to_story(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    text: String,
) -> Result<(), MtprotoError> {
    if text.trim().is_empty() {
        return Err(MtprotoError::Message("story reply text is empty".into()));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let mut flags = 0;
        flags |= MessagesSendMessageRequest::REPLY_TO_FLAG;
        let request = MessagesSendMessageRequest {
            flags,
            no_webpage: None,
            silent: None,
            background: None,
            clear_draft: None,
            noforwards: None,
            update_stickersets_order: None,
            invert_media: None,
            allow_paid_floodskip: None,
            peer: Box::new(peer.clone()),
            reply_to: Some(Box::new(InputReplyTo::InputReplyToStory(
                InputReplyToStoryConstructor {
                    peer: Box::new(peer),
                    story_id,
                },
            ))),
            message: text,
            random_id: random_id(),
            reply_markup: None,
            entities: None,
            schedule_date: None,
            schedule_repeat_period: None,
            send_as: None,
            quick_reply_shortcut: None,
            effect: None,
            allow_paid_stars: None,
            suggested_post: None,
            rich_message: None,
        };
        let _updates: Updates = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, request.clone())
        })?;
        Ok(())
    })
}

pub fn get_stories_archive(
    handle: u64,
    peer_id: i64,
    offset_id: i32,
    limit: i32,
) -> Result<StoryArchiveDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let owner = if peer_id == 0 {
            state.user_id.unwrap_or(0)
        } else {
            peer_id
        };
        let response: StoriesStories = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesGetStoriesArchiveRequest {
                    peer: Box::new(peer.clone()),
                    offset_id,
                    limit: limit.clamp(1, 100),
                },
            )
        })?;
        let StoriesStories::StoriesStories(body) = response;
        let users = vector_items(&body.users).to_vec();
        let chats = vector_items(&body.chats).to_vec();
        cache_peers(state, &users, &chats);
        Ok(StoryArchiveDto {
            count: body.count,
            stories: vector_boxed_items(&body.stories)
                .filter_map(|item| story_dto(handle, owner, item))
                .collect(),
        })
    })
}

pub fn delete_stories(
    handle: u64,
    peer_id: i64,
    ids: Vec<i32>,
) -> Result<Vec<i32>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let response: Vector<i32> = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesDeleteStoriesRequest {
                    peer: Box::new(peer.clone()),
                    id: int_vector(ids.clone()),
                },
            )
        })?;
        Ok(vector_items(&response).to_vec())
    })
}

pub fn toggle_story_pinned(
    handle: u64,
    peer_id: i64,
    ids: Vec<i32>,
    pinned: bool,
) -> Result<Vec<i32>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let response: Vector<i32> = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                StoriesTogglePinnedRequest {
                    peer: Box::new(peer.clone()),
                    id: int_vector(ids.clone()),
                    pinned: Box::new(if pinned {
                        Bool::BoolTrue(BoolTrueConstructor {})
                    } else {
                        Bool::BoolFalse(BoolFalseConstructor {})
                    }),
                },
            )
        })?;
        Ok(vector_items(&response).to_vec())
    })
}

#[allow(clippy::too_many_arguments)]
pub fn start_live_story(
    handle: u64,
    peer_id: i64,
    caption: String,
    privacy: String,
    selected_peer_ids: Vec<i64>,
    rtmp_stream: bool,
    messages_enabled: bool,
) -> Result<StoryDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let rules = privacy_rules(state, &privacy, &selected_peer_ids)?;
        let mut flags = StoriesStartLiveRequest::MESSAGES_ENABLED_FLAG;
        if rtmp_stream {
            flags |= StoriesStartLiveRequest::RTMP_STREAM_FLAG;
        }
        if !caption.is_empty() {
            flags |= StoriesStartLiveRequest::CAPTION_FLAG;
        }
        let request = StoriesStartLiveRequest {
            flags,
            pinned: None,
            noforwards: None,
            rtmp_stream: if rtmp_stream { true_flag() } else { None },
            peer: Box::new(peer),
            caption: if caption.is_empty() {
                None
            } else {
                Some(caption.clone())
            },
            entities: None,
            privacy_rules: rules,
            random_id: random_id(),
            messages_enabled: Some(Box::new(if messages_enabled {
                Bool::BoolTrue(BoolTrueConstructor {})
            } else {
                Bool::BoolFalse(BoolFalseConstructor {})
            })),
            send_paid_messages_stars: None,
        };
        let updates: Updates = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, request.clone())
        })?;
        story_from_updates(handle, state, peer_id, &updates)
    })
}

pub fn get_live_story_rtmp_url(
    handle: u64,
    peer_id: i64,
) -> Result<LiveRtmpUrlDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let request = PhoneGetGroupCallStreamRtmpUrlRequest {
            flags: PhoneGetGroupCallStreamRtmpUrlRequest::LIVE_STORY_FLAG,
            live_story: true_flag(),
            peer: Box::new(peer),
            revoke: Box::new(Bool::BoolFalse(BoolFalseConstructor {})),
        };
        let response: PhoneGroupCallStreamRtmpUrl = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, request.clone())
        })?;
        let PhoneGroupCallStreamRtmpUrl::PhoneGroupCallStreamRtmpUrl(body) = response;
        Ok(LiveRtmpUrlDto {
            url: body.url,
            key: body.key,
        })
    })
}

/// Stories of one album on a peer profile. There is no dedicated album
/// contents RPC; album membership rides on `storyItem.albums` of the
/// pinned stories, so this pages `stories.getPinnedStories` and filters.
pub fn get_album_stories(
    handle: u64,
    peer_id: i64,
    album_id: i32,
) -> Result<Vec<StoryDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let peer = input_peer(state, peer_id)?;
        let owner = if peer_id == 0 {
            state.user_id.unwrap_or(0)
        } else {
            peer_id
        };
        let mut offset_id = 0;
        let mut album_stories = Vec::new();
        for _ in 0..10 {
            let response: StoriesStories = call_with_migrate(state, |state| {
                invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    StoriesGetPinnedStoriesRequest {
                        peer: Box::new(peer.clone()),
                        offset_id,
                        limit: 100,
                    },
                )
            })?;
            let StoriesStories::StoriesStories(body) = response;
            let users = vector_items(&body.users).to_vec();
            let chats = vector_items(&body.chats).to_vec();
            cache_peers(state, &users, &chats);
            let items: Vec<&StoryItem> = vector_boxed_items(&body.stories).collect();
            if items.is_empty() {
                break;
            }
            let mut last_id = offset_id;
            for item in &items {
                if let StoryItem::StoryItem(story) = item {
                    last_id = story.id;
                    let in_album = story
                        .albums
                        .as_deref()
                        .map(|albums| vector_items(albums).contains(&album_id))
                        .unwrap_or(false);
                    if in_album {
                        if let Some(dto) = story_dto(handle, owner, item) {
                            album_stories.push(dto);
                        }
                    }
                }
            }
            if items.len() < 100 || last_id == offset_id {
                break;
            }
            offset_id = last_id;
        }
        Ok(album_stories)
    })
}
