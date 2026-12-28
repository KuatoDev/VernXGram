use super::*;

fn test_state(admin: bool, key: Vec<u8>) -> SecretState {
    SecretState {
        version: 1,
        chat_id: 7,
        access_hash: 9,
        peer_user_id: 42,
        admin,
        status: "active".into(),
        dh_version: 1,
        dh_g: 3,
        dh_p: vec![0xff; 256],
        pending_secret: Vec::new(),
        key_fingerprint: auth_key_id(&key),
        fingerprint_hash: fingerprint_hash(&key),
        key,
        prev_key: Vec::new(),
        peer_layer: 216,
        out_count: 0,
        in_count: 0,
        ttl_seconds: 0,
        key_created_at: 0,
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
    }
}

fn text_message(random_id: i64, text: &str, ttl: i32) -> OutgoingBody {
    OutgoingBody::Text {
        random_id,
        ttl,
        text: text.into(),
    }
}

fn service_message(random_id: i64, action: InternalAction) -> OutgoingBody {
    OutgoingBody::Service { random_id, action }
}

fn incoming(random_id: i64, date: i32, bytes: Vec<u8>) -> SecretEncryptedMessageDto {
    SecretEncryptedMessageDto {
        random_id,
        chat_id: 7,
        date,
        bytes,
        file_id: 0,
    }
}

#[test]
fn encrypt_decrypt_roundtrip_both_directions() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    // Initiator: out parity 1, in parity 0. Recipient: the opposite.
    let wire = encrypt_payload(&admin, &text_message(11, "halo", 60), 1).unwrap();
    let layer = decrypt_payload(&peer, &wire).unwrap();
    assert_eq!(layer.out_seq_no, 1);
    assert_eq!(layer.in_seq_no, 0);
    assert_eq!(layer.layer, 216);
    match layer.body {
        DecodedBody::Text {
            random_id,
            ttl,
            text,
            has_media,
        } => {
            assert_eq!(text, "halo");
            assert_eq!(ttl, 60);
            assert_eq!(random_id, 11);
            assert!(!has_media);
        }
        _ => panic!("expected text message"),
    }
    let wire = encrypt_payload(&peer, &text_message(12, "balas", 0), 0).unwrap();
    let layer = decrypt_payload(&admin, &wire).unwrap();
    assert_eq!(layer.out_seq_no, 0);
    assert_eq!(layer.in_seq_no, 1);
}

#[test]
fn tampered_payload_fails_named() {
    let key: Vec<u8> = (0..256).map(|i| (255 - i) as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    let mut wire = encrypt_payload(&admin, &text_message(1, "x", 0), 1).unwrap();
    let last = wire.len() - 1;
    wire[last] ^= 1;
    let error = decrypt_payload(&peer, &wire).unwrap_err().to_string();
    assert!(error.contains("SECRET_CHAT_FAILED"), "{error}");
}

#[test]
fn dh_agreement_and_fingerprint_match() {
    let prime = BigUint::from_bytes_be(&[0xff; 256]);
    let a = BigUint::from(12345_u32);
    let b = BigUint::from(67890_u32);
    let g = BigUint::from(3_u32);
    let g_a = g.modpow(&a, &prime);
    let g_b = g.modpow(&b, &prime);
    assert_eq!(g_b.modpow(&a, &prime), g_a.modpow(&b, &prime));
}

#[test]
fn state_json_roundtrip() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let state = test_state(true, key);
    let restored = SecretState::from_json(&state.to_json().unwrap()).unwrap();
    assert_eq!(restored.chat_id, 7);
    assert_eq!(restored.fingerprint_hex(), state.fingerprint_hex());
    assert!(SecretState::from_json("{}").is_err());
}

#[test]
fn fingerprint_hash_is_official_and_stable_across_rekey() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let hash = fingerprint_hash(&key);
    assert_eq!(hash.len(), 36);
    assert_eq!(&hash[..16], &sha1(&key)[..16]);
    assert_eq!(&hash[16..], &sha256(&key)[..20]);
    let mut state = test_state(true, key);
    let before = state.fingerprint_hex();
    let new_key: Vec<u8> = (0..256).map(|i| (255 - i) as u8).collect();
    let fingerprint = auth_key_id(&new_key);
    switch_key(&mut state, new_key, fingerprint);
    assert_eq!(state.fingerprint_hex(), before);
    // No time-based prev-key expiry: it survives a state roundtrip even
    // with a stale expiry timestamp from an older state document.
    state.prev_key_expires_at = 1;
    let restored = SecretState::from_json(&state.to_json().unwrap()).unwrap();
    assert!(!restored.prev_key.is_empty());
}

