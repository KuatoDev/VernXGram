use crate::{UpdateBatchDto, UpdateDrainDto};

#[cfg(target_os = "android")]
#[allow(unsafe_code)]
#[jni::jni_mangle("id.vern.xgram.mtproto.MtprotoNativeLoader")]
pub extern "system" fn init_platform_verifier<'caller>(
    mut unowned_env: jni::EnvUnowned<'caller>,
    _this: jni::objects::JObject<'caller>,
    context: jni::objects::JObject<'caller>,
) {
    unowned_env
        .with_env(|env| rustls_platform_verifier::android::init_with_env(env, context))
        .resolve::<jni::errors::ThrowRuntimeExAndDefault>();
}

use crate::lottie;
use crate::qr;
use crate::vpx;
use crate::waveform;
use crate::{
    AuthCodeSent, AuthSignedIn, BotCallbackAnswerDto, ChatDto, ChatInviteImportersPageDto,
    ChatInviteLinkDto, ChatInvitesPageDto, ContactsSearchDto, CreatedChatDto, DeviceSessionDto,
    DialogsPageDto, DiscussionDto, FolderDto, ForumTopicsPageDto, GlobalMessageSearchDto,
    GroupAdminRightsDto, GroupBannedRightsDto, GroupManagementStateDto, InlineBotResultsDto,
    InstantViewDto, InvitePreviewDto, JoinChatDto, LottieSize, MessageDto, MessagesPageDto,
    ParticipantRightsDto,
    MtprotoError, NotifyExceptionDto, NotifySettingsDto, OutboxReadDto, PollVotersDto, ProfileDto,
    QrLoginDto, ReactionChoiceDto, ReactionPeersDto, ReadParticipantsDto, ReadReceiptConfigDto,
    ResolvedPeerDto, SavedGifDto, StickerCatalogDto, StickerListDto, StickerPackDto,
    UpdatesStateDto, UploadItemDto, VpxAlphaFrame, VpxFrame, WallpaperCatalogDto,
};
use mono_proto_media as proto_media;
use mono_proto_messages as proto_messages;
use mono_proto_observability as proto_observability;
use mono_proto_runtime as proto_runtime;
use mono_proto_socket as proto_socket;

#[uniffi::export]
pub fn passkeys_enabled(handle: u64) -> Result<bool, MtprotoError> {
    mono_proto_client::passkeys::passkeys_enabled(handle)
}

#[uniffi::export]
pub fn init_passkey_login(handle: u64) -> Result<crate::PasskeyLoginOptionsDto, MtprotoError> {
    mono_proto_client::passkeys::init_passkey_login(handle)
}

#[uniffi::export]
pub fn finish_passkey_login(
    handle: u64,
    credential: crate::PasskeyCredentialDto,
    dc_id: i32,
    auth_key_id: i64,
) -> Result<AuthSignedIn, MtprotoError> {
    mono_proto_client::passkeys::finish_passkey_login(handle, credential, dc_id, auth_key_id)
}

#[uniffi::export]
pub fn init_passkey_registration(handle: u64) -> Result<String, MtprotoError> {
    mono_proto_client::passkeys::init_passkey_registration(handle)
}

#[uniffi::export]
pub fn register_passkey(
    handle: u64,
    credential: crate::PasskeyCredentialDto,
) -> Result<crate::PasskeyDto, MtprotoError> {
    mono_proto_client::passkeys::register_passkey(handle, credential)
}

#[uniffi::export]
pub fn get_passkeys(handle: u64) -> Result<Vec<crate::PasskeyDto>, MtprotoError> {
    mono_proto_client::passkeys::get_passkeys(handle)
}

#[uniffi::export]
pub fn delete_passkey(handle: u64, id: String) -> Result<bool, MtprotoError> {
    mono_proto_client::passkeys::delete_passkey(handle, id)
}

#[uniffi::export]
pub fn export_login_token(handle: u64) -> Result<QrLoginDto, MtprotoError> {
    mono_proto_client::auth::export_login_token(handle)
}

#[uniffi::export]
pub fn poll_login_token(handle: u64) -> Result<bool, MtprotoError> {
    mono_proto_client::auth::poll_login_token(handle)
}

#[uniffi::export]
pub fn get_device_sessions(handle: u64) -> Result<Vec<DeviceSessionDto>, MtprotoError> {
    mono_proto_client::auth::get_device_sessions(handle)
}

#[uniffi::export]
pub fn accept_login_token(handle: u64, token: Vec<u8>) -> Result<DeviceSessionDto, MtprotoError> {
    mono_proto_client::auth::accept_login_token(handle, token)
}

#[uniffi::export]
pub fn revoke_device_session(handle: u64, hash: i64) -> Result<(), MtprotoError> {
    mono_proto_client::auth::revoke_device_session(handle, hash)
}

#[uniffi::export]
pub fn get_wallpapers(handle: u64, hash: i64) -> Result<WallpaperCatalogDto, MtprotoError> {
    mono_proto_client::extras::get_wallpapers(handle, hash)
}

#[uniffi::export]
pub fn get_web_page(handle: u64, url: String, hash: i32) -> Result<InstantViewDto, MtprotoError> {
    mono_proto_client::extras::get_web_page(handle, url, hash)
}

#[uniffi::export]
pub fn get_web_page_preview(handle: u64, message: String) -> Result<InstantViewDto, MtprotoError> {
    mono_proto_client::extras::get_web_page_preview(handle, message)
}

#[uniffi::export]
pub fn download_wallpaper(
    handle: u64,
    id: i64,
    access_hash: i64,
    dest_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_wallpaper(handle, id, access_hash, dest_path)
}

#[uniffi::export]
pub fn create_request_control() -> u64 {
    proto_runtime::request_control::create()
}
#[uniffi::export]
pub fn bind_request_control(id: u64) -> u64 {
    proto_runtime::request_control::bind(id)
}
#[uniffi::export]
pub fn cancel_request_control(id: u64) {
    proto_runtime::request_control::cancel(id);
}
#[uniffi::export]
pub fn release_request_control(id: u64) {
    proto_runtime::request_control::release(id);
}

#[uniffi::export]
pub fn promote_request_control(id: u64, class: i32) {
    let class = match class {
        0 => proto_runtime::scheduler::RequestClass::InteractiveRead,
        1 => proto_runtime::scheduler::RequestClass::BackgroundRead,
        2 | 5 | 6 | 7 => proto_runtime::scheduler::RequestClass::InteractiveMedia,
        3 => proto_runtime::scheduler::RequestClass::BackgroundMedia,
        4 => proto_runtime::scheduler::RequestClass::InteractiveWrite,
        _ => return,
    };
    proto_runtime::request_control::promote(id, class);
}

/// 0 interactive read, 1 background read, 2 interactive media, 3 background media,
/// 4 interactive write, 5 ordinary media, 6 visible media, 7 user media.
#[uniffi::export]
pub fn set_dispatch_class(class: i32) {
    proto_media::profile::set_request_profile(match class {
        3 => Some(proto_runtime::transfer_window::DownloadProfile::Background),
        5 => Some(proto_runtime::transfer_window::DownloadProfile::Ordinary),
        6 => Some(proto_runtime::transfer_window::DownloadProfile::Visible),
        7 => Some(proto_runtime::transfer_window::DownloadProfile::User),
        _ => None,
    });
    let class = match class {
        0 => proto_runtime::scheduler::RequestClass::InteractiveRead,
        1 => proto_runtime::scheduler::RequestClass::BackgroundRead,
        2 | 5 | 6 | 7 => proto_runtime::scheduler::RequestClass::InteractiveMedia,
        3 => proto_runtime::scheduler::RequestClass::BackgroundMedia,
        4 => proto_runtime::scheduler::RequestClass::InteractiveWrite,
        _ => proto_runtime::scheduler::RequestClass::InteractiveRead,
    };
    proto_runtime::scheduler::set_current_class(class);
}

/// Media lanes and in-flight download parts, each clamped to 1..=8.
#[uniffi::export]
pub fn set_download_concurrency(lanes: i32, parts: i32) {
    let lanes = lanes.max(1) as usize;
    proto_runtime::scheduler::set_active_media_lanes(lanes);
    mono_proto_client::registry::visit_policies(|policy| policy.follow_media_lanes(lanes));
    mono_proto_client::lanes::set_pipeline_parts(parts.max(1) as usize);
}

#[uniffi::export]
pub fn set_file_part_kib(kib: i32) {
    let bytes = proto_runtime::transfer_policy::normalize_file_part_kib(kib);
    let kib = if bytes == proto_messages::upload_rpc::FILE_PART_FAST {
        512
    } else {
        32
    };
    proto_runtime::transfer_policy::default_policy().assign_file_part_kib(kib);
    mono_proto_client::registry::visit_policies(|policy| policy.follow_file_part_kib(kib));
}

#[uniffi::export]
pub fn set_download_chunk_kib(kib: i32) {
    let size = proto_runtime::transfer_policy::normalize_chunk(kib.checked_mul(1024).unwrap_or(0));
    proto_runtime::transfer_policy::default_policy().assign_chunk_size(size);
    mono_proto_client::registry::visit_policies(|policy| policy.follow_chunk_size(size));
}

#[uniffi::export(callback_interface)]
pub trait DownloadProgressListener: Send + Sync {
    fn on_progress(&self, path: String, downloaded: i64, total: i64);
}

#[uniffi::export]
pub fn set_download_progress_listener(listener: Box<dyn DownloadProgressListener>) {
    let listener: std::sync::Arc<dyn DownloadProgressListener> = std::sync::Arc::from(listener);
    let callback: proto_runtime::transfer_policy::ProgressCallback =
        std::sync::Arc::new(move |path: &str, downloaded: i64, total: i64| {
            listener.on_progress(path.to_string(), downloaded, total);
        });
    let progress = Some(callback);
    proto_runtime::transfer_policy::default_policy().assign_progress(progress.clone());
    mono_proto_client::registry::visit_policies(|policy| policy.follow_progress(&progress));
}

#[uniffi::export]
pub fn download_chunk_kib() -> i32 {
    proto_runtime::transfer_policy::current().chunk_size() / 1024
}

#[uniffi::export]
pub fn download_concurrency() -> Vec<i32> {
    vec![
        proto_runtime::scheduler::active_media_lanes() as i32,
        mono_proto_client::lanes::pipeline_parts() as i32,
    ]
}

/// Netcode timing spans on/off; off by default.
#[uniffi::export]
pub fn perf_set_enabled(enabled: bool) {
    proto_observability::perf::set_enabled(enabled);
}

/// JSON timing snapshot; `reset` clears the window.
#[uniffi::export]
pub fn perf_snapshot(reset: bool) -> String {
    proto_observability::perf::snapshot_json(reset)
}
#[uniffi::export]
pub fn library_version() -> String {
    format!(
        "monogram-mtproto/{}; mono-proto-impl; layer {}",
        env!("CARGO_PKG_VERSION"),
        mono_proto::LATEST_API_LAYER
    )
}

#[uniffi::export]
pub fn api_layer() -> u32 {
    mono_proto::LATEST_API_LAYER
}

#[uniffi::export]
pub fn set_init_connection_info(info: crate::InitConnectionInfo) {
    crate::api_invoke::set_init_connection_info(info);
}

#[uniffi::export]
pub fn create_client(api_id: i32, api_hash: String, session_path: String) -> u64 {
    crate::api_invoke::initialize();
    mono_proto_client::construct::create_client(api_id, api_hash, session_path)
}

#[uniffi::export]
pub fn create_encrypted_client(
    api_id: i32,
    api_hash: String,
    session_path: String,
    key: Vec<u8>,
) -> Result<u64, MtprotoError> {
    crate::api_invoke::initialize();
    mono_proto_client::construct::create_encrypted_client(api_id, api_hash, session_path, key)
}

#[uniffi::export]
pub fn set_proxy(
    kind: String,
    host: String,
    port: u16,
    username: Option<String>,
    password: Option<String>,
    secret: Vec<u8>,
) -> Result<(), MtprotoError> {
    let kind = match kind.to_ascii_lowercase().as_str() {
        "socks5" => mono_proto_socket::ProxyKind::Socks5,
        "http" => mono_proto_socket::ProxyKind::Http,
        "https" => mono_proto_socket::ProxyKind::Https,
        "mtproto" => mono_proto_socket::ProxyKind::Mtproto,
        _ => return Err(MtprotoError::Message("unsupported proxy type".into())),
    };
    let parsed = mono_proto_socket::ProxyConfig::decode_mtproto_secret(&secret)
        .map_err(|error| MtprotoError::Message(error.to_string()))?;
    let (secret, fake_tls_domain) = match parsed {
        Some((key, domain)) => (Some(key), domain),
        None => (None, None),
    };
    proto_runtime::connection::tcp::set_proxy(Some(proto_socket::ProxyConfig {
        kind,
        host,
        port,
        username,
        password,
        secret,
        fake_tls_domain,
    }))
    .map_err(|e| MtprotoError::Message(e.to_string()))
}

#[uniffi::export]
pub fn ping_proxy(
    kind: String,
    host: String,
    port: u16,
    username: Option<String>,
    password: Option<String>,
    secret: Vec<u8>,
) -> Result<i64, MtprotoError> {
    let kind = match kind.to_ascii_lowercase().as_str() {
        "socks5" => mono_proto_socket::ProxyKind::Socks5,
        "http" => mono_proto_socket::ProxyKind::Http,
        "https" => mono_proto_socket::ProxyKind::Https,
        "mtproto" => mono_proto_socket::ProxyKind::Mtproto,
        _ => return Err(MtprotoError::Message("unsupported proxy type".into())),
    };
    let parsed = mono_proto_socket::ProxyConfig::decode_mtproto_secret(&secret)
        .map_err(|error| MtprotoError::Message(error.to_string()))?;
    let (secret, fake_tls_domain) = match parsed {
        Some((key, domain)) => (Some(key), domain),
        None => (None, None),
    };
    proto_runtime::connection::tcp::probe_proxy(proto_socket::ProxyConfig {
        kind,
        host,
        port,
        username,
        password,
        secret,
        fake_tls_domain,
    })
    .map_err(|error| MtprotoError::Message(error.to_string()))
}

#[uniffi::export]
pub fn clear_proxy() -> Result<(), MtprotoError> {
    proto_runtime::connection::tcp::set_proxy(None)
        .map_err(|e| MtprotoError::Message(e.to_string()))
}

#[uniffi::export]
pub fn set_transport_mode(mode: String) -> Result<(), MtprotoError> {
    let mode = match mode.to_ascii_lowercase().as_str() {
        "padded_intermediate" | "padded-intermediate" | "mtproto" => {
            mono_proto_socket::TransportMode::PaddedIntermediate
        }
        "http" => mono_proto_socket::TransportMode::Http,
        _ => return Err(MtprotoError::Message("unsupported transport mode".into())),
    };
    proto_runtime::connection::tcp::set_transport_mode(mode);
    Ok(())
}
#[uniffi::export]
pub fn connect(handle: u64) -> Result<(), MtprotoError> {
    proto_observability::perf::span("connect").with(|| mono_proto_client::auth::connect(handle))
}

#[uniffi::export]
pub fn is_authorized(handle: u64) -> Result<bool, MtprotoError> {
    mono_proto_client::auth::is_authorized(handle)
}

#[uniffi::export]
pub fn destroy_client(handle: u64) {
    mono_proto_client::registry::destroy_client(handle)
}

#[uniffi::export]
pub fn update_lazy_sync_config(handle: u64, lazy: bool, exceptions: Vec<i64>) {
    mono_proto_client::config::update_lazy_sync_config(handle, lazy, exceptions);
}

#[uniffi::export]
pub fn client_exists(handle: u64) -> bool {
    mono_proto_client::registry::client_exists(handle)
}

#[uniffi::export]
pub fn client_api_id(handle: u64) -> i32 {
    mono_proto_client::access::client_api_id(handle)
}

#[uniffi::export]
pub fn set_client_test_dc(handle: u64, test: bool) -> Result<(), MtprotoError> {
    mono_proto_client::auth::set_client_test_dc(handle, test)
}

#[uniffi::export]
pub fn client_uses_test_dc(handle: u64) -> bool {
    mono_proto_client::access::client_uses_test_dc(handle)
}

#[uniffi::export]
pub fn send_auth_code(handle: u64, phone: String) -> Result<AuthCodeSent, MtprotoError> {
    mono_proto_client::auth::send_auth_code(handle, phone)
}

#[uniffi::export]
pub fn resend_auth_code(
    handle: u64,
    phone: String,
    phone_code_hash: String,
) -> Result<AuthCodeSent, MtprotoError> {
    mono_proto_client::auth::resend_auth_code(handle, phone, phone_code_hash)
}

#[uniffi::export]
pub fn sign_in(
    handle: u64,
    phone: String,
    phone_code_hash: String,
    phone_code: String,
) -> Result<AuthSignedIn, MtprotoError> {
    mono_proto_client::auth::sign_in(handle, phone, phone_code_hash, phone_code)
}

#[uniffi::export]
pub fn check_password(handle: u64, password: String) -> Result<AuthSignedIn, MtprotoError> {
    mono_proto_client::auth::check_password(handle, password)
}

#[uniffi::export]
pub fn logout(handle: u64) -> Result<(), MtprotoError> {
    mono_proto_client::auth::logout(handle)
}

