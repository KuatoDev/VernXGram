//! Group/channel management surface (video chats, statistics, admin log,
//! send-as, similar channels, boosts/Stars, suggested posts and the Manage
//! settings) over the vendor TL layer. Every call is a real Telegram RPC;
//! the server stays authoritative for rights, and failures surface as-is.

use mono_proto::latest::api::*;
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::management::{cache_response_peers, enqueue_response};
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_types::MtprotoError;
use mono_proto_types::peers::{
    chat_id_for_channel, input_peer_from_cached, peer_chat_id, require_usable_peer,
    vector_boxed_items, vector_items, PeerKind,
};

use crate::MtprotoError as FfiError;

// ---------------------------------------------------------------- DTOs

/// Current Manage settings of one group/channel, from the full-chat object.
#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupManageSettingsDto {
    /// `chat` basic group, `group` megagroup, `channel` broadcast channel.
    pub kind: String,
    pub slowmode_seconds: i32,
    pub signatures: bool,
    pub signature_profiles: bool,
    pub noforwards: bool,
    pub join_request: bool,
    pub hidden_prehistory: bool,
    pub antispam: bool,
    pub can_view_stats: bool,
    pub can_view_revenue: bool,
    pub can_view_stars_revenue: bool,
    pub can_delete: bool,
    pub linked_chat_id: i64,
    pub linked_monoforum_id: i64,
    pub monoforum: bool,
    pub ttl_period: i32,
    /// `all`, `some` or `none`.
    pub reactions_mode: String,
    /// Emoticons, `custom:<document_id>` or `paid`.
    pub reactions: Vec<String>,
    pub reactions_limit: i32,
    pub reactions_allow_custom: bool,
    pub paid_reactions_available: bool,
    pub emoji_status_document_id: i64,
    /// Peer colour index, -1 when unset.
    pub color: i32,
    pub profile_color: i32,
    pub background_emoji_id: i64,
    pub profile_background_emoji_id: i64,
    pub boosts_applied: i32,
    pub boosts_unrestrict: i32,
    pub participants_count: i32,
    pub kicked_count: i32,
    pub banned_count: i32,
    /// Active/scheduled group call, 0 when none.
    pub call_id: i64,
    pub call_access_hash: i64,
    pub default_send_as_id: i64,
    pub groupcall_join_as_id: i64,
    pub has_welcome_messages: bool,
    pub paid_messages_stars: i64,
    pub broadcast_messages_allowed: bool,
    pub participants_hidden: bool,
    pub pending_suggestions: Vec<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PeerRefDto {
    pub peer_id: i64,
    pub title: String,
    pub username: Option<String>,
    /// `user`, `bot`, `chat`, `group` or `channel`.
    pub kind: String,
    pub premium_required: bool,
    pub members_count: i32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupCallParticipantDto {
    pub peer_id: i64,
    pub title: String,
    pub muted: bool,
    pub can_self_unmute: bool,
    pub left: bool,
    pub is_self: bool,
    pub raise_hand_rating: i64,
    pub volume: i32,
    pub source: i32,
    pub date: i32,
    pub video_joined: bool,
    pub about: Option<String>,
    /// Video SSRCs from `video.source_groups`, flattened; empty when the
    /// participant publishes no video. The SFU receive path needs them.
    pub video_sources: Vec<i32>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupCallDto {
    pub id: i64,
    pub access_hash: i64,
    pub title: Option<String>,
    pub participants_count: i32,
    pub join_muted: bool,
    pub can_change_join_muted: bool,
    pub messages_enabled: bool,
    pub can_change_messages_enabled: bool,
    pub record_start_date: i32,
    pub record_video_active: bool,
    pub schedule_date: i32,
    pub schedule_subscribed: bool,
    pub rtmp_stream: bool,
    pub creator: bool,
    pub can_start_video: bool,
    pub invite_link: Option<String>,
    pub participants: Vec<GroupCallParticipantDto>,
    pub next_offset: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupCallParticipantsDto {
    pub count: i32,
    pub participants: Vec<GroupCallParticipantDto>,
    pub next_offset: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct RtmpUrlDto {
    pub url: String,
    pub key: String,
}

/// SFU transport parameters from `updateGroupCallConnection`, verbatim
/// `DataJSON` (ufrag/pwd/fingerprints/candidates) for the WebRTC engine.
#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupCallConnectionDto {
    pub params_json: String,
}

/// A conference call created by `phone.createConferenceCall` with
/// `join=true`: the call reference plus the SFU transport parameters.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ConferenceCallDto {
    pub call_id: i64,
    pub call_access_hash: i64,
    pub params_json: String,
    /// Invite-link slug of the conference, for the 1:1 discard reason
    /// `phoneCallDiscardReasonMigrateConferenceCall`. None when the
    /// invite export failed; the conference itself is already live.
    pub slug: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StatMetricDto {
    pub key: String,
    pub current: f64,
    pub previous: f64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StatTopDto {
    pub key: String,
    pub peer_id: i64,
    pub title: String,
    pub value: i64,
    pub detail: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StatGraphDto {
    pub key: String,
    /// Every Y data series in the graph, oldest first within each.
    pub series: Vec<Vec<f64>>,
    /// Named failure when the graph could not be loaded or parsed.
    pub error: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ChatStatsDto {
    pub period_min: i32,
    pub period_max: i32,
    pub metrics: Vec<StatMetricDto>,
    pub tops: Vec<StatTopDto>,
    pub graphs: Vec<StatGraphDto>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AdminLogEventDto {
    pub id: i64,
    pub date: i32,
    pub user_id: i64,
    pub user_title: String,
    /// TL action name without the `channelAdminLogEventAction` prefix.
    pub action: String,
    pub detail: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AdminLogPageDto {
    pub events: Vec<AdminLogEventDto>,
    /// Pass as `max_id` for the next page; 0 when this page was empty.
    pub next_max_id: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BannedParticipantDto {
    pub peer_id: i64,
    pub title: String,
    pub username: Option<String>,
    pub date: i32,
    pub kicked_by: i64,
    pub left: bool,
    pub until_date: i32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BannedParticipantsDto {
    pub count: i32,
    pub participants: Vec<BannedParticipantDto>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PrepaidGiveawayDto {
    pub id: i64,
    pub months: i32,
    pub quantity: i32,
    pub date: i32,
    pub stars: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BoostStatusDto {
    pub level: i32,
    pub boosts: i32,
    pub current_level_boosts: i32,
    pub next_level_boosts: i32,
    pub my_boost: bool,
    pub my_slots: Vec<i32>,
    pub boost_url: String,
    pub prepaid_giveaways: Vec<PrepaidGiveawayDto>,
    pub premium_audience_part: f64,
    pub premium_audience_total: f64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BoostEntryDto {
    pub id: String,
    pub user_id: i64,
    pub user_title: String,
    pub date: i32,
    pub expires: i32,
    pub gift: bool,
    pub giveaway: bool,
    pub multiplier: i32,
    pub stars: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BoostListDto {
    pub count: i32,
    pub boosts: Vec<BoostEntryDto>,
    pub next_offset: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MyBoostDto {
    pub slot: i32,
    pub peer_id: i64,
    pub title: String,
    pub date: i32,
    pub expires: i32,
    pub cooldown_until: i32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct GiveawayOptionDto {
    pub stars: i64,
    pub yearly_boosts: i32,
    pub currency: String,
    pub amount: i64,
    pub winner_counts: Vec<i32>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StarsTxDto {
    pub id: String,
    pub amount: i64,
    pub nanos: i32,
    pub date: i32,
    pub title: Option<String>,
    pub description: Option<String>,
    pub refund: bool,
    pub pending: bool,
    pub failed: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupStarsStatusDto {
    pub balance: i64,
    pub balance_nanos: i32,
    pub history: Vec<StarsTxDto>,
    pub next_offset: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StarsRevenueDto {
    pub current: i64,
    pub available: i64,
    pub overall: i64,
    pub withdrawal_enabled: bool,
    pub next_withdrawal_at: i32,
    pub usd_rate: f64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StarRefBotDto {
    pub bot_id: i64,
    pub title: String,
    pub username: Option<String>,
    pub url: String,
    pub commission_permille: i32,
    pub duration_months: i32,
    pub participants: i64,
    pub revenue: i64,
    pub revoked: bool,
    pub date: i32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SuggestedStarRefDto {
    pub bot_id: i64,
    pub title: String,
    pub username: Option<String>,
    pub commission_permille: i32,
    pub duration_months: i32,
    pub end_date: i32,
    pub daily_revenue: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SuggestedPostDto {
    pub id: i32,
    pub date: i32,
    pub message: String,
    pub price_stars: i64,
    pub accepted: bool,
    pub rejected: bool,
    pub schedule_date: i32,
    pub from_id: i64,
    pub from_title: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct WelcomeMessageDto {
    pub id: i32,
    pub message: String,
    pub date: i32,
    pub from_id: i64,
}

// ---------------------------------------------------------------- helpers

fn flag(enabled: bool) -> Option<Box<True>> {
    enabled.then(|| Box::new(True::True(TrueConstructor {})))
}

fn bool_box(value: bool) -> Box<Bool> {
    Box::new(if value {
        Bool::BoolTrue(BoolTrueConstructor {})
    } else {
        Bool::BoolFalse(BoolFalseConstructor {})
    })
}

fn bits(entries: &[(bool, u32)]) -> u32 {
    entries
        .iter()
        .fold(0u32, |acc, (on, bit)| acc | (u32::from(*on) << bit))
}

fn random_id() -> i64 {
    let nanos = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos() as i64)
        .unwrap_or(0);
    nanos ^ (nanos >> 32) ^ 0x5eed_5eed
}

fn any_peer(peers: &mono_proto_types::collections::HashMap<i64, mono_proto_types::peers::CachedPeer>, chat_id: i64) -> Result<InputPeer, MtprotoError> {
    Ok(input_peer_from_cached(require_usable_peer(
        peers,
        chat_id,
    )?))
}

fn group_peer(peers: &mono_proto_types::collections::HashMap<i64, mono_proto_types::peers::CachedPeer>, chat_id: i64) -> Result<InputPeer, MtprotoError> {
    let peer = require_usable_peer(peers, chat_id)?;
    if peer.kind == PeerKind::User {
        return Err(MtprotoError::Message(
            "a group or channel is required".into(),
        ));
    }
    Ok(input_peer_from_cached(peer))
}

fn channel_peer(peers: &mono_proto_types::collections::HashMap<i64, mono_proto_types::peers::CachedPeer>, chat_id: i64) -> Result<InputChannel, MtprotoError> {
    let peer = require_usable_peer(peers, chat_id)?;
    if peer.kind != PeerKind::Channel {
        return Err(MtprotoError::Message(
            "a channel or megagroup is required".into(),
        ));
    }
    Ok(InputChannel::InputChannel(InputChannelConstructor {
        channel_id: peer.id,
        access_hash: peer.access_hash,
    }))
}

fn user_peer(peers: &mono_proto_types::collections::HashMap<i64, mono_proto_types::peers::CachedPeer>, user_id: i64) -> Result<InputUser, MtprotoError> {
    let peer = require_usable_peer(peers, user_id)?;
    if peer.kind != PeerKind::User {
        return Err(MtprotoError::Message("a user peer is required".into()));
    }
    Ok(InputUser::InputUser(InputUserConstructor {
        user_id: peer.id,
        access_hash: peer.access_hash,
    }))
}

fn input_call(call_id: i64, access_hash: i64) -> Result<InputGroupCall, MtprotoError> {
    if call_id == 0 {
        return Err(MtprotoError::Message(
            "no active or scheduled group call".into(),
        ));
    }
    Ok(InputGroupCall::InputGroupCall(InputGroupCallConstructor {
        id: call_id,
        access_hash,
    }))
}

/// Runs `op` on the ready client with DC migration, like the other
/// management calls in this crate.
fn run<T>(
    handle: u64,
    op: impl FnMut(&mut ClientState) -> Result<T, MtprotoError>,
) -> Result<T, FfiError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        call_with_migrate(state, op)
    })
}

fn apply_updates(state: &mut ClientState, updates: &Updates) -> Result<(), MtprotoError> {
    cache_response_peers(state, updates);
    enqueue_response(state.snapshot.dc_id, updates)
}

fn confirm(value: Bool, what: &str) -> Result<(), MtprotoError> {
    match value {
        Bool::BoolTrue(_) => Ok(()),
        Bool::BoolFalse(_) => Err(MtprotoError::Message(format!("{what} was not applied"))),
    }
}

fn user_title(user: &User) -> (i64, String, Option<String>, bool) {
    match user {
        User::User(value) => {
            let title = [value.first_name.as_deref(), value.last_name.as_deref()]
                .into_iter()
                .flatten()
                .collect::<Vec<_>>()
                .join(" ");
            (
                value.id,
                if title.trim().is_empty() {
                    value.username.clone().unwrap_or_default()
                } else {
                    title
                },
                value.username.clone(),
                value.bot.is_some(),
            )
        }
        User::UserEmpty(value) => (value.id, String::new(), None, false),
    }
}

fn unknown(name: &str) -> MtprotoError {
    MtprotoError::Message(format!("FAILED unknown-constructor: {name}"))
}

fn chat_ref(chat: &Chat) -> Result<Option<PeerRefDto>, MtprotoError> {
    match chat {
        Chat::Chat(value) => Ok(Some(PeerRefDto {
            peer_id: -value.id,
            title: value.title.clone(),
            username: None,
            kind: "chat".into(),
            premium_required: false,
            members_count: value.participants_count,
        })),
        Chat::ChatForbidden(value) => Ok(Some(PeerRefDto {
            peer_id: -value.id,
            title: value.title.clone(),
            username: None,
            kind: "chat".into(),
            premium_required: false,
            members_count: 0,
        })),
        Chat::Channel(value) => Ok(Some(PeerRefDto {
            peer_id: chat_id_for_channel(value.id),
            title: value.title.clone(),
            username: value.username.clone(),
            kind: if value.broadcast.is_some() && value.megagroup.is_none() {
                "channel".into()
            } else {
                "group".into()
            },
            premium_required: false,
            members_count: value.participants_count.unwrap_or(0),
        })),
        Chat::ChatEmpty(_) => Ok(None),
        Chat::CommunityForbidden(_) => Err(unknown("CommunityForbidden")),
        Chat::Community(_) => Err(unknown("Community")),
        Chat::ChannelForbidden(value) => Ok(Some(PeerRefDto {
            peer_id: chat_id_for_channel(value.id),
            title: value.title.clone(),
            username: None,
            kind: if value.broadcast.is_some() && value.megagroup.is_none() {
                "channel".into()
            } else {
                "group".into()
            },
            premium_required: false,
            members_count: 0,
        })),
    }
}

fn peer_ref(
    peer: &Peer,
    chats: &Vector<Box<Chat>>,
    users: &Vector<Box<User>>,
    premium_required: bool,
) -> Result<PeerRefDto, MtprotoError> {
    let peer_id = peer_chat_id(peer);
    for chat in vector_boxed_items(chats) {
        if let Some(found) = chat_ref(chat)?.filter(|found| found.peer_id == peer_id) {
            return Ok(PeerRefDto {
                premium_required,
                ..found
            });
        }
    }
    for user in vector_boxed_items(users) {
        let (id, title, username, bot) = user_title(user);
        if id == peer_id {
            return Ok(PeerRefDto {
                peer_id,
                title,
                username,
                kind: if bot { "bot".into() } else { "user".into() },
                premium_required,
                members_count: 0,
            });
        }
    }
    Ok(PeerRefDto {
        peer_id,
        title: String::new(),
        username: None,
        kind: "user".into(),
        premium_required,
        members_count: 0,
    })
}

fn title_of(
    peer_id: i64,
    chats: &Vector<Box<Chat>>,
    users: &Vector<Box<User>>,
) -> Result<String, MtprotoError> {
    for user in vector_boxed_items(users) {
        let (id, title, _, _) = user_title(user);
        if id == peer_id {
            return Ok(title);
        }
    }
    for chat in vector_boxed_items(chats) {
        if let Some(found) = chat_ref(chat)?.filter(|found| found.peer_id == peer_id) {
            return Ok(found.title);
        }
    }
    Ok(String::new())
}

fn vector_of<T>(items: Vec<Box<T>>) -> Box<Vector<Box<T>>> {
    let len = items.len() as u32;
    Box::new(Vector::Vector(VectorConstructor {
        field_0: len,
        field_1: items,
    }))
}

// ---------------------------------------------------------------- settings

fn reactions_of(value: Option<&ChatReactions>) -> (String, Vec<String>, bool) {
    match value {
        Some(ChatReactions::ChatReactionsAll(all)) => {
            ("all".into(), Vec::new(), all.allow_custom.is_some())
        }
        Some(ChatReactions::ChatReactionsNone(_)) => ("none".into(), Vec::new(), false),
        Some(ChatReactions::ChatReactionsSome(some)) => (
            "some".into(),
            vector_boxed_items(&some.reactions)
                .map(|reaction| match reaction {
                    Reaction::ReactionEmoji(emoji) => emoji.emoticon.clone(),
                    Reaction::ReactionCustomEmoji(custom) => {
                        format!("custom:{}", custom.document_id)
                    }
                    Reaction::ReactionPaid(_) => "paid".into(),
                    Reaction::ReactionEmpty(_) => String::new(),
                })
                .collect(),
            false,
        ),
        None => ("all".into(), Vec::new(), false),
    }
}

fn peer_color(value: Option<&PeerColor>) -> (i32, i64) {
    match value {
        Some(PeerColor::PeerColor(color)) => (
            color.color.unwrap_or(-1),
            color.background_emoji_id.unwrap_or(0),
        ),
        _ => (-1, 0),
    }
}

fn emoji_status_id(value: Option<&EmojiStatus>) -> i64 {
    match value {
        Some(EmojiStatus::EmojiStatus(status)) => status.document_id,
        _ => 0,
    }
}

/// Full Manage settings snapshot (`messages.getFullChat` /
/// `channels.getFullChannel`).
#[uniffi::export]
pub fn get_group_manage_settings(
    handle: u64,
    chat_id: i64,
) -> Result<GroupManageSettingsDto, FfiError> {
    run(handle, |state| {
        let peer = require_usable_peer(&state.peers, chat_id)?.clone();
        if peer.kind == PeerKind::User {
            return Err(MtprotoError::Message(
                "a group or channel is required".into(),
            ));
        }
        let response: MessagesChatFull = match peer.kind {
            PeerKind::Chat => mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetFullChatRequest { chat_id: peer.id },
            )?,
            _ => mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                ChannelsGetFullChannelRequest {
                    channel: Box::new(InputChannel::InputChannel(InputChannelConstructor {
                        channel_id: peer.id,
                        access_hash: peer.access_hash,
                    })),
                },
            )?,
        };
        let MessagesChatFull::MessagesChatFull(full) = response;
        let mut settings = GroupManageSettingsDto {
            kind: String::new(),
            slowmode_seconds: 0,
            signatures: false,
            signature_profiles: false,
            noforwards: false,
            join_request: false,
            hidden_prehistory: false,
            antispam: false,
            can_view_stats: false,
            can_view_revenue: false,
            can_view_stars_revenue: false,
            can_delete: false,
            linked_chat_id: 0,
            linked_monoforum_id: 0,
            monoforum: false,
            ttl_period: 0,
            reactions_mode: "all".into(),
            reactions: Vec::new(),
            reactions_limit: 0,
            reactions_allow_custom: false,
            paid_reactions_available: false,
            emoji_status_document_id: 0,
            color: -1,
            profile_color: -1,
            background_emoji_id: 0,
            profile_background_emoji_id: 0,
            boosts_applied: 0,
            boosts_unrestrict: 0,
            participants_count: 0,
            kicked_count: 0,
            banned_count: 0,
            call_id: 0,
            call_access_hash: 0,
            default_send_as_id: 0,
            groupcall_join_as_id: 0,
            has_welcome_messages: false,
            paid_messages_stars: 0,
            broadcast_messages_allowed: false,
            participants_hidden: false,
            pending_suggestions: Vec::new(),
        };
        match full.full_chat.as_ref() {
            ChatFull::ChannelFull(value) => {
                settings.hidden_prehistory = value.hidden_prehistory.is_some();
                settings.can_view_stats = value.can_view_stats.is_some();
                settings.can_delete = value.can_delete_channel.is_some();
                settings.antispam = value.antispam.is_some();
                settings.participants_hidden = value.participants_hidden.is_some();
                settings.can_view_revenue = value.can_view_revenue.is_some();
                settings.can_view_stars_revenue = value.can_view_stars_revenue.is_some();
                settings.has_welcome_messages = value.has_welcome_messages.is_some();
                settings.paid_reactions_available =
                    value.paid_reactions_available.is_some();
                settings.participants_count = value.participants_count.unwrap_or(0);
                settings.kicked_count = value.kicked_count.unwrap_or(0);
                settings.banned_count = value.banned_count.unwrap_or(0);
                settings.linked_chat_id = value
                    .linked_chat_id
                    .map(chat_id_for_channel)
                    .unwrap_or(0);
                settings.slowmode_seconds = value.slowmode_seconds.unwrap_or(0);
                if let Some(call) = value.call.as_deref() {
                    if let InputGroupCall::InputGroupCall(call) = call {
                        settings.call_id = call.id;
                        settings.call_access_hash = call.access_hash;
                    }
                }
                settings.ttl_period = value.ttl_period.unwrap_or(0);
                settings.groupcall_join_as_id = value
                    .groupcall_default_join_as
                    .as_deref()
                    .map(peer_chat_id)
                    .unwrap_or(0);
                settings.default_send_as_id = value
                    .default_send_as
                    .as_deref()
                    .map(peer_chat_id)
                    .unwrap_or(0);
                let (mode, reactions, allow_custom) =
                    reactions_of(value.available_reactions.as_deref());
                settings.reactions_mode = mode;
                settings.reactions = reactions;
                settings.reactions_allow_custom = allow_custom;
                settings.reactions_limit = value.reactions_limit.unwrap_or(0);
                settings.boosts_applied = value.boosts_applied.unwrap_or(0);
                settings.boosts_unrestrict = value.boosts_unrestrict.unwrap_or(0);
                settings.paid_messages_stars = value.send_paid_messages_stars.unwrap_or(0);
                settings.pending_suggestions = value
                    .pending_suggestions
                    .as_deref()
                    .map(|items| vector_items(items).to_vec())
                    .unwrap_or_default();
            }
            ChatFull::CommunityFull(_) => return Err(unknown("CommunityFull")),
            ChatFull::ChatFull(value) => {
                settings.has_welcome_messages = value.has_welcome_messages.is_some();
                if let Some(call) = value.call.as_deref() {
                    if let InputGroupCall::InputGroupCall(call) = call {
                        settings.call_id = call.id;
                        settings.call_access_hash = call.access_hash;
                    }
                }
                settings.ttl_period = value.ttl_period.unwrap_or(0);
                settings.groupcall_join_as_id = value
                    .groupcall_default_join_as
                    .as_deref()
                    .map(peer_chat_id)
                    .unwrap_or(0);
                let (mode, reactions, allow_custom) =
                    reactions_of(value.available_reactions.as_deref());
                settings.reactions_mode = mode;
                settings.reactions = reactions;
                settings.reactions_allow_custom = allow_custom;
                settings.reactions_limit = value.reactions_limit.unwrap_or(0);
            }
        }
        for chat in vector_boxed_items(&full.chats) {
            match chat {
                Chat::Chat(value) if peer.kind == PeerKind::Chat && value.id == peer.id => {
                    settings.kind = "chat".into();
                    settings.noforwards = value.noforwards.is_some();
                    settings.participants_count = value.participants_count;
                    settings.can_delete = value.creator.is_some();
                }
                Chat::Channel(value)
                    if peer.kind == PeerKind::Channel && value.id == peer.id =>
                {
                    let broadcast = value.broadcast.is_some() && value.megagroup.is_none();
                    settings.kind = if broadcast { "channel" } else { "group" }.into();
                    settings.signatures = value.signatures.is_some();
                    settings.signature_profiles = value.signature_profiles.is_some();
                    settings.noforwards = value.noforwards.is_some();
                    settings.join_request = value.join_request.is_some();
                    settings.monoforum = value.monoforum.is_some();
                    settings.broadcast_messages_allowed =
                        value.broadcast_messages_allowed.is_some();
                    settings.linked_monoforum_id = value
                        .linked_monoforum_id
                        .map(chat_id_for_channel)
                        .unwrap_or(0);
                    settings.emoji_status_document_id =
                        emoji_status_id(value.emoji_status.as_deref());
                    let (color, background) = peer_color(value.color.as_deref());
                    settings.color = color;
                    settings.background_emoji_id = background;
                    let (profile_color, profile_background) =
                        peer_color(value.profile_color.as_deref());
                    settings.profile_color = profile_color;
                    settings.profile_background_emoji_id = profile_background;
                    if settings.participants_count == 0 {
                        settings.participants_count = value.participants_count.unwrap_or(0);
                    }
                    if settings.paid_messages_stars == 0 {
                        settings.paid_messages_stars =
                            value.send_paid_messages_stars.unwrap_or(0);
                    }
                }
                _ => {}
            }
        }
        if settings.kind.is_empty() {
            return Err(MtprotoError::Message(
                "group or channel missing from server response".into(),
            ));
        }
        Ok(settings)
    })
}

/// One Manage write that answers with `Updates`; enqueues them like every
/// other management write so cursors and the chat list stay consistent.
fn build_request<R>(
    build: impl FnOnce(&mut ClientState) -> Result<R, MtprotoError>,
    state: &mut ClientState,
) -> Result<R, MtprotoError> {
    build(state)
}

macro_rules! updates_write {
    ($handle:expr, $build:expr) => {
        run($handle, |state| {
            let request = build_request($build, state)?;
            let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                request,
            )?;
            apply_updates(state, &response)
        })
    };
}

#[uniffi::export]
pub fn set_slow_mode(handle: u64, chat_id: i64, seconds: i32) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsToggleSlowModeRequest {
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            seconds,
        })
    })
}

#[uniffi::export]
pub fn set_signatures(
    handle: u64,
    chat_id: i64,
    enabled: bool,
    profiles: bool,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsToggleSignaturesRequest {
            flags: bits(&[(enabled, 0), (profiles, 1)]),
            signatures_enabled: flag(enabled),
            profiles_enabled: flag(profiles),
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
        })
    })
}

/// Groups this account may link as the channel's discussion group.
#[uniffi::export]
pub fn get_discussion_groups(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<PeerRefDto>, FfiError> {
    let _ = chat_id;
    run(handle, |state| {
        let response: MessagesChats = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            ChannelsGetGroupsForDiscussionRequest {},
        )?;
        let chats = match response {
            MessagesChats::MessagesChats(value) => value.chats,
            MessagesChats::MessagesChatsSlice(value) => value.chats,
        };
        vector_boxed_items(&chats)
            .filter_map(|chat| chat_ref(chat).transpose())
            .collect::<Result<Vec<_>, MtprotoError>>()
    })
}

/// Link (`group_chat_id` != 0) or unlink (0) the discussion group.
#[uniffi::export]
pub fn set_discussion_group(
    handle: u64,
    chat_id: i64,
    group_chat_id: i64,
) -> Result<(), FfiError> {
    run(handle, |state| {
        let broadcast = channel_peer(&state.peers, chat_id)?;
        let group = if group_chat_id == 0 {
            InputChannel::InputChannelEmpty(InputChannelEmptyConstructor {})
        } else {
            channel_peer(&state.peers, group_chat_id)?
        };
        let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            ChannelsSetDiscussionGroupRequest {
                broadcast: Box::new(broadcast),
                group: Box::new(group),
            },
        )?;
        confirm(response, "discussion group change")
    })
}

/// Direct messages (monoforum) price in Stars; 0 stars with
/// `broadcast_allowed` keeps direct messages open for free.
#[uniffi::export]
pub fn set_direct_messages_price(
    handle: u64,
    chat_id: i64,
    stars: i64,
    broadcast_allowed: bool,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsUpdatePaidMessagesPriceRequest {
            flags: bits(&[(broadcast_allowed, 0)]),
            broadcast_messages_allowed: flag(broadcast_allowed),
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            send_paid_messages_stars: stars,
        })
    })
}

#[uniffi::export]
pub fn set_no_forwards(handle: u64, chat_id: i64, enabled: bool) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(MessagesToggleNoForwardsRequest {
            flags: 0,
            peer: Box::new(group_peer(&state.peers, chat_id)?),
            enabled: bool_box(enabled),
            request_msg_id: None,
        })
    })
}

#[uniffi::export]
pub fn set_pre_history_hidden(
    handle: u64,
    chat_id: i64,
    enabled: bool,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsTogglePreHistoryHiddenRequest {
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            enabled: bool_box(enabled),
        })
    })
}

