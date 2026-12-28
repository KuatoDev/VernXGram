//! Secret Chat end-to-end encryption (MTProto secret chats).
//! https://core.telegram.org/api/end-to-end
//!
//! DH, AES-IGE, SHA-1/SHA-256 and the MTProto 2.0 message-key KDF come from
//! the vendored `mono-proto-crypto`; the payload schema is the vendored
//! secret-chat layer 216. The whole chat state (keys included) is one JSON
//! document owned by the app layer, which stores it encrypted with an
//! Android Keystore key; this module only transforms state plus RPCs.

use mono_proto::codec::{BoxedDecode, Decoder, Encoder, Limits, TlEncode};
use mono_proto::latest::api::{
    Bool, Document, EncryptedChat, InputDocumentFileLocationConstructor, InputEncryptedChat,
    InputEncryptedChatConstructor, InputEncryptedFile, InputEncryptedFileConstructor,
    InputEncryptedFileLocationConstructor, InputEncryptedFileUploadedConstructor, InputFileLocation,
    InputStickerSet, InputStickerSetIdConstructor, InputUser, InputUserConstructor,
    MessagesAcceptEncryptionRequest, MessagesDhConfig, MessagesDiscardEncryptionRequest,
    MessagesGetDhConfigRequest, MessagesGetStickerSetRequest, MessagesReadEncryptedHistoryRequest,
    MessagesRequestEncryptionRequest, MessagesSendEncryptedFileRequest,
    MessagesSendEncryptedRequest, MessagesSendEncryptedServiceRequest,
    MessagesSentEncryptedMessage, MessagesStickerSet, PhotoSize, True, TrueConstructor,
    UploadFile, UploadGetFileRequest, UploadSaveBigFilePartRequest, UploadSaveFilePartRequest,
    Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_interactive_client_mut};
use mono_proto_client::media_download::with_peer_refresh;
use mono_proto_client::session::{
    call_with_migrate, copy_authorization_to_dc, is_foreign_auth_key_failure,
};
use mono_proto_client::state::ClientState;
use mono_proto_crypto::{
    Direction, aes_ige_decrypt_in_place, aes_ige_encrypt_in_place, auth_key_id, constant_time_eq,
    derive_auth_key, fill_random, message_aes_key_iv, message_key, sha1, sha256,
    validate_dh_parameters, validate_dh_public_value,
};
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_runtime::rpc::{LiveTransport, with_live_transport};
use mono_proto_session::Snapshot;
use mono_proto_types::events::{SecretChatDto, SecretEncryptedMessageDto};
use mono_proto_types::peers::{PeerKind, require_usable_peer};
use num_bigint::BigUint;
use num_traits::One;
use serde::{Deserialize, Serialize};

use crate::MtprotoError;

pub const MY_LAYER: i32 = 216;
const REKEY_AFTER_MESSAGES: i32 = 100;
const REKEY_AFTER_SECONDS: i64 = 7 * 86_400;
const MAX_RETAINED_SENT: usize = 50;
const MAX_WAITING: usize = 64;
const INITIAL_PEER_LAYER: i32 = 46;
/// Oldest secret-chat schema that exists in the TL (layer 8, bare
/// `decryptedMessage`/`decryptedMessageService`, MTProto 1.0 crypto).
/// A peer declaring less has no valid payload format at all.
const MIN_PEER_LAYER: i32 = 8;
const FILE_PART_SIZE: usize = 512 * 1024;
const BIG_FILE_THRESHOLD: usize = 10 * 1024 * 1024;

fn failed(name: &str) -> MtprotoError {
    MtprotoError::Message(format!("SECRET_CHAT_FAILED:{name}"))
}

#[derive(Clone, Serialize, Deserialize)]
struct Exchange {
    exchange_id: i64,
    secret: Vec<u8>,
    new_key: Vec<u8>,
    new_fingerprint: i64,
}

fn default_transmitted() -> bool {
    true
}

#[derive(Clone, Serialize, Deserialize)]
struct SentPayload {
    seq_no: i32,
    random_id: i64,
    data: Vec<u8>,
    service: bool,
    /// False while the payload is only reserved in durable state and has
    /// not been transmitted yet; flush sends it after the app persists.
    #[serde(default = "default_transmitted")]
    transmitted: bool,
    #[serde(default)]
    kind: String,
    /// Server date from the transmit response; 0 until transmitted. Kept
    /// in state so a replay after a crash reports the same date instead
    /// of the app inventing a local one.
    #[serde(default)]
    server_date: i32,
    /// Encrypted-file attachment for `messages.sendEncryptedFile`;
    /// absent for plain/service payloads and external documents.
    #[serde(default)]
    file: Option<SentFile>,
}

#[derive(Clone, Serialize, Deserialize)]
struct SentFile {
    upload_id: i64,
    parts: i32,
    md5_checksum: String,
    key_fingerprint: i32,
    /// Server-assigned `encryptedFile` identity after transmit; a
    /// Resend reuses it through `inputEncryptedFile` instead of
    /// re-uploading the same ciphertext.
    #[serde(default)]
    sent_file_id: i64,
    #[serde(default)]
    sent_access_hash: i64,
}

#[derive(Clone, Serialize, Deserialize)]
struct WaitingMessage {
    seq_no: i32,
    random_id: i64,
    date: i32,
    bytes: Vec<u8>,
    file_id: i64,
    #[serde(default)]
    file_access_hash: i64,
    #[serde(default)]
    file_size: i64,
    #[serde(default)]
    file_dc_id: i32,
    #[serde(default)]
    file_key_fingerprint: i32,
    /// A Resend action already handled immediately on arrival; when the
    /// gap fills it only advances the seq counter, never re-handles.
    #[serde(default)]
    handled: bool,
}

#[derive(Clone, Serialize, Deserialize)]
struct SecretState {
    version: u32,
    chat_id: i32,
    access_hash: i64,
    peer_user_id: i64,
    admin: bool,
    status: String,
    dh_version: i32,
    dh_g: i32,
    dh_p: Vec<u8>,
    pending_secret: Vec<u8>,
    key: Vec<u8>,
    prev_key: Vec<u8>,
    key_fingerprint: i64,
    peer_layer: i32,
    out_count: i32,
    in_count: i32,
    ttl_seconds: i32,
    key_created_at: i64,
    messages_since_rekey: i32,
    outgoing_exchange: Option<Exchange>,
    incoming_exchange: Option<Exchange>,
    sent: Vec<SentPayload>,
    #[serde(default)]
    fingerprint_hash: Vec<u8>,
    #[serde(default)]
    prev_key_expires_at: i64,
    #[serde(default)]
    pending_notify_layer: bool,
    #[serde(default)]
    pending_commit: bool,
    #[serde(default)]
    pending_accept_g_b: Vec<u8>,
    #[serde(default)]
    pending_request_key: bool,
    #[serde(default)]
    waiting: Vec<WaitingMessage>,
    #[serde(default)]
    resend_requested_for: i32,
    #[serde(default)]
    peer_ack_raw: i32,
    #[serde(default)]
    request_random_id: i32,
    #[serde(default)]
    accept_g_b: Vec<u8>,
    #[serde(default)]
    unread_random_ids: Vec<i64>,
    #[serde(default)]
    pending_read_ids: Vec<i64>,
    #[serde(default)]
    last_incoming_date: i32,
    #[serde(default)]
    pending_abort: bool,
    #[serde(default)]
    pending_abort_delete_history: bool,
    #[serde(default)]
    pending_abort_keys: Vec<i64>,
    #[serde(default)]
    pending_noop: bool,
    #[serde(default)]
    outgoing_since_rekey: i32,
    #[serde(default)]
    new_key_seen: bool,
    /// False while `peer_layer` is only the official initial assumption
    /// (46); the first real layer information replaces it even when it
    /// is lower, afterwards the peer layer is monotone.
    #[serde(default)]
    peer_layer_known: bool,
    /// True once an MTProto 2.0 payload (or layer >= 73) was received;
    /// MTProto 1.0 decryption is never tried again after that.
    #[serde(default)]
    mtproto2_seen: bool,
    /// Peer layer our last reserved NotifyLayer was encoded for.
    #[serde(default)]
    notified_layer: i32,
}

impl SecretState {
    /// Outgoing seq parity: the chat initiator uses 1, the recipient 0.
    fn parity(&self) -> i32 {
        if self.admin { 1 } else { 0 }
    }
    /// Incoming seq parity: the initiator expects 0, the recipient 1.
    fn peer_parity(&self) -> i32 {
        1 - self.parity()
    }
    fn to_json(&self) -> Result<String, MtprotoError> {
        serde_json::to_string(self).map_err(|_| failed("state_serialize"))
    }
    fn from_json(json: &str) -> Result<Self, MtprotoError> {
        let mut state: Self =
            serde_json::from_str(json).map_err(|_| failed("state_corrupt"))?;
        if state.version != 1 {
            return Err(failed("state_version_unsupported"));
        }
        if state.fingerprint_hash.len() != 36 && state.key.len() == 256 {
            state.fingerprint_hash = fingerprint_hash(&state.key);
        }
        if state.peer_layer == 0 {
            state.peer_layer = INITIAL_PEER_LAYER;
        }
        Ok(state)
    }
    fn fingerprint_hex(&self) -> String {
        if self.fingerprint_hash.len() != 36 {
            return String::new();
        }
        self.fingerprint_hash
            .iter()
            .map(|byte| format!("{byte:02X}"))
            .collect::<Vec<_>>()
            .chunks(4)
            .map(|chunk| chunk.join(""))
            .collect::<Vec<_>>()
            .join(" ")
    }
    fn chat_dto(&self) -> SecretChatDto {
        SecretChatDto {
            id: self.chat_id,
            access_hash: self.access_hash,
            state: self.status.clone(),
            admin_id: if self.admin { 0 } else { self.peer_user_id },
            participant_id: if self.admin { self.peer_user_id } else { 0 },
            date: 0,
            g_a_or_b: Vec::new(),
            key_fingerprint: self.key_fingerprint,
            history_deleted: false,
        }
    }
}

/// Server date of one transmitted text payload, by random_id.
#[derive(Clone, uniffi::Record)]
pub struct SecretSentDateDto {
    pub random_id: i64,
    pub date: i32,
}

#[derive(uniffi::Record)]
pub struct SecretChatResultDto {
    pub state_json: String,
    pub chat: SecretChatDto,
    pub fingerprint_hex: String,
    /// Named failure; empty means success. State is still returned so a
    /// burned seq_no or pending service action is never reused or lost.
    pub error: String,
    /// Server dates of transmitted text payloads still retained in
    /// state, so the app dates outgoing messages from the server
    /// response, never from its local clock.
    pub sent_dates: Vec<SecretSentDateDto>,
}

/// One `decryptedMessageMedia*` payload. `kind` is photo, video,
/// document, audio, external_document, geo, contact, venue or webpage.
/// For file kinds `key`/`iv` are the one-time AES-IGE file key from
/// inside the encrypted message; they never leave the device except
/// inside that encrypted payload.
#[derive(Clone, Debug, Default, PartialEq, uniffi::Record)]
pub struct SecretMediaDto {
    pub kind: String,
    pub caption: String,
    pub mime_type: String,
    pub file_name: String,
    pub size: i64,
    pub width: i32,
    pub height: i32,
    pub duration: i32,
    pub thumb: Vec<u8>,
    pub thumb_w: i32,
    pub thumb_h: i32,
    pub key: Vec<u8>,
    pub iv: Vec<u8>,
    pub voice: bool,
    pub waveform: Vec<u8>,
    pub title: String,
    pub performer: String,
    pub alt: String,
    pub animated: bool,
    pub round_message: bool,
    pub sticker_set_short_name: String,
    pub external_id: i64,
    pub external_access_hash: i64,
    pub external_dc_id: i32,
    pub external_date: i32,
    pub lat: f64,
    pub long: f64,
    pub phone_number: String,
    pub first_name: String,
    pub last_name: String,
    pub user_id: i64,
    pub venue_title: String,
    pub venue_address: String,
    pub venue_provider: String,
    pub venue_id: String,
    pub url: String,
}