#[uniffi::export]
pub fn get_chats(handle: u64) -> Result<Vec<ChatDto>, MtprotoError> {
    mono_proto_client::dispatch::get_chats(handle)
}

#[uniffi::export]
pub fn get_chats_page(handle: u64) -> Result<DialogsPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_chats_page(handle)
}

#[uniffi::export]
pub fn get_folders(handle: u64) -> Result<Vec<FolderDto>, MtprotoError> {
    mono_proto_client::dispatch::get_folders(handle)
}

#[uniffi::export]
pub fn get_folder_dialogs(handle: u64, ids: Vec<i64>) -> Result<Vec<ChatDto>, MtprotoError> {
    if ids.is_empty() {
        return Ok(Vec::new());
    }
    mono_proto_client::dispatch::get_folder_dialogs(handle, &ids)
}

#[uniffi::export]
pub fn update_folder(handle: u64, folder: FolderDto) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_folder(handle, folder)
}

#[uniffi::export]
pub fn delete_folder(handle: u64, id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::delete_folder(handle, id)
}

#[uniffi::export]
pub fn update_folder_order(handle: u64, order: Vec<i32>) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_folder_order(handle, order)
}

#[uniffi::export]
pub fn export_shared_folder_invite(
    handle: u64,
    filter_id: i32,
    title: String,
    chat_ids: Vec<i64>,
) -> Result<crate::SharedFolderInviteDto, MtprotoError> {
    let response =
        mono_proto_client::shared_folders::export_invite(handle, filter_id, &title, &chat_ids)?;
    let mono_proto::latest::api::ChatlistsExportedChatlistInvite::ChatlistsExportedChatlistInvite(
        exported,
    ) = response;
    Ok(shared_folder_invite_dto(&exported.invite))
}

#[uniffi::export]
pub fn edit_shared_folder_invite(
    handle: u64,
    filter_id: i32,
    slug: String,
    title: Option<String>,
    chat_ids: Option<Vec<i64>>,
) -> Result<crate::SharedFolderInviteDto, MtprotoError> {
    let invite =
        mono_proto_client::shared_folders::edit_invite(handle, filter_id, &slug, title, chat_ids)?;
    Ok(shared_folder_invite_dto(&invite))
}

#[uniffi::export]
pub fn delete_shared_folder_invite(
    handle: u64,
    filter_id: i32,
    slug: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::shared_folders::delete_invite(handle, filter_id, &slug)
}

#[uniffi::export]
pub fn get_shared_folder_invites(
    handle: u64,
    filter_id: i32,
) -> Result<crate::SharedFolderInvitesDto, MtprotoError> {
    let response = mono_proto_client::shared_folders::get_invites(handle, filter_id)?;
    let mono_proto::latest::api::ChatlistsExportedInvites::ChatlistsExportedInvites(result) =
        response;
    let names = shared_folder_peer_names(&result.users, &result.chats);
    let invites = mono_proto_types::peers::vector_boxed_items(&result.invites)
        .map(shared_folder_invite_dto)
        .collect::<Vec<_>>();
    let mut seen = std::collections::HashSet::new();
    let chats = invites
        .iter()
        .flat_map(|invite| invite.chat_ids.iter().copied())
        .filter(|id| seen.insert(*id))
        .map(|id| shared_folder_chat_dto(id, &names, false))
        .collect();
    Ok(crate::SharedFolderInvitesDto { invites, chats })
}

#[uniffi::export]
pub fn check_shared_folder_invite(
    handle: u64,
    slug: String,
) -> Result<crate::SharedFolderPreviewDto, MtprotoError> {
    use mono_proto::latest::api::ChatlistsChatlistInvite;
    let response = mono_proto_client::shared_folders::check_invite(handle, &slug)?;
    match response {
        ChatlistsChatlistInvite::ChatlistsChatlistInvite(result) => {
            let names = shared_folder_peer_names(&result.users, &result.chats);
            let chats = mono_proto_types::peers::vector_boxed_items(&result.peers)
                .map(|peer| {
                    shared_folder_chat_dto(
                        mono_proto_types::peers::peer_chat_id(peer),
                        &names,
                        false,
                    )
                })
                .collect();
            let mono_proto::latest::api::TextWithEntities::TextWithEntities(title) = *result.title;
            Ok(crate::SharedFolderPreviewDto {
                already_joined: false,
                filter_id: 0,
                title: title.text,
                emoticon: result.emoticon.unwrap_or_default(),
                chats,
            })
        }
        ChatlistsChatlistInvite::ChatlistsChatlistInviteAlready(result) => {
            let names = shared_folder_peer_names(&result.users, &result.chats);
            let missing = mono_proto_types::peers::vector_boxed_items(&result.missing_peers)
                .map(|peer| {
                    shared_folder_chat_dto(
                        mono_proto_types::peers::peer_chat_id(peer),
                        &names,
                        false,
                    )
                });
            let already = mono_proto_types::peers::vector_boxed_items(&result.already_peers)
                .map(|peer| {
                    shared_folder_chat_dto(
                        mono_proto_types::peers::peer_chat_id(peer),
                        &names,
                        true,
                    )
                });
            Ok(crate::SharedFolderPreviewDto {
                already_joined: true,
                filter_id: result.filter_id,
                title: String::new(),
                emoticon: String::new(),
                chats: missing.chain(already).collect(),
            })
        }
    }
}

#[uniffi::export]
pub fn join_shared_folder_invite(
    handle: u64,
    slug: String,
    chat_ids: Vec<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::shared_folders::join_invite(handle, &slug, &chat_ids).map(|_| ())
}

#[uniffi::export]
pub fn get_shared_folder_updates(
    handle: u64,
    filter_id: i32,
) -> Result<crate::SharedFolderUpdatesDto, MtprotoError> {
    let response = mono_proto_client::shared_folders::get_updates(handle, filter_id)?;
    let mono_proto::latest::api::ChatlistsChatlistUpdates::ChatlistsChatlistUpdates(result) =
        response;
    let names = shared_folder_peer_names(&result.users, &result.chats);
    let chats = mono_proto_types::peers::vector_boxed_items(&result.missing_peers)
        .map(|peer| {
            shared_folder_chat_dto(mono_proto_types::peers::peer_chat_id(peer), &names, false)
        })
        .collect();
    Ok(crate::SharedFolderUpdatesDto { chats })
}

#[uniffi::export]
pub fn join_shared_folder_updates(
    handle: u64,
    filter_id: i32,
    chat_ids: Vec<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::shared_folders::join_updates(handle, filter_id, &chat_ids).map(|_| ())
}

#[uniffi::export]
pub fn hide_shared_folder_updates(handle: u64, filter_id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::shared_folders::hide_updates(handle, filter_id)
}

#[uniffi::export]
pub fn get_shared_folder_leave_suggestions(
    handle: u64,
    filter_id: i32,
) -> Result<Vec<crate::SharedFolderChatDto>, MtprotoError> {
    let peers = mono_proto_client::shared_folders::leave_suggestions(handle, filter_id)?;
    Ok(mono_proto_types::peers::vector_boxed_items(&peers)
        .map(|peer| crate::SharedFolderChatDto {
            chat_id: mono_proto_types::peers::peer_chat_id(peer),
            title: String::new(),
            kind: shared_folder_peer_kind(peer).to_owned(),
            already_joined: false,
        })
        .collect())
}

#[uniffi::export]
pub fn leave_shared_folder(
    handle: u64,
    filter_id: i32,
    chat_ids: Vec<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::shared_folders::leave(handle, filter_id, &chat_ids).map(|_| ())
}

/// Invite ownership for one folder, from `dialogFilterChatlist.has_my_invites`:
/// only the account that created the invite links may list, edit, or delete
/// them; a joined shared folder instead offers updates and leaving.
#[uniffi::export]
pub fn get_shared_folder_rights(
    handle: u64,
    filter_id: i32,
) -> Result<crate::SharedFolderRightsDto, MtprotoError> {
    use mono_proto::latest::api::{DialogFilter, MessagesDialogFilters};
    let response = mono_proto_client::shared_folders::get_filters(handle)?;
    let MessagesDialogFilters::MessagesDialogFilters(result) = response;
    for filter in mono_proto_types::peers::vector_boxed_items(&result.filters) {
        match filter {
            DialogFilter::DialogFilterChatlist(chatlist) if chatlist.id == filter_id => {
                return Ok(crate::SharedFolderRightsDto {
                    shared: true,
                    has_my_invites: chatlist.has_my_invites.is_some(),
                });
            }
            DialogFilter::DialogFilter(regular) if regular.id == filter_id => {
                return Ok(crate::SharedFolderRightsDto {
                    shared: false,
                    has_my_invites: false,
                });
            }
            _ => {}
        }
    }
    Err(MtprotoError::Message("folder not found".into()))
}

fn shared_folder_invite_dto(
    invite: &mono_proto::latest::api::ExportedChatlistInvite,
) -> crate::SharedFolderInviteDto {
    let mono_proto::latest::api::ExportedChatlistInvite::ExportedChatlistInvite(invite) = invite;
    crate::SharedFolderInviteDto {
        title: invite.title.clone(),
        slug: invite.url.rsplit('/').next().unwrap_or_default().to_owned(),
        url: invite.url.clone(),
        chat_ids: mono_proto_types::peers::vector_boxed_items(&invite.peers)
            .map(mono_proto_types::peers::peer_chat_id)
            .collect(),
    }
}

fn shared_folder_peer_kind(peer: &mono_proto::latest::api::Peer) -> &'static str {
    use mono_proto::latest::api::Peer;
    match peer {
        Peer::PeerUser(_) => "user",
        Peer::PeerChat(_) => "group",
        Peer::PeerChannel(_) => "channel",
    }
}

fn shared_folder_chat_dto(
    chat_id: i64,
    names: &std::collections::HashMap<i64, (String, String)>,
    already_joined: bool,
) -> crate::SharedFolderChatDto {
    let (title, kind) = names
        .get(&chat_id)
        .cloned()
        .unwrap_or_else(|| (String::new(), "user".to_owned()));
    crate::SharedFolderChatDto {
        chat_id,
        title,
        kind,
        already_joined,
    }
}

/// Peer id -> (title, kind) for the users/chats a chatlist response carries.
fn shared_folder_peer_names(
    users: &mono_proto::latest::api::Vector<Box<mono_proto::latest::api::User>>,
    chats: &mono_proto::latest::api::Vector<Box<mono_proto::latest::api::Chat>>,
) -> std::collections::HashMap<i64, (String, String)> {
    use mono_proto::latest::api::{Chat, User};
    const CHANNEL_OFFSET: i64 = 1_000_000_000_000;
    let mut names = std::collections::HashMap::new();
    for user in mono_proto_types::peers::vector_boxed_items(users) {
        if let User::User(user) = user {
            let title = [user.first_name.as_deref(), user.last_name.as_deref()]
                .into_iter()
                .flatten()
                .filter(|part| !part.is_empty())
                .collect::<Vec<_>>()
                .join(" ");
            let title = if title.is_empty() {
                user.username.clone().unwrap_or_default()
            } else {
                title
            };
            let kind = if user.bot.is_some() { "bot" } else { "user" };
            names.insert(user.id, (title, kind.to_owned()));
        }
    }
    for chat in mono_proto_types::peers::vector_boxed_items(chats) {
        let entry = match chat {
            Chat::Chat(chat) => Some((-chat.id, chat.title.clone(), "group")),
            Chat::ChatForbidden(chat) => Some((-chat.id, chat.title.clone(), "group")),
            Chat::Channel(channel) => Some((
                -(CHANNEL_OFFSET + channel.id),
                channel.title.clone(),
                if channel.megagroup.is_some() {
                    "group"
                } else {
                    "channel"
                },
            )),
            Chat::ChannelForbidden(channel) => Some((
                -(CHANNEL_OFFSET + channel.id),
                channel.title.clone(),
                if channel.megagroup.is_some() {
                    "group"
                } else {
                    "channel"
                },
            )),
            _ => None,
        };
        if let Some((id, title, kind)) = entry {
            names.insert(id, (title, kind.to_owned()));
        }
    }
    names
}

#[uniffi::export]
pub fn archive_chat(handle: u64, chat_id: i64, archived: bool) -> Result<(), MtprotoError> {
    mono_proto_client::management::archive_chat(handle, chat_id, archived)
}

#[uniffi::export]
pub fn pin_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    pinned: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::management::pin_message(handle, chat_id, message_id, pinned, false, false)
}

/// Whether the account may pin messages in this chat. Private chats allow
/// both parties; groups and channels require the creator or the
/// `pin_messages` admin right, read from the full-chat object because no
/// narrower rights model reaches the UI.
#[uniffi::export]
pub fn can_pin_messages(handle: u64, chat_id: i64) -> Result<bool, MtprotoError> {
    use mono_proto::latest::api::{
        ChannelsGetFullChannelRequest, Chat, ChatAdminRights, InputChannel,
        InputChannelConstructor, MessagesChatFull, MessagesGetFullChatRequest,
    };
    use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items};

    fn pin_right(rights: Option<&ChatAdminRights>) -> bool {
        matches!(
            rights,
            Some(ChatAdminRights::ChatAdminRights(rights)) if rights.pin_messages.is_some()
        )
    }

    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::access::ensure_ready(state)?;
        let peer = require_usable_peer(&state.peers, chat_id)?.clone();
        if peer.kind == PeerKind::User {
            return Ok(true);
        }
        mono_proto_client::session::call_with_migrate(state, |state| {
            let response: MessagesChatFull = match peer.kind {
                PeerKind::Chat => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesGetFullChatRequest { chat_id: peer.id },
                )?,
                PeerKind::Channel => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    ChannelsGetFullChannelRequest {
                        channel: Box::new(InputChannel::InputChannel(
                            InputChannelConstructor {
                                channel_id: peer.id,
                                access_hash: peer.access_hash,
                            },
                        )),
                    },
                )?,
                PeerKind::User => return Ok(true),
            };
            let MessagesChatFull::MessagesChatFull(full) = response;
            Ok(vector_boxed_items(&full.chats).any(|chat| match chat {
                Chat::Chat(chat) => {
                    chat.id == peer.id
                        && (chat.creator.is_some() || pin_right(chat.admin_rights.as_deref()))
                }
                Chat::Channel(channel) => {
                    channel.id == peer.id
                        && (channel.creator.is_some()
                            || pin_right(channel.admin_rights.as_deref()))
                }
                _ => false,
            }))
        })
    })
}

/// Whether the account may manage invite links and join requests in this
/// group or channel: the creator or an admin with the `invite_users` right,
/// read from the full-chat object like `can_pin_messages`.
#[uniffi::export]
pub fn can_manage_invites(handle: u64, chat_id: i64) -> Result<bool, MtprotoError> {
    use mono_proto::latest::api::{
        ChannelsGetFullChannelRequest, Chat, ChatAdminRights, InputChannel,
        InputChannelConstructor, MessagesChatFull, MessagesGetFullChatRequest,
    };
    use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items};

    fn invite_right(rights: Option<&ChatAdminRights>) -> bool {
        matches!(
            rights,
            Some(ChatAdminRights::ChatAdminRights(rights)) if rights.invite_users.is_some()
        )
    }

    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::access::ensure_ready(state)?;
        let peer = require_usable_peer(&state.peers, chat_id)?.clone();
        if peer.kind == PeerKind::User {
            return Ok(false);
        }
        mono_proto_client::session::call_with_migrate(state, |state| {
            let response: MessagesChatFull = match peer.kind {
                PeerKind::Chat => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesGetFullChatRequest { chat_id: peer.id },
                )?,
                PeerKind::Channel => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    ChannelsGetFullChannelRequest {
                        channel: Box::new(InputChannel::InputChannel(
                            InputChannelConstructor {
                                channel_id: peer.id,
                                access_hash: peer.access_hash,
                            },
                        )),
                    },
                )?,
                PeerKind::User => return Ok(false),
            };
            let MessagesChatFull::MessagesChatFull(full) = response;
            Ok(vector_boxed_items(&full.chats).any(|chat| match chat {
                Chat::Chat(chat) => {
                    chat.id == peer.id
                        && (chat.creator.is_some() || invite_right(chat.admin_rights.as_deref()))
                }
                Chat::Channel(channel) => {
                    channel.id == peer.id
                        && (channel.creator.is_some()
                            || invite_right(channel.admin_rights.as_deref()))
                }
                _ => false,
            }))
        })
    })
}

