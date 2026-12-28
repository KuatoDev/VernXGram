use super::*;
use mono_proto::latest::api::{
    ChatEmptyConstructor, ChatPhoto, ChatPhotoEmptyConstructor, CommunityConstructor,
    CommunityForbiddenConstructor, StarsAmountConstructor, StarsTonAmountConstructor,
};

fn failed_message<T>(result: Result<T, MtprotoError>) -> String {
    match result {
        Ok(_) => panic!("expected a named FAILED error"),
        Err(MtprotoError::Message(message)) => message,
        Err(other) => panic!("expected a message error, got {other:?}"),
    }
}

#[test]
fn community_chat_ref_is_named_failure_not_silent_drop() {
    let community = Chat::Community(CommunityConstructor {
        flags: 0,
        creator: None,
        left: None,
        min: None,
        flags2: 0,
        collapsed_in_dialogs: None,
        id: 42,
        access_hash: Some(7),
        title: "Community".into(),
        photo: Box::new(ChatPhoto::ChatPhotoEmpty(ChatPhotoEmptyConstructor {})),
        date: 0,
        admin_rights: None,
        default_banned_rights: None,
    });
    assert_eq!(
        failed_message(chat_ref(&community)),
        "FAILED unknown-constructor: Community"
    );

    let forbidden = Chat::CommunityForbidden(CommunityForbiddenConstructor {
        flags: 0,
        id: 42,
        access_hash: Some(7),
        title: "Community".into(),
    });
    assert_eq!(
        failed_message(chat_ref(&forbidden)),
        "FAILED unknown-constructor: CommunityForbidden"
    );
}

#[test]
fn chat_empty_stays_none() {
    let empty = Chat::ChatEmpty(ChatEmptyConstructor { id: 42 });
    assert!(chat_ref(&empty).unwrap().is_none());
}

#[test]
fn stars_ton_amount_is_named_failure_not_stars() {
    let ton = StarsAmount::StarsTonAmount(StarsTonAmountConstructor { amount: 1_000_000_000 });
    assert_eq!(
        failed_message(stars_amount(&ton)),
        "FAILED unknown-constructor: StarsTonAmount"
    );

    let stars = StarsAmount::StarsAmount(StarsAmountConstructor {
        amount: 12,
        nanos: 500_000_000,
    });
    assert_eq!(stars_amount(&stars).unwrap(), (12, 500_000_000));
}

#[test]
fn unknown_constructor_names_the_arm() {
    assert_eq!(
        failed_message::<()>(Err(unknown("CommunityFull"))),
        "FAILED unknown-constructor: CommunityFull"
    );
}
