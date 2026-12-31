use super::*;

fn candidate(user_id: i64, phone: Option<&str>) -> Candidate {
    Candidate {
        user_id,
        access_hash: user_id * 10,
        phone: phone.map(str::to_string),
        is_self: false,
        deleted: false,
        bot: false,
    }
}

fn target_ids(targets: &[InputUser]) -> Vec<i64> {
    targets
        .iter()
        .map(|target| match target {
            InputUser::InputUser(user) => user.user_id,
            _ => panic!("synced target must be a concrete input user"),
        })
        .collect()
}

#[test]
fn synced_targets_are_phone_bearing_contacts_only() {
    let mut self_user = candidate(4, Some("6281200000004"));
    self_user.is_self = true;
    let mut deleted = candidate(5, Some("6281200000005"));
    deleted.deleted = true;
    let mut bot = candidate(6, Some("6281200000006"));
    bot.bot = true;
    let candidates = vec![
        candidate(1, Some("6281200000001")), // imported, on Telegram
        candidate(2, None),                  // added by username: keep
        candidate(3, Some("  ")),            // blank phone: keep
        self_user,
        deleted,
        bot,
        candidate(7, Some("6281200000007")), // phone known, not a contact
    ];
    let contact_ids: HashSet<i64> = [1, 2, 3, 4, 5, 6].into_iter().collect();

    let targets = synced_targets(&candidates, &contact_ids);

    assert_eq!(target_ids(&targets), vec![1]);
    match &targets[0] {
        InputUser::InputUser(user) => assert_eq!(user.access_hash, 10),
        _ => panic!("synced target must be a concrete input user"),
    }
}

#[test]
fn synced_targets_empty_when_nothing_imported() {
    let candidates = vec![candidate(1, None), candidate(2, None)];
    let contact_ids: HashSet<i64> = [1, 2].into_iter().collect();

    assert!(synced_targets(&candidates, &contact_ids).is_empty());
    assert!(synced_targets(&[], &contact_ids).is_empty());
}