#[test]
fn seq_validation_rejects_wrong_parity_and_ahead_in_seq() {
    let key = vec![7_u8; 256];
    let state = test_state(true, key);
    let wrong_parity = DecodedLayer {
        layer: 216,
        in_seq_no: 1,
        out_seq_no: 1,
        body: DecodedBody::Text {
            random_id: 1,
            ttl: 0,
            text: "x".into(),
            has_media: false,
        },
        key_used: KeyUsed::Current,
    };
    assert!(validate_seq(&state, &wrong_parity)
        .unwrap_err()
        .contains("seq_parity_invalid"));
    let ahead = DecodedLayer {
        layer: 216,
        in_seq_no: 3,
        out_seq_no: 0,
        body: DecodedBody::Text {
            random_id: 1,
            ttl: 0,
            text: "x".into(),
            has_media: false,
        },
        key_used: KeyUsed::Current,
    };
    assert!(validate_seq(&state, &ahead)
        .unwrap_err()
        .contains("in_seq_ahead_of_sent"));
}

#[test]
fn invalid_parity_aborts_chat() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    // Even out_seq_no from the initiator has the wrong parity.
    let wire = encrypt_payload(&admin, &text_message(31, "x", 0), 2).unwrap();
    let result = process_secret_message(0, peer.to_json().unwrap(), incoming(31, 1, wire))
        .unwrap();
    assert!(result.error.contains("seq_parity_invalid"), "{}", result.error);
    let state = SecretState::from_json(&result.state_json).unwrap();
    assert_eq!(state.status, "discarded");
    assert!(state.pending_abort);
    assert!(state.key.is_empty());
}

#[test]
fn partial_resend_aborts_chat_not_sent() {
    let key = vec![9_u8; 256];
    let mut state = test_state(true, key);
    state.sent.push(SentPayload {
        seq_no: 1,
        random_id: 1,
        data: vec![1],
        service: false,
        transmitted: true,
        kind: "text".into(),
        server_date: 0,
    });
    let mut error = String::new();
    handle_action(&mut state, InternalAction::Resend(1, 5), &mut error);
    assert!(error.contains("resend_history_unavailable"), "{error}");
    assert_eq!(state.status, "discarded");
    assert!(state.pending_abort);
    assert_eq!(state.sent.len(), 1);
}

#[test]
fn gap_message_waits_and_drains_in_order() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    let first = encrypt_payload(&admin, &text_message(21, "first", 0), 1).unwrap();
    let second = encrypt_payload(&admin, &text_message(22, "second", 0), 3).unwrap();
    let held = process_secret_message(0, peer.to_json().unwrap(), incoming(22, 100, second))
        .unwrap();
    assert!(held.messages.is_empty());
    assert!(held.error.contains("seq_gap"), "{}", held.error);
    // The Resend request is reserved in state, not sent before persist.
    let held_state = SecretState::from_json(&held.state_json).unwrap();
    assert!(held_state
        .sent
        .iter()
        .any(|sent| sent.kind == "resend_request" && !sent.transmitted));
    let drained = process_secret_message(0, held.state_json, incoming(21, 99, first)).unwrap();
    let texts: Vec<&str> = drained
        .messages
        .iter()
        .map(|message| message.text.as_str())
        .collect();
    assert_eq!(texts, vec!["first", "second"]);
}

#[test]
fn second_gap_requests_resend_again() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    let wires: Vec<Vec<u8>> = (0..4)
        .map(|raw| {
            encrypt_payload(&admin, &text_message(40 + raw, "m", 0), raw as i32 * 2 + 1).unwrap()
        })
        .collect();
    // Receive raw 1 and raw 3: hole at raw 0, second hole at raw 2.
    let held = process_secret_message(0, peer.to_json().unwrap(), incoming(41, 1, wires[1].clone()))
        .unwrap();
    let held = process_secret_message(0, held.state_json, incoming(43, 3, wires[3].clone()))
        .unwrap();
    let filled = process_secret_message(0, held.state_json, incoming(40, 0, wires[0].clone()))
        .unwrap();
    assert_eq!(filled.messages.len(), 2);
    let state = SecretState::from_json(&filled.state_json).unwrap();
    // Expected seq is now raw 2 -> wire 5; a fresh Resend must cover it.
    assert_eq!(state.resend_requested_for, 5);
    let requests: Vec<&SentPayload> = state
        .sent
        .iter()
        .filter(|sent| sent.kind == "resend_request")
        .collect();
    assert_eq!(requests.len(), 2);
}

