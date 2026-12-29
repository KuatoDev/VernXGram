/// One `botCommand` from `userFull.bot_info.commands`.
#[derive(uniffi::Record)]
pub struct BotCommandDto {
    pub command: String,
    pub description: String,
}

/// One `peerLocated` entry from `contacts.getLocated`.
#[derive(uniffi::Record)]
pub struct NearbyPeerDto {
    pub peer_id: i64,
    pub title: String,
    pub username: Option<String>,
    /// Active entries from the `usernames` vector, in server order.
    pub usernames: Vec<String>,
    /// `user`, `group`, or `channel`.
    pub kind: String,
    /// Server-reported distance in metres.
    pub distance_m: i32,
    pub members_count: Option<i32>,
    /// Unix time until which the peer stays discoverable.
    pub expires: i32,
}

/// `contacts.getLocated` result: nearby peers plus this account's own
/// discoverability expiry (`peerSelfLocated`), when the server sent one.
#[derive(uniffi::Record)]
pub struct NearbyResultDto {
    pub peers: Vec<NearbyPeerDto>,
    pub self_expires: Option<i32>,
    /// Named parts the server sent that could not be shown as-is
    /// (missing title, unknown peer kind); never silently dropped.
    pub failures: Vec<String>,
}

/// One `sponsoredMessage` from `messages.getSponsoredMessages`.
#[derive(uniffi::Record)]
pub struct SponsoredMessageDto {
    /// Opaque id echoed back to view/click reporting.
    pub random_id: Vec<u8>,
    pub url: String,
    pub title: String,
    pub message: String,
    pub button_text: String,
    pub sponsor_info: Option<String>,
    pub additional_info: Option<String>,
    pub recommended: bool,
    pub can_report: bool,
    pub min_display_duration: Option<i32>,
    pub max_display_duration: Option<i32>,
    /// `entities` in the same JSON shape as message entities.
    pub entities_json: Option<String>,
    /// `photo.id` when the sponsored message carries a photo.
    pub photo_id: Option<i64>,
    /// Inline JPEG bytes from the photo's stripped/cached size, when sent.
    pub photo_thumb: Option<Vec<u8>>,
    /// `media` kind: `photo`, `video`, `document`, or the TL variant name.
    pub media_kind: Option<String>,
    /// Inline JPEG bytes from the media's stripped/cached thumb, when sent.
    pub media_thumb: Option<Vec<u8>>,
    /// Media-index key of the sponsored photo, for the existing
    /// `download_message_media`/`download_message_display` path with the
    /// channel peer id. Synthetic negative id, never a real message id.
    pub photo_key: Option<i32>,
    /// Media-index key of the sponsored media, same download path.
    pub media_key: Option<i32>,
    /// Original document file name, when the server sent one.
    pub media_file_name: Option<String>,
    /// Original media MIME type, when the server sent one. Photos carry
    /// no MIME type in TL, so this stays `None` for them.
    pub media_mime_type: Option<String>,
    /// `color` PeerColor id, when the server sent a plain peer color.
    pub color_id: Option<i32>,
    /// Resolved accent RGB (`help.getPeerColors` set or collectible
    /// `accent_color`), when resolution succeeded.
    pub accent_color: Option<i32>,
    pub accent_dark_color: Option<i32>,
    /// Full gradient color set, when the peer color carries more than
    /// the single accent; never truncated to the first entry silently.
    pub accent_colors: Vec<i32>,
    pub accent_dark_colors: Vec<i32>,
    pub background_emoji_id: Option<i64>,
    /// Named failure resolving `color`, when it could not be used.
    pub color_error: Option<String>,
    /// The `photo` field was present (including `photoEmpty`).
    pub photo_present: bool,
    /// The `media` field was present (including empty variants).
    pub media_present: bool,
    /// `media.spoiler` on photo/document media.
    pub media_spoiler: bool,
    /// Video document carries `nosound`.
    pub media_video_nosound: bool,
    /// Webpage fields, when `media` is a real `webPage`.
    pub webpage_title: Option<String>,
    pub webpage_description: Option<String>,
    pub webpage_url: Option<String>,
    pub webpage_display_url: Option<String>,
    pub webpage_site_name: Option<String>,
    pub webpage_author: Option<String>,
    pub webpage_type: Option<String>,
    pub webpage_embed_url: Option<String>,
    pub webpage_embed_type: Option<String>,
    pub webpage_embed_width: Option<i32>,
    pub webpage_embed_height: Option<i32>,
    pub webpage_duration: Option<i32>,
    /// Webpage cover photo present alongside a webpage document.
    pub webpage_photo_present: bool,
    pub webpage_photo_key: Option<i32>,
    pub webpage_photo_thumb: Option<Vec<u8>>,
    /// Named media/entity parts present but not renderable here.
    pub unsupported: Vec<String>,
}

/// One `sponsoredMessageReportOption` from a report flow.
#[derive(uniffi::Record)]
pub struct SponsoredReportOptionDto {
    pub text: String,
    pub option: Vec<u8>,
}

/// `channels.SponsoredMessageReportResult` from
/// `messages.reportSponsoredMessage`.
#[derive(uniffi::Record)]
pub struct SponsoredReportResultDto {
    /// `choose_option`, `ads_hidden`, or `reported`.
    pub kind: String,
    pub title: Option<String>,
    pub options: Vec<SponsoredReportOptionDto>,
}

/// `messages.sponsoredMessages` page with its display cadence fields.
#[derive(uniffi::Record)]
pub struct SponsoredMessagesDto {
    pub posts_between: Option<i32>,
    pub start_delay: Option<i32>,
    pub between_delay: Option<i32>,
    pub messages: Vec<SponsoredMessageDto>,
}

#[derive(uniffi::Record)]
pub struct HistoryPageDto {
    pub messages: Vec<MessageDto>,
    pub raw_count: u64,
    pub next_offset_id: Option<i32>,
}

impl From<mono_proto_client::dispatch::HistoryPageDto> for HistoryPageDto {
    fn from(page: mono_proto_client::dispatch::HistoryPageDto) -> Self {
        Self {
            messages: page.messages,
            raw_count: page.raw_count as u64,
            next_offset_id: page.next_offset_id,
        }
    }
}

pub type InstantViewDto = mono_proto_messages::instant_view::InstantViewDto;

pub type WallpaperDto = mono_proto_media::wallpaper::WallpaperDto;

#[uniffi::remote(Record)]
pub struct WallpaperDto {
    pub id: i64,
    pub access_hash: i64,
    pub slug: String,
    pub pattern: bool,
    pub dark: bool,
    pub mime_type: String,
    pub document_id: Option<i64>,
    pub colors: Vec<i32>,
    pub intensity: Option<i32>,
    pub rotation: i32,
    pub blur: bool,
    pub motion: bool,
}

pub type WallpaperCatalogDto = mono_proto_media::wallpaper::WallpaperCatalogDto;

