//! Per-key privacy rules (`account.getPrivacy` / `account.setPrivacy`,
//! https://core.telegram.org/api/privacy).
//!
//! The DTO carries one base audience plus every exception rule, so a set
//! round-trips the full rule list instead of only the audience the user
//! touched. Rule combinations the DTO cannot represent fail by name
//! instead of being dropped silently.

use mono_proto::latest::api::{
    AccountGetPrivacyRequest, AccountPrivacyRules, AccountSetPrivacyRequest, InputPrivacyKey,
    InputPrivacyKeyAboutConstructor, InputPrivacyKeyAddedByPhoneConstructor,
    InputPrivacyKeyBirthdayConstructor, InputPrivacyKeyChatInviteConstructor,
    InputPrivacyKeyForwardsConstructor, InputPrivacyKeyNoPaidMessagesConstructor,
    InputPrivacyKeyPhoneCallConstructor, InputPrivacyKeyPhoneNumberConstructor,
    InputPrivacyKeyPhoneP2pConstructor, InputPrivacyKeyProfilePhotoConstructor,
    InputPrivacyKeySavedMusicConstructor, InputPrivacyKeyStarGiftsAutoSaveConstructor,
    InputPrivacyKeyStatusTimestampConstructor, InputPrivacyKeyVoiceMessagesConstructor,
    InputPrivacyRule, InputPrivacyValueAllowAllConstructor, InputPrivacyValueAllowBotsConstructor,
    InputPrivacyValueAllowChatParticipantsConstructor,
    InputPrivacyValueAllowCloseFriendsConstructor, InputPrivacyValueAllowContactsConstructor,
    InputPrivacyValueAllowPremiumConstructor, InputPrivacyValueAllowUsersConstructor,
    InputPrivacyValueDisallowAllConstructor, InputPrivacyValueDisallowBotsConstructor,
    InputPrivacyValueDisallowChatParticipantsConstructor,
    Chat, InputPrivacyValueDisallowUsersConstructor, InputUser, InputUserConstructor,
    PrivacyRule, Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{
    PeerKind, chat_id_for_channel, chat_id_for_chat, require_usable_peer, vector_boxed_items,
    vector_items,
};

use crate::{MtprotoError, PrivacyAudienceDto, PrivacyKeyDto, PrivacySettingsDto};

fn input_key(key: PrivacyKeyDto) -> InputPrivacyKey {
    match key {
        PrivacyKeyDto::StatusTimestamp => InputPrivacyKey::InputPrivacyKeyStatusTimestamp(
            InputPrivacyKeyStatusTimestampConstructor {},
        ),
        PrivacyKeyDto::ChatInvite => {
            InputPrivacyKey::InputPrivacyKeyChatInvite(InputPrivacyKeyChatInviteConstructor {})
        }
        PrivacyKeyDto::PhoneCall => {
            InputPrivacyKey::InputPrivacyKeyPhoneCall(InputPrivacyKeyPhoneCallConstructor {})
        }
        PrivacyKeyDto::PhoneP2p => {
            InputPrivacyKey::InputPrivacyKeyPhoneP2p(InputPrivacyKeyPhoneP2pConstructor {})
        }
        PrivacyKeyDto::Forwards => {
            InputPrivacyKey::InputPrivacyKeyForwards(InputPrivacyKeyForwardsConstructor {})
        }
        PrivacyKeyDto::ProfilePhoto => InputPrivacyKey::InputPrivacyKeyProfilePhoto(
            InputPrivacyKeyProfilePhotoConstructor {},
        ),
        PrivacyKeyDto::PhoneNumber => InputPrivacyKey::InputPrivacyKeyPhoneNumber(
            InputPrivacyKeyPhoneNumberConstructor {},
        ),
        PrivacyKeyDto::AddedByPhone => InputPrivacyKey::InputPrivacyKeyAddedByPhone(
            InputPrivacyKeyAddedByPhoneConstructor {},
        ),
        PrivacyKeyDto::VoiceMessages => InputPrivacyKey::InputPrivacyKeyVoiceMessages(
            InputPrivacyKeyVoiceMessagesConstructor {},
        ),
        PrivacyKeyDto::About => {
            InputPrivacyKey::InputPrivacyKeyAbout(InputPrivacyKeyAboutConstructor {})
        }
        PrivacyKeyDto::Birthday => {
            InputPrivacyKey::InputPrivacyKeyBirthday(InputPrivacyKeyBirthdayConstructor {})
        }
        PrivacyKeyDto::StarGiftsAutoSave => InputPrivacyKey::InputPrivacyKeyStarGiftsAutoSave(
            InputPrivacyKeyStarGiftsAutoSaveConstructor {},
        ),
        PrivacyKeyDto::NoPaidMessages => InputPrivacyKey::InputPrivacyKeyNoPaidMessages(
            InputPrivacyKeyNoPaidMessagesConstructor {},
        ),
        PrivacyKeyDto::SavedMusic => {
            InputPrivacyKey::InputPrivacyKeySavedMusic(InputPrivacyKeySavedMusicConstructor {})
        }
    }
}

fn key_name(key: PrivacyKeyDto) -> &'static str {
    match key {
        PrivacyKeyDto::StatusTimestamp => "statusTimestamp",
        PrivacyKeyDto::ChatInvite => "chatInvite",
        PrivacyKeyDto::PhoneCall => "phoneCall",
        PrivacyKeyDto::PhoneP2p => "phoneP2P",
        PrivacyKeyDto::Forwards => "forwards",
        PrivacyKeyDto::ProfilePhoto => "profilePhoto",
        PrivacyKeyDto::PhoneNumber => "phoneNumber",
        PrivacyKeyDto::AddedByPhone => "addedByPhone",
        PrivacyKeyDto::VoiceMessages => "voiceMessages",
        PrivacyKeyDto::About => "about",
        PrivacyKeyDto::Birthday => "birthday",
        PrivacyKeyDto::StarGiftsAutoSave => "starGiftsAutoSave",
        PrivacyKeyDto::NoPaidMessages => "noPaidMessages",
        PrivacyKeyDto::SavedMusic => "savedMusic",
    }
}

