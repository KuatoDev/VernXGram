//! People Nearby and sponsored messages.
//!
//! People Nearby is `contacts.getLocated`
//! (https://core.telegram.org/method/contacts.getLocated): the caller sends
//! the device's real geo point, the server answers with `updatePeerLocated`
//! inside `Updates`, listing nearby users and geo groups with distances.
//! Passing `self_expires` also makes this account discoverable for that many
//! seconds; `0` stops being discoverable. The server is the only source of
//! nearby peers and distances; nothing is invented locally.
//!
//! Sponsored messages are `messages.getSponsoredMessages`
//! (https://core.telegram.org/method/messages.getSponsoredMessages), served
//! only for eligible public channels; an ineligible peer (private channel,
//! group, user, or a Premium account with ads off) yields no sponsored
//! messages. Views and clicks are reported back with
//! `messages.viewSponsoredMessage` / `messages.clickSponsoredMessage` as the
//! API requires.
//!
//! Like `contacts` and `bot_menu`, this lives in the app layer because the
//! vendored client exposes no entry point for these methods; the TL request
//! types and the client access helpers it needs are public.

use mono_proto::latest::api::{
    Bool, ChannelsSponsoredMessageReportResult, Chat, ContactsGetLocatedRequest, Document,
    DocumentAttribute, HelpGetPeerColorsRequest, HelpPeerColorOption, HelpPeerColorSet,
    HelpPeerColors, InputGeoPoint, InputGeoPointConstructor, MessageEntity, MessageMedia,
    MessageMediaDocumentConstructor, MessageMediaPhotoConstructor,
    MessagesClickSponsoredMessageRequest, MessagesGetSponsoredMessagesRequest,
    MessagesReportSponsoredMessageRequest, MessagesSponsoredMessages,
    MessagesViewSponsoredMessageRequest, Peer, PeerColor, PeerLocated, Photo, PhotoSize,
    SponsoredMessage, SponsoredMessageReportOption, True, TrueConstructor, Update, Updates, User,
    Username, Vector, WebPage,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_media::index::{extract_from_media, insert_media};
use mono_proto_media::thumbs::photo_size_type;
use mono_proto_messages::dialogs;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{
    input_peer_from_cached, peer_chat_id, require_usable_peer, vector_boxed_items, vector_items,
};

use std::collections::{HashMap, HashSet};

use crate::{
    MtprotoError, NearbyPeerDto, NearbyResultDto, SponsoredMessageDto, SponsoredMessagesDto,
    SponsoredReportOptionDto, SponsoredReportResultDto,
};

/// Largest inline JPEG (stripped/cached size) among photo sizes, if any.
fn inline_thumb(sizes: &Vector<Box<PhotoSize>>) -> Option<Vec<u8>> {
    vector_boxed_items(sizes)
        .filter_map(|size| photo_size_type(size))
        .filter_map(|(_, area, bytes, _, _)| bytes.map(|bytes| (area, bytes)))
        .max_by_key(|(area, _)| *area)
        .map(|(_, bytes)| bytes)
}

fn photo_thumb(photo: &Photo) -> Option<Vec<u8>> {
    match photo {
        Photo::Photo(body) => inline_thumb(&body.sizes),
        Photo::PhotoEmpty(_) => None,
    }
}

fn document_thumb(document: &Document) -> Option<Vec<u8>> {
    match document {
        Document::Document(body) => body.thumbs.as_deref().and_then(inline_thumb),
        Document::DocumentEmpty(_) => None,
    }
}

/// File name from a document, stripped of any path the server sent.
/// The name itself is the server's; only path separators and control
/// characters are removed so it can never escape a download directory.
fn sanitized_file_name(raw: &str) -> Option<String> {
    let base = raw.rsplit(['/', '\\']).next().unwrap_or(raw);
    let cleaned: String = base
        .chars()
        .filter(|ch| !ch.is_control())
        .collect::<String>()
        .trim()
        .trim_matches('.')
        .to_string();
    (!cleaned.is_empty()).then_some(cleaned)
}

/// Active entries from a `usernames` vector, in server order. Inactive
/// entries are not public names and stay out.
fn active_usernames(usernames: Option<&Vector<Box<Username>>>) -> Vec<String> {
    usernames
        .map(|usernames| {
            vector_boxed_items(usernames)
                .filter_map(|entry| {
                    let Username::Username(entry) = entry;
                    entry.active.as_ref().map(|_| entry.username.clone())
                })
                .collect()
        })
        .unwrap_or_default()
}

fn document_file_info(document: &Document) -> (Option<String>, Option<String>, bool) {
    match document {
        Document::Document(doc) => {
            let mut name = None;
            let mut nosound = false;
            for attr in vector_boxed_items(&doc.attributes) {
                match attr {
                    DocumentAttribute::DocumentAttributeFilename(file) => {
                        name = sanitized_file_name(&file.file_name);
                    }
                    DocumentAttribute::DocumentAttributeVideo(video) => {
                        nosound = video.nosound.is_some();
                    }
                    _ => {}
                }
            }
            (name, Some(doc.mime_type.clone()), nosound)
        }
        Document::DocumentEmpty(_) => (None, None, false),
    }
}

/// Synthetic media-index key for sponsored media, derived from the opaque
/// `random_id` plus a slot byte (0 = photo, 1 = media, 2 = webpage cover).
/// The range sits next to `i32::MIN`, far from real message ids and from
/// the scheduled-media negatives (`-1 - id`) the index also uses.
fn sponsored_media_key(random_id: &[u8], slot: u8) -> i32 {
    let mut hash: u32 = 0x811c_9dc5;
    for byte in random_id.iter().copied().chain([slot]) {
        hash ^= u32::from(byte);
        hash = hash.wrapping_mul(0x0100_0193);
    }
    i32::MIN + (hash & 0x3fff_ffff) as i32
}

/// Indexes sponsored photo/media into the shared media index so the existing
/// `download_message_media` path can fetch the full file with
/// `(channel peer id, synthetic key)`. Returns the key and the indexed kind.
/// Only real photo/document media indexes; a webpage without photo or
/// document is not media and indexes nothing.
fn index_sponsored_media(
    media_index: &mut mono_proto_media::location::MediaIndex,
    peer_id: i64,
    random_id: &[u8],
    slot: u8,
    media: &MessageMedia,
) -> Option<(i32, String)> {
    let (media_ref, _) = extract_from_media(media)?;
    let kind = media_ref.kind.clone();
    let key = sponsored_media_key(random_id, slot);
    insert_media(media_index, (peer_id, key), media_ref);
    Some((key, kind))
}

fn wrap_photo(photo: &Photo) -> MessageMedia {
    MessageMedia::MessageMediaPhoto(MessageMediaPhotoConstructor {
        flags: MessageMediaPhotoConstructor::PHOTO_FLAG,
        spoiler: None,
        live_photo: None,
        photo: Some(Box::new(photo.clone())),
        ttl_seconds: None,
        video: None,
    })
}

fn wrap_document(document: &Document) -> MessageMedia {
    MessageMedia::MessageMediaDocument(MessageMediaDocumentConstructor {
        flags: MessageMediaDocumentConstructor::DOCUMENT_FLAG,
        nopremium: None,
        spoiler: None,
        video: None,
        round: None,
        voice: None,
        document: Some(Box::new(document.clone())),
        alt_documents: None,
        video_cover: None,
        video_timestamp: None,
        ttl_seconds: None,
    })
}

/// Every `MessageEntity` kind in the schema, in the same JSON shape as
/// message entities (`kind`/`offset`/`length`/`url`/`text`). Unlike the
/// shared mapper this drops nothing: `ton_address`, `unknown`,
/// `mention_name` (user id in `url`) and `date` (epoch in `url`, format
/// flags in `text`) are carried so the UI can render or name them.
fn sponsored_entities_json(
    entities: Option<&Vector<Box<MessageEntity>>>,
) -> Option<String> {
    let entities = entities?;
    let mut rows = Vec::new();
    for entity in vector_boxed_items(entities) {
        let (kind, offset, length, url, text): (&str, i32, i32, Option<String>, Option<String>) =
            match entity {
                MessageEntity::MessageEntityUnknown(e) => {
                    ("unknown", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityMention(e) => {
                    ("mention", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityHashtag(e) => {
                    ("hashtag", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityBotCommand(e) => {
                    ("bot_command", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityUrl(e) => ("url", e.offset, e.length, None, None),
                MessageEntity::MessageEntityEmail(e) => {
                    ("email", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityBold(e) => ("bold", e.offset, e.length, None, None),
                MessageEntity::MessageEntityItalic(e) => {
                    ("italic", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityCode(e) => ("code", e.offset, e.length, None, None),
                MessageEntity::MessageEntityPre(e) => (
                    "pre",
                    e.offset,
                    e.length,
                    Some(e.language.clone()).filter(|s| !s.is_empty()),
                    None,
                ),
                MessageEntity::MessageEntityTextUrl(e) => {
                    ("text_url", e.offset, e.length, Some(e.url.clone()), None)
                }
                MessageEntity::MessageEntityMentionName(e) => (
                    "mention_name",
                    e.offset,
                    e.length,
                    Some(e.user_id.to_string()),
                    None,
                ),
                MessageEntity::InputMessageEntityMentionName(e) => (
                    "mention_name",
                    e.offset,
                    e.length,
                    None,
                    Some("input_mention_name".into()),
                ),
                MessageEntity::MessageEntityPhone(e) => {
                    ("phone", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityCashtag(e) => {
                    ("cashtag", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityUnderline(e) => {
                    ("underline", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityStrike(e) => {
                    ("strike", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityBankCard(e) => {
                    ("bank_card", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntitySpoiler(e) => {
                    ("spoiler", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityCustomEmoji(e) => (
                    "custom_emoji",
                    e.offset,
                    e.length,
                    Some(e.document_id.to_string()),
                    None,
                ),
                MessageEntity::MessageEntityBlockquote(e) => (
                    "blockquote",
                    e.offset,
                    e.length,
                    e.collapsed.as_ref().map(|_| "collapsed".to_string()),
                    None,
                ),
                MessageEntity::MessageEntityFormattedDate(e) => {
                    let mut flags = Vec::new();
                    if e.relative.is_some() {
                        flags.push("relative");
                    }
                    if e.short_time.is_some() {
                        flags.push("short_time");
                    }
                    if e.long_time.is_some() {
                        flags.push("long_time");
                    }
                    if e.short_date.is_some() {
                        flags.push("short_date");
                    }
                    if e.long_date.is_some() {
                        flags.push("long_date");
                    }
                    if e.day_of_week.is_some() {
                        flags.push("day_of_week");
                    }
                    (
                        "date",
                        e.offset,
                        e.length,
                        Some(e.date.to_string()),
                        Some(flags.join(",")),
                    )
                }
                MessageEntity::MessageEntityDiffInsert(e) => {
                    ("diff_insert", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityDiffReplace(e) => (
                    "diff_replace",
                    e.offset,
                    e.length,
                    None,
                    Some(e.old_text.clone()),
                ),
                MessageEntity::MessageEntityDiffDelete(e) => {
                    ("diff_delete", e.offset, e.length, None, None)
                }
                MessageEntity::MessageEntityTonAddress(e) => {
                    ("ton_address", e.offset, e.length, None, None)
                }
            };
        let mut row = serde_json::json!({
            "kind": kind,
            "offset": offset,
            "length": length,
        });
        if let Some(url) = url {
            row["url"] = serde_json::Value::String(url);
        }
        if let Some(text) = text {
            row["text"] = serde_json::Value::String(text);
        }
        rows.push(row);
    }
    if rows.is_empty() {
        None
    } else {
        serde_json::to_string(&rows).ok()
    }
}

/// Fetches nearby users and geo groups for a real device location.
///
/// `self_expires` is forwarded verbatim: `None` only reads, `Some(seconds)`
/// also publishes this account at the location for that long, `Some(0)`
/// stops publishing. Coordinates are validated, never substituted.
pub fn get_nearby_peers(
    handle: u64,
    latitude: f64,
    longitude: f64,
    accuracy_radius: Option<i32>,
    self_expires: Option<i32>,
) -> Result<NearbyResultDto, MtprotoError> {
    if !latitude.is_finite() || !(-90.0..=90.0).contains(&latitude) {
        return Err(MtprotoError::Message(format!(
            "invalid_latitude:{latitude}"
        )));
    }
    if !longitude.is_finite() || !(-180.0..=180.0).contains(&longitude) {
        return Err(MtprotoError::Message(format!(
            "invalid_longitude:{longitude}"
        )));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut flags = 0_u32;
        if self_expires.is_some() {
            flags |= ContactsGetLocatedRequest::SELF_EXPIRES_FLAG;
        }
        let geo_flags = if accuracy_radius.is_some() {
            InputGeoPointConstructor::ACCURACY_RADIUS_FLAG
        } else {
            0
        };
        let response: Updates = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                ContactsGetLocatedRequest {
                    flags,
                    background: None,
                    geo_point: Box::new(InputGeoPoint::InputGeoPoint(InputGeoPointConstructor {
                        flags: geo_flags,
                        lat: latitude,
                        long: longitude,
                        accuracy_radius,
                    })),
                    self_expires,
                },
            )
        })?;
        let (updates, users, chats) = match &response {
            Updates::Updates(body) => (&body.updates, &body.users, &body.chats),
            Updates::UpdatesCombined(body) => (&body.updates, &body.users, &body.chats),
            _ => {
                return Err(MtprotoError::Message(
                    "nearby_no_peer_list".into(),
                ));
            }
        };
        // Cache access hashes so a tapped nearby peer can be opened.
        dialogs::cache_from_users_chats(
            &mut state.peers,
            &mut state.media,
            vector_boxed_items(users).cloned(),
            vector_boxed_items(chats).cloned(),
        );
        let mut user_labels: HashMap<i64, (String, Option<String>, Vec<String>)> =
            HashMap::new();
        for user in vector_boxed_items(users) {
            if let User::User(body) = user {
                let usernames = active_usernames(body.usernames.as_deref());
                let username = body
                    .username
                    .clone()
                    .or_else(|| usernames.first().cloned());
                user_labels.insert(
                    body.id,
                    (dialogs::display_name(user).to_string(), username, usernames),
                );
            }
        }
        let mut chat_labels: HashMap<
            i64,
            (String, Option<String>, Option<i32>, bool, Vec<String>),
        > = HashMap::new();
        for chat in vector_boxed_items(chats) {
            match chat {
                Chat::Channel(body) => {
                    chat_labels.insert(
                        body.id,
                        (
                            body.title.clone(),
                            body.username.clone().or_else(|| {
                                active_usernames(body.usernames.as_deref())
                                    .first()
                                    .cloned()
                            }),
                            body.participants_count,
                            body.broadcast.is_some() && body.megagroup.is_none(),
                            active_usernames(body.usernames.as_deref()),
                        ),
                    );
                }
                Chat::Chat(body) => {
                    chat_labels.insert(body.id, (body.title.clone(), None, None, false, Vec::new()));
                }
                _ => {}
            }
        }
        let mut peers = Vec::new();
        let mut failures = Vec::new();
        let mut self_expires = None;
        for update in vector_boxed_items(updates) {
            let Update::UpdatePeerLocated(located) = update else {
                continue;
            };
            for entry in vector_boxed_items(&located.peers) {
                match entry {
                    PeerLocated::PeerSelfLocated(body) => {
                        self_expires = Some(body.expires);
                    }
                    PeerLocated::PeerLocated(body) => {
                        let peer_id = peer_chat_id(&body.peer);
                        if peer_id == 0 {
                            failures.push("nearby_peer_no_id".into());
                            continue;
                        }
                        // A missing label stays empty and is named as a
                        // failure; no title is invented from the id.
                        let (title, username, kind, members_count, usernames) =
                            match &*body.peer {
                            Peer::PeerUser(peer) => {
                                let (title, username, usernames) = user_labels
                                    .get(&peer.user_id)
                                    .cloned()
                                    .unwrap_or_default();
                                if title.trim().is_empty() {
                                    failures.push(format!(
                                        "nearby_user_title_unavailable:{}",
                                        peer.user_id
                                    ));
                                }
                                (title, username, "user", None, usernames)
                            }
                            Peer::PeerChat(peer) => {
                                let (title, username, members, _, usernames) = chat_labels
                                    .get(&peer.chat_id)
                                    .cloned()
                                    .unwrap_or((String::new(), None, None, false, Vec::new()));
                                if title.trim().is_empty() {
                                    failures.push(format!(
                                        "nearby_group_title_unavailable:{}",
                                        peer.chat_id
                                    ));
                                }
                                (title, username, "group", members, usernames)
                            }
                            Peer::PeerChannel(peer) => {
                                let (title, username, members, is_channel, usernames) =
                                    chat_labels
                                        .get(&peer.channel_id)
                                        .cloned()
                                        .unwrap_or((
                                            String::new(),
                                            None,
                                            None,
                                            false,
                                            Vec::new(),
                                        ));
                                if title.trim().is_empty() {
                                    failures.push(format!(
                                        "nearby_channel_title_unavailable:{}",
                                        peer.channel_id
                                    ));
                                }
                                (
                                    title,
                                    username,
                                    if is_channel { "channel" } else { "group" },
                                    members,
                                    usernames,
                                )
                            }
                            _ => {
                                failures.push("nearby_peer_kind_unsupported".into());
                                continue;
                            }
                        };
                        peers.push(NearbyPeerDto {
                            peer_id,
                            title,
                            username,
                            usernames,
                            kind: kind.into(),
                            distance_m: body.distance,
                            members_count,
                            expires: body.expires,
                        });
                    }
                }
            }
        }
        peers.sort_by_key(|peer| peer.distance_m);
        // One row per peer, nearest first; duplicates would crash a
        // keyed lazy list and show the same peer twice.
        let mut seen = HashSet::new();
        peers.retain(|peer| seen.insert(peer.peer_id));
        Ok(NearbyResultDto {
            peers,
            self_expires,
            failures,
        })
    })
}

/// Resolves plain `peerColor` ids through `help.getPeerColors`.
/// Returns color_id -> (light, dark) full color sets: a gradient set
/// keeps every entry instead of being truncated to its first color.
fn resolve_peer_colors(
    state: &mut mono_proto_client::state::ClientState,
    wanted: &HashSet<i32>,
) -> Result<HashMap<i32, (Vec<i32>, Vec<i32>)>, MtprotoError> {
    let response: HelpPeerColors = call_with_migrate(state, |state| {
        invoke_api(
            &mut state.snapshot,
            state.api_id,
            HelpGetPeerColorsRequest { hash: 0 },
        )
    })?;
    let mut resolved = HashMap::new();
    if let HelpPeerColors::HelpPeerColors(body) = response {
        for option in vector_boxed_items(&body.colors) {
            let HelpPeerColorOption::HelpPeerColorOption(option) = option;
            if !wanted.contains(&option.color_id) {
                continue;
            }
            let all = |set: &Option<Box<HelpPeerColorSet>>| {
                set.as_deref()
                    .map(|set| match set {
                        HelpPeerColorSet::HelpPeerColorSet(set) => {
                            vector_items(&set.colors).iter().copied().collect()
                        }
                        HelpPeerColorSet::HelpPeerColorProfileSet(set) => {
                            vector_items(&set.palette_colors)
                                .iter()
                                .copied()
                                .collect()
                        }
                    })
                    .unwrap_or_default()
            };
            resolved.insert(
                option.color_id,
                (all(&option.colors), all(&option.dark_colors)),
            );
        }
    }
    Ok(resolved)
}

/// Fetches sponsored messages for a channel peer.
///
/// The server alone decides eligibility: only public channels get sponsored
/// messages, and it answers `SPONSORED_PEER_INVALID` for every other peer.
/// That answer means "no sponsored messages here", so it maps to an empty
/// page; every other failure is returned as-is.
pub fn get_sponsored_messages(
    handle: u64,
    peer_id: i64,
) -> Result<SponsoredMessagesDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let cached = require_usable_peer(&state.peers, peer_id)?.clone();
        let peer = input_peer_from_cached(&cached);
        let response: Result<MessagesSponsoredMessages, MtprotoError> =
            call_with_migrate(state, |state| {
                invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesGetSponsoredMessagesRequest {
                        flags: 0,
                        peer: Box::new(peer.clone()),
                        msg_id: None,
                    },
                )
            });
        let response = match response {
            Ok(response) => response,
            Err(MtprotoError::Message(message)) if message.contains("SPONSORED_PEER_INVALID") => {
                return Ok(SponsoredMessagesDto {
                    posts_between: None,
                    start_delay: None,
                    between_delay: None,
                    messages: Vec::new(),
                });
            }
            Err(error) => return Err(error),
        };
        match response {
            MessagesSponsoredMessages::MessagesSponsoredMessagesEmpty(_) => {
                Ok(SponsoredMessagesDto {
                    posts_between: None,
                    start_delay: None,
                    between_delay: None,
                    messages: Vec::new(),
                })
            }
            MessagesSponsoredMessages::MessagesSponsoredMessages(body) => {
                dialogs::cache_from_users_chats(
                    &mut state.peers,
                    &mut state.media,
                    vector_boxed_items(&body.users).cloned(),
                    vector_boxed_items(&body.chats).cloned(),
                );
                // Resolve plain peer colors once for the whole page.
                let wanted: HashSet<i32> = vector_boxed_items(&body.messages)
                    .filter_map(|message| {
                        let SponsoredMessage::SponsoredMessage(message) = message;
                        match message.color.as_deref() {
                            Some(PeerColor::PeerColor(color)) => color.color,
                            _ => None,
                        }
                    })
                    .collect();
                let (peer_colors, peer_colors_error) = if wanted.is_empty() {
                    (HashMap::new(), None)
                } else {
                    match resolve_peer_colors(state, &wanted) {
                        Ok(resolved) => (resolved, None),
                        Err(error) => (HashMap::new(), Some(error.to_string())),
                    }
                };
                let mut messages = Vec::new();
                // One entry per random_id, deduped before any media
                // indexing: a repeated id must not re-index media,
                // report views/clicks twice, or collide in keyed lists.
                let mut seen_ids: HashSet<Vec<u8>> = HashSet::new();
                for message in vector_boxed_items(&body.messages) {
                    let SponsoredMessage::SponsoredMessage(message) = message;
                    if !seen_ids.insert(message.random_id.clone()) {
                        continue;
                    }
                    let mut unsupported: Vec<String> = Vec::new();
                    let mut media_kind: Option<String> = None;
                    let mut media_thumb: Option<Vec<u8>> = None;
                    let mut media_key: Option<i32> = None;
                    let mut media_file_name: Option<String> = None;
                    let mut media_mime_type: Option<String> = None;
                    let mut media_spoiler = false;
                    let mut media_video_nosound = false;
                    let mut webpage_title = None;
                    let mut webpage_description = None;
                    let mut webpage_url = None;
                    let mut webpage_display_url = None;
                    let mut webpage_site_name = None;
                    let mut webpage_author = None;
                    let mut webpage_type = None;
                    let mut webpage_embed_url = None;
                    let mut webpage_embed_type = None;
                    let mut webpage_embed_width = None;
                    let mut webpage_embed_height = None;
                    let mut webpage_duration = None;
                    let mut webpage_photo_present = false;
                    let mut webpage_photo_key = None;
                    let mut webpage_photo_thumb = None;

                    if let Some(media) = message.media.as_deref() {
                        match media {
                            MessageMedia::MessageMediaPhoto(photo_media) => {
                                media_kind = Some("photo".into());
                                media_spoiler = photo_media.spoiler.is_some();
                                media_thumb =
                                    photo_media.photo.as_deref().and_then(photo_thumb);
                                if photo_media.video.is_some() {
                                    unsupported.push("live_photo_video".into());
                                }
                                if photo_media.ttl_seconds.is_some() {
                                    unsupported.push("media_ttl_seconds".into());
                                }
                                if let Some((key, kind)) = index_sponsored_media(
                                    &mut state.media,
                                    peer_id,
                                    &message.random_id,
                                    1,
                                    media,
                                ) {
                                    media_key = Some(key);
                                    media_kind = Some(kind);
                                }
                            }
                            MessageMedia::MessageMediaDocument(doc_media) => {
                                media_spoiler = doc_media.spoiler.is_some();
                                media_thumb = doc_media
                                    .video_cover
                                    .as_deref()
                                    .and_then(photo_thumb)
                                    .or_else(|| {
                                        doc_media.document.as_deref().and_then(document_thumb)
                                    });
                                if let Some(document) = doc_media.document.as_deref() {
                                    let (name, mime, nosound) = document_file_info(document);
                                    media_file_name = name;
                                    media_mime_type = mime;
                                    media_video_nosound = nosound;
                                }
                                media_kind = Some(
                                    if doc_media.video.is_some() {
                                        "video"
                                    } else if doc_media.round.is_some() {
                                        "video_note"
                                    } else if doc_media.voice.is_some() {
                                        "voice"
                                    } else {
                                        "document"
                                    }
                                    .into(),
                                );
                                if doc_media
                                    .alt_documents
                                    .as_deref()
                                    .is_some_and(|docs| !vector_boxed_items(docs).next().is_none())
                                {
                                    unsupported.push("alt_documents".into());
                                }
                                if doc_media.ttl_seconds.is_some() {
                                    unsupported.push("media_ttl_seconds".into());
                                }
                                if let Some((key, kind)) = index_sponsored_media(
                                    &mut state.media,
                                    peer_id,
                                    &message.random_id,
                                    1,
                                    media,
                                ) {
                                    media_key = Some(key);
                                    media_kind = Some(kind);
                                }
                            }
                            MessageMedia::MessageMediaWebPage(page_media) => {
                                match page_media.webpage.as_ref() {
                                    WebPage::WebPage(page) => {
                                        webpage_title = page.title.clone();
                                        webpage_description = page.description.clone();
                                        webpage_url = Some(page.url.clone());
                                        webpage_display_url = Some(page.display_url.clone());
                                        webpage_site_name = page.site_name.clone();
                                        webpage_author = page.author.clone();
                                        webpage_type = page.type_.clone();
                                        webpage_embed_url = page.embed_url.clone();
                                        webpage_embed_type = page.embed_type.clone();
                                        webpage_embed_width = page.embed_width;
                                        webpage_embed_height = page.embed_height;
                                        webpage_duration = page.duration;
                                        if page.cached_page.is_some() {
                                            unsupported.push("webpage_cached_page".into());
                                        }
                                        if page
                                            .attributes
                                            .as_deref()
                                            .is_some_and(|attrs| {
                                                vector_boxed_items(attrs).next().is_some()
                                            })
                                        {
                                            unsupported.push("webpage_attributes".into());
                                        }
                                        // A webpage is media only through its
                                        // real photo/document. With both, the
                                        // document is the media and the photo
                                        // stays as its cover; with neither,
                                        // the webpage is text/link only.
                                        match (&page.document, &page.photo) {
                                            (Some(document), photo) => {
                                                let (name, mime, nosound) =
                                                    document_file_info(document);
                                                media_file_name = name;
                                                media_mime_type = mime.clone();
                                                media_video_nosound = nosound;
                                                media_kind = Some(
                                                    if mime
                                                        .as_deref()
                                                        .is_some_and(|m| m.starts_with("video/"))
                                                    {
                                                        "video"
                                                    } else {
                                                        "document"
                                                    }
                                                    .into(),
                                                );
                                                media_thumb = photo
                                                    .as_deref()
                                                    .and_then(photo_thumb)
                                                    .or_else(|| document_thumb(document));
                                                if let Some((key, kind)) =
                                                    index_sponsored_media(
                                                        &mut state.media,
                                                        peer_id,
                                                        &message.random_id,
                                                        1,
                                                        &wrap_document(document),
                                                    )
                                                {
                                                    media_key = Some(key);
                                                    media_kind = Some(kind);
                                                }
                                                if let Some(photo) = photo.as_deref() {
                                                    webpage_photo_present = true;
                                                    webpage_photo_thumb = photo_thumb(photo);
                                                    webpage_photo_key = index_sponsored_media(
                                                        &mut state.media,
                                                        peer_id,
                                                        &message.random_id,
                                                        2,
                                                        &wrap_photo(photo),
                                                    )
                                                    .map(|(key, _)| key);
                                                }
                                            }
                                            (None, Some(photo)) => {
                                                media_kind = Some("photo".into());
                                                media_thumb = photo_thumb(photo);
                                                if let Some((key, kind)) =
                                                    index_sponsored_media(
                                                        &mut state.media,
                                                        peer_id,
                                                        &message.random_id,
                                                        1,
                                                        &wrap_photo(photo),
                                                    )
                                                {
                                                    media_key = Some(key);
                                                    media_kind = Some(kind);
                                                }
                                            }
                                            (None, None) => {}
                                        }
                                    }
                                    WebPage::WebPageEmpty(_) => {
                                        unsupported.push("webpage_empty".into());
                                    }
                                    WebPage::WebPagePending(_) => {
                                        unsupported.push("webpage_pending".into());
                                    }
                                    WebPage::WebPageNotModified(_) => {
                                        unsupported.push("webpage_not_modified".into());
                                    }
                                }
                            }
                            MessageMedia::MessageMediaEmpty(_) => {
                                unsupported.push("media_empty".into());
                            }
                            other => {
                                media_kind = Some(
                                    match other {
                                        MessageMedia::MessageMediaGeo(_) => "geo",
                                        MessageMedia::MessageMediaVenue(_) => "venue",
                                        MessageMedia::MessageMediaContact(_) => "contact",
                                        MessageMedia::MessageMediaGame(_) => "game",
                                        MessageMedia::MessageMediaInvoice(_) => "invoice",
                                        MessageMedia::MessageMediaPoll(_) => "poll",
                                        MessageMedia::MessageMediaDice(_) => "dice",
                                        MessageMedia::MessageMediaStory(_) => "story",
                                        MessageMedia::MessageMediaGiveaway(_) => "giveaway",
                                        MessageMedia::MessageMediaGiveawayResults(_) => {
                                            "giveaway_results"
                                        }
                                        MessageMedia::MessageMediaPaidMedia(_) => "paid_media",
                                        MessageMedia::MessageMediaGeoLive(_) => "geo_live",
                                        MessageMedia::MessageMediaToDo(_) => "todo",
                                        MessageMedia::MessageMediaVideoStream(_) => {
                                            "video_stream"
                                        }
                                        MessageMedia::MessageMediaWidget(_) => "widget",
                                        _ => "unsupported",
                                    }
                                    .into(),
                                );
                            }
                        }
                    }

                    let photo_key = message.photo.as_ref().and_then(|photo| {
                        index_sponsored_media(
                            &mut state.media,
                            peer_id,
                            &message.random_id,
                            0,
                            &wrap_photo(photo),
                        )
                        .map(|(key, _)| key)
                    });

                    let (
                        color_id,
                        accent_color,
                        accent_dark_color,
                        accent_colors,
                        accent_dark_colors,
                        background_emoji_id,
                        color_error,
                    ) = match message.color.as_deref() {
                            None => (None, None, None, Vec::new(), Vec::new(), None, None),
                            Some(PeerColor::PeerColor(color)) => {
                                let (light, dark) = color
                                    .color
                                    .and_then(|id| peer_colors.get(&id).cloned())
                                    .unwrap_or_default();
                                let error = if color.color.is_some() && light.is_empty() {
                                    Some(
                                        peer_colors_error
                                            .clone()
                                            .unwrap_or_else(|| {
                                                format!(
                                                    "peer_color_not_found:{}",
                                                    color.color.unwrap_or_default()
                                                )
                                            }),
                                    )
                                } else {
                                    None
                                };
                                (
                                    color.color,
                                    light.first().copied(),
                                    dark.first().copied(),
                                    light,
                                    dark,
                                    color.background_emoji_id,
                                    error,
                                )
                            }
                            Some(PeerColor::PeerColorCollectible(collectible)) => (
                                None,
                                Some(collectible.accent_color),
                                collectible.dark_accent_color,
                                vector_items(&collectible.colors).iter().copied().collect(),
                                collectible
                                    .dark_colors
                                    .as_deref()
                                    .map(|colors| vector_items(colors).iter().copied().collect())
                                    .unwrap_or_default(),
                                Some(collectible.background_emoji_id),
                                None,
                            ),
                            Some(PeerColor::InputPeerColorCollectible(_)) => (
                                None,
                                None,
                                None,
                                Vec::new(),
                                Vec::new(),
                                None,
                                Some("input_peer_color_collectible".into()),
                            ),
                        };

                    messages.push(SponsoredMessageDto {
                        random_id: message.random_id.clone(),
                        url: message.url.clone(),
                        title: message.title.clone(),
                        message: message.message.clone(),
                        button_text: message.button_text.clone(),
                        sponsor_info: message.sponsor_info.clone(),
                        additional_info: message.additional_info.clone(),
                        recommended: message.recommended.is_some(),
                        can_report: message.can_report.is_some(),
                        min_display_duration: message.min_display_duration,
                        max_display_duration: message.max_display_duration,
                        entities_json: sponsored_entities_json(message.entities.as_deref()),
                        photo_id: match message.photo.as_deref() {
                            Some(Photo::Photo(photo)) => Some(photo.id),
                            _ => None,
                        },
                        photo_thumb: message.photo.as_deref().and_then(photo_thumb),
                        media_kind,
                        media_thumb,
                        photo_key,
                        media_key,
                        media_file_name,
                        media_mime_type,
                        color_id,
                        accent_color,
                        accent_dark_color,
                        accent_colors,
                        accent_dark_colors,
                        background_emoji_id,
                        color_error,
                        photo_present: message.photo.is_some(),
                        media_present: message.media.is_some(),
                        media_spoiler,
                        media_video_nosound,
                        webpage_title,
                        webpage_description,
                        webpage_url,
                        webpage_display_url,
                        webpage_site_name,
                        webpage_author,
                        webpage_type,
                        webpage_embed_url,
                        webpage_embed_type,
                        webpage_embed_width,
                        webpage_embed_height,
                        webpage_duration,
                        webpage_photo_present,
                        webpage_photo_key,
                        webpage_photo_thumb,
                        unsupported,
                    });
                }
                Ok(SponsoredMessagesDto {
                    posts_between: body.posts_between,
                    start_delay: body.start_delay,
                    between_delay: body.between_delay,
                    messages,
                })
            }
        }
    })
}

/// Reports that a sponsored message was actually viewed
/// (`messages.viewSponsoredMessage`).
pub fn view_sponsored_message(handle: u64, random_id: Vec<u8>) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesViewSponsoredMessageRequest {
                    random_id: random_id.clone(),
                },
            )
        })?;
        Ok(matches!(response, Bool::BoolTrue(_)))
    })
}

/// Reports that a sponsored message was clicked
/// (`messages.clickSponsoredMessage`). `media` marks a click on the
/// photo/video itself, `fullscreen` a click while its video is fullscreen.
pub fn click_sponsored_message(
    handle: u64,
    random_id: Vec<u8>,
    media: bool,
    fullscreen: bool,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut flags = 0_u32;
        if media {
            flags |= MessagesClickSponsoredMessageRequest::MEDIA_FLAG;
        }
        if fullscreen {
            flags |= MessagesClickSponsoredMessageRequest::FULLSCREEN_FLAG;
        }
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesClickSponsoredMessageRequest {
                    flags,
                    media: media.then(|| Box::new(True::True(TrueConstructor {}))),
                    fullscreen: fullscreen.then(|| Box::new(True::True(TrueConstructor {}))),
                    random_id: random_id.clone(),
                },
            )
        })?;
        Ok(matches!(response, Bool::BoolTrue(_)))
    })
}

/// Reports a sponsored message (`messages.reportSponsoredMessage`).
///
/// Call first with an empty `option`: the server answers `choose_option`
/// with the report reasons, `ads_hidden`, or `reported`. Call again with
/// the chosen option's bytes to finish the report.
pub fn report_sponsored_message(
    handle: u64,
    random_id: Vec<u8>,
    option: Vec<u8>,
) -> Result<SponsoredReportResultDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: ChannelsSponsoredMessageReportResult = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesReportSponsoredMessageRequest {
                    random_id: random_id.clone(),
                    option: option.clone(),
                },
            )
        })?;
        Ok(match response {
            ChannelsSponsoredMessageReportResult::ChannelsSponsoredMessageReportResultChooseOption(
                body,
            ) => SponsoredReportResultDto {
                kind: "choose_option".into(),
                title: Some(body.title),
                options: vector_boxed_items(&body.options)
                    .map(|option| {
                        let SponsoredMessageReportOption::SponsoredMessageReportOption(option) =
                            option;
                        SponsoredReportOptionDto {
                            text: option.text.clone(),
                            option: option.option.clone(),
                        }
                    })
                    .collect(),
            },
            ChannelsSponsoredMessageReportResult::ChannelsSponsoredMessageReportResultAdsHidden(
                _,
            ) => SponsoredReportResultDto {
                kind: "ads_hidden".into(),
                title: None,
                options: Vec::new(),
            },
            ChannelsSponsoredMessageReportResult::ChannelsSponsoredMessageReportResultReported(
                _,
            ) => SponsoredReportResultDto {
                kind: "reported".into(),
                title: None,
                options: Vec::new(),
            },
        })
    })
}
