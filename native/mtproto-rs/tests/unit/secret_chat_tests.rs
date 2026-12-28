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
        peer_layer_known: true,
        mtproto2_seen: true,
        notified_layer: 216,
    }
}

fn text_message(random_id: i64, text: &str, ttl: i32) -> OutgoingBody {
    OutgoingBody::Text {
        random_id,
        ttl,
        text: text.into(),
        media: None,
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
        file_access_hash: 0,
        file_size: 0,
        file_dc_id: 0,
        file_key_fingerprint: 0,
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
            media,
        } => {
            assert_eq!(text, "halo");
            assert_eq!(ttl, 60);
            assert_eq!(random_id, 11);
            assert!(media.is_none());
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
        bare: false,
        mtproto2: true,
        in_seq_no: 1,
        out_seq_no: 1,
        body: DecodedBody::Text {
            random_id: 1,
            ttl: 0,
            text: "x".into(),
            media: None,
        },
        key_used: KeyUsed::Current,
    };
    assert!(validate_seq(&state, &wrong_parity)
        .unwrap_err()
        .contains("seq_parity_invalid"));
    let ahead = DecodedLayer {
        layer: 216,
        bare: false,
        mtproto2: true,
        in_seq_no: 3,
        out_seq_no: 0,
        body: DecodedBody::Text {
            random_id: 1,
            ttl: 0,
            text: "x".into(),
            media: None,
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
        file: None,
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
            file: None,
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
        file: None,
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
    // Below 46 the old schema + MTProto 1.0 is used; below the layer-8
    // minimum there is no valid format at all.
    let mut admin = test_state(true, key.clone());
    admin.peer_layer = 45;
    let mut old_peer = test_state(false, key.clone());
    old_peer.peer_layer = 45;
    old_peer.mtproto2_seen = false;
    let wire = encrypt_payload(&admin, &text_message(91, "x", 0), 1).unwrap();
    let layer = decrypt_payload(&old_peer, &wire).unwrap();
    assert_eq!(layer.layer, 45);
    assert!(!layer.mtproto2);
    admin.peer_layer = 7;
    let error = encrypt_payload(&admin, &text_message(91, "x", 0), 1)
        .unwrap_err()
        .to_string();
    assert!(error.contains("peer_layer_below_minimum"), "{error}");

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
        file: None,
    });
    state.sent.push(SentPayload {
        seq_no: 2,
        random_id: 4243,
        data: vec![1],
        service: true,
        transmitted: true,
        kind: "noop".into(),
        server_date: 1_700_000_124,
        file: None,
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

fn media_message(random_id: i64, media: SecretMediaDto) -> OutgoingBody {
    OutgoingBody::Text {
        random_id,
        ttl: 60,
        text: String::new(),
        media: Some(media),
    }
}

fn sample_media(kind: &str) -> SecretMediaDto {
    SecretMediaDto {
        kind: kind.into(),
        caption: "keterangan".into(),
        mime_type: match kind {
            "photo" => "image/jpeg",
            "video" => "video/mp4",
            "audio" => "audio/ogg",
            "external_document" => "image/webp",
            _ => "application/pdf",
        }
        .into(),
        file_name: "berkas.pdf".into(),
        size: 123_456,
        width: 800,
        height: 600,
        duration: 12,
        thumb: vec![1, 2, 3, 4],
        thumb_w: 90,
        thumb_h: 68,
        key: vec![7_u8; 32],
        iv: vec![9_u8; 32],
        voice: kind == "audio",
        waveform: vec![1, 2, 3],
        alt: "🔥".into(),
        external_id: 555,
        external_access_hash: 777,
        external_dc_id: 2,
        external_date: 1_700_000_000,
        ..Default::default()
    }
}

#[test]
fn md5_and_file_crypto_vectors() {
    assert_eq!(media_codec::md5_hex(b""), "d41d8cd98f00b204e9800998ecf8427e");
    assert_eq!(media_codec::md5_hex(b"abc"), "900150983cd24fb0d6963f7d28e17f72");
    assert_eq!(
        media_codec::md5_hex(b"The quick brown fox jumps over the lazy dog"),
        "9e107d9d372bb6826bd81d3542a419d6"
    );
    let plaintext: Vec<u8> = (0..100_003).map(|i| (i % 251) as u8).collect();
    let (ciphertext, key, iv) = media_codec::encrypt_file(&plaintext).unwrap();
    assert_eq!(ciphertext.len() % 16, 0);
    assert!(ciphertext.len() >= plaintext.len());
    let fingerprint = media_codec::file_key_fingerprint(&key, &iv);
    let digest = media_codec::md5(&[key.clone(), iv.clone()].concat());
    assert_eq!(
        fingerprint,
        i32::from_le_bytes(digest[..4].try_into().unwrap())
            ^ i32::from_le_bytes(digest[4..8].try_into().unwrap())
    );
    let decrypted =
        media_codec::decrypt_file(&ciphertext, &key, &iv, plaintext.len() as i64).unwrap();
    assert_eq!(decrypted, plaintext);
    // Wrong key must not reproduce the plaintext.
    let wrong = media_codec::decrypt_file(&ciphertext, &[1_u8; 32], &iv, 64).unwrap();
    assert_ne!(wrong, plaintext[..64]);
}

#[test]
fn media_roundtrip_every_peer_layer() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    for peer_layer in [8, 17, 20, 23, 45, 46, 66, 73, 101, 143, 216] {
        for kind in ["photo", "video", "document", "audio"] {
            let mut admin = test_state(true, key.clone());
            admin.peer_layer = peer_layer;
            let mut peer = test_state(false, key.clone());
            peer.peer_layer = peer_layer;
            peer.mtproto2_seen = peer_layer >= 46;
            let media = sample_media(kind);
            let wire = encrypt_payload(&admin, &media_message(301, media.clone()), 1).unwrap();
            let layer = decrypt_payload(&peer, &wire)
                .unwrap_or_else(|e| panic!("layer {peer_layer} kind {kind}: {e}"));
            match layer.body {
                DecodedBody::Text { media: decoded, .. } => {
                    let decoded = decoded.expect("media present");
                    assert_eq!(decoded.kind, kind, "layer {peer_layer}");
                    assert_eq!(decoded.size, media.size, "layer {peer_layer} {kind}");
                    assert_eq!(decoded.key, media.key, "layer {peer_layer} {kind}");
                    assert_eq!(decoded.iv, media.iv, "layer {peer_layer} {kind}");
                    if peer_layer >= 45 && kind != "audio" {
                        assert_eq!(decoded.caption, "keterangan", "layer {peer_layer} {kind}");
                    }
                }
                _ => panic!("expected text body"),
            }
        }
        // Sticker external document exists from layer 23.
        let mut admin = test_state(true, key.clone());
        admin.peer_layer = peer_layer;
        let result = encrypt_payload(
            &admin,
            &media_message(302, sample_media("external_document")),
            1,
        );
        if peer_layer < 23 {
            assert!(
                result.unwrap_err().to_string().contains("media_sticker_unsupported"),
                "layer {peer_layer}"
            );
        } else {
            let mut peer = test_state(false, key.clone());
            peer.peer_layer = peer_layer;
            peer.mtproto2_seen = peer_layer >= 46;
            let layer = decrypt_payload(&peer, &result.unwrap()).unwrap();
            match layer.body {
                DecodedBody::Text { media: decoded, .. } => {
                    let decoded = decoded.expect("media present");
                    assert_eq!(decoded.kind, "external_document");
                    assert_eq!(decoded.external_id, 555);
                    assert_eq!(decoded.external_access_hash, 777);
                }
                _ => panic!("expected text body"),
            }
        }
    }
}

#[test]
fn manual_codec_matches_generated_schema() {
    use mono_proto::codec::{BoxedDecode, Decoder, Limits};
    // Layer 216 photo with caption, decoded by the generated types.
    let body = media_codec::encode_body(
        216,
        &media_message(401, sample_media("photo")),
        0,
        1,
        &[3_u8; 15],
    )
    .unwrap();
    let mut decoder = Decoder::new(&body, Limits::default()).unwrap();
    let decoded =
        mono_proto::secret_chat::layer_216::DecryptedMessageLayer::decode_boxed(&mut decoder)
            .unwrap();
    decoder.finish().unwrap();
    let mono_proto::secret_chat::layer_216::DecryptedMessageLayer::DecryptedMessageLayer(layer) =
        decoded;
    assert_eq!(layer.layer, 216);
    match *layer.message {
        mono_proto::secret_chat::layer_216::DecryptedMessage::DecryptedMessage(message) => {
            assert_eq!(message.random_id, 401);
            match *message.media.expect("media") {
                mono_proto::secret_chat::layer_216::DecryptedMessageMedia::DecryptedMessageMediaPhoto(photo) => {
                    assert_eq!(photo.caption, "keterangan");
                    assert_eq!(photo.size, 123_456);
                    assert_eq!(photo.key, vec![7_u8; 32]);
                }
                _ => panic!("expected photo"),
            }
        }
        _ => panic!("expected message"),
    }
    // Layer 23 external document, decoded by the generated types.
    let body = media_codec::encode_body(
        23,
        &media_message(402, sample_media("external_document")),
        0,
        1,
        &[3_u8; 15],
    )
    .unwrap();
    let mut decoder = Decoder::new(&body, Limits::default()).unwrap();
    let decoded =
        mono_proto::secret_chat::layer_23::DecryptedMessageLayer::decode_boxed(&mut decoder)
            .unwrap();
    decoder.finish().unwrap();
    let mono_proto::secret_chat::layer_23::DecryptedMessageLayer::DecryptedMessageLayer(layer) =
        decoded;
    match *layer.message {
        mono_proto::secret_chat::layer_23::DecryptedMessage::DecryptedMessage(message) => {
            match *message.media {
                mono_proto::secret_chat::layer_23::DecryptedMessageMedia::DecryptedMessageMediaExternalDocument(doc) => {
                    assert_eq!(doc.id, 555);
                    assert_eq!(doc.access_hash, 777);
                    assert_eq!(doc.dc_id, 2);
                }
                _ => panic!("expected external document"),
            }
        }
        _ => panic!("expected message"),
    }
    // Bare layer-8 service + notifyLayer action, generated decode of
    // the service wrapper shape.
    let body = media_codec::encode_body(
        8,
        &service_message(403, InternalAction::SetTtl(30)),
        0,
        1,
        &[3_u8; 15],
    )
    .unwrap();
    let mut decoder = Decoder::new(&body, Limits::default()).unwrap();
    let decoded =
        mono_proto::secret_chat::layer_8::DecryptedMessage::decode_boxed(&mut decoder).unwrap();
    decoder.finish().unwrap();
    match decoded {
        mono_proto::secret_chat::layer_8::DecryptedMessage::DecryptedMessageService(service) => {
            assert_eq!(service.random_id, 403);
        }
        _ => panic!("expected service"),
    }
}

#[test]
fn old_peer_notify_and_media_process_end_to_end() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    // Our side starts from the official assumption (46, unknown).
    let mut ours = test_state(false, key.clone());
    ours.peer_layer = 46;
    ours.peer_layer_known = false;
    ours.mtproto2_seen = false;
    ours.notified_layer = 46;
    // Old peer (layer 20) notifies inside the wrapper, MTProto 1.0.
    let mut old = test_state(true, key.clone());
    old.peer_layer = 20;
    let notify = encrypt_payload(
        &old,
        &service_message(501, InternalAction::NotifyLayer(20)),
        1,
    )
    .unwrap();
    let result = process_secret_message(0, ours.to_json().unwrap(), incoming(501, 10, notify))
        .unwrap();
    assert!(result.error.is_empty(), "{}", result.error);
    let state = SecretState::from_json(&result.state_json).unwrap();
    assert_eq!(state.peer_layer, 20);
    assert!(state.peer_layer_known);
    assert!(state.pending_notify_layer);
    // Flush materialises our NotifyLayer in the peer's format.
    let flushed = flush_secret_pending(0, result.state_json).unwrap();
    let state = SecretState::from_json(&flushed.state_json).unwrap();
    let payload = state
        .sent
        .iter()
        .find(|sent| sent.kind == "notify_layer" && !sent.transmitted)
        .expect("notify payload reserved");
    let mut old_view = test_state(true, key.clone());
    old_view.peer_layer = 20;
    old_view.mtproto2_seen = false;
    let layer = decrypt_payload(&old_view, &payload.data).unwrap();
    assert_eq!(layer.layer, 20);
    assert!(!layer.mtproto2);
    // Incoming photo from the old peer is delivered with its file
    // identity, not dropped as unsupported.
    let photo = encrypt_payload(&old, &media_message(502, sample_media("photo")), 3).unwrap();
    let mut with_file = incoming(502, 11, photo);
    with_file.file_id = 9001;
    with_file.file_access_hash = 4242;
    with_file.file_size = 123_472;
    with_file.file_dc_id = 2;
    with_file.file_key_fingerprint = -12345;
    let result = process_secret_message(0, flushed.state_json, with_file).unwrap();
    assert!(result.error.is_empty(), "{}", result.error);
    let plain = &result.messages[0];
    assert_eq!(plain.media.as_ref().unwrap().kind, "photo");
    assert_eq!(plain.file_id, 9001);
    assert_eq!(plain.file_access_hash, 4242);
    // Bare layer-8 text from a very old peer: no seq wrapper.
    let mut ancient = test_state(true, key.clone());
    ancient.peer_layer = 8;
    let bare = encrypt_payload(&ancient, &text_message(503, "halo lama", 0), 5).unwrap();
    let result = process_secret_message(0, result.state_json, incoming(503, 12, bare)).unwrap();
    assert!(result.error.is_empty(), "{}", result.error);
    assert_eq!(result.messages[0].text, "halo lama");
    // A NotifyLayer value below the layer-8 minimum is named, never
    // raw. The wrapper stays at layer 20: below 17 the action does not
    // exist in the schema at all.
    let mut below = test_state(true, key.clone());
    below.peer_layer = 20;
    let wire = encrypt_payload(
        &below,
        &service_message(504, InternalAction::NotifyLayer(7)),
        7,
    )
    .unwrap();
    let result = process_secret_message(0, result.state_json, incoming(504, 13, wire)).unwrap();
    assert!(
        result.error.contains("peer_layer_below_minimum"),
        "{}",
        result.error
    );
}

#[test]
fn file_migrate_dc_parses_only_file_migration() {
    assert_eq!(
        file_migrate_dc(&MtprotoError::Message("FILE_MIGRATE_4".into())),
        Some(4)
    );
    assert_eq!(
        file_migrate_dc(&MtprotoError::Message("RPC 303: FILE_MIGRATE_2".into())),
        Some(2)
    );
    assert_eq!(
        file_migrate_dc(&MtprotoError::Message("MIGRATE_4".into())),
        None
    );
    assert_eq!(
        file_migrate_dc(&MtprotoError::Message("FILE_MIGRATE_0".into())),
        None
    );
}

#[test]
fn notify_layer_never_sent_below_layer_17() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    for peer_layer in [8, 16] {
        let mut state = test_state(false, key.clone());
        state.peer_layer = peer_layer;
        state.notified_layer = 0;
        state.pending_notify_layer = true;
        reserve_service(&mut state, notify_layer_action(), "notify_layer").unwrap();
        assert!(state.sent.is_empty(), "layer {peer_layer}");
        assert_eq!(state.notified_layer, peer_layer);
        assert!(!state.pending_notify_layer);
        // The codec itself refuses the action in that schema too.
        let error = media_codec::encode_body(
            peer_layer,
            &service_message(601, InternalAction::NotifyLayer(216)),
            0,
            1,
            &[3_u8; 15],
        )
        .unwrap_err()
        .to_string();
        assert!(
            error.contains("service_action_unsupported_at_peer_layer"),
            "layer {peer_layer}: {error}"
        );
    }
    // From layer 17 the notification is reserved as before.
    let mut state = test_state(false, key.clone());
    state.peer_layer = 17;
    state.notified_layer = 0;
    reserve_service(&mut state, notify_layer_action(), "notify_layer").unwrap();
    assert_eq!(state.sent.len(), 1);
    assert_eq!(state.notified_layer, 17);

    // End to end: a bare layer-8 message teaches us the peer layer and
    // counts as notified without queueing a NotifyLayer payload.
    let mut ours = test_state(false, key.clone());
    ours.peer_layer = 46;
    ours.peer_layer_known = false;
    ours.mtproto2_seen = false;
    ours.notified_layer = 46;
    let mut ancient = test_state(true, key);
    ancient.peer_layer = 8;
    let bare = encrypt_payload(&ancient, &text_message(602, "halo lama", 0), 1).unwrap();
    let result = process_secret_message(0, ours.to_json().unwrap(), incoming(602, 10, bare))
        .unwrap();
    assert!(result.error.is_empty(), "{}", result.error);
    let state = SecretState::from_json(&result.state_json).unwrap();
    assert_eq!(state.peer_layer, 8);
    assert_eq!(state.notified_layer, 8);
    assert!(!state.pending_notify_layer);
    assert!(state.sent.iter().all(|sent| sent.kind != "notify_layer"));
}