#[uniffi::remote(Record)]
pub struct WallpaperCatalogDto {
    pub hash: i64,
    pub not_modified: bool,
    pub wallpapers: Vec<WallpaperDto>,
}
#[uniffi::remote(Record)]
pub struct InstantViewDto {
    pub url: String,
    pub display_url: String,
    pub title: Option<String>,
    pub site_name: Option<String>,
    pub description: Option<String>,
    pub webpage_type: Option<String>,
    pub hash: i32,
    pub has_instant_view: bool,
    pub part: bool,
    pub rtl: bool,
    pub v2: bool,
    pub not_modified: bool,
    pub blocks_json: String,
}

pub type AuthCodeSent = mono_proto_types::auth::AuthCodeSent;

#[uniffi::remote(Record)]
pub struct AuthCodeSent {
    pub phone: String,
    pub phone_code_hash: String,
    pub code_type: String,
    pub code_length: i32,
}

pub type AuthSignedIn = mono_proto_types::auth::AuthSignedIn;

#[uniffi::remote(Record)]
pub struct AuthSignedIn {
    pub user_id: i64,
    pub dc_id: i32,
}

pub type PasskeyCredentialDto = mono_proto_types::auth::PasskeyCredentialDto;

#[uniffi::remote(Record)]
pub struct PasskeyCredentialDto {
    pub id: String,
    pub raw_id: String,
    pub client_data: String,
    pub authenticator_data: Vec<u8>,
    pub signature: Vec<u8>,
    pub user_handle: String,
    pub attestation_data: Vec<u8>,
}

pub type PasskeyLoginOptionsDto = mono_proto_types::auth::PasskeyLoginOptionsDto;

#[uniffi::remote(Record)]
pub struct PasskeyLoginOptionsDto {
    pub options: String,
    pub dc_id: i32,
    pub auth_key_id: i64,
}

pub type PasskeyDto = mono_proto_types::auth::PasskeyDto;

#[uniffi::remote(Record)]
pub struct PasskeyDto {
    pub id: String,
    pub name: String,
    pub date: i32,
    pub software_emoji_id: Option<i64>,
    pub last_usage_date: Option<i32>,
}

pub type QrLoginDto = mono_proto_types::auth::QrLoginDto;

#[uniffi::remote(Enum)]
pub enum QrLoginDto {
    Token { token: Vec<u8>, expires: i32 },
    Authorized { session: AuthSignedIn },
}

pub type DeviceSessionDto = mono_proto_types::auth::DeviceSessionDto;

#[uniffi::remote(Record)]
pub struct DeviceSessionDto {
    pub hash: i64,
    pub current: bool,
    pub password_pending: bool,
    pub device_model: String,
    pub platform: String,
    pub system_version: String,
    pub app_name: String,
    pub app_version: String,
    pub date_active: i32,
    pub ip: String,
    pub country: String,
    pub region: String,
}

pub type InitConnectionInfo = mono_proto_types::init_connection::InitConnectionInfo;

/// Values sent in `initConnection` on a fresh transport.
/// https://core.telegram.org/api/invoking
#[uniffi::remote(Record)]
pub struct InitConnectionInfo {
    pub device_model: String,
    pub system_version: String,
    pub app_version: String,
    pub system_lang_code: String,
    pub lang_pack: String,
    pub lang_code: String,
}

pub type ChatDto = mono_proto_types::message::ChatDto;

#[uniffi::remote(Record)]
pub struct ChatDto {
    pub id: i64,
    pub title: String,
    pub is_channel: bool,
    pub is_group: bool,
    pub is_forum: bool,
    /// True if the current user is not a participant of this dialog.
    pub left: bool,
    pub unread_count: i32,
    pub last_message_preview: Option<String>,
    pub last_message_date: Option<i64>,
    pub archived: bool,
    pub muted: bool,
    pub is_contact: bool,
    pub is_bot: bool,
    pub is_verified: bool,
    pub photo_cache_key: Option<String>,
    #[uniffi(default = false)]
    pub photo_known: bool,
    pub pinned: bool,
    pub read_inbox_max_id: i32,
    pub read_outbox_max_id: i32,
    pub peer_status: Option<String>,
    pub peer_status_at: Option<i64>,
    pub last_media_thumb_cache_key: Option<String>,
    pub last_message_id: i32,
    pub can_view: bool,
    #[uniffi(default = false)]
    pub write_access_known: bool,
    pub can_send_plain: bool,
    pub can_send_photos: bool,
    pub can_send_polls: bool,
    pub can_forward: bool,
    pub can_delete_others: bool,
    /// Custom emoji / collectible document for the peer name.
    pub emoji_status_document_id: Option<i64>,
    /// Whether the last dialog message was outgoing.
    pub last_message_outgoing: bool,
    /// Whether the dialog carries its own mute setting instead of inheriting the type default.
    pub mute_override: bool,
    /// `dialog.unread_mark`: the user manually marked the dialog unread.
    pub unread_mark: bool,
    /// `dialog.unread_mentions_count`.
    pub unread_mentions_count: i32,
    /// `dialog.unread_reactions_count`.
    pub unread_reactions_count: i32,
    /// Creator or `manage_topics` admin right.
    pub can_manage_topics: bool,
    /// `chatFull`/`channelFull.translations_disabled`.
    #[uniffi(default = false)]
    pub translations_disabled: bool,
    /// `channel.autotranslation`.
    #[uniffi(default = false)]
    pub autotranslation: bool,
    #[uniffi(default = false)]
    pub is_scam: bool,
    #[uniffi(default = false)]
    pub is_fake: bool,
    #[uniffi(default = None)]
    pub emoji_status_until: Option<i64>,
    #[uniffi(default = None)]
    pub mute_until: Option<i32>,
    #[uniffi(default = None)]
    pub draft_text: Option<String>,
    #[uniffi(default = None)]
    pub cloud_draft: Option<CloudDraft>,
    #[uniffi(default = None)]
    pub last_message_sender_name: Option<String>,
    #[uniffi(default = None)]
    pub last_message_cache: Option<DialogPreviewCache>,
}

pub type DialogsCursorDto = mono_proto_types::dto::DialogsCursorDto;

#[uniffi::remote(Record)]
pub struct DialogsCursorDto {
    pub offset_date: i32,
    pub offset_id: i32,
    pub offset_peer_id: i64,
}

pub type DialogsPageDto = mono_proto_types::dto::DialogsPageDto;

#[uniffi::remote(Record)]
pub struct DialogsPageDto {
    pub chats: Vec<ChatDto>,
    /// The number of raw getDialogs entries, excluding separately fetched pins.
    pub raw_count: i32,
    /// Absent when there is no advancing Telegram offset.
    pub next_cursor: Option<DialogsCursorDto>,
    pub is_slice: bool,
    /// Unread archived chats from the `dialogFolder` entry; `None` means
    /// the server did not report it (never render that as a fake zero).
    #[uniffi(default = None)]
    pub archive_unread_chats: Option<i32>,
}

pub type FolderDto = mono_proto_types::dto::FolderDto;

#[uniffi::remote(Record)]
pub struct FolderDto {
    pub id: i32,
    pub title: String,
    pub chat_ids: Vec<i64>,
    pub exclude_chat_ids: Vec<i64>,
    pub include_contacts: bool,
    pub include_non_contacts: bool,
    pub include_groups: bool,
    pub include_channels: bool,
    pub include_bots: bool,
    pub exclude_muted: bool,
    pub exclude_read: bool,
    pub exclude_archived: bool,
    pub emoticon: String,
    /// `dialogFilter.pinned_peers`, distinct from include peers in [chat_ids].
    pub pinned_chat_ids: Vec<i64>,
    #[uniffi(default = false)]
    pub shared: bool,
}

