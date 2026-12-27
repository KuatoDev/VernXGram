use super::*;

fn protocol_dto() -> CallProtocolDto {
    CallProtocolDto {
        udp_p2p: true,
        udp_reflector: true,
        min_layer: 1,
        max_layer: 2,
        library_versions: vec!["test".into()],
    }
}

#[test]
fn protocol_flags_match_udp_options() {
    let built = protocol(&protocol_dto()).unwrap();
    let PhoneCallProtocol::PhoneCallProtocol(body) = built.as_ref();
    assert_eq!(body.flags, 0b11);
    assert!(body.udp_p2p.is_some());
    assert!(body.udp_reflector.is_some());
}

#[test]
fn protocol_rejects_inverted_layers_and_empty_versions() {
    let mut dto = protocol_dto();
    dto.min_layer = 3;
    assert!(protocol(&dto).is_err());
    let mut dto = protocol_dto();
    dto.library_versions.clear();
    assert!(protocol(&dto).is_err());
}

#[test]
fn dh_lengths_are_enforced_before_any_rpc() {
    assert!(check_len("g_a_hash", &[0_u8; 31], GA_HASH_LEN).is_err());
    assert!(check_len("g_a_hash", &[0_u8; 32], GA_HASH_LEN).is_ok());
    assert!(check_len("g_b", &[0_u8; 255], DH_VALUE_LEN).is_err());
    assert!(check_len("g_b", &[0_u8; 256], DH_VALUE_LEN).is_ok());
}

#[test]
fn discard_reason_round_trips_and_rejects_unknown() {
    for name in ["missed", "disconnect", "hangup", "busy"] {
        assert_eq!(reason_name(&discard_reason(name).unwrap()), name);
    }
    assert!(discard_reason("migrate_conference_call").is_err());
}