#[uniffi::export]
pub fn set_group_history_ttl(handle: u64, chat_id: i64, period: i32) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(MessagesSetHistoryTtlRequest {
            peer: Box::new(group_peer(&state.peers, chat_id)?),
            period,
        })
    })
}

#[uniffi::export]
pub fn set_join_request(
    handle: u64,
    chat_id: i64,
    enabled: bool,
    apply_to_invites: bool,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsToggleJoinRequestRequest {
            flags: bits(&[(apply_to_invites, 1)]),
            apply_to_invites: flag(apply_to_invites),
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            enabled: bool_box(enabled),
            guard_bot: None,
        })
    })
}

#[uniffi::export]
pub fn set_anti_spam(handle: u64, chat_id: i64, enabled: bool) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsToggleAntiSpamRequest {
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            enabled: bool_box(enabled),
        })
    })
}

/// `mode` is `all`, `some` or `none`; `reactions` holds emoticons,
/// `custom:<document_id>` or `paid` for `some`. `limit` 0 leaves the
/// server default untouched.
#[uniffi::export]
pub fn set_available_reactions(
    handle: u64,
    chat_id: i64,
    mode: String,
    reactions: Vec<String>,
    limit: i32,
    allow_custom: bool,
    paid_enabled: Option<bool>,
) -> Result<(), FfiError> {
    let available = match mode.as_str() {
        "all" => ChatReactions::ChatReactionsAll(ChatReactionsAllConstructor {
            flags: bits(&[(allow_custom, 0)]),
            allow_custom: flag(allow_custom),
        }),
        "none" => ChatReactions::ChatReactionsNone(ChatReactionsNoneConstructor {}),
        "some" => {
            let items = reactions
                .iter()
                .map(|item| {
                    if item == "paid" {
                        Ok(Box::new(Reaction::ReactionPaid(ReactionPaidConstructor {})))
                    } else if let Some(id) = item.strip_prefix("custom:") {
                        let document_id = id.parse::<i64>().map_err(|_| {
                            MtprotoError::Message(format!("invalid custom reaction {item}"))
                        })?;
                        Ok(Box::new(Reaction::ReactionCustomEmoji(
                            ReactionCustomEmojiConstructor { document_id },
                        )))
                    } else if item.is_empty() {
                        Err(MtprotoError::Message("empty reaction".into()))
                    } else {
                        Ok(Box::new(Reaction::ReactionEmoji(ReactionEmojiConstructor {
                            emoticon: item.clone(),
                        })))
                    }
                })
                .collect::<Result<Vec<_>, MtprotoError>>()?;
            ChatReactions::ChatReactionsSome(ChatReactionsSomeConstructor {
                reactions: vector_of(items),
            })
        }
        _ => {
            return Err(FfiError::Message(format!(
                "unknown reactions mode {mode}"
            )));
        }
    };
    updates_write!(handle, |state: &mut ClientState| {
        Ok(MessagesSetChatAvailableReactionsRequest {
            flags: bits(&[(limit > 0, 0), (paid_enabled.is_some(), 1)]),
            peer: Box::new(group_peer(&state.peers, chat_id)?),
            available_reactions: Box::new(available.clone()),
            reactions_limit: (limit > 0).then_some(limit),
            paid_enabled: paid_enabled.map(bool_box),
        })
    })
}

