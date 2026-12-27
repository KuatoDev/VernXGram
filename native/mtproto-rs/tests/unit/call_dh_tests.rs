use super::*;

const DH_PRIME: &str = concat!(
    "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD1",
    "29024E088A67CC74020BBEA63B139B22514A08798E3404DD",
    "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245",
    "E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED",
    "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3D",
    "C2007CB8A163BF0598DA48361C55D39A69163FA8FD24CF5F",
    "83655D23DCA3AD961C62F356208552BB9ED529077096966D",
    "670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B",
    "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9",
    "DE2BCBF6955817183995497CEA956AE515D2261898FA0510",
    "15728E5A8AACAA68FFFFFFFFFFFFFFFF",
);

fn prime_bytes() -> Vec<u8> {
    BigUint::parse_bytes(DH_PRIME.as_bytes(), 16)
        .unwrap()
        .to_bytes_be()
}

#[test]
fn two_sessions_derive_the_same_key_and_fingerprint() {
    let p = prime_bytes();
    assert_eq!(p.len(), 256);
    let a = create_call_dh(2, p.clone(), vec![7; 256]).unwrap();
    let b = create_call_dh(2, p, vec![9; 256]).unwrap();
    assert_eq!(a.public_value.len(), 256);
    assert_eq!(a.public_hash, sha256(&a.public_value).to_vec());
    // Initiator derives from g_b; acceptor verifies g_a against g_a_hash.
    let key_a = derive_call_key(a.session_id, b.public_value.clone(), None).unwrap();
    let key_b = derive_call_key(b.session_id, a.public_value.clone(), Some(a.public_hash)).unwrap();
    assert_eq!(key_a.key.len(), 256);
    assert_eq!(key_a.key, key_b.key);
    assert_eq!(key_a.key_fingerprint, key_b.key_fingerprint);
    assert_eq!(key_a.key_fingerprint, auth_key_id(&key_a.key));
}

#[test]
fn fingerprint_is_low_64_bits_of_sha1() {
    assert_eq!(auth_key_id(&[0_u8; 256]), -7_954_749_645_261_174_607);
    let seq: Vec<u8> = (0..=255_u8).collect();
    assert_eq!(auth_key_id(&seq), -3_972_359_982_579_920_590);
}

#[test]
fn create_rejects_bad_group_and_inputs() {
    let p = prime_bytes();
    assert!(create_call_dh(1, p.clone(), vec![1; 256]).is_err());
    assert!(create_call_dh(8, p.clone(), vec![1; 256]).is_err());
    assert!(create_call_dh(-2, p.clone(), vec![1; 256]).is_err());
    assert!(create_call_dh(2, p[..255].to_vec(), vec![1; 256]).is_err());
    assert!(create_call_dh(2, p.clone(), Vec::new()).is_err());
    // Composite 2048-bit modulus (prime - 1 is even) must fail primality.
    let mut composite = p.clone();
    composite[255] -= 1;
    assert!(create_call_dh(2, composite, vec![1; 256]).is_err());
}

#[test]
fn derive_rejects_bad_peer_value_hash_and_reuse() {
    let p = prime_bytes();
    let a = create_call_dh(2, p.clone(), vec![3; 256]).unwrap();
    // g_a_hash mismatch: session is consumed even on failure.
    assert!(derive_call_key(a.session_id, vec![4; 256], Some(vec![0; 32])).is_err());
    assert!(derive_call_key(a.session_id, vec![4; 256], None).is_err());

    let b = create_call_dh(2, p.clone(), vec![3; 256]).unwrap();
    let mut one = vec![0_u8; 256];
    one[255] = 1;
    assert!(derive_call_key(b.session_id, one, None).is_err());

    let c = create_call_dh(2, p, vec![3; 256]).unwrap();
    assert!(derive_call_key(c.session_id, vec![4; 255], None).is_err());

    let d = create_call_dh(2, prime_bytes(), vec![3; 256]).unwrap();
    destroy_call_dh(d.session_id);
    assert!(derive_call_key(d.session_id, vec![4; 256], None).is_err());
    assert!(derive_call_key(u64::MAX, vec![4; 256], None).is_err());
}

#[test]
fn dh_config_dto_validates_server_reply() {
    use mono_proto::latest::api::{
        MessagesDhConfigConstructor, MessagesDhConfigNotModifiedConstructor,
    };
    let not_modified = dh_config_dto(
        MessagesDhConfig::MessagesDhConfigNotModified(MessagesDhConfigNotModifiedConstructor {
            random: vec![5; 256],
        }),
        3,
    )
    .unwrap();
    assert!(not_modified.not_modified);
    assert_eq!(not_modified.version, 3);
    assert!(not_modified.p.is_empty());

    let full = dh_config_dto(
        MessagesDhConfig::MessagesDhConfig(MessagesDhConfigConstructor {
            g: 2,
            p: prime_bytes(),
            version: 4,
            random: vec![5; 256],
        }),
        3,
    )
    .unwrap();
    assert!(!full.not_modified);
    assert_eq!(full.version, 4);

    let short_random = dh_config_dto(
        MessagesDhConfig::MessagesDhConfigNotModified(MessagesDhConfigNotModifiedConstructor {
            random: vec![5; 16],
        }),
        3,
    );
    assert!(short_random.is_err());
}