#[test]
fn audio_caption_rides_message_text_at_every_layer() {
    let key: Vec<u8> = (0..256).map(|i| i as u8).collect();
    for peer_layer in [8, 44, 45, 216] {
        let (text, media) = place_caption(peer_layer, sample_media("audio"), "suara".into());
        assert_eq!(text, "suara", "layer {peer_layer}");
        assert!(media.caption.is_empty(), "layer {peer_layer}");
        let mut admin = test_state(true, key.clone());
        admin.peer_layer = peer_layer;
        let mut peer = test_state(false, key.clone());
        peer.peer_layer = peer_layer;
        peer.mtproto2_seen = peer_layer >= 46;
        let body = OutgoingBody::Text {
            random_id: 701,
            ttl: 0,
            text,
            media: Some(media),
        };
        let wire = encrypt_payload(&admin, &body, 1).unwrap();
        let layer = decrypt_payload(&peer, &wire).unwrap();
        match layer.body {
            DecodedBody::Text { text, media, .. } => {
                assert_eq!(text, "suara", "layer {peer_layer}");
                assert_eq!(media.expect("audio media").kind, "audio");
            }
            _ => panic!("expected text body"),
        }
    }
    // Photo keeps the media caption field from layer 45.
    let (text, media) = place_caption(216, sample_media("photo"), "foto".into());
    assert!(text.is_empty());
    assert_eq!(media.caption, "foto");
}