/// `document_id` 0 clears the channel emoji status.
#[uniffi::export]
pub fn set_channel_emoji_status(
    handle: u64,
    chat_id: i64,
    document_id: i64,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        let status = if document_id == 0 {
            EmojiStatus::EmojiStatusEmpty(EmojiStatusEmptyConstructor {})
        } else {
            EmojiStatus::EmojiStatus(EmojiStatusConstructor {
                flags: 0,
                document_id,
                until: None,
            })
        };
        Ok(ChannelsUpdateEmojiStatusRequest {
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            emoji_status: Box::new(status),
        })
    })
}

/// `color` -1 and `background_emoji_id` 0 clear both.
#[uniffi::export]
pub fn set_channel_color(
    handle: u64,
    chat_id: i64,
    for_profile: bool,
    color: i32,
    background_emoji_id: i64,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(ChannelsUpdateColorRequest {
            flags: bits(&[
                (background_emoji_id != 0, 0),
                (for_profile, 1),
                (color >= 0, 2),
            ]),
            for_profile: flag(for_profile),
            channel: Box::new(channel_peer(&state.peers, chat_id)?),
            color: (color >= 0).then_some(color),
            background_emoji_id: (background_emoji_id != 0).then_some(background_emoji_id),
        })
    })
}

/// Banned (`kicked = false`, restricted members) or removed
/// (`kicked = true`) participants.
#[uniffi::export]
pub fn get_banned_participants(
    handle: u64,
    chat_id: i64,
    kicked: bool,
    offset: i32,
    limit: i32,
) -> Result<BannedParticipantsDto, FfiError> {
    run(handle, |state| {
        let filter = if kicked {
            ChannelParticipantsFilter::ChannelParticipantsKicked(
                ChannelParticipantsKickedConstructor { q: String::new() },
            )
        } else {
            ChannelParticipantsFilter::ChannelParticipantsBanned(
                ChannelParticipantsBannedConstructor { q: String::new() },
            )
        };
        let response: ChannelsChannelParticipants =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                ChannelsGetParticipantsRequest {
                    channel: Box::new(channel_peer(&state.peers, chat_id)?),
                    filter: Box::new(filter),
                    offset,
                    limit,
                    hash: 0,
                },
            )?;
        let ChannelsChannelParticipants::ChannelsChannelParticipants(page) = response else {
            return Err(MtprotoError::Message("participants not modified".into()));
        };
        let participants = vector_boxed_items(&page.participants)
            .filter_map(|participant| match participant {
                ChannelParticipant::ChannelParticipantBanned(value) => {
                    let peer_id = peer_chat_id(&value.peer);
                    let username = vector_boxed_items(&page.users).find_map(|user| {
                        let (id, _, username, _) = user_title(user);
                        (id == peer_id).then_some(username).flatten()
                    });
                    let until_date = match value.banned_rights.as_ref() {
                        ChatBannedRights::ChatBannedRights(rights) => rights.until_date,
                    };
                    Some(title_of(peer_id, &page.chats, &page.users).map(|title| {
                        BannedParticipantDto {
                            peer_id,
                            title,
                            username,
                            date: value.date,
                            kicked_by: value.kicked_by,
                            left: value.left.is_some(),
                            until_date,
                        }
                    }))
                }
                _ => None,
            })
            .collect::<Result<Vec<_>, MtprotoError>>()?;
        Ok(BannedParticipantsDto {
            count: page.count,
            participants,
        })
    })
}

/// Delete the group/channel from Manage. The server refuses for anyone
/// but the creator (or when `can_delete_channel` is absent).
#[uniffi::export]
pub fn delete_group_or_channel(handle: u64, chat_id: i64) -> Result<(), FfiError> {
    run(handle, |state| {
        let peer = require_usable_peer(&state.peers, chat_id)?.clone();
        match peer.kind {
            PeerKind::Chat => {
                let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesDeleteChatRequest { chat_id: peer.id },
                )?;
                confirm(response, "group deletion")
            }
            PeerKind::Channel => {
                let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    ChannelsDeleteChannelRequest {
                        channel: Box::new(channel_peer(&state.peers, chat_id)?),
                    },
                )?;
                apply_updates(state, &response)
            }
            PeerKind::User => Err(MtprotoError::Message(
                "a group or channel is required".into(),
            )),
        }
    })
}

// ---------------------------------------------------------------- welcome

#[uniffi::export]
pub fn get_welcome_messages(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<WelcomeMessageDto>, FfiError> {
    run(handle, |state| {
        let response: EphemeralWelcomeMessages =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                EphemeralGetWelcomeMessagesRequest {
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    hash: 0,
                },
            )?;
        let messages = match response {
            EphemeralWelcomeMessages::EphemeralWelcomeMessages(value) => value.messages,
            EphemeralWelcomeMessages::EphemeralWelcomeMessagesNotModified(_) => {
                return Ok(Vec::new());
            }
        };
        Ok(vector_boxed_items(&messages)
            .map(|message| match message {
                EphemeralMessage::EphemeralMessage(value) => WelcomeMessageDto {
                    id: value.id,
                    message: value.message.clone(),
                    date: value.date,
                    from_id: peer_chat_id(&value.from_id),
                },
            })
            .collect())
    })
}

/// Adds one welcome message template (`ephemeral.sendMessage` with the
/// `welcome` flag, addressed to this account as the template receiver).
#[uniffi::export]
pub fn send_welcome_message(
    handle: u64,
    chat_id: i64,
    message: String,
) -> Result<(), FfiError> {
    if message.trim().is_empty() {
        return Err(FfiError::Message("welcome message is empty".into()));
    }
    updates_write!(handle, |state: &mut ClientState| {
        let self_id = state
            .user_id
            .ok_or_else(|| MtprotoError::Message("not signed in".into()))?;
        Ok(EphemeralSendMessageRequest {
            flags: bits(&[(true, 7), (true, 8)]),
            invert_media: None,
            welcome: flag(true),
            anchor: None,
            noforwards: None,
            peer: Some(Box::new(group_peer(&state.peers, chat_id)?)),
            receiver_id: Box::new(user_peer(&state.peers, self_id)?),
            query_id: None,
            message: message.clone(),
            entities: None,
            media: None,
            reply_markup: None,
            rich_message: None,
            random_id: random_id(),
            reply_to: None,
        })
    })
}

#[uniffi::export]
pub fn delete_welcome_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<(), FfiError> {
    run(handle, |state| {
        let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            EphemeralDeleteWelcomeMessageRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                id: message_id,
            },
        )?;
        confirm(response, "welcome message deletion")
    })
}