#[derive(Clone, uniffi::Record)]
pub struct SecretPlainMessageDto {
    pub random_id: i64,
    pub text: String,
    pub ttl_seconds: i32,
    pub date: i32,
    pub service_action: String,
    pub service_ttl_seconds: i32,
    /// Decrypted media, when the message carries one.
    pub media: Option<SecretMediaDto>,
    /// `encryptedFile` identity from the update, for download; 0 when
    /// the message has no attached encrypted file.
    pub file_id: i64,
    pub file_access_hash: i64,
    pub file_size: i64,
    pub file_dc_id: i32,
    pub file_key_fingerprint: i32,
}

#[derive(uniffi::Record)]
pub struct SecretProcessResultDto {
    pub state_json: String,
    pub message: Option<SecretPlainMessageDto>,
    /// Every message delivered by this call, in seq order, including any
    /// waiting-queue messages released when a gap filled.
    pub messages: Vec<SecretPlainMessageDto>,
    pub fingerprint_hex: String,
    pub error: String,
}

#[derive(uniffi::Record)]
pub struct SecretSendResultDto {
    pub state_json: String,
    pub random_id: i64,
    pub date: i32,
    /// Named failure; empty means success. On failure the state still
    /// carries the burned seq_no so it is never reused.
    pub error: String,
    /// Media as transmitted (with its file key), for local display.
    pub media: Option<SecretMediaDto>,
}

/// Official key visualization hash: first 128 bits of SHA-1 of the initial
/// key, followed by the first 160 bits of SHA-256 of the key in use at the
/// layer-46 upgrade (the initial key for chats created at layer 46+). It is
/// computed once at establishment and never changes across rekeying.
fn fingerprint_hash(key: &[u8]) -> Vec<u8> {
    let mut hash = Vec::with_capacity(36);
    hash.extend_from_slice(&sha1(key)[..16]);
    hash.extend_from_slice(&sha256(key)[..20]);
    hash
}

fn result(state: &SecretState) -> Result<SecretChatResultDto, MtprotoError> {
    result_with_error(state, String::new())
}

fn result_with_error(
    state: &SecretState,
    error: String,
) -> Result<SecretChatResultDto, MtprotoError> {
    Ok(SecretChatResultDto {
        state_json: state.to_json()?,
        chat: state.chat_dto(),
        fingerprint_hex: state.fingerprint_hex(),
        error,
        sent_dates: state
            .sent
            .iter()
            .filter(|sent| !sent.service && sent.server_date > 0)
            .map(|sent| SecretSentDateDto {
                random_id: sent.random_id,
                date: sent.server_date,
            })
            .collect(),
    })
}

fn now_seconds() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

fn random_i64() -> Result<i64, MtprotoError> {
    let mut bytes = [0_u8; 8];
    fill_random(&mut bytes).map_err(|_| failed("random_unavailable"))?;
    let value = i64::from_le_bytes(bytes);
    Ok(if value == 0 { 1 } else { value })
}

fn pad256(value: &BigUint) -> Vec<u8> {
    let bytes = value.to_bytes_be();
    let mut output = vec![0_u8; 256];
    output[256 - bytes.len()..].copy_from_slice(&bytes);
    output
}

struct DhConfig {
    g: i32,
    p: Vec<u8>,
    version: i32,
    random: Vec<u8>,
}

fn fetch_dh_config(state: &mut ClientState) -> Result<DhConfig, MtprotoError> {
    let response: MessagesDhConfig = call_with_migrate(state, |state| {
        invoke_api(
            &mut state.snapshot,
            state.api_id,
            MessagesGetDhConfigRequest {
                version: 0,
                random_length: 256,
            },
        )
    })?;
    match response {
        MessagesDhConfig::MessagesDhConfig(body) => {
            if body.p.len() != 256 || body.random.len() != 256 {
                return Err(failed("dh_config_invalid"));
            }
            let generator =
                u32::try_from(body.g).map_err(|_| failed("dh_generator_invalid"))?;
            validate_dh_parameters(&BigUint::from_bytes_be(&body.p), generator)
                .map_err(|_| failed("dh_parameters_invalid"))?;
            Ok(DhConfig {
                g: body.g,
                p: body.p,
                version: body.version,
                random: body.random,
            })
        }
        MessagesDhConfig::MessagesDhConfigNotModified(_) => Err(failed("dh_config_not_modified")),
    }
}

/// Fresh exponent: OS randomness XOR server randomness, rejection-sampled.
fn generate_secret(
    g: i32,
    p: &[u8],
    server_random: &[u8],
) -> Result<(Vec<u8>, Vec<u8>), MtprotoError> {
    let prime = BigUint::from_bytes_be(p);
    let generator = BigUint::from(u32::try_from(g).map_err(|_| failed("dh_generator_invalid"))?);
    let limit = &prime - BigUint::from(2_u8);
    loop {
        let mut bytes = [0_u8; 256];
        fill_random(&mut bytes).map_err(|_| failed("random_unavailable"))?;
        for (index, byte) in bytes.iter_mut().enumerate() {
            *byte ^= server_random[index % server_random.len()];
        }
        let secret = BigUint::from_bytes_be(&bytes);
        if secret <= BigUint::one() || secret > limit {
            continue;
        }
        let public = generator.modpow(&secret, &prime);
        if validate_dh_public_value(&public, &prime).is_err() {
            continue;
        }
        return Ok((pad256(&secret), pad256(&public)));
    }
}

fn derive_key(
    peer_public: &[u8],
    secret: &[u8],
    p: &[u8],
) -> Result<Vec<u8>, MtprotoError> {
    if peer_public.len() != 256 || secret.is_empty() {
        return Err(failed("dh_public_value_invalid"));
    }
    derive_auth_key(
        &BigUint::from_bytes_be(peer_public),
        &BigUint::from_bytes_be(secret),
        &BigUint::from_bytes_be(p),
    )
    .map_err(|_| failed("dh_derive_failed"))
}

fn input_chat(state: &SecretState) -> InputEncryptedChat {
    InputEncryptedChat::InputEncryptedChat(InputEncryptedChatConstructor {
        chat_id: state.chat_id,
        access_hash: state.access_hash,
    })
}

/// Prepare a secret chat request: DH parameters and our secret are
/// generated but no request RPC is sent. The app persists this state
/// first, then calls `transmit_secret_chat_request`, so a crash after
/// the RPC can resume with the same secret and random_id.
pub fn prepare_secret_chat_request(
    handle: u64,
    peer_user_id: i64,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut created: Option<SecretState> = None;
    with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        with_peer_refresh(state, peer_user_id, |state| {
            let cached = require_usable_peer(&state.peers, peer_user_id)?;
            if cached.kind != PeerKind::User {
                return Err(failed("peer_not_user"));
            }
            let dh = fetch_dh_config(state)?;
            let (secret, _g_a) = generate_secret(dh.g, &dh.p, &dh.random)?;
            let random_id = i32::try_from(random_i64()? & 0x7fff_ffff)
                .map_err(|_| failed("random_unavailable"))?;
            created = Some(SecretState {
                version: 1,
                // The request random_id doubles as the chat ID.
                chat_id: random_id,
                access_hash: 0,
                peer_user_id,
                admin: true,
                status: "preparing".into(),
                dh_version: dh.version,
                dh_g: dh.g,
                dh_p: dh.p,
                pending_secret: secret,
                key: Vec::new(),
                prev_key: Vec::new(),
                key_fingerprint: 0,
                peer_layer: INITIAL_PEER_LAYER,
                out_count: 0,
                in_count: 0,
                ttl_seconds: 0,
                key_created_at: 0,
                messages_since_rekey: 0,
                outgoing_exchange: None,
                incoming_exchange: None,
                sent: Vec::new(),
                fingerprint_hash: Vec::new(),
                prev_key_expires_at: 0,
                pending_notify_layer: false,
                pending_commit: false,
                pending_accept_g_b: Vec::new(),
                pending_request_key: false,
                waiting: Vec::new(),
                resend_requested_for: -1,
                peer_ack_raw: 0,
                request_random_id: random_id,
                accept_g_b: Vec::new(),
                unread_random_ids: Vec::new(),
                pending_read_ids: Vec::new(),
                last_incoming_date: 0,
                pending_abort: false,
                pending_abort_delete_history: false,
                pending_abort_keys: Vec::new(),
                pending_noop: false,
                outgoing_since_rekey: 0,
                new_key_seen: false,
                peer_layer_known: false,
                mtproto2_seen: false,
                notified_layer: 0,
            });
            Ok(())
        })
    })?;
    let state = created.ok_or_else(|| failed("request_no_state"))?;
    result(&state)
}

/// Send the prepared request RPC. Safe to retry after a crash: the same
/// secret, g_a and random_id are reused from durable state.
pub fn transmit_secret_chat_request(
    handle: u64,
    state_json: String,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "preparing" {
        return Err(failed(&format!("request_not_preparing_{}", state.status)));
    }
    let prime = BigUint::from_bytes_be(&state.dh_p);
    let generator =
        BigUint::from(u32::try_from(state.dh_g).map_err(|_| failed("dh_generator_invalid"))?);
    let g_a = pad256(&generator.modpow(&BigUint::from_bytes_be(&state.pending_secret), &prime));
    let peer_user_id = state.peer_user_id;
    let random_id = state.request_random_id;
    let send_result = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        with_peer_refresh(client, peer_user_id, |client| {
            let cached = require_usable_peer(&client.peers, peer_user_id)?;
            if cached.kind != PeerKind::User {
                return Err(failed("peer_not_user"));
            }
            let input_user = InputUser::InputUser(InputUserConstructor {
                user_id: cached.id,
                access_hash: cached.access_hash,
            });
            let chat: EncryptedChat = call_with_migrate(client, |client| {
                invoke_api(
                    &mut client.snapshot,
                    client.api_id,
                    MessagesRequestEncryptionRequest {
                        user_id: Box::new(input_user.clone()),
                        random_id,
                        g_a: g_a.clone(),
                    },
                )
            })?;
            let dto = mono_proto_types::events::secret_chat_dto(&chat);
            if dto.state != "waiting" && dto.state != "active" {
                return Err(failed(&format!("request_unexpected_state_{}", dto.state)));
            }
            state.chat_id = dto.id;
            state.access_hash = dto.access_hash;
            state.status = dto.state.clone();
            if dto.state == "active" {
                let key = derive_key(&dto.g_a_or_b, &state.pending_secret, &state.dh_p)?;
                let fingerprint = auth_key_id(&key);
                if fingerprint != dto.key_fingerprint {
                    return Err(failed("handshake_fingerprint_mismatch"));
                }
                state.fingerprint_hash = fingerprint_hash(&key);
                state.key = key;
                state.key_fingerprint = fingerprint;
                state.pending_secret = Vec::new();
                state.key_created_at = now_seconds();
                state.pending_notify_layer = true;
            }
            Ok(())
        })
    });
    match send_result {
        Ok(()) => result(&state),
        Err(error) => result_with_error(&state, error.to_string()),
    }
}