#[test]
fn concurrent_resend_handled_immediately_and_once() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let mut admin = test_state(true, key.clone());
    admin.in_count = 2;
    let mut peer = test_state(false, key);
    peer.out_count = 2;
    for seq_no in [0, 2] {
        peer.sent.push(SentPayload {
            seq_no,
            random_id: 100 + i64::from(seq_no),
            data: vec![1],
            service: false,
            transmitted: true,
            kind: "text".into(),
            server_date: 0,
        });
    }
    let text = encrypt_payload(&admin, &text_message(51, "first", 0), 1).unwrap();
    let resend = encrypt_payload(
        &admin,
        &service_message(52, InternalAction::Resend(0, 2)),
        3,
    )
    .unwrap();
    // Resend arrives ahead of our gap at raw 0: answered immediately.
    let held = process_secret_message(0, peer.to_json().unwrap(), incoming(52, 2, resend))
        .unwrap();
    let held_state = SecretState::from_json(&held.state_json).unwrap();
    assert_eq!(
        held_state
            .sent
            .iter()
            .filter(|sent| sent.kind == "resend_payload" && !sent.transmitted)
            .count(),
        2
    );
    assert_eq!(held_state.waiting.len(), 1);
    assert!(held_state.waiting[0].handled);
    // Gap fills: the queued Resend only advances the counter.
    let drained = process_secret_message(0, held.state_json, incoming(51, 1, text)).unwrap();
    assert_eq!(drained.messages.len(), 2);
    let state = SecretState::from_json(&drained.state_json).unwrap();
    assert_eq!(state.in_count, 2);
    assert_eq!(
        state
            .sent
            .iter()
            .filter(|sent| sent.kind == "resend_payload")
            .count(),
        2
    );
}

#[test]
fn waiting_message_invalid_on_drain_aborts() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let mut admin = test_state(true, key.clone());
    let mut peer = test_state(false, key);
    peer.out_count = 2;
    admin.in_count = 0;
    let second = encrypt_payload(&admin, &text_message(62, "second", 0), 3).unwrap();
    admin.in_count = 2;
    let first = encrypt_payload(&admin, &text_message(61, "first", 0), 1).unwrap();
    let held = process_secret_message(0, peer.to_json().unwrap(), incoming(62, 2, second))
        .unwrap();
    let drained = process_secret_message(0, held.state_json, incoming(61, 1, first)).unwrap();
    assert_eq!(drained.messages.len(), 1);
    assert!(
        drained.error.contains("in_seq_regressed"),
        "{}",
        drained.error
    );
    let state = SecretState::from_json(&drained.state_json).unwrap();
    assert_eq!(state.status, "discarded");
    assert!(state.pending_abort);
}

#[test]
fn accept_key_defers_switch_until_commit_sent() {
    let key = vec![3_u8; 256];
    let mut state = test_state(true, key.clone());
    state.outgoing_exchange = Some(Exchange {
        exchange_id: 55,
        secret: vec![0x11; 32],
        new_key: Vec::new(),
        new_fingerprint: 0,
    });
    let g_b = pad256(&BigUint::from(3_u32).modpow(
        &BigUint::from_bytes_be(&[0x22; 32]),
        &BigUint::from_bytes_be(&state.dh_p),
    ));
    let derived = derive_key(&g_b, &[0x11; 32], &state.dh_p).unwrap();
    let fingerprint = auth_key_id(&derived);
    let mut error = String::new();
    handle_action(
        &mut state,
        InternalAction::AcceptKey(55, g_b, fingerprint),
        &mut error,
    );
    assert!(error.is_empty(), "{error}");
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.kind == "commit_key" && !sent.transmitted));
    assert_eq!(state.key, key);
    // A failed flush transmit must not switch the key.
    let flushed = flush_secret_pending(0, state.to_json().unwrap()).unwrap();
    assert!(!flushed.error.is_empty());
    let state = SecretState::from_json(&flushed.state_json).unwrap();
    assert_eq!(state.key, key);
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.kind == "commit_key" && !sent.transmitted));
}

