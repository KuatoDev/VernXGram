use super::*;

fn sample_protocol_dto() -> CallProtocolDto {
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
    let built = protocol(&sample_protocol_dto()).unwrap();
    let PhoneCallProtocol::PhoneCallProtocol(body) = built.as_ref();
    assert_eq!(body.flags, 0b11);
    assert!(body.udp_p2p.is_some());
    assert!(body.udp_reflector.is_some());
}

#[test]
fn protocol_rejects_inverted_layers_and_empty_versions() {
    let mut dto = sample_protocol_dto();
    dto.min_layer = 3;
    assert!(protocol(&dto).is_err());
    let mut dto = sample_protocol_dto();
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
fn protocol_encodes_library_versions_and_round_trips() {
    use mono_proto::{Decoder, Encoder, Limits, TlDecode, TlEncode};

    let mut dto = sample_protocol_dto();
    dto.library_versions = vec!["3.0.0".into(), "2.7.7".into()];
    let built = protocol(&dto).unwrap();
    let PhoneCallProtocol::PhoneCallProtocol(body) = built.as_ref();
    let Vector::Vector(versions) = body.library_versions.as_ref();
    assert_eq!(versions.field_0, 2);
    assert_eq!(versions.field_1, dto.library_versions);

    let mut encoder = Encoder::new();
    built.encode(&mut encoder).unwrap();
    let bytes = encoder.into_bytes();
    let mut decoder = Decoder::new(&bytes, Limits::default()).unwrap();
    let decoded = PhoneCallProtocol::decode(&mut decoder).unwrap();
    let PhoneCallProtocol::PhoneCallProtocol(decoded) = &decoded;
    assert_eq!(decoded.min_layer, dto.min_layer);
    assert_eq!(decoded.max_layer, dto.max_layer);
}

#[test]
fn phone_call_is_extracted_from_updates() {
    use mono_proto::latest::api::{
        PhoneCall, PhoneCallEmptyConstructor, UpdatePhoneCallConstructor, UpdatesConstructor,
    };

    let vector_of = |items: Vec<Box<Update>>| {
        Box::new(Vector::Vector(VectorConstructor {
            field_0: u32::try_from(items.len()).unwrap(),
            field_1: items,
        }))
    };
    let response = Updates::Updates(UpdatesConstructor {
        updates: vector_of(vec![Box::new(Update::UpdatePhoneCall(
            UpdatePhoneCallConstructor {
                phone_call: Box::new(PhoneCall::PhoneCallEmpty(PhoneCallEmptyConstructor {
                    id: 42,
                })),
            },
        ))]),
        users: Box::new(Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        })),
        chats: Box::new(Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        })),
        date: 0,
        seq: 0,
    });
    let extracted = phone_call_from_updates(&response).unwrap();
    assert_eq!(extracted.state, "empty");
    assert_eq!(extracted.id, 42);
    assert!(phone_call_from_updates(&Updates::UpdatesTooLong(
        mono_proto::latest::api::UpdatesTooLongConstructor {}
    ))
    .is_none());
}

#[test]
fn discard_reason_accepts_known_and_rejects_unknown() {
    for name in ["missed", "disconnect", "hangup", "busy"] {
        assert!(discard_reason(name, None).is_ok(), "{name}");
    }
    assert!(discard_reason("migrate_conference_call", None).is_err());
    assert!(discard_reason("migrate_conference_call", Some("abc123")).is_ok());
    assert!(discard_reason("", None).is_err());
}

#[test]
fn call_history_maps_phone_call_actions_and_skips_others() {
    use mono_proto::latest::api::{
        MessageActionHistoryClearConstructor, MessageActionPhoneCallConstructor,
        MessageServiceConstructor, MessagesMessagesSliceConstructor, PeerChatConstructor,
        PeerUserConstructor, PhoneCallDiscardReasonMissedConstructor, UserEmptyConstructor,
    };

    let service = |id: i32, peer: Peer, action: MessageAction| {
        Box::new(Message::MessageService(MessageServiceConstructor {
            flags: 0,
            out: None,
            mentioned: None,
            media_unread: None,
            reactions_are_possible: None,
            silent: None,
            post: None,
            legacy: None,
            id,
            from_id: None,
            peer_id: Box::new(peer),
            saved_peer_id: None,
            reply_to: None,
            date: 1_700_000_000,
            action: Box::new(action),
            reactions: None,
            ttl_period: None,
        }))
    };
    let boxed = |items: Vec<Box<Message>>| {
        Box::new(Vector::Vector(VectorConstructor {
            field_0: u32::try_from(items.len()).unwrap(),
            field_1: items,
        }))
    };
    let response = MessagesMessages::MessagesMessagesSlice(MessagesMessagesSliceConstructor {
        flags: 0,
        inexact: None,
        count: 7,
        next_rate: None,
        offset_id_offset: None,
        search_flood: None,
        messages: boxed(vec![
            service(
                11,
                Peer::PeerUser(PeerUserConstructor { user_id: 42 }),
                MessageAction::MessageActionPhoneCall(MessageActionPhoneCallConstructor {
                    flags: 0b111,
                    video: true_flag(true),
                    call_id: 9001,
                    reason: Some(Box::new(
                        PhoneCallDiscardReason::PhoneCallDiscardReasonMissed(
                            PhoneCallDiscardReasonMissedConstructor {},
                        ),
                    )),
                    duration: Some(0),
                }),
            ),
            service(
                10,
                Peer::PeerChat(PeerChatConstructor { chat_id: 3 }),
                MessageAction::MessageActionHistoryClear(
                    MessageActionHistoryClearConstructor {},
                ),
            ),
        ]),
        topics: Box::new(Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        })),
        chats: Box::new(Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        })),
        users: Box::new(Vector::Vector(VectorConstructor {
            field_0: 1,
            field_1: vec![Box::new(User::UserEmpty(UserEmptyConstructor { id: 42 }))],
        })),
    });
    let (page, users) = call_history_page(&response);
    assert_eq!(page.total_count, 7);
    assert_eq!(page.entries.len(), 1);
    let entry = &page.entries[0];
    assert_eq!(entry.message_id, 11);
    assert_eq!(entry.peer_id, 42);
    assert!(!entry.outgoing);
    assert!(entry.video);
    assert_eq!(entry.call_id, 9001);
    assert_eq!(entry.discard_reason, "missed");
    assert_eq!(entry.duration, Some(0));
    assert!(users.is_empty());
}