pub type PeerReactionPolicy = mono_proto_types::dto::PeerReactionPolicy;

#[uniffi::remote(Enum)]
pub enum PeerReactionPolicy {
    All { allow_custom: bool },
    Only(Vec<ReactionChoiceDto>),
}

pub type ProfileDto = mono_proto_types::dto::ProfileDto;

#[uniffi::remote(Record)]
pub struct ProfileDto {
    pub id: i64,
    pub kind: String,
    pub title: String,
    pub username: Option<String>,
    pub about: Option<String>,
    pub avatar_cache_key: Option<String>,
    #[uniffi(default = false)]
    pub avatar_known: bool,
    pub is_self: bool,
    pub status: Option<String>,
    pub status_at: Option<i64>,
    /// Compact JSON of extra profile facts (members, phone, badges). Never log.
    pub extra_json: Option<String>,
    #[uniffi(default = None)]
    pub reaction_policy: Option<PeerReactionPolicy>,
}

pub type MessageDto = mono_proto_types::message::MessageDto;

#[uniffi::remote(Record)]
pub struct MessageDto {
    pub chat_id: i64,
    pub id: i32,
    pub sender_id: Option<i64>,
    pub text: Option<String>,
    pub date: i64,
    pub edit_date: Option<i64>,
    pub outgoing: bool,
    pub media_kind: Option<String>,
    pub media_cache_key: Option<String>,
    pub thumb_cache_key: Option<String>,
    pub media_duration: Option<i32>,
    pub media_width: Option<i32>,
    pub media_height: Option<i32>,
    pub reply_quote: Option<String>,
    /// Compact JSON list of `{kind,offset,length,url?}` entities for `reply_quote`.
    pub reply_quote_entities_json: Option<String>,
    /// Compact JSON list of `{kind,offset,length,url?}` message entities.
    pub entities_json: Option<String>,
    pub noforwards: bool,
    pub reply_to_msg_id: Option<i32>,
    pub reply_to_top_id: Option<i32>,
    pub fwd_from: Option<String>,
    pub fwd_from_id: Option<i64>,
    pub fwd_date: Option<i64>,
    pub via_bot: Option<String>,
    pub sender_name: Option<String>,
    pub sender_emoji_status_document_id: Option<i64>,
    pub grouped_id: Option<i64>,
    pub file_name: Option<String>,
    pub file_size: Option<i64>, // album / document meta
    pub supports_streaming: bool,
    pub reactions_json: Option<String>,
    pub replies_count: i32,
    pub discussion_peer_id: Option<i64>,
    /// Compact JSON for reply/inline keyboards. Never log.
    pub reply_markup_json: Option<String>,
    pub forum_topic: bool,
    /// Avatar already indexed at `(sender_id, 0)` when its key starts with `avatar:`.
    pub sender_photo_cache_key: Option<String>,
    /// `None` means the cached record predates media privacy metadata.
    #[uniffi(default = None)]
    pub media_preview_restricted: Option<bool>,
    #[uniffi(default = None)]
    pub media_spoiler: Option<bool>,
    #[uniffi(default = None)]
    pub media_ttl_seconds: Option<i32>,
    /// `message.summary_from_language`: server marked the message summarizable.
    #[uniffi(default = None)]
    pub summary_from_language: Option<String>,
    #[uniffi(default = None)]
    pub photo_candidate: Option<ExactPhotoCandidate>,
    #[uniffi(default = None)]
    pub hidden_edit_date: Option<i64>,
    #[uniffi(default = None)]
    pub reply_quote_source: Option<ReplyQuoteSource>,
    #[uniffi(default = None)]
    pub reply_target: Option<ReplyTargetDto>,
    #[uniffi(default = None)]
    pub photo_save_eligible: Option<bool>,
    #[uniffi(default = None)]
    pub safe_to_retain: Option<bool>,
    #[uniffi(default = None)]
    pub from_rank: Option<String>,
    #[uniffi(default = None)]
    pub reply_sender_name: Option<String>,
    #[uniffi(default = None)]
    pub reply_media_kind: Option<String>,
    #[uniffi(default = None)]
    pub is_rich: Option<bool>,
    #[uniffi(default = None)]
    pub reply_quote_offset: Option<i32>,
}

pub type DialogPreviewCache = mono_proto_types::message::DialogPreviewCache;

#[uniffi::remote(Enum)]
pub enum DialogPreviewCache {
    Omit,
    Text {
        edit_date: Option<i64>,
    },
    Media {
        label: String,
        edit_date: Option<i64>,
    },
}

pub type ExactPhotoCandidate = mono_proto_types::message::ExactPhotoCandidate;

#[uniffi::remote(Record)]
pub struct ExactPhotoCandidate {
    pub photo_id: i64,
    pub thumb_size: String,
    pub file_size: i64,
}

pub type ReplyTargetDto = mono_proto_types::message::ReplyTargetDto;

#[uniffi::remote(Record)]
pub struct ReplyTargetDto {
    pub peer_id: i64,
    pub message_id: Option<i32>,
}

pub type ReplyQuoteSource = mono_proto_types::message::ReplyQuoteSource;

#[uniffi::remote(Enum)]
pub enum ReplyQuoteSource {
    Explicit,
    Derived,
}

pub type InlineWebThumbnailDto = mono_proto_types::dto::InlineWebThumbnailDto;

#[uniffi::remote(Record)]
pub struct InlineWebThumbnailDto {
    pub url: String,
    pub access_hash: i64,
}

pub type MessagesPageDto = mono_proto_types::dto::MessagesPageDto;

#[uniffi::remote(Record)]
pub struct MessagesPageDto {
    pub messages: Vec<MessageDto>,
    pub total_count: i32,
}

pub type SavedGifDto = mono_proto_types::dto::SavedGifDto;

#[uniffi::remote(Record)]
pub struct SavedGifDto {
    pub document_id: i64,
    pub cache_key: String,
    pub thumb_cache_key: Option<String>,
    pub width: Option<i32>,
    pub height: Option<i32>,
    pub size: Option<i64>,
}

#[derive(uniffi::Record)]
pub struct ForumTopicDto {
    pub id: i32,
    pub title: String,
    pub icon_color: i32,
    pub icon_emoji_id: Option<i64>,
    pub top_message: i32,
    /// Date of `top_message` when the response carried it; the forum-topics
    /// pagination cursor needs it (0 when unknown).
    #[uniffi(default = 0)]
    pub top_message_date: i32,
    pub date: i32,
    pub unread_count: i32,
    pub unread_mentions_count: i32,
    pub unread_reactions_count: i32,
    pub read_inbox_max_id: i32,
    pub pinned: bool,
    pub closed: bool,
    pub hidden: bool,
    pub short: bool,
    pub deleted: bool,
    pub last_message_preview: Option<String>,
    #[uniffi(default = None)]
    pub mute_until: Option<i32>,
    #[uniffi(default = false)]
    pub has_notify_settings: bool,
}