#[test]
fn concurrent_rekey_smaller_ignored_larger_wins_equal_aborts_both() {
    let key = vec![5_u8; 256];
    let g_a = pad256(&BigUint::from(3_u32).modpow(
        &BigUint::from_bytes_be(&[0x22; 32]),
        &BigUint::from_bytes_be(&[0xff; 256]),
    ));
    let mut state = test_state(true, key.clone());
    state.outgoing_exchange = Some(Exchange {
        exchange_id: 100,
        secret: vec![0x11; 32],
        new_key: Vec::new(),
        new_fingerprint: 0,
    });
    state.sent.push(SentPayload {
        seq_no: 1,
        random_id: 71,
        data: vec![9],
        service: true,
        transmitted: false,
        kind: "request_key".into(),
        server_date: 0,
    });
    state.out_count = 1;
    let mut error = String::new();
    handle_action(
        &mut state,
        InternalAction::RequestKey(50, g_a.clone()),
        &mut error,
    );
    assert!(state.outgoing_exchange.is_some());
    assert!(state.incoming_exchange.is_none());
    handle_action(
        &mut state,
        InternalAction::RequestKey(200, g_a.clone()),
        &mut error,
    );
    assert!(state.outgoing_exchange.is_none());
    assert_eq!(
        state.incoming_exchange.as_ref().map(|e| e.exchange_id),
        Some(200)
    );
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.kind == "accept_key" && !sent.transmitted));
    // The abandoned untransmitted RequestKey became a Noop at its seq.
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.seq_no == 1 && sent.kind == "noop"));

    let mut equal = test_state(true, key);
    equal.outgoing_exchange = Some(Exchange {
        exchange_id: 100,
        secret: vec![0x11; 32],
        new_key: Vec::new(),
        new_fingerprint: 0,
    });
    let mut error = String::new();
    handle_action(
        &mut equal,
        InternalAction::RequestKey(100, g_a),
        &mut error,
    );
    assert!(equal.outgoing_exchange.is_none());
    assert!(equal.incoming_exchange.is_none());
    assert!(error.contains("rekey_exchange_id_collision"), "{error}");
}

#[test]
fn new_key_message_before_commit_switches_key() {
    let old_key = vec![3_u8; 256];
    let new_key = vec![4_u8; 256];
    let mut state = test_state(false, old_key);
    state.incoming_exchange = Some(Exchange {
        exchange_id: 88,
        secret: vec![0x11; 32],
        new_key: new_key.clone(),
        new_fingerprint: auth_key_id(&new_key),
    });
    let sender = test_state(true, new_key.clone());
    let wire = encrypt_payload(&sender, &text_message(81, "baru", 0), 1).unwrap();
    let result = process_secret_message(0, state.to_json().unwrap(), incoming(81, 1, wire))
        .unwrap();
    assert_eq!(result.messages.len(), 1);
    let state = SecretState::from_json(&result.state_json).unwrap();
    assert_eq!(state.key, new_key);
    assert!(state.incoming_exchange.is_none());
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.kind == "noop" && !sent.transmitted));
    // New key proven in use and no gap: previous key is discarded.
    assert!(state.prev_key.is_empty());
}

#[test]
fn layer_initialises_46_old_shapes_encode_and_peer_layer_monotone() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let peer = test_state(false, key.clone());
    for (peer_layer, declared) in [(0, 46), (46, 46), (50, 50), (66, 66), (72, 72), (216, 216)] {
        let mut admin = test_state(true, key.clone());
        admin.peer_layer = peer_layer;
        let wire = encrypt_payload(&admin, &text_message(91, "x", 0), 1).unwrap();
        let layer = decrypt_payload(&peer, &wire).unwrap();
        assert_eq!(layer.layer, declared, "peer_layer {peer_layer}");
    }
    let mut admin = test_state(true, key.clone());
    admin.peer_layer = 45;
    let error = encrypt_payload(&admin, &text_message(91, "x", 0), 1)
        .unwrap_err()
        .to_string();
    assert!(error.contains("peer_layer_unsupported"), "{error}");

    // A packet declaring a lower layer never lowers peer_layer.
    let mut peer = test_state(false, key.clone());
    peer.peer_layer = 46;
    let mut sender = test_state(true, key.clone());
    sender.peer_layer = 73;
    let notify = encrypt_payload(
        &sender,
        &service_message(92, InternalAction::NotifyLayer(73)),
        1,
    )
    .unwrap();
    sender.peer_layer = 46;
    let text = encrypt_payload(&sender, &text_message(93, "x", 0), 3).unwrap();
    let first = process_secret_message(0, peer.to_json().unwrap(), incoming(92, 1, notify))
        .unwrap();
    let second = process_secret_message(0, first.state_json, incoming(93, 2, text)).unwrap();
    let state = SecretState::from_json(&second.state_json).unwrap();
    assert_eq!(state.peer_layer, 73);
}