#[uniffi::export]
pub fn export_chat_invite(
    handle: u64,
    chat_id: i64,
    title: Option<String>,
    expire_date: Option<i32>,
    usage_limit: Option<i32>,
    request_needed: bool,
) -> Result<ChatInviteLinkDto, MtprotoError> {
    let invite = mono_proto_client::chat_invites::export_invite(
        handle,
        chat_id,
        mono_proto_client::chat_invites::InviteOptions {
            expire_date,
            usage_limit,
            title,
            request_needed,
            revoke_permanent: false,
        },
    )?;
    Ok(invite_link_dto(&invite))
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn edit_chat_invite(
    handle: u64,
    chat_id: i64,
    link: String,
    title: Option<String>,
    expire_date: Option<i32>,
    usage_limit: Option<i32>,
    request_needed: Option<bool>,
    revoked: bool,
) -> Result<ChatInviteLinkDto, MtprotoError> {
    use mono_proto::latest::api::MessagesExportedChatInvite;
    let result = mono_proto_client::chat_invites::edit_invite(
        handle,
        chat_id,
        &link,
        mono_proto_client::chat_invites::InviteChanges {
            expire_date,
            usage_limit,
            title,
            request_needed,
            revoked,
        },
    )?;
    Ok(match result {
        MessagesExportedChatInvite::MessagesExportedChatInvite(result) => {
            invite_link_dto(&result.invite)
        }
        MessagesExportedChatInvite::MessagesExportedChatInviteReplaced(result) => {
            invite_link_dto(&result.new_invite)
        }
    })
}

#[uniffi::export]
pub fn get_chat_invites(
    handle: u64,
    chat_id: i64,
    revoked: bool,
    offset_date: Option<i32>,
    offset_link: Option<String>,
    limit: i32,
) -> Result<ChatInvitesPageDto, MtprotoError> {
    use mono_proto::latest::api::MessagesExportedChatInvites;
    use mono_proto_types::peers::vector_boxed_items;
    let cursor = match (offset_date, offset_link) {
        (Some(date), Some(link)) => {
            Some(mono_proto_client::chat_invites::InviteCursor { date, link })
        }
        _ => None,
    };
    let result =
        mono_proto_client::chat_invites::get_invites(handle, chat_id, None, cursor, revoked, limit)?;
    let MessagesExportedChatInvites::MessagesExportedChatInvites(result) = result;
    Ok(ChatInvitesPageDto {
        count: result.count,
        invites: vector_boxed_items(&result.invites)
            .map(invite_link_dto)
            .collect(),
    })
}

#[uniffi::export]
pub fn delete_chat_invite(handle: u64, chat_id: i64, link: String) -> Result<(), MtprotoError> {
    mono_proto_client::chat_invites::delete_invite(handle, chat_id, &link)
}

#[uniffi::export]
pub fn check_chat_invite(handle: u64, hash: String) -> Result<InvitePreviewDto, MtprotoError> {
    use mono_proto::latest::api::ChatInvite;
    let invite = mono_proto_client::chat_invites::check_invite(handle, &hash)?;
    Ok(match invite {
        ChatInvite::ChatInvite(invite) => InvitePreviewDto {
            title: invite.title,
            about: invite.about,
            participants_count: invite.participants_count,
            is_channel: invite.channel.is_some(),
            is_broadcast: invite.broadcast.is_some(),
            is_megagroup: invite.megagroup.is_some(),
            request_needed: invite.request_needed.is_some(),
            verified: invite.verified.is_some(),
            scam: invite.scam.is_some(),
            fake: invite.fake.is_some(),
            already_joined: false,
            chat_id: 0,
            expires: None,
        },
        ChatInvite::ChatInviteAlready(invite) => {
            let (title, chat_id, participants_count, is_broadcast, is_megagroup) =
                invite_chat_parts(&invite.chat);
            InvitePreviewDto {
                title,
                about: None,
                participants_count,
                is_channel: is_broadcast || is_megagroup,
                is_broadcast,
                is_megagroup,
                request_needed: false,
                verified: false,
                scam: false,
                fake: false,
                already_joined: true,
                chat_id,
                expires: None,
            }
        }
        ChatInvite::ChatInvitePeek(invite) => {
            let (title, chat_id, participants_count, is_broadcast, is_megagroup) =
                invite_chat_parts(&invite.chat);
            InvitePreviewDto {
                title,
                about: None,
                participants_count,
                is_channel: is_broadcast || is_megagroup,
                is_broadcast,
                is_megagroup,
                request_needed: false,
                verified: false,
                scam: false,
                fake: false,
                already_joined: false,
                chat_id,
                expires: Some(invite.expires),
            }
        }
    })
}

/// Joins through an invite hash; returns the encoded peer id of the joined
/// chat when the updates name it, else 0.
#[uniffi::export]
pub fn join_chat_invite(handle: u64, hash: String) -> Result<i64, MtprotoError> {
    use mono_proto::latest::api::Updates;
    use mono_proto_types::peers::vector_boxed_items;
    let updates = mono_proto_client::chat_invites::join_invite(handle, &hash)?;
    let chats = match &updates {
        Updates::Updates(updates) => Some(&updates.chats),
        Updates::UpdatesCombined(updates) => Some(&updates.chats),
        _ => None,
    };
    Ok(chats
        .and_then(|chats| {
            vector_boxed_items(chats)
                .map(|chat| invite_chat_parts(chat).1)
                .find(|chat_id| *chat_id != 0)
        })
        .unwrap_or(0))
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn get_chat_invite_importers(
    handle: u64,
    chat_id: i64,
    link: Option<String>,
    requested: bool,
    offset_date: Option<i32>,
    offset_user_id: Option<i64>,
    limit: i32,
) -> Result<ChatInviteImportersPageDto, MtprotoError> {
    use mono_proto::latest::api::{ChatInviteImporter, MessagesChatInviteImporters, User};
    use mono_proto_types::peers::vector_boxed_items;
    let cursor = match (offset_date, offset_user_id) {
        (Some(date), Some(user_id)) => {
            Some(mono_proto_client::chat_invites::ImporterCursor { date, user_id })
        }
        _ => None,
    };
    let result = mono_proto_client::chat_invites::get_importers(
        handle, chat_id, link, requested, cursor, limit,
    )?;
    let MessagesChatInviteImporters::MessagesChatInviteImporters(result) = result;
    let users: std::collections::HashMap<i64, (String, Option<String>)> =
        vector_boxed_items(&result.users)
            .filter_map(|user| match user {
                User::User(user) => {
                    let name = [user.first_name.as_deref(), user.last_name.as_deref()]
                        .into_iter()
                        .flatten()
                        .collect::<Vec<_>>()
                        .join(" ");
                    Some((user.id, (name, user.username.clone())))
                }
                User::UserEmpty(_) => None,
            })
            .collect();
    Ok(ChatInviteImportersPageDto {
        count: result.count,
        importers: vector_boxed_items(&result.importers)
            .map(|importer| {
                let ChatInviteImporter::ChatInviteImporter(importer) = importer;
                let (name, username) = users
                    .get(&importer.user_id)
                    .cloned()
                    .unwrap_or_default();
                crate::ChatInviteImporterDto {
                    user_id: importer.user_id,
                    name,
                    username,
                    date: importer.date,
                    about: importer.about.clone(),
                    requested: importer.requested.is_some(),
                    approved_by: importer.approved_by,
                }
            })
            .collect(),
    })
}

#[uniffi::export]
pub fn resolve_chat_join_request(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    approved: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::chat_invites::resolve_join_request(handle, chat_id, user_id, approved)
        .map(|_| ())
}

#[uniffi::export]
pub fn resolve_all_chat_join_requests(
    handle: u64,
    chat_id: i64,
    link: Option<String>,
    approved: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::chat_invites::resolve_all_join_requests(handle, chat_id, link, approved)
        .map(|_| ())
}

fn invite_link_dto(
    invite: &mono_proto::latest::api::ExportedChatInvite,
) -> ChatInviteLinkDto {
    use mono_proto::latest::api::ExportedChatInvite;
    match invite {
        ExportedChatInvite::ChatInviteExported(invite) => ChatInviteLinkDto {
            link: invite.link.clone(),
            title: invite.title.clone(),
            admin_id: invite.admin_id,
            date: invite.date,
            expire_date: invite.expire_date,
            usage_limit: invite.usage_limit,
            usage: invite.usage,
            requested: invite.requested,
            revoked: invite.revoked.is_some(),
            permanent: invite.permanent.is_some(),
            request_needed: invite.request_needed.is_some(),
            public_join_requests: false,
        },
        ExportedChatInvite::ChatInvitePublicJoinRequests(_) => ChatInviteLinkDto {
            link: String::new(),
            title: None,
            admin_id: 0,
            date: 0,
            expire_date: None,
            usage_limit: None,
            usage: None,
            requested: None,
            revoked: false,
            permanent: false,
            request_needed: true,
            public_join_requests: true,
        },
    }
}

/// Title, encoded peer id, participant count, broadcast, megagroup.
fn invite_chat_parts(chat: &mono_proto::latest::api::Chat) -> (String, i64, i32, bool, bool) {
    use mono_proto::latest::api::Chat;
    use mono_proto_types::peers::{chat_id_for_channel, chat_id_for_chat};
    match chat {
        Chat::Chat(chat) => (
            chat.title.clone(),
            chat_id_for_chat(chat.id),
            chat.participants_count,
            false,
            false,
        ),
        Chat::Channel(channel) => (
            channel.title.clone(),
            chat_id_for_channel(channel.id),
            channel.participants_count.unwrap_or(0),
            channel.broadcast.is_some(),
            channel.megagroup.is_some(),
        ),
        Chat::ChatForbidden(chat) => (chat.title.clone(), chat_id_for_chat(chat.id), 0, false, false),
        Chat::ChannelForbidden(channel) => (
            channel.title.clone(),
            chat_id_for_channel(channel.id),
            0,
            channel.broadcast.is_some(),
            channel.megagroup.is_some(),
        ),
        _ => (String::new(), 0, 0, false, false),
    }
}

fn archive_settings_dto(
    settings: &mono_proto::latest::api::GlobalPrivacySettingsConstructor,
) -> crate::ArchiveSettingsDto {
    crate::ArchiveSettingsDto {
        keep_archived_unmuted: settings.keep_archived_unmuted.is_some(),
        keep_archived_folders: settings.keep_archived_folders.is_some(),
        archive_and_mute_new_noncontact_peers: settings
            .archive_and_mute_new_noncontact_peers
            .is_some(),
    }
}

fn fetch_global_privacy_settings(
    state: &mut mono_proto_client::state::ClientState,
) -> Result<mono_proto::latest::api::GlobalPrivacySettingsConstructor, MtprotoError> {
    use mono_proto::latest::api::{
        AccountGetGlobalPrivacySettingsRequest, GlobalPrivacySettings,
    };
    let response: GlobalPrivacySettings = mono_proto_runtime::api_invoke::invoke_api(
        &mut state.snapshot,
        state.api_id,
        AccountGetGlobalPrivacySettingsRequest {},
    )?;
    match response {
        GlobalPrivacySettings::GlobalPrivacySettings(settings) => Ok(settings),
    }
}

#[uniffi::export]
pub fn get_archive_settings(handle: u64) -> Result<crate::ArchiveSettingsDto, MtprotoError> {
    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::session::call_with_migrate(state, |state| {
            mono_proto_client::access::ensure_ready(state)?;
            let settings = fetch_global_privacy_settings(state)?;
            Ok(archive_settings_dto(&settings))
        })
    })
}

#[uniffi::export]
pub fn set_archive_settings(
    handle: u64,
    settings: crate::ArchiveSettingsDto,
) -> Result<crate::ArchiveSettingsDto, MtprotoError> {
    use mono_proto::latest::api::{
        AccountSetGlobalPrivacySettingsRequest, GlobalPrivacySettings, True, TrueConstructor,
    };
    fn flag(enabled: bool) -> Option<Box<True>> {
        enabled.then(|| Box::new(True::True(TrueConstructor {})))
    }
    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::session::call_with_migrate(state, |state| {
            mono_proto_client::access::ensure_ready(state)?;
            // setGlobalPrivacySettings replaces the whole object, so read first
            // and keep every field outside the archive trio untouched.
            let mut current = fetch_global_privacy_settings(state)?;
            current.archive_and_mute_new_noncontact_peers =
                flag(settings.archive_and_mute_new_noncontact_peers);
            current.keep_archived_unmuted = flag(settings.keep_archived_unmuted);
            current.keep_archived_folders = flag(settings.keep_archived_folders);
            current.flags = (current.flags & !0b111)
                | u32::from(settings.archive_and_mute_new_noncontact_peers)
                | (u32::from(settings.keep_archived_unmuted) << 1)
                | (u32::from(settings.keep_archived_folders) << 2);
            let response: GlobalPrivacySettings =
                mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    AccountSetGlobalPrivacySettingsRequest {
                        settings: Box::new(GlobalPrivacySettings::GlobalPrivacySettings(current)),
                    },
                )?;
            match response {
                GlobalPrivacySettings::GlobalPrivacySettings(saved) => {
                    Ok(archive_settings_dto(&saved))
                }
            }
        })
    })
}

#[uniffi::export]
pub fn get_history(handle: u64, chat_id: i64, limit: i32) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::get_history(handle, chat_id, limit, 0, 0, 0)
}

#[uniffi::export]
pub fn get_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<Option<MessageDto>, MtprotoError> {
    mono_proto_client::extras::get_message(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn get_history_page(
    handle: u64,
    chat_id: i64,
    limit: i32,
    offset_id: i32,
    offset_date: i32,
    add_offset: i32,
) -> Result<crate::HistoryPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_history_page(
        handle,
        chat_id,
        limit,
        offset_id,
        offset_date,
        add_offset,
    )
    .map(Into::into)
}

#[uniffi::export]
pub fn get_replies(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
    limit: i32,
    offset_id: i32,
    add_offset: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::get_replies(handle, chat_id, msg_id, limit, offset_id, add_offset)
}

#[uniffi::export]
pub fn get_newer_history_page(
    handle: u64,
    chat_id: i64,
    limit: i32,
    offset_id: i32,
) -> Result<crate::HistoryPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_newer_history_page(handle, chat_id, limit, offset_id)
        .map(Into::into)
}

#[uniffi::export]
pub fn get_newer_replies_page(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
    limit: i32,
    offset_id: i32,
) -> Result<crate::HistoryPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_newer_replies_page(handle, chat_id, msg_id, limit, offset_id)
        .map(Into::into)
}

#[uniffi::export]
pub fn get_forum_topics(
    handle: u64,
    chat_id: i64,
    offset_date: i32,
    offset_id: i32,
    offset_topic: i32,
    limit: i32,
) -> Result<ForumTopicsPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_forum_topics(
        handle,
        chat_id,
        offset_date,
        offset_id,
        offset_topic,
        limit,
    )
    .map(Into::into)
}

#[uniffi::export]
pub fn get_forum_topics_by_id(
    handle: u64,
    chat_id: i64,
    topic_ids: Vec<i32>,
) -> Result<ForumTopicsPageDto, MtprotoError> {
    mono_proto_client::dispatch::get_forum_topics_by_id(handle, chat_id, topic_ids).map(Into::into)
}

#[uniffi::export]
pub fn edit_forum_topic_hidden(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    hidden: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::edit_forum_topic_hidden(handle, chat_id, topic_id, hidden)
}

/// Creates a forum topic. The caller keeps `random_id` stable across retries
/// of the same creation so the server can deduplicate it.
/// https://core.telegram.org/method/messages.createForumTopic
#[uniffi::export]
pub fn create_forum_topic(
    handle: u64,
    chat_id: i64,
    title: String,
    random_id: i64,
    icon_color: Option<i32>,
    icon_emoji_id: Option<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::forum_management::create_topic(
        handle,
        chat_id,
        &title,
        random_id,
        icon_color,
        icon_emoji_id,
    )
    .map(|_| ())
}

/// Edits a forum topic title and/or icon. `icon_emoji_id` of 0 removes the
/// custom emoji icon; an absent field is left unchanged.
/// https://core.telegram.org/method/messages.editForumTopic
#[uniffi::export]
pub fn edit_forum_topic(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    title: Option<String>,
    icon_emoji_id: Option<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::forum_management::edit_topic(
        handle,
        chat_id,
        topic_id,
        mono_proto_client::forum_management::TopicChanges {
            title,
            icon_emoji_id,
            closed: None,
            hidden: None,
        },
    )
    .map(|_| ())
}

/// Pins or unpins a forum topic.
/// https://core.telegram.org/method/messages.updatePinnedForumTopic
#[uniffi::export]
pub fn pin_forum_topic(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    pinned: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::forum_management::pin_topic(handle, chat_id, topic_id, pinned).map(|_| ())
}

/// Reorders the pinned forum topics. Without `force` the server rejects the
/// change when the pinned set changed since it was read.
/// https://core.telegram.org/method/messages.reorderPinnedForumTopics
#[uniffi::export]
pub fn reorder_pinned_forum_topics(
    handle: u64,
    chat_id: i64,
    order: Vec<i32>,
    force: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::forum_management::reorder_pinned_topics(handle, chat_id, &order, force)
        .map(|_| ())
}

/// Deletes a forum topic and its history, repeating while the server reports
/// more history to delete. The General topic cannot be deleted.
/// https://core.telegram.org/method/messages.deleteTopicHistory
#[uniffi::export]
pub fn delete_forum_topic(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
) -> Result<(), MtprotoError> {
    for _ in 0..10_000 {
        let deletion =
            mono_proto_client::forum_management::delete_topic(handle, chat_id, topic_id)?;
        if !deletion.more {
            return Ok(());
        }
    }
    Err(MtprotoError::Message(
        "topic deletion did not finish".into(),
    ))
}

