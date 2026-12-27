//! Diffie-Hellman key exchange for `phone.*` calls.
//! https://core.telegram.org/api/calls
//!
//! The secret exponent never leaves Rust: `create_call_dh` returns only the
//! public value and its SHA-256 (`g_a_hash`), and `derive_call_key` consumes
//! the session exactly once. Nothing here logs exponents, keys, or hashes.

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::LazyLock;

use mono_proto::latest::api::{MessagesDhConfig, MessagesGetDhConfigRequest};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_crypto::{
    auth_key_id, constant_time_eq, derive_auth_key, fill_random, sha256, validate_dh_parameters,
    validate_dh_public_value,
};
use mono_proto_runtime::api_invoke::invoke_api;
use num_bigint::BigUint;
use num_traits::One;
use parking_lot::Mutex;

use crate::{CallDhSessionDto, CallKeyDto, DhConfigDto, HashMap, HashMapExt, MtprotoError};

const DH_VALUE_LEN: usize = 256;
const PUBLIC_HASH_LEN: usize = 32;
/// Server randomness mixed into the exponent, per `messages.getDhConfig`.
const DH_RANDOM_LEN: i32 = 256;
/// Bound retained exponents if a caller forgets `destroy_call_dh`.
const MAX_SESSIONS: usize = 16;

struct DhSession {
    prime: BigUint,
    secret: BigUint,
}

static NEXT_SESSION: AtomicU64 = AtomicU64::new(1);
static SESSIONS: LazyLock<Mutex<HashMap<u64, DhSession>>> =
    LazyLock::new(|| Mutex::new(HashMap::new()));

fn dh_error(message: impl Into<String>) -> MtprotoError {
    MtprotoError::Message(format!("call DH failed: {}", message.into()))
}

pub fn get_dh_config(handle: u64, version: i32) -> Result<DhConfigDto, MtprotoError> {
    if version < 0 {
        return Err(dh_error(format!("negative dhConfig version {version}")));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesDhConfig = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetDhConfigRequest {
                    version,
                    random_length: DH_RANDOM_LEN,
                },
            )
        })?;
        dh_config_dto(response, version)
    })
}

fn dh_config_dto(
    response: MessagesDhConfig,
    requested_version: i32,
) -> Result<DhConfigDto, MtprotoError> {
    match response {
        MessagesDhConfig::MessagesDhConfigNotModified(body) => {
            check_random_len(&body.random)?;
            Ok(DhConfigDto {
                not_modified: true,
                g: 0,
                p: Vec::new(),
                version: requested_version,
                random: body.random,
            })
        }
        MessagesDhConfig::MessagesDhConfig(body) => {
            check_random_len(&body.random)?;
            if body.p.len() != DH_VALUE_LEN {
                return Err(dh_error(format!(
                    "dhConfig p must be {DH_VALUE_LEN} bytes, got {}",
                    body.p.len()
                )));
            }
            // Reject a bad group here, before any exponent exists.
            let generator = u32::try_from(body.g)
                .map_err(|_| dh_error(format!("invalid dhConfig generator {}", body.g)))?;
            validate_dh_parameters(&BigUint::from_bytes_be(&body.p), generator)
                .map_err(|error| dh_error(error.to_string()))?;
            Ok(DhConfigDto {
                not_modified: false,
                g: body.g,
                p: body.p,
                version: body.version,
                random: body.random,
            })
        }
    }
}

fn check_random_len(random: &[u8]) -> Result<(), MtprotoError> {
    if random.len() != DH_RANDOM_LEN as usize {
        return Err(dh_error(format!(
            "dhConfig random must be {DH_RANDOM_LEN} bytes, got {}",
            random.len()
        )));
    }
    Ok(())
}