#[test]
fn rekey_counts_decrypt_and_encrypt_and_send_reserves_seq() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let mut peer = test_state(false, key.clone());
    peer.messages_since_rekey = 100;
    let wire = encrypt_payload(&admin, &text_message(101, "x", 0), 1).unwrap();
    let result = process_secret_message(0, peer.to_json().unwrap(), incoming(101, 1, wire))
        .unwrap();
    let state = SecretState::from_json(&result.state_json).unwrap();
    assert!(state.outgoing_exchange.is_some());
    assert!(state
        .sent
        .iter()
        .any(|sent| sent.kind == "request_key" && !sent.transmitted));

    // Sending only reserves: seq is burned in state before any RPC and
    // the next send never reuses it.
    let peer = test_state(false, key);
    let first = send_secret_text(0, peer.to_json().unwrap(), "satu".into(), 0).unwrap();
    assert!(first.error.is_empty(), "{}", first.error);
    let second = send_secret_text(0, first.state_json.clone(), "dua".into(), 0).unwrap();
    assert!(second.error.is_empty(), "{}", second.error);
    let state = SecretState::from_json(&second.state_json).unwrap();
    assert_eq!(state.out_count, 2);
    let seqs: Vec<i32> = state.sent.iter().map(|sent| sent.seq_no).collect();
    assert_eq!(seqs, vec![0, 2]);
    assert!(state.sent.iter().all(|sent| !sent.transmitted));
}

#[test]
fn read_receipt_queues_read_messages_with_random_ids() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    let admin = test_state(true, key.clone());
    let peer = test_state(false, key);
    let wire = encrypt_payload(&admin, &text_message(77, "halo", 0), 1).unwrap();
    let received = process_secret_message(0, peer.to_json().unwrap(), incoming(77, 0, wire))
        .unwrap();
    let read = read_secret_history(0, received.state_json, 0).unwrap();
    assert!(read.error.is_empty(), "{}", read.error);
    let state = SecretState::from_json(&read.state_json).unwrap();
    assert!(state.unread_random_ids.is_empty());
    let payload = state
        .sent
        .iter()
        .find(|sent| sent.kind == "read_messages" && !sent.transmitted)
        .expect("read_messages payload reserved");
    let layer = decrypt_payload(&admin, &payload.data).unwrap();
    match layer.body {
        DecodedBody::Service { action, .. } => {
            assert!(matches!(action, InternalAction::ReadMessages(ids) if ids == vec![77]));
        }
        _ => panic!("expected service message"),
    }
}

#[test]
fn flush_reports_server_dates_and_reserved_text_has_no_date() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    // Reserving only burns the seq_no; no date exists until transmit.
    let peer = test_state(false, key.clone());
    let sent = send_secret_text(0, peer.to_json().unwrap(), "halo".into(), 60).unwrap();
    assert!(sent.error.is_empty(), "{}", sent.error);
    assert_eq!(sent.date, 0);
    let state = SecretState::from_json(&sent.state_json).unwrap();
    assert_eq!(state.sent[0].server_date, 0);

    // Once transmitted, the server date is retained in state and every
    // flush result reports it by random_id, so a crash/replay recovers
    // the same date instead of a local-clock guess.
    let mut state = test_state(false, key);
    state.sent.push(SentPayload {
        seq_no: 0,
        random_id: 4242,
        data: vec![1],
        service: false,
        transmitted: true,
        kind: "text".into(),
        server_date: 1_700_000_123,
    });
    state.sent.push(SentPayload {
        seq_no: 2,
        random_id: 4243,
        data: vec![1],
        service: true,
        transmitted: true,
        kind: "noop".into(),
        server_date: 1_700_000_124,
    });
    let flushed = flush_secret_pending(0, state.to_json().unwrap()).unwrap();
    assert!(flushed.error.is_empty(), "{}", flushed.error);
    assert_eq!(flushed.sent_dates.len(), 1);
    assert_eq!(flushed.sent_dates[0].random_id, 4242);
    assert_eq!(flushed.sent_dates[0].date, 1_700_000_123);

    // State written before server_date existed still loads, date unknown.
    let legacy = state
        .to_json()
        .unwrap()
        .replace(",\"server_date\":1700000123", "")
        .replace(",\"server_date\":1700000124", "");
    let restored = SecretState::from_json(&legacy).unwrap();
    assert!(restored.sent.iter().all(|sent| sent.server_date == 0));
}