/// Reads this account's notification settings for one forum topic.
/// https://core.telegram.org/method/account.getNotifySettings
#[uniffi::export]
pub fn get_forum_topic_notifications(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
) -> Result<NotifySettingsDto, MtprotoError> {
    use mono_proto::latest::api::{Bool, NotificationSound, PeerNotifySettings};

    fn flag(value: &Option<Box<Bool>>) -> bool {
        matches!(value, Some(flag) if matches!(flag.as_ref(), Bool::BoolTrue(_)))
    }

    let settings =
        mono_proto_client::forum_management::get_topic_notifications(handle, chat_id, topic_id)?;
    let PeerNotifySettings::PeerNotifySettings(body) = settings;
    let sound = match body.android_sound.as_deref().or(body.other_sound.as_deref()) {
        Some(NotificationSound::NotificationSoundNone(_)) => "none",
        Some(NotificationSound::NotificationSoundDefault(_)) | None => "default",
        Some(_) => "custom",
    };
    Ok(NotifySettingsDto {
        show_previews: body
            .show_previews
            .as_ref()
            .map(|value| matches!(value.as_ref(), Bool::BoolTrue(_))),
        silent: flag(&body.silent),
        mute_until: body.mute_until.unwrap_or(0),
        stories_muted: flag(&body.stories_muted),
        stories_hide_sender: flag(&body.stories_hide_sender),
        sound: sound.into(),
    })
}

/// Writes this account's notification settings for one forum topic. Only
/// present fields are flagged, so absent fields keep inheriting; a `sound`
/// of "keep" leaves the current sound untouched.
/// https://core.telegram.org/method/account.updateNotifySettings
#[uniffi::export]
pub fn set_forum_topic_notifications(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    show_previews: Option<bool>,
    silent: Option<bool>,
    mute_until: Option<i32>,
    stories_muted: Option<bool>,
    stories_hide_sender: Option<bool>,
    sound: String,
) -> Result<(), MtprotoError> {
    use mono_proto::latest::api::{
        Bool, BoolFalseConstructor, BoolTrueConstructor, InputPeerNotifySettings,
        InputPeerNotifySettingsConstructor, NotificationSound, NotificationSoundDefaultConstructor,
        NotificationSoundNoneConstructor,
    };

    fn tl_bool(value: bool) -> Box<Bool> {
        if value {
            Box::new(Bool::BoolTrue(BoolTrueConstructor {}))
        } else {
            Box::new(Bool::BoolFalse(BoolFalseConstructor {}))
        }
    }

    let sound_value = match sound.as_str() {
        "" | "keep" => None,
        "none" => Some(Box::new(NotificationSound::NotificationSoundNone(
            NotificationSoundNoneConstructor {},
        ))),
        _ => Some(Box::new(NotificationSound::NotificationSoundDefault(
            NotificationSoundDefaultConstructor {},
        ))),
    };
    let mut flags = 0;
    if show_previews.is_some() {
        flags |= InputPeerNotifySettingsConstructor::SHOW_PREVIEWS_FLAG;
    }
    if silent.is_some() {
        flags |= InputPeerNotifySettingsConstructor::SILENT_FLAG;
    }
    if mute_until.is_some() {
        flags |= InputPeerNotifySettingsConstructor::MUTE_UNTIL_FLAG;
    }
    if stories_muted.is_some() {
        flags |= InputPeerNotifySettingsConstructor::STORIES_MUTED_FLAG;
    }
    if stories_hide_sender.is_some() {
        flags |= InputPeerNotifySettingsConstructor::STORIES_HIDE_SENDER_FLAG;
    }
    if sound_value.is_some() {
        flags |= InputPeerNotifySettingsConstructor::SOUND_FLAG;
    }
    mono_proto_client::forum_management::set_topic_notifications(
        handle,
        chat_id,
        topic_id,
        InputPeerNotifySettings::InputPeerNotifySettings(InputPeerNotifySettingsConstructor {
            flags,
            show_previews: show_previews.map(tl_bool),
            silent: silent.map(tl_bool),
            mute_until,
            sound: sound_value,
            stories_muted: stories_muted.map(tl_bool),
            stories_hide_sender: stories_hide_sender.map(tl_bool),
            stories_sound: None,
        }),
    )
}

/// Mutes or unmutes one forum topic for this account until `mute_until`
/// (epoch seconds; 0 unmutes, `i32::MAX` mutes forever).
#[uniffi::export]
pub fn set_forum_topic_mute(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    mute_until: i32,
) -> Result<(), MtprotoError> {
    mono_proto_client::forum_management::set_topic_mute(
        handle,
        chat_id,
        topic_id,
        mute_until,
        || true,
    )
}

#[uniffi::export]
pub fn load_more_chats(
    handle: u64,
    offset_date: i32,
    offset_id: i32,
    offset_peer_id: i64,
    folder_id: i32,
) -> Result<Vec<ChatDto>, MtprotoError> {
    mono_proto_client::dispatch::load_more_chats(
        handle,
        offset_date,
        offset_id,
        offset_peer_id,
        folder_id,
    )
}

#[uniffi::export]
pub fn load_more_chats_page(
    handle: u64,
    offset_date: i32,
    offset_id: i32,
    offset_peer_id: i64,
    folder_id: i32,
) -> Result<DialogsPageDto, MtprotoError> {
    mono_proto_client::dispatch::load_more_chats_page(
        handle,
        offset_date,
        offset_id,
        offset_peer_id,
        folder_id,
    )
}

#[uniffi::export]
pub fn search_messages(
    handle: u64,
    chat_id: i64,
    query: String,
    limit: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::search_messages(handle, chat_id, query, limit)
}

#[uniffi::export]
pub fn search_messages_filtered(
    handle: u64,
    chat_id: i64,
    query: String,
    filter: String,
    offset_id: i32,
    add_offset: i32,
    limit: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::search_messages_filtered(
        handle, chat_id, query, filter, offset_id, add_offset, limit,
    )
}

#[uniffi::export]
pub fn search_messages_page(
    handle: u64,
    chat_id: i64,
    query: String,
    filter: String,
    offset_id: i32,
    add_offset: i32,
    limit: i32,
) -> Result<MessagesPageDto, MtprotoError> {
    mono_proto_client::dispatch::search_messages_page(
        handle, chat_id, query, filter, offset_id, add_offset, limit,
    )
}

#[uniffi::export]
pub fn contacts_search(
    handle: u64,
    query: String,
    limit: i32,
) -> Result<ContactsSearchDto, MtprotoError> {
    mono_proto_client::dispatch::contacts_search(handle, query, limit)
}

#[uniffi::export]
pub fn search_global(
    handle: u64,
    query: String,
    offset_rate: i32,
    offset_peer_id: i64,
    offset_id: i32,
    limit: i32,
    folder_id: i32,
) -> Result<GlobalMessageSearchDto, MtprotoError> {
    mono_proto_client::dispatch::search_global(
        handle,
        query,
        offset_rate,
        offset_peer_id,
        offset_id,
        limit,
        folder_id,
    )
}

#[uniffi::export]
pub fn get_pinned_messages(
    handle: u64,
    chat_id: i64,
    limit: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::get_pinned_messages(handle, chat_id, limit)
}

#[uniffi::export]
pub fn get_cloud_drafts(handle: u64) -> Result<Vec<crate::CloudDraft>, MtprotoError> {
    mono_proto_client::drafts::get_cloud_drafts(handle)
}

#[uniffi::export]
pub fn save_cloud_draft(handle: u64, draft: crate::CloudDraft) -> Result<(), MtprotoError> {
    mono_proto_client::drafts::save_cloud_draft(handle, draft)
}

#[uniffi::export]
pub fn get_scheduled_history(
    handle: u64,
    chat_id: i64,
) -> Result<Vec<crate::ScheduledMessageDto>, MtprotoError> {
    mono_proto_client::scheduled::get_scheduled_history(handle, chat_id)
}

#[uniffi::export]
pub fn get_scheduled_messages(
    handle: u64,
    chat_id: i64,
    ids: Vec<i32>,
) -> Result<Vec<crate::ScheduledMessageDto>, MtprotoError> {
    mono_proto_client::scheduled::get_scheduled_messages(handle, chat_id, ids)
}

#[uniffi::export]
pub fn send_scheduled_messages(
    handle: u64,
    chat_id: i64,
    ids: Vec<i32>,
) -> Result<(), MtprotoError> {
    mono_proto_client::scheduled::send_scheduled_messages(handle, chat_id, ids)
}

#[uniffi::export]
pub fn delete_scheduled_messages(
    handle: u64,
    chat_id: i64,
    ids: Vec<i32>,
) -> Result<(), MtprotoError> {
    mono_proto_client::scheduled::delete_scheduled_messages(handle, chat_id, ids)
}

#[uniffi::export]
pub fn edit_scheduled_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    schedule_date: i32,
    text: Option<String>,
    entities_json: Option<String>,
    no_webpage: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::scheduled::edit_scheduled_message(
        handle,
        chat_id,
        message_id,
        schedule_date,
        text,
        entities_json,
        no_webpage,
    )
}

#[uniffi::export]
pub fn import_contacts(
    handle: u64,
    contacts: Vec<crate::ContactImportSpec>,
) -> Result<crate::ContactImportResult, MtprotoError> {
    mono_proto_client::contacts::import_contacts(handle, contacts)
}

#[uniffi::export]
pub fn delete_synced_contacts(handle: u64) -> Result<(), MtprotoError> {
    crate::contacts::delete_synced_contacts(handle)
}

#[uniffi::export]
pub fn get_bot_commands(
    handle: u64,
    peer_id: i64,
) -> Result<Vec<crate::BotCommandDto>, MtprotoError> {
    crate::bot_menu::get_bot_commands(handle, peer_id)
}

/// Per-chat auto-delete timer (`dialog.ttl_period` seconds, 0 = off).
#[uniffi::export]
pub fn get_chat_history_ttl(handle: u64, chat_id: i64) -> Result<i32, MtprotoError> {
    crate::secret::get_chat_history_ttl(handle, chat_id)
}

#[uniffi::export]
pub fn set_chat_history_ttl(
    handle: u64,
    chat_id: i64,
    period_seconds: i32,
) -> Result<(), MtprotoError> {
    crate::secret::set_chat_history_ttl(handle, chat_id, period_seconds)
}

/// Single photo/video with spoiler and/or self-destruct timer
/// (`ttl_seconds` of `i32::MAX` is view-once).
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_uploaded_media_secret(
    handle: u64,
    chat_id: i64,
    item: UploadItemDto,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
    options: crate::SendOptions,
    spoiler: bool,
    ttl_seconds: Option<i32>,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    crate::secret::send_uploaded_media_secret(
        handle,
        chat_id,
        item,
        reply_to_msg_id,
        top_msg_id,
        entities_json,
        options,
        spoiler,
        ttl_seconds,
    )
}

/// Album where every item carries the spoiler flag.
#[uniffi::export]
pub fn send_uploaded_album_spoiler(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    options: crate::SendOptions,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    crate::secret::send_uploaded_album_spoiler(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
        options,
    )
}

/// Prepare a Secret Chat DH handshake request; no RPC is sent until
/// the app persists the state and transmits it.
#[uniffi::export]
pub fn prepare_secret_chat_request(
    handle: u64,
    peer_user_id: i64,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::prepare_secret_chat_request(handle, peer_user_id)
}

#[uniffi::export]
pub fn transmit_secret_chat_request(
    handle: u64,
    state_json: String,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::transmit_secret_chat_request(handle, state_json)
}

#[uniffi::export]
pub fn prepare_secret_chat_accept(
    handle: u64,
    chat: crate::SecretChatDto,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::prepare_secret_chat_accept(handle, chat)
}

#[uniffi::export]
pub fn transmit_secret_chat_accept(
    handle: u64,
    state_json: String,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::transmit_secret_chat_accept(handle, state_json)
}

#[uniffi::export]
pub fn apply_secret_chat_update(
    handle: u64,
    state_json: String,
    chat: crate::SecretChatDto,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::apply_secret_chat_update(handle, state_json, chat)
}

#[uniffi::export]
pub fn discard_secret_chat(
    handle: u64,
    state_json: String,
    delete_history: bool,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::discard_secret_chat(handle, state_json, delete_history)
}

#[uniffi::export]
pub fn discard_secret_chat_by_id(
    handle: u64,
    chat_id: i32,
    delete_history: bool,
) -> Result<(), MtprotoError> {
    crate::secret_chat::discard_secret_chat_by_id(handle, chat_id, delete_history)
}

#[uniffi::export]
pub fn flush_secret_pending(
    handle: u64,
    state_json: String,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::flush_secret_pending(handle, state_json)
}

#[uniffi::export]
pub fn send_secret_text(
    handle: u64,
    state_json: String,
    text: String,
    ttl_seconds: i32,
) -> Result<crate::SecretSendResultDto, MtprotoError> {
    crate::secret_chat::send_secret_text(handle, state_json, text, ttl_seconds)
}

#[uniffi::export]
pub fn send_secret_media(
    handle: u64,
    state_json: String,
    media: crate::SecretMediaDto,
    file_path: String,
    caption: String,
    ttl_seconds: i32,
) -> Result<crate::SecretSendResultDto, MtprotoError> {
    crate::secret_chat::send_secret_media(handle, state_json, media, file_path, caption, ttl_seconds)
}

#[uniffi::export]
pub fn send_secret_sticker(
    handle: u64,
    state_json: String,
    set_id: i64,
    set_access_hash: i64,
    document_id: i64,
    ttl_seconds: i32,
) -> Result<crate::SecretSendResultDto, MtprotoError> {
    crate::secret_chat::send_secret_sticker(
        handle,
        state_json,
        set_id,
        set_access_hash,
        document_id,
        ttl_seconds,
    )
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn download_secret_media(
    handle: u64,
    file_id: i64,
    file_access_hash: i64,
    file_size: i64,
    file_dc_id: i32,
    file_key_fingerprint: i32,
    key: Vec<u8>,
    iv: Vec<u8>,
    size: i64,
    dest_path: String,
) -> Result<i64, MtprotoError> {
    crate::secret_chat::download_secret_media(
        handle,
        file_id,
        file_access_hash,
        file_size,
        file_dc_id,
        file_key_fingerprint,
        key,
        iv,
        size,
        dest_path,
    )
}

#[uniffi::export]
pub fn download_secret_external(
    handle: u64,
    document_id: i64,
    access_hash: i64,
    dc_id: i32,
    size: i64,
    dest_path: String,
) -> Result<i64, MtprotoError> {
    crate::secret_chat::download_secret_external(
        handle,
        document_id,
        access_hash,
        dc_id,
        size,
        dest_path,
    )
}

#[uniffi::export]
pub fn set_secret_ttl(
    handle: u64,
    state_json: String,
    ttl_seconds: i32,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::set_secret_ttl(handle, state_json, ttl_seconds)
}

#[uniffi::export]
pub fn read_secret_history(
    handle: u64,
    state_json: String,
    max_date: i32,
) -> Result<crate::SecretChatResultDto, MtprotoError> {
    crate::secret_chat::read_secret_history(handle, state_json, max_date)
}

#[uniffi::export]
pub fn process_secret_message(
    handle: u64,
    state_json: String,
    message: crate::SecretEncryptedMessageDto,
) -> Result<crate::SecretProcessResultDto, MtprotoError> {
    crate::secret_chat::process_secret_message(handle, state_json, message)
}

#[uniffi::export]
pub fn get_privacy_settings(
    handle: u64,
    key: crate::PrivacyKeyDto,
) -> Result<crate::PrivacySettingsDto, MtprotoError> {
    crate::privacy::get_privacy_settings(handle, key)
}

#[uniffi::export]
pub fn set_privacy_settings(
    handle: u64,
    value: crate::PrivacySettingsDto,
) -> Result<crate::PrivacySettingsDto, MtprotoError> {
    crate::privacy::set_privacy_settings(handle, value)
}

#[uniffi::export]
pub fn get_all_stories(
    handle: u64,
    state_token: Option<String>,
    hidden: bool,
) -> Result<crate::StoriesFeedDto, MtprotoError> {
    crate::stories::get_all_stories(handle, state_token, hidden)
}

#[uniffi::export]
pub fn get_peer_stories(
    handle: u64,
    peer_id: i64,
) -> Result<crate::PeerStoriesDto, MtprotoError> {
    crate::stories::get_peer_stories(handle, peer_id)
}

#[uniffi::export]
pub fn read_stories(handle: u64, peer_id: i64, max_id: i32) -> Result<Vec<i32>, MtprotoError> {
    crate::stories::read_stories(handle, peer_id, max_id)
}

#[uniffi::export]
pub fn download_story_media(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    dest_path: String,
) -> Result<String, MtprotoError> {
    crate::stories::download_story_media(handle, peer_id, story_id, dest_path)
}

#[uniffi::export]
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
) -> Result<crate::StoryDto, MtprotoError> {
    crate::stories::send_story(
        handle,
        peer_id,
        path,
        kind,
        mime_type,
        file_name,
        caption,
        privacy,
        selected_peer_ids,
        period,
        pinned,
        noforwards,
        width,
        height,
        duration,
    )
}

#[uniffi::export]
pub fn send_story_reaction(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    emoticon: String,
) -> Result<(), MtprotoError> {
    crate::stories::send_story_reaction(handle, peer_id, story_id, emoticon)
}

#[uniffi::export]
pub fn reply_to_story(
    handle: u64,
    peer_id: i64,
    story_id: i32,
    text: String,
) -> Result<(), MtprotoError> {
    crate::stories::reply_to_story(handle, peer_id, story_id, text)
}