#[uniffi::export]
pub fn delete_all_welcome_messages(handle: u64, chat_id: i64) -> Result<(), FfiError> {
    run(handle, |state| {
        let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            EphemeralDeleteAllWelcomeMessagesRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        confirm(response, "welcome messages deletion")
    })
}

// ---------------------------------------------------------------- group call

fn participant_dto(
    participant: &GroupCallParticipant,
    chats: &Vector<Box<Chat>>,
    users: &Vector<Box<User>>,
) -> Result<GroupCallParticipantDto, MtprotoError> {
    match participant {
        GroupCallParticipant::GroupCallParticipant(value) => {
            let peer_id = peer_chat_id(&value.peer);
            Ok(GroupCallParticipantDto {
                peer_id,
                title: title_of(peer_id, chats, users)?,
                muted: value.muted.is_some(),
                can_self_unmute: value.can_self_unmute.is_some(),
                left: value.left.is_some(),
                is_self: value.self_.is_some(),
                raise_hand_rating: value.raise_hand_rating.unwrap_or(0),
                volume: value.volume.unwrap_or(0),
                source: value.source,
                date: value.date,
                video_joined: value.video_joined.is_some(),
                about: value.about.clone(),
                video_sources: value
                    .video
                    .as_ref()
                    .map(|video| match video.as_ref() {
                        GroupCallParticipantVideo::GroupCallParticipantVideo(video) => {
                            vector_boxed_items(&video.source_groups)
                                .flat_map(|group| match group {
                                    GroupCallParticipantVideoSourceGroup::GroupCallParticipantVideoSourceGroup(group) => {
                                        vector_items(&group.sources).to_vec()
                                    }
                                })
                                .collect()
                        }
                    })
                    .unwrap_or_default(),
            })
        }
    }
}

fn group_call_dto(
    call: &GroupCall,
    participants: Vec<GroupCallParticipantDto>,
    next_offset: String,
) -> Result<GroupCallDto, MtprotoError> {
    match call {
        GroupCall::GroupCall(value) => Ok(GroupCallDto {
            id: value.id,
            access_hash: value.access_hash,
            title: value.title.clone(),
            participants_count: value.participants_count,
            join_muted: value.join_muted.is_some(),
            can_change_join_muted: value.can_change_join_muted.is_some(),
            messages_enabled: value.messages_enabled.is_some(),
            can_change_messages_enabled: value.can_change_messages_enabled.is_some(),
            record_start_date: value.record_start_date.unwrap_or(0),
            record_video_active: value.record_video_active.is_some(),
            schedule_date: value.schedule_date.unwrap_or(0),
            schedule_subscribed: value.schedule_start_subscribed.is_some(),
            rtmp_stream: value.rtmp_stream.is_some(),
            creator: value.creator.is_some(),
            can_start_video: value.can_start_video.is_some(),
            invite_link: value.invite_link.clone(),
            participants,
            next_offset,
        }),
        GroupCall::GroupCallDiscarded(value) => Err(MtprotoError::Message(format!(
            "group call {} already ended",
            value.id
        ))),
    }
}

fn call_from_updates(updates: &Updates) -> Option<GroupCallDto> {
    let list: &[Box<Update>] = match updates {
        Updates::Updates(value) => vector_items(&value.updates),
        Updates::UpdatesCombined(value) => vector_items(&value.updates),
        Updates::UpdateShort(value) => {
            return match value.update.as_ref() {
                Update::UpdateGroupCall(call) => {
                    group_call_dto(&call.call, Vec::new(), String::new()).ok()
                }
                _ => None,
            };
        }
        _ => return None,
    };
    list.iter().find_map(|update| match update.as_ref() {
        Update::UpdateGroupCall(call) => {
            group_call_dto(&call.call, Vec::new(), String::new()).ok()
        }
        _ => None,
    })
}

/// Start a video chat / live stream now, or schedule it
/// (`schedule_date` in the future). `rtmp` starts an RTMP live stream.
#[uniffi::export]
pub fn create_group_call(
    handle: u64,
    chat_id: i64,
    title: Option<String>,
    schedule_date: i32,
    rtmp: bool,
) -> Result<GroupCallDto, FfiError> {
    run(handle, |state| {
        let title = title.clone().filter(|value| !value.trim().is_empty());
        let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneCreateGroupCallRequest {
                flags: bits(&[(title.is_some(), 0), (schedule_date > 0, 1), (rtmp, 2)]),
                rtmp_stream: flag(rtmp),
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                random_id: random_id() as i32,
                title,
                schedule_date: (schedule_date > 0).then_some(schedule_date),
            },
        )?;
        let call = call_from_updates(&response);
        apply_updates(state, &response)?;
        call.ok_or_else(|| {
            MtprotoError::Message("group call missing from server response".into())
        })
    })
}

#[uniffi::export]
pub fn get_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    limit: i32,
) -> Result<GroupCallDto, FfiError> {
    run(handle, |state| {
        let response: PhoneGroupCall = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneGetGroupCallRequest {
                call: Box::new(input_call(call_id, call_access_hash)?),
                limit,
            },
        )?;
        let PhoneGroupCall::PhoneGroupCall(value) = response;
        let participants = vector_boxed_items(&value.participants)
            .map(|participant| participant_dto(participant, &value.chats, &value.users))
            .collect::<Result<Vec<_>, MtprotoError>>()?;
        group_call_dto(&value.call, participants, value.participants_next_offset)
    })
}

#[uniffi::export]
pub fn get_group_call_participants(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    offset: String,
    limit: i32,
) -> Result<GroupCallParticipantsDto, FfiError> {
    run(handle, |state| {
        let response: PhoneGroupParticipants = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneGetGroupParticipantsRequest {
                call: Box::new(input_call(call_id, call_access_hash)?),
                ids: vector_of(Vec::new()),
                sources: Box::new(Vector::Vector(VectorConstructor {
                    field_0: 0,
                    field_1: Vec::new(),
                })),
                offset: offset.clone(),
                limit,
            },
        )?;
        let PhoneGroupParticipants::PhoneGroupParticipants(value) = response;
        Ok(GroupCallParticipantsDto {
            count: value.count,
            participants: vector_boxed_items(&value.participants)
                .map(|participant| participant_dto(participant, &value.chats, &value.users))
                .collect::<Result<Vec<_>, MtprotoError>>()?,
            next_offset: value.next_offset,
        })
    })
}

macro_rules! call_write {
    ($handle:expr, $build:expr) => {
        updates_write!($handle, $build)
    };
}

#[uniffi::export]
pub fn start_scheduled_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneStartScheduledGroupCallRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
        })
    })
}

#[uniffi::export]
pub fn discard_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneDiscardGroupCallRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
        })
    })
}

#[uniffi::export]
pub fn edit_group_call_title(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    title: String,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneEditGroupCallTitleRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
            title: title.clone(),
        })
    })
}

#[uniffi::export]
pub fn set_group_call_settings(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    join_muted: Option<bool>,
    messages_enabled: Option<bool>,
    reset_invite_hash: bool,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneToggleGroupCallSettingsRequest {
            flags: bits(&[
                (join_muted.is_some(), 0),
                (reset_invite_hash, 1),
                (messages_enabled.is_some(), 2),
            ]),
            reset_invite_hash: flag(reset_invite_hash),
            call: Box::new(input_call(call_id, call_access_hash)?),
            join_muted: join_muted.map(bool_box),
            messages_enabled: messages_enabled.map(bool_box),
            send_paid_messages_stars: None,
        })
    })
}

/// Start/stop recording the video chat or live stream.
#[uniffi::export]
pub fn set_group_call_record(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    start: bool,
    video: bool,
    title: Option<String>,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneToggleGroupCallRecordRequest {
            flags: bits(&[(start, 0), (title.is_some(), 1), (video, 2)]),
            start: flag(start),
            video: flag(video),
            call: Box::new(input_call(call_id, call_access_hash)?),
            title: title.clone(),
            video_portrait: video.then(|| bool_box(false)),
        })
    })
}

/// Mute/unmute, raise/lower hand or set volume for one participant.
/// The server enforces who may change whom.
#[uniffi::export]
pub fn edit_group_call_participant(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    peer_id: i64,
    muted: Option<bool>,
    raise_hand: Option<bool>,
    volume: Option<i32>,
    video_stopped: Option<bool>,
) -> Result<(), FfiError> {
    call_write!(handle, |state: &mut ClientState| {
        Ok(PhoneEditGroupCallParticipantRequest {
            flags: bits(&[
                (muted.is_some(), 0),
                (volume.is_some(), 1),
                (raise_hand.is_some(), 2),
                (video_stopped.is_some(), 3),
            ]),
            call: Box::new(input_call(call_id, call_access_hash)?),
            participant: Box::new(any_peer(&state.peers, peer_id)?),
            muted: muted.map(bool_box),
            volume,
            raise_hand: raise_hand.map(bool_box),
            video_stopped: video_stopped.map(bool_box),
            video_paused: None,
            presentation_paused: None,
        })
    })
}

#[uniffi::export]
pub fn invite_to_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    user_ids: Vec<i64>,
) -> Result<(), FfiError> {
    if user_ids.is_empty() {
        return Err(FfiError::Message("no users to invite".into()));
    }
    call_write!(handle, |state: &mut ClientState| {
        let users = user_ids
            .iter()
            .map(|id| user_peer(&state.peers, *id).map(Box::new))
            .collect::<Result<Vec<_>, MtprotoError>>()?;
        Ok(PhoneInviteToGroupCallRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
            users: vector_of(users),
        })
    })
}

fn connection_from_updates(updates: &Updates) -> Option<String> {
    let list: &[Box<Update>] = match updates {
        Updates::Updates(value) => vector_items(&value.updates),
        Updates::UpdatesCombined(value) => vector_items(&value.updates),
        Updates::UpdateShort(value) => {
            return match value.update.as_ref() {
                Update::UpdateGroupCallConnection(connection)
                    if connection.presentation.is_none() =>
                {
                    match connection.params.as_ref() {
                        DataJson::DataJson(data) => Some(data.data.clone()),
                    }
                }
                _ => None,
            };
        }
        _ => return None,
    };
    list.iter().find_map(|update| match update.as_ref() {
        Update::UpdateGroupCallConnection(connection) if connection.presentation.is_none() => {
            match connection.params.as_ref() {
                DataJson::DataJson(data) => Some(data.data.clone()),
            }
        }
        _ => None,
    })
}

/// Join the group call media (`phone.joinGroupCall`). `params_json` is the
/// SFU join payload built by the WebRTC engine (ufrag/pwd/fingerprints/
/// ssrc); the returned transport parameters come from the server's
/// `updateGroupCallConnection`. `join_as_id` 0 joins as the account itself.
#[uniffi::export]
pub fn join_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    join_as_id: i64,
    muted: bool,
    video_stopped: bool,
    params_json: String,
) -> Result<GroupCallConnectionDto, FfiError> {
    run(handle, |state| {
        let join_as = if join_as_id == 0 {
            InputPeer::InputPeerSelf(InputPeerSelfConstructor {})
        } else {
            any_peer(&state.peers, join_as_id)?
        };
        let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneJoinGroupCallRequest {
                flags: bits(&[(muted, 0), (video_stopped, 2)]),
                muted: flag(muted),
                video_stopped: flag(video_stopped),
                call: Box::new(input_call(call_id, call_access_hash)?),
                join_as: Box::new(join_as),
                invite_hash: None,
                public_key: None,
                block: None,
                params: Box::new(DataJson::DataJson(DataJsonConstructor {
                    data: params_json.clone(),
                })),
            },
        )?;
        let params = connection_from_updates(&response);
        apply_updates(state, &response)?;
        params
            .map(|params_json| GroupCallConnectionDto { params_json })
            .ok_or_else(|| {
                MtprotoError::Message(
                    "joinGroupCall response carried no updateGroupCallConnection".into(),
                )
            })
    })
}

/// Leave the group call media (`phone.leaveGroupCall`); `source` is the
/// SSRC this client joined with.
#[uniffi::export]
pub fn leave_group_call(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    source: i32,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneLeaveGroupCallRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
            source,
        })
    })
}