#[derive(uniffi::Record)]
pub struct ForumTopicsPageDto {
    pub count: i32,
    pub topics: Vec<ForumTopicDto>,
}

impl From<mono_proto_types::dto::ForumTopicsPageDto> for ForumTopicsPageDto {
    fn from(page: mono_proto_types::dto::ForumTopicsPageDto) -> Self {
        Self {
            count: page.count,
            topics: page
                .topics
                .into_iter()
                .map(|topic| ForumTopicDto {
                    id: topic.id,
                    title: topic.title,
                    icon_color: topic.icon_color,
                    icon_emoji_id: topic.icon_emoji_id,
                    top_message: topic.top_message,
                    top_message_date: topic.top_message_date,
                    date: topic.date,
                    unread_count: topic.unread_count,
                    unread_mentions_count: topic.unread_mentions_count,
                    unread_reactions_count: topic.unread_reactions_count,
                    read_inbox_max_id: topic.read_inbox_max_id,
                    pinned: topic.pinned,
                    closed: topic.closed,
                    hidden: topic.hidden,
                    short: topic.short,
                    deleted: topic.deleted,
                    last_message_preview: topic.last_message_preview,
                    mute_until: topic.mute_until.flatten(),
                    has_notify_settings: topic.mute_until.is_some(),
                })
                .collect(),
        }
    }
}

pub type DiscussionDto = mono_proto_types::dto::DiscussionDto;

#[uniffi::remote(Record)]
pub struct DiscussionDto {
    pub chat_id: i64,
    pub message_id: i32,
    #[uniffi(default = None)]
    pub read_inbox_max_id: Option<i32>,
}

pub type ReactionChoiceDto = mono_proto_types::dto::ReactionChoiceDto;

#[uniffi::remote(Record)]
pub struct ReactionChoiceDto {
    pub emoticon: String,
    pub document_id: i64,
}

pub type ScheduledMessageDto = mono_proto_types::events::ScheduledMessageDto;

#[uniffi::remote(Record)]
pub struct ScheduledMessageDto {
    pub message: MessageDto,
    pub has_unsupported_content: bool,
}

pub type ContactImportSpec = mono_proto_messages::contacts::ContactImportSpec;
#[uniffi::remote(Record)]
pub struct ContactImportSpec {
    pub client_id: i64,
    pub phone: String,
    pub first_name: String,
    pub last_name: String,
}

pub type ContactImportMatch = mono_proto_messages::contacts::ContactImportMatch;
#[uniffi::remote(Record)]
pub struct ContactImportMatch {
    pub client_id: i64,
    pub user_id: i64,
}

pub type ContactImportPopularity = mono_proto_messages::contacts::ContactImportPopularity;
#[uniffi::remote(Record)]
pub struct ContactImportPopularity {
    pub client_id: i64,
    pub importers: i32,
}

pub type ContactImportResult = mono_proto_messages::contacts::ContactImportResult;
#[uniffi::remote(Record)]
pub struct ContactImportResult {
    pub imported: Vec<ContactImportMatch>,
    pub retry_client_ids: Vec<i64>,
    pub popular: Vec<ContactImportPopularity>,
}

pub type CloudDraft = mono_proto_types::events::CloudDraft;

#[uniffi::remote(Record)]
pub struct CloudDraft {
    pub chat_id: i64,
    pub thread_id: i32,
    pub text: String,
    pub entities_json: Option<String>,
    pub reply_to_message_id: i32,
    pub date: i32,
    pub no_webpage: bool,
    pub has_unsupported_content: bool,
    #[uniffi(default = None)]
    pub rich_message: Option<Box<CloudRichDraft>>,
}

pub type CloudRichDraft = mono_proto_types::events::CloudRichDraft;

#[uniffi::remote(Record)]
pub struct CloudRichDraft {
    pub layer: u32,
    pub tl: Vec<u8>,
}

pub type ChecklistTextEditDto = mono_proto_client::checklists::ChecklistTextEditDto;

#[uniffi::remote(Record)]
pub struct ChecklistTextEditDto {
    pub item_id: Option<i32>,
    pub text: String,
    pub entities_json: Option<String>,
    pub expected_text: String,
    pub expected_entities_json: Option<String>,
}

pub type UpdateEventDto = mono_proto_types::events::UpdateEventDto;

#[uniffi::remote(Enum)]
pub enum UpdateEventDto {
    PollChanged {
        poll_id: i64,
    },
    ChatsChanged,
    ChannelHistoryLost {
        chat_id: i64,
    },
    MessagePinsChanged {
        chat_id: i64,
    },
    DialogPinsChanged {
        folder_id: i32,
    },
    FoldersChanged,
    DraftChanged {
        draft: crate::dto::CloudDraft,
    },
    OutgoingMessageAcknowledged {
        random_id: i64,
        result: crate::OutgoingMessageResult,
    },
    ScheduledMessageChanged {
        message: crate::dto::ScheduledMessageDto,
    },
    ScheduledMessagesDeleted {
        chat_id: i64,
        message_ids: Vec<i32>,
        sent_message_ids: Option<Vec<i32>>,
    },
    NewMessage {
        message: MessageDto,
    },
    MessageContentInvalidated {
        chat_id: i64,
        message_id: i32,
    },
    MessageEdited {
        message: MessageDto,
    },
    MessagesDeleted {
        chat_id: Option<i64>,
        message_ids: Vec<i32>,
    },
    PeerTyping {
        chat_id: i64,
        user_id: i64,
        thread_id: Option<i32>,
        typing: bool,
        action: String,
    },
    PeerStatus {
        user_id: i64,
        status: Option<String>,
        status_at: Option<i64>,
    },
    PeerEmojiStatus {
        user_id: i64,
        document_id: Option<i64>,
        until: Option<i64>,
    },
    PeerDisplayNameChanged {
        user_id: i64,
        title: Option<String>,
    },
    ReadInbox {
        chat_id: i64,
        max_id: i32,
        still_unread: i32,
    },
    ReadOutbox {
        chat_id: i64,
        max_id: i32,
    },
    SavedGifsChanged,
    MessageReactions {
        chat_id: i64,
        message_id: i32,
        reactions_json: String,
    },
    DiscussionInbox {
        channel_id: i64,
        top_message_id: i32,
        read_max_id: i32,
    },
    /// Dialog rows from a lazy `messages.getPeerDialogs` batch. Not a full chat refresh.
    DialogsPatched {
        chats: Vec<ChatDto>,
    },
    /// Edge-triggered catch-up signal. True while difference or channel recovery is in flight.
    SyncState {
        is_syncing: bool,
    },
    Ignored {
        kind: String,
    },
    FolderChanged {
        id: i32,
        folder: Option<FolderDto>,
    },
    FolderOrderChanged {
        order: Vec<i32>,
    },
    PhoneCallChanged {
        call: PhoneCallDto,
    },
    PhoneCallSignalingData {
        phone_call_id: i64,
        data: Vec<u8>,
    },
    SecretChatChanged {
        chat: SecretChatDto,
    },
    SecretMessageReceived {
        message: SecretEncryptedMessageDto,
    },
    SecretChatTyping {
        chat_id: i32,
    },
    SecretMessagesRead {
        chat_id: i32,
        max_date: i32,
    },
}