/// Prepare accepting an incoming request: the key is derived and held
/// in state, but the accept RPC is not sent until the app has persisted
/// this state and calls `transmit_secret_chat_accept`.
pub fn prepare_secret_chat_accept(
    handle: u64,
    chat: SecretChatDto,
) -> Result<SecretChatResultDto, MtprotoError> {
    if chat.state != "requested" || chat.g_a_or_b.len() != 256 {
        return Err(failed("accept_not_requested"));
    }
    let mut created: Option<SecretState> = None;
    with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        let dh = fetch_dh_config(state)?;
        let (secret, g_b) = generate_secret(dh.g, &dh.p, &dh.random)?;
        let key = derive_key(&chat.g_a_or_b, &secret, &dh.p)?;
        let fingerprint = auth_key_id(&key);
        created = Some(SecretState {
            version: 1,
            chat_id: chat.id,
            access_hash: chat.access_hash,
            peer_user_id: chat.admin_id,
            admin: false,
            status: "accepting".into(),
            dh_version: dh.version,
            dh_g: dh.g,
            dh_p: dh.p,
            pending_secret: Vec::new(),
            key_fingerprint: fingerprint,
            fingerprint_hash: fingerprint_hash(&key),
            key,
            prev_key: Vec::new(),
            peer_layer: INITIAL_PEER_LAYER,
            out_count: 0,
            in_count: 0,
            ttl_seconds: 0,
            key_created_at: now_seconds(),
            messages_since_rekey: 0,
            outgoing_exchange: None,
            incoming_exchange: None,
            sent: Vec::new(),
            prev_key_expires_at: 0,
            pending_notify_layer: false,
            pending_commit: false,
            pending_accept_g_b: Vec::new(),
            pending_request_key: false,
            waiting: Vec::new(),
            resend_requested_for: -1,
            peer_ack_raw: 0,
            request_random_id: 0,
            accept_g_b: g_b,
            unread_random_ids: Vec::new(),
            pending_read_ids: Vec::new(),
            last_incoming_date: 0,
            pending_abort: false,
            pending_abort_delete_history: false,
            pending_abort_keys: Vec::new(),
            pending_noop: false,
            outgoing_since_rekey: 0,
            new_key_seen: false,
        peer_layer_known: true,
        mtproto2_seen: true,
        notified_layer: 216,
        });
        Ok(())
    })?;
    let state = created.ok_or_else(|| failed("accept_no_state"))?;
    result(&state)
}

/// Send the prepared accept RPC from durable state. A crash after the
/// RPC leaves status "accepting"; the updateEncryption active event or
/// a retry completes it without losing the key.
pub fn transmit_secret_chat_accept(
    handle: u64,
    state_json: String,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "accepting" {
        return Err(failed(&format!("accept_not_accepting_{}", state.status)));
    }
    let peer = input_chat(&state);
    let g_b = state.accept_g_b.clone();
    let fingerprint = state.key_fingerprint;
    let send_result = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        let accepted: EncryptedChat = call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesAcceptEncryptionRequest {
                    peer: Box::new(peer.clone()),
                    g_b: g_b.clone(),
                    key_fingerprint: fingerprint,
                },
            )
        })?;
        let dto = mono_proto_types::events::secret_chat_dto(&accepted);
        if dto.state != "active" {
            return Err(failed(&format!("accept_unexpected_state_{}", dto.state)));
        }
        if dto.key_fingerprint != fingerprint {
            return Err(failed("accept_fingerprint_mismatch"));
        }
        Ok(())
    });
    match send_result {
        Ok(()) => {
            state.status = "active".into();
            state.accept_g_b = Vec::new();
            state.pending_notify_layer = true;
            result(&state)
        }
        Err(error) => result_with_error(&state, error.to_string()),
    }
}

/// Apply an `updateEncryption` chat state to stored state: completes the
/// handshake when the peer accepted, records discard, and so on.
pub fn apply_secret_chat_update(
    _handle: u64,
    state_json: String,
    chat: SecretChatDto,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.chat_id == 0 {
        state.chat_id = chat.id;
        state.access_hash = chat.access_hash;
    } else if chat.id != state.chat_id {
        return Err(failed("update_chat_mismatch"));
    }
    match chat.state.as_str() {
        "active" if state.status == "accepting" => {
            if chat.key_fingerprint != state.key_fingerprint {
                return Err(failed("handshake_fingerprint_mismatch"));
            }
            state.access_hash = chat.access_hash;
            state.status = "active".into();
            state.accept_g_b = Vec::new();
            state.pending_notify_layer = true;
        }
        "active" if state.status == "waiting" || state.status == "preparing" => {
            if chat.g_a_or_b.len() != 256 {
                return Err(failed("handshake_public_value_invalid"));
            }
            let key = derive_key(&chat.g_a_or_b, &state.pending_secret, &state.dh_p)?;
            let fingerprint = auth_key_id(&key);
            if fingerprint != chat.key_fingerprint {
                return Err(failed("handshake_fingerprint_mismatch"));
            }
            state.fingerprint_hash = fingerprint_hash(&key);
            state.key = key;
            state.key_fingerprint = fingerprint;
            state.pending_secret = Vec::new();
            state.access_hash = chat.access_hash;
            state.status = "active".into();
            state.key_created_at = now_seconds();
            state.pending_notify_layer = true;
        }
        "discarded" => {
            state.status = "discarded".into();
            state.key = Vec::new();
            state.prev_key = Vec::new();
            state.pending_notify_layer = false;
            state.pending_commit = false;
            state.pending_accept_g_b = Vec::new();
            state.pending_request_key = false;
            state.pending_abort = false;
            state.pending_abort_keys = Vec::new();
            state.pending_noop = false;
            state.accept_g_b = Vec::new();
            state.waiting = Vec::new();
            state.pending_secret = Vec::new();
        }
        "waiting" if state.status == "preparing" => {
            state.status = "waiting".into();
            if chat.access_hash != 0 {
                state.access_hash = chat.access_hash;
            }
        }
        "waiting" | "requested" | "active" => {
            if chat.access_hash != 0 {
                state.access_hash = chat.access_hash;
            }
        }
        other => return Err(failed(&format!("update_unknown_state_{other}"))),
    }
    result(&state)
}

fn discard_rpc(
    handle: u64,
    chat_id: i32,
    delete_history: bool,
) -> Result<(), MtprotoError> {
    with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        let _: Bool = call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesDiscardEncryptionRequest {
                    flags: if delete_history {
                        MessagesDiscardEncryptionRequest::DELETE_HISTORY_FLAG
                    } else {
                        0
                    },
                    delete_history: delete_history
                        .then(|| Box::new(True::True(TrueConstructor {}))),
                    chat_id,
                },
            )
        })?;
        Ok(())
    })
}

/// Mark the chat discarded and queue the discard RPC as pending abort;
/// the app persists this state first, then flush sends the RPC, so the
/// discard intent is durable before it reaches the server.
pub fn discard_secret_chat(
    _handle: u64,
    state_json: String,
    delete_history: bool,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    state.status = "discarded".into();
    state.key = Vec::new();
    state.prev_key = Vec::new();
    state.pending_notify_layer = false;
    state.pending_commit = false;
    state.pending_accept_g_b = Vec::new();
    state.pending_request_key = false;
    state.pending_abort = true;
    state.pending_abort_delete_history = delete_history;
    state.pending_abort_keys = Vec::new();
    state.pending_noop = false;
    state.accept_g_b = Vec::new();
    state.waiting = Vec::new();
    state.pending_secret = Vec::new();
    result(&state)
}

/// Discard a chat that was only requested (no local key state yet) through
/// the same `messages.discardEncryption` RPC, never a local-only delete.
pub fn discard_secret_chat_by_id(
    handle: u64,
    chat_id: i32,
    delete_history: bool,
) -> Result<(), MtprotoError> {
    if chat_id == 0 {
        return Err(failed("discard_chat_id_invalid"));
    }
    discard_rpc(handle, chat_id, delete_history)
}

fn notify_layer_action() -> InternalAction {
    InternalAction::NotifyLayer(MY_LAYER)
}

fn direction(admin: bool, outgoing: bool) -> Direction {
    // x = 0 for the chat creator's messages, x = 8 for the other party.
    if admin == outgoing {
        Direction::ClientToServer
    } else {
        Direction::ServerToClient
    }
}

#[derive(Debug, Clone)]
enum InternalAction {
    NotifyLayer(i32),
    SetTtl(i32),
    Resend(i32, i32),
    RequestKey(i64, Vec<u8>),
    AcceptKey(i64, Vec<u8>, i64),
    CommitKey(i64, i64),
    AbortKey(i64),
    ReadMessages(Vec<i64>),
    DeleteMessages,
    ScreenshotMessages,
    FlushHistory,
    Typing,
    Noop,
    Unsupported,
}

#[derive(Debug, Clone)]
enum OutgoingBody {
    Text {
        random_id: i64,
        ttl: i32,
        text: String,
        media: Option<SecretMediaDto>,
    },
    Service {
        random_id: i64,
        action: InternalAction,
    },
}

#[path = "secret_chat_media.rs"]
mod media_codec;

/// Encrypt one outgoing body at the given raw out seq. The declared
/// layer is the peer layer (initialised to the official 46 before
/// NotifyLayer), capped at our layer, and the payload shape and
/// crypto match that layer: MTProto 1.0 below layer 46, MTProto 2.0
/// from 46 on (peers below 73 try 1.0 first, then 2.0).
fn encrypt_payload(
    state: &SecretState,
    body: &OutgoingBody,
    out_seq_no: i32,
) -> Result<Vec<u8>, MtprotoError> {
    if state.key.len() != 256 {
        return Err(failed("key_missing"));
    }
    let peer_layer = if state.peer_layer == 0 {
        INITIAL_PEER_LAYER
    } else {
        state.peer_layer
    };
    if peer_layer < MIN_PEER_LAYER {
        return Err(failed("peer_layer_below_minimum"));
    }
    let in_seq_no = state.in_count * 2 + state.peer_parity();
    let mut random_bytes = vec![0_u8; 15];
    fill_random(&mut random_bytes).map_err(|_| failed("random_unavailable"))?;
    let body_bytes = media_codec::encode_body(peer_layer, body, in_seq_no, out_seq_no, &random_bytes)?;
    let mut plaintext = Vec::with_capacity(body_bytes.len() + 32);
    plaintext.extend_from_slice(&(body_bytes.len() as i32).to_le_bytes());
    plaintext.extend_from_slice(&body_bytes);
    let originator = state.admin;
    let (msg_key, aes_key, aes_iv) = if peer_layer < INITIAL_PEER_LAYER {
        // MTProto 1.0: 0..15 random padding bytes to a multiple of 16,
        // msg_key over the unpadded plaintext.
        let msg_key = media_codec::mtproto1_msg_key(&plaintext);
        let padding = (16 - plaintext.len() % 16) % 16;
        let start = plaintext.len();
        plaintext.resize(start + padding, 0);
        if padding > 0 {
            fill_random(&mut plaintext[start..]).map_err(|_| failed("random_unavailable"))?;
        }
        let (aes_key, aes_iv) = media_codec::mtproto1_aes_key_iv(&state.key, &msg_key, originator);
        (msg_key, aes_key, aes_iv)
    } else {
        // Padding: at least 12 random bytes, total a multiple of 16.
        let mut padding = 12 + (16 - (plaintext.len() + 12) % 16) % 16;
        if padding < 12 {
            padding += 16;
        }
        let start = plaintext.len();
        plaintext.resize(start + padding, 0);
        fill_random(&mut plaintext[start..]).map_err(|_| failed("random_unavailable"))?;
        let dir = direction(state.admin, true);
        let msg_key = message_key(&state.key, &plaintext, dir).map_err(|_| failed("msg_key"))?;
        let (aes_key, aes_iv) =
            message_aes_key_iv(&state.key, &msg_key, dir).map_err(|_| failed("aes_key_iv"))?;
        (msg_key, aes_key, aes_iv)
    };
    aes_ige_encrypt_in_place(&mut plaintext, &aes_key, &aes_iv)
        .map_err(|_| failed("aes_ige_encrypt"))?;
    let mut wire = Vec::with_capacity(24 + plaintext.len());
    wire.extend_from_slice(&state.key_fingerprint.to_le_bytes());
    wire.extend_from_slice(&msg_key);
    wire.extend_from_slice(&plaintext);
    Ok(wire)
}

