use super::*;
use mono_proto::latest::api::{
    ChannelForbiddenConstructor, ChatForbiddenConstructor, PrivacyValueAllowAllConstructor, PrivacyValueAllowBotsConstructor,
    PrivacyValueAllowChatParticipantsConstructor, PrivacyValueAllowCloseFriendsConstructor,
    PrivacyValueAllowContactsConstructor, PrivacyValueAllowPremiumConstructor,
    PrivacyValueAllowUsersConstructor, PrivacyValueDisallowAllConstructor,
    PrivacyValueDisallowBotsConstructor, PrivacyValueDisallowChatParticipantsConstructor,
    PrivacyValueDisallowContactsConstructor, PrivacyValueDisallowUsersConstructor,
};

fn allow_users(ids: Vec<i64>) -> PrivacyRule {
    PrivacyRule::PrivacyValueAllowUsers(PrivacyValueAllowUsersConstructor {
        users: boxed_vector(ids),
    })
}

fn disallow_users(ids: Vec<i64>) -> PrivacyRule {
    PrivacyRule::PrivacyValueDisallowUsers(PrivacyValueDisallowUsersConstructor {
        users: boxed_vector(ids),
    })
}

fn refs(rules: &[PrivacyRule]) -> Vec<&PrivacyRule> {
    rules.iter().collect()
}

#[test]
fn audience_rules_map_to_contract_audiences() {
    let everybody = [PrivacyRule::PrivacyValueAllowAll(
        PrivacyValueAllowAllConstructor {},
    )];
    let dto = dto_from_rules(PrivacyKeyDto::About, &refs(&everybody), &[]).unwrap();
    assert_eq!(dto.audience, PrivacyAudienceDto::Everybody);
    assert_eq!(dto.bots, None);

    let contacts = [PrivacyRule::PrivacyValueAllowContacts(
        PrivacyValueAllowContactsConstructor {},
    )];
    let dto = dto_from_rules(PrivacyKeyDto::About, &refs(&contacts), &[]).unwrap();
    assert_eq!(dto.audience, PrivacyAudienceDto::MyContacts);

    let nobody = [PrivacyRule::PrivacyValueDisallowAll(
        PrivacyValueDisallowAllConstructor {},
    )];
    let dto = dto_from_rules(PrivacyKeyDto::About, &refs(&nobody), &[]).unwrap();
    assert_eq!(dto.audience, PrivacyAudienceDto::Nobody);
}

#[test]
fn every_exception_rule_is_carried() {
    let rules = [
        allow_users(vec![11, 12]),
        disallow_users(vec![13]),
        PrivacyRule::PrivacyValueAllowChatParticipants(
            PrivacyValueAllowChatParticipantsConstructor {
                chats: boxed_vector(vec![21]),
            },
        ),
        PrivacyRule::PrivacyValueDisallowChatParticipants(
            PrivacyValueDisallowChatParticipantsConstructor {
                chats: boxed_vector(vec![22, 23]),
            },
        ),
        PrivacyRule::PrivacyValueAllowCloseFriends(PrivacyValueAllowCloseFriendsConstructor {}),
        PrivacyRule::PrivacyValueAllowPremium(PrivacyValueAllowPremiumConstructor {}),
        PrivacyRule::PrivacyValueDisallowBots(PrivacyValueDisallowBotsConstructor {}),
        PrivacyRule::PrivacyValueAllowContacts(PrivacyValueAllowContactsConstructor {}),
    ];
    let chats = [
        Chat::ChatForbidden(ChatForbiddenConstructor {
            id: 21,
            title: String::new(),
        }),
        Chat::ChannelForbidden(ChannelForbiddenConstructor {
            flags: 0,
            broadcast: None,
            megagroup: None,
            monoforum: None,
            id: 22,
            access_hash: 0,
            title: String::new(),
            until_date: None,
        }),
        Chat::ChatForbidden(ChatForbiddenConstructor {
            id: 23,
            title: String::new(),
        }),
    ];
    let chat_refs: Vec<&Chat> = chats.iter().collect();
    let dto = dto_from_rules(PrivacyKeyDto::ProfilePhoto, &refs(&rules), &chat_refs).unwrap();
    assert_eq!(dto.key, PrivacyKeyDto::ProfilePhoto);
    assert_eq!(dto.audience, PrivacyAudienceDto::MyContacts);
    assert_eq!(dto.always_allow_user_ids, vec![11, 12]);
    assert_eq!(dto.never_allow_user_ids, vec![13]);
    assert_eq!(dto.always_allow_chat_ids, vec![-21]);
    assert_eq!(dto.never_allow_chat_ids, vec![-1_000_000_000_022, -23]);
    assert!(dto.allow_close_friends);
    assert!(dto.allow_premium);
    assert_eq!(dto.bots, Some(false));
}

#[test]
fn allow_bots_maps_to_true() {
    let rules = [
        PrivacyRule::PrivacyValueAllowBots(PrivacyValueAllowBotsConstructor {}),
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
    ];
    let dto = dto_from_rules(PrivacyKeyDto::ChatInvite, &refs(&rules), &[]).unwrap();
    assert_eq!(dto.bots, Some(true));
}

