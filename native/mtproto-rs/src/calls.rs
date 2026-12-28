//! Telegram `phone.*` call signaling (https://core.telegram.org/api/calls).
//!
//! Signaling only: DH key exchange lives in `call_dh`, the media stack
//! (tgcalls/WebRTC) owns the derived key, and `g_a_hash`/`g_b`/`g_a` cross
//! this boundary as bytes. Nothing in this module logs call keys, connection
//! passwords, or signaling payloads.

use mono_proto::latest::api::{
    Bool, DataJson, DataJsonConstructor, InputMessagesFilterPhoneCallsConstructor, InputPeer,
    InputPeerEmptyConstructor, InputPhoneCall, InputPhoneCallConstructor, InputUser,
    InputUserConstructor, Message, MessageAction, MessagesFilter, MessagesMessages,
    MessagesSearchRequest, Peer, PhoneAcceptCallRequest, PhoneCallDiscardReason,
    PhoneCallDiscardReasonBusyConstructor, PhoneCallDiscardReasonDisconnectConstructor,
    PhoneCallDiscardReasonHangupConstructor,
    PhoneCallDiscardReasonMigrateConferenceCallConstructor,
    PhoneCallDiscardReasonMissedConstructor,
    PhoneCallProtocol, PhoneCallProtocolConstructor, PhoneConfirmCallRequest,
    PhoneDiscardCallRequest, PhoneGetCallConfigRequest, PhonePhoneCall,
    PhoneReceivedCallRequest, PhoneRequestCallRequest, PhoneSaveCallDebugRequest,
    PhoneSendSignalingDataRequest, PhoneSetCallRatingRequest, True, TrueConstructor, Update,
    Updates, User, Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::calls::phone_call_dto;
use mono_proto_types::peers::{
    PeerKind, require_usable_peer, upsert_cached_peer, vector_boxed_items,
};

use crate::{CallHistoryEntryDto, CallHistoryPageDto, CallProtocolDto, MtprotoError, PhoneCallDto};

const GA_HASH_LEN: usize = 32;
const DH_VALUE_LEN: usize = 256;

fn true_flag(on: bool) -> Option<Box<True>> {
    on.then(|| Box::new(True::True(TrueConstructor {})))
}

fn check_len(name: &str, value: &[u8], expected: usize) -> Result<(), MtprotoError> {
    if value.len() != expected {
        return Err(MtprotoError::Message(format!(
            "{name} must be {expected} bytes, got {}",
            value.len()
        )));
    }
    Ok(())
}

fn protocol(dto: &CallProtocolDto) -> Result<Box<PhoneCallProtocol>, MtprotoError> {
    if dto.min_layer <= 0 || dto.max_layer < dto.min_layer {
        return Err(MtprotoError::Message(format!(
            "invalid call protocol layers {}..{}",
            dto.min_layer, dto.max_layer
        )));
    }
    if dto.library_versions.is_empty() {
        return Err(MtprotoError::Message(
            "call protocol library_versions must not be empty".into(),
        ));
    }
    let mut flags = 0_u32;
    if dto.udp_p2p {
        flags |= 1 << 0;
    }
    if dto.udp_reflector {
        flags |= 1 << 1;
    }
    let version_count = u32::try_from(dto.library_versions.len()).map_err(|_| {
        MtprotoError::Message("call protocol library_versions is too long".into())
    })?;
    Ok(Box::new(PhoneCallProtocol::PhoneCallProtocol(
        PhoneCallProtocolConstructor {
            flags,
            udp_p2p: true_flag(dto.udp_p2p),
            udp_reflector: true_flag(dto.udp_reflector),
            min_layer: dto.min_layer,
            max_layer: dto.max_layer,
            library_versions: Box::new(Vector::Vector(VectorConstructor {
                field_0: version_count,
                field_1: dto.library_versions.clone(),
            })),
        },
    )))
}

fn input_call(id: i64, access_hash: i64) -> Box<InputPhoneCall> {
    Box::new(InputPhoneCall::InputPhoneCall(InputPhoneCallConstructor {
        id,
        access_hash,
    }))
}

fn discard_reason(
    name: &str,
    conference_slug: Option<&str>,
) -> Result<Box<PhoneCallDiscardReason>, MtprotoError> {
    let reason = match name {
        "missed" => PhoneCallDiscardReason::PhoneCallDiscardReasonMissed(
            PhoneCallDiscardReasonMissedConstructor {},
        ),
        "disconnect" => PhoneCallDiscardReason::PhoneCallDiscardReasonDisconnect(
            PhoneCallDiscardReasonDisconnectConstructor {},
        ),
        "hangup" => PhoneCallDiscardReason::PhoneCallDiscardReasonHangup(
            PhoneCallDiscardReasonHangupConstructor {},
        ),
        "busy" => PhoneCallDiscardReason::PhoneCallDiscardReasonBusy(
            PhoneCallDiscardReasonBusyConstructor {},
        ),
        "migrate_conference_call" => {
            let slug = conference_slug
                .filter(|slug| !slug.is_empty())
                .ok_or_else(|| {
                    MtprotoError::Message(
                        "migrate_conference_call discard requires the conference slug"
                            .into(),
                    )
                })?;
            PhoneCallDiscardReason::PhoneCallDiscardReasonMigrateConferenceCall(
                PhoneCallDiscardReasonMigrateConferenceCallConstructor {
                    slug: slug.to_owned(),
                },
            )
        }
        other => {
            return Err(MtprotoError::Message(format!(
                "unknown call discard reason {other}"
            )));
        }
    };
    Ok(Box::new(reason))
}

fn bool_result(value: Bool) -> bool {
    matches!(value, Bool::BoolTrue(_))
}

fn phone_call_from_updates(response: &Updates) -> Option<PhoneCallDto> {
    let updates = match response {
        Updates::Updates(body) => vector_boxed_items(&body.updates).collect::<Vec<_>>(),
        Updates::UpdatesCombined(body) => vector_boxed_items(&body.updates).collect::<Vec<_>>(),
        _ => Vec::new(),
    };
    updates.iter().find_map(|update| match update {
        Update::UpdatePhoneCall(body) => Some(phone_call_dto(&body.phone_call)),
        _ => None,
    })
}

pub fn get_call_config(handle: u64) -> Result<String, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: DataJson = call_with_migrate(state, |state| {
            invoke_api(&mut state.snapshot, state.api_id, PhoneGetCallConfigRequest {})
        })?;
        let DataJson::DataJson(body) = response;
        Ok(body.data)
    })
}