#[derive(Debug)]
enum DecodedBody {
    Text {
        random_id: i64,
        ttl: i32,
        text: String,
        media: Option<SecretMediaDto>,
    },
    Service {
        random_id: i64,
        action: InternalAction,
    },
}

#[derive(Debug, Clone, Copy, PartialEq)]
enum KeyUsed {
    Current,
    Prev,
    IncomingExchange,
    OutgoingExchange,
}

#[derive(Debug)]
struct DecodedLayer {
    layer: i32,
    bare: bool,
    mtproto2: bool,
    in_seq_no: i32,
    out_seq_no: i32,
    body: DecodedBody,
    key_used: KeyUsed,
}

fn decrypt_payload(
    state: &SecretState,
    bytes: &[u8],
) -> Result<DecodedLayer, MtprotoError> {
    if bytes.len() < 24 + 32 || (bytes.len() - 24) % 16 != 0 {
        return Err(failed("payload_length_invalid"));
    }
    let fingerprint = i64::from_le_bytes(bytes[..8].try_into().unwrap());
    let mut candidates: Vec<(&[u8], KeyUsed)> = Vec::new();
    if fingerprint == state.key_fingerprint && !state.key.is_empty() {
        candidates.push((&state.key, KeyUsed::Current));
    }
    // The previous key is kept until the new key is proven in use and no
    // seq gap remains; there is no time-based expiry.
    if !state.prev_key.is_empty() && fingerprint == auth_key_id(&state.prev_key) {
        candidates.push((&state.prev_key, KeyUsed::Prev));
    }
    if let Some(exchange) = &state.incoming_exchange
        && !exchange.new_key.is_empty()
        && fingerprint == exchange.new_fingerprint
    {
        candidates.push((&exchange.new_key, KeyUsed::IncomingExchange));
    }
    if let Some(exchange) = &state.outgoing_exchange
        && !exchange.new_key.is_empty()
        && fingerprint == exchange.new_fingerprint
    {
        candidates.push((&exchange.new_key, KeyUsed::OutgoingExchange));
    }
    if candidates.is_empty() {
        return Err(failed("key_fingerprint_unknown"));
    }
    let msg_key: [u8; 16] = bytes[8..24].try_into().unwrap();
    let dir = direction(state.admin, false);
    // MTProto 1.0 is tried only while the peer layer is below 73 (or
    // still unknown) and no 2.0 payload has been seen; the msg_key
    // check decides, so a downgrade cannot be forced afterwards.
    let try_mtproto1 = !state.mtproto2_seen && (!state.peer_layer_known || state.peer_layer < 73);
    for (key, key_used) in candidates {
        for mtproto2 in [true, false] {
            if !mtproto2 && !try_mtproto1 {
                continue;
            }
            let (aes_key, aes_iv) = if mtproto2 {
                message_aes_key_iv(key, &msg_key, dir).map_err(|_| failed("aes_key_iv"))?
            } else {
                media_codec::mtproto1_aes_key_iv(key, &msg_key, !state.admin)
            };
            let mut plaintext = bytes[24..].to_vec();
            aes_ige_decrypt_in_place(&mut plaintext, &aes_key, &aes_iv)
                .map_err(|_| failed("aes_ige_decrypt"))?;
            if plaintext.len() < 4 {
                continue;
            }
            let length = i32::from_le_bytes(plaintext[..4].try_into().unwrap());
            if length <= 0 || 4 + length as usize > plaintext.len() {
                continue;
            }
            let padding = plaintext.len() - 4 - length as usize;
            let expected = if mtproto2 {
                if !(12..=1024).contains(&padding) {
                    continue;
                }
                message_key(key, &plaintext, dir).map_err(|_| failed("msg_key"))?
            } else {
                if padding > 15 {
                    continue;
                }
                media_codec::mtproto1_msg_key(&plaintext[..4 + length as usize])
            };
            if !constant_time_eq(&expected, &msg_key) {
                continue;
            }
            let raw = media_codec::decode_body(&plaintext[4..4 + length as usize])?;
            return Ok(DecodedLayer {
                layer: raw.layer,
                bare: raw.bare,
                mtproto2,
                in_seq_no: raw.in_seq_no,
                out_seq_no: raw.out_seq_no,
                body: raw.body,
                key_used,
            });
        }
    }
    Err(failed("msg_key_mismatch"))
}

/// Reserve one outgoing payload in state: seq_no is assigned and the
/// encrypted payload retained before any RPC. The app persists the
/// state, then flush transmits; a crash can only retransmit the same
/// payload, never reuse the seq_no for different content.
fn reserve_payload(
    state: &mut SecretState,
    body: &OutgoingBody,
    kind: &str,
) -> Result<i64, MtprotoError> {
    reserve_payload_with_file(state, body, kind, None)
}

fn reserve_payload_with_file(
    state: &mut SecretState,
    body: &OutgoingBody,
    kind: &str,
    file: Option<SentFile>,
) -> Result<i64, MtprotoError> {
    let random_id = match body {
        OutgoingBody::Text { random_id, .. } => *random_id,
        OutgoingBody::Service { random_id, .. } => *random_id,
    };
    let data = encrypt_payload(state, body, state.out_count * 2 + state.parity())?;
    state.sent.push(SentPayload {
        seq_no: state.out_count * 2 + state.parity(),
        random_id,
        data,
        service: matches!(body, OutgoingBody::Service { .. }),
        transmitted: false,
        kind: kind.into(),
        server_date: 0,
        file,
    });
    state.out_count += 1;
    state.messages_since_rekey += 1;
    state.outgoing_since_rekey += 1;
    trim_retained(state);
    Ok(random_id)
}

fn trim_retained(state: &mut SecretState) {
    // Only transmitted payloads may fall out of the retained window;
    // an untransmitted payload must survive until flush sends it.
    loop {
        let transmitted = state.sent.iter().filter(|sent| sent.transmitted).count();
        if transmitted <= MAX_RETAINED_SENT {
            return;
        }
        if let Some(position) = state.sent.iter().position(|sent| sent.transmitted) {
            state.sent.remove(position);
        } else {
            return;
        }
    }
}

/// Queue our NotifyLayer for the peer's format. A peer below layer 17
/// has no NotifyLayer action in its schema, so nothing is sent and the
/// peer layer counts as notified; a later layer upgrade re-queues it.
fn queue_notify_layer(state: &mut SecretState) {
    if (MIN_PEER_LAYER..17).contains(&state.peer_layer) {
        state.notified_layer = state.peer_layer;
        state.pending_notify_layer = false;
    } else if state.notified_layer != state.peer_layer {
        state.pending_notify_layer = true;
    }
}

fn reserve_service(
    state: &mut SecretState,
    action: InternalAction,
    kind: &str,
) -> Result<(), MtprotoError> {
    let is_notify = matches!(action, InternalAction::NotifyLayer(_));
    if is_notify && (MIN_PEER_LAYER..17).contains(&state.peer_layer) {
        state.notified_layer = state.peer_layer;
        state.pending_notify_layer = false;
        return Ok(());
    }
    let body = OutgoingBody::Service {
        random_id: random_i64()?,
        action,
    };
    reserve_payload(state, &body, kind)?;
    if is_notify {
        state.notified_layer = state.peer_layer;
    }
    Ok(())
}

fn transmit_payload(
    client: &mut ClientState,
    state: &SecretState,
    payload: &SentPayload,
) -> Result<(i32, Option<(i64, i64)>), MtprotoError> {
    let peer = input_chat(state);
    let sent: MessagesSentEncryptedMessage = if let Some(file) = &payload.file {
        // First transmit references the uploaded ciphertext; a Resend
        // after a successful transmit reuses the server-assigned
        // encryptedFile identity instead of the consumed upload.
        let input_file = if file.sent_file_id != 0 {
            InputEncryptedFile::InputEncryptedFile(InputEncryptedFileConstructor {
                id: file.sent_file_id,
                access_hash: file.sent_access_hash,
            })
        } else {
            InputEncryptedFile::InputEncryptedFileUploaded(
                InputEncryptedFileUploadedConstructor {
                    id: file.upload_id,
                    parts: file.parts,
                    md5_checksum: file.md5_checksum.clone(),
                    key_fingerprint: file.key_fingerprint,
                },
            )
        };
        call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesSendEncryptedFileRequest {
                    flags: 0,
                    silent: None,
                    peer: Box::new(peer.clone()),
                    random_id: payload.random_id,
                    data: payload.data.clone(),
                    file: Box::new(input_file.clone()),
                },
            )
        })?
    } else if payload.service {
        call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesSendEncryptedServiceRequest {
                    peer: Box::new(peer.clone()),
                    random_id: payload.random_id,
                    data: payload.data.clone(),
                },
            )
        })?
    } else {
        call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesSendEncryptedRequest {
                    flags: 0,
                    silent: None,
                    peer: Box::new(peer.clone()),
                    random_id: payload.random_id,
                    data: payload.data.clone(),
                },
            )
        })?
    };
    Ok(match sent {
        MessagesSentEncryptedMessage::MessagesSentEncryptedMessage(m) => (m.date, None),
        MessagesSentEncryptedMessage::MessagesSentEncryptedFile(m) => {
            let identity = match m.file.as_ref() {
                mono_proto::latest::api::EncryptedFile::EncryptedFile(f) => {
                    Some((f.id, f.access_hash))
                }
                mono_proto::latest::api::EncryptedFile::EncryptedFileEmpty(_) => None,
            };
            (m.date, identity)
        }
    })
}

/// Start rekeying when due, using the initial DH parameters of this
/// chat. Only reserves the RequestKey payload; flush transmits it after
/// the state is durable.
fn maybe_start_rekey(state: &mut SecretState) -> Result<(), MtprotoError> {
    let due = state.messages_since_rekey > REKEY_AFTER_MESSAGES
        || (state.outgoing_since_rekey > 0
            && state.key_created_at > 0
            && now_seconds() - state.key_created_at >= REKEY_AFTER_SECONDS);
    if !due
        || state.peer_layer < 20
        || state.outgoing_exchange.is_some()
        || state.incoming_exchange.is_some()
        || !state.waiting.is_empty()
    {
        return Ok(());
    }
    let (secret, g_a) = generate_secret(state.dh_g, &state.dh_p, &[0_u8; 256])?;
    let exchange_id = random_i64()?;
    state.outgoing_exchange = Some(Exchange {
        exchange_id,
        secret,
        new_key: Vec::new(),
        new_fingerprint: 0,
    });
    state.pending_request_key = true;
    reserve_service(
        state,
        InternalAction::RequestKey(exchange_id, g_a),
        "request_key",
    )?;
    state.pending_request_key = false;
    Ok(())
}