fn rule_name(rule: &PrivacyRule) -> &'static str {
    match rule {
        PrivacyRule::PrivacyValueAllowContacts(_) => "privacyValueAllowContacts",
        PrivacyRule::PrivacyValueAllowAll(_) => "privacyValueAllowAll",
        PrivacyRule::PrivacyValueAllowUsers(_) => "privacyValueAllowUsers",
        PrivacyRule::PrivacyValueDisallowContacts(_) => "privacyValueDisallowContacts",
        PrivacyRule::PrivacyValueDisallowAll(_) => "privacyValueDisallowAll",
        PrivacyRule::PrivacyValueDisallowUsers(_) => "privacyValueDisallowUsers",
        PrivacyRule::PrivacyValueAllowChatParticipants(_) => {
            "privacyValueAllowChatParticipants"
        }
        PrivacyRule::PrivacyValueDisallowChatParticipants(_) => {
            "privacyValueDisallowChatParticipants"
        }
        PrivacyRule::PrivacyValueAllowCloseFriends(_) => "privacyValueAllowCloseFriends",
        PrivacyRule::PrivacyValueAllowPremium(_) => "privacyValueAllowPremium",
        PrivacyRule::PrivacyValueAllowBots(_) => "privacyValueAllowBots",
        PrivacyRule::PrivacyValueDisallowBots(_) => "privacyValueDisallowBots",
    }
}

fn unsupported(key: PrivacyKeyDto, detail: String) -> MtprotoError {
    MtprotoError::Message(format!(
        "PRIVACY_RULES_UNSUPPORTED: {} {detail}",
        key_name(key)
    ))
}

