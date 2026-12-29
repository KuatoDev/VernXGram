use super::*;

#[test]
fn emoticon_dto_rejects_blank_and_trims() {
    assert!(emoticon_dto("").is_none());
    assert!(emoticon_dto("  ").is_none());
    let dto = emoticon_dto(" 🌙 ").expect("non-blank emoticon");
    assert_eq!(dto.emoticon.as_deref(), Some("🌙"));
    assert_eq!(dto.gift_slug, None);
}

#[test]
fn push_unique_dedups_emoticon_and_gift_slug() {
    let mut rows = Vec::new();
    push_unique(&mut rows, emoticon_dto("🌙").unwrap());
    push_unique(&mut rows, emoticon_dto("🌙").unwrap());
    push_unique(
        &mut rows,
        ChatThemeDto {
            emoticon: None,
            gift_slug: Some("gift-1".into()),
            gift_title: Some("Gift".into()),
        },
    );
    push_unique(
        &mut rows,
        ChatThemeDto {
            emoticon: None,
            gift_slug: Some("gift-1".into()),
            gift_title: Some("Gift".into()),
        },
    );
    assert_eq!(rows.len(), 2);
}