#[uniffi::export]
pub fn get_stories_archive(
    handle: u64,
    peer_id: i64,
    offset_id: i32,
    limit: i32,
) -> Result<crate::StoryArchiveDto, MtprotoError> {
    crate::stories::get_stories_archive(handle, peer_id, offset_id, limit)
}

#[uniffi::export]
pub fn delete_stories(
    handle: u64,
    peer_id: i64,
    ids: Vec<i32>,
) -> Result<Vec<i32>, MtprotoError> {
    crate::stories::delete_stories(handle, peer_id, ids)
}

#[uniffi::export]
pub fn toggle_story_pinned(
    handle: u64,
    peer_id: i64,
    ids: Vec<i32>,
    pinned: bool,
) -> Result<Vec<i32>, MtprotoError> {
    crate::stories::toggle_story_pinned(handle, peer_id, ids, pinned)
}

#[uniffi::export]
pub fn start_live_story(
    handle: u64,
    peer_id: i64,
    caption: String,
    privacy: String,
    selected_peer_ids: Vec<i64>,
    rtmp_stream: bool,
    messages_enabled: bool,
) -> Result<crate::StoryDto, MtprotoError> {
    crate::stories::start_live_story(
        handle,
        peer_id,
        caption,
        privacy,
        selected_peer_ids,
        rtmp_stream,
        messages_enabled,
    )
}

#[uniffi::export]
pub fn get_live_story_rtmp_url(
    handle: u64,
    peer_id: i64,
) -> Result<crate::LiveRtmpUrlDto, MtprotoError> {
    crate::stories::get_live_story_rtmp_url(handle, peer_id)
}

#[uniffi::export]
pub fn get_nearby_peers(
    handle: u64,
    latitude: f64,
    longitude: f64,
    accuracy_radius: Option<i32>,
    self_expires: Option<i32>,
) -> Result<crate::NearbyResultDto, MtprotoError> {
    crate::nearby::get_nearby_peers(handle, latitude, longitude, accuracy_radius, self_expires)
}

#[uniffi::export]
pub fn get_sponsored_messages(
    handle: u64,
    peer_id: i64,
) -> Result<crate::SponsoredMessagesDto, MtprotoError> {
    crate::nearby::get_sponsored_messages(handle, peer_id)
}

#[uniffi::export]
pub fn view_sponsored_message(
    handle: u64,
    random_id: Vec<u8>,
) -> Result<bool, MtprotoError> {
    crate::nearby::view_sponsored_message(handle, random_id)
}

#[uniffi::export]
pub fn click_sponsored_message(
    handle: u64,
    random_id: Vec<u8>,
    media: bool,
    fullscreen: bool,
) -> Result<bool, MtprotoError> {
    crate::nearby::click_sponsored_message(handle, random_id, media, fullscreen)
}

#[uniffi::export]
pub fn report_sponsored_message(
    handle: u64,
    random_id: Vec<u8>,
    option: Vec<u8>,
) -> Result<crate::SponsoredReportResultDto, MtprotoError> {
    crate::nearby::report_sponsored_message(handle, random_id, option)
}

#[uniffi::export]
pub fn get_contacts(handle: u64) -> Result<Vec<crate::SearchPeerDto>, MtprotoError> {
    mono_proto_client::contacts::get_contacts(handle)
}

#[uniffi::export]
pub fn send_location_with_options(
    handle: u64,
    chat_id: i64,
    spec: crate::LocationSendSpec,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_location_with_options(
        handle,
        chat_id,
        spec,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_contact_with_options(
    handle: u64,
    chat_id: i64,
    spec: crate::ContactSendSpec,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_contact_with_options(
        handle,
        chat_id,
        spec,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_checklist_with_options(
    handle: u64,
    chat_id: i64,
    spec: crate::ChecklistSendSpec,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_checklist_with_options(
        handle,
        chat_id,
        spec,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_poll_with_options(
    handle: u64,
    chat_id: i64,
    spec: crate::PollSendSpec,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_poll_with_options(
        handle,
        chat_id,
        spec,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_dice_with_options(
    handle: u64,
    chat_id: i64,
    emoticon: String,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_dice_with_options(
        handle,
        chat_id,
        emoticon,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_text_message_with_options(
    handle: u64,
    chat_id: i64,
    text: String,
    reply_to_msg_id: i32,
    entities_json: Option<String>,
    top_msg_id: i32,
    webpage_url: Option<String>,
    client_random_id: i64,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_text_message_with_options(
        handle,
        chat_id,
        text,
        reply_to_msg_id,
        entities_json,
        top_msg_id,
        webpage_url,
        client_random_id,
        options,
    )
}

#[uniffi::export]
pub fn send_text_message(
    handle: u64,
    chat_id: i64,
    text: String,
    reply_to_msg_id: i32,
    entities_json: Option<String>,
    top_msg_id: i32,
    webpage_url: Option<String>,
    client_random_id: i64,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::dispatch::send_text_message(
        handle,
        chat_id,
        text,
        reply_to_msg_id,
        entities_json,
        top_msg_id,
        webpage_url,
        client_random_id,
    )
}

#[uniffi::export]
pub fn send_photo_message(
    handle: u64,
    chat_id: i64,
    path: String,
    caption: String,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::dispatch::send_photo_message(
        handle,
        chat_id,
        path,
        caption,
        reply_to_msg_id,
        top_msg_id,
        entities_json,
    )
}

#[uniffi::export]
pub fn replace_uploaded_media(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    expected_key: String,
    item: UploadItemDto,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::dispatch::replace_uploaded_media(
        handle,
        chat_id,
        message_id,
        expected_key,
        item,
    )
}

#[uniffi::export]
pub fn send_uploaded_media(
    handle: u64,
    chat_id: i64,
    item: UploadItemDto,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::dispatch::send_uploaded_media(
        handle,
        chat_id,
        item,
        reply_to_msg_id,
        top_msg_id,
        entities_json,
    )
}

#[uniffi::export]
pub fn send_uploaded_album(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::send_uploaded_album(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
    )
}

#[uniffi::export]
pub fn send_uploaded_media_with_options(
    handle: u64,
    chat_id: i64,
    item: UploadItemDto,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    entities_json: Option<String>,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    mono_proto_client::dispatch::send_uploaded_media_with_activity(
        handle,
        chat_id,
        item,
        reply_to_msg_id,
        top_msg_id,
        entities_json,
        options,
        true,
    )
}

#[uniffi::export]
pub fn send_uploaded_album_with_options(
    handle: u64,
    chat_id: i64,
    items: Vec<UploadItemDto>,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    options: crate::SendOptions,
) -> Result<Vec<crate::OutgoingMessageResult>, MtprotoError> {
    mono_proto_client::dispatch::send_uploaded_album_with_options(
        handle,
        chat_id,
        items,
        reply_to_msg_id,
        top_msg_id,
        options,
    )
}

#[uniffi::export]
pub fn edit_text_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    text: String,
    entities_json: Option<String>,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::dispatch::edit_text_message(handle, chat_id, message_id, text, entities_json)
}

#[uniffi::export]
pub fn delete_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    revoke: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::delete_message(handle, chat_id, message_id, revoke)
}

/// Clears the whole history up to `max_id` in one call. The server may
/// answer with a nonzero offset (`more`), which requires repeating the
/// same boundary until it reports completion.
/// https://core.telegram.org/method/messages.deleteHistory
/// https://core.telegram.org/method/channels.deleteHistory
#[uniffi::export]
pub fn clear_history(
    handle: u64,
    chat_id: i64,
    max_id: i32,
    revoke: bool,
) -> Result<(), MtprotoError> {
    for _ in 0..10_000 {
        let deletion =
            mono_proto_client::management::clear_history(handle, chat_id, max_id, revoke)?;
        if !deletion.more {
            return Ok(());
        }
    }
    Err(MtprotoError::Message(
        "history deletion did not finish".into(),
    ))
}

/// Deletes a user or basic-group dialog itself, not only its messages:
/// `messages.deleteHistory` without `just_clear`, so the chat leaves the
/// dialog list. Channel and megagroup peers are rejected here; leaving
/// them is `leave_chat`. `revoke` deletes for both sides where supported.
/// https://core.telegram.org/method/messages.deleteHistory
#[uniffi::export]
pub fn delete_dialog(
    handle: u64,
    chat_id: i64,
    max_id: i32,
    revoke: bool,
) -> Result<(), MtprotoError> {
    for _ in 0..10_000 {
        let deletion =
            mono_proto_client::management::delete_dialog(handle, chat_id, max_id, revoke)?;
        if !deletion.more {
            return Ok(());
        }
    }
    Err(MtprotoError::Message(
        "dialog deletion did not finish".into(),
    ))
}

/// Leaves a channel or megagroup (`channels.leaveChannel`) or a basic
/// group (`messages.deleteChatUser` with self). The creator of a channel
/// cannot leave; the server error is returned as-is.
/// https://core.telegram.org/method/channels.leaveChannel
/// https://core.telegram.org/method/messages.deleteChatUser
#[uniffi::export]
pub fn leave_chat(handle: u64, chat_id: i64) -> Result<(), MtprotoError> {
    mono_proto_client::management::leave_chat(handle, chat_id)
}

#[uniffi::export]
pub fn forward_messages(
    handle: u64,
    from_chat_id: i64,
    message_ids: Vec<i32>,
    to_chat_id: i64,
    drop_author: bool,
    drop_media_captions: bool,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::forward_messages(
        handle,
        from_chat_id,
        message_ids,
        to_chat_id,
        drop_author,
        drop_media_captions,
    )
}

#[uniffi::export]
pub fn read_history(handle: u64, chat_id: i64, max_id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::read_history(handle, chat_id, max_id)
}

/// https://core.telegram.org/method/messages.readMessageContents
/// https://core.telegram.org/method/channels.readMessageContents
#[uniffi::export]
pub fn read_message_contents(
    handle: u64,
    chat_id: i64,
    message_ids: Vec<i32>,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::read_message_contents(handle, chat_id, message_ids)
}

/// https://core.telegram.org/method/messages.markDialogUnread
#[uniffi::export]
pub fn mark_dialog_unread(handle: u64, chat_id: i64, unread: bool) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::mark_dialog_unread(handle, chat_id, unread)
}

/// https://core.telegram.org/method/messages.getUnreadMentions
#[uniffi::export]
pub fn get_unread_mentions(
    handle: u64,
    chat_id: i64,
    offset_id: i32,
    add_offset: i32,
    limit: i32,
    top_msg_id: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::get_unread_mentions(
        handle, chat_id, offset_id, add_offset, limit, top_msg_id,
    )
}

/// https://core.telegram.org/method/messages.readMentions
#[uniffi::export]
pub fn read_mentions(handle: u64, chat_id: i64, top_msg_id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::read_mentions(handle, chat_id, top_msg_id)
}

/// https://core.telegram.org/method/messages.getUnreadReactions
#[uniffi::export]
pub fn get_unread_reactions(
    handle: u64,
    chat_id: i64,
    offset_id: i32,
    add_offset: i32,
    limit: i32,
    top_msg_id: i32,
) -> Result<Vec<MessageDto>, MtprotoError> {
    mono_proto_client::dispatch::get_unread_reactions(
        handle, chat_id, offset_id, add_offset, limit, top_msg_id,
    )
}

/// https://core.telegram.org/method/messages.readReactions
#[uniffi::export]
pub fn read_reactions(handle: u64, chat_id: i64, top_msg_id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::read_reactions(handle, chat_id, top_msg_id)
}

#[uniffi::export]
pub fn read_discussion(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
    read_max_id: i32,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::read_discussion(handle, chat_id, msg_id, read_max_id)
}

#[uniffi::export]
pub fn set_typing(handle: u64, chat_id: i64, typing: bool) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::set_typing(handle, chat_id, typing)
}

#[uniffi::export]
pub fn update_status(handle: u64, offline: bool) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_status(handle, offline)
}

#[uniffi::export]
pub fn register_device(
    handle: u64,
    token_type: i32,
    token: String,
    secret: Vec<u8>,
    no_muted: bool,
    app_sandbox: bool,
    other_uids: Vec<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::register_device(
        handle,
        token_type,
        token,
        secret,
        no_muted,
        app_sandbox,
        other_uids,
    )
}

#[uniffi::export]
pub fn unregister_device(
    handle: u64,
    token_type: i32,
    token: String,
    other_uids: Vec<i64>,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::unregister_device(handle, token_type, token, other_uids)
}

#[uniffi::export]
pub fn get_notify_settings(
    handle: u64,
    peer_kind: String,
    chat_id: i64,
) -> Result<NotifySettingsDto, MtprotoError> {
    mono_proto_client::dispatch::get_notify_settings(handle, peer_kind, chat_id)
}

#[uniffi::export]
pub fn update_notify_settings(
    handle: u64,
    peer_kind: String,
    chat_id: i64,
    show_previews: Option<bool>,
    silent: bool,
    mute_until: i32,
    stories_muted: bool,
    sound: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_notify_settings(
        handle,
        peer_kind,
        chat_id,
        show_previews,
        silent,
        mute_until,
        stories_muted,
        sound,
    )
}

/// Change only `mute_until` for one dialog, retaining previews, sound,
/// silent, stories and inherit flags exactly as the server has them.
#[uniffi::export]
pub fn set_notify_mute(
    handle: u64,
    chat_id: i64,
    mute_until: i32,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::set_dialog_mute(handle, chat_id, Some(mute_until), || true)
}

#[uniffi::export]
pub fn reset_notify_settings(handle: u64) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::reset_notify_settings(handle)
}

#[uniffi::export]
pub fn join_chat(handle: u64, chat_id: i64) -> Result<JoinChatDto, MtprotoError> {
    mono_proto_client::dispatch::join_chat(handle, chat_id)
}

#[uniffi::export]
pub fn unblock_user(handle: u64, chat_id: i64) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::unblock_user(handle, chat_id)
}

#[uniffi::export]
pub fn set_contact_joined_silent(handle: u64, silent: bool) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::set_contact_joined_silent(handle, silent)
}

#[uniffi::export]
pub fn get_notify_exceptions(
    handle: u64,
    compare_sound: bool,
) -> Result<Vec<NotifyExceptionDto>, MtprotoError> {
    mono_proto_client::dispatch::get_notify_exceptions(handle, compare_sound)
}

#[uniffi::export]
pub fn decrypt_push_payload(secret: Vec<u8>, payload: String) -> Result<String, MtprotoError> {
    mono_proto_messages::notifications::decrypt_push_payload(secret, payload)
}

#[uniffi::export]
pub fn get_profile(handle: u64, peer_id: i64) -> Result<ProfileDto, MtprotoError> {
    mono_proto_client::dispatch::get_profile(handle, peer_id)
}

#[uniffi::export]
pub fn update_self_name(
    handle: u64,
    first_name: String,
    last_name: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_self_name(handle, &first_name, &last_name, || true)
        .map(|_| ())
}

#[uniffi::export]
pub fn update_self_bio(handle: u64, about: String) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_self_bio(handle, &about, || true)
}

#[uniffi::export]
pub fn update_self_username(handle: u64, username: String) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::update_self_username(handle, &username, || true).map(|_| ())
}

#[uniffi::export]
pub fn upload_self_photo(handle: u64, item: UploadItemDto) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::upload_self_photo(handle, item, || true)
}

fn group_flag(value: bool) -> Option<Box<mono_proto::latest::api::True>> {
    value.then(|| {
        Box::new(mono_proto::latest::api::True::True(
            mono_proto::latest::api::TrueConstructor {},
        ))
    })
}

fn admin_rights_to_tl(
    rights: &GroupAdminRightsDto,
) -> mono_proto::latest::api::ChatAdminRights {
    use mono_proto::latest::api::{ChatAdminRights, ChatAdminRightsConstructor};
    let mut flags = 0_u32;
    for (bit, value) in [
        (0, rights.change_info),
        (1, rights.post_messages),
        (2, rights.edit_messages),
        (3, rights.delete_messages),
        (4, rights.ban_users),
        (5, rights.invite_users),
        (7, rights.pin_messages),
        (9, rights.add_admins),
        (10, rights.anonymous),
        (11, rights.manage_call),
        (12, rights.other),
        (13, rights.manage_topics),
        (14, rights.post_stories),
        (15, rights.edit_stories),
        (16, rights.delete_stories),
        (17, rights.manage_direct_messages),
        (18, rights.manage_ranks),
        (19, rights.manage_linked_peers),
        (20, rights.manage_welcome_messages),
    ] {
        if value {
            flags |= 1 << bit;
        }
    }
    ChatAdminRights::ChatAdminRights(ChatAdminRightsConstructor {
        flags,
        change_info: group_flag(rights.change_info),
        post_messages: group_flag(rights.post_messages),
        edit_messages: group_flag(rights.edit_messages),
        delete_messages: group_flag(rights.delete_messages),
        ban_users: group_flag(rights.ban_users),
        invite_users: group_flag(rights.invite_users),
        pin_messages: group_flag(rights.pin_messages),
        add_admins: group_flag(rights.add_admins),
        anonymous: group_flag(rights.anonymous),
        manage_call: group_flag(rights.manage_call),
        other: group_flag(rights.other),
        manage_topics: group_flag(rights.manage_topics),
        post_stories: group_flag(rights.post_stories),
        edit_stories: group_flag(rights.edit_stories),
        delete_stories: group_flag(rights.delete_stories),
        manage_direct_messages: group_flag(rights.manage_direct_messages),
        manage_ranks: group_flag(rights.manage_ranks),
        manage_linked_peers: group_flag(rights.manage_linked_peers),
        manage_welcome_messages: group_flag(rights.manage_welcome_messages),
    })
}