/// Create a conference call and join it in one step
/// (`phone.createConferenceCall` with `join=true` and the SFU join
/// payload), the migration target when a participant is added to a 1:1
/// call. Participants are then added with
/// `phone.inviteConferenceCallParticipant`.
#[uniffi::export]
pub fn create_conference_call(
    handle: u64,
    muted: bool,
    video_stopped: bool,
    params_json: String,
) -> Result<ConferenceCallDto, FfiError> {
    run(handle, |state| {
        let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneCreateConferenceCallRequest {
                // Bit 3 gates join/public_key/block/params together.
                flags: bits(&[(muted, 0), (video_stopped, 2), (true, 3)]),
                muted: flag(muted),
                video_stopped: flag(video_stopped),
                join: flag(true),
                random_id: random_id() as i32,
                public_key: None,
                block: None,
                params: Some(Box::new(DataJson::DataJson(DataJsonConstructor {
                    data: params_json.clone(),
                }))),
            },
        )?;
        let call = call_from_updates(&response);
        let params = connection_from_updates(&response);
        apply_updates(state, &response)?;
        match (call, params) {
            (Some(call), Some(params_json)) => {
                // The migrate discard reason names the conference by
                // its invite slug; export it now. Best effort: the
                // conference is created and joined either way.
                let slug = mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    PhoneExportGroupCallInviteRequest {
                        flags: 0,
                        can_self_unmute: None,
                        call: Box::new(input_call(call.id, call.access_hash)?),
                    },
                )
                .ok()
                .and_then(|invite: PhoneExportedGroupCallInvite| match invite {
                    PhoneExportedGroupCallInvite::PhoneExportedGroupCallInvite(
                        value,
                    ) => value
                        .link
                        .rsplit('/')
                        .next()
                        .filter(|slug| !slug.is_empty())
                        .map(str::to_owned),
                });
                Ok(ConferenceCallDto {
                    call_id: call.id,
                    call_access_hash: call.access_hash,
                    params_json,
                    slug,
                })
            }
            (None, _) => Err(MtprotoError::Message(
                "createConferenceCall response carried no group call".into(),
            )),
            (_, None) => Err(MtprotoError::Message(
                "createConferenceCall response carried no updateGroupCallConnection".into(),
            )),
        }
    })
}

/// Invite one user into a conference call
/// (`phone.inviteConferenceCallParticipant`).
#[uniffi::export]
pub fn invite_conference_call_participant(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    user_id: i64,
    video: bool,
) -> Result<(), FfiError> {
    call_write!(handle, |state: &mut ClientState| {
        Ok(PhoneInviteConferenceCallParticipantRequest {
            flags: bits(&[(video, 0)]),
            video: flag(video),
            call: Box::new(input_call(call_id, call_access_hash)?),
            user_id: Box::new(user_peer(&state.peers, user_id)?),
        })
    })
}

/// RTMP ingest URL + stream key for a channel/group live stream;
/// `revoke` rotates the key.
#[uniffi::export]
pub fn get_rtmp_url(handle: u64, chat_id: i64, revoke: bool) -> Result<RtmpUrlDto, FfiError> {
    run(handle, |state| {
        let response: PhoneGroupCallStreamRtmpUrl =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneGetGroupCallStreamRtmpUrlRequest {
                    flags: 0,
                    live_story: None,
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    revoke: bool_box(revoke),
                },
            )?;
        let PhoneGroupCallStreamRtmpUrl::PhoneGroupCallStreamRtmpUrl(value) = response;
        Ok(RtmpUrlDto {
            url: value.url,
            key: value.key,
        })
    })
}

#[uniffi::export]
pub fn get_group_call_join_as(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<PeerRefDto>, FfiError> {
    run(handle, |state| {
        let response: PhoneJoinAsPeers = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneGetGroupCallJoinAsRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        let PhoneJoinAsPeers::PhoneJoinAsPeers(value) = response;
        vector_boxed_items(&value.peers)
            .map(|peer| peer_ref(peer, &value.chats, &value.users, false))
            .collect::<Result<Vec<_>, MtprotoError>>()
    })
}

#[uniffi::export]
pub fn save_group_call_join_as(
    handle: u64,
    chat_id: i64,
    join_as_id: i64,
) -> Result<(), FfiError> {
    run(handle, |state| {
        let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PhoneSaveDefaultGroupCallJoinAsRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                join_as: Box::new(any_peer(&state.peers, join_as_id)?),
            },
        )?;
        confirm(response, "join-as change")
    })
}

#[uniffi::export]
pub fn set_group_call_start_subscription(
    handle: u64,
    call_id: i64,
    call_access_hash: i64,
    subscribed: bool,
) -> Result<(), FfiError> {
    call_write!(handle, |_state: &mut ClientState| {
        Ok(PhoneToggleGroupCallStartSubscriptionRequest {
            call: Box::new(input_call(call_id, call_access_hash)?),
            subscribed: bool_box(subscribed),
        })
    })
}

// ---------------------------------------------------------------- statistics

fn metric(key: &str, value: &StatsAbsValueAndPrev) -> StatMetricDto {
    match value {
        StatsAbsValueAndPrev::StatsAbsValueAndPrev(value) => StatMetricDto {
            key: key.into(),
            current: value.current,
            previous: value.previous,
        },
    }
}

fn graph_points(json: &str) -> Result<Vec<Vec<f64>>, String> {
    let value: serde_json::Value =
        serde_json::from_str(json).map_err(|error| format!("graph JSON: {error}"))?;
    let columns = value
        .get("columns")
        .and_then(|columns| columns.as_array())
        .ok_or_else(|| "graph JSON: no columns".to_string())?;
    // First column is x (timestamps); every column after it is a series.
    let series: Vec<Vec<f64>> = columns
        .iter()
        .skip(1)
        .filter_map(|column| column.as_array())
        .map(|column| {
            column
                .iter()
                .skip(1)
                .filter_map(|point| point.as_f64())
                .collect()
        })
        .filter(|points: &Vec<f64>| !points.is_empty())
        .collect();
    if series.is_empty() {
        return Err("graph JSON: no data series".into());
    }
    Ok(series)
}

fn stat_graph(
    state: &mut ClientState,
    key: &str,
    graph: &StatsGraph,
) -> StatGraphDto {
    let loaded = match graph {
        StatsGraph::StatsGraph(value) => match value.json.as_ref() {
            DataJson::DataJson(data) => graph_points(&data.data),
        },
        StatsGraph::StatsGraphAsync(value) => {
            let response: Result<StatsGraph, MtprotoError> =
                mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    StatsLoadAsyncGraphRequest {
                        flags: 0,
                        x: None,
                        token: value.token.clone(),
                    },
                );
            match response {
                Ok(StatsGraph::StatsGraph(loaded)) => match loaded.json.as_ref() {
                    DataJson::DataJson(data) => graph_points(&data.data),
                },
                Ok(StatsGraph::StatsGraphError(error)) => Err(error.error.clone()),
                Ok(StatsGraph::StatsGraphAsync(_)) => {
                    Err("graph still loading on server".into())
                }
                Err(error) => Err(error.to_string()),
            }
        }
        StatsGraph::StatsGraphError(error) => Err(error.error.clone()),
    };
    match loaded {
        Ok(series) if !series.is_empty() => StatGraphDto {
            key: key.into(),
            series,
            error: None,
        },
        Ok(_) => StatGraphDto {
            key: key.into(),
            series: Vec::new(),
            error: Some("graph has no data points".into()),
        },
        Err(error) => StatGraphDto {
            key: key.into(),
            series: Vec::new(),
            error: Some(error),
        },
    }
}

#[uniffi::export]
pub fn get_chat_stats(
    handle: u64,
    chat_id: i64,
    broadcast: bool,
) -> Result<ChatStatsDto, FfiError> {
    run(handle, |state| {
        let channel = channel_peer(&state.peers, chat_id)?;
        if broadcast {
            let response: StatsBroadcastStats =
                mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    StatsGetBroadcastStatsRequest {
                        flags: 0,
                        dark: None,
                        channel: Box::new(channel),
                    },
                )?;
            let StatsBroadcastStats::StatsBroadcastStats(value) = response;
            let (period_min, period_max) = match value.period.as_ref() {
                StatsDateRangeDays::StatsDateRangeDays(period) => {
                    (period.min_date, period.max_date)
                }
            };
            let enabled = match value.enabled_notifications.as_ref() {
                StatsPercentValue::StatsPercentValue(percent) => StatMetricDto {
                    key: "enabled_notifications_percent".into(),
                    current: if percent.total > 0.0 {
                        percent.part * 100.0 / percent.total
                    } else {
                        0.0
                    },
                    previous: 0.0,
                },
            };
            let tops = vector_boxed_items(&value.recent_posts_interactions)
                .map(|post| match post {
                    PostInteractionCounters::PostInteractionCountersMessage(post) => {
                        StatTopDto {
                            key: "recent_post".into(),
                            peer_id: 0,
                            title: format!("#{}", post.msg_id),
                            value: i64::from(post.views),
                            detail: format!(
                                "forwards:{} reactions:{}",
                                post.forwards, post.reactions
                            ),
                        }
                    }
                    PostInteractionCounters::PostInteractionCountersStory(post) => StatTopDto {
                        key: "recent_story".into(),
                        peer_id: 0,
                        title: format!("#{}", post.story_id),
                        value: i64::from(post.views),
                        detail: format!(
                            "forwards:{} reactions:{}",
                            post.forwards, post.reactions
                        ),
                    }
                })
                .collect();
            let graphs = vec![
                stat_graph(state, "growth", &value.growth_graph),
                stat_graph(state, "followers", &value.followers_graph),
                stat_graph(state, "mute", &value.mute_graph),
                stat_graph(state, "top_hours", &value.top_hours_graph),
                stat_graph(state, "interactions", &value.interactions_graph),
                stat_graph(state, "views_by_source", &value.views_by_source_graph),
                stat_graph(
                    state,
                    "new_followers_by_source",
                    &value.new_followers_by_source_graph,
                ),
                stat_graph(state, "languages", &value.languages_graph),
                stat_graph(
                    state,
                    "reactions_by_emotion",
                    &value.reactions_by_emotion_graph,
                ),
            ];
            Ok(ChatStatsDto {
                period_min,
                period_max,
                graphs,
                metrics: vec![
                    metric("followers", &value.followers),
                    metric("views_per_post", &value.views_per_post),
                    metric("shares_per_post", &value.shares_per_post),
                    metric("reactions_per_post", &value.reactions_per_post),
                    metric("views_per_story", &value.views_per_story),
                    metric("shares_per_story", &value.shares_per_story),
                    metric("reactions_per_story", &value.reactions_per_story),
                    enabled,
                ],
                tops,
            })
        } else {
            let response: StatsMegagroupStats =
                mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    StatsGetMegagroupStatsRequest {
                        flags: 0,
                        dark: None,
                        channel: Box::new(channel),
                    },
                )?;
            let StatsMegagroupStats::StatsMegagroupStats(value) = response;
            let (period_min, period_max) = match value.period.as_ref() {
                StatsDateRangeDays::StatsDateRangeDays(period) => {
                    (period.min_date, period.max_date)
                }
            };
            let empty_chats: Vector<Box<Chat>> = Vector::Vector(VectorConstructor {
                field_0: 0,
                field_1: Vec::new(),
            });
            let mut tops: Vec<StatTopDto> = Vec::new();
            for top in vector_boxed_items(&value.top_posters) {
                let StatsGroupTopPoster::StatsGroupTopPoster(top) = top;
                tops.push(StatTopDto {
                    key: "top_poster".into(),
                    peer_id: top.user_id,
                    title: title_of(top.user_id, &empty_chats, &value.users)?,
                    value: i64::from(top.messages),
                    detail: format!("avg_chars:{}", top.avg_chars),
                });
            }
            for top in vector_boxed_items(&value.top_admins) {
                let StatsGroupTopAdmin::StatsGroupTopAdmin(top) = top;
                tops.push(StatTopDto {
                    key: "top_admin".into(),
                    peer_id: top.user_id,
                    title: title_of(top.user_id, &empty_chats, &value.users)?,
                    value: i64::from(top.deleted + top.kicked + top.banned),
                    detail: format!(
                        "deleted:{} kicked:{} banned:{}",
                        top.deleted, top.kicked, top.banned
                    ),
                });
            }
            for top in vector_boxed_items(&value.top_inviters) {
                let StatsGroupTopInviter::StatsGroupTopInviter(top) = top;
                tops.push(StatTopDto {
                    key: "top_inviter".into(),
                    peer_id: top.user_id,
                    title: title_of(top.user_id, &empty_chats, &value.users)?,
                    value: i64::from(top.invitations),
                    detail: String::new(),
                });
            }
            let graphs = vec![
                stat_graph(state, "growth", &value.growth_graph),
                stat_graph(state, "members", &value.members_graph),
                stat_graph(
                    state,
                    "new_members_by_source",
                    &value.new_members_by_source_graph,
                ),
                stat_graph(state, "languages", &value.languages_graph),
                stat_graph(state, "messages", &value.messages_graph),
                stat_graph(state, "actions", &value.actions_graph),
                stat_graph(state, "top_hours", &value.top_hours_graph),
                stat_graph(state, "weekdays", &value.weekdays_graph),
            ];
            Ok(ChatStatsDto {
                period_min,
                period_max,
                graphs,
                metrics: vec![
                    metric("members", &value.members),
                    metric("messages", &value.messages),
                    metric("viewers", &value.viewers),
                    metric("posters", &value.posters),
                ],
                tops,
            })
        }
    })
}

// ---------------------------------------------------------------- admin log