/// Contract chat ids are app `PeerId` values: basic groups encode as
/// `-id`, channels as `-(1_000_000_000_000 + id)`. The TL rules carry raw
/// ids, so the kind comes from the response `chats` vector; a raw id with
/// no matching chat fails by name instead of guessing its kind.
fn encode_chat_id(key: PrivacyKeyDto, raw_id: i64, chats: &[&Chat]) -> Result<i64, MtprotoError> {
    for chat in chats {
        let encoded = match chat {
            Chat::Chat(chat) if chat.id == raw_id => chat_id_for_chat(chat.id),
            Chat::ChatForbidden(chat) if chat.id == raw_id => chat_id_for_chat(chat.id),
            Chat::Channel(channel) if channel.id == raw_id => chat_id_for_channel(channel.id),
            Chat::ChannelForbidden(channel) if channel.id == raw_id => {
                chat_id_for_channel(channel.id)
            }
            _ => continue,
        };
        return Ok(encoded);
    }
    Err(MtprotoError::Message(format!(
        "PRIVACY_EXCEPTION_CHAT_UNKNOWN: {} exception chat {raw_id} is missing from the server response chats; its kind cannot be determined",
        key_name(key)
    )))
}

fn decode_chat_id(key: PrivacyKeyDto, encoded_id: i64) -> Result<i64, MtprotoError> {
    if encoded_id <= -1_000_000_000_000 {
        Ok(-encoded_id - 1_000_000_000_000)
    } else if encoded_id < 0 {
        Ok(-encoded_id)
    } else {
        Err(MtprotoError::Message(format!(
            "PRIVACY_EXCEPTION_CHAT_UNKNOWN: {} exception chat {encoded_id} is not an encoded group or channel PeerId; nothing was sent",
            key_name(key)
        )))
    }
}

fn dto_from_rules(
    key: PrivacyKeyDto,
    rules: &[&PrivacyRule],
    chats: &[&Chat],
) -> Result<PrivacySettingsDto, MtprotoError> {
    let mut audience: Option<PrivacyAudienceDto> = None;
    let mut dto = PrivacySettingsDto {
        key,
        audience: PrivacyAudienceDto::Nobody,
        always_allow_user_ids: Vec::new(),
        never_allow_user_ids: Vec::new(),
        always_allow_chat_ids: Vec::new(),
        never_allow_chat_ids: Vec::new(),
        allow_close_friends: false,
        allow_premium: false,
        bots: None,
    };
    for rule in rules {
        match rule {
            PrivacyRule::PrivacyValueAllowAll(_)
            | PrivacyRule::PrivacyValueAllowContacts(_)
            | PrivacyRule::PrivacyValueDisallowAll(_) => {
                let next = match rule {
                    PrivacyRule::PrivacyValueAllowAll(_) => PrivacyAudienceDto::Everybody,
                    PrivacyRule::PrivacyValueAllowContacts(_) => PrivacyAudienceDto::MyContacts,
                    _ => PrivacyAudienceDto::Nobody,
                };
                if let Some(previous) = audience {
                    if previous != next {
                        return Err(unsupported(
                            key,
                            format!(
                                "has conflicting audience rules {} and {}",
                                rule_name(rule),
                                match previous {
                                    PrivacyAudienceDto::Everybody => "privacyValueAllowAll",
                                    PrivacyAudienceDto::MyContacts => {
                                        "privacyValueAllowContacts"
                                    }
                                    PrivacyAudienceDto::Nobody => "privacyValueDisallowAll",
                                }
                            ),
                        ));
                    }
                }
                audience = Some(next);
            }
            PrivacyRule::PrivacyValueDisallowContacts(_) => {
                return Err(unsupported(
                    key,
                    "has privacyValueDisallowContacts, which the privacy settings model cannot represent"
                        .into(),
                ));
            }
            PrivacyRule::PrivacyValueAllowUsers(value) => {
                dto.always_allow_user_ids
                    .extend(vector_items(&value.users).iter().copied());
            }
            PrivacyRule::PrivacyValueDisallowUsers(value) => {
                dto.never_allow_user_ids
                    .extend(vector_items(&value.users).iter().copied());
            }
            PrivacyRule::PrivacyValueAllowChatParticipants(value) => {
                for raw_id in vector_items(&value.chats) {
                    dto.always_allow_chat_ids
                        .push(encode_chat_id(key, *raw_id, chats)?);
                }
            }
            PrivacyRule::PrivacyValueDisallowChatParticipants(value) => {
                for raw_id in vector_items(&value.chats) {
                    dto.never_allow_chat_ids
                        .push(encode_chat_id(key, *raw_id, chats)?);
                }
            }
            PrivacyRule::PrivacyValueAllowCloseFriends(_) => dto.allow_close_friends = true,
            PrivacyRule::PrivacyValueAllowPremium(_) => dto.allow_premium = true,
            PrivacyRule::PrivacyValueAllowBots(_) | PrivacyRule::PrivacyValueDisallowBots(_) => {
                let next = matches!(rule, PrivacyRule::PrivacyValueAllowBots(_));
                if let Some(previous) = dto.bots {
                    if previous != next {
                        return Err(unsupported(
                            key,
                            "has both privacyValueAllowBots and privacyValueDisallowBots".into(),
                        ));
                    }
                }
                dto.bots = Some(next);
            }
        }
    }
    let Some(audience) = audience else {
        let names: Vec<&str> = rules.iter().map(|rule| rule_name(rule)).collect();
        return Err(unsupported(
            key,
            format!("has no audience rule (rules: {})", names.join(", ")),
        ));
    };
    dto.audience = audience;
    Ok(dto)
}