fn admin_rights_from_tl(
    rights: Option<&mono_proto::latest::api::ChatAdminRights>,
) -> GroupAdminRightsDto {
    use mono_proto::latest::api::ChatAdminRights;
    match rights {
        Some(ChatAdminRights::ChatAdminRights(rights)) => GroupAdminRightsDto {
            change_info: rights.change_info.is_some(),
            post_messages: rights.post_messages.is_some(),
            edit_messages: rights.edit_messages.is_some(),
            delete_messages: rights.delete_messages.is_some(),
            ban_users: rights.ban_users.is_some(),
            invite_users: rights.invite_users.is_some(),
            pin_messages: rights.pin_messages.is_some(),
            add_admins: rights.add_admins.is_some(),
            anonymous: rights.anonymous.is_some(),
            manage_call: rights.manage_call.is_some(),
            other: rights.other.is_some(),
            manage_topics: rights.manage_topics.is_some(),
            post_stories: rights.post_stories.is_some(),
            edit_stories: rights.edit_stories.is_some(),
            delete_stories: rights.delete_stories.is_some(),
            manage_direct_messages: rights.manage_direct_messages.is_some(),
            manage_ranks: rights.manage_ranks.is_some(),
            manage_linked_peers: rights.manage_linked_peers.is_some(),
            manage_welcome_messages: rights.manage_welcome_messages.is_some(),
        },
        None => GroupAdminRightsDto::default(),
    }
}

fn banned_rights_to_tl(
    rights: &GroupBannedRightsDto,
) -> mono_proto::latest::api::ChatBannedRights {
    use mono_proto::latest::api::{ChatBannedRights, ChatBannedRightsConstructor};
    let mut flags = 0_u32;
    for (bit, value) in [
        (0, rights.view_messages),
        (1, rights.send_messages),
        (2, rights.send_media),
        (3, rights.send_stickers),
        (4, rights.send_gifs),
        (5, rights.send_games),
        (6, rights.send_inline),
        (7, rights.embed_links),
        (8, rights.send_polls),
        (10, rights.change_info),
        (15, rights.invite_users),
        (17, rights.pin_messages),
        (18, rights.manage_topics),
        (19, rights.send_photos),
        (20, rights.send_videos),
        (21, rights.send_round_videos),
        (22, rights.send_audios),
        (23, rights.send_voices),
        (24, rights.send_docs),
        (25, rights.send_plain),
        (26, rights.edit_rank),
        (27, rights.send_reactions),
        (28, rights.manage_linked_peers),
    ] {
        if value {
            flags |= 1 << bit;
        }
    }
    ChatBannedRights::ChatBannedRights(ChatBannedRightsConstructor {
        flags,
        view_messages: group_flag(rights.view_messages),
        send_messages: group_flag(rights.send_messages),
        send_media: group_flag(rights.send_media),
        send_stickers: group_flag(rights.send_stickers),
        send_gifs: group_flag(rights.send_gifs),
        send_games: group_flag(rights.send_games),
        send_inline: group_flag(rights.send_inline),
        embed_links: group_flag(rights.embed_links),
        send_polls: group_flag(rights.send_polls),
        change_info: group_flag(rights.change_info),
        invite_users: group_flag(rights.invite_users),
        pin_messages: group_flag(rights.pin_messages),
        manage_topics: group_flag(rights.manage_topics),
        send_photos: group_flag(rights.send_photos),
        send_videos: group_flag(rights.send_videos),
        send_roundvideos: group_flag(rights.send_round_videos),
        send_audios: group_flag(rights.send_audios),
        send_voices: group_flag(rights.send_voices),
        send_docs: group_flag(rights.send_docs),
        send_plain: group_flag(rights.send_plain),
        edit_rank: group_flag(rights.edit_rank),
        send_reactions: group_flag(rights.send_reactions),
        manage_linked_peers: group_flag(rights.manage_linked_peers),
        until_date: rights.until_date,
    })
}

fn banned_rights_from_tl(
    rights: Option<&mono_proto::latest::api::ChatBannedRights>,
) -> GroupBannedRightsDto {
    use mono_proto::latest::api::ChatBannedRights;
    match rights {
        Some(ChatBannedRights::ChatBannedRights(rights)) => GroupBannedRightsDto {
            view_messages: rights.view_messages.is_some(),
            send_messages: rights.send_messages.is_some(),
            send_media: rights.send_media.is_some(),
            send_stickers: rights.send_stickers.is_some(),
            send_gifs: rights.send_gifs.is_some(),
            send_games: rights.send_games.is_some(),
            send_inline: rights.send_inline.is_some(),
            embed_links: rights.embed_links.is_some(),
            send_polls: rights.send_polls.is_some(),
            change_info: rights.change_info.is_some(),
            invite_users: rights.invite_users.is_some(),
            pin_messages: rights.pin_messages.is_some(),
            manage_topics: rights.manage_topics.is_some(),
            send_photos: rights.send_photos.is_some(),
            send_videos: rights.send_videos.is_some(),
            send_round_videos: rights.send_roundvideos.is_some(),
            send_audios: rights.send_audios.is_some(),
            send_voices: rights.send_voices.is_some(),
            send_docs: rights.send_docs.is_some(),
            send_plain: rights.send_plain.is_some(),
            edit_rank: rights.edit_rank.is_some(),
            send_reactions: rights.send_reactions.is_some(),
            manage_linked_peers: rights.manage_linked_peers.is_some(),
            until_date: rights.until_date,
        },
        None => GroupBannedRightsDto::default(),
    }
}

fn created_chat_id(updates: &mono_proto::latest::api::Updates) -> Option<i64> {
    use mono_proto::latest::api::{Chat, Updates};
    use mono_proto_types::peers::{chat_id_for_channel, vector_boxed_items};
    let chats = match updates {
        Updates::Updates(value) => &value.chats,
        Updates::UpdatesCombined(value) => &value.chats,
        _ => return None,
    };
    vector_boxed_items(chats).find_map(|chat| match chat {
        Chat::Chat(chat) => Some(-chat.id),
        Chat::ChatForbidden(chat) => Some(-chat.id),
        Chat::Channel(chat) => Some(chat_id_for_channel(chat.id)),
        Chat::ChannelForbidden(chat) => Some(chat_id_for_channel(chat.id)),
        _ => None,
    })
}

fn invited_users_result(
    response: mono_proto::latest::api::MessagesInvitedUsers,
    fallback_chat_id: Option<i64>,
) -> Result<CreatedChatDto, MtprotoError> {
    use mono_proto::latest::api::{MessagesInvitedUsers, MissingInvitee};
    use mono_proto_types::peers::vector_boxed_items;
    let MessagesInvitedUsers::MessagesInvitedUsers(result) = response;
    let chat_id = created_chat_id(&result.updates)
        .or(fallback_chat_id)
        .ok_or_else(|| {
            MtprotoError::Message("created chat missing from server response".into())
        })?;
    Ok(CreatedChatDto {
        chat_id,
        missing_invitee_ids: vector_boxed_items(&result.missing_invitees)
            .map(|invitee| match invitee {
                MissingInvitee::MissingInvitee(value) => value.user_id,
            })
            .collect(),
    })
}

#[uniffi::export]
pub fn create_group(
    handle: u64,
    title: String,
    member_ids: Vec<i64>,
) -> Result<CreatedChatDto, MtprotoError> {
    invited_users_result(
        mono_proto_client::group_management::create_group(handle, &title, &member_ids)?,
        None,
    )
}

/// `kind` is `broadcast`, `megagroup`, or `forum` (megagroup with topics).
#[uniffi::export]
pub fn create_channel(
    handle: u64,
    title: String,
    about: String,
    kind: String,
) -> Result<CreatedChatDto, MtprotoError> {
    use mono_proto_client::group_management::ChannelKind;
    let kind = match kind.as_str() {
        "broadcast" => ChannelKind::Broadcast,
        "megagroup" => ChannelKind::Megagroup,
        "forum" => ChannelKind::Forum,
        _ => return Err(MtprotoError::Message("unknown channel kind".into())),
    };
    let updates =
        mono_proto_client::group_management::create_channel(handle, &title, &about, kind)?;
    let chat_id = created_chat_id(&updates).ok_or_else(|| {
        MtprotoError::Message("created chat missing from server response".into())
    })?;
    Ok(CreatedChatDto {
        chat_id,
        missing_invitee_ids: Vec::new(),
    })
}

/// Returns the invitees the server refused to add.
#[uniffi::export]
pub fn invite_channel_members(
    handle: u64,
    chat_id: i64,
    member_ids: Vec<i64>,
) -> Result<Vec<i64>, MtprotoError> {
    Ok(invited_users_result(
        mono_proto_client::group_management::invite_channel_members(
            handle,
            chat_id,
            &member_ids,
        )?,
        Some(chat_id),
    )?
    .missing_invitee_ids)
}

/// Returns the invitees the server refused to add.
#[uniffi::export]
pub fn add_group_member(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    forward_limit: i32,
) -> Result<Vec<i64>, MtprotoError> {
    Ok(invited_users_result(
        mono_proto_client::group_management::add_group_member(
            handle,
            chat_id,
            user_id,
            forward_limit,
        )?,
        Some(chat_id),
    )?
    .missing_invitee_ids)
}

#[uniffi::export]
pub fn remove_group_member(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    revoke_history: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::remove_group_member(
        handle,
        chat_id,
        user_id,
        revoke_history,
    )
    .map(|_| ())
}

/// Empty rights demote the administrator.
#[uniffi::export]
pub fn set_channel_admin(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    rights: GroupAdminRightsDto,
    rank: Option<String>,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_channel_admin(
        handle,
        chat_id,
        user_id,
        admin_rights_to_tl(&rights),
        rank,
    )
    .map(|_| ())
}

#[uniffi::export]
pub fn set_group_admin(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    is_admin: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_group_admin(handle, chat_id, user_id, is_admin)
}

#[uniffi::export]
pub fn set_channel_restrictions(
    handle: u64,
    chat_id: i64,
    participant_id: i64,
    rights: GroupBannedRightsDto,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_channel_restrictions(
        handle,
        chat_id,
        participant_id,
        banned_rights_to_tl(&rights),
    )
    .map(|_| ())
}

#[uniffi::export]
pub fn set_group_title(
    handle: u64,
    chat_id: i64,
    title: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_title(handle, chat_id, &title).map(|_| ())
}

#[uniffi::export]
pub fn set_group_photo(
    handle: u64,
    chat_id: i64,
    item: UploadItemDto,
) -> Result<(), MtprotoError> {
    use mono_proto::latest::api::{
        InputChatPhoto, InputChatUploadedPhotoConstructor,
    };
    let client = mono_proto_client::registry::get_client(handle)?;
    let api_id = mono_proto_client::access::client_api_id(handle);
    let staging = mono_proto_client::dispatch::save_items(
        &client,
        api_id,
        std::slice::from_ref(&item),
    )?;
    let staged = staging.first().ok_or_else(|| {
        MtprotoError::Message("group photo upload produced no file".into())
    })?;
    let file = proto_messages::upload_rpc::staged_input_file(&item, staged);
    let photo = InputChatPhoto::InputChatUploadedPhoto(InputChatUploadedPhotoConstructor {
        flags: 1,
        file: Some(Box::new(file)),
        video: None,
        video_start_ts: None,
        video_emoji_markup: None,
    });
    mono_proto_client::group_management::set_photo(handle, chat_id, photo).map(|_| ())
}

#[uniffi::export]
pub fn set_group_about(
    handle: u64,
    chat_id: i64,
    about: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_about(handle, chat_id, &about)
}

/// An empty username removes the public username.
#[uniffi::export]
pub fn set_group_username(
    handle: u64,
    chat_id: i64,
    username: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_username(handle, chat_id, &username)
}

#[uniffi::export]
pub fn set_default_restrictions(
    handle: u64,
    chat_id: i64,
    rights: GroupBannedRightsDto,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_default_restrictions(
        handle,
        chat_id,
        banned_rights_to_tl(&rights),
    )
    .map(|_| ())
}

/// Builds a fresh SRP proof from the account password, then transfers.
/// The password and proof are never persisted or logged.
#[uniffi::export]
pub fn transfer_group_ownership(
    handle: u64,
    chat_id: i64,
    user_id: i64,
    password: String,
) -> Result<(), MtprotoError> {
    use mono_proto::latest::api::{
        AccountGetPasswordRequest, AccountPassword, InputCheckPasswordEmptyConstructor,
        InputCheckPasswordSrp, PasswordKdfAlgo,
    };
    let proof = mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::access::ensure_ready(state)?;
        mono_proto_client::session::call_with_migrate(state, |state| {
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
            proto_runtime::srp::input_check_password(&password, &algo, &srp_b, srp_id)
                .map_err(MtprotoError::Message)
        })
    })?;
    mono_proto_client::group_management::transfer_ownership(handle, chat_id, user_id, proof)
        .map(|_| ())
}

#[uniffi::export]
pub fn set_forum_enabled(
    handle: u64,
    chat_id: i64,
    enabled: bool,
    tabs: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::group_management::set_forum_enabled(handle, chat_id, enabled, tabs)
        .map(|_| ())
}

/// The account's own rights in this group/channel, from the full-chat object,
/// so management options the account has no right for stay hidden.
#[uniffi::export]
pub fn get_group_management_state(
    handle: u64,
    chat_id: i64,
) -> Result<GroupManagementStateDto, MtprotoError> {
    use mono_proto::latest::api::{
        ChannelsGetFullChannelRequest, Chat, ChatFull, InputChannel, InputChannelConstructor,
        MessagesChatFull, MessagesGetFullChatRequest,
    };
    use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items};

    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::access::ensure_ready(state)?;
        let peer = require_usable_peer(&state.peers, chat_id)?.clone();
        if peer.kind == PeerKind::User {
            return Err(MtprotoError::Message(
                "a group or channel is required".into(),
            ));
        }
        let self_id = state.user_id.unwrap_or(0);
        mono_proto_client::session::call_with_migrate(state, |state| {
            let response: MessagesChatFull = match peer.kind {
                PeerKind::Chat => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesGetFullChatRequest { chat_id: peer.id },
                )?,
                PeerKind::Channel => mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    ChannelsGetFullChannelRequest {
                        channel: Box::new(InputChannel::InputChannel(
                            InputChannelConstructor {
                                channel_id: peer.id,
                                access_hash: peer.access_hash,
                            },
                        )),
                    },
                )?,
                PeerKind::User => {
                    return Err(MtprotoError::Message(
                        "a group or channel is required".into(),
                    ));
                }
            };
            let MessagesChatFull::MessagesChatFull(full) = response;
            let can_set_username = match full.full_chat.as_ref() {
                ChatFull::ChannelFull(value) => value.can_set_username.is_some(),
                ChatFull::ChatFull(value) => value.can_set_username.is_some(),
                _ => false,
            };
            for chat in vector_boxed_items(&full.chats) {
                match chat {
                    Chat::Chat(value) if peer.kind == PeerKind::Chat && value.id == peer.id => {
                        return Ok(GroupManagementStateDto {
                            kind: "chat".into(),
                            self_id,
                            creator: value.creator.is_some(),
                            left: value.left.is_some(),
                            is_admin: value.admin_rights.is_some(),
                            admin_rights: admin_rights_from_tl(
                                value.admin_rights.as_deref(),
                            ),
                            banned_rights: GroupBannedRightsDto::default(),
                            default_banned_rights: banned_rights_from_tl(
                                value.default_banned_rights.as_deref(),
                            ),
                            forum: false,
                            forum_tabs: false,
                            can_set_username,
                        });
                    }
                    Chat::Channel(value)
                        if peer.kind == PeerKind::Channel && value.id == peer.id =>
                    {
                        let broadcast =
                            value.broadcast.is_some() && value.megagroup.is_none();
                        return Ok(GroupManagementStateDto {
                            kind: if broadcast { "channel" } else { "group" }.into(),
                            self_id,
                            creator: value.creator.is_some(),
                            left: value.left.is_some(),
                            is_admin: value.admin_rights.is_some(),
                            admin_rights: admin_rights_from_tl(
                                value.admin_rights.as_deref(),
                            ),
                            banned_rights: banned_rights_from_tl(
                                value.banned_rights.as_deref(),
                            ),
                            default_banned_rights: banned_rights_from_tl(
                                value.default_banned_rights.as_deref(),
                            ),
                            forum: value.forum.is_some(),
                            forum_tabs: value.forum_tabs.is_some(),
                            can_set_username,
                        });
                    }
                    _ => {}
                }
            }
            Err(MtprotoError::Message(
                "group or channel missing from server response".into(),
            ))
        })
    })
}