/// Reserve an outgoing text payload. The app persists the returned
/// state, then flush transmits it; the seq_no can never be reused for
/// different text after a crash.
pub fn send_secret_text(
    _handle: u64,
    state_json: String,
    text: String,
    ttl_seconds: i32,
) -> Result<SecretSendResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "active" {
        return Err(failed(&format!("send_not_active_{}", state.status)));
    }
    if text.trim().is_empty() {
        return Err(failed("send_empty_text"));
    }
    let ttl = if ttl_seconds >= 0 {
        ttl_seconds
    } else {
        state.ttl_seconds
    };
    let random_id = random_i64()?;
    let send_result = (|| -> Result<(), MtprotoError> {
        maybe_start_rekey(&mut state)?;
        reserve_payload(
            &mut state,
            &OutgoingBody::Text {
                random_id,
                ttl,
                text: text.clone(),
                media: None,
            },
            "text",
        )?;
        Ok(())
    })();
    Ok(SecretSendResultDto {
        state_json: state.to_json()?,
        random_id,
        date: 0,
        error: match send_result {
            Ok(()) => String::new(),
            Err(error) => error.to_string(),
        },
        media: None,
    })
}

fn bool_ok(result: Bool, name: &str) -> Result<(), MtprotoError> {
    match result {
        Bool::BoolTrue(_) => Ok(()),
        Bool::BoolFalse(_) => Err(failed(name)),
    }
}

/// Upload ciphertext in `upload.saveFilePart` pieces (big-file pieces
/// above 10 MB) and return the `inputEncryptedFileUploaded` identity.
fn upload_encrypted_file(
    client: &mut ClientState,
    ciphertext: &[u8],
    key_fingerprint: i32,
) -> Result<SentFile, MtprotoError> {
    let upload_id = random_i64()?;
    let parts = ciphertext.len().div_ceil(FILE_PART_SIZE) as i32;
    let big = ciphertext.len() > BIG_FILE_THRESHOLD;
    for part in 0..parts {
        let start = part as usize * FILE_PART_SIZE;
        let end = (start + FILE_PART_SIZE).min(ciphertext.len());
        let bytes = ciphertext[start..end].to_vec();
        let result: Bool = call_with_migrate(client, |client| {
            if big {
                invoke_api(
                    &mut client.snapshot,
                    client.api_id,
                    UploadSaveBigFilePartRequest {
                        file_id: upload_id,
                        file_part: part,
                        file_total_parts: parts,
                        bytes: bytes.clone(),
                    },
                )
            } else {
                invoke_api(
                    &mut client.snapshot,
                    client.api_id,
                    UploadSaveFilePartRequest {
                        file_id: upload_id,
                        file_part: part,
                        bytes: bytes.clone(),
                    },
                )
            }
        })?;
        bool_ok(result, "media_upload_part_rejected")?;
    }
    Ok(SentFile {
        upload_id,
        parts,
        md5_checksum: if big {
            String::new()
        } else {
            media_codec::md5_hex(ciphertext)
        },
        key_fingerprint,
        sent_file_id: 0,
        sent_access_hash: 0,
    })
}

/// Put the caption where the peer's schema can carry it. Photo, video
/// and document gain a media caption field at layer 45; below that the
/// caption rides the message text. `decryptedMessageMediaAudio` has no
/// caption field at any layer, so audio always rides the text.
fn place_caption(
    peer_layer: i32,
    mut media: SecretMediaDto,
    caption: String,
) -> (String, SecretMediaDto) {
    if peer_layer >= 45 && media.kind != "audio" {
        media.caption = caption;
        (String::new(), media)
    } else {
        media.caption = String::new();
        (caption, media)
    }
}

/// Encrypt and upload one media file, then reserve its secret payload
/// (the one-time file key/iv travel inside the encrypted message).
/// The app persists the returned state, then flush transmits
/// `messages.sendEncryptedFile`.
pub fn send_secret_media(
    handle: u64,
    state_json: String,
    mut media: SecretMediaDto,
    file_path: String,
    caption: String,
    ttl_seconds: i32,
) -> Result<SecretSendResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "active" {
        return Err(failed(&format!("send_not_active_{}", state.status)));
    }
    if !matches!(media.kind.as_str(), "photo" | "video" | "document" | "audio") {
        return Err(failed("media_kind_unknown"));
    }
    if state.peer_layer < MIN_PEER_LAYER {
        return Err(failed("peer_layer_below_minimum"));
    }
    let plaintext = std::fs::read(&file_path).map_err(|_| failed("media_file_unreadable"))?;
    if plaintext.is_empty() {
        return Err(failed("media_file_empty"));
    }
    if state.peer_layer < 143 && plaintext.len() > i32::MAX as usize {
        return Err(failed("media_too_large_for_peer_layer"));
    }
    media.size = plaintext.len() as i64;
    let (ciphertext, key, iv) = media_codec::encrypt_file(&plaintext)?;
    let fingerprint = media_codec::file_key_fingerprint(&key, &iv);
    let sent_file = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        upload_encrypted_file(client, &ciphertext, fingerprint)
    })?;
    media.key = key;
    media.iv = iv;
    let (text, media) = place_caption(state.peer_layer, media, caption);
    let ttl = if ttl_seconds >= 0 {
        ttl_seconds
    } else {
        state.ttl_seconds
    };
    let random_id = random_i64()?;
    let send_result = (|| -> Result<(), MtprotoError> {
        maybe_start_rekey(&mut state)?;
        reserve_payload_with_file(
            &mut state,
            &OutgoingBody::Text {
                random_id,
                ttl,
                text: text.clone(),
                media: Some(media.clone()),
            },
            "media",
            Some(sent_file),
        )?;
        Ok(())
    })();
    Ok(SecretSendResultDto {
        state_json: state.to_json()?,
        random_id,
        date: 0,
        error: match send_result {
            Ok(()) => String::new(),
            Err(error) => error.to_string(),
        },
        media: Some(media),
    })
}

/// Resolve a sticker document from its set and reserve it as
/// `decryptedMessageMediaExternalDocument` (no file upload; the peer
/// downloads the public document by id/access_hash).
pub fn send_secret_sticker(
    handle: u64,
    state_json: String,
    set_id: i64,
    set_access_hash: i64,
    document_id: i64,
    ttl_seconds: i32,
) -> Result<SecretSendResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "active" {
        return Err(failed(&format!("send_not_active_{}", state.status)));
    }
    if state.peer_layer < 23 {
        return Err(failed("media_sticker_unsupported_at_peer_layer"));
    }
    let media = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        let response: MessagesStickerSet = call_with_migrate(client, |client| {
            invoke_api(
                &mut client.snapshot,
                client.api_id,
                MessagesGetStickerSetRequest {
                    stickerset: Box::new(InputStickerSet::InputStickerSetId(
                        InputStickerSetIdConstructor {
                            id: set_id,
                            access_hash: set_access_hash,
                        },
                    )),
                    hash: 0,
                },
            )
        })?;
        let MessagesStickerSet::MessagesStickerSet(body) = response else {
            return Err(failed("sticker_set_not_modified"));
        };
        let Vector::Vector(documents) = *body.documents;
        let document = documents
            .field_1
            .iter()
            .find_map(|doc| match doc.as_ref() {
                Document::Document(d) if d.id == document_id => Some(d),
                _ => None,
            })
            .ok_or_else(|| failed("sticker_document_not_found"))?;
        let mut media = SecretMediaDto {
            kind: "external_document".into(),
            mime_type: document.mime_type.clone(),
            size: document.size,
            external_id: document.id,
            external_access_hash: document.access_hash,
            external_dc_id: document.dc_id,
            external_date: document.date,
            sticker_set_short_name: match body.set.as_ref() {
                mono_proto::latest::api::StickerSet::StickerSet(set) => set.short_name.clone(),
            },
            ..Default::default()
        };
        if let Some(thumbs) = &document.thumbs {
            let Vector::Vector(thumbs) = thumbs.as_ref();
            for thumb in &thumbs.field_1 {
                if let PhotoSize::PhotoCachedSize(cached) = thumb.as_ref() {
                    media.thumb = cached.bytes.clone();
                    media.thumb_w = cached.w;
                    media.thumb_h = cached.h;
                    break;
                }
            }
        }
        let Vector::Vector(attributes) = document.attributes.as_ref();
        for attribute in &attributes.field_1 {
            match attribute.as_ref() {
                mono_proto::latest::api::DocumentAttribute::DocumentAttributeSticker(a) => {
                    media.alt = a.alt.clone();
                }
                mono_proto::latest::api::DocumentAttribute::DocumentAttributeImageSize(a) => {
                    media.width = a.w;
                    media.height = a.h;
                }
                mono_proto::latest::api::DocumentAttribute::DocumentAttributeAnimated(_) => {
                    media.animated = true;
                }
                _ => {}
            }
        }
        Ok(media)
    })?;
    let ttl = if ttl_seconds >= 0 {
        ttl_seconds
    } else {
        state.ttl_seconds
    };
    let random_id = random_i64()?;
    let send_result = (|| -> Result<(), MtprotoError> {
        maybe_start_rekey(&mut state)?;
        reserve_payload(
            &mut state,
            &OutgoingBody::Text {
                random_id,
                ttl,
                text: String::new(),
                media: Some(media.clone()),
            },
            "media",
        )?;
        Ok(())
    })();
    Ok(SecretSendResultDto {
        state_json: state.to_json()?,
        random_id,
        date: 0,
        error: match send_result {
            Ok(()) => String::new(),
            Err(error) => error.to_string(),
        },
        media: Some(media),
    })
}

/// Target DC of a `FILE_MIGRATE_<dc>` error, in either the normalised
/// form `invoke_api` returns or the raw `RPC 303:` form.
fn file_migrate_dc(error: &MtprotoError) -> Option<i32> {
    let MtprotoError::Message(message) = error else {
        return None;
    };
    let rest = message.split("FILE_MIGRATE_").nth(1)?;
    let digits: String = rest.chars().take_while(|c| c.is_ascii_digit()).collect();
    digits.parse::<i32>().ok().filter(|dc| *dc > 0)
}