pub fn request_call(
    handle: u64,
    user_id: i64,
    video: bool,
    random_id: i32,
    g_a_hash: Vec<u8>,
    call_protocol: CallProtocolDto,
) -> Result<PhoneCallDto, MtprotoError> {
    check_len("g_a_hash", &g_a_hash, GA_HASH_LEN)?;
    let call_protocol = protocol(&call_protocol)?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let cached = require_usable_peer(&state.peers, user_id)?;
        if cached.kind != PeerKind::User {
            return Err(MtprotoError::Message("call peer is not a user".into()));
        }
        let input_user = InputUser::InputUser(InputUserConstructor {
            user_id: cached.id,
            access_hash: cached.access_hash,
        });
        let response: PhonePhoneCall = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneRequestCallRequest {
                    flags: u32::from(video),
                    video: true_flag(video),
                    user_id: Box::new(input_user.clone()),
                    random_id,
                    g_a_hash: g_a_hash.clone(),
                    protocol: call_protocol.clone(),
                },
            )
        })?;
        let PhonePhoneCall::PhonePhoneCall(body) = response;
        Ok(phone_call_dto(&body.phone_call))
    })
}

pub fn accept_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    g_b: Vec<u8>,
    call_protocol: CallProtocolDto,
) -> Result<PhoneCallDto, MtprotoError> {
    check_len("g_b", &g_b, DH_VALUE_LEN)?;
    let call_protocol = protocol(&call_protocol)?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: PhonePhoneCall = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneAcceptCallRequest {
                    peer: input_call(call_id, access_hash),
                    g_b: g_b.clone(),
                    protocol: call_protocol.clone(),
                },
            )
        })?;
        let PhonePhoneCall::PhonePhoneCall(body) = response;
        Ok(phone_call_dto(&body.phone_call))
    })
}