fn admin_log_action(action: &ChannelAdminLogEventAction) -> (String, String) {
    use ChannelAdminLogEventAction as A;
    let (name, detail) = match action {
        A::ChannelAdminLogEventActionChangeTitle(value) => {
            ("ChangeTitle", format!("{} -> {}", value.prev_value, value.new_value))
        }
        A::ChannelAdminLogEventActionChangeAbout(value) => {
            ("ChangeAbout", format!("{} -> {}", value.prev_value, value.new_value))
        }
        A::ChannelAdminLogEventActionChangeUsername(value) => {
            ("ChangeUsername", format!("{} -> {}", value.prev_value, value.new_value))
        }
        A::ChannelAdminLogEventActionToggleSlowMode(value) => {
            ("ToggleSlowMode", format!("{}s -> {}s", value.prev_value, value.new_value))
        }
        A::ChannelAdminLogEventActionToggleSignatures(value) => {
            ("ToggleSignatures", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionToggleNoForwards(value) => {
            ("ToggleNoForwards", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionToggleAntiSpam(value) => {
            ("ToggleAntiSpam", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionTogglePreHistoryHidden(value) => {
            ("TogglePreHistoryHidden", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionChangeHistoryTtl(value) => {
            ("ChangeHistoryTtl", format!("{} -> {}", value.prev_value, value.new_value))
        }
        A::ChannelAdminLogEventActionChangeLinkedChat(value) => (
            "ChangeLinkedChat",
            format!("{} -> {}", value.prev_value, value.new_value),
        ),
        A::ChannelAdminLogEventActionParticipantJoin(_) => ("ParticipantJoin", String::new()),
        A::ChannelAdminLogEventActionParticipantLeave(_) => ("ParticipantLeave", String::new()),
        A::ChannelAdminLogEventActionParticipantInvite(value) => (
            "ParticipantInvite",
            format!("user:{}", participant_user_id(&value.participant)),
        ),
        A::ChannelAdminLogEventActionParticipantToggleBan(value) => (
            "ParticipantToggleBan",
            format!("user:{}", participant_user_id(&value.new_participant)),
        ),
        A::ChannelAdminLogEventActionParticipantToggleAdmin(value) => (
            "ParticipantToggleAdmin",
            format!("user:{}", participant_user_id(&value.new_participant)),
        ),
        A::ChannelAdminLogEventActionParticipantMute(value) => (
            "ParticipantMute",
            format!("user:{}", call_participant_peer_id(&value.participant)),
        ),
        A::ChannelAdminLogEventActionParticipantUnmute(value) => (
            "ParticipantUnmute",
            format!("user:{}", call_participant_peer_id(&value.participant)),
        ),
        A::ChannelAdminLogEventActionDeleteMessage(value) => (
            "DeleteMessage",
            format!("message:{}", message_id_of(&value.message)),
        ),
        A::ChannelAdminLogEventActionEditMessage(value) => (
            "EditMessage",
            format!("message:{}", message_id_of(&value.new_message)),
        ),
        A::ChannelAdminLogEventActionSendMessage(value) => (
            "SendMessage",
            format!("message:{}", message_id_of(&value.message)),
        ),
        A::ChannelAdminLogEventActionUpdatePinned(value) => (
            "UpdatePinned",
            format!("message:{}", message_id_of(&value.message)),
        ),
        A::ChannelAdminLogEventActionStartGroupCall(value) => (
            "StartGroupCall",
            format!("call:{}", group_call_id_of(&value.call)),
        ),
        A::ChannelAdminLogEventActionDiscardGroupCall(value) => (
            "DiscardGroupCall",
            format!("call:{}", group_call_id_of(&value.call)),
        ),
        A::ChannelAdminLogEventActionToggleGroupCallSetting(value) => (
            "ToggleGroupCallSetting",
            format!("join_muted:{}", bool_text(&value.join_muted)),
        ),
        A::ChannelAdminLogEventActionChangePhoto(_) => ("ChangePhoto", String::new()),
        A::ChannelAdminLogEventActionChangeStickerSet(_) => {
            ("ChangeStickerSet", String::new())
        }
        A::ChannelAdminLogEventActionChangeEmojiStickerSet(_) => {
            ("ChangeEmojiStickerSet", String::new())
        }
        A::ChannelAdminLogEventActionChangeLocation(value) => (
            "ChangeLocation",
            format!(
                "{} -> {}",
                location_text(&value.prev_value),
                location_text(&value.new_value)
            ),
        ),
        A::ChannelAdminLogEventActionDefaultBannedRights(_) => {
            ("DefaultBannedRights", String::new())
        }
        A::ChannelAdminLogEventActionStopPoll(value) => (
            "StopPoll",
            format!("message:{}", message_id_of(&value.message)),
        ),
        A::ChannelAdminLogEventActionChangeUsernames(value) => (
            "ChangeUsernames",
            format!(
                "{} -> {}",
                vector_items(&value.prev_value).join(", "),
                vector_items(&value.new_value).join(", ")
            ),
        ),
        A::ChannelAdminLogEventActionToggleForum(value) => {
            ("ToggleForum", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionCreateTopic(value) => {
            ("CreateTopic", format!("topic:{}", topic_id_of(&value.topic)))
        }
        A::ChannelAdminLogEventActionEditTopic(value) => {
            ("EditTopic", format!("topic:{}", topic_id_of(&value.new_topic)))
        }
        A::ChannelAdminLogEventActionDeleteTopic(value) => {
            ("DeleteTopic", format!("topic:{}", topic_id_of(&value.topic)))
        }
        A::ChannelAdminLogEventActionPinTopic(value) => (
            "PinTopic",
            format!(
                "topic {}",
                value
                    .new_topic
                    .as_ref()
                    .map(|topic| topic_id_of(topic))
                    .unwrap_or(0)
            ),
        ),
        A::ChannelAdminLogEventActionChangeAvailableReactions(_) => {
            ("ChangeAvailableReactions", String::new())
        }
        A::ChannelAdminLogEventActionChangeEmojiStatus(_) => {
            ("ChangeEmojiStatus", String::new())
        }
        A::ChannelAdminLogEventActionChangePeerColor(_) => {
            ("ChangePeerColor", String::new())
        }
        A::ChannelAdminLogEventActionChangeProfilePeerColor(_) => {
            ("ChangeProfilePeerColor", String::new())
        }
        A::ChannelAdminLogEventActionChangeWallpaper(_) => {
            ("ChangeWallpaper", String::new())
        }
        A::ChannelAdminLogEventActionExportedInviteDelete(value) => {
            ("ExportedInviteDelete", invite_link_of(&value.invite))
        }
        A::ChannelAdminLogEventActionExportedInviteRevoke(value) => {
            ("ExportedInviteRevoke", invite_link_of(&value.invite))
        }
        A::ChannelAdminLogEventActionExportedInviteEdit(value) => {
            ("ExportedInviteEdit", invite_link_of(&value.new_invite))
        }
        A::ChannelAdminLogEventActionParticipantJoinByInvite(value) => (
            "ParticipantJoinByInvite",
            invite_link_of(&value.invite),
        ),
        A::ChannelAdminLogEventActionParticipantJoinByRequest(value) => (
            "ParticipantJoinByRequest",
            invite_link_of(&value.invite),
        ),
        A::ChannelAdminLogEventActionParticipantVolume(value) => (
            "ParticipantVolume",
            format!("user:{}", call_participant_peer_id(&value.participant)),
        ),
        A::ChannelAdminLogEventActionToggleInvites(value) => {
            ("ToggleInvites", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionToggleSignatureProfiles(value) => {
            ("ToggleSignatureProfiles", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionToggleAutotranslation(value) => {
            ("ToggleAutotranslation", format!("{}", bool_text(&value.new_value)))
        }
        A::ChannelAdminLogEventActionParticipantSubExtend(value) => (
            "ParticipantSubExtend",
            format!("user:{}", participant_user_id(&value.new_participant)),
        ),
        A::ChannelAdminLogEventActionParticipantEditRank(value) => (
            "ParticipantEditRank",
            format!("user:{} rank:{}", value.user_id, value.new_rank),
        ),
    };
    (name.into(), detail)
}

fn bool_text(value: &Bool) -> bool {
    matches!(value, Bool::BoolTrue(_))
}

fn call_participant_peer_id(participant: &GroupCallParticipant) -> i64 {
    match participant {
        GroupCallParticipant::GroupCallParticipant(value) => peer_chat_id(&value.peer),
    }
}

fn participant_user_id(participant: &ChannelParticipant) -> i64 {
    match participant {
        ChannelParticipant::ChannelParticipant(value) => value.user_id,
        ChannelParticipant::ChannelParticipantSelf(value) => value.user_id,
        ChannelParticipant::ChannelParticipantCreator(value) => value.user_id,
        ChannelParticipant::ChannelParticipantAdmin(value) => value.user_id,
        ChannelParticipant::ChannelParticipantBanned(value) => peer_chat_id(&value.peer),
        ChannelParticipant::ChannelParticipantLeft(value) => peer_chat_id(&value.peer),
    }
}

fn topic_id_of(topic: &ForumTopic) -> i32 {
    match topic {
        ForumTopic::ForumTopic(value) => value.id,
        ForumTopic::ForumTopicDeleted(value) => value.id,
    }
}

fn message_id_of(message: &Message) -> i32 {
    match message {
        Message::Message(value) => value.id,
        Message::MessageService(value) => value.id,
        Message::MessageEmpty(value) => value.id,
    }
}

fn group_call_id_of(call: &InputGroupCall) -> i64 {
    match call {
        InputGroupCall::InputGroupCall(value) => value.id,
        InputGroupCall::InputGroupCallSlug(_) => 0,
        InputGroupCall::InputGroupCallInviteMessage(_) => 0,
    }
}

fn location_text(location: &ChannelLocation) -> String {
    match location {
        ChannelLocation::ChannelLocation(value) => value.address.clone(),
        ChannelLocation::ChannelLocationEmpty(_) => String::new(),
    }
}

fn invite_link_of(invite: &ExportedChatInvite) -> String {
    match invite {
        ExportedChatInvite::ChatInviteExported(value) => value.link.clone(),
        ExportedChatInvite::ChatInvitePublicJoinRequests(_) => String::new(),
    }
}

/// Recent actions. `filter` is empty (all) or one of the
/// `channelAdminLogEventsFilter` flag names (join, leave, invite, ban,
/// unban, kick, unkick, promote, demote, info, settings, pinned, edit,
/// delete, group_call, invites, send, forums, sub_extend, edit_rank).
#[uniffi::export]
pub fn get_admin_log(
    handle: u64,
    chat_id: i64,
    query: String,
    filter: String,
    max_id: i64,
    limit: i32,
) -> Result<AdminLogPageDto, FfiError> {
    run(handle, |state| {
        let events_filter = if filter.is_empty() {
            None
        } else {
            let mut value = ChannelAdminLogEventsFilterConstructor {
                flags: 0,
                join: None,
                leave: None,
                invite: None,
                ban: None,
                unban: None,
                kick: None,
                unkick: None,
                promote: None,
                demote: None,
                info: None,
                settings: None,
                pinned: None,
                edit: None,
                delete: None,
                group_call: None,
                invites: None,
                send: None,
                forums: None,
                sub_extend: None,
                edit_rank: None,
            };
            let bit = match filter.as_str() {
                "join" => { value.join = flag(true); 0 }
                "leave" => { value.leave = flag(true); 1 }
                "invite" => { value.invite = flag(true); 2 }
                "ban" => { value.ban = flag(true); 3 }
                "unban" => { value.unban = flag(true); 4 }
                "kick" => { value.kick = flag(true); 5 }
                "unkick" => { value.unkick = flag(true); 6 }
                "promote" => { value.promote = flag(true); 7 }
                "demote" => { value.demote = flag(true); 8 }
                "info" => { value.info = flag(true); 9 }
                "settings" => { value.settings = flag(true); 10 }
                "pinned" => { value.pinned = flag(true); 11 }
                "edit" => { value.edit = flag(true); 12 }
                "delete" => { value.delete = flag(true); 13 }
                "group_call" => { value.group_call = flag(true); 14 }
                "invites" => { value.invites = flag(true); 15 }
                "send" => { value.send = flag(true); 16 }
                "forums" => { value.forums = flag(true); 17 }
                "sub_extend" => { value.sub_extend = flag(true); 18 }
                "edit_rank" => { value.edit_rank = flag(true); 19 }
                _ => {
                    return Err(MtprotoError::Message(format!(
                        "unknown admin log filter {filter}"
                    )));
                }
            };
            value.flags = 1 << bit;
            Some(Box::new(
                ChannelAdminLogEventsFilter::ChannelAdminLogEventsFilter(value),
            ))
        };
        let response: ChannelsAdminLogResults =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                ChannelsGetAdminLogRequest {
                    flags: bits(&[(events_filter.is_some(), 0)]),
                    channel: Box::new(channel_peer(&state.peers, chat_id)?),
                    q: query.clone(),
                    events_filter,
                    admins: None,
                    max_id,
                    min_id: 0,
                    limit,
                },
            )?;
        let ChannelsAdminLogResults::ChannelsAdminLogResults(page) = response;
        let events: Vec<AdminLogEventDto> = vector_boxed_items(&page.events)
            .map(|event| match event {
                ChannelAdminLogEvent::ChannelAdminLogEvent(event) => {
                    let (action, detail) = admin_log_action(&event.action);
                    Ok(AdminLogEventDto {
                        id: event.id,
                        date: event.date,
                        user_id: event.user_id,
                        user_title: title_of(event.user_id, &page.chats, &page.users)?,
                        action,
                        detail,
                    })
                }
            })
            .collect::<Result<Vec<_>, MtprotoError>>()?;
        let next_max_id = events.last().map(|event| event.id).unwrap_or(0);
        Ok(AdminLogPageDto {
            events,
            next_max_id,
        })
    })
}

// ---------------------------------------------------------------- send as / similar

#[uniffi::export]
pub fn get_send_as_peers(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<PeerRefDto>, FfiError> {
    run(handle, |state| {
        let response: ChannelsSendAsPeers = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            ChannelsGetSendAsRequest {
                flags: 0,
                for_paid_reactions: None,
                for_live_stories: None,
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        let ChannelsSendAsPeers::ChannelsSendAsPeers(value) = response;
        // Seed access hashes so a following send-as send can name the
        // chosen peer even if its chat was never opened.
        mono_proto_messages::dialogs::cache_from_users_chats(
            &mut state.peers,
            &mut state.media,
            vector_boxed_items(&value.users).cloned(),
            vector_boxed_items(&value.chats).cloned(),
        );
        vector_boxed_items(&value.peers)
            .map(|send_as| match send_as {
                SendAsPeer::SendAsPeer(send_as) => peer_ref(
                    &send_as.peer,
                    &value.chats,
                    &value.users,
                    send_as.premium_required.is_some(),
                ),
            })
            .collect::<Result<Vec<_>, MtprotoError>>()
    })
}

#[uniffi::export]
pub fn save_default_send_as(
    handle: u64,
    chat_id: i64,
    send_as_id: i64,
) -> Result<(), FfiError> {
    run(handle, |state| {
        let response: Bool = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            MessagesSaveDefaultSendAsRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                send_as: Box::new(any_peer(&state.peers, send_as_id)?),
            },
        )?;
        confirm(response, "send-as change")
    })
}

/// Similar channels (`channels.getChannelRecommendations`).
#[uniffi::export]
pub fn get_similar_channels(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<PeerRefDto>, FfiError> {
    run(handle, |state| {
        let response: MessagesChats = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            ChannelsGetChannelRecommendationsRequest {
                flags: 1,
                channel: Some(Box::new(channel_peer(&state.peers, chat_id)?)),
            },
        )?;
        let chats = match response {
            MessagesChats::MessagesChats(value) => value.chats,
            MessagesChats::MessagesChatsSlice(value) => value.chats,
        };
        vector_boxed_items(&chats)
            .filter_map(|chat| chat_ref(chat).transpose())
            .collect::<Result<Vec<_>, MtprotoError>>()
    })
}

// ---------------------------------------------------------------- boosts / giveaway

#[uniffi::export]
pub fn get_boost_status(handle: u64, chat_id: i64) -> Result<BoostStatusDto, FfiError> {
    run(handle, |state| {
        let response: PremiumBoostsStatus = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PremiumGetBoostsStatusRequest {
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        let PremiumBoostsStatus::PremiumBoostsStatus(value) = response;
        let prepaid = value
            .prepaid_giveaways
            .as_deref()
            .map(|items| {
                vector_boxed_items(items)
                    .map(|giveaway| match giveaway {
                        PrepaidGiveaway::PrepaidGiveaway(giveaway) => PrepaidGiveawayDto {
                            id: giveaway.id,
                            months: giveaway.months,
                            quantity: giveaway.quantity,
                            date: giveaway.date,
                            stars: 0,
                        },
                        PrepaidGiveaway::PrepaidStarsGiveaway(giveaway) => {
                            PrepaidGiveawayDto {
                                id: giveaway.id,
                                months: 0,
                                quantity: giveaway.quantity,
                                date: giveaway.date,
                                stars: giveaway.stars,
                            }
                        }
                    })
                    .collect()
            })
            .unwrap_or_default();
        let (audience_part, audience_total) = match value.premium_audience.as_deref() {
            Some(StatsPercentValue::StatsPercentValue(percent)) => {
                (percent.part, percent.total)
            }
            None => (0.0, 0.0),
        };
        Ok(BoostStatusDto {
            level: value.level,
            boosts: value.boosts,
            current_level_boosts: value.current_level_boosts,
            next_level_boosts: value.next_level_boosts.unwrap_or(0),
            my_boost: value.my_boost.is_some(),
            my_slots: value
                .my_boost_slots
                .as_deref()
                .map(|slots| vector_items(slots).to_vec())
                .unwrap_or_default(),
            boost_url: value.boost_url,
            prepaid_giveaways: prepaid,
            premium_audience_part: audience_part,
            premium_audience_total: audience_total,
        })
    })
}

#[uniffi::export]
pub fn get_boosts_list(
    handle: u64,
    chat_id: i64,
    offset: String,
    limit: i32,
) -> Result<BoostListDto, FfiError> {
    run(handle, |state| {
        let response: PremiumBoostsList = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PremiumGetBoostsListRequest {
                flags: 0,
                gifts: None,
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                offset: offset.clone(),
                limit,
            },
        )?;
        let PremiumBoostsList::PremiumBoostsList(value) = response;
        let empty_chats: Vector<Box<Chat>> = Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        });
        Ok(BoostListDto {
            count: value.count,
            boosts: vector_boxed_items(&value.boosts)
                .map(|boost| match boost {
                    Boost::Boost(boost) => Ok(BoostEntryDto {
                        id: boost.id.clone(),
                        user_id: boost.user_id.unwrap_or(0),
                        user_title: boost
                            .user_id
                            .map(|id| title_of(id, &empty_chats, &value.users))
                            .transpose()?
                            .unwrap_or_default(),
                        date: boost.date,
                        expires: boost.expires,
                        gift: boost.gift.is_some(),
                        giveaway: boost.giveaway.is_some(),
                        multiplier: boost.multiplier.unwrap_or(1),
                        stars: boost.stars.unwrap_or(0),
                    }),
                })
                .collect::<Result<Vec<_>, MtprotoError>>()?,
            next_offset: value.next_offset,
        })
    })
}

fn my_boosts_dto(value: PremiumMyBoosts) -> Result<Vec<MyBoostDto>, MtprotoError> {
    let PremiumMyBoosts::PremiumMyBoosts(value) = value;
    vector_boxed_items(&value.my_boosts)
        .map(|boost| match boost {
            MyBoost::MyBoost(boost) => {
                let peer_id = boost.peer.as_deref().map(peer_chat_id).unwrap_or(0);
                Ok(MyBoostDto {
                    slot: boost.slot,
                    peer_id,
                    title: title_of(peer_id, &value.chats, &value.users)?,
                    date: boost.date,
                    expires: boost.expires,
                    cooldown_until: boost.cooldown_until_date.unwrap_or(0),
                })
            }
        })
        .collect::<Result<Vec<_>, MtprotoError>>()
}

#[uniffi::export]
pub fn apply_boost(
    handle: u64,
    chat_id: i64,
    slots: Vec<i32>,
) -> Result<Vec<MyBoostDto>, FfiError> {
    run(handle, |state| {
        let response: PremiumMyBoosts = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PremiumApplyBoostRequest {
                flags: bits(&[(!slots.is_empty(), 0)]),
                slots: (!slots.is_empty()).then(|| {
                    Box::new(Vector::Vector(VectorConstructor {
                        field_0: slots.len() as u32,
                        field_1: slots.clone(),
                    }))
                }),
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        my_boosts_dto(response)
    })
}

#[uniffi::export]
pub fn get_my_boosts(handle: u64) -> Result<Vec<MyBoostDto>, FfiError> {
    run(handle, |state| {
        let response: PremiumMyBoosts = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PremiumGetMyBoostsRequest {},
        )?;
        my_boosts_dto(response)
    })
}

/// Launch a prepaid giveaway already attached to this channel/group
/// (from `premium.getBoostsStatus`). Buying a new giveaway goes through
/// the store payment flow and is not part of this call.
#[uniffi::export]
pub fn launch_prepaid_giveaway(
    handle: u64,
    chat_id: i64,
    giveaway_id: i64,
    stars: i64,
    quantity: i32,
    months: i32,
    until_date: i32,
    only_new_subscribers: bool,
    winners_are_visible: bool,
    prize_description: Option<String>,
) -> Result<(), FfiError> {
    run(handle, |state| {
        let peer = group_peer(&state.peers, chat_id)?;
        let purpose = if stars > 0 {
            InputStorePaymentPurpose::InputStorePaymentStarsGiveaway(
                InputStorePaymentStarsGiveawayConstructor {
                    flags: bits(&[
                        (only_new_subscribers, 0),
                        (winners_are_visible, 3),
                        (prize_description.is_some(), 4),
                    ]),
                    only_new_subscribers: flag(only_new_subscribers),
                    winners_are_visible: flag(winners_are_visible),
                    stars,
                    boost_peer: Box::new(peer.clone()),
                    additional_peers: None,
                    countries_iso2: None,
                    prize_description: prize_description.clone(),
                    random_id: random_id(),
                    until_date,
                    currency: String::new(),
                    amount: 0,
                    users: quantity,
                },
            )
        } else {
            InputStorePaymentPurpose::InputStorePaymentPremiumGiveaway(
                InputStorePaymentPremiumGiveawayConstructor {
                    flags: bits(&[
                        (only_new_subscribers, 0),
                        (winners_are_visible, 3),
                        (prize_description.is_some(), 4),
                    ]),
                    only_new_subscribers: flag(only_new_subscribers),
                    winners_are_visible: flag(winners_are_visible),
                    boost_peer: Box::new(peer.clone()),
                    additional_peers: None,
                    countries_iso2: None,
                    prize_description: prize_description.clone(),
                    random_id: random_id(),
                    until_date,
                    currency: String::new(),
                    amount: 0,
                },
            )
        };
        let _ = months;
        let response: Updates = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PaymentsLaunchPrepaidGiveawayRequest {
                peer: Box::new(peer),
                giveaway_id,
                purpose: Box::new(purpose),
            },
        )?;
        apply_updates(state, &response)
    })
}

#[uniffi::export]
pub fn get_stars_giveaway_options(
    handle: u64,
) -> Result<Vec<GiveawayOptionDto>, FfiError> {
    run(handle, |state| {
        let response: Vector<Box<StarsGiveawayOption>> =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsGetStarsGiveawayOptionsRequest {},
            )?;
        Ok(vector_boxed_items(&response)
            .map(|option| match option {
                StarsGiveawayOption::StarsGiveawayOption(option) => GiveawayOptionDto {
                    stars: option.stars,
                    yearly_boosts: option.yearly_boosts,
                    currency: option.currency.clone(),
                    amount: option.amount,
                    winner_counts: vector_boxed_items(&option.winners)
                        .map(|winners| match winners {
                            StarsGiveawayWinnersOption::StarsGiveawayWinnersOption(
                                winners,
                            ) => winners.users,
                        })
                        .collect(),
                },
            })
            .collect())
    })
}

// ---------------------------------------------------------------- Stars

fn stars_amount(value: &StarsAmount) -> Result<(i64, i32), MtprotoError> {
    match value {
        StarsAmount::StarsAmount(amount) => Ok((amount.amount, amount.nanos)),
        StarsAmount::StarsTonAmount(_) => Err(unknown("StarsTonAmount")),
    }
}

fn stars_status_dto(
    value: PaymentsStarsStatus,
) -> Result<GroupStarsStatusDto, MtprotoError> {
    let PaymentsStarsStatus::PaymentsStarsStatus(value) = value;
    let (balance, balance_nanos) = stars_amount(&value.balance)?;
    Ok(GroupStarsStatusDto {
        balance,
        balance_nanos,
        history: value
            .history
            .as_deref()
            .map(|history| {
                vector_boxed_items(history)
                    .map(|tx| match tx {
                        StarsTransaction::StarsTransaction(tx) => {
                            let (amount, nanos) = stars_amount(&tx.amount)?;
                            Ok(StarsTxDto {
                                id: tx.id.clone(),
                                amount,
                                nanos,
                                date: tx.date,
                                title: tx.title.clone(),
                                description: tx.description.clone(),
                                refund: tx.refund.is_some(),
                                pending: tx.pending.is_some(),
                                failed: tx.failed.is_some(),
                            })
                        }
                    })
                    .collect::<Result<Vec<_>, MtprotoError>>()
            })
            .transpose()?
            .unwrap_or_default(),
        next_offset: value.next_offset,
    })
}

#[uniffi::export]
pub fn get_group_stars_status(handle: u64, chat_id: i64) -> Result<GroupStarsStatusDto, FfiError> {
    run(handle, |state| {
        let response: PaymentsStarsStatus = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PaymentsGetStarsStatusRequest {
                flags: 0,
                ton: None,
                peer: Box::new(group_peer(&state.peers, chat_id)?),
            },
        )?;
        stars_status_dto(response)
    })
}

#[uniffi::export]
pub fn get_group_stars_transactions(
    handle: u64,
    chat_id: i64,
    offset: String,
    limit: i32,
    inbound: bool,
) -> Result<GroupStarsStatusDto, FfiError> {
    run(handle, |state| {
        let response: PaymentsStarsStatus = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            PaymentsGetStarsTransactionsRequest {
                flags: bits(&[(inbound, 0), (!inbound, 1)]),
                inbound: flag(inbound),
                outbound: flag(!inbound),
                ascending: None,
                ton: None,
                subscription_id: None,
                peer: Box::new(group_peer(&state.peers, chat_id)?),
                offset: offset.clone(),
                limit,
            },
        )?;
        stars_status_dto(response)
    })
}

#[uniffi::export]
pub fn get_stars_revenue(handle: u64, chat_id: i64) -> Result<StarsRevenueDto, FfiError> {
    run(handle, |state| {
        let response: PaymentsStarsRevenueStats =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsGetStarsRevenueStatsRequest {
                    flags: 0,
                    dark: None,
                    ton: None,
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                },
            )?;
        let PaymentsStarsRevenueStats::PaymentsStarsRevenueStats(value) = response;
        let status = match value.status.as_ref() {
            StarsRevenueStatus::StarsRevenueStatus(status) => status,
        };
        Ok(StarsRevenueDto {
            current: stars_amount(&status.current_balance)?.0,
            available: stars_amount(&status.available_balance)?.0,
            overall: stars_amount(&status.overall_revenue)?.0,
            withdrawal_enabled: status.withdrawal_enabled.is_some(),
            next_withdrawal_at: status.next_withdrawal_at.unwrap_or(0),
            usd_rate: value.usd_rate,
        })
    })
}

/// Withdrawal URL for the channel's Stars revenue; needs the account
/// 2FA password proof, exactly like ownership transfer.
#[uniffi::export]
pub fn get_stars_withdrawal_url(
    handle: u64,
    chat_id: i64,
    password: String,
) -> Result<String, FfiError> {
    let proof = run(handle, |state| {
        let response: AccountPassword = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            AccountGetPasswordRequest {},
        )?;
        let AccountPassword::AccountPassword(account) = response;
        let Some(algo) = account.current_algo else {
            return Ok(InputCheckPasswordSrp::InputCheckPasswordEmpty(
                InputCheckPasswordEmptyConstructor {},
            ));
        };
        let PasswordKdfAlgo::PasswordKdfAlgoSha256sha256pbkdf2hmacsha512iter100000Sha256ModPow(
            algo,
        ) = *algo
        else {
            return Err(MtprotoError::Message(
                "unsupported password KDF (client outdated?)".into(),
            ));
        };
        let srp_b = account
            .srp_b
            .ok_or_else(|| MtprotoError::Message("missing srp_B".into()))?;
        let srp_id = account
            .srp_id
            .ok_or_else(|| MtprotoError::Message("missing srp_id".into()))?;
        mono_proto_runtime::srp::input_check_password(&password, &algo, &srp_b, srp_id)
            .map_err(MtprotoError::Message)
    })?;
    run(handle, |state| {
        let response: PaymentsStarsRevenueWithdrawalUrl =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsGetStarsRevenueWithdrawalUrlRequest {
                    flags: 0,
                    ton: None,
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    amount: None,
                    password: Box::new(proof.clone()),
                },
            )?;
        let PaymentsStarsRevenueWithdrawalUrl::PaymentsStarsRevenueWithdrawalUrl(value) =
            response;
        Ok(value.url)
    })
}

// ---------------------------------------------------------------- affiliate (StarRef)

fn star_ref_bots_dto(
    value: PaymentsConnectedStarRefBots,
) -> Result<Vec<StarRefBotDto>, MtprotoError> {
    let PaymentsConnectedStarRefBots::PaymentsConnectedStarRefBots(value) = value;
    let empty_chats: Vector<Box<Chat>> = Vector::Vector(VectorConstructor {
        field_0: 0,
        field_1: Vec::new(),
    });
    vector_boxed_items(&value.connected_bots)
        .map(|bot| match bot {
            ConnectedBotStarRef::ConnectedBotStarRef(bot) => {
                let username = vector_boxed_items(&value.users).find_map(|user| {
                    let (id, _, username, _) = user_title(user);
                    (id == bot.bot_id).then_some(username).flatten()
                });
                Ok(StarRefBotDto {
                    bot_id: bot.bot_id,
                    title: title_of(bot.bot_id, &empty_chats, &value.users)?,
                    username,
                    url: bot.url.clone(),
                    commission_permille: bot.commission_permille,
                    duration_months: bot.duration_months.unwrap_or(0),
                    participants: bot.participants,
                    revenue: bot.revenue,
                    revoked: bot.revoked.is_some(),
                    date: bot.date,
                })
            }
        })
        .collect::<Result<Vec<_>, MtprotoError>>()
}

#[uniffi::export]
pub fn get_connected_star_ref_bots(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<StarRefBotDto>, FfiError> {
    run(handle, |state| {
        let response: PaymentsConnectedStarRefBots =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsGetConnectedStarRefBotsRequest {
                    flags: 0,
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    offset_date: None,
                    offset_link: None,
                    limit: 100,
                },
            )?;
        star_ref_bots_dto(response)
    })
}

#[uniffi::export]
pub fn get_suggested_star_ref_bots(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<SuggestedStarRefDto>, FfiError> {
    run(handle, |state| {
        let response: PaymentsSuggestedStarRefBots =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsGetSuggestedStarRefBotsRequest {
                    flags: 1,
                    order_by_revenue: flag(true),
                    order_by_date: None,
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    offset: String::new(),
                    limit: 100,
                },
            )?;
        let PaymentsSuggestedStarRefBots::PaymentsSuggestedStarRefBots(value) = response;
        let empty_chats: Vector<Box<Chat>> = Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        });
        vector_boxed_items(&value.suggested_bots)
            .map(|bot| match bot {
                StarRefProgram::StarRefProgram(bot) => {
                    let username = vector_boxed_items(&value.users).find_map(|user| {
                        let (id, _, username, _) = user_title(user);
                        (id == bot.bot_id).then_some(username).flatten()
                    });
                    Ok(SuggestedStarRefDto {
                        bot_id: bot.bot_id,
                        title: title_of(bot.bot_id, &empty_chats, &value.users)?,
                        username,
                        commission_permille: bot.commission_permille,
                        duration_months: bot.duration_months.unwrap_or(0),
                        end_date: bot.end_date.unwrap_or(0),
                        daily_revenue: bot
                            .daily_revenue_per_user
                            .as_deref()
                            .map(|amount| stars_amount(amount).map(|(amount, _)| amount))
                            .transpose()?
                            .unwrap_or(0),
                    })
                }
            })
            .collect::<Result<Vec<_>, MtprotoError>>()
    })
}

#[uniffi::export]
pub fn connect_star_ref_bot(
    handle: u64,
    chat_id: i64,
    bot_id: i64,
) -> Result<Vec<StarRefBotDto>, FfiError> {
    run(handle, |state| {
        let response: PaymentsConnectedStarRefBots =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsConnectStarRefBotRequest {
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    bot: Box::new(user_peer(&state.peers, bot_id)?),
                },
            )?;
        star_ref_bots_dto(response)
    })
}

#[uniffi::export]
pub fn edit_connected_star_ref_bot(
    handle: u64,
    chat_id: i64,
    link: String,
    revoked: bool,
) -> Result<Vec<StarRefBotDto>, FfiError> {
    run(handle, |state| {
        let response: PaymentsConnectedStarRefBots =
            mono_proto_runtime::api_invoke::invoke_api(
                &mut state.snapshot,
                state.api_id,
                PaymentsEditConnectedStarRefBotRequest {
                    flags: bits(&[(revoked, 0)]),
                    revoked: flag(revoked),
                    peer: Box::new(group_peer(&state.peers, chat_id)?),
                    link: link.clone(),
                },
            )?;
        star_ref_bots_dto(response)
    })
}

// ---------------------------------------------------------------- suggested posts

/// Send a suggested post to a channel's direct-messages (monoforum)
/// peer, optionally priced in Stars.
#[uniffi::export]
pub fn send_suggested_post(
    handle: u64,
    monoforum_chat_id: i64,
    message: String,
    price_stars: i64,
    schedule_date: i32,
) -> Result<(), FfiError> {
    if message.trim().is_empty() {
        return Err(FfiError::Message("suggested post is empty".into()));
    }
    updates_write!(handle, |state: &mut ClientState| {
        let suggested = SuggestedPost::SuggestedPost(SuggestedPostConstructor {
            flags: bits(&[(schedule_date > 0, 0), (price_stars > 0, 3)]),
            accepted: None,
            rejected: None,
            price: (price_stars > 0).then(|| {
                Box::new(StarsAmount::StarsAmount(StarsAmountConstructor {
                    amount: price_stars,
                    nanos: 0,
                }))
            }),
            schedule_date: (schedule_date > 0).then_some(schedule_date),
        });
        Ok(MessagesSendMessageRequest {
            flags: bits(&[(true, 22)]),
            no_webpage: None,
            silent: None,
            background: None,
            clear_draft: None,
            noforwards: None,
            update_stickersets_order: None,
            invert_media: None,
            allow_paid_floodskip: None,
            peer: Box::new(group_peer(&state.peers, monoforum_chat_id)?),
            reply_to: None,
            message: message.clone(),
            random_id: random_id(),
            reply_markup: None,
            entities: None,
            schedule_date: None,
            schedule_repeat_period: None,
            send_as: None,
            quick_reply_shortcut: None,
            effect: None,
            allow_paid_stars: None,
            suggested_post: Some(Box::new(suggested)),
            rich_message: None,
        })
    })
}

/// Approve or reject one suggested post in the monoforum peer.
#[uniffi::export]
pub fn set_suggested_post_approval(
    handle: u64,
    monoforum_chat_id: i64,
    message_id: i32,
    approved: bool,
    schedule_date: i32,
    reject_comment: Option<String>,
) -> Result<(), FfiError> {
    updates_write!(handle, |state: &mut ClientState| {
        Ok(MessagesToggleSuggestedPostApprovalRequest {
            flags: bits(&[
                (schedule_date > 0, 0),
                (!approved, 1),
                (reject_comment.is_some(), 2),
            ]),
            reject: flag(!approved),
            peer: Box::new(group_peer(&state.peers, monoforum_chat_id)?),
            msg_id: message_id,
            schedule_date: (schedule_date > 0).then_some(schedule_date),
            reject_comment: reject_comment.clone(),
        })
    })
}

/// Suggested posts waiting in a monoforum peer, newest first
/// (`messages.getHistory`, messages carrying `suggested_post`).
#[uniffi::export]
pub fn get_suggested_posts(
    handle: u64,
    monoforum_chat_id: i64,
    limit: i32,
) -> Result<Vec<SuggestedPostDto>, FfiError> {
    run(handle, |state| {
        let response: MessagesMessages = mono_proto_runtime::api_invoke::invoke_api(
            &mut state.snapshot,
            state.api_id,
            MessagesGetHistoryRequest {
                peer: Box::new(group_peer(&state.peers, monoforum_chat_id)?),
                offset_id: 0,
                offset_date: 0,
                add_offset: 0,
                limit,
                max_id: 0,
                min_id: 0,
                hash: 0,
            },
        )?;
        let (messages, chats, users) = match response {
            MessagesMessages::MessagesMessages(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesMessagesSlice(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesChannelMessages(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesMessagesNotModified(_) => {
                return Ok(Vec::new());
            }
        };
        let posts = vector_boxed_items(&messages)
            .map(|message| match message {
                Message::Message(value) => {
                    let Some(suggested) = value.suggested_post.as_deref() else {
                        return Ok(None);
                    };
                    let SuggestedPost::SuggestedPost(suggested) = suggested;
                    let from_id = value
                        .from_id
                        .as_deref()
                        .map(peer_chat_id)
                        .unwrap_or(0);
                    Ok(Some(SuggestedPostDto {
                        id: value.id,
                        date: value.date,
                        message: value.message.clone(),
                        price_stars: suggested
                            .price
                            .as_deref()
                            .map(|price| stars_amount(price).map(|(amount, _)| amount))
                            .transpose()?
                            .unwrap_or(0),
                        accepted: suggested.accepted.is_some(),
                        rejected: suggested.rejected.is_some(),
                        schedule_date: suggested.schedule_date.unwrap_or(0),
                        from_id,
                        from_title: title_of(from_id, &chats, &users)?,
                    }))
                }
                _ => Ok(None),
            })
            .collect::<Result<Vec<_>, MtprotoError>>()?;
        Ok(posts.into_iter().flatten().collect())
    })
}

#[cfg(test)]
#[path = "../tests/unit/group_manage_tests.rs"]
mod tests;