/// Download `upload.getFile` parts from the DC that holds the file.
/// `dc_id` is the file's own DC (0 when unknown, so start at home); a
/// foreign DC gets its own lane snapshot through
/// export/importAuthorization and its own transport slot, so the home
/// session never moves. `FILE_MIGRATE_<dc>` moves only this lane and
/// retries the same offset at the named DC.
fn download_file_bytes(
    client: &mut ClientState,
    location: InputFileLocation,
    expected_size: i64,
    dc_id: i32,
) -> Result<Vec<u8>, MtprotoError> {
    let mut output = Vec::new();
    let mut target_dc = dc_id;
    let mut lane: Option<Snapshot> = None;
    let mut lane_transport: Option<LiveTransport> = None;
    let mut migrations = 0;
    let mut auth_retried_dc = 0;
    loop {
        let offset = output.len() as i64;
        let chunk = loop {
            if lane.is_none() && target_dc > 0 && target_dc != client.snapshot.dc_id {
                lane = Some(with_live_transport(&mut lane_transport, || {
                    copy_authorization_to_dc(client, target_dc)
                })?);
            }
            let request = UploadGetFileRequest {
                flags: 0,
                precise: None,
                cdn_supported: None,
                location: Box::new(location.clone()),
                offset,
                limit: FILE_PART_SIZE as i32,
            };
            let result: Result<UploadFile, MtprotoError> = match lane.as_mut() {
                Some(snapshot) => {
                    let api_id = client.api_id;
                    with_live_transport(&mut lane_transport, || {
                        invoke_api(snapshot, api_id, request)
                    })
                }
                None => call_with_migrate(client, |client| {
                    invoke_api(&mut client.snapshot, client.api_id, request.clone())
                }),
            };
            match result {
                Ok(UploadFile::UploadFile(file)) => break file.bytes,
                Ok(UploadFile::UploadFileCdnRedirect(_)) => {
                    return Err(failed("media_cdn_redirect_unsupported"));
                }
                Err(error) => {
                    if let Some(dc) = file_migrate_dc(&error) {
                        if migrations >= 3 {
                            return Err(error);
                        }
                        migrations += 1;
                        target_dc = dc;
                        lane = None;
                        lane_transport = None;
                        continue;
                    }
                    // A cached foreign-DC auth key the server no longer
                    // accepts: evict it and re-export once for that DC.
                    if lane.is_some()
                        && auth_retried_dc != target_dc
                        && is_foreign_auth_key_failure(&error)
                    {
                        auth_retried_dc = target_dc;
                        client.dc_auth_keys.remove(&target_dc);
                        lane = None;
                        lane_transport = None;
                        continue;
                    }
                    return Err(error);
                }
            }
        };
        if chunk.is_empty() {
            break;
        }
        output.extend_from_slice(&chunk);
        if expected_size > 0 && output.len() as i64 >= expected_size {
            break;
        }
        if chunk.len() < FILE_PART_SIZE {
            break;
        }
    }
    Ok(output)
}

fn write_download(dest_path: &str, bytes: &[u8]) -> Result<i64, MtprotoError> {
    if let Some(parent) = std::path::Path::new(dest_path).parent() {
        std::fs::create_dir_all(parent).map_err(|_| failed("media_download_write_failed"))?;
    }
    std::fs::write(dest_path, bytes).map_err(|_| failed("media_download_write_failed"))?;
    Ok(bytes.len() as i64)
}

/// Download an attached encrypted file (`inputEncryptedFileLocation`),
/// verify its key fingerprint against the key/iv from inside the
/// secret message, decrypt, and write the plaintext to `dest_path`.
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
    if media_codec::file_key_fingerprint(&key, &iv) != file_key_fingerprint {
        return Err(failed("media_file_fingerprint_mismatch"));
    }
    let ciphertext = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        download_file_bytes(
            client,
            InputFileLocation::InputEncryptedFileLocation(
                InputEncryptedFileLocationConstructor {
                    id: file_id,
                    access_hash: file_access_hash,
                },
            ),
            file_size,
            file_dc_id,
        )
    })?;
    let plaintext = media_codec::decrypt_file(&ciphertext, &key, &iv, size)?;
    write_download(&dest_path, &plaintext)
}

/// Download an external document (sticker) by id/access_hash. The
/// secret-chat schema carries no file_reference, so an expired
/// reference surfaces as the server's named error.
pub fn download_secret_external(
    handle: u64,
    document_id: i64,
    access_hash: i64,
    dc_id: i32,
    size: i64,
    dest_path: String,
) -> Result<i64, MtprotoError> {
    let bytes = with_interactive_client_mut(handle, |client| {
        ensure_ready(client)?;
        download_file_bytes(
            client,
            InputFileLocation::InputDocumentFileLocation(
                InputDocumentFileLocationConstructor {
                    id: document_id,
                    access_hash,
                    file_reference: Vec::new(),
                    thumb_size: String::new(),
                },
            ),
            size,
            dc_id,
        )
    })?;
    if size > 0 && bytes.len() as i64 != size {
        return Err(failed("media_file_size_invalid"));
    }
    write_download(&dest_path, &bytes)
}

pub fn set_secret_ttl(
    _handle: u64,
    state_json: String,
    ttl_seconds: i32,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "active" || ttl_seconds < 0 {
        return Err(failed("set_ttl_not_active"));
    }
    match reserve_service(&mut state, InternalAction::SetTtl(ttl_seconds), "set_ttl") {
        Ok(()) => {
            state.ttl_seconds = ttl_seconds;
            result(&state)
        }
        Err(error) => result_with_error(&state, error.to_string()),
    }
}

/// Mark the encrypted history read on the server and queue a
/// decryptedMessageActionReadMessages service payload with the random
/// ids of incoming messages not yet read-acked. The payload is only
/// reserved here; the app persists, then flush transmits it.
pub fn read_secret_history(
    handle: u64,
    state_json: String,
    max_date: i32,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.status != "active" {
        return result(&state);
    }
    let effective_max_date = max_date.max(state.last_incoming_date);
    if effective_max_date > 0 {
        with_interactive_client_mut(handle, |client| {
            ensure_ready(client)?;
            let _: Bool = call_with_migrate(client, |client| {
                invoke_api(
                    &mut client.snapshot,
                    client.api_id,
                    MessagesReadEncryptedHistoryRequest {
                        peer: Box::new(input_chat(&state)),
                        max_date: effective_max_date,
                    },
                )
            })?;
            Ok(())
        })?;
    }
    if !state.unread_random_ids.is_empty() {
        let ids = std::mem::take(&mut state.unread_random_ids);
        state.pending_read_ids.extend(ids);
        let pending = state.pending_read_ids.clone();
        match reserve_service(&mut state, InternalAction::ReadMessages(pending), "read_messages")
        {
            Ok(()) => state.pending_read_ids = Vec::new(),
            Err(error) => return result_with_error(&state, error.to_string()),
        }
    }
    result(&state)
}

fn switch_key(state: &mut SecretState, new_key: Vec<u8>, fingerprint: i64) {
    state.prev_key = std::mem::replace(&mut state.key, new_key);
    state.prev_key_expires_at = 0;
    state.new_key_seen = false;
    state.key_fingerprint = fingerprint;
    state.key_created_at = now_seconds();
    state.messages_since_rekey = 0;
    state.outgoing_since_rekey = 0;
    state.outgoing_exchange = None;
    state.incoming_exchange = None;
    state.pending_commit = false;
    state.pending_accept_g_b = Vec::new();
    state.pending_request_key = false;
}

/// Abort the whole secret chat per protocol: local state is discarded
/// and the discard RPC is queued as pending abort for flush after the
/// app persists this state.
fn abort_chat(state: &mut SecretState) {
    state.status = "discarded".into();
    state.key = Vec::new();
    state.prev_key = Vec::new();
    state.pending_notify_layer = false;
    state.pending_commit = false;
    state.pending_accept_g_b = Vec::new();
    state.pending_request_key = false;
    state.pending_abort = true;
    state.pending_abort_delete_history = false;
    state.pending_abort_keys = Vec::new();
    state.pending_noop = false;
    state.outgoing_exchange = None;
    state.incoming_exchange = None;
    state.waiting = Vec::new();
    state.unread_random_ids = Vec::new();
    state.pending_secret = Vec::new();
}

fn process_result(
    state: &SecretState,
    messages: Vec<SecretPlainMessageDto>,
    error: String,
) -> Result<SecretProcessResultDto, MtprotoError> {
    Ok(SecretProcessResultDto {
        state_json: state.to_json()?,
        message: messages.first().cloned(),
        messages,
        fingerprint_hex: state.fingerprint_hex(),
        error,
    })
}

fn validate_parity(state: &SecretState, layer: &DecodedLayer) -> Result<(), String> {
    if layer.out_seq_no < 0 || layer.out_seq_no % 2 != state.peer_parity() {
        return Err("SECRET_CHAT_FAILED:seq_parity_invalid".into());
    }
    if layer.in_seq_no < 0 || layer.in_seq_no % 2 != state.parity() {
        return Err("SECRET_CHAT_FAILED:in_seq_parity_invalid".into());
    }
    Ok(())
}

fn validate_in_seq(state: &SecretState, layer: &DecodedLayer) -> Result<(), String> {
    let ack_raw = (layer.in_seq_no - state.parity()) / 2;
    if ack_raw > state.out_count {
        return Err("SECRET_CHAT_FAILED:in_seq_ahead_of_sent".into());
    }
    if ack_raw < state.peer_ack_raw {
        return Err("SECRET_CHAT_FAILED:in_seq_regressed".into());
    }
    Ok(())
}

fn validate_seq(state: &SecretState, layer: &DecodedLayer) -> Result<(), String> {
    validate_parity(state, layer)?;
    validate_in_seq(state, layer)
}

/// Queue a Resend request for the current hole if one is not already
/// outstanding for it. Returns a named error when reserving fails, in
/// which case flush retries from the waiting queue.
fn queue_resend_request(state: &mut SecretState, error: &mut String) {
    if state.waiting.is_empty() || state.status != "active" || state.peer_layer < 17 {
        return;
    }
    let expected_seq = state.in_count * 2 + state.peer_parity();
    let Some(first) = state.waiting.first() else {
        return;
    };
    if first.seq_no <= expected_seq || state.resend_requested_for == expected_seq {
        return;
    }
    let end_seq_no = first.seq_no - 2;
    state.resend_requested_for = expected_seq;
    if let Err(reserve_error) = reserve_service(
        state,
        InternalAction::Resend(expected_seq, end_seq_no),
        "resend_request",
    ) {
        state.resend_requested_for = -1;
        if error.is_empty() {
            *error = reserve_error.to_string();
        }
    }
}