pub type SecretChatDto = mono_proto_types::events::SecretChatDto;

#[uniffi::remote(Record)]
pub struct SecretChatDto {
    pub id: i32,
    pub access_hash: i64,
    pub state: String,
    pub admin_id: i64,
    pub participant_id: i64,
    pub date: i32,
    pub g_a_or_b: Vec<u8>,
    pub key_fingerprint: i64,
    pub history_deleted: bool,
}

pub type SecretEncryptedMessageDto = mono_proto_types::events::SecretEncryptedMessageDto;

#[uniffi::remote(Record)]
pub struct SecretEncryptedMessageDto {
    pub random_id: i64,
    pub chat_id: i32,
    pub date: i32,
    pub bytes: Vec<u8>,
    pub file_id: i64,
    pub file_access_hash: i64,
    pub file_size: i64,
    pub file_dc_id: i32,
    pub file_key_fingerprint: i32,
}

pub type ChannelCursorDto = mono_proto_types::dto::ChannelCursorDto;

#[uniffi::remote(Record)]
pub struct ChannelCursorDto {
    pub chat_id: i64,
    pub pts: i32,
}

pub type UpdateBatchDto = mono_proto_types::dto::UpdateBatchDto;

#[uniffi::remote(Record)]
pub struct UpdateBatchDto {
    pub account_generation: i64,
    pub batch_id: i64,
    pub events: Vec<UpdateEventDto>,
    pub cursor_after: Option<UpdatesStateDto>,
    pub channel_pts_after: Vec<ChannelCursorDto>,
}

#[derive(uniffi::Record)]
pub struct UpdateDrainDto {
    pub batches: Vec<UpdateBatchDto>,
    pub live_events: Vec<UpdateEventDto>,
    pub replay_required: bool,
}

pub type NotifySettingsDto = mono_proto_types::dto::NotifySettingsDto;

#[uniffi::remote(Record)]
pub struct NotifySettingsDto {
    pub show_previews: Option<bool>,
    pub silent: bool,
    pub mute_until: i32,
    pub stories_muted: bool,
    pub stories_hide_sender: bool,
    pub sound: String,
}

pub type NotifyExceptionDto = mono_proto_types::dto::NotifyExceptionDto;

#[uniffi::remote(Record)]
pub struct NotifyExceptionDto {
    pub peer_kind: String,
    pub chat_id: i64,
    pub topic_id: Option<i32>,
    pub show_previews: Option<bool>,
    pub silent: bool,
    pub mute_until: i32,
    pub stories_muted: bool,
    pub stories_hide_sender: bool,
    pub sound: String,
}

pub type UpdatesStateDto = mono_proto_types::updates_state::UpdatesStateDto;

#[uniffi::remote(Record)]
pub struct UpdatesStateDto {
    pub pts: i32,
    pub qts: i32,
    pub date: i32,
    pub seq: i32,
}

pub type StickerPackDto = mono_proto_types::dto::StickerPackDto;

#[uniffi::remote(Record)]
pub struct StickerPackDto {
    pub id: i64,
    pub access_hash: i64,
    pub title: String,
    pub short_name: String,
    pub count: i32,
    pub is_emoji: bool,
    pub preview_document_ids: Vec<i64>,
}

pub type StickerCatalogDto = mono_proto_types::dto::StickerCatalogDto;

#[uniffi::remote(Record)]
pub struct StickerCatalogDto {
    pub hash: i64,
    pub not_modified: bool,
    pub sets: Vec<StickerPackDto>,
}

pub type StickerListDto = mono_proto_types::dto::StickerListDto;

#[uniffi::remote(Record)]
pub struct StickerListDto {
    pub hash: i64,
    pub not_modified: bool,
    pub document_ids: Vec<i64>,
}

pub type ResolvedPeerDto = mono_proto_types::dto::ResolvedPeerDto;

#[uniffi::remote(Record)]
pub struct ResolvedPeerDto {
    pub peer_id: i64,
    pub username: Option<String>,
    pub title: String,
    pub is_bot: bool,
}

pub type InlineBotResultDto = mono_proto_types::dto::InlineBotResultDto;

#[uniffi::remote(Record)]
pub struct InlineBotResultDto {
    pub id: String,
    pub kind: String,
    pub title: Option<String>,
    pub description: Option<String>,
    pub url: Option<String>,
    pub document_id: Option<i64>,
    pub thumb_cache_key: Option<String>,
    #[uniffi(default = None)]
    pub proxied_thumbnail: Option<InlineWebThumbnailDto>,
}

pub type InlineBotResultsDto = mono_proto_types::dto::InlineBotResultsDto;

#[uniffi::remote(Record)]
pub struct InlineBotResultsDto {
    pub query_id: i64,
    pub gallery: bool,
    pub next_offset: Option<String>,
    pub cache_time: i32,
    pub results: Vec<InlineBotResultDto>,
}

pub type SearchPeerDto = mono_proto_types::dto::SearchPeerDto;

#[uniffi::remote(Record)]
pub struct SearchPeerDto {
    pub peer_id: i64,
    pub title: String,
    pub username: Option<String>,
    pub kind: String,
    pub is_bot: bool,
    pub is_group: bool,
    pub is_channel: bool,
}

pub type ContactsSearchDto = mono_proto_types::dto::ContactsSearchDto;

#[uniffi::remote(Record)]
pub struct ContactsSearchDto {
    pub people: Vec<SearchPeerDto>,
    pub chats: Vec<SearchPeerDto>,
}

pub type GlobalMessageSearchDto = mono_proto_types::dto::GlobalMessageSearchDto;

#[uniffi::remote(Record)]
pub struct GlobalMessageSearchDto {
    pub messages: Vec<MessageDto>,
    pub next_rate: i32,
    pub next_peer_id: i64,
    pub next_offset_id: i32,
}

pub type BotCallbackAnswerDto = mono_proto_types::dto::BotCallbackAnswerDto;

#[uniffi::remote(Record)]
pub struct BotCallbackAnswerDto {
    pub alert: bool,
    pub message: Option<String>,
    pub url: Option<String>,
    pub cache_time: i32,
}

pub type UploadItemDto = mono_proto_types::dto::UploadItemDto;

#[uniffi::remote(Record)]
pub struct UploadItemDto {
    pub path: String,
    pub kind: String,
    pub mime_type: String,
    pub file_name: String,
    pub caption: String,
    pub entities_json: Option<String>,
    pub duration: i32,
    pub width: i32,
    pub height: i32,
    pub random_id: i64,
    /// Send photo/video media behind a spoiler blur.
    #[uniffi(default = false)]
    pub spoiler: bool,
    /// Self-destruct timer for photo/video media; `None` keeps it permanent.
    #[uniffi(default = None)]
    pub ttl_seconds: Option<i32>,
}

pub type JoinChatDto = mono_proto_types::dto::JoinChatDto;

#[uniffi::remote(Record)]
pub struct JoinChatDto {
    pub joined: bool,
    pub can_send_plain: bool,
    pub can_send_photos: bool,
    pub can_send_polls: bool,
}

pub type ReactionPeerDto = mono_proto_messages::extras_rpc::ReactionPeerDto;