pub fn confirm_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    g_a: Vec<u8>,
    key_fingerprint: i64,
    call_protocol: CallProtocolDto,
) -> Result<PhoneCallDto, MtprotoError> {
    check_len("g_a", &g_a, DH_VALUE_LEN)?;
    let call_protocol = protocol(&call_protocol)?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: PhonePhoneCall = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneConfirmCallRequest {
                    peer: input_call(call_id, access_hash),
                    g_a: g_a.clone(),
                    key_fingerprint,
                    protocol: call_protocol.clone(),
                },
            )
        })?;
        let PhonePhoneCall::PhonePhoneCall(body) = response;
        Ok(phone_call_dto(&body.phone_call))
    })
}

pub fn received_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneReceivedCallRequest {
                    peer: input_call(call_id, access_hash),
                },
            )
        })?;
        Ok(bool_result(response))
    })
}

pub fn discard_call(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    video: bool,
    duration: i32,
    reason: String,
    connection_id: i64,
    conference_slug: Option<String>,
) -> Result<Option<PhoneCallDto>, MtprotoError> {
    let reason = discard_reason(&reason, conference_slug.as_deref())?;
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Updates = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneDiscardCallRequest {
                    flags: u32::from(video),
                    video: true_flag(video),
                    peer: input_call(call_id, access_hash),
                    duration,
                    reason: reason.clone(),
                    connection_id,
                },
            )
        })?;
        Ok(phone_call_from_updates(&response))
    })
}

pub fn send_signaling_data(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    data: Vec<u8>,
) -> Result<bool, MtprotoError> {
    if data.is_empty() {
        return Err(MtprotoError::Message(
            "signaling data must not be empty".into(),
        ));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneSendSignalingDataRequest {
                    peer: input_call(call_id, access_hash),
                    data: data.clone(),
                },
            )
        })?;
        Ok(bool_result(response))
    })
}

pub fn set_call_rating(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    user_initiative: bool,
    rating: i32,
    comment: String,
) -> Result<Option<PhoneCallDto>, MtprotoError> {
    if !(1..=5).contains(&rating) {
        return Err(MtprotoError::Message(format!(
            "call rating must be 1..=5, got {rating}"
        )));
    }
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Updates = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneSetCallRatingRequest {
                    flags: u32::from(user_initiative),
                    user_initiative: true_flag(user_initiative),
                    peer: input_call(call_id, access_hash),
                    rating,
                    comment: comment.clone(),
                },
            )
        })?;
        Ok(phone_call_from_updates(&response))
    })
}

pub fn save_call_debug(
    handle: u64,
    call_id: i64,
    access_hash: i64,
    debug_json: String,
) -> Result<bool, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                PhoneSaveCallDebugRequest {
                    peer: input_call(call_id, access_hash),
                    debug: Box::new(DataJson::DataJson(DataJsonConstructor {
                        data: debug_json.clone(),
                    })),
                },
            )
        })?;
        Ok(bool_result(response))
    })
}

/// Server call log: `messages.search` over the empty peer with
/// `inputMessagesFilterPhoneCalls` (the same request Telegram's call log
/// uses), newest first. `offset_id` pages backwards from that message id.
/// Response users are cached as peers so a history row can be called back
/// even when its chat is not in the dialog list.
pub fn search_call_history(
    handle: u64,
    missed_only: bool,
    offset_id: i32,
    limit: i32,
) -> Result<CallHistoryPageDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: MessagesMessages = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesSearchRequest {
                    flags: 0,
                    peer: Box::new(InputPeer::InputPeerEmpty(InputPeerEmptyConstructor {})),
                    q: String::new(),
                    from_id: None,
                    saved_peer_id: None,
                    saved_reaction: None,
                    top_msg_id: None,
                    filter: Box::new(MessagesFilter::InputMessagesFilterPhoneCalls(
                        InputMessagesFilterPhoneCallsConstructor {
                            flags: u32::from(missed_only),
                            missed: true_flag(missed_only),
                        },
                    )),
                    min_date: 0,
                    max_date: 0,
                    offset_id,
                    add_offset: 0,
                    limit: limit.clamp(1, 100),
                    max_id: 0,
                    min_id: 0,
                    hash: 0,
                },
            )
        })?;
        let (page, users) = call_history_page(&response);
        for user in users {
            if let Some(access_hash) = user.1 {
                upsert_cached_peer(
                    &mut state.peers,
                    user.0,
                    PeerKind::User,
                    user.0,
                    access_hash,
                    user.2,
                );
            }
        }
        Ok(page)
    })
}