/// Decrypt and apply one incoming encrypted message. Outgoing service
/// payloads are only reserved in state; the app persists the state and
/// flush transmits them. Messages ahead of a seq gap wait in the
/// persisted queue; a Resend action is handled immediately even ahead
/// of a gap, then only advances the counter when the gap fills.
pub fn process_secret_message(
    _handle: u64,
    state_json: String,
    incoming: SecretEncryptedMessageDto,
) -> Result<SecretProcessResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if incoming.chat_id != state.chat_id {
        return Err(failed("process_chat_mismatch"));
    }
    if state.status != "active" {
        return process_result(
            &state,
            Vec::new(),
            format!("SECRET_CHAT_FAILED:process_not_active_{}", state.status),
        );
    }
    let layer = match decrypt_payload(&state, &incoming.bytes) {
        Ok(layer) => layer,
        Err(error) => {
            return process_result(&state, Vec::new(), error.to_string());
        }
    };
    // Bare layer-8 payloads carry no seq numbers; ordering and parity
    // rules start with the layer-17 wrapper.
    if !layer.bare {
        // Parity violations abort the chat immediately per protocol.
        if let Err(error) = validate_parity(&state, &layer) {
            abort_chat(&mut state);
            return process_result(&state, Vec::new(), error);
        }
    }
    let expected_seq = state.in_count * 2 + state.peer_parity();
    if !layer.bare && layer.out_seq_no < expected_seq {
        // Repeated message: drop without checking its contents.
        return process_result(
            &state,
            Vec::new(),
            "SECRET_CHAT_FAILED:duplicate_seq_no".into(),
        );
    }
    if !layer.bare {
        if let Err(error) = validate_in_seq(&state, &layer) {
            abort_chat(&mut state);
            return process_result(&state, Vec::new(), error);
        }
    }
    let mut error = String::new();
    if !layer.bare && layer.out_seq_no > expected_seq {
        if state.waiting.iter().any(|held| held.seq_no == layer.out_seq_no) {
            return process_result(
                &state,
                Vec::new(),
                "SECRET_CHAT_FAILED:seq_gap_resend_requested".into(),
            );
        }
        if state.waiting.len() >= MAX_WAITING {
            abort_chat(&mut state);
            return process_result(
                &state,
                Vec::new(),
                "SECRET_CHAT_FAILED:seq_gap_waiting_full".into(),
            );
        }
        let mut handled = false;
        if let DecodedBody::Service { action, .. } = &layer.body {
            if let InternalAction::Resend(start_seq_no, end_seq_no) = action {
                // Concurrent-gap rule: answer Resend immediately, even
                // though its own seq is ahead of our gap.
                let action = InternalAction::Resend(*start_seq_no, *end_seq_no);
                handle_action(&mut state, action, &mut error);
                handled = true;
            }
        }
        if state.status == "active" {
            state.waiting.push(WaitingMessage {
                seq_no: layer.out_seq_no,
                random_id: incoming.random_id,
                date: incoming.date,
                bytes: incoming.bytes.clone(),
                file_id: incoming.file_id,
                file_access_hash: incoming.file_access_hash,
                file_size: incoming.file_size,
                file_dc_id: incoming.file_dc_id,
                file_key_fingerprint: incoming.file_key_fingerprint,
                handled,
            });
            state.waiting.sort_by_key(|held| held.seq_no);
            if error.is_empty() {
                error = "SECRET_CHAT_FAILED:seq_gap_resend_requested".into();
            }
            queue_resend_request(&mut state, &mut error);
        }
        return process_result(&state, Vec::new(), error);
    }
    let mut plains: Vec<SecretPlainMessageDto> = Vec::new();
    let incoming_file = (
        incoming.file_id,
        incoming.file_access_hash,
        incoming.file_size,
        incoming.file_dc_id,
        incoming.file_key_fingerprint,
    );
    let mut current = Some((layer, incoming.date, incoming_file, false));
    while let Some((layer, date, file, handled)) = current.take() {
        if !layer.bare {
            state.peer_ack_raw = (layer.in_seq_no - state.parity()) / 2;
        }
        state.in_count += 1;
        state.last_incoming_date = state.last_incoming_date.max(date);
        if layer.layer > MY_LAYER && error.is_empty() {
            error = "SECRET_CHAT_FAILED:peer_layer_newer_than_supported".into();
        }
        if layer.mtproto2 || layer.layer >= 73 {
            state.mtproto2_seen = true;
        }
        // The first real layer information replaces the initial 46
        // assumption even when lower; afterwards it is monotone.
        if !state.peer_layer_known {
            state.peer_layer = layer.layer;
            state.peer_layer_known = true;
        } else {
            state.peer_layer = state.peer_layer.max(layer.layer);
        }
        // Our layer must be (re)notified in the peer's own format.
        queue_notify_layer(&mut state);
        if layer.key_used == KeyUsed::IncomingExchange {
            // First message under the new key before CommitKey: switch
            // now and answer Noop so the peer can discard the old key.
            if let Some(exchange) = state.incoming_exchange.take() {
                switch_key(&mut state, exchange.new_key, exchange.new_fingerprint);
                state.new_key_seen = true;
                state.pending_noop = true;
                if reserve_service(&mut state, InternalAction::Noop, "noop").is_ok() {
                    state.pending_noop = false;
                }
            }
        } else if layer.key_used == KeyUsed::Current && !state.prev_key.is_empty() {
            state.new_key_seen = true;
        }
        state.messages_since_rekey += 1;
        match layer.body {
            DecodedBody::Text {
                random_id,
                ttl,
                text,
                media,
            } => {
                if !state.unread_random_ids.contains(&random_id) {
                    state.unread_random_ids.push(random_id);
                }
                let needs_file = media.as_ref().is_some_and(|m| {
                    matches!(m.kind.as_str(), "photo" | "video" | "document" | "audio")
                });
                if needs_file && file.0 == 0 && error.is_empty() {
                    error = "SECRET_CHAT_FAILED:media_file_missing".into();
                }
                if media.is_none() && file.0 != 0 && error.is_empty() {
                    error = "SECRET_CHAT_FAILED:media_missing_for_file".into();
                }
                plains.push(SecretPlainMessageDto {
                    random_id,
                    text,
                    ttl_seconds: ttl,
                    date,
                    service_action: String::new(),
                    service_ttl_seconds: 0,
                    media,
                    file_id: file.0,
                    file_access_hash: file.1,
                    file_size: file.2,
                    file_dc_id: file.3,
                    file_key_fingerprint: file.4,
                });
            }
            DecodedBody::Service { random_id, action } => {
                let (action_name, service_ttl) = if handled {
                    ("resend".into(), 0)
                } else {
                    handle_action(&mut state, action, &mut error)
                };
                plains.push(SecretPlainMessageDto {
                    random_id,
                    text: String::new(),
                    ttl_seconds: 0,
                    date,
                    service_action: action_name,
                    service_ttl_seconds: service_ttl,
                    media: None,
                    file_id: 0,
                    file_access_hash: 0,
                    file_size: 0,
                    file_dc_id: 0,
                    file_key_fingerprint: 0,
                });
            }
        }
        if state.status != "active" {
            break;
        }
        let next_expected = state.in_count * 2 + state.peer_parity();
        if let Some(position) = state
            .waiting
            .iter()
            .position(|held| held.seq_no == next_expected)
        {
            let held = state.waiting.remove(position);
            match decrypt_payload(&state, &held.bytes) {
                Ok(next_layer) => match validate_seq(&state, &next_layer) {
                    Ok(()) => {
                        current = Some((
                            next_layer,
                            held.date,
                            (
                                held.file_id,
                                held.file_access_hash,
                                held.file_size,
                                held.file_dc_id,
                                held.file_key_fingerprint,
                            ),
                            held.handled,
                        ));
                    }
                    Err(validation_error) => {
                        // A waiting message that fails validation aborts
                        // the chat by name; it never vanishes silently.
                        abort_chat(&mut state);
                        error = validation_error;
                    }
                },
                Err(decode_error) => {
                    abort_chat(&mut state);
                    error = decode_error.to_string();
                }
            }
        }
    }
    if state.status == "active" {
        if state.waiting.is_empty() {
            state.resend_requested_for = -1;
        } else {
            // A second hole behind the first gets its own Resend request.
            if error.is_empty() {
                error = "SECRET_CHAT_FAILED:seq_gap_resend_requested".into();
            }
            queue_resend_request(&mut state, &mut error);
        }
        if !state.prev_key.is_empty() && state.new_key_seen && state.waiting.is_empty() {
            state.prev_key = Vec::new();
            state.new_key_seen = false;
        }
        if let Err(rekey_error) = maybe_start_rekey(&mut state) {
            if error.is_empty() {
                error = rekey_error.to_string();
            }
        }
    }
    process_result(&state, plains, error)
}

/// Transmit reserved payloads and pending actions. The app calls this
/// only after the state carrying them is durably saved. Legacy pending
/// flags without a reserved payload are first materialised into
/// payloads and returned untransmitted, so the app persists them
/// before the next flush sends anything.
pub fn flush_secret_pending(
    handle: u64,
    state_json: String,
) -> Result<SecretChatResultDto, MtprotoError> {
    let mut state = SecretState::from_json(&state_json)?;
    if state.pending_abort {
        return match discard_rpc(handle, state.chat_id, state.pending_abort_delete_history) {
            Ok(()) => {
                state.pending_abort = false;
                result(&state)
            }
            Err(error) => result_with_error(&state, error.to_string()),
        };
    }
    if state.status != "active" {
        return result(&state);
    }
    let has_untransmitted = state.sent.iter().any(|sent| !sent.transmitted);
    if has_untransmitted {
        let send_result = with_interactive_client_mut(handle, |client| {
            ensure_ready(client)?;
            let mut index = 0;
            while index < state.sent.len() {
                if state.sent[index].transmitted {
                    index += 1;
                    continue;
                }
                let payload = state.sent[index].clone();
                let (server_date, file_identity) =
                    transmit_payload(client, &state, &payload)?;
                state.sent[index].transmitted = true;
                if server_date > 0 {
                    state.sent[index].server_date = server_date;
                }
                if let (Some(sent_file), Some((file_id, access_hash))) =
                    (&mut state.sent[index].file, file_identity)
                {
                    sent_file.sent_file_id = file_id;
                    sent_file.sent_access_hash = access_hash;
                }
                if payload.kind == "commit_key" {
                    if let Some(exchange) = state.outgoing_exchange.take() {
                        switch_key(&mut state, exchange.new_key, exchange.new_fingerprint);
                    }
                }
                index += 1;
            }
            Ok(())
        });
        return match send_result {
            Ok(()) => result(&state),
            Err(error) => result_with_error(&state, error.to_string()),
        };
    }
    // Materialise legacy pending flags into reserved payloads.
    let mut materialised = false;
    if state.pending_request_key {
        if let Some(exchange) = &state.outgoing_exchange {
            let prime = BigUint::from_bytes_be(&state.dh_p);
            let generator = BigUint::from(
                u32::try_from(state.dh_g).map_err(|_| failed("dh_generator_invalid"))?,
            );
            let secret = BigUint::from_bytes_be(&exchange.secret);
            let action = InternalAction::RequestKey(
                exchange.exchange_id,
                pad256(&generator.modpow(&secret, &prime)),
            );
            reserve_service(&mut state, action, "request_key")?;
            state.pending_request_key = false;
            materialised = true;
        } else {
            state.pending_request_key = false;
        }
    }
    if !state.pending_accept_g_b.is_empty() {
        if let Some(exchange) = &state.incoming_exchange {
            let action = InternalAction::AcceptKey(
                exchange.exchange_id,
                state.pending_accept_g_b.clone(),
                exchange.new_fingerprint,
            );
            reserve_service(&mut state, action, "accept_key")?;
            state.pending_accept_g_b = Vec::new();
            materialised = true;
        } else {
            state.pending_accept_g_b = Vec::new();
        }
    }
    if state.pending_commit {
        if let Some(exchange) = &state.outgoing_exchange {
            let action =
                InternalAction::CommitKey(exchange.exchange_id, exchange.new_fingerprint);
            reserve_service(&mut state, action, "commit_key")?;
            state.pending_commit = false;
            materialised = true;
        } else {
            state.pending_commit = false;
        }
    }
    if !state.pending_abort_keys.is_empty() {
        let ids = std::mem::take(&mut state.pending_abort_keys);
        for exchange_id in ids {
            reserve_service(&mut state, InternalAction::AbortKey(exchange_id), "abort_key")?;
        }
        materialised = true;
    }
    if !state.pending_read_ids.is_empty() {
        let ids = std::mem::take(&mut state.pending_read_ids);
        reserve_service(&mut state, InternalAction::ReadMessages(ids), "read_messages")?;
        materialised = true;
    }
    if state.pending_noop {
        reserve_service(&mut state, InternalAction::Noop, "noop")?;
        state.pending_noop = false;
        materialised = true;
    }
    if state.pending_notify_layer {
        reserve_service(&mut state, notify_layer_action(), "notify_layer")?;
        state.pending_notify_layer = false;
        materialised = true;
    }
    if !state.waiting.is_empty() && state.resend_requested_for < 0 {
        let mut error = String::new();
        queue_resend_request(&mut state, &mut error);
        if !error.is_empty() {
            return result_with_error(&state, error);
        }
        materialised = true;
    }
    let _ = materialised;
    result(&state)
}