#[uniffi::remote(Record)]
pub struct ReactionPeerDto {
    pub peer_id: i64,
    pub title: String,
    pub date: i32,
    pub emoticon: String,
    pub document_id: i64,
}

pub type ReactionPeersDto = mono_proto_messages::extras_rpc::ReactionPeersDto;

#[uniffi::remote(Record)]
pub struct ReactionPeersDto {
    pub next_offset: Option<String>,
    pub peers: Vec<ReactionPeerDto>,
    pub count: i32,
}

pub type PollVoterDto = mono_proto_messages::extras_rpc::PollVoterDto;

#[uniffi::remote(Record)]
pub struct PollVoterDto {
    pub peer_id: i64,
    pub title: String,
    pub date: i32,
    pub options: Vec<Vec<u8>>,
}

pub type PollVotersDto = mono_proto_messages::extras_rpc::PollVotersDto;

#[uniffi::remote(Record)]
pub struct PollVotersDto {
    pub next_offset: Option<String>,
    pub voters: Vec<PollVoterDto>,
    pub count: i32,
}

pub type ChecklistSendSpec = mono_proto_client::ChecklistSendSpec;
#[uniffi::remote(Record)]
pub struct ChecklistSendSpec {
    pub title: String,
    pub items: Vec<String>,
    pub others_can_append: bool,
    pub others_can_complete: bool,
}

pub type ContactSendSpec = mono_proto_client::ContactSendSpec;
#[uniffi::remote(Record)]
pub struct ContactSendSpec {
    pub phone: String,
    pub first_name: String,
    pub last_name: String,
    pub vcard: String,
}

pub type LocationSendSpec = mono_proto_client::LocationSendSpec;
#[uniffi::remote(Record)]
pub struct LocationSendSpec {
    pub latitude: f64,
    pub longitude: f64,
    pub live_period: i32,
    pub heading: Option<i32>,
}

pub type PollSendSpec = mono_proto_client::PollSendSpec;
#[uniffi::remote(Record)]
pub struct PollSendSpec {
    pub question: String,
    pub answers: Vec<String>,
    pub anonymous: bool,
    pub multiple_choice: bool,
    pub quiz: bool,
    pub correct_answer: Option<u32>,
    pub solution: Option<String>,
}

pub type SendOptions = mono_proto_runtime::send_options::SendOptions;
#[uniffi::remote(Record)]
pub struct SendOptions {
    pub silent: bool,
    pub no_webpage: bool,
    pub schedule_date: Option<i32>,
}

pub type OutgoingMessageResult = mono_proto_types::events::OutgoingMessageResult;
#[uniffi::remote(Enum)]
pub enum OutgoingMessageResult {
    Sent { message: MessageDto },
    Scheduled { message: ScheduledMessageDto },
}

pub type ReadParticipantDto = mono_proto_messages::messages::read_receipts_rpc::ReadParticipantDto;
#[uniffi::remote(Record)]
pub struct ReadParticipantDto {
    pub peer_id: i64,
    pub date: i32,
}

pub type ReadParticipantsDto =
    mono_proto_messages::messages::read_receipts_rpc::ReadParticipantsDto;
#[uniffi::remote(Record)]
pub struct ReadParticipantsDto {
    pub participants: Vec<ReadParticipantDto>,
    pub error: Option<String>,
}

pub type OutboxReadDto = mono_proto_messages::messages::read_receipts_rpc::OutboxReadDto;
#[uniffi::remote(Record)]
pub struct OutboxReadDto {
    pub date: i32,
    pub error: Option<String>,
}

pub type ReadReceiptConfigDto =
    mono_proto_messages::messages::read_receipts_rpc::ReadReceiptConfigDto;