#[test]
fn unrepresentable_rule_combinations_fail_by_name() {
    let disallow_contacts = [
        PrivacyRule::PrivacyValueDisallowContacts(PrivacyValueDisallowContactsConstructor {}),
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
    ];
    let error = dto_from_rules(PrivacyKeyDto::PhoneNumber, &refs(&disallow_contacts), &[])
        .unwrap_err()
        .to_string();
    assert!(error.contains("PRIVACY_RULES_UNSUPPORTED"), "{error}");
    assert!(error.contains("privacyValueDisallowContacts"), "{error}");

    let no_audience = [allow_users(vec![11])];
    let error = dto_from_rules(PrivacyKeyDto::Birthday, &refs(&no_audience), &[])
        .unwrap_err()
        .to_string();
    assert!(error.contains("PRIVACY_RULES_UNSUPPORTED"), "{error}");
    assert!(error.contains("no audience rule"), "{error}");

    let conflicting = [
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
        PrivacyRule::PrivacyValueDisallowAll(PrivacyValueDisallowAllConstructor {}),
    ];
    assert!(dto_from_rules(PrivacyKeyDto::Forwards, &refs(&conflicting), &[]).is_err());

    let both_bots = [
        PrivacyRule::PrivacyValueAllowBots(PrivacyValueAllowBotsConstructor {}),
        PrivacyRule::PrivacyValueDisallowBots(PrivacyValueDisallowBotsConstructor {}),
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
    ];
    assert!(dto_from_rules(PrivacyKeyDto::Forwards, &refs(&both_bots), &[]).is_err());
}

fn settings_value() -> PrivacySettingsDto {
    PrivacySettingsDto {
        key: PrivacyKeyDto::ProfilePhoto,
        audience: PrivacyAudienceDto::Everybody,
        always_allow_user_ids: Vec::new(),
        never_allow_user_ids: Vec::new(),
        always_allow_chat_ids: Vec::new(),
        never_allow_chat_ids: Vec::new(),
        allow_close_friends: false,
        allow_premium: false,
        bots: None,
    }
}

fn input_user(user_id: i64) -> Box<InputUser> {
    Box::new(InputUser::InputUser(InputUserConstructor {
        user_id,
        access_hash: 1,
    }))
}

#[test]
fn chat_ids_round_trip_between_raw_tl_and_peer_id_encoding() {
    // Basic group 45 <-> -45, channel 123 <-> -1000000000123.
    let rules = [
        PrivacyRule::PrivacyValueAllowChatParticipants(
            PrivacyValueAllowChatParticipantsConstructor {
                chats: boxed_vector(vec![45, 123]),
            },
        ),
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
    ];
    let chats = [
        Chat::ChatForbidden(ChatForbiddenConstructor {
            id: 45,
            title: String::new(),
        }),
        Chat::ChannelForbidden(ChannelForbiddenConstructor {
            flags: 0,
            broadcast: None,
            megagroup: None,
            monoforum: None,
            id: 123,
            access_hash: 0,
            title: String::new(),
            until_date: None,
        }),
    ];
    let chat_refs: Vec<&Chat> = chats.iter().collect();
    let dto = dto_from_rules(PrivacyKeyDto::ProfilePhoto, &refs(&rules), &chat_refs).unwrap();
    assert_eq!(dto.always_allow_chat_ids, vec![-45, -1_000_000_000_123]);

    let built = build_input_rules(&dto, Vec::new(), Vec::new()).unwrap();
    let InputPrivacyRule::InputPrivacyValueAllowChatParticipants(allow) = built[0].as_ref()
    else {
        panic!("first rule must allow chat participants");
    };
    assert_eq!(vector_items(&allow.chats), &[45, 123]);
}

#[test]
fn unknown_or_unencoded_chat_ids_fail_by_name() {
    let rules = [
        PrivacyRule::PrivacyValueAllowChatParticipants(
            PrivacyValueAllowChatParticipantsConstructor {
                chats: boxed_vector(vec![45]),
            },
        ),
        PrivacyRule::PrivacyValueAllowAll(PrivacyValueAllowAllConstructor {}),
    ];
    let error = dto_from_rules(PrivacyKeyDto::ProfilePhoto, &refs(&rules), &[])
        .unwrap_err()
        .to_string();
    assert!(error.contains("PRIVACY_EXCEPTION_CHAT_UNKNOWN"), "{error}");

    let mut value = settings_value();
    value.always_allow_chat_ids = vec![45];
    let error = build_input_rules(&value, Vec::new(), Vec::new())
        .unwrap_err()
        .to_string();
    assert!(error.contains("PRIVACY_EXCEPTION_CHAT_UNKNOWN"), "{error}");
}

#[test]
fn input_rules_order_disallow_before_allow_and_audience_last() {
    let mut value = settings_value();
    value.always_allow_user_ids = vec![11];
    value.never_allow_user_ids = vec![12];
    value.always_allow_chat_ids = vec![-45];
    value.never_allow_chat_ids = vec![-1_000_000_000_123];
    let built = build_input_rules(&value, vec![input_user(11)], vec![input_user(12)]).unwrap();
    let names: Vec<&str> = built
        .iter()
        .map(|rule| match rule.as_ref() {
            InputPrivacyRule::InputPrivacyValueDisallowUsers(_) => "disallowUsers",
            InputPrivacyRule::InputPrivacyValueAllowUsers(_) => "allowUsers",
            InputPrivacyRule::InputPrivacyValueDisallowChatParticipants(_) => {
                "disallowChatParticipants"
            }
            InputPrivacyRule::InputPrivacyValueAllowChatParticipants(_) => "allowChatParticipants",
            InputPrivacyRule::InputPrivacyValueAllowAll(_) => "allowAll",
            _ => "other",
        })
        .collect();
    assert_eq!(
        names,
        vec![
            "disallowUsers",
            "allowUsers",
            "disallowChatParticipants",
            "allowChatParticipants",
            "allowAll",
        ]
    );
}