/// Fresh exponent: OS randomness XOR the server `random` from dhConfig,
/// rejection-sampled into `[2, p - 2]` with a public value clear of the
/// group boundary margin the peer will enforce.
fn generate_secret(
    generator: &BigUint,
    prime: &BigUint,
    server_random: &[u8],
) -> Result<(BigUint, Vec<u8>), MtprotoError> {
    let limit = prime - BigUint::from(2_u8);
    loop {
        let mut bytes = [0_u8; DH_VALUE_LEN];
        fill_random(&mut bytes).map_err(|error| dh_error(error.to_string()))?;
        for (index, byte) in bytes.iter_mut().enumerate() {
            *byte ^= server_random[index % server_random.len()];
        }
        let secret = BigUint::from_bytes_be(&bytes);
        if secret <= BigUint::one() || secret > limit {
            continue;
        }
        let public = generator.modpow(&secret, prime);
        if validate_dh_public_value(&public, prime).is_err() {
            continue;
        }
        return Ok((secret, pad256(&public)));
    }
}

fn pad256(value: &BigUint) -> Vec<u8> {
    let bytes = value.to_bytes_be();
    let mut output = vec![0_u8; DH_VALUE_LEN];
    output[DH_VALUE_LEN - bytes.len()..].copy_from_slice(&bytes);
    output
}

pub fn create_call_dh(
    g: i32,
    p: Vec<u8>,
    server_random: Vec<u8>,
) -> Result<CallDhSessionDto, MtprotoError> {
    if p.len() != DH_VALUE_LEN {
        return Err(dh_error(format!(
            "p must be {DH_VALUE_LEN} bytes, got {}",
            p.len()
        )));
    }
    if server_random.is_empty() {
        return Err(dh_error("server random must not be empty"));
    }
    if SESSIONS.lock().len() >= MAX_SESSIONS {
        return Err(dh_error(format!(
            "too many live DH sessions (max {MAX_SESSIONS})"
        )));
    }
    let prime = BigUint::from_bytes_be(&p);
    let generator = u32::try_from(g).map_err(|_| dh_error(format!("invalid generator {g}")))?;
    validate_dh_parameters(&prime, generator).map_err(|error| dh_error(error.to_string()))?;
    let (secret, public_value) =
        generate_secret(&BigUint::from(generator), &prime, &server_random)?;
    let public_hash = sha256(&public_value).to_vec();
    let session_id = NEXT_SESSION.fetch_add(1, Ordering::Relaxed);
    SESSIONS.lock().insert(session_id, DhSession { prime, secret });
    Ok(CallDhSessionDto {
        session_id,
        public_value,
        public_hash,
    })
}

/// Consumes the session whether derivation succeeds or fails, so one exponent
/// can never be probed with several peer public values.
pub fn derive_call_key(
    session_id: u64,
    peer_public: Vec<u8>,
    expected_public_hash: Option<Vec<u8>>,
) -> Result<CallKeyDto, MtprotoError> {
    let session = SESSIONS
        .lock()
        .remove(&session_id)
        .ok_or_else(|| dh_error(format!("unknown or consumed DH session {session_id}")))?;
    if peer_public.len() != DH_VALUE_LEN {
        return Err(dh_error(format!(
            "peer public value must be {DH_VALUE_LEN} bytes, got {}",
            peer_public.len()
        )));
    }
    if let Some(expected) = expected_public_hash {
        if expected.len() != PUBLIC_HASH_LEN {
            return Err(dh_error(format!(
                "g_a_hash must be {PUBLIC_HASH_LEN} bytes, got {}",
                expected.len()
            )));
        }
        if !constant_time_eq(&sha256(&peer_public), &expected) {
            return Err(dh_error("g_a_hash mismatch"));
        }
    }
    let key = derive_auth_key(
        &BigUint::from_bytes_be(&peer_public),
        &session.secret,
        &session.prime,
    )
    .map_err(|error| dh_error(error.to_string()))?;
    if key.len() != DH_VALUE_LEN {
        return Err(dh_error(format!(
            "derived key must be {DH_VALUE_LEN} bytes, got {}",
            key.len()
        )));
    }
    let key_fingerprint = auth_key_id(&key);
    Ok(CallKeyDto {
        key,
        key_fingerprint,
    })
}

pub fn destroy_call_dh(session_id: u64) {
    SESSIONS.lock().remove(&session_id);
}

#[cfg(test)]
#[path = "../tests/unit/call_dh_tests.rs"]
mod tests;
