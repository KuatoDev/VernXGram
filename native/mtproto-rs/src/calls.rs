//! Telegram `phone.*` call signaling (https://core.telegram.org/api/calls).
//!
//! Signaling only: the DH exponent and the media stack (tgcalls/WebRTC) own
//! `g_a_hash`, `g_b`, `g_a` and the auth key, so those values cross this
//! boundary as bytes instead of being derived here. Nothing in this module
//! logs call keys, connection passwords, or signaling payloads.

use mono_proto::latest::api::{
    Bool, DataJson, DataJsonConstructor, InputPhoneCall, InputPhoneCallConstructor, InputUser,
    InputUserConstructor, PhoneAcceptCallRequest, PhoneCall, PhoneCallDiscardReason,
    PhoneCallDiscardReasonBusyConstructor, PhoneCallDiscardReasonDisconnectConstructor,
    PhoneCallDiscardReasonHangupConstructor, PhoneCallDiscardReasonMissedConstructor,
    PhoneCallProtocol, PhoneCallProtocolConstructor, PhoneConfirmCallRequest,
    PhoneConnection, PhoneDiscardCallRequest, PhoneGetCallConfigRequest, PhonePhoneCall,
    PhoneReceivedCallRequest, PhoneRequestCallRequest, PhoneSaveCallDebugRequest,
    PhoneSendSignalingDataRequest, PhoneSetCallRatingRequest, True, TrueConstructor, Update,
    Updates, Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items, vector_items};

use crate::{CallConnectionDto, CallProtocolDto, MtprotoError, PhoneCallDto};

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

fn discard_reason(name: &str) -> Result<Box<PhoneCallDiscardReason>, MtprotoError> {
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
        other => {
            return Err(MtprotoError::Message(format!(
                "unknown call discard reason {other}"
            )));
        }
    };
    Ok(Box::new(reason))
}

fn reason_name(reason: &PhoneCallDiscardReason) -> String {
    match reason {
        PhoneCallDiscardReason::PhoneCallDiscardReasonMissed(_) => "missed",
        PhoneCallDiscardReason::PhoneCallDiscardReasonDisconnect(_) => "disconnect",
        PhoneCallDiscardReason::PhoneCallDiscardReasonHangup(_) => "hangup",
        PhoneCallDiscardReason::PhoneCallDiscardReasonBusy(_) => "busy",
        PhoneCallDiscardReason::PhoneCallDiscardReasonMigrateConferenceCall(_) => {
            "migrate_conference_call"
        }
    }
    .to_owned()
}

fn protocol_dto(value: &PhoneCallProtocol) -> CallProtocolDto {
    let PhoneCallProtocol::PhoneCallProtocol(body) = value;
    CallProtocolDto {
        udp_p2p: body.udp_p2p.is_some(),
        udp_reflector: body.udp_reflector.is_some(),
        min_layer: body.min_layer,
        max_layer: body.max_layer,
        library_versions: vector_items(&body.library_versions).to_vec(),
    }
}

fn connection_dto(value: &PhoneConnection) -> CallConnectionDto {
    match value {
        PhoneConnection::PhoneConnection(body) => CallConnectionDto {
            id: body.id,
            ip: body.ip.clone(),
            ipv6: body.ipv6.clone(),
            port: body.port,
            tcp: body.tcp.is_some(),
            turn: false,
            stun: false,
            peer_tag: body.peer_tag.clone(),
            username: String::new(),
            password: String::new(),
        },
        PhoneConnection::PhoneConnectionWebrtc(body) => CallConnectionDto {
            id: body.id,
            ip: body.ip.clone(),
            ipv6: body.ipv6.clone(),
            port: body.port,
            tcp: false,
            turn: body.turn.is_some(),
            stun: body.stun.is_some(),
            peer_tag: Vec::new(),
            username: body.username.clone(),
            password: body.password.clone(),
        },
    }
}

fn empty_dto(state: &str, id: i64) -> PhoneCallDto {
    PhoneCallDto {
        state: state.to_owned(),
        id,
        access_hash: 0,
        video: false,
        date: 0,
        admin_id: 0,
        participant_id: 0,
        g_a_hash: Vec::new(),
        g_b: Vec::new(),
        g_a_or_b: Vec::new(),
        key_fingerprint: 0,
        protocol: None,
        connections: Vec::new(),
        p2p_allowed: false,
        start_date: 0,
        receive_date: None,
        discard_reason: String::new(),
        duration: None,
        need_rating: false,
        need_debug: false,
        custom_parameters_json: None,
    }
}

fn phone_call_dto(value: &PhoneCall) -> PhoneCallDto {
    match value {
        PhoneCall::PhoneCallEmpty(body) => empty_dto("empty", body.id),
        PhoneCall::PhoneCallWaiting(body) => PhoneCallDto {
            video: body.video.is_some(),
            access_hash: body.access_hash,
            date: body.date,
            admin_id: body.admin_id,
            participant_id: body.participant_id,
            protocol: Some(protocol_dto(&body.protocol)),
            receive_date: body.receive_date,
            ..empty_dto("waiting", body.id)
        },
        PhoneCall::PhoneCallRequested(body) => PhoneCallDto {
            video: body.video.is_some(),
            access_hash: body.access_hash,
            date: body.date,
            admin_id: body.admin_id,
            participant_id: body.participant_id,
            g_a_hash: body.g_a_hash.clone(),
            protocol: Some(protocol_dto(&body.protocol)),
            ..empty_dto("requested", body.id)
        },
        PhoneCall::PhoneCallAccepted(body) => PhoneCallDto {
            video: body.video.is_some(),
            access_hash: body.access_hash,
            date: body.date,
            admin_id: body.admin_id,
            participant_id: body.participant_id,
            g_b: body.g_b.clone(),
            protocol: Some(protocol_dto(&body.protocol)),
            ..empty_dto("accepted", body.id)
        },
        PhoneCall::PhoneCall(body) => PhoneCallDto {
            video: body.video.is_some(),
            access_hash: body.access_hash,
            date: body.date,
            admin_id: body.admin_id,
            participant_id: body.participant_id,
            g_a_or_b: body.g_a_or_b.clone(),
            key_fingerprint: body.key_fingerprint,
            protocol: Some(protocol_dto(&body.protocol)),
            connections: vector_boxed_items(&body.connections)
                .map(connection_dto)
                .collect(),
            p2p_allowed: body.p2p_allowed.is_some(),
            start_date: body.start_date,
            custom_parameters_json: body.custom_parameters.as_ref().map(|json| {
                let DataJson::DataJson(json) = json.as_ref();
                json.data.clone()
            }),
            ..empty_dto("active", body.id)
        },
        PhoneCall::PhoneCallDiscarded(body) => PhoneCallDto {
            video: body.video.is_some(),
            discard_reason: body
                .reason
                .as_ref()
                .map(|reason| reason_name(reason))
                .unwrap_or_default(),
            duration: body.duration,
            need_rating: body.need_rating.is_some(),
            need_debug: body.need_debug.is_some(),
            ..empty_dto("discarded", body.id)
        },
    }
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
) -> Result<Option<PhoneCallDto>, MtprotoError> {
    let reason = discard_reason(&reason)?;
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

#[cfg(test)]
#[path = "../tests/unit/calls_tests.rs"]
mod tests;