fn boxed_vector<T>(items: Vec<T>) -> Box<Vector<T>> {
    Box::new(Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items,
    }))
}

fn input_rules(
    state: &mono_proto_client::state::ClientState,
    value: &PrivacySettingsDto,
) -> Result<Vec<Box<InputPrivacyRule>>, MtprotoError> {
    fn input_users(
        state: &mono_proto_client::state::ClientState,
        key: PrivacyKeyDto,
        user_ids: &[i64],
    ) -> Result<Vec<Box<InputUser>>, MtprotoError> {
        user_ids
            .iter()
            .map(|user_id| {
                let peer = require_usable_peer(&state.peers, *user_id).map_err(|_| {
                    MtprotoError::Message(format!(
                        "PRIVACY_EXCEPTION_USER_UNKNOWN: {} exception user {user_id} has no cached access hash; nothing was sent",
                        key_name(key)
                    ))
                })?;
                if peer.kind != PeerKind::User {
                    return Err(MtprotoError::Message(format!(
                        "PRIVACY_EXCEPTION_USER_UNKNOWN: {} exception {user_id} is not a user; nothing was sent",
                        key_name(key)
                    )));
                }
                Ok(Box::new(InputUser::InputUser(InputUserConstructor {
                    user_id: peer.id,
                    access_hash: peer.access_hash,
                })))
            })
            .collect()
    }

    let always_users = input_users(state, value.key, &value.always_allow_user_ids)?;
    let never_users = input_users(state, value.key, &value.never_allow_user_ids)?;
    build_input_rules(value, always_users, never_users)
}