#[uniffi::remote(Record)]
pub struct ReadReceiptConfigDto {
    pub chat_read_mark_size_threshold: i32,
    pub chat_read_mark_expire_period: i32,
    pub pm_read_date_expire_period: i32,
    pub from_server: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct LottieSize {
    pub width: u32,
    pub height: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct VpxFrame {
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct VpxAlphaFrame {
    pub width: u32,
    pub height: u32,
    pub alpha: Vec<u8>,
}

pub type TextToolTextDto = mono_proto_client::text_tools::TextToolTextDto;

#[uniffi::remote(Record)]
pub struct TextToolTextDto {
    pub text: String,
    /// Compact JSON list of `{kind,offset,length,url?,text?}` entities.
    pub entities_json: Option<String>,
}

pub type AiTextResultDto = mono_proto_client::text_tools::AiTextResultDto;

#[uniffi::remote(Record)]
pub struct AiTextResultDto {
    pub result: TextToolTextDto,
    pub diff: Option<TextToolTextDto>,
}

pub type AiTextToneDto = mono_proto_client::text_tools::AiTextToneDto;

#[uniffi::remote(Record)]
pub struct AiTextToneDto {
    /// `default:<tone>` for server defaults, the slug for custom tones.
    pub key: String,
    pub title: String,
    pub emoji_id: i64,
    pub creator: bool,
    pub prompt: Option<String>,
}

pub type TextToolsAvailabilityDto = mono_proto_client::text_tools::TextToolsAvailabilityDto;

#[uniffi::remote(Record)]
pub struct TextToolsAvailabilityDto {
    pub manual_translation: bool,
    pub chat_translation: bool,
    pub peer_translations_disabled: bool,
    pub channel_auto_translation: bool,
    pub peer_lookup_error: Option<String>,
}

pub type TextToolsConfigDto = mono_proto_client::text_tools::TextToolsConfigDto;

#[uniffi::remote(Record)]
pub struct TextToolsConfigDto {
    /// `enabled` | `alternative` | `system` | `disabled`.
    pub translations_manual_enabled: String,
    /// `enabled` | `alternative` | `system` | `disabled`.
    pub translations_auto_enabled: String,
}

pub type CallProtocolDto = mono_proto_types::calls::CallProtocolDto;

#[uniffi::remote(Record)]
pub struct CallProtocolDto {
    pub udp_p2p: bool,
    pub udp_reflector: bool,
    pub min_layer: i32,
    pub max_layer: i32,
    pub library_versions: Vec<String>,
}

pub type CallConnectionDto = mono_proto_types::calls::CallConnectionDto;

#[uniffi::remote(Record)]
pub struct CallConnectionDto {
    pub id: i64,
    pub ip: String,
    pub ipv6: String,
    pub port: i32,
    pub tcp: bool,
    pub turn: bool,
    pub stun: bool,
    pub peer_tag: Vec<u8>,
    pub username: String,
    pub password: String,
}

pub type PhoneCallDto = mono_proto_types::calls::PhoneCallDto;

#[uniffi::remote(Record)]
pub struct PhoneCallDto {
    /// `empty` | `waiting` | `requested` | `accepted` | `active` | `discarded`.
    pub state: String,
    pub id: i64,
    pub access_hash: i64,
    pub video: bool,
    pub conference_supported: bool,
    pub date: i32,
    pub admin_id: i64,
    pub participant_id: i64,
    pub g_a_hash: Vec<u8>,
    pub g_b: Vec<u8>,
    pub g_a_or_b: Vec<u8>,
    pub key_fingerprint: i64,
    pub protocol: Option<CallProtocolDto>,
    pub connections: Vec<CallConnectionDto>,
    pub p2p_allowed: bool,
    pub start_date: i32,
    pub receive_date: Option<i32>,
    /// `missed` | `disconnect` | `hangup` | `busy` | `migrate_conference_call`, empty when absent.
    pub discard_reason: String,
    pub duration: Option<i32>,
    pub need_rating: bool,
    pub need_debug: bool,
    pub custom_parameters_json: Option<String>,
}

/// `messages.getDhConfig` result. When `not_modified`, `g`/`p` are empty and
/// the caller reuses its cached parameters with the fresh `random`.
#[derive(uniffi::Record)]
pub struct DhConfigDto {
    pub not_modified: bool,
    pub g: i32,
    pub p: Vec<u8>,
    pub version: i32,
    pub random: Vec<u8>,
}

/// One DH exponent held in Rust; only the public value crosses to Kotlin.
#[derive(uniffi::Record)]
pub struct CallDhSessionDto {
    pub session_id: u64,
    pub public_value: Vec<u8>,
    /// SHA-256 of `public_value` (`g_a_hash` for the call initiator).
    pub public_hash: Vec<u8>,
}

/// Derived 256-byte call key plus its `key_fingerprint`.
#[derive(uniffi::Record)]
pub struct CallKeyDto {
    pub key: Vec<u8>,
    pub key_fingerprint: i64,
}

/// One `messageActionPhoneCall` service message from the server call log
/// (`messages.search` with `inputMessagesFilterPhoneCalls`, empty peer).
#[derive(uniffi::Record)]
pub struct CallHistoryEntryDto {
    pub message_id: i32,
    pub peer_id: i64,
    /// Display name from the response's user list; empty when absent.
    pub peer_title: String,
    pub date: i32,
    pub outgoing: bool,
    pub video: bool,
    pub call_id: i64,
    /// `missed` | `disconnect` | `hangup` | `busy` | `migrate_conference_call`, empty when absent.
    pub discard_reason: String,
    pub duration: Option<i32>,
}

#[derive(uniffi::Record)]
pub struct CallHistoryPageDto {
    pub entries: Vec<CallHistoryEntryDto>,
    /// Server-side total for the filter; -1 when the response carried no count.
    pub total_count: i32,
}

#[derive(uniffi::Record)]
pub struct ArchiveSettingsDto {
    pub keep_archived_unmuted: bool,
    pub keep_archived_folders: bool,
    pub archive_and_mute_new_noncontact_peers: bool,
}

/// One `inputPrivacyKey` (https://core.telegram.org/type/InputPrivacyKey).
#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum PrivacyKeyDto {
    StatusTimestamp,
    ChatInvite,
    PhoneCall,
    PhoneP2p,
    Forwards,
    ProfilePhoto,
    PhoneNumber,
    AddedByPhone,
    VoiceMessages,
    About,
    Birthday,
    StarGiftsAutoSave,
    NoPaidMessages,
    SavedMusic,
}

/// Base audience of one privacy key: `privacyValueAllowAll`,
/// `privacyValueAllowContacts`, or `privacyValueDisallowAll`.
#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum PrivacyAudienceDto {
    Everybody,
    MyContacts,
    Nobody,
}

/// Rules of one privacy key (`account.privacyRules`). User ids are raw
/// Telegram user ids; chat ids are app `PeerId` values (basic groups
/// `-id`, channels `-(1_000_000_000_000 + id)`), encoded from the raw TL
/// ids by chat kind. `bots` is `None` when the server sent neither
/// `privacyValueAllowBots` nor `privacyValueDisallowBots`.
/// `disallow_contacts` carries `privacyValueDisallowContacts` (with
/// `Everybody` it means everybody except contacts).
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct PrivacySettingsDto {
    pub key: PrivacyKeyDto,
    pub audience: PrivacyAudienceDto,
    pub always_allow_user_ids: Vec<i64>,
    pub never_allow_user_ids: Vec<i64>,
    pub always_allow_chat_ids: Vec<i64>,
    pub never_allow_chat_ids: Vec<i64>,
    pub allow_close_friends: bool,
    pub allow_premium: bool,
    pub bots: Option<bool>,
    pub disallow_contacts: bool,
}

/// One exported invite link (`chatInviteExported`); the public-join-requests
/// pseudo-link carries no link and is flagged instead.
#[derive(uniffi::Record)]
pub struct ChatInviteLinkDto {
    pub link: String,
    pub title: Option<String>,
    pub admin_id: i64,
    pub date: i32,
    pub expire_date: Option<i32>,
    pub usage_limit: Option<i32>,
    pub usage: Option<i32>,
    pub requested: Option<i32>,
    pub revoked: bool,
    pub permanent: bool,
    pub request_needed: bool,
    pub public_join_requests: bool,
}

#[derive(uniffi::Record)]
pub struct ChatInvitesPageDto {
    pub count: i32,
    pub invites: Vec<ChatInviteLinkDto>,
}

/// `messages.checkChatInvite` preview. `chat_id` is the encoded peer id when
/// the server names the chat (`chatInviteAlready`/`chatInvitePeek`), else 0.
#[derive(uniffi::Record)]
pub struct InvitePreviewDto {
    pub title: String,
    pub about: Option<String>,
    pub participants_count: i32,
    pub is_channel: bool,
    pub is_broadcast: bool,
    pub is_megagroup: bool,
    pub request_needed: bool,
    pub verified: bool,
    pub scam: bool,
    pub fake: bool,
    pub already_joined: bool,
    pub chat_id: i64,
    pub expires: Option<i32>,
}

#[derive(uniffi::Record)]
pub struct ChatInviteImporterDto {
    pub user_id: i64,
    pub name: String,
    pub username: Option<String>,
    pub date: i32,
    pub about: Option<String>,
    pub requested: bool,
    pub approved_by: Option<i64>,
}

#[derive(uniffi::Record)]
pub struct ChatInviteImportersPageDto {
    pub count: i32,
    pub importers: Vec<ChatInviteImporterDto>,
}

/// `chatAdminRights` flags for one administrator.
#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct GroupAdminRightsDto {
    pub change_info: bool,
    pub post_messages: bool,
    pub edit_messages: bool,
    pub delete_messages: bool,
    pub ban_users: bool,
    pub invite_users: bool,
    pub pin_messages: bool,
    pub add_admins: bool,
    pub anonymous: bool,
    pub manage_call: bool,
    pub other: bool,
    pub manage_topics: bool,
    pub post_stories: bool,
    pub edit_stories: bool,
    pub delete_stories: bool,
    pub manage_direct_messages: bool,
    pub manage_ranks: bool,
    pub manage_linked_peers: bool,
    pub manage_welcome_messages: bool,
}

/// `chatBannedRights` flags; a set flag forbids the action until `until_date`.
#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct GroupBannedRightsDto {
    pub view_messages: bool,
    pub send_messages: bool,
    pub send_media: bool,
    pub send_stickers: bool,
    pub send_gifs: bool,
    pub send_games: bool,
    pub send_inline: bool,
    pub embed_links: bool,
    pub send_polls: bool,
    pub change_info: bool,
    pub invite_users: bool,
    pub pin_messages: bool,
    pub manage_topics: bool,
    pub send_photos: bool,
    pub send_videos: bool,
    pub send_round_videos: bool,
    pub send_audios: bool,
    pub send_voices: bool,
    pub send_docs: bool,
    pub send_plain: bool,
    pub edit_rank: bool,
    pub send_reactions: bool,
    pub manage_linked_peers: bool,
    pub until_date: i32,
}