/// Reserve an AbortKey payload, keeping the exchange id pending for
/// flush retry when reserving fails.
fn queue_abort_key(state: &mut SecretState, exchange_id: i64, error: &mut String) {
    if !state.pending_abort_keys.contains(&exchange_id) {
        state.pending_abort_keys.push(exchange_id);
    }
    if reserve_service(state, InternalAction::AbortKey(exchange_id), "abort_key").is_ok() {
        state.pending_abort_keys.retain(|id| *id != exchange_id);
    } else if error.is_empty() {
        *error = "SECRET_CHAT_FAILED:abort_key_queue_failed".into();
    }
}

/// Accept a peer RequestKey: derive the new key and reserve AcceptKey.
fn accept_request_key(
    state: &mut SecretState,
    exchange_id: i64,
    g_a: &[u8],
    reused_secret: Option<Vec<u8>>,
    error: &mut String,
) {
    let generated = match reused_secret {
        Some(secret) => {
            let prime = BigUint::from_bytes_be(&state.dh_p);
            let generator = match u32::try_from(state.dh_g) {
                Ok(value) => BigUint::from(value),
                Err(_) => {
                    *error = "SECRET_CHAT_FAILED:dh_generator_invalid".into();
                    return;
                }
            };
            let g_b = pad256(&generator.modpow(&BigUint::from_bytes_be(&secret), &prime));
            derive_key(g_a, &secret, &state.dh_p).map(|key| (secret, g_b, key))
        }
        None => generate_secret(state.dh_g, &state.dh_p, g_a).and_then(|(secret, g_b)| {
            let key = derive_key(g_a, &secret, &state.dh_p)?;
            Ok((secret, g_b, key))
        }),
    };
    match generated {
        Ok((secret, g_b, key)) => {
            let fingerprint = auth_key_id(&key);
            state.incoming_exchange = Some(Exchange {
                exchange_id,
                secret,
                new_key: key,
                new_fingerprint: fingerprint,
            });
            state.pending_accept_g_b = g_b.clone();
            let action = InternalAction::AcceptKey(exchange_id, g_b, fingerprint);
            if reserve_service(state, action, "accept_key").is_ok() {
                state.pending_accept_g_b = Vec::new();
            }
        }
        Err(derive_error) => {
            *error = derive_error.to_string();
            let mut queue_error = String::new();
            queue_abort_key(state, exchange_id, &mut queue_error);
        }
    }
}

/// Abandon our outgoing rekey instance. An untransmitted RequestKey
/// payload is replaced in place by a Noop at the same seq_no, so the
/// peer never sees a seq gap; a transmitted one is ignored by the peer
/// under the concurrent rekey rule.
fn abandon_outgoing_exchange(state: &mut SecretState) {
    state.outgoing_exchange = None;
    state.pending_commit = false;
    state.pending_request_key = false;
    if let Some(position) = state
        .sent
        .iter()
        .position(|sent| sent.kind == "request_key" && !sent.transmitted)
    {
        let seq_no = state.sent[position].seq_no;
        let body = OutgoingBody::Service {
            random_id: state.sent[position].random_id,
            action: InternalAction::Noop,
        };
        if let Ok(data) = encrypt_payload(state, &body, seq_no) {
            state.sent[position].data = data;
            state.sent[position].kind = "noop".into();
        }
    }
}

fn handle_action(
    state: &mut SecretState,
    action: InternalAction,
    error: &mut String,
) -> (String, i32) {
    match action {
        InternalAction::NotifyLayer(layer) => {
            if layer < MIN_PEER_LAYER {
                // No secret-chat schema exists below layer 8; the chat
                // cannot proceed in a format the peer understands.
                *error = "SECRET_CHAT_FAILED:peer_layer_below_minimum".into();
            } else {
                if !state.peer_layer_known {
                    state.peer_layer = layer;
                    state.peer_layer_known = true;
                } else {
                    state.peer_layer = state.peer_layer.max(layer);
                }
                if layer >= 73 {
                    state.mtproto2_seen = true;
                }
                queue_notify_layer(state);
                if layer > MY_LAYER {
                    *error = "SECRET_CHAT_FAILED:peer_layer_newer_than_supported".into();
                }
            }
            ("notify_layer".into(), 0)
        }
        InternalAction::SetTtl(ttl_seconds) => {
            if ttl_seconds < 0 {
                *error = "SECRET_CHAT_FAILED:set_ttl_invalid".into();
                ("set_ttl".into(), state.ttl_seconds)
            } else {
                state.ttl_seconds = ttl_seconds;
                ("set_ttl".into(), ttl_seconds)
            }
        }
        InternalAction::Resend(start_seq_no, end_seq_no) => {
            let valid_range = start_seq_no >= 0
                && end_seq_no >= start_seq_no
                && start_seq_no % 2 == state.parity()
                && end_seq_no % 2 == state.parity()
                && (end_seq_no - start_seq_no) / 2 + 1 <= MAX_RETAINED_SENT as i32;
            let mut retained: Vec<SentPayload> = Vec::new();
            if valid_range {
                let mut seq_no = start_seq_no;
                while seq_no <= end_seq_no {
                    if let Some(sent) = state.sent.iter().find(|sent| sent.seq_no == seq_no) {
                        retained.push(sent.clone());
                    }
                    seq_no += 2;
                }
            }
            let expected_count = if valid_range {
                ((end_seq_no - start_seq_no) / 2 + 1) as usize
            } else {
                0
            };
            if !valid_range || retained.len() != expected_count {
                // Unable to satisfy a Resend: abort the chat, never send
                // a partial range the peer would wait on forever.
                *error = "SECRET_CHAT_FAILED:resend_history_unavailable".into();
                abort_chat(state);
            } else {
                for payload in retained {
                    let mut copy = payload;
                    copy.transmitted = false;
                    copy.kind = "resend_payload".into();
                    state.sent.push(copy);
                }
                trim_retained(state);
            }
            ("resend".into(), 0)
        }
        InternalAction::RequestKey(exchange_id, g_a) => {
            if let Some(incoming) = &state.incoming_exchange {
                if incoming.exchange_id == exchange_id {
                    return ("request_key".into(), 0);
                }
                *error = "SECRET_CHAT_FAILED:rekey_already_in_progress".into();
                let mut queue_error = String::new();
                queue_abort_key(state, exchange_id, &mut queue_error);
                return ("request_key".into(), 0);
            }
            if let Some(outgoing) = &state.outgoing_exchange {
                if !outgoing.new_key.is_empty() {
                    // Our instance already has an AcceptKey; the peer
                    // must not start another one.
                    *error = "SECRET_CHAT_FAILED:rekey_already_in_progress".into();
                    let mut queue_error = String::new();
                    queue_abort_key(state, exchange_id, &mut queue_error);
                    return ("request_key".into(), 0);
                }
                // Concurrent rekey: only the smaller exchange_id aborts.
                if exchange_id < outgoing.exchange_id {
                    return ("request_key".into(), 0);
                }
                if exchange_id == outgoing.exchange_id {
                    abandon_outgoing_exchange(state);
                    *error = "SECRET_CHAT_FAILED:rekey_exchange_id_collision".into();
                    return ("request_key".into(), 0);
                }
                let reused_secret = outgoing.secret.clone();
                abandon_outgoing_exchange(state);
                accept_request_key(state, exchange_id, &g_a, Some(reused_secret), error);
                return ("request_key".into(), 0);
            }
            accept_request_key(state, exchange_id, &g_a, None, error);
            ("request_key".into(), 0)
        }
        InternalAction::AcceptKey(exchange_id, g_b, key_fingerprint) => {
            let Some(mut exchange) = state.outgoing_exchange.take() else {
                *error = "SECRET_CHAT_FAILED:rekey_accept_unexpected".into();
                return ("accept_key".into(), 0);
            };
            if exchange.exchange_id != exchange_id {
                state.outgoing_exchange = Some(exchange);
                *error = "SECRET_CHAT_FAILED:rekey_exchange_mismatch".into();
                return ("accept_key".into(), 0);
            }
            match derive_key(&g_b, &exchange.secret, &state.dh_p) {
                Ok(key) if auth_key_id(&key) == key_fingerprint => {
                    exchange.new_key = key;
                    exchange.new_fingerprint = key_fingerprint;
                    state.outgoing_exchange = Some(exchange);
                    state.pending_commit = true;
                    state.pending_request_key = false;
                    let action = InternalAction::CommitKey(exchange_id, key_fingerprint);
                    if reserve_service(state, action, "commit_key").is_ok() {
                        state.pending_commit = false;
                    }
                }
                _ => {
                    *error = "SECRET_CHAT_FAILED:rekey_fingerprint_mismatch".into();
                    let mut queue_error = String::new();
                    queue_abort_key(state, exchange_id, &mut queue_error);
                }
            }
            ("accept_key".into(), 0)
        }
        InternalAction::CommitKey(exchange_id, key_fingerprint) => {
            let Some(exchange) = state.incoming_exchange.take() else {
                *error = "SECRET_CHAT_FAILED:rekey_commit_unexpected".into();
                return ("commit_key".into(), 0);
            };
            if exchange.exchange_id != exchange_id
                || exchange.new_fingerprint != key_fingerprint
            {
                state.incoming_exchange = Some(exchange);
                *error = "SECRET_CHAT_FAILED:rekey_fingerprint_mismatch".into();
                return ("commit_key".into(), 0);
            }
            switch_key(state, exchange.new_key, exchange.new_fingerprint);
            state.pending_noop = true;
            if reserve_service(state, InternalAction::Noop, "noop").is_ok() {
                state.pending_noop = false;
            }
            ("commit_key".into(), 0)
        }
        InternalAction::AbortKey(exchange_id) => {
            if state
                .outgoing_exchange
                .as_ref()
                .is_some_and(|e| e.exchange_id == exchange_id)
            {
                abandon_outgoing_exchange(state);
            }
            if state
                .incoming_exchange
                .as_ref()
                .is_some_and(|e| e.exchange_id == exchange_id)
            {
                state.incoming_exchange = None;
                state.pending_accept_g_b = Vec::new();
            }
            state.pending_abort_keys.retain(|id| *id != exchange_id);
            *error = "SECRET_CHAT_FAILED:rekey_aborted_by_peer".into();
            ("abort_key".into(), 0)
        }
        InternalAction::ReadMessages(_) => ("read_messages".into(), 0),
        InternalAction::DeleteMessages => ("delete_messages".into(), 0),
        InternalAction::ScreenshotMessages => ("screenshot_messages".into(), 0),
        InternalAction::FlushHistory => ("flush_history".into(), 0),
        InternalAction::Typing => ("typing".into(), 0),
        InternalAction::Noop => ("noop".into(), 0),
        InternalAction::Unsupported => {
            *error = "SECRET_CHAT_FAILED:service_action_unsupported".into();
            ("unsupported".into(), 0)
        }
    }
}

#[cfg(test)]
#[path = "../tests/unit/secret_chat_tests.rs"]
mod tests;