fn build_input_rules(
    value: &PrivacySettingsDto,
    always_users: Vec<Box<InputUser>>,
    never_users: Vec<Box<InputUser>>,
) -> Result<Vec<Box<InputPrivacyRule>>, MtprotoError> {
    fn decoded_chat_ids(
        value: &PrivacySettingsDto,
        encoded_ids: &[i64],
    ) -> Result<Vec<i64>, MtprotoError> {
        encoded_ids
            .iter()
            .map(|encoded_id| decode_chat_id(value.key, *encoded_id))
            .collect()
    }

    // Exceptions precede the base audience rule: the server applies rules
    // in order, so an exception after allowAll/disallowAll never matches.
    // Disallow exceptions precede allow ones so an explicit exclusion wins
    // over a broader inclusion.
    let mut rules: Vec<Box<InputPrivacyRule>> = Vec::new();
    if !never_users.is_empty() {
        rules.push(Box::new(InputPrivacyRule::InputPrivacyValueDisallowUsers(
            InputPrivacyValueDisallowUsersConstructor {
                users: boxed_vector(never_users),
            },
        )));
    }
    if !always_users.is_empty() {
        rules.push(Box::new(InputPrivacyRule::InputPrivacyValueAllowUsers(
            InputPrivacyValueAllowUsersConstructor {
                users: boxed_vector(always_users),
            },
        )));
    }
    if !value.never_allow_chat_ids.is_empty() {
        rules.push(Box::new(
            InputPrivacyRule::InputPrivacyValueDisallowChatParticipants(
                InputPrivacyValueDisallowChatParticipantsConstructor {
                    chats: boxed_vector(decoded_chat_ids(value, &value.never_allow_chat_ids)?),
                },
            ),
        ));
    }
    if !value.always_allow_chat_ids.is_empty() {
        rules.push(Box::new(
            InputPrivacyRule::InputPrivacyValueAllowChatParticipants(
                InputPrivacyValueAllowChatParticipantsConstructor {
                    chats: boxed_vector(decoded_chat_ids(value, &value.always_allow_chat_ids)?),
                },
            ),
        ));
    }
    if value.allow_close_friends {
        rules.push(Box::new(
            InputPrivacyRule::InputPrivacyValueAllowCloseFriends(
                InputPrivacyValueAllowCloseFriendsConstructor {},
            ),
        ));
    }
    if value.allow_premium {
        rules.push(Box::new(InputPrivacyRule::InputPrivacyValueAllowPremium(
            InputPrivacyValueAllowPremiumConstructor {},
        )));
    }
    match value.bots {
        Some(true) => rules.push(Box::new(InputPrivacyRule::InputPrivacyValueAllowBots(
            InputPrivacyValueAllowBotsConstructor {},
        ))),
        Some(false) => rules.push(Box::new(InputPrivacyRule::InputPrivacyValueDisallowBots(
            InputPrivacyValueDisallowBotsConstructor {},
        ))),
        None => {}
    }
    rules.push(Box::new(match value.audience {
        PrivacyAudienceDto::Everybody => InputPrivacyRule::InputPrivacyValueAllowAll(
            InputPrivacyValueAllowAllConstructor {},
        ),
        PrivacyAudienceDto::MyContacts => InputPrivacyRule::InputPrivacyValueAllowContacts(
            InputPrivacyValueAllowContactsConstructor {},
        ),
        PrivacyAudienceDto::Nobody => InputPrivacyRule::InputPrivacyValueDisallowAll(
            InputPrivacyValueDisallowAllConstructor {},
        ),
    }));
    Ok(rules)
}

fn dto_from_response(
    state: &mut mono_proto_client::state::ClientState,
    key: PrivacyKeyDto,
    response: AccountPrivacyRules,
) -> Result<PrivacySettingsDto, MtprotoError> {
    let AccountPrivacyRules::AccountPrivacyRules(rules) = response;
    // Seed access hashes for the exception users/chats the server just
    // returned, so a following set can name them in InputUser rules.
    mono_proto_messages::dialogs::cache_from_users_chats(
        &mut state.peers,
        &mut state.media,
        vector_boxed_items(&rules.users).cloned(),
        vector_boxed_items(&rules.chats).cloned(),
    );
    let rule_refs: Vec<&PrivacyRule> = vector_boxed_items(&rules.rules).collect();
    let chat_refs: Vec<&Chat> = vector_boxed_items(&rules.chats).collect();
    dto_from_rules(key, &rule_refs, &chat_refs)
}

pub fn get_privacy_settings(
    handle: u64,
    key: PrivacyKeyDto,
) -> Result<PrivacySettingsDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: AccountPrivacyRules = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                AccountGetPrivacyRequest {
                    key: Box::new(input_key(key)),
                },
            )
        })?;
        dto_from_response(state, key, response)
    })
}

pub fn set_privacy_settings(
    handle: u64,
    value: PrivacySettingsDto,
) -> Result<PrivacySettingsDto, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let rules = input_rules(state, &value)?;
        let response: AccountPrivacyRules = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                AccountSetPrivacyRequest {
                    key: Box::new(input_key(value.key)),
                    rules: boxed_vector(rules.clone()),
                },
            )
        })?;
        dto_from_response(state, value.key, response)
    })
}

#[cfg(test)]
#[path = "../tests/unit/privacy_tests.rs"]
mod tests;