/// The signed-in account's standing in one group or channel.
#[derive(Debug, Clone, uniffi::Record)]
pub struct GroupManagementStateDto {
    /// `chat` basic group, `group` megagroup, `channel` broadcast channel.
    pub kind: String,
    pub self_id: i64,
    pub creator: bool,
    pub left: bool,
    pub is_admin: bool,
    pub admin_rights: GroupAdminRightsDto,
    pub banned_rights: GroupBannedRightsDto,
    pub default_banned_rights: GroupBannedRightsDto,
    pub forum: bool,
    pub forum_tabs: bool,
    pub can_set_username: bool,
}

/// A created group/channel and the invitees the server refused to add.
#[derive(Debug, Clone, uniffi::Record)]
pub struct CreatedChatDto {
    pub chat_id: i64,
    pub missing_invitee_ids: Vec<i64>,
}

/// One channel/megagroup participant's current admin and banned rights.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ParticipantRightsDto {
    pub is_admin: bool,
    pub admin_rights: GroupAdminRightsDto,
    pub banned_rights: GroupBannedRightsDto,
    pub rank: Option<String>,
}

/// One chat inside a shared-folder invite, update set, or leave suggestion.
/// `kind` is `user`, `bot`, `group`, or `channel`; `title` is empty when the
/// server response carried no name for the peer (leave suggestions).
#[derive(uniffi::Record)]
pub struct SharedFolderChatDto {
    pub chat_id: i64,
    pub title: String,
    pub kind: String,
    /// Already a member of this chat (invite preview only).
    pub already_joined: bool,
}

/// One exported shared-folder invite link (`exportedChatlistInvite`).
#[derive(uniffi::Record)]
pub struct SharedFolderInviteDto {
    pub title: String,
    pub url: String,
    /// Last path segment of `url`; the slug edit/delete calls take.
    pub slug: String,
    pub chat_ids: Vec<i64>,
}

#[derive(uniffi::Record)]
pub struct SharedFolderInvitesDto {
    pub invites: Vec<SharedFolderInviteDto>,
    /// Names for the peers referenced by the invites.
    pub chats: Vec<SharedFolderChatDto>,
}

/// Preview of a shared-folder invite link (`chatlists.checkChatlistInvite`).
#[derive(uniffi::Record)]
pub struct SharedFolderPreviewDto {
    /// The folder is already in the account's folder list.
    pub already_joined: bool,
    /// Existing folder id when `already_joined`, otherwise 0.
    pub filter_id: i32,
    pub title: String,
    pub emoticon: String,
    pub chats: Vec<SharedFolderChatDto>,
}

/// Chats a joined shared folder gained since it was added
/// (`chatlists.getChatlistUpdates`).
#[derive(uniffi::Record)]
pub struct SharedFolderUpdatesDto {
    pub chats: Vec<SharedFolderChatDto>,
}

/// Whether this account owns invite links for a folder
/// (`dialogFilterChatlist.has_my_invites`).
#[derive(uniffi::Record)]
pub struct SharedFolderRightsDto {
    pub shared: bool,
    pub has_my_invites: bool,
}

pub type BlockedPeer = mono_proto_client::contacts::BlockedPeer;

#[uniffi::remote(Record)]
pub struct BlockedPeer {
    pub id: i64,
    pub title: String,
    pub username: Option<String>,
    pub can_unblock: bool,
}

pub type BlockedPeersPage = mono_proto_client::contacts::BlockedPeersPage;

#[uniffi::remote(Record)]
pub struct BlockedPeersPage {
    pub peers: Vec<BlockedPeer>,
    pub next_offset: Option<i32>,
}

/// Server rollout and document limits for rich messages
/// (`rich_messages::get_policy`). `posting` is `disabled`, `premium`, or
/// `enabled`.
#[derive(uniffi::Record)]
pub struct RichMessagePolicyDto {
    pub posting: String,
    pub max_text_length: i32,
    pub max_blocks: i32,
    pub max_depth: i32,
    pub max_media: i32,
    pub max_table_columns: i32,
}

/// One `storyItem` (https://core.telegram.org/constructor/storyItem).
/// `media_kind` is `photo`, `video`, `live`, or `unsupported`; `privacy` is
/// `everyone`, `contacts`, `close_friends`, `selected`, or empty when the
/// server did not include privacy rules (other peers' stories).
#[derive(uniffi::Record)]
pub struct StoryDto {
    pub peer_id: i64,
    pub story_id: i32,
    pub date: i32,
    pub expire_date: i32,
    pub caption: Option<String>,
    pub media_kind: String,
    pub width: i32,
    pub height: i32,
    pub duration: i32,
    pub views_count: i32,
    pub reactions_count: i32,
    pub sent_reaction: Option<String>,
    pub pinned: bool,
    pub public: bool,
    pub close_friends: bool,
    pub out: bool,
    pub privacy: String,
    pub live_call_id: i64,
    pub live_call_access_hash: i64,
}

#[derive(uniffi::Record)]
pub struct PeerStoriesDto {
    pub peer_id: i64,
    pub title: String,
    pub username: Option<String>,
    pub max_read_id: i32,
    pub stories: Vec<StoryDto>,
}

#[derive(uniffi::Record)]
pub struct StoriesFeedDto {
    pub state: String,
    pub has_more: bool,
    pub peers: Vec<PeerStoriesDto>,
}

#[derive(uniffi::Record)]
pub struct StoryArchiveDto {
    pub count: i32,
    pub stories: Vec<StoryDto>,
}

/// `phone.groupCallStreamRtmpUrl` for a live story RTMP stream.
#[derive(uniffi::Record)]
pub struct LiveRtmpUrlDto {
    pub url: String,
    pub key: String,
}

pub type TwoStepStateDto = mono_proto_client::account::TwoStepStateDto;

#[uniffi::remote(Record)]
pub struct TwoStepStateDto {
    pub has_password: bool,
    pub hint: Option<String>,
    pub has_recovery: bool,
    pub email_unconfirmed_pattern: Option<String>,
    pub pending_reset_date: Option<i32>,
}

pub type ChatThemeDto = mono_proto_client::account::ChatThemeDto;

#[uniffi::remote(Record)]
pub struct ChatThemeDto {
    pub emoticon: Option<String>,
    pub gift_slug: Option<String>,
    pub gift_title: Option<String>,
}

pub type ThemeDto = mono_proto_client::account::ThemeDto;

#[uniffi::remote(Record)]
pub struct ThemeDto {
    pub id: i64,
    pub access_hash: i64,
    pub slug: String,
    pub title: String,
    pub emoticon: Option<String>,
    pub installs_count: Option<i32>,
    pub creator: bool,
    pub is_default: bool,
    pub for_chat: bool,
    pub accent_color: Option<i32>,
    pub dark: bool,
}