/// Current admin/banned rights of one channel or megagroup participant
/// (`channels.getParticipant`), so editing never starts from guessed rights.
#[uniffi::export]
pub fn get_participant_rights(
    handle: u64,
    chat_id: i64,
    user_id: i64,
) -> Result<ParticipantRightsDto, MtprotoError> {
    use mono_proto::latest::api::{
        ChannelParticipant, ChannelsChannelParticipant, ChannelsGetParticipantRequest,
        InputChannel, InputChannelConstructor,
    };
    use mono_proto_types::peers::{
        PeerKind, input_peer_from_cached, require_usable_peer,
    };

    mono_proto_client::access::with_client_mut(handle, |state| {
        mono_proto_client::access::ensure_ready(state)?;
        let channel = require_usable_peer(&state.peers, chat_id)?.clone();
        if channel.kind != PeerKind::Channel {
            return Err(MtprotoError::Message(
                "a channel or megagroup is required".into(),
            ));
        }
        let participant = require_usable_peer(&state.peers, user_id)?.clone();
        mono_proto_client::session::call_with_migrate(state, |state| {
            let response: ChannelsChannelParticipant =
                mono_proto_runtime::api_invoke::invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    ChannelsGetParticipantRequest {
                        channel: Box::new(InputChannel::InputChannel(
                            InputChannelConstructor {
                                channel_id: channel.id,
                                access_hash: channel.access_hash,
                            },
                        )),
                        participant: Box::new(input_peer_from_cached(&participant)),
                    },
                )?;
            let ChannelsChannelParticipant::ChannelsChannelParticipant(result) = response;
            Ok(match result.participant.as_ref() {
                ChannelParticipant::ChannelParticipantAdmin(value) => ParticipantRightsDto {
                    is_admin: true,
                    admin_rights: admin_rights_from_tl(Some(value.admin_rights.as_ref())),
                    banned_rights: GroupBannedRightsDto::default(),
                    rank: value.rank.clone(),
                },
                ChannelParticipant::ChannelParticipantCreator(value) => {
                    ParticipantRightsDto {
                        is_admin: true,
                        admin_rights: admin_rights_from_tl(Some(value.admin_rights.as_ref())),
                        banned_rights: GroupBannedRightsDto::default(),
                        rank: value.rank.clone(),
                    }
                }
                ChannelParticipant::ChannelParticipantBanned(value) => ParticipantRightsDto {
                    is_admin: false,
                    admin_rights: GroupAdminRightsDto::default(),
                    banned_rights: banned_rights_from_tl(Some(value.banned_rights.as_ref())),
                    rank: value.rank.clone(),
                },
                _ => ParticipantRightsDto {
                    is_admin: false,
                    admin_rights: GroupAdminRightsDto::default(),
                    banned_rights: GroupBannedRightsDto::default(),
                    rank: None,
                },
            })
        })
    })
}

#[uniffi::export]
pub fn get_group_admin_tags(handle: u64, chat_id: i64) -> Result<String, MtprotoError> {
    mono_proto_client::dispatch::get_group_admin_tags(handle, chat_id)
}

/// `messages.getSearchCounters` counts per filter (photo_video/document/url/gif/voice/music/...).
#[uniffi::export]
pub fn get_search_counters(
    handle: u64,
    chat_id: i64,
    filters: Vec<String>,
) -> Result<String, MtprotoError> {
    mono_proto_client::dispatch::get_search_counters(handle, chat_id, filters)
}

/// Participant page with roles for groups and channels, as compact JSON.
#[uniffi::export]
pub fn get_participants(
    handle: u64,
    chat_id: i64,
    filter: String,
    query: String,
    offset: i32,
    limit: i32,
) -> Result<String, MtprotoError> {
    mono_proto_client::dispatch::get_participants(handle, chat_id, filter, query, offset, limit)
}

/// Groups and channels shared with a user, as compact JSON.
#[uniffi::export]
pub fn get_common_chats(
    handle: u64,
    user_id: i64,
    max_id: i64,
    limit: i32,
) -> Result<String, MtprotoError> {
    mono_proto_client::dispatch::get_common_chats(handle, user_id, max_id, limit)
}

#[uniffi::export]
pub fn start_updates(handle: u64) -> Result<(), MtprotoError> {
    mono_proto_client::updates::start_updates(handle)
}

#[uniffi::export]
pub fn suspend_settled_background_updates(handle: u64) -> Option<u64> {
    mono_proto_client::updates::suspend_settled_background_updates(handle)
}

#[uniffi::export]
pub fn request_background_update_difference(handle: u64) -> bool {
    mono_proto_client::updates::request_background_update_difference(handle)
}

#[uniffi::export]
pub fn clear_active_dialog(handle: u64) -> Result<(), MtprotoError> {
    mono_proto_client::updates::clear_active_dialog(handle)
}

#[uniffi::export]
pub fn set_visible_update_dialog(handle: u64, peer: Option<i64>) {
    mono_proto_client::updates::set_visible_update_dialog(handle, peer);
}

#[uniffi::export]
pub fn drain_updates(handle: u64) -> Result<UpdateDrainDto, MtprotoError> {
    let drain = mono_proto_client::updates::drain_updates(handle)?;
    Ok(UpdateDrainDto {
        batches: drain.batches,
        live_events: drain.live_events,
        replay_required: drain.replay_required,
    })
}

#[uniffi::export]
pub fn pending_update_batches(handle: u64) -> Result<Vec<UpdateBatchDto>, MtprotoError> {
    mono_proto_client::updates::pending_update_batches(handle)
}

#[uniffi::export]
pub fn acknowledge_update_batch(
    handle: u64,
    account_generation: i64,
    batch_id: i64,
) -> Result<(), MtprotoError> {
    mono_proto_client::updates::acknowledge_update_batch(handle, account_generation, batch_id)
}

#[uniffi::export]
pub fn animated_emoji_max(handle: u64) -> Result<i32, MtprotoError> {
    mono_proto_client::extras::animated_emoji_max(handle)
}

#[uniffi::export]
pub fn custom_emoji_is_free(handle: u64, document_id: i64) -> Result<bool, MtprotoError> {
    mono_proto_client::extras::custom_emoji_is_free(handle, document_id)
}

#[uniffi::export]
pub fn get_updates_state(handle: u64) -> Result<UpdatesStateDto, MtprotoError> {
    mono_proto_client::updates::get_updates_state(handle)
}

#[uniffi::export]
pub fn download_message_media(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    dest_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_message_media(
        handle,
        chat_id,
        message_id,
        dest_path,
        proto_media::location::MediaDownloadKind::Full,
    )
}

#[uniffi::export]
pub fn download_message_media_checked(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    dest_path: String,
    expected_cache_key: String,
    kind: String,
    offset: Option<i64>,
) -> Result<String, MtprotoError> {
    let kind = match kind.as_str() {
        "thumb" => proto_media::location::MediaDownloadKind::Thumb,
        "display" => proto_media::location::MediaDownloadKind::Display,
        "full" => proto_media::location::MediaDownloadKind::Full,
        _ => return Err(MtprotoError::Message("invalid media download kind".into())),
    };
    mono_proto_client::media_download::download_message_media_range_checked(
        handle,
        chat_id,
        message_id,
        dest_path,
        kind,
        offset,
        Some(&expected_cache_key),
    )
}

#[uniffi::export]
pub fn download_message_media_chunk(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    dest_path: String,
    offset: i64,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_message_media_range(
        handle,
        chat_id,
        message_id,
        dest_path,
        proto_media::location::MediaDownloadKind::Full,
        Some(offset),
    )
}

#[uniffi::export]
pub fn download_message_thumb(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    dest_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_message_media(
        handle,
        chat_id,
        message_id,
        dest_path,
        proto_media::location::MediaDownloadKind::Thumb,
    )
}