/// Maps a search response to call-log entries plus `(id, access_hash, min)`
/// for every user it carried. Non-call service messages are skipped, never
/// rendered as calls.
fn call_history_page(
    response: &MessagesMessages,
) -> (CallHistoryPageDto, Vec<(i64, Option<i64>, bool)>) {
    let (messages, users, total_count) = match response {
        MessagesMessages::MessagesMessages(body) => (
            vector_boxed_items(&body.messages).collect::<Vec<_>>(),
            vector_boxed_items(&body.users).collect::<Vec<_>>(),
            -1,
        ),
        MessagesMessages::MessagesMessagesSlice(body) => (
            vector_boxed_items(&body.messages).collect::<Vec<_>>(),
            vector_boxed_items(&body.users).collect::<Vec<_>>(),
            body.count,
        ),
        MessagesMessages::MessagesChannelMessages(body) => (
            vector_boxed_items(&body.messages).collect::<Vec<_>>(),
            vector_boxed_items(&body.users).collect::<Vec<_>>(),
            body.count,
        ),
        MessagesMessages::MessagesMessagesNotModified(_) => (Vec::new(), Vec::new(), -1),
    };
    let mut titles = std::collections::HashMap::new();
    let mut peer_users = Vec::new();
    for user in users {
        if let User::User(body) = user {
            let title = [body.first_name.as_deref(), body.last_name.as_deref()]
                .into_iter()
                .flatten()
                .filter(|part| !part.is_empty())
                .collect::<Vec<_>>()
                .join(" ");
            let title = if title.is_empty() {
                body.username.clone().unwrap_or_default()
            } else {
                title
            };
            titles.insert(body.id, title);
            peer_users.push((body.id, body.access_hash, body.min.is_some()));
        }
    }
    let entries = messages
        .into_iter()
        .filter_map(|message| {
            let Message::MessageService(body) = message else {
                return None;
            };
            let MessageAction::MessageActionPhoneCall(action) = body.action.as_ref() else {
                return None;
            };
            let peer_id = match body.peer_id.as_ref() {
                Peer::PeerUser(peer) => peer.user_id,
                _ => return None,
            };
            Some(CallHistoryEntryDto {
                message_id: body.id,
                peer_id,
                peer_title: titles.get(&peer_id).cloned().unwrap_or_default(),
                date: body.date,
                outgoing: body.out.is_some(),
                video: action.video.is_some(),
                call_id: action.call_id,
                discard_reason: action
                    .reason
                    .as_deref()
                    .map(discard_reason_name)
                    .unwrap_or_default()
                    .to_string(),
                duration: action.duration,
            })
        })
        .collect();
    (
        CallHistoryPageDto {
            entries,
            total_count,
        },
        peer_users,
    )
}

fn discard_reason_name(reason: &PhoneCallDiscardReason) -> &'static str {
    match reason {
        PhoneCallDiscardReason::PhoneCallDiscardReasonMissed(_) => "missed",
        PhoneCallDiscardReason::PhoneCallDiscardReasonDisconnect(_) => "disconnect",
        PhoneCallDiscardReason::PhoneCallDiscardReasonHangup(_) => "hangup",
        PhoneCallDiscardReason::PhoneCallDiscardReasonBusy(_) => "busy",
        PhoneCallDiscardReason::PhoneCallDiscardReasonMigrateConferenceCall(_) => {
            "migrate_conference_call"
        }
    }
}

#[cfg(test)]
#[path = "../tests/unit/calls_tests.rs"]
mod tests;