#[uniffi::export]
pub fn peek_message_inline_thumb(handle: u64, chat_id: i64, message_id: i32) -> Option<Vec<u8>> {
    mono_proto_client::media_download::peek_message_inline_thumb(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn peek_peer_inline_thumb(handle: u64, peer_id: i64) -> Option<Vec<u8>> {
    mono_proto_client::media_download::peek_peer_inline_thumb(handle, peer_id)
}

#[uniffi::export]
pub fn download_message_display(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    dest_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_message_media(
        handle,
        chat_id,
        message_id,
        dest_path,
        proto_media::location::MediaDownloadKind::Display,
    )
}

#[uniffi::export]
pub fn download_custom_emoji(
    handle: u64,
    document_id: i64,
    dest_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::media_download::download_custom_emoji(handle, document_id, dest_path)
}

#[uniffi::export]
pub fn get_sticker_pack(handle: u64, document_id: i64) -> Result<StickerPackDto, MtprotoError> {
    mono_proto_client::extras::get_sticker_pack(handle, document_id)
}

#[uniffi::export]
pub fn get_sticker_set(
    handle: u64,
    set_id: i64,
    access_hash: i64,
) -> Result<StickerPackDto, MtprotoError> {
    mono_proto_client::extras::get_sticker_set(handle, set_id, access_hash)
}

#[uniffi::export]
pub fn get_all_stickers(handle: u64, hash: i64) -> Result<StickerCatalogDto, MtprotoError> {
    mono_proto_client::extras::get_all_stickers(handle, hash)
}

#[uniffi::export]
pub fn get_emoji_stickers(handle: u64, hash: i64) -> Result<StickerCatalogDto, MtprotoError> {
    mono_proto_client::extras::get_emoji_stickers(handle, hash)
}

#[uniffi::export]
pub fn get_stickers(
    handle: u64,
    emoticon: String,
    hash: i64,
) -> Result<StickerListDto, MtprotoError> {
    mono_proto_client::extras::get_stickers(handle, emoticon, hash)
}

#[uniffi::export]
pub fn resolve_username(handle: u64, username: String) -> Result<ResolvedPeerDto, MtprotoError> {
    mono_proto_client::extras::resolve_username(handle, username)
}

#[uniffi::export]
pub fn get_inline_bot_results(
    handle: u64,
    chat_id: i64,
    bot_id: i64,
    query: String,
    offset: String,
) -> Result<InlineBotResultsDto, MtprotoError> {
    mono_proto_client::extras::get_inline_bot_results(handle, chat_id, bot_id, query, offset)
}

#[uniffi::export]
pub fn send_inline_bot_result(
    handle: u64,
    chat_id: i64,
    query_id: i64,
    result_id: String,
    reply_to_msg_id: i32,
    top_msg_id: i32,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::extras::send_inline_bot_result(
        handle,
        chat_id,
        query_id,
        result_id,
        reply_to_msg_id,
        top_msg_id,
    )
}

#[uniffi::export]
pub fn get_saved_gifs(handle: u64) -> Result<Vec<SavedGifDto>, MtprotoError> {
    mono_proto_client::extras::get_saved_gifs(handle)
}

#[uniffi::export]
pub fn edit_live_location(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    latitude: Option<f64>,
    longitude: Option<f64>,
    heading: Option<i32>,
    stopped: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::edit_live_location(
        handle, chat_id, message_id, latitude, longitude, heading, stopped,
    )
}

#[uniffi::export]
pub fn send_location(
    handle: u64,
    chat_id: i64,
    latitude: f64,
    longitude: f64,
    live_period: i32,
    heading: i32,
    reply_to_msg_id: i32,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::send_location(
        handle,
        chat_id,
        latitude,
        longitude,
        live_period,
        heading,
        reply_to_msg_id,
    )
}

#[uniffi::export]
pub fn get_message_reactions_page(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    offset: Option<String>,
) -> Result<ReactionPeersDto, MtprotoError> {
    mono_proto_client::extras::get_message_reactions_page(handle, chat_id, message_id, offset)
}

#[uniffi::export]
pub fn get_poll_votes_page(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    offset: Option<String>,
) -> Result<PollVotersDto, MtprotoError> {
    mono_proto_client::extras::get_poll_votes_page(handle, chat_id, message_id, offset)
}

#[uniffi::export]
pub fn get_message_reactions_list(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<ReactionPeersDto, MtprotoError> {
    mono_proto_client::extras::get_message_reactions_list(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn get_poll_votes(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<PollVotersDto, MtprotoError> {
    mono_proto_client::extras::get_poll_votes(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn remove_checklist_item(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    edit: crate::ChecklistTextEditDto,
) -> Result<(), MtprotoError> {
    mono_proto_client::checklists::remove_checklist_item(handle, chat_id, message_id, edit)
}

#[uniffi::export]
pub fn edit_checklist_text(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    edit: crate::ChecklistTextEditDto,
) -> Result<(), MtprotoError> {
    mono_proto_client::checklists::edit_checklist_text(handle, chat_id, message_id, edit)
}

#[uniffi::export]
pub fn edit_checklist_title(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    title: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::checklists::edit_checklist_title(handle, chat_id, message_id, title)
}

#[uniffi::export]
pub fn close_poll(handle: u64, chat_id: i64, message_id: i32) -> Result<(), MtprotoError> {
    mono_proto_client::polls::close_poll(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn send_poll_vote(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    options: Vec<Vec<u8>>,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::send_poll_vote(handle, chat_id, message_id, options)
}

#[uniffi::export]
pub fn append_todo_items(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    first_id: i32,
    titles: Vec<String>,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::append_todo_items(handle, chat_id, message_id, first_id, titles)
}

#[uniffi::export]
pub fn toggle_todo_completed(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    completed: Vec<i32>,
    incompleted: Vec<i32>,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::toggle_todo_completed(
        handle,
        chat_id,
        message_id,
        completed,
        incompleted,
    )
}

#[uniffi::export]
pub fn get_bot_callback_answer(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    data_hex: String,
) -> Result<BotCallbackAnswerDto, MtprotoError> {
    mono_proto_client::extras::get_bot_callback_answer(handle, chat_id, message_id, data_hex)
}

#[uniffi::export]
pub fn send_saved_gif(
    handle: u64,
    chat_id: i64,
    document_id: i64,
    reply_to_msg_id: i32,
    top_msg_id: i32,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::extras::send_saved_gif(
        handle,
        chat_id,
        document_id,
        reply_to_msg_id,
        top_msg_id,
    )
}

#[uniffi::export]
pub fn send_sticker(
    handle: u64,
    chat_id: i64,
    set_id: i64,
    access_hash: i64,
    document_id: i64,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    random_id: i64,
) -> Result<MessageDto, MtprotoError> {
    mono_proto_client::extras::send_sticker_with_random_id(
        handle,
        chat_id,
        (set_id, access_hash),
        document_id,
        reply_to_msg_id,
        top_msg_id,
        random_id,
    )
}

#[uniffi::export]
pub fn send_reaction(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    emoticon: String,
    document_id: i64,
) -> Result<(), MtprotoError> {
    mono_proto_client::extras::send_reaction(handle, chat_id, message_id, emoticon, document_id)
}

#[uniffi::export]
pub fn get_discussion_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
) -> Result<DiscussionDto, MtprotoError> {
    mono_proto_client::extras::get_discussion_message(handle, chat_id, message_id)
}

#[uniffi::export]
pub fn get_recent_reactions(handle: u64) -> Result<Vec<ReactionChoiceDto>, MtprotoError> {
    mono_proto_client::extras::get_recent_reactions(handle)
}

#[uniffi::export]
pub fn create_lottie(data: Vec<u8>) -> Result<u64, MtprotoError> {
    lottie::create_lottie(data)
}

#[uniffi::export]
pub fn destroy_lottie(handle: u64) {
    lottie::destroy_lottie(handle)
}

#[uniffi::export]
pub fn lottie_frame_count(handle: u64) -> Result<u32, MtprotoError> {
    lottie::lottie_frame_count(handle)
}

#[uniffi::export]
pub fn lottie_frame_rate(handle: u64) -> Result<f32, MtprotoError> {
    lottie::lottie_frame_rate(handle)
}

#[uniffi::export]
pub fn lottie_size(handle: u64) -> Result<LottieSize, MtprotoError> {
    let (width, height) = lottie::lottie_size(handle)?;
    Ok(LottieSize { width, height })
}

#[uniffi::export]
pub fn render_lottie_frame(
    handle: u64,
    frame: f32,
    width: u32,
    height: u32,
) -> Result<Vec<u8>, MtprotoError> {
    lottie::render_lottie_frame(handle, frame, width, height)
}

#[uniffi::export]
pub fn create_vpx_decoder() -> Result<u64, MtprotoError> {
    vpx::create_vpx_decoder()
}

#[uniffi::export]
pub fn destroy_vpx_decoder(handle: u64) {
    vpx::destroy_vpx_decoder(handle)
}

#[uniffi::export]
pub fn decode_vpx_packet(handle: u64, data: Vec<u8>) -> Result<Option<VpxFrame>, MtprotoError> {
    vpx::decode_vpx_packet(handle, data)
}

#[uniffi::export]
pub fn decode_vpx_packet_sized(
    handle: u64,
    data: Vec<u8>,
    max_side: u32,
) -> Result<Option<VpxFrame>, MtprotoError> {
    vpx::decode_vpx_packet_sized(handle, data, max_side)
}

#[uniffi::export]
pub fn decode_vpx_alpha_packet_sized(
    handle: u64,
    data: Vec<u8>,
    max_side: u32,
) -> Result<Option<VpxAlphaFrame>, MtprotoError> {
    vpx::decode_vpx_alpha_packet_sized(handle, data, max_side)
}

#[uniffi::export]
pub fn get_message_read_participants(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
) -> Result<ReadParticipantsDto, MtprotoError> {
    mono_proto_client::extras::get_message_read_participants(handle, chat_id, msg_id)
}

#[uniffi::export]
pub fn get_outbox_read_date(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
) -> Result<OutboxReadDto, MtprotoError> {
    mono_proto_client::extras::get_outbox_read_date(handle, chat_id, msg_id)
}

#[uniffi::export]
pub fn get_read_receipt_config(handle: u64) -> Result<ReadReceiptConfigDto, MtprotoError> {
    mono_proto_client::extras::get_read_receipt_config(handle)
}

#[uniffi::export]
pub fn decode_vpx_alpha_packet(
    handle: u64,
    data: Vec<u8>,
) -> Result<Option<VpxAlphaFrame>, MtprotoError> {
    vpx::decode_vpx_alpha_packet(handle, data)
}

#[uniffi::export]
pub fn create_waveform(duration_us: u64) -> Result<u64, MtprotoError> {
    waveform::create(duration_us)
}

#[uniffi::export]
pub fn add_waveform_pcm(
    handle: u64,
    samples: Vec<i16>,
    sample_rate: u32,
    channels: u32,
    presentation_time_us: u64,
) -> Result<(), MtprotoError> {
    waveform::add_pcm(handle, samples, sample_rate, channels, presentation_time_us)
}

#[uniffi::export]
pub fn finish_waveform(handle: u64) -> Result<Vec<f32>, MtprotoError> {
    waveform::finish(handle)
}

#[uniffi::export]
pub fn destroy_waveform(handle: u64) {
    waveform::destroy(handle)
}

#[uniffi::export]
pub fn generate_qr_code(text: String, size: u32) -> Result<crate::QrCodeMatrix, MtprotoError> {
    qr::generate(&text, size)
}

#[uniffi::export]
pub fn decode_qr_code(
    luma: Vec<u8>,
    width: u32,
    height: u32,
) -> Result<Option<String>, MtprotoError> {
    qr::decode(luma, width, height)
}

#[uniffi::export]
pub fn get_call_config(handle: u64) -> Result<String, MtprotoError> {
    crate::calls::get_call_config(handle)
}

#[uniffi::export]
pub fn request_call(
    handle: u64,
    user_id: i64,
    video: bool,
    random_id: i32,
    g_a_hash: Vec<u8>,
    protocol: crate::CallProtocolDto,
) -> Result<crate::PhoneCallDto, MtprotoError> {
    crate::calls::request_call(handle, user_id, video, random_id, g_a_hash, protocol)
}

#[uniffi::export]
pub fn accept_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    g_b: Vec<u8>,
    protocol: crate::CallProtocolDto,
) -> Result<crate::PhoneCallDto, MtprotoError> {
    crate::calls::accept_call(handle, call_id, access_hash, g_b, protocol)
}

#[uniffi::export]
pub fn confirm_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    g_a: Vec<u8>,
    key_fingerprint: i64,
    protocol: crate::CallProtocolDto,
) -> Result<crate::PhoneCallDto, MtprotoError> {
    crate::calls::confirm_call(handle, call_id, access_hash, g_a, key_fingerprint, protocol)
}

#[uniffi::export]
pub fn received_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
) -> Result<bool, MtprotoError> {
    crate::calls::received_call(handle, call_id, access_hash)
}

#[uniffi::export]
pub fn discard_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    video: bool,
    duration: i32,
    reason: String,
    connection_id: i64,
    conference_slug: Option<String>,
) -> Result<Option<crate::PhoneCallDto>, MtprotoError> {
    crate::calls::discard_call(
        handle,
        call_id,
        access_hash,
        video,
        duration,
        reason,
        connection_id,
        conference_slug,
    )
}

#[uniffi::export]
pub fn send_call_signaling_data(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    data: Vec<u8>,
) -> Result<bool, MtprotoError> {
    crate::calls::send_signaling_data(handle, call_id, access_hash, data)
}

#[uniffi::export]
pub fn set_call_rating(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    user_initiative: bool,
    rating: i32,
    comment: String,
) -> Result<Option<crate::PhoneCallDto>, MtprotoError> {
    crate::calls::set_call_rating(
        handle,
        call_id,
        access_hash,
        user_initiative,
        rating,
        comment,
    )
}

#[uniffi::export]
pub fn save_call_debug(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    debug_json: String,
) -> Result<bool, MtprotoError> {
    crate::calls::save_call_debug(handle, call_id, access_hash, debug_json)
}

#[uniffi::export]
pub fn search_call_history(
    handle: u64,
    missed_only: bool,
    offset_id: i32,
    limit: i32,
) -> Result<crate::CallHistoryPageDto, MtprotoError> {
    crate::calls::search_call_history(handle, missed_only, offset_id, limit)
}

#[uniffi::export]
pub fn get_dh_config(handle: u64, version: i32) -> Result<crate::DhConfigDto, MtprotoError> {
    crate::call_dh::get_dh_config(handle, version)
}

#[uniffi::export]
pub fn create_call_dh(
    g: i32,
    p: Vec<u8>,
    server_random: Vec<u8>,
) -> Result<crate::CallDhSessionDto, MtprotoError> {
    crate::call_dh::create_call_dh(g, p, server_random)
}

#[uniffi::export]
pub fn derive_call_key(
    session_id: u64,
    peer_public: Vec<u8>,
    expected_public_hash: Option<Vec<u8>>,
) -> Result<crate::CallKeyDto, MtprotoError> {
    crate::call_dh::derive_call_key(session_id, peer_public, expected_public_hash)
}

#[uniffi::export]
pub fn destroy_call_dh(session_id: u64) {
    crate::call_dh::destroy_call_dh(session_id)
}

#[uniffi::export]
pub fn pin_chat(handle: u64, chat_id: i64, pinned: bool) -> Result<(), MtprotoError> {
    mono_proto_client::management::pin_chat(handle, chat_id, pinned)
}

#[uniffi::export]
pub fn block_user(handle: u64, chat_id: i64) -> Result<(), MtprotoError> {
    mono_proto_client::dispatch::block_user(handle, chat_id)
}

#[uniffi::export]
pub fn get_blocked_peers(
    handle: u64,
    offset: i32,
) -> Result<crate::BlockedPeersPage, MtprotoError> {
    mono_proto_client::contacts::get_blocked_peers(handle, offset)
}

#[uniffi::export]
pub fn add_contact(
    handle: u64,
    peer_id: i64,
    first_name: String,
    last_name: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::contacts::add_contact(handle, peer_id, &first_name, &last_name)
}

/// The resolved GIF search bot is cached per account handle so repeated
/// searches and paging do not re-resolve it through `help.getConfig`.
fn gif_bot_cache(
) -> &'static std::sync::Mutex<std::collections::HashMap<u64, mono_proto_client::extras::GifSearchBot>>
{
    static CACHE: std::sync::OnceLock<
        std::sync::Mutex<std::collections::HashMap<u64, mono_proto_client::extras::GifSearchBot>>,
    > = std::sync::OnceLock::new();
    CACHE.get_or_init(|| std::sync::Mutex::new(std::collections::HashMap::new()))
}

#[uniffi::export]
pub fn search_gifs(
    handle: u64,
    chat_id: i64,
    query: String,
    offset: String,
) -> Result<InlineBotResultsDto, MtprotoError> {
    let cached = gif_bot_cache()
        .lock()
        .ok()
        .and_then(|cache| cache.get(&handle).copied());
    let (bot, results) =
        mono_proto_client::extras::search_gifs(handle, chat_id, cached, &query, &offset)?;
    if let Ok(mut cache) = gif_bot_cache().lock() {
        cache.insert(handle, bot);
    }
    Ok(results)
}

#[uniffi::export]
pub fn get_filtered_message_reactions_page(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    offset: Option<String>,
    filter: Option<ReactionChoiceDto>,
) -> Result<ReactionPeersDto, MtprotoError> {
    mono_proto_client::extras::get_filtered_message_reactions_page(
        handle,
        chat_id,
        message_id,
        offset,
        filter.as_ref(),
    )
}

#[uniffi::export]
pub fn search_messages_page_in_topic(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    query: String,
    filter: String,
    offset_id: i32,
    add_offset: i32,
    limit: i32,
) -> Result<MessagesPageDto, MtprotoError> {
    mono_proto_client::dispatch::search_messages_page_in_topic(
        handle, chat_id, topic_id, query, filter, offset_id, add_offset, limit,
    )
}

#[uniffi::export]
pub fn search_global_filtered(
    handle: u64,
    query: String,
    filter: String,
    offset_rate: i32,
    offset_peer_id: i64,
    offset_id: i32,
    limit: i32,
    folder_id: i32,
) -> Result<GlobalMessageSearchDto, MtprotoError> {
    mono_proto_client::dispatch::search_global_filtered(
        handle,
        query,
        filter,
        offset_rate,
        offset_peer_id,
        offset_id,
        limit,
        folder_id,
    )
}

/// `action` is one of `typing`, `record_audio`, `upload_audio`,
/// `upload_photo`, `upload_video`, `upload_document`, or `cancel`; upload
/// actions carry `progress` as a percentage.
#[uniffi::export]
pub fn set_chat_activity(
    handle: u64,
    chat_id: i64,
    topic_id: i32,
    action: String,
    progress: i32,
) -> Result<(), MtprotoError> {
    use mono_proto_client::dispatch::ChatActivity;
    let progress = progress.clamp(0, 100);
    let activity = match action.as_str() {
        "typing" => ChatActivity::Typing,
        "record_audio" => ChatActivity::RecordVoice,
        "upload_audio" => ChatActivity::UploadVoice(progress),
        "upload_photo" => ChatActivity::UploadPhoto(progress),
        "upload_video" => ChatActivity::UploadVideo(progress),
        "upload_document" => ChatActivity::UploadFile(progress),
        "cancel" => ChatActivity::Cancel,
        other => {
            return Err(MtprotoError::Message(format!(
                "unknown chat activity: {other}"
            )));
        }
    };
    mono_proto_client::dispatch::set_chat_activity(handle, chat_id, topic_id, activity)
}

#[uniffi::export]
pub fn get_default_reaction(
    handle: u64,
) -> Result<Option<ReactionChoiceDto>, MtprotoError> {
    mono_proto_client::config::get_default_reaction(handle)
}

#[uniffi::export]
pub fn get_standard_reactions(handle: u64) -> Result<Vec<String>, MtprotoError> {
    mono_proto_client::config::get_standard_reactions(handle)
}

#[uniffi::export]
pub fn set_default_emoji_reaction(
    handle: u64,
    emoticon: String,
) -> Result<bool, MtprotoError> {
    mono_proto_client::config::set_default_emoji_reaction(handle, &emoticon)
}

#[uniffi::export]
pub fn save_rich_cloud_draft(
    handle: u64,
    draft: crate::CloudDraft,
    markdown: String,
) -> Result<(), MtprotoError> {
    let document = crate::rich_markdown::markdown_document(&markdown);
    mono_proto_client::drafts::save_rich_cloud_draft(handle, &draft, &document)
}

/// Decode a cloud draft's stored rich document back to editable markdown.
/// `None` means the draft carries no rich document.
#[uniffi::export]
pub fn decode_rich_draft_markdown(
    layer: u32,
    tl: Vec<u8>,
) -> Result<Option<String>, MtprotoError> {
    let draft = crate::CloudRichDraft { layer, tl };
    let document = draft.decode()?;
    crate::rich_markdown::document_to_markdown(&document).map(Some)
}

#[uniffi::export]
pub fn send_rich_message(
    handle: u64,
    chat_id: i64,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    markdown: String,
    options: crate::SendOptions,
) -> Result<crate::OutgoingMessageResult, MtprotoError> {
    let document = crate::rich_markdown::markdown_document(&markdown);
    mono_proto_client::rich_messages::send(
        handle,
        chat_id,
        reply_to_msg_id,
        top_msg_id,
        client_random_id,
        &document,
        &options,
    )
}

#[uniffi::export]
pub fn edit_rich_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    markdown: String,
) -> Result<(), MtprotoError> {
    let document = crate::rich_markdown::markdown_document(&markdown);
    mono_proto_client::rich_messages::edit(handle, chat_id, message_id, &document)
}

/// Editable markdown for one outgoing rich message, or `None` when the
/// server copy no longer matches `revision` (edit date, else send date).
#[uniffi::export]
pub fn fetch_editable_rich_document(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    revision: i64,
) -> Result<Option<String>, MtprotoError> {
    let document = mono_proto_client::rich_messages::fetch_editable_document(
        handle, chat_id, message_id, revision,
    )?;
    match document {
        Some(document) => crate::rich_markdown::document_to_markdown(&document).map(Some),
        None => Ok(None),
    }
}

#[uniffi::export]
pub fn get_rich_message_policy(
    handle: u64,
) -> Result<crate::RichMessagePolicyDto, MtprotoError> {
    use mono_proto_client::rich_messages::PostingMode;
    let policy = mono_proto_client::rich_messages::get_policy(handle)?;
    Ok(crate::RichMessagePolicyDto {
        posting: match policy.posting {
            PostingMode::Disabled => "disabled",
            PostingMode::Premium => "premium",
            PostingMode::Enabled => "enabled",
        }
        .to_string(),
        max_text_length: policy.max_text_length as i32,
        max_blocks: policy.max_blocks as i32,
        max_depth: policy.max_depth as i32,
        max_media: policy.max_media as i32,
        max_table_columns: policy.max_table_columns as i32,
    })
}

#[uniffi::export]
pub fn get_two_step_state(
    handle: u64,
) -> Result<crate::TwoStepStateDto, MtprotoError> {
    mono_proto_client::account::get_two_step_state(handle)
}

#[uniffi::export]
pub fn get_two_step_email(
    handle: u64,
    current_password: String,
) -> Result<Option<String>, MtprotoError> {
    mono_proto_client::account::get_two_step_email(handle, current_password)
}

#[uniffi::export]
pub fn update_two_step(
    handle: u64,
    current_password: Option<String>,
    new_password: Option<String>,
    hint: String,
    email: Option<String>,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::update_two_step(
        handle,
        current_password,
        new_password,
        hint,
        email,
    )
}

#[uniffi::export]
pub fn delete_account(
    handle: u64,
    reason: String,
    password: Option<String>,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::delete_account(handle, reason, password)
}

#[uniffi::export]
pub fn get_account_ttl_days(handle: u64) -> Result<i32, MtprotoError> {
    mono_proto_client::account::get_account_ttl_days(handle)
}

#[uniffi::export]
pub fn set_account_ttl_days(handle: u64, days: i32) -> Result<(), MtprotoError> {
    mono_proto_client::account::set_account_ttl_days(handle, days)
}

#[uniffi::export]
pub fn send_change_phone_code(
    handle: u64,
    phone: String,
) -> Result<AuthCodeSent, MtprotoError> {
    mono_proto_client::account::send_change_phone_code(handle, phone)
}

#[uniffi::export]
pub fn change_phone(
    handle: u64,
    phone: String,
    phone_code_hash: String,
    phone_code: String,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::change_phone(handle, phone, phone_code_hash, phone_code)
}

#[uniffi::export]
pub fn terminate_other_sessions(handle: u64) -> Result<(), MtprotoError> {
    mono_proto_client::account::terminate_other_sessions(handle)
}

#[uniffi::export]
pub fn sign_up(
    handle: u64,
    phone: String,
    phone_code_hash: String,
    first_name: String,
    last_name: String,
) -> Result<AuthSignedIn, MtprotoError> {
    mono_proto_client::account::sign_up(handle, phone, phone_code_hash, first_name, last_name)
}

#[uniffi::export]
pub fn get_themes(handle: u64) -> Result<Vec<crate::ThemeDto>, MtprotoError> {
    mono_proto_client::account::get_themes(handle)
}

#[uniffi::export]
pub fn install_theme(
    handle: u64,
    id: i64,
    access_hash: i64,
    dark: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::install_theme(handle, id, access_hash, dark)
}

#[uniffi::export]
pub fn save_theme(
    handle: u64,
    id: i64,
    access_hash: i64,
    unsave: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::save_theme(handle, id, access_hash, unsave)
}

#[uniffi::export]
pub fn create_theme(
    handle: u64,
    title: String,
    slug: String,
    accent_color: i32,
    dark: bool,
) -> Result<crate::ThemeDto, MtprotoError> {
    mono_proto_client::account::create_theme(handle, title, slug, accent_color, dark)
}

#[uniffi::export]
pub fn get_chat_themes(handle: u64) -> Result<Vec<crate::ChatThemeDto>, MtprotoError> {
    mono_proto_client::account::get_chat_themes(handle)
}

#[uniffi::export]
pub fn set_chat_theme(
    handle: u64,
    chat_id: i64,
    emoticon: Option<String>,
    gift_slug: Option<String>,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::set_chat_theme(handle, chat_id, emoticon, gift_slug)
}

#[uniffi::export]
pub fn set_chat_wallpaper(
    handle: u64,
    chat_id: i64,
    wallpaper_id: i64,
    access_hash: i64,
    for_both: bool,
    revert: bool,
) -> Result<(), MtprotoError> {
    mono_proto_client::account::set_chat_wallpaper(
        handle,
        chat_id,
        wallpaper_id,
        access_hash,
        for_both,
        revert,
    )
}

#[uniffi::export]
pub fn import_history(
    handle: u64,
    chat_id: i64,
    file_path: String,
) -> Result<String, MtprotoError> {
    mono_proto_client::account::import_history(handle, chat_id, file_path)
}
