//! Commerce: Star gifts, Stars/TON balance, invoices, Telegram Business,
//! paid media/reactions, Premium and bot WebApps.
//! https://core.telegram.org/api/stars https://core.telegram.org/api/gifts
//! https://core.telegram.org/api/payments https://core.telegram.org/api/business
//!
//! Every function is one real MTProto call against the vendored TL layer;
//! nothing is fabricated locally. Store billing (Play/App Store), external
//! TON wallets and payment-provider card entry stay outside this layer and
//! surface as named failures in the UI instead of fake success.

use mono_proto::latest::api::*;
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{
    PeerKind, input_peer_from_cached, require_usable_peer, vector_boxed_items, vector_items,
};

use crate::MtprotoError;

#[derive(uniffi::Record)]
pub struct CommerceRowDto {
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub amount: i64,
    pub extra: String,
}

#[derive(uniffi::Record)]
pub struct StarsStatusDto {
    pub balance: i64,
    pub nanos: i32,
    pub ton: bool,
    pub next_offset: Option<String>,
    pub rows: Vec<CommerceRowDto>,
}

#[derive(uniffi::Record)]
pub struct PaymentFormDto {
    pub form_id: i64,
    pub kind: String,
    pub title: String,
    pub description: String,
    pub currency: String,
    pub total: i64,
    pub url: String,
    pub native_provider: Option<String>,
    pub can_save_credentials: bool,
    pub password_missing: bool,
    pub saved_credentials: Vec<CommerceRowDto>,
    pub prices: Vec<CommerceRowDto>,
    pub needs_name: bool,
    pub needs_phone: bool,
    pub needs_email: bool,
    pub needs_shipping: bool,
    pub flexible: bool,
}

#[derive(uniffi::Record)]
pub struct ValidatedInfoDto {
    pub id: Option<String>,
    pub shipping_options: Vec<CommerceRowDto>,
}

#[derive(uniffi::Record)]
pub struct PaymentResultDto {
    pub kind: String,
    pub url: Option<String>,
}

#[derive(uniffi::Record)]
pub struct WebViewDto {
    pub url: String,
    pub query_id: Option<i64>,
    pub fullsize: bool,
}

fn unknown(name: &str) -> MtprotoError {
    MtprotoError::Message(format!("FAILED unknown-constructor: {name}"))
}

fn tru() -> Box<True> {
    Box::new(True::True(TrueConstructor {}))
}

fn opt_true(value: bool) -> Option<Box<True>> {
    value.then(tru)
}

fn bool_or_fail(value: Bool, name: &str) -> Result<bool, MtprotoError> {
    if matches!(value, Bool::BoolTrue(_)) {
        Ok(true)
    } else {
        Err(MtprotoError::Message(format!(
            "FAILED {name}: server returned false"
        )))
    }
}

fn ensure_unique_order(order: &[i32], name: &str) -> Result<(), MtprotoError> {
    let mut seen = std::collections::HashSet::new();
    for id in order {
        if !seen.insert(*id) {
            return Err(MtprotoError::Message(format!(
                "FAILED {name}: duplicate id {id} in reorder list"
            )));
        }
    }
    Ok(())
}

fn boxed_vector<T>(items: Vec<T>) -> Box<Vector<Box<T>>> {
    Box::new(Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items.into_iter().map(Box::new).collect(),
    }))
}

fn plain_vector<T>(items: Vec<T>) -> Box<Vector<T>> {
    Box::new(Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items,
    }))
}

fn input_peer(state: &ClientState, peer_id: i64) -> Result<InputPeer, MtprotoError> {
    if peer_id == 0 {
        return Ok(InputPeer::InputPeerSelf(InputPeerSelfConstructor {}));
    }
    Ok(input_peer_from_cached(require_usable_peer(
        &state.peers,
        peer_id,
    )?))
}

fn input_user(state: &ClientState, peer_id: i64) -> Result<InputUser, MtprotoError> {
    if peer_id == 0 {
        return Ok(InputUser::InputUserSelf(InputUserSelfConstructor {}));
    }
    let cached = require_usable_peer(&state.peers, peer_id)?;
    if cached.kind != PeerKind::User {
        return Err(MtprotoError::Message(format!(
            "peer {peer_id} is not a user"
        )));
    }
    Ok(InputUser::InputUser(InputUserConstructor {
        user_id: cached.id,
        access_hash: cached.access_hash,
    }))
}

fn rpc<Req, Res>(state: &mut ClientState, request: Req) -> Result<Res, MtprotoError>
where
    Req: mono_proto::codec::TlEncode + mono_proto::codec::Boxed + Clone,
    Res: mono_proto::codec::BoxedDecode,
{
    call_with_migrate(state, |state| {
        invoke_api(&mut state.snapshot, state.api_id, request.clone())
    })
}

fn with_state<T>(
    handle: u64,
    op: impl FnOnce(&mut ClientState) -> Result<T, MtprotoError>,
) -> Result<T, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        op(state)
    })
}

fn amount_parts(amount: &StarsAmount) -> Result<(i64, i32, bool), MtprotoError> {
    match amount {
        StarsAmount::StarsAmount(value) => Ok((value.amount, value.nanos, false)),
        StarsAmount::StarsTonAmount(value) => Ok((value.amount, 0, true)),
        _ => Err(MtprotoError::Message(
            "FAILED unknown-constructor: StarsAmount".into(),
        )),
    }
}

fn transaction_row(tx: &StarsTransaction) -> Result<CommerceRowDto, MtprotoError> {
    let StarsTransaction::StarsTransaction(tx) = tx else {
        return Err(MtprotoError::Message(
            "FAILED unknown-constructor: StarsTransaction".into(),
        ));
    };
    let (amount, nanos, ton) = amount_parts(&tx.amount)?;
    let mut flags = Vec::new();
    if tx.refund.is_some() {
        flags.push("refund");
    }
    if tx.pending.is_some() {
        flags.push("pending");
    }
    if tx.failed.is_some() {
        flags.push("failed");
    }
    if tx.gift.is_some() {
        flags.push("gift");
    }
    if tx.reaction.is_some() {
        flags.push("reaction");
    }
    if tx.premium_gift_months.is_some() {
        flags.push("premium");
    }
    Ok(CommerceRowDto {
        id: tx.id.clone(),
        title: tx.title.clone().unwrap_or_default(),
        subtitle: tx.description.clone().unwrap_or_default(),
        amount,
        extra: format!(
            "date={} nanos={} ton={} {}",
            tx.date,
            nanos,
            ton,
            flags.join(",")
        ),
    })
}

fn subscription_row(sub: &StarsSubscription) -> Result<CommerceRowDto, MtprotoError> {
    let StarsSubscription::StarsSubscription(sub) = sub else {
        return Err(MtprotoError::Message(
            "FAILED unknown-constructor: StarsSubscription".into(),
        ));
    };
    let pricing = match &*sub.pricing {
        StarsSubscriptionPricing::StarsSubscriptionPricing(pricing) => pricing,
        _ => {
            return Err(MtprotoError::Message(
                "FAILED unknown-constructor: StarsSubscriptionPricing".into(),
            ));
        }
    };
    Ok(CommerceRowDto {
        id: sub.id.clone(),
        title: sub.title.clone().unwrap_or_default(),
        subtitle: format!("until={}", sub.until_date),
        amount: pricing.amount,
        extra: format!(
            "period={} canceled={} missing_balance={}",
            pricing.period,
            sub.canceled.is_some(),
            sub.missing_balance.is_some()
        ),
    })
}

fn status_dto(
    status: PaymentsStarsStatus,
    ton: bool,
) -> Result<StarsStatusDto, MtprotoError> {
    let PaymentsStarsStatus::PaymentsStarsStatus(status) = status else {
        return Err(MtprotoError::Message(
            "FAILED unknown-constructor: payments.StarsStatus".into(),
        ));
    };
    let (balance, nanos, balance_ton) = amount_parts(&status.balance)?;
    let mut rows: Vec<CommerceRowDto> = Vec::new();
    if let Some(history) = &status.history {
        for tx in vector_boxed_items(history) {
            rows.push(transaction_row(tx)?);
        }
    }
    if let Some(subscriptions) = &status.subscriptions {
        for sub in vector_boxed_items(subscriptions) {
            rows.push(subscription_row(sub)?);
        }
    }
    Ok(StarsStatusDto {
        balance,
        nanos,
        ton: ton || balance_ton,
        next_offset: status.next_offset.or(status.subscriptions_next_offset),
        rows,
    })
}

#[uniffi::export]
pub fn get_stars_status(
    handle: u64,
    peer_id: i64,
    ton: bool,
) -> Result<StarsStatusDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let status: PaymentsStarsStatus = rpc(
            state,
            PaymentsGetStarsStatusRequest {
                flags: if ton {
                    PaymentsGetStarsStatusRequest::TON_FLAG
                } else {
                    0
                },
                ton: opt_true(ton),
                peer: Box::new(peer),
            },
        )?;
        status_dto(status, ton)
    })
}

#[uniffi::export]
pub fn get_stars_transactions(
    handle: u64,
    peer_id: i64,
    ton: bool,
    inbound: bool,
    outbound: bool,
    offset: String,
    limit: i32,
) -> Result<StarsStatusDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let mut flags = 0;
        if inbound {
            flags |= PaymentsGetStarsTransactionsRequest::INBOUND_FLAG;
        }
        if outbound {
            flags |= PaymentsGetStarsTransactionsRequest::OUTBOUND_FLAG;
        }
        if ton {
            flags |= PaymentsGetStarsTransactionsRequest::TON_FLAG;
        }
        let status: PaymentsStarsStatus = rpc(
            state,
            PaymentsGetStarsTransactionsRequest {
                flags,
                inbound: opt_true(inbound),
                outbound: opt_true(outbound),
                ascending: None,
                ton: opt_true(ton),
                subscription_id: None,
                peer: Box::new(peer),
                offset,
                limit,
            },
        )?;
        status_dto(status, ton)
    })
}

#[uniffi::export]
pub fn get_stars_subscriptions(
    handle: u64,
    peer_id: i64,
    offset: String,
) -> Result<StarsStatusDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let status: PaymentsStarsStatus = rpc(
            state,
            PaymentsGetStarsSubscriptionsRequest {
                flags: 0,
                missing_balance: None,
                peer: Box::new(peer),
                offset,
            },
        )?;
        status_dto(status, false)
    })
}

#[uniffi::export]
pub fn change_stars_subscription(
    handle: u64,
    peer_id: i64,
    subscription_id: String,
    canceled: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: Bool = rpc(
            state,
            PaymentsChangeStarsSubscriptionRequest {
                flags: PaymentsChangeStarsSubscriptionRequest::CANCELED_FLAG,
                peer: Box::new(peer),
                subscription_id,
                canceled: Some(Box::new(if canceled {
                    Bool::BoolTrue(BoolTrueConstructor {})
                } else {
                    Bool::BoolFalse(BoolFalseConstructor {})
                })),
            },
        )?;
        bool_or_fail(result, "change-stars-subscription")
    })
}

/// Indexes the gift sticker document in the media map (the same index the
/// sticker-pack previews download through) and returns its document id, so
/// the UI can fetch the real gift artwork instead of a generic icon.
/// `DocumentEmpty` yields 0 and the UI reports the image as FAILED by name.
fn gift_sticker_id(state: &mut ClientState, document: &Document) -> i64 {
    match document {
        Document::Document(doc) => {
            crate::profile_extras::index_document(state, doc);
            doc.id
        }
        Document::DocumentEmpty(_) => 0,
    }
}

fn gift_row(state: &mut ClientState, gift: &StarGift) -> Result<CommerceRowDto, MtprotoError> {
    match gift {
        StarGift::StarGift(gift) => {
            let sticker = gift_sticker_id(state, &gift.sticker);
            Ok(CommerceRowDto {
                id: gift.id.to_string(),
                title: gift.title.clone().unwrap_or_default(),
                subtitle: format!(
                    "limited={} sold_out={} require_premium={}",
                    gift.limited.is_some(),
                    gift.sold_out.is_some(),
                    gift.require_premium.is_some()
                ),
                amount: gift.stars,
                extra: format!(
                    "convert={} upgrade={} remains={} sticker={}",
                    gift.convert_stars,
                    gift.upgrade_stars.unwrap_or(0),
                    gift.availability_remains.unwrap_or(-1),
                    sticker
                ),
            })
        }
        StarGift::StarGiftUnique(gift) => {
            // The collectible artwork is the model attribute document.
            let mut sticker = 0;
            for attribute in vector_boxed_items(gift.attributes.as_ref()) {
                if let StarGiftAttribute::StarGiftAttributeModel(model) = attribute {
                    sticker = gift_sticker_id(state, &model.document);
                    break;
                }
            }
            Ok(CommerceRowDto {
                id: gift.id.to_string(),
                title: gift.title.clone(),
                subtitle: gift.slug.clone(),
                amount: gift.num as i64,
                extra: format!(
                    "unique gift_id={} issued={}/{} sticker={}",
                    gift.gift_id, gift.availability_issued, gift.availability_total, sticker
                ),
            })
        }
        _ => Err(MtprotoError::Message(
            "FAILED unknown-constructor: StarGift".into(),
        )),
    }
}

#[uniffi::export]
pub fn get_star_gifts(handle: u64, hash: i32) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let result: PaymentsStarGifts = rpc(state, PaymentsGetStarGiftsRequest { hash })?;
        match result {
            PaymentsStarGifts::PaymentsStarGifts(catalog) => {
                let mut rows = Vec::new();
                for gift in vector_boxed_items(&catalog.gifts) {
                    rows.push(gift_row(state, gift)?);
                }
                Ok(rows)
            }
            PaymentsStarGifts::PaymentsStarGiftsNotModified(_) => Err(MtprotoError::Message(
                "FAILED star-gifts-not-modified: catalog hash not tracked".into(),
            )),
            _ => Err(MtprotoError::Message(
                "FAILED unknown-constructor: payments.StarGifts".into(),
            )),
        }
    })
}

#[uniffi::export]
pub fn get_saved_star_gifts(
    handle: u64,
    peer_id: i64,
    offset: String,
    limit: i32,
    collection_id: Option<i32>,
) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: PaymentsSavedStarGifts = rpc(
            state,
            PaymentsGetSavedStarGiftsRequest {
                flags: if collection_id.is_some() {
                    PaymentsGetSavedStarGiftsRequest::COLLECTION_ID_FLAG
                } else {
                    0
                },
                exclude_unsaved: None,
                exclude_saved: None,
                exclude_unlimited: None,
                exclude_unique: None,
                sort_by_value: None,
                exclude_upgradable: None,
                exclude_unupgradable: None,
                peer_color_available: None,
                exclude_hosted: None,
                peer: Box::new(peer),
                collection_id,
                offset,
                limit,
            },
        )?;
        let PaymentsSavedStarGifts::PaymentsSavedStarGifts(saved) = result else {
            return Err(MtprotoError::Message(
                "FAILED unknown-constructor: payments.SavedStarGifts".into(),
            ));
        };
        let mut rows = Vec::new();
        for item in vector_boxed_items(&saved.gifts) {
            match item {
                SavedStarGift::SavedStarGift(item) => {
                    let mut row = gift_row(state, &item.gift)?;
                    row.extra = format!(
                        "{} date={} msg_id={} saved_id={} can_upgrade={} unsaved={} name_hidden={} convert_stars={} upgrade_stars={} transfer_stars={} collections={}",
                        row.extra,
                        item.date,
                        item.msg_id.unwrap_or(0),
                        item.saved_id.unwrap_or(0),
                        item.can_upgrade.is_some(),
                        item.unsaved.is_some(),
                        item.name_hidden.is_some(),
                        item.convert_stars.unwrap_or(0),
                        item.upgrade_stars.unwrap_or(0),
                        item.transfer_stars.unwrap_or(0),
                        item.collection_id
                            .as_ref()
                            .map(|ids| vector_items(ids)
                                .iter()
                                .map(i32::to_string)
                                .collect::<Vec<_>>()
                                .join(","))
                            .unwrap_or_default()
                    );
                    rows.push(row);
                }
                _ => {
                    return Err(MtprotoError::Message(
                        "FAILED unknown-constructor: SavedStarGift".into(),
                    ));
                }
            }
        }
        Ok(rows)
    })
}

#[uniffi::export]
pub fn check_can_send_gift(handle: u64, gift_id: i64) -> Result<String, MtprotoError> {
    with_state(handle, |state| {
        let result: PaymentsCheckCanSendGiftResult =
            rpc(state, PaymentsCheckCanSendGiftRequest { gift_id })?;
        Ok(match result {
            PaymentsCheckCanSendGiftResult::PaymentsCheckCanSendGiftResultOk(_) => "ok".into(),
            PaymentsCheckCanSendGiftResult::PaymentsCheckCanSendGiftResultFail(fail) => {
                let reason = match &*fail.reason {
                    TextWithEntities::TextWithEntities(text) => text.text.clone(),
                    _ => return Err(unknown("TextWithEntities")),
                };
                return Err(MtprotoError::Message(format!(
                    "FAILED check-can-send-gift: {reason}"
                )));
            }
            _ => {
                return Err(MtprotoError::Message(
                    "FAILED unknown-constructor: payments.CheckCanSendGiftResult".into(),
                ));
            }
        })
    })
}

fn saved_gift_input(
    state: &ClientState,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
    peer_is_identity: bool,
) -> Result<InputSavedStarGift, MtprotoError> {
    let identities = usize::from(msg_id != 0)
        + usize::from(saved_id != 0)
        + usize::from(!slug.is_empty());
    if identities > 1 {
        return Err(MtprotoError::Message(format!(
            "FAILED saved-gift-identity: message id, saved gift id and slug are mutually exclusive, got msg_id={msg_id} saved_id={saved_id} slug='{slug}'"
        )));
    }
    if peer_is_identity && peer_id != 0 && saved_id == 0 && identities == 1 {
        return Err(MtprotoError::Message(format!(
            "FAILED saved-gift-identity: peer {peer_id} is only part of a saved gift id identity, not a message id or slug identity"
        )));
    }
    if !slug.is_empty() {
        return Ok(InputSavedStarGift::InputSavedStarGiftSlug(
            InputSavedStarGiftSlugConstructor { slug },
        ));
    }
    if saved_id != 0 {
        return Ok(InputSavedStarGift::InputSavedStarGiftChat(
            InputSavedStarGiftChatConstructor {
                peer: Box::new(input_peer(state, peer_id)?),
                saved_id,
            },
        ));
    }
    if msg_id != 0 {
        return Ok(InputSavedStarGift::InputSavedStarGiftUser(
            InputSavedStarGiftUserConstructor { msg_id },
        ));
    }
    Err(MtprotoError::Message(
        "saved gift needs msg_id, saved_id or slug".into(),
    ))
}

#[uniffi::export]
pub fn upgrade_star_gift(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
    keep_original_details: bool,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let stargift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, true)?;
        let _: Updates = rpc(
            state,
            PaymentsUpgradeStarGiftRequest {
                flags: if keep_original_details {
                    PaymentsUpgradeStarGiftRequest::KEEP_ORIGINAL_DETAILS_FLAG
                } else {
                    0
                },
                keep_original_details: opt_true(keep_original_details),
                stargift: Box::new(stargift),
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn save_star_gift(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
    unsave: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let stargift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, true)?;
        let result: Bool = rpc(
            state,
            PaymentsSaveStarGiftRequest {
                flags: if unsave {
                    PaymentsSaveStarGiftRequest::UNSAVE_FLAG
                } else {
                    0
                },
                unsave: opt_true(unsave),
                stargift: Box::new(stargift),
            },
        )?;
        bool_or_fail(result, "save-star-gift")
    })
}

#[uniffi::export]
pub fn convert_star_gift(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let stargift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, true)?;
        let result: Bool = rpc(
            state,
            PaymentsConvertStarGiftRequest {
                stargift: Box::new(stargift),
            },
        )?;
        bool_or_fail(result, "convert-star-gift")
    })
}

#[uniffi::export]
pub fn delete_star_gift(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let stargift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, true)?;
        let result: Bool = rpc(
            state,
            PaymentsDeleteStarGiftRequest {
                stargift: Box::new(stargift),
            },
        )?;
        bool_or_fail(result, "delete-star-gift")
    })
}

#[uniffi::export]
pub fn transfer_star_gift(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    saved_id: i64,
    slug: String,
    to_peer_id: i64,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let stargift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, true)?;
        let to_id = input_peer(state, to_peer_id)?;
        let _: Updates = rpc(
            state,
            PaymentsTransferStarGiftRequest {
                stargift: Box::new(stargift),
                to_id: Box::new(to_id),
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn get_star_gift_collections(
    handle: u64,
    peer_id: i64,
) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: PaymentsStarGiftCollections = rpc(
            state,
            PaymentsGetStarGiftCollectionsRequest {
                peer: Box::new(peer),
                hash: 0,
            },
        )?;
        Ok(match result {
            PaymentsStarGiftCollections::PaymentsStarGiftCollections(collections) => {
                vector_boxed_items(&collections.collections)
                    .map(|collection| match collection {
                        StarGiftCollection::StarGiftCollection(collection) => {
                            Ok(CommerceRowDto {
                                id: collection.collection_id.to_string(),
                                title: collection.title.clone(),
                                subtitle: String::new(),
                                amount: collection.gifts_count as i64,
                                extra: format!("hash={}", collection.hash),
                            })
                        }
                        _ => Err(unknown("StarGiftCollection")),
                    })
                    .collect::<Result<Vec<_>, _>>()?
            }
            PaymentsStarGiftCollections::PaymentsStarGiftCollectionsNotModified(_) => {
                return Err(MtprotoError::Message(
                    "FAILED collections-not-modified: hash not tracked".into(),
                ));
            }
            _ => return Err(unknown("payments.StarGiftCollections")),
        })
    })
}

#[uniffi::export]
pub fn create_star_gift_collection(
    handle: u64,
    peer_id: i64,
    title: String,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: StarGiftCollection = rpc(
            state,
            PaymentsCreateStarGiftCollectionRequest {
                peer: Box::new(peer),
                title,
                stargift: boxed_vector(Vec::new()),
            },
        )?;
        match result {
            StarGiftCollection::StarGiftCollection(collection) => Ok(CommerceRowDto {
                id: collection.collection_id.to_string(),
                title: collection.title,
                subtitle: String::new(),
                amount: collection.gifts_count as i64,
                extra: format!("hash={}", collection.hash),
            }),
            _ => Err(MtprotoError::Message("FAILED unknown-constructor: collection".into())),
        }
    })
}

#[uniffi::export]
pub fn delete_star_gift_collection(
    handle: u64,
    peer_id: i64,
    collection_id: i32,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: Bool = rpc(
            state,
            PaymentsDeleteStarGiftCollectionRequest {
                peer: Box::new(peer),
                collection_id,
            },
        )?;
        bool_or_fail(result, "delete-star-gift-collection")
    })
}

#[uniffi::export]
pub fn rename_star_gift_collection(
    handle: u64,
    peer_id: i64,
    collection_id: i32,
    title: String,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: StarGiftCollection = rpc(
            state,
            PaymentsUpdateStarGiftCollectionRequest {
                flags: PaymentsUpdateStarGiftCollectionRequest::TITLE_FLAG,
                peer: Box::new(peer),
                collection_id,
                title: Some(title),
                delete_stargift: None,
                add_stargift: None,
                order: None,
            },
        )?;
        match result {
            StarGiftCollection::StarGiftCollection(collection) => Ok(CommerceRowDto {
                id: collection.collection_id.to_string(),
                title: collection.title,
                subtitle: String::new(),
                amount: collection.gifts_count as i64,
                extra: format!("hash={}", collection.hash),
            }),
            _ => Err(MtprotoError::Message("FAILED unknown-constructor: collection".into())),
        }
    })
}

#[uniffi::export]
pub fn reorder_star_gift_collections(
    handle: u64,
    peer_id: i64,
    order: Vec<i32>,
) -> Result<bool, MtprotoError> {
    ensure_unique_order(&order, "reorder-star-gift-collections")?;
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: Bool = rpc(
            state,
            PaymentsReorderStarGiftCollectionsRequest {
                peer: Box::new(peer),
                order: plain_vector(order),
            },
        )?;
        bool_or_fail(result, "reorder-star-gift-collections")
    })
}

fn payment_result_dto(
    result: PaymentsPaymentResult,
) -> Result<PaymentResultDto, MtprotoError> {
    match result {
        PaymentsPaymentResult::PaymentsPaymentResult(_) => Ok(PaymentResultDto {
            kind: "paid".into(),
            url: None,
        }),
        PaymentsPaymentResult::PaymentsPaymentVerificationNeeded(needed) => {
            Ok(PaymentResultDto {
                kind: "verification_needed".into(),
                url: Some(needed.url),
            })
        }
        _ => Err(MtprotoError::Message(
            "FAILED unknown-constructor: payments.PaymentResult".into(),
        )),
    }
}

fn invoice_input(
    state: &ClientState,
    peer_id: i64,
    msg_id: i32,
    slug: String,
) -> Result<InputInvoice, MtprotoError> {
    if !slug.is_empty() && (msg_id != 0 || peer_id != 0) {
        return Err(MtprotoError::Message(format!(
            "FAILED invoice-identity: slug is mutually exclusive with peer and message id, got peer={peer_id} msg_id={msg_id} slug='{slug}'"
        )));
    }
    if !slug.is_empty() {
        return Ok(InputInvoice::InputInvoiceSlug(InputInvoiceSlugConstructor {
            slug,
        }));
    }
    if msg_id == 0 {
        return Err(MtprotoError::Message(
            "invoice needs a message id or slug".into(),
        ));
    }
    Ok(InputInvoice::InputInvoiceMessage(
        InputInvoiceMessageConstructor {
            peer: Box::new(input_peer(state, peer_id)?),
            msg_id,
        },
    ))
}

fn invoice_parts(
    invoice: &Invoice,
) -> Result<(String, i64, Vec<CommerceRowDto>, [bool; 5]), MtprotoError> {
    match invoice {
        Invoice::Invoice(invoice) => {
            let prices: Vec<CommerceRowDto> = vector_boxed_items(&invoice.prices)
                .map(|price| match price {
                    LabeledPrice::LabeledPrice(price) => Ok(CommerceRowDto {
                        id: String::new(),
                        title: price.label.clone(),
                        subtitle: String::new(),
                        amount: price.amount,
                        extra: String::new(),
                    }),
                    _ => Err(unknown("LabeledPrice")),
                })
                .collect::<Result<Vec<_>, _>>()?;
            let total = prices.iter().map(|price| price.amount).sum();
            Ok((
                invoice.currency.clone(),
                total,
                prices,
                [
                    invoice.name_requested.is_some(),
                    invoice.phone_requested.is_some(),
                    invoice.email_requested.is_some(),
                    invoice.shipping_address_requested.is_some(),
                    invoice.flexible.is_some(),
                ],
            ))
        }
        _ => Err(unknown("Invoice")),
    }
}

fn payment_form_dto(form: PaymentsPaymentForm) -> Result<PaymentFormDto, MtprotoError> {
    match form {
        PaymentsPaymentForm::PaymentsPaymentForm(form) => {
            let (currency, total, prices, needs) = invoice_parts(&form.invoice)?;
            Ok(PaymentFormDto {
                form_id: form.form_id,
                kind: "provider".into(),
                title: form.title,
                description: form.description,
                currency,
                total,
                url: form.url,
                native_provider: form.native_provider,
                can_save_credentials: form.can_save_credentials.is_some(),
                password_missing: form.password_missing.is_some(),
                saved_credentials: form
                    .saved_credentials
                    .as_ref()
                    .map(|saved| {
                        vector_boxed_items(saved)
                            .map(|credential| match credential {
                                PaymentSavedCredentials::PaymentSavedCredentialsCard(card) => {
                                    Ok(CommerceRowDto {
                                        id: card.id.clone(),
                                        title: card.title.clone(),
                                        subtitle: String::new(),
                                        amount: 0,
                                        extra: String::new(),
                                    })
                                }
                                _ => Err(unknown("PaymentSavedCredentials")),
                            })
                            .collect::<Result<Vec<_>, _>>()
                    })
                    .transpose()?
                    .unwrap_or_default(),
                prices,
                needs_name: needs[0],
                needs_phone: needs[1],
                needs_email: needs[2],
                needs_shipping: needs[3],
                flexible: needs[4],
            })
        }
        PaymentsPaymentForm::PaymentsPaymentFormStars(form) => {
            let (currency, total, prices, needs) = invoice_parts(&form.invoice)?;
            Ok(PaymentFormDto {
                form_id: form.form_id,
                kind: "stars".into(),
                title: form.title,
                description: form.description,
                currency,
                total,
                url: String::new(),
                native_provider: None,
                can_save_credentials: false,
                password_missing: false,
                saved_credentials: Vec::new(),
                prices,
                needs_name: needs[0],
                needs_phone: needs[1],
                needs_email: needs[2],
                needs_shipping: needs[3],
                flexible: needs[4],
            })
        }
        PaymentsPaymentForm::PaymentsPaymentFormStarGift(form) => {
            let (currency, total, prices, needs) = invoice_parts(&form.invoice)?;
            Ok(PaymentFormDto {
                form_id: form.form_id,
                kind: "star_gift".into(),
                title: String::new(),
                description: String::new(),
                currency,
                total,
                url: String::new(),
                native_provider: None,
                can_save_credentials: false,
                password_missing: false,
                saved_credentials: Vec::new(),
                prices,
                needs_name: needs[0],
                needs_phone: needs[1],
                needs_email: needs[2],
                needs_shipping: needs[3],
                flexible: needs[4],
            })
        }
        _ => Err(unknown("payments.PaymentForm")),
    }
}

#[uniffi::export]
pub fn get_payment_form(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    slug: String,
) -> Result<PaymentFormDto, MtprotoError> {
    with_state(handle, |state| {
        let invoice = invoice_input(state, peer_id, msg_id, slug)?;
        let form: PaymentsPaymentForm = rpc(
            state,
            PaymentsGetPaymentFormRequest {
                flags: 0,
                invoice: Box::new(invoice),
                theme_params: None,
            },
        )?;
        payment_form_dto(form)
    })
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn validate_requested_info(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    slug: String,
    save: bool,
    name: String,
    phone: String,
    email: String,
    street_line1: String,
    street_line2: String,
    city: String,
    region: String,
    country_iso2: String,
    post_code: String,
) -> Result<ValidatedInfoDto, MtprotoError> {
    with_state(handle, |state| {
        let invoice = invoice_input(state, peer_id, msg_id, slug)?;
        let mut flags = 0;
        let name = (!name.is_empty()).then(|| {
            flags |= PaymentRequestedInfoConstructor::NAME_FLAG;
            name
        });
        let phone = (!phone.is_empty()).then(|| {
            flags |= PaymentRequestedInfoConstructor::PHONE_FLAG;
            phone
        });
        let email = (!email.is_empty()).then(|| {
            flags |= PaymentRequestedInfoConstructor::EMAIL_FLAG;
            email
        });
        let shipping_address = (!street_line1.is_empty()
            || !street_line2.is_empty()
            || !city.is_empty()
            || !region.is_empty()
            || !country_iso2.is_empty()
            || !post_code.is_empty())
        .then(|| {
            flags |= PaymentRequestedInfoConstructor::SHIPPING_ADDRESS_FLAG;
            Box::new(PostAddress::PostAddress(PostAddressConstructor {
                street_line1,
                street_line2,
                city,
                state: region,
                country_iso2,
                post_code,
            }))
        });
        let result: PaymentsValidatedRequestedInfo = rpc(
            state,
            PaymentsValidateRequestedInfoRequest {
                flags: if save {
                    PaymentsValidateRequestedInfoRequest::SAVE_FLAG
                } else {
                    0
                },
                save: opt_true(save),
                invoice: Box::new(invoice),
                info: Box::new(PaymentRequestedInfo::PaymentRequestedInfo(
                    PaymentRequestedInfoConstructor {
                        flags,
                        name,
                        phone,
                        email,
                        shipping_address,
                    },
                )),
            },
        )?;
        let PaymentsValidatedRequestedInfo::PaymentsValidatedRequestedInfo(validated) = result
        else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: validated info".into()));
        };
        Ok(ValidatedInfoDto {
            id: validated.id,
            shipping_options: validated
                .shipping_options
                .as_ref()
                .map(|options| {
                    vector_boxed_items(options)
                        .map(|option| match option {
                            ShippingOption::ShippingOption(option) => Ok(CommerceRowDto {
                                id: option.id.clone(),
                                title: option.title.clone(),
                                subtitle: String::new(),
                                amount: vector_boxed_items(&option.prices)
                                    .map(|price| match price {
                                        LabeledPrice::LabeledPrice(price) => Ok(price.amount),
                                        _ => Err(unknown("LabeledPrice")),
                                    })
                                    .collect::<Result<Vec<_>, _>>()?
                                    .iter()
                                    .sum(),
                                extra: String::new(),
                            }),
                            _ => Err(unknown("ShippingOption")),
                        })
                        .collect::<Result<Vec<_>, _>>()
                })
                .transpose()?
                .unwrap_or_default(),
        })
    })
}

#[uniffi::export]
pub fn send_stars_payment_form(
    handle: u64,
    form_id: i64,
    peer_id: i64,
    msg_id: i32,
    slug: String,
) -> Result<PaymentResultDto, MtprotoError> {
    with_state(handle, |state| {
        let invoice = invoice_input(state, peer_id, msg_id, slug)?;
        let result: PaymentsPaymentResult = rpc(
            state,
            PaymentsSendStarsFormRequest {
                form_id,
                invoice: Box::new(invoice),
            },
        )?;
        payment_result_dto(result)
    })
}

#[uniffi::export]
pub fn get_payment_receipt(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let receipt: PaymentsPaymentReceipt = rpc(
            state,
            PaymentsGetPaymentReceiptRequest {
                peer: Box::new(peer),
                msg_id,
            },
        )?;
        Ok(match receipt {
            PaymentsPaymentReceipt::PaymentsPaymentReceipt(receipt) => CommerceRowDto {
                id: String::new(),
                title: receipt.title,
                subtitle: receipt.description,
                amount: receipt.total_amount,
                extra: format!(
                    "date={} currency={} credentials={}",
                    receipt.date, receipt.currency, receipt.credentials_title
                ),
            },
            PaymentsPaymentReceipt::PaymentsPaymentReceiptStars(receipt) => CommerceRowDto {
                id: receipt.transaction_id,
                title: receipt.title,
                subtitle: receipt.description,
                amount: receipt.total_amount,
                extra: format!("date={} currency={}", receipt.date, receipt.currency),
            },
            _ => return Err(MtprotoError::Message("FAILED unknown-constructor: payment receipt".into())),
        })
    })
}

#[uniffi::export]
pub fn get_saved_payment_info(handle: u64) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let result: PaymentsSavedInfo = rpc(state, PaymentsGetSavedInfoRequest {})?;
        let PaymentsSavedInfo::PaymentsSavedInfo(saved) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: saved info".into()));
        };
        let (name, phone, email, shipping) = match saved.saved_info.as_deref() {
            Some(PaymentRequestedInfo::PaymentRequestedInfo(info)) => {
                let shipping = match info.shipping_address.as_deref() {
                    Some(PostAddress::PostAddress(address)) => format!(
                        "shipping_address={} {} {} {} {} {}",
                        address.street_line1,
                        address.street_line2,
                        address.city,
                        address.state,
                        address.country_iso2,
                        address.post_code
                    ),
                    None => "shipping_address=".to_string(),
                    Some(_) => return Err(unknown("PostAddress")),
                };
                (
                    info.name.clone().unwrap_or_default(),
                    info.phone.clone().unwrap_or_default(),
                    info.email.clone().unwrap_or_default(),
                    shipping,
                )
            }
            None => (
                String::new(),
                String::new(),
                String::new(),
                "shipping_address=".to_string(),
            ),
            Some(_) => return Err(unknown("PaymentRequestedInfo")),
        };
        Ok(CommerceRowDto {
            id: String::new(),
            title: name,
            subtitle: email,
            amount: 0,
            extra: format!(
                "phone={} has_saved_credentials={} {}",
                phone,
                saved.has_saved_credentials.is_some(),
                shipping
            ),
        })
    })
}

#[uniffi::export]
pub fn clear_saved_payment_info(
    handle: u64,
    credentials: bool,
    info: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let mut flags = 0;
        if credentials {
            flags |= PaymentsClearSavedInfoRequest::CREDENTIALS_FLAG;
        }
        if info {
            flags |= PaymentsClearSavedInfoRequest::INFO_FLAG;
        }
        let result: Bool = rpc(
            state,
            PaymentsClearSavedInfoRequest {
                flags,
                credentials: opt_true(credentials),
                info: opt_true(info),
            },
        )?;
        bool_or_fail(result, "clear-saved-payment-info")
    })
}

#[uniffi::export]
pub fn get_premium_promo(handle: u64) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let result: HelpPremiumPromo = rpc(state, HelpGetPremiumPromoRequest {})?;
        let HelpPremiumPromo::HelpPremiumPromo(promo) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: premium promo".into()));
        };
        let mut rows = vec![CommerceRowDto {
            id: String::new(),
            title: promo.status_text,
            subtitle: String::new(),
            amount: 0,
            extra: "status".into(),
        }];
        rows.extend(
            vector_boxed_items(&promo.period_options)
                .map(|option| match option {
                    PremiumSubscriptionOption::PremiumSubscriptionOption(option) => {
                        Ok(CommerceRowDto {
                            id: option.store_product.clone().unwrap_or_default(),
                            title: format!("{} months", option.months),
                            subtitle: option.currency.clone(),
                            amount: option.amount,
                            extra: format!(
                                "current={} bot_url={}",
                                option.current.is_some(),
                                option.bot_url
                            ),
                        })
                    }
                    _ => Err(unknown("PremiumSubscriptionOption")),
                })
                .collect::<Result<Vec<_>, _>>()?,
        );
        Ok(rows)
    })
}

#[uniffi::export]
pub fn check_gift_code(handle: u64, slug: String) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let result: PaymentsCheckedGiftCode =
            rpc(state, PaymentsCheckGiftCodeRequest { slug })?;
        let PaymentsCheckedGiftCode::PaymentsCheckedGiftCode(checked) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: checked gift code".into()));
        };
        Ok(CommerceRowDto {
            id: String::new(),
            title: format!("{} days", checked.days),
            subtitle: String::new(),
            amount: checked.days as i64,
            extra: format!(
                "date={} used_date={} via_giveaway={}",
                checked.date,
                checked.used_date.unwrap_or(0),
                checked.via_giveaway.is_some()
            ),
        })
    })
}

#[uniffi::export]
pub fn apply_gift_code(handle: u64, slug: String) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let _: Updates = rpc(state, PaymentsApplyGiftCodeRequest { slug })?;
        Ok(())
    })
}

#[uniffi::export]
pub fn get_quick_replies(handle: u64) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let result: MessagesQuickReplies =
            rpc(state, MessagesGetQuickRepliesRequest { hash: 0 })?;
        Ok(match result {
            MessagesQuickReplies::MessagesQuickReplies(replies) => {
                vector_boxed_items(&replies.quick_replies)
                    .map(|reply| match reply {
                        QuickReply::QuickReply(reply) => Ok(CommerceRowDto {
                            id: reply.shortcut_id.to_string(),
                            title: reply.shortcut.clone(),
                            subtitle: String::new(),
                            amount: reply.count as i64,
                            extra: format!("top_message={}", reply.top_message),
                        }),
                        _ => Err(unknown("QuickReply")),
                    })
                    .collect::<Result<Vec<_>, _>>()?
            }
            MessagesQuickReplies::MessagesQuickRepliesNotModified(_) => {
                return Err(MtprotoError::Message(
                    "FAILED quick-replies-not-modified: hash not tracked".into(),
                ));
            }
            _ => return Err(unknown("messages.QuickReplies")),
        })
    })
}

#[uniffi::export]
pub fn edit_quick_reply_shortcut(
    handle: u64,
    shortcut_id: i32,
    shortcut: String,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let result: Bool = rpc(
            state,
            MessagesEditQuickReplyShortcutRequest {
                shortcut_id,
                shortcut,
            },
        )?;
        bool_or_fail(result, "edit-quick-reply-shortcut")
    })
}

#[uniffi::export]
pub fn delete_quick_reply_shortcut(handle: u64, shortcut_id: i32) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let result: Bool = rpc(
            state,
            MessagesDeleteQuickReplyShortcutRequest { shortcut_id },
        )?;
        bool_or_fail(result, "delete-quick-reply-shortcut")
    })
}

#[uniffi::export]
pub fn reorder_quick_replies(handle: u64, order: Vec<i32>) -> Result<bool, MtprotoError> {
    ensure_unique_order(&order, "reorder-quick-replies")?;
    with_state(handle, |state| {
        let result: Bool = rpc(
            state,
            MessagesReorderQuickRepliesRequest {
                order: plain_vector(order),
            },
        )?;
        bool_or_fail(result, "reorder-quick-replies")
    })
}

#[uniffi::export]
pub fn send_quick_reply_messages(
    handle: u64,
    peer_id: i64,
    shortcut_id: i32,
    message_ids: Vec<i32>,
    random_ids: Vec<i64>,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let _: Updates = rpc(
            state,
            MessagesSendQuickReplyMessagesRequest {
                peer: Box::new(peer),
                shortcut_id,
                id: plain_vector(message_ids),
                random_id: plain_vector(random_ids),
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn delete_quick_reply_messages(
    handle: u64,
    shortcut_id: i32,
    message_ids: Vec<i32>,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let _: Updates = rpc(
            state,
            MessagesDeleteQuickReplyMessagesRequest {
                shortcut_id,
                id: plain_vector(message_ids),
            },
        )?;
        Ok(())
    })
}

/// Current business settings from `users.getFullUser` (self). Recipients are
/// read back and preserved on update; they are never defaulted silently.
fn self_user_full(state: &mut ClientState) -> Result<UserFullConstructor, MtprotoError> {
    let result: UsersUserFull = rpc(
        state,
        UsersGetFullUserRequest {
            id: Box::new(InputUser::InputUserSelf(InputUserSelfConstructor {})),
        },
    )?;
    let UsersUserFull::UsersUserFull(full) = result else {
        return Err(unknown("users.UserFull"));
    };
    match *full.full_user {
        UserFull::UserFull(full) => Ok(full),
        _ => Err(unknown("UserFull")),
    }
}

fn input_users_from_ids(
    state: &ClientState,
    ids: &Vector<i64>,
    context: &str,
) -> Result<Vec<InputUser>, MtprotoError> {
    vector_items(ids)
        .iter()
        .map(|id| {
            input_user(state, *id).map_err(|_| {
                MtprotoError::Message(format!(
                    "FAILED {context}-recipients: user {id} not in peer cache, refresh chats first"
                ))
            })
        })
        .collect()
}

fn preserved_recipients(
    state: &ClientState,
    current: Option<&BusinessRecipients>,
    context: &str,
    confirm_all_private_chats: bool,
) -> Result<Box<InputBusinessRecipients>, MtprotoError> {
    let current = match current {
        Some(BusinessRecipients::BusinessRecipients(current)) => current,
        Some(_) => return Err(unknown("BusinessRecipients")),
        None => {
            // First setup: inputBusinessRecipients with exclude_selected and
            // an empty selection inverts to all private chats. That scope
            // must be disclosed and confirmed explicitly first.
            if !confirm_all_private_chats {
                return Err(MtprotoError::Message(format!(
                    "FAILED {context}-recipients: first setup applies to all private chats and needs explicit confirmation"
                )));
            }
            return Ok(Box::new(InputBusinessRecipients::InputBusinessRecipients(
                InputBusinessRecipientsConstructor {
                    flags: InputBusinessRecipientsConstructor::EXCLUDE_SELECTED_FLAG,
                    existing_chats: None,
                    new_chats: None,
                    contacts: None,
                    non_contacts: None,
                    exclude_selected: opt_true(true),
                    users: None,
                },
            )));
        }
    };
    let mut flags = 0;
    if current.existing_chats.is_some() {
        flags |= InputBusinessRecipientsConstructor::EXISTING_CHATS_FLAG;
    }
    if current.new_chats.is_some() {
        flags |= InputBusinessRecipientsConstructor::NEW_CHATS_FLAG;
    }
    if current.contacts.is_some() {
        flags |= InputBusinessRecipientsConstructor::CONTACTS_FLAG;
    }
    if current.non_contacts.is_some() {
        flags |= InputBusinessRecipientsConstructor::NON_CONTACTS_FLAG;
    }
    if current.exclude_selected.is_some() {
        flags |= InputBusinessRecipientsConstructor::EXCLUDE_SELECTED_FLAG;
    }
    let users = match &current.users {
        Some(ids) => {
            flags |= InputBusinessRecipientsConstructor::USERS_FLAG;
            Some(boxed_vector(input_users_from_ids(state, ids, context)?))
        }
        None => None,
    };
    Ok(Box::new(InputBusinessRecipients::InputBusinessRecipients(
        InputBusinessRecipientsConstructor {
            flags,
            existing_chats: opt_true(current.existing_chats.is_some()),
            new_chats: opt_true(current.new_chats.is_some()),
            contacts: opt_true(current.contacts.is_some()),
            non_contacts: opt_true(current.non_contacts.is_some()),
            exclude_selected: opt_true(current.exclude_selected.is_some()),
            users,
        },
    )))
}

fn preserved_bot_recipients(
    state: &mut ClientState,
    bot_peer_id: i64,
    confirm_all_private_chats: bool,
) -> Result<Box<InputBusinessBotRecipients>, MtprotoError> {
    let cached = require_usable_peer(&state.peers, bot_peer_id)?;
    let bot_id = cached.id;
    let result: AccountConnectedBots = rpc(state, AccountGetConnectedBotsRequest {})?;
    let AccountConnectedBots::AccountConnectedBots(bots) = result else {
        return Err(unknown("account.ConnectedBots"));
    };
    let mut current = None;
    for bot in vector_boxed_items(&bots.connected_bots) {
        match bot {
            ConnectedBot::ConnectedBot(bot) if bot.bot_id == bot_id => {
                current = Some(&*bot.recipients);
            }
            ConnectedBot::ConnectedBot(_) => {}
            _ => return Err(unknown("ConnectedBot")),
        }
    }
    let current = match current {
        Some(BusinessBotRecipients::BusinessBotRecipients(current)) => current,
        Some(_) => return Err(unknown("BusinessBotRecipients")),
        None => {
            // First connect: exclude_selected with an empty selection
            // inverts to all private chats; explicit confirmation required.
            if !confirm_all_private_chats {
                return Err(MtprotoError::Message(
                    "FAILED chatbot-recipients: first setup applies to all private chats and needs explicit confirmation".into(),
                ));
            }
            return Ok(Box::new(
                InputBusinessBotRecipients::InputBusinessBotRecipients(
                    InputBusinessBotRecipientsConstructor {
                        flags: InputBusinessBotRecipientsConstructor::EXCLUDE_SELECTED_FLAG,
                        existing_chats: None,
                        new_chats: None,
                        contacts: None,
                        non_contacts: None,
                        exclude_selected: opt_true(true),
                        users: None,
                        exclude_users: None,
                    },
                ),
            ));
        }
    };
    let mut flags = 0;
    if current.existing_chats.is_some() {
        flags |= InputBusinessBotRecipientsConstructor::EXISTING_CHATS_FLAG;
    }
    if current.new_chats.is_some() {
        flags |= InputBusinessBotRecipientsConstructor::NEW_CHATS_FLAG;
    }
    if current.contacts.is_some() {
        flags |= InputBusinessBotRecipientsConstructor::CONTACTS_FLAG;
    }
    if current.non_contacts.is_some() {
        flags |= InputBusinessBotRecipientsConstructor::NON_CONTACTS_FLAG;
    }
    if current.exclude_selected.is_some() {
        flags |= InputBusinessBotRecipientsConstructor::EXCLUDE_SELECTED_FLAG;
    }
    let users = match &current.users {
        Some(ids) => {
            flags |= InputBusinessBotRecipientsConstructor::USERS_FLAG;
            Some(boxed_vector(input_users_from_ids(state, ids, "chatbot")?))
        }
        None => None,
    };
    let exclude_users = match &current.exclude_users {
        Some(ids) => {
            flags |= InputBusinessBotRecipientsConstructor::EXCLUDE_USERS_FLAG;
            Some(boxed_vector(input_users_from_ids(state, ids, "chatbot")?))
        }
        None => None,
    };
    Ok(Box::new(
        InputBusinessBotRecipients::InputBusinessBotRecipients(
            InputBusinessBotRecipientsConstructor {
                flags,
                existing_chats: opt_true(current.existing_chats.is_some()),
                new_chats: opt_true(current.new_chats.is_some()),
                contacts: opt_true(current.contacts.is_some()),
                non_contacts: opt_true(current.non_contacts.is_some()),
                exclude_selected: opt_true(current.exclude_selected.is_some()),
                users,
                exclude_users,
            },
        ),
    ))
}

#[uniffi::export]
pub fn update_business_greeting(
    handle: u64,
    shortcut_id: i32,
    no_activity_days: i32,
    clear: bool,
    confirm_all_private_chats: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        if !clear && no_activity_days < 0 {
            return Err(MtprotoError::Message(format!(
                "FAILED business-greeting: no_activity_days {no_activity_days} is negative"
            )));
        }
        let message = if clear {
            None
        } else {
            let full = self_user_full(state)?;
            let current = match full.business_greeting_message.as_deref() {
                Some(BusinessGreetingMessage::BusinessGreetingMessage(message)) => {
                    Some(&*message.recipients)
                }
                Some(_) => return Err(unknown("BusinessGreetingMessage")),
                None => None,
            };
            Some(Box::new(
                InputBusinessGreetingMessage::InputBusinessGreetingMessage(
                    InputBusinessGreetingMessageConstructor {
                        shortcut_id,
                        recipients: preserved_recipients(state, current, "greeting", confirm_all_private_chats)?,
                        no_activity_days,
                    },
                ),
            ))
        };
        let result: Bool = rpc(
            state,
            AccountUpdateBusinessGreetingMessageRequest {
                flags: if message.is_some() {
                    AccountUpdateBusinessGreetingMessageRequest::MESSAGE_FLAG
                } else {
                    0
                },
                message,
            },
        )?;
        bool_or_fail(result, "business-greeting")
    })
}

/// `schedule`: `always`, `outside_work_hours`, or `custom:<start>:<end>` unix seconds.
#[uniffi::export]
pub fn update_business_away(
    handle: u64,
    shortcut_id: i32,
    schedule: String,
    offline_only: bool,
    clear: bool,
    confirm_all_private_chats: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let schedule = if clear {
            // Clearing must not be blocked by an invalid schedule value.
            BusinessAwayMessageSchedule::BusinessAwayMessageScheduleAlways(
                BusinessAwayMessageScheduleAlwaysConstructor {},
            )
        } else if schedule == "outside_work_hours" {
            BusinessAwayMessageSchedule::BusinessAwayMessageScheduleOutsideWorkHours(
                BusinessAwayMessageScheduleOutsideWorkHoursConstructor {},
            )
        } else if let Some(rest) = schedule.strip_prefix("custom:") {
            let mut parts = rest.split(':');
            let parsed = (|| {
                let start: i32 = parts.next()?.parse().ok()?;
                let end: i32 = parts.next()?.parse().ok()?;
                if parts.next().is_some() || start < 0 || end < 0 || start >= end {
                    return None;
                }
                Some((start, end))
            })();
            let Some((start, end)) = parsed else {
                return Err(MtprotoError::Message(format!(
                    "FAILED business-away: invalid custom schedule '{schedule}', expected custom:<start>:<end> unix seconds"
                )));
            };
            BusinessAwayMessageSchedule::BusinessAwayMessageScheduleCustom(
                BusinessAwayMessageScheduleCustomConstructor {
                    start_date: start,
                    end_date: end,
                },
            )
        } else if schedule == "always" {
            BusinessAwayMessageSchedule::BusinessAwayMessageScheduleAlways(
                BusinessAwayMessageScheduleAlwaysConstructor {},
            )
        } else {
            return Err(MtprotoError::Message(format!(
                "FAILED business-away: unknown schedule '{schedule}'"
            )));
        };
        let message = if clear {
            None
        } else {
            let full = self_user_full(state)?;
            let current = match full.business_away_message.as_deref() {
                Some(BusinessAwayMessage::BusinessAwayMessage(message)) => {
                    Some(&*message.recipients)
                }
                Some(_) => return Err(unknown("BusinessAwayMessage")),
                None => None,
            };
            Some(Box::new(InputBusinessAwayMessage::InputBusinessAwayMessage(
                InputBusinessAwayMessageConstructor {
                    flags: if offline_only {
                        InputBusinessAwayMessageConstructor::OFFLINE_ONLY_FLAG
                    } else {
                        0
                    },
                    offline_only: opt_true(offline_only),
                    shortcut_id,
                    schedule: Box::new(schedule),
                    recipients: preserved_recipients(state, current, "away", confirm_all_private_chats)?,
                },
            )))
        };
        let result: Bool = rpc(
            state,
            AccountUpdateBusinessAwayMessageRequest {
                flags: if message.is_some() {
                    AccountUpdateBusinessAwayMessageRequest::MESSAGE_FLAG
                } else {
                    0
                },
                message,
            },
        )?;
        bool_or_fail(result, "business-away")
    })
}

/// `weekly_open`: comma-separated `start-end` minute-of-week ranges.
#[uniffi::export]
pub fn update_business_work_hours(
    handle: u64,
    timezone_id: String,
    weekly_open: String,
    clear: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let mut ranges: Vec<BusinessWeeklyOpen> = Vec::new();
        if !clear {
            if timezone_id.trim().is_empty() {
                return Err(MtprotoError::Message(
                    "FAILED business-work-hours: timezone is empty".into(),
                ));
            }
            if weekly_open.trim().is_empty() {
                return Err(MtprotoError::Message(
                    "FAILED business-work-hours: weekly_open is empty".into(),
                ));
            }
            for range in weekly_open.split(',') {
                let parsed = range.trim().split_once('-').and_then(|(start, end)| {
                    Some((
                        start.trim().parse::<i32>().ok()?,
                        end.trim().parse::<i32>().ok()?,
                    ))
                });
                let Some((start_minute, end_minute)) = parsed else {
                    return Err(MtprotoError::Message(format!(
                        "FAILED business-work-hours: invalid range '{range}', expected start-end minutes"
                    )));
                };
                if start_minute < 0 || end_minute > 7 * 24 * 60 || start_minute >= end_minute {
                    return Err(MtprotoError::Message(format!(
                        "FAILED business-work-hours: range {start_minute}-{end_minute} outside 0..10080 or empty"
                    )));
                }
                ranges.push(BusinessWeeklyOpen::BusinessWeeklyOpen(
                    BusinessWeeklyOpenConstructor {
                        start_minute,
                        end_minute,
                    },
                ));
            }
        }
        let hours = (!clear).then(|| {
            Box::new(BusinessWorkHours::BusinessWorkHours(
                BusinessWorkHoursConstructor {
                    flags: 0,
                    open_now: None,
                    timezone_id,
                    weekly_open: boxed_vector(ranges),
                },
            ))
        });
        let result: Bool = rpc(
            state,
            AccountUpdateBusinessWorkHoursRequest {
                flags: if hours.is_some() {
                    AccountUpdateBusinessWorkHoursRequest::BUSINESS_WORK_HOURS_FLAG
                } else {
                    0
                },
                business_work_hours: hours,
            },
        )?;
        bool_or_fail(result, "business-work-hours")
    })
}

#[uniffi::export]
pub fn update_business_location(
    handle: u64,
    latitude: f64,
    longitude: f64,
    address: String,
    clear: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        if !clear
            && (!latitude.is_finite()
                || !longitude.is_finite()
                || !(-90.0..=90.0).contains(&latitude)
                || !(-180.0..=180.0).contains(&longitude)
                || (latitude == 0.0 && longitude == 0.0))
        {
            return Err(MtprotoError::Message(format!(
                "FAILED business-location: invalid coordinates {latitude},{longitude}"
            )));
        }
        let geo_point = (!clear).then(|| {
            Box::new(InputGeoPoint::InputGeoPoint(InputGeoPointConstructor {
                flags: 0,
                lat: latitude,
                long: longitude,
                accuracy_radius: None,
            }))
        });
        let address = (!clear && !address.is_empty()).then_some(address);
        let mut flags = 0;
        if geo_point.is_some() {
            flags |= AccountUpdateBusinessLocationRequest::GEO_POINT_FLAG;
        }
        if address.is_some() {
            flags |= AccountUpdateBusinessLocationRequest::ADDRESS_FLAG;
        }
        let result: Bool = rpc(
            state,
            AccountUpdateBusinessLocationRequest {
                flags,
                geo_point,
                address,
            },
        )?;
        bool_or_fail(result, "business-location")
    })
}

#[uniffi::export]
pub fn update_business_intro(
    handle: u64,
    title: String,
    description: String,
    clear: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        if !clear && title.trim().is_empty() && description.trim().is_empty() {
            return Err(MtprotoError::Message(
                "FAILED business-intro: title and description are both empty".into(),
            ));
        }
        let intro = if clear {
            None
        } else {
            let full = self_user_full(state)?;
            let sticker = match full.business_intro {
                Some(intro) => match *intro {
                    BusinessIntro::BusinessIntro(current) => match current.sticker {
                        Some(sticker) => match *sticker {
                            Document::Document(document) => Some(Box::new(
                                InputDocument::InputDocument(InputDocumentConstructor {
                                    id: document.id,
                                    access_hash: document.access_hash,
                                    file_reference: document.file_reference,
                                }),
                            )),
                            Document::DocumentEmpty(_) => {
                                return Err(MtprotoError::Message(
                                    "FAILED business-intro-sticker: current intro sticker is empty and cannot be preserved".into(),
                                ));
                            }
                        },
                        None => None,
                    },
                    _ => return Err(unknown("BusinessIntro")),
                },
                None => None,
            };
            Some(Box::new(InputBusinessIntro::InputBusinessIntro(
                InputBusinessIntroConstructor {
                    flags: if sticker.is_some() {
                        InputBusinessIntroConstructor::STICKER_FLAG
                    } else {
                        0
                    },
                    title,
                    description,
                    sticker,
                },
            )))
        };
        let result: Bool = rpc(
            state,
            AccountUpdateBusinessIntroRequest {
                flags: if intro.is_some() {
                    AccountUpdateBusinessIntroRequest::INTRO_FLAG
                } else {
                    0
                },
                intro,
            },
        )?;
        bool_or_fail(result, "business-intro")
    })
}

#[uniffi::export]
pub fn get_connected_bots(handle: u64) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let result: AccountConnectedBots = rpc(state, AccountGetConnectedBotsRequest {})?;
        let AccountConnectedBots::AccountConnectedBots(bots) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: connected bots".into()));
        };
        Ok(vector_boxed_items(&bots.connected_bots)
            .map(|bot| match bot {
                ConnectedBot::ConnectedBot(bot) => {
                    let rights = match &*bot.rights {
                        BusinessBotRights::BusinessBotRights(rights) => {
                            let mut names = Vec::new();
                            if rights.reply.is_some() { names.push("reply"); }
                            if rights.read_messages.is_some() { names.push("read_messages"); }
                            if rights.delete_sent_messages.is_some() { names.push("delete_sent_messages"); }
                            if rights.delete_received_messages.is_some() { names.push("delete_received_messages"); }
                            if rights.edit_name.is_some() { names.push("edit_name"); }
                            if rights.edit_bio.is_some() { names.push("edit_bio"); }
                            if rights.edit_profile_photo.is_some() { names.push("edit_profile_photo"); }
                            if rights.edit_username.is_some() { names.push("edit_username"); }
                            if rights.view_gifts.is_some() { names.push("view_gifts"); }
                            if rights.sell_gifts.is_some() { names.push("sell_gifts"); }
                            if rights.change_gift_settings.is_some() { names.push("change_gift_settings"); }
                            if rights.transfer_and_upgrade_gifts.is_some() { names.push("transfer_and_upgrade_gifts"); }
                            if rights.transfer_stars.is_some() { names.push("transfer_stars"); }
                            if rights.manage_stories.is_some() { names.push("manage_stories"); }
                            names.join(",")
                        }
                        _ => return Err(unknown("BusinessBotRights")),
                    };
                    let recipients = match &*bot.recipients {
                        BusinessBotRecipients::BusinessBotRecipients(recipients) => format!(
                            "existing_chats={} new_chats={} contacts={} non_contacts={} exclude_selected={} users={} exclude_users={}",
                            recipients.existing_chats.is_some(),
                            recipients.new_chats.is_some(),
                            recipients.contacts.is_some(),
                            recipients.non_contacts.is_some(),
                            recipients.exclude_selected.is_some(),
                            recipients.users.as_ref().map(|ids| vector_items(ids).iter().map(i64::to_string).collect::<Vec<_>>().join(",")).unwrap_or_default(),
                            recipients.exclude_users.as_ref().map(|ids| vector_items(ids).iter().map(i64::to_string).collect::<Vec<_>>().join(",")).unwrap_or_default(),
                        ),
                        _ => return Err(unknown("BusinessBotRecipients")),
                    };
                    Ok(CommerceRowDto {
                        id: bot.bot_id.to_string(),
                        title: bot.device.clone().unwrap_or_default(),
                        subtitle: bot.location.clone().unwrap_or_default(),
                        amount: 0,
                        extra: format!(
                            "date={} rights={} recipients={}",
                            bot.date.unwrap_or(0),
                            rights,
                            recipients
                        ),
                    })
                }
                _ => Err(unknown("ConnectedBot")),
            })
            .collect::<Result<Vec<_>, _>>()?)
    })
}

/// `rights` is a comma list of BusinessBotRights field names
/// (`reply,read_messages,delete_sent_messages,...`); unknown names fail.
#[uniffi::export]
pub fn update_connected_bot(
    handle: u64,
    bot_peer_id: i64,
    rights: String,
    deleted: bool,
    confirm_all_private_chats: bool,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let bot = input_user(state, bot_peer_id)?;
        let mut parsed = BusinessBotRightsConstructor {
            flags: 0,
            reply: None,
            read_messages: None,
            delete_sent_messages: None,
            delete_received_messages: None,
            edit_name: None,
            edit_bio: None,
            edit_profile_photo: None,
            edit_username: None,
            view_gifts: None,
            sell_gifts: None,
            change_gift_settings: None,
            transfer_and_upgrade_gifts: None,
            transfer_stars: None,
            manage_stories: None,
        };
        // Disconnecting never depends on the rights text.
        let rights = if deleted { String::new() } else { rights };
        for name in rights.split(',').map(str::trim).filter(|n| !n.is_empty()) {
            match name {
                "reply" => {
                    parsed.flags |= BusinessBotRightsConstructor::REPLY_FLAG;
                    parsed.reply = opt_true(true);
                }
                "read_messages" => {
                    parsed.flags |= BusinessBotRightsConstructor::READ_MESSAGES_FLAG;
                    parsed.read_messages = opt_true(true);
                }
                "delete_sent_messages" => {
                    parsed.flags |= BusinessBotRightsConstructor::DELETE_SENT_MESSAGES_FLAG;
                    parsed.delete_sent_messages = opt_true(true);
                }
                "delete_received_messages" => {
                    parsed.flags |= BusinessBotRightsConstructor::DELETE_RECEIVED_MESSAGES_FLAG;
                    parsed.delete_received_messages = opt_true(true);
                }
                "edit_name" => {
                    parsed.flags |= BusinessBotRightsConstructor::EDIT_NAME_FLAG;
                    parsed.edit_name = opt_true(true);
                }
                "edit_bio" => {
                    parsed.flags |= BusinessBotRightsConstructor::EDIT_BIO_FLAG;
                    parsed.edit_bio = opt_true(true);
                }
                "edit_profile_photo" => {
                    parsed.flags |= BusinessBotRightsConstructor::EDIT_PROFILE_PHOTO_FLAG;
                    parsed.edit_profile_photo = opt_true(true);
                }
                "edit_username" => {
                    parsed.flags |= BusinessBotRightsConstructor::EDIT_USERNAME_FLAG;
                    parsed.edit_username = opt_true(true);
                }
                "view_gifts" => {
                    parsed.flags |= BusinessBotRightsConstructor::VIEW_GIFTS_FLAG;
                    parsed.view_gifts = opt_true(true);
                }
                "sell_gifts" => {
                    parsed.flags |= BusinessBotRightsConstructor::SELL_GIFTS_FLAG;
                    parsed.sell_gifts = opt_true(true);
                }
                "change_gift_settings" => {
                    parsed.flags |= BusinessBotRightsConstructor::CHANGE_GIFT_SETTINGS_FLAG;
                    parsed.change_gift_settings = opt_true(true);
                }
                "transfer_and_upgrade_gifts" => {
                    parsed.flags |= BusinessBotRightsConstructor::TRANSFER_AND_UPGRADE_GIFTS_FLAG;
                    parsed.transfer_and_upgrade_gifts = opt_true(true);
                }
                "transfer_stars" => {
                    parsed.flags |= BusinessBotRightsConstructor::TRANSFER_STARS_FLAG;
                    parsed.transfer_stars = opt_true(true);
                }
                "manage_stories" => {
                    parsed.flags |= BusinessBotRightsConstructor::MANAGE_STORIES_FLAG;
                    parsed.manage_stories = opt_true(true);
                }
                other => {
                    return Err(MtprotoError::Message(format!(
                        "FAILED unknown-business-bot-right: {other}"
                    )));
                }
            }
        }
        let mut flags = 0;
        if deleted {
            flags |= AccountUpdateConnectedBotRequest::DELETED_FLAG;
        } else {
            flags |= AccountUpdateConnectedBotRequest::RIGHTS_FLAG;
        }
        // Disconnecting must not depend on the current recipients: reading
        // them back can fail on recipient users missing from the peer
        // cache and would block removing the bot. The recipients field is
        // still required by the TL schema, so send an inert empty scope
        // (no chats selected) that the deleted flag makes irrelevant.
        // Connecting still preserves the existing recipients, computed
        // before the rpc call because it calls rpc with &mut state itself.
        let recipients = if deleted {
            Box::new(
                InputBusinessBotRecipients::InputBusinessBotRecipients(
                    InputBusinessBotRecipientsConstructor {
                        flags: 0,
                        existing_chats: None,
                        new_chats: None,
                        contacts: None,
                        non_contacts: None,
                        exclude_selected: None,
                        users: None,
                        exclude_users: None,
                    },
                ),
            )
        } else {
            preserved_bot_recipients(state, bot_peer_id, confirm_all_private_chats)?
        };
        let _: Updates = rpc(
            state,
            AccountUpdateConnectedBotRequest {
                flags,
                deleted: opt_true(deleted),
                rights: (!deleted)
                    .then(|| Box::new(BusinessBotRights::BusinessBotRights(parsed))),
                bot: Box::new(bot),
                recipients,
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn toggle_connected_bot_paused(
    handle: u64,
    peer_id: i64,
    paused: bool,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: Bool = rpc(
            state,
            AccountToggleConnectedBotPausedRequest {
                peer: Box::new(peer),
                paused: Box::new(if paused {
                    Bool::BoolTrue(BoolTrueConstructor {})
                } else {
                    Bool::BoolFalse(BoolFalseConstructor {})
                }),
            },
        )?;
        bool_or_fail(result, "toggle-connected-bot-paused")
    })
}

#[uniffi::export]
pub fn disable_peer_connected_bot(handle: u64, peer_id: i64) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: Bool = rpc(
            state,
            AccountDisablePeerConnectedBotRequest {
                peer: Box::new(peer),
            },
        )?;
        bool_or_fail(result, "disable-peer-connected-bot")
    })
}

#[uniffi::export]
pub fn get_paid_messages_revenue(
    handle: u64,
    user_peer_id: i64,
    parent_peer_id: Option<i64>,
) -> Result<i64, MtprotoError> {
    with_state(handle, |state| {
        let user = input_user(state, user_peer_id)?;
        let parent_peer = match parent_peer_id {
            Some(peer_id) if peer_id != 0 => Some(Box::new(input_peer(state, peer_id)?)),
            Some(_) => {
                return Err(MtprotoError::Message(
                    "FAILED paid-messages-revenue: parent_peer must not be 0".into(),
                ));
            }
            None => None,
        };
        let result: AccountPaidMessagesRevenue = rpc(
            state,
            AccountGetPaidMessagesRevenueRequest {
                flags: if parent_peer.is_some() {
                    AccountGetPaidMessagesRevenueRequest::PARENT_PEER_FLAG
                } else {
                    0
                },
                parent_peer,
                user_id: Box::new(user),
            },
        )?;
        match result {
            AccountPaidMessagesRevenue::AccountPaidMessagesRevenue(revenue) => {
                Ok(revenue.stars_amount)
            }
            _ => Err(MtprotoError::Message("FAILED unknown-constructor: paid messages revenue".into())),
        }
    })
}

#[uniffi::export]
pub fn toggle_no_paid_messages_exception(
    handle: u64,
    user_peer_id: i64,
    require_payment: bool,
    refund_charged: bool,
    parent_peer_id: Option<i64>,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let user = input_user(state, user_peer_id)?;
        let parent_peer = match parent_peer_id {
            Some(peer_id) if peer_id != 0 => Some(Box::new(input_peer(state, peer_id)?)),
            Some(_) => {
                return Err(MtprotoError::Message(
                    "FAILED paid-messages-exception: parent_peer must not be 0".into(),
                ));
            }
            None => None,
        };
        let mut flags = 0;
        if refund_charged {
            flags |= AccountToggleNoPaidMessagesExceptionRequest::REFUND_CHARGED_FLAG;
        }
        if require_payment {
            flags |= AccountToggleNoPaidMessagesExceptionRequest::REQUIRE_PAYMENT_FLAG;
        }
        if parent_peer.is_some() {
            flags |= AccountToggleNoPaidMessagesExceptionRequest::PARENT_PEER_FLAG;
        }
        let result: Bool = rpc(
            state,
            AccountToggleNoPaidMessagesExceptionRequest {
                flags,
                refund_charged: opt_true(refund_charged),
                require_payment: opt_true(require_payment),
                parent_peer,
                user_id: Box::new(user),
            },
        )?;
        bool_or_fail(result, "paid-messages-exception")
    })
}

#[uniffi::export]
pub fn toggle_suggested_post_approval(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    reject: bool,
    schedule_date: Option<i32>,
    reject_comment: Option<String>,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let mut flags = 0;
        if reject {
            flags |= MessagesToggleSuggestedPostApprovalRequest::REJECT_FLAG;
        }
        if schedule_date.is_some() {
            flags |= MessagesToggleSuggestedPostApprovalRequest::SCHEDULE_DATE_FLAG;
        }
        if reject_comment.is_some() {
            flags |= MessagesToggleSuggestedPostApprovalRequest::REJECT_COMMENT_FLAG;
        }
        let _: Updates = rpc(
            state,
            MessagesToggleSuggestedPostApprovalRequest {
                flags,
                reject: opt_true(reject),
                peer: Box::new(peer),
                msg_id,
                schedule_date,
                reject_comment,
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn send_paid_reaction(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    count: i32,
    anonymous: bool,
    privacy_peer_id: Option<i64>,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        if count <= 0 {
            return Err(MtprotoError::Message(format!(
                "FAILED paid-reaction-amount: count {count} must be a positive number of Stars"
            )));
        }
        let peer = input_peer(state, peer_id)?;
        let random_id = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|elapsed| elapsed.as_nanos() as i64)
            .unwrap_or(1);
        if anonymous && privacy_peer_id.is_some() {
            return Err(MtprotoError::Message(
                "FAILED paid-reaction-privacy: anonymous and privacy peer are mutually exclusive".into(),
            ));
        }
        let private = match privacy_peer_id {
            Some(privacy_peer_id) => Some(Box::new(
                PaidReactionPrivacy::PaidReactionPrivacyPeer(
                    PaidReactionPrivacyPeerConstructor {
                        peer: Box::new(input_peer(state, privacy_peer_id)?),
                    },
                ),
            )),
            None => anonymous.then(|| {
                Box::new(PaidReactionPrivacy::PaidReactionPrivacyAnonymous(
                    PaidReactionPrivacyAnonymousConstructor {},
                ))
            }),
        };
        let _: Updates = rpc(
            state,
            MessagesSendPaidReactionRequest {
                flags: if private.is_some() {
                    MessagesSendPaidReactionRequest::PRIVATE_FLAG
                } else {
                    0
                },
                peer: Box::new(peer),
                msg_id,
                count,
                random_id,
                private,
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn toggle_paid_reaction_privacy(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    anonymous: bool,
    privacy_peer_id: Option<i64>,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        if anonymous && privacy_peer_id.is_some() {
            return Err(MtprotoError::Message(
                "FAILED paid-reaction-privacy: anonymous and privacy peer are mutually exclusive".into(),
            ));
        }
        let peer = input_peer(state, peer_id)?;
        let private = if let Some(privacy_peer_id) = privacy_peer_id {
            PaidReactionPrivacy::PaidReactionPrivacyPeer(PaidReactionPrivacyPeerConstructor {
                peer: Box::new(input_peer(state, privacy_peer_id)?),
            })
        } else if anonymous {
            PaidReactionPrivacy::PaidReactionPrivacyAnonymous(
                PaidReactionPrivacyAnonymousConstructor {},
            )
        } else {
            PaidReactionPrivacy::PaidReactionPrivacyDefault(
                PaidReactionPrivacyDefaultConstructor {},
            )
        };
        let result: Bool = rpc(
            state,
            MessagesTogglePaidReactionPrivacyRequest {
                peer: Box::new(peer),
                msg_id,
                private: Box::new(private),
            },
        )?;
        bool_or_fail(result, "paid-reaction-privacy")
    })
}

fn web_view_dto(result: WebViewResult) -> Result<WebViewDto, MtprotoError> {
    match result {
        WebViewResult::WebViewResultUrl(result) => {
            if result.url.trim().is_empty() {
                return Err(MtprotoError::Message(
                    "FAILED webview-url: server returned an empty WebView URL".into(),
                ));
            }
            Ok(WebViewDto {
                url: result.url,
                query_id: result.query_id,
                fullsize: result.fullsize.is_some(),
            })
        }
        _ => Err(MtprotoError::Message("FAILED unknown-constructor: web view result".into())),
    }
}

/// `mode`: `webview`, `main`, `simple`, or `app` (mini app by short name).
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn request_bot_web_view(
    handle: u64,
    peer_id: i64,
    bot_peer_id: i64,
    mode: String,
    url: String,
    start_param: String,
    app_short_name: String,
    platform: String,
) -> Result<WebViewDto, MtprotoError> {
    with_state(handle, |state| {
        let bot = input_user(state, bot_peer_id)?;
        let start_param = (!start_param.is_empty()).then_some(start_param);
        let result: WebViewResult = match mode.as_str() {
            "main" => {
                let peer = input_peer(state, peer_id)?;
                let mut flags = 0;
                if start_param.is_some() {
                    flags |= MessagesRequestMainWebViewRequest::START_PARAM_FLAG;
                }
                rpc(
                    state,
                    MessagesRequestMainWebViewRequest {
                        flags,
                        compact: None,
                        fullscreen: None,
                        peer: Box::new(peer),
                        bot: Box::new(bot),
                        start_param,
                        theme_params: None,
                        platform,
                    },
                )?
            }
            "simple" => {
                let url = (!url.is_empty()).then_some(url);
                let mut flags = 0;
                if url.is_some() {
                    flags |= MessagesRequestSimpleWebViewRequest::URL_FLAG;
                }
                if start_param.is_some() {
                    flags |= MessagesRequestSimpleWebViewRequest::START_PARAM_FLAG;
                }
                rpc(
                    state,
                    MessagesRequestSimpleWebViewRequest {
                        flags,
                        from_switch_webview: None,
                        from_side_menu: None,
                        compact: None,
                        fullscreen: None,
                        bot: Box::new(bot),
                        url,
                        start_param,
                        theme_params: None,
                        platform,
                    },
                )?
            }
            "app" => {
                let peer = input_peer(state, peer_id)?;
                let mut flags = 0;
                if start_param.is_some() {
                    flags |= MessagesRequestAppWebViewRequest::START_PARAM_FLAG;
                }
                rpc(
                    state,
                    MessagesRequestAppWebViewRequest {
                        flags,
                        write_allowed: None,
                        compact: None,
                        fullscreen: None,
                        peer: Box::new(peer),
                        app: Box::new(InputBotApp::InputBotAppShortName(
                            InputBotAppShortNameConstructor {
                                bot_id: Box::new(bot),
                                short_name: app_short_name,
                            },
                        )),
                        start_param,
                        theme_params: None,
                        platform,
                    },
                )?
            }
            "webview" => {
                let peer = input_peer(state, peer_id)?;
                let url = (!url.is_empty()).then_some(url);
                let mut flags = 0;
                if url.is_some() {
                    flags |= MessagesRequestWebViewRequest::URL_FLAG;
                }
                if start_param.is_some() {
                    flags |= MessagesRequestWebViewRequest::START_PARAM_FLAG;
                }
                rpc(
                    state,
                    MessagesRequestWebViewRequest {
                        flags,
                        from_bot_menu: None,
                        silent: None,
                        compact: None,
                        fullscreen: None,
                        peer: Box::new(peer),
                        bot: Box::new(bot),
                        url,
                        start_param,
                        theme_params: None,
                        platform,
                        reply_to: None,
                        send_as: None,
                    },
                )?
            }
            other => {
                return Err(MtprotoError::Message(format!(
                    "FAILED unknown-webview-mode: '{other}', expected webview, main, simple or app"
                )));
            }
        };
        web_view_dto(result)
    })
}

#[uniffi::export]
pub fn send_web_view_data(
    handle: u64,
    bot_peer_id: i64,
    button_text: String,
    data: String,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let bot = input_user(state, bot_peer_id)?;
        let random_id = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|elapsed| elapsed.as_nanos() as i64)
            .unwrap_or(1);
        let _: Updates = rpc(
            state,
            MessagesSendWebViewDataRequest {
                bot: Box::new(bot),
                random_id,
                button_text,
                data,
            },
        )?;
        Ok(())
    })
}

#[uniffi::export]
pub fn get_bot_app(
    handle: u64,
    bot_peer_id: i64,
    short_name: String,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let bot = input_user(state, bot_peer_id)?;
        let result: MessagesBotApp = rpc(
            state,
            MessagesGetBotAppRequest {
                app: Box::new(InputBotApp::InputBotAppShortName(
                    InputBotAppShortNameConstructor {
                        bot_id: Box::new(bot),
                        short_name,
                    },
                )),
                hash: 0,
            },
        )?;
        let MessagesBotApp::MessagesBotApp(app) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: bot app".into()));
        };
        match &*app.app {
            BotApp::BotApp(app) => Ok(CommerceRowDto {
                id: app.id.to_string(),
                title: app.title.clone(),
                subtitle: app.description.clone(),
                amount: 0,
                extra: format!("short_name={}", app.short_name),
            }),
            _ => Err(MtprotoError::Message("FAILED unknown-constructor: bot app".into())),
        }
    })
}

#[uniffi::export]
pub fn get_bot_menu_button(
    handle: u64,
    bot_peer_id: i64,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let bot = input_user(state, bot_peer_id)?;
        let result: BotMenuButton = rpc(
            state,
            BotsGetBotMenuButtonRequest {
                user_id: Box::new(bot),
            },
        )?;
        Ok(match result {
            BotMenuButton::BotMenuButton(button) => CommerceRowDto {
                id: "webapp".into(),
                title: button.text,
                subtitle: button.url,
                amount: 0,
                extra: String::new(),
            },
            BotMenuButton::BotMenuButtonCommands(_) => CommerceRowDto {
                id: "commands".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: 0,
                extra: String::new(),
            },
            BotMenuButton::BotMenuButtonDefault(_) => CommerceRowDto {
                id: "default".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: 0,
                extra: String::new(),
            },
            _ => return Err(unknown("BotMenuButton")),
        })
    })
}

#[uniffi::export]
pub fn get_game_high_scores(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    user_peer_id: i64,
) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let user = input_user(state, user_peer_id)?;
        let result: MessagesHighScores = rpc(
            state,
            MessagesGetGameHighScoresRequest {
                peer: Box::new(peer),
                id: msg_id,
                user_id: Box::new(user),
            },
        )?;
        let MessagesHighScores::MessagesHighScores(scores) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: high scores".into()));
        };
        Ok(vector_boxed_items(&scores.scores)
            .map(|score| match score {
                HighScore::HighScore(score) => Ok(CommerceRowDto {
                    id: score.user_id.to_string(),
                    title: String::new(),
                    subtitle: String::new(),
                    amount: score.score as i64,
                    extra: format!("pos={}", score.pos),
                }),
                _ => Err(unknown("HighScore")),
            })
            .collect::<Result<Vec<_>, _>>()?)
    })
}

/// Game button press: `messages.getBotCallbackAnswer` with the game flag.
#[uniffi::export]
pub fn get_game_callback_url(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let result: MessagesBotCallbackAnswer = rpc(
            state,
            MessagesGetBotCallbackAnswerRequest {
                flags: MessagesGetBotCallbackAnswerRequest::GAME_FLAG,
                game: opt_true(true),
                peer: Box::new(peer),
                msg_id,
                data: None,
                password: None,
            },
        )?;
        let MessagesBotCallbackAnswer::MessagesBotCallbackAnswer(answer) = result else {
            return Err(MtprotoError::Message("FAILED unknown-constructor: callback answer".into()));
        };
        if answer.url.as_deref().unwrap_or_default().is_empty()
            && answer.message.as_deref().unwrap_or_default().is_empty()
        {
            return Err(MtprotoError::Message(
                "FAILED game-url: server returned an empty game URL and no message".into(),
            ));
        }
        Ok(CommerceRowDto {
            id: String::new(),
            title: answer.message.unwrap_or_default(),
            subtitle: answer.url.unwrap_or_default(),
            amount: answer.cache_time as i64,
            extra: format!("alert={}", answer.alert.is_some()),
        })
    })
}

fn url_auth_row(result: UrlAuthResult) -> Result<CommerceRowDto, MtprotoError> {
    Ok(match result {
        UrlAuthResult::UrlAuthResultRequest(request) => CommerceRowDto {
            id: "request".into(),
            title: request.domain,
            subtitle: String::new(),
            amount: 0,
            extra: format!(
                "write_access={} phone={} wallet={}",
                request.request_write_access.is_some(),
                request.request_phone_number.is_some(),
                request.request_wallet.is_some()
            ),
        },
        UrlAuthResult::UrlAuthResultAccepted(accepted) => {
            let url = accepted.url.unwrap_or_default();
            if url.is_empty() {
                return Err(MtprotoError::Message(
                    "FAILED login-url: server accepted the login but returned an empty URL".into(),
                ));
            }
            CommerceRowDto {
                id: "accepted".into(),
                title: String::new(),
                subtitle: url,
                amount: 0,
                extra: String::new(),
            }
        }
        UrlAuthResult::UrlAuthResultDefault(_) => CommerceRowDto {
            id: "default".into(),
            title: String::new(),
            subtitle: String::new(),
            amount: 0,
            extra: String::new(),
        },
        _ => return Err(unknown("UrlAuthResult")),
    })
}

#[uniffi::export]
pub fn request_url_auth(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    button_id: i32,
    url: String,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let mut flags = 0;
        let peer = if peer_id != 0 {
            flags |= MessagesRequestUrlAuthRequest::PEER_FLAG;
            Some(Box::new(input_peer(state, peer_id)?))
        } else {
            None
        };
        let msg_id = (msg_id != 0).then(|| {
            flags |= MessagesRequestUrlAuthRequest::MSG_ID_FLAG;
            msg_id
        });
        let button_id = (button_id >= 0).then(|| {
            flags |= MessagesRequestUrlAuthRequest::BUTTON_ID_FLAG;
            button_id
        });
        let url = (!url.is_empty()).then(|| {
            flags |= MessagesRequestUrlAuthRequest::URL_FLAG;
            url
        });
        let result: UrlAuthResult = rpc(
            state,
            MessagesRequestUrlAuthRequest {
                flags,
                peer,
                msg_id,
                button_id,
                url,
                in_app_origin: None,
            },
        )?;
        url_auth_row(result)
    })
}

#[uniffi::export]
pub fn accept_url_auth(
    handle: u64,
    peer_id: i64,
    msg_id: i32,
    button_id: i32,
    url: String,
    write_allowed: bool,
    share_phone_number: bool,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let mut flags = 0;
        if write_allowed {
            flags |= MessagesAcceptUrlAuthRequest::WRITE_ALLOWED_FLAG;
        }
        if share_phone_number {
            flags |= MessagesAcceptUrlAuthRequest::SHARE_PHONE_NUMBER_FLAG;
        }
        let peer = if peer_id != 0 {
            flags |= MessagesAcceptUrlAuthRequest::PEER_FLAG;
            Some(Box::new(input_peer(state, peer_id)?))
        } else {
            None
        };
        let msg_id = (msg_id != 0).then(|| {
            flags |= MessagesAcceptUrlAuthRequest::MSG_ID_FLAG;
            msg_id
        });
        let button_id = (button_id >= 0).then(|| {
            flags |= MessagesAcceptUrlAuthRequest::BUTTON_ID_FLAG;
            button_id
        });
        let url = (!url.is_empty()).then(|| {
            flags |= MessagesAcceptUrlAuthRequest::URL_FLAG;
            url
        });
        let result: UrlAuthResult = rpc(
            state,
            MessagesAcceptUrlAuthRequest {
                flags,
                write_allowed: opt_true(write_allowed),
                share_phone_number: opt_true(share_phone_number),
                peer,
                msg_id,
                button_id,
                url,
                match_code: None,
                tonconnect_session: None,
            },
        )?;
        url_auth_row(result)
    })
}

#[uniffi::export]
pub fn decline_url_auth(handle: u64, url: String) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let result: Bool = rpc(state, MessagesDeclineUrlAuthRequest { url })?;
        bool_or_fail(result, "decline-url-auth")
    })
}

fn star_gift_invoice(
    state: &ClientState,
    peer_id: i64,
    gift_id: i64,
    message: String,
    hide_name: bool,
    include_upgrade: bool,
) -> Result<InputInvoice, MtprotoError> {
    let peer = input_peer(state, peer_id)?;
    let mut flags = 0;
    if hide_name {
        flags |= InputInvoiceStarGiftConstructor::HIDE_NAME_FLAG;
    }
    if include_upgrade {
        flags |= InputInvoiceStarGiftConstructor::INCLUDE_UPGRADE_FLAG;
    }
    let text = (!message.is_empty()).then(|| {
        flags |= InputInvoiceStarGiftConstructor::MESSAGE_FLAG;
        Box::new(TextWithEntities::TextWithEntities(
            TextWithEntitiesConstructor {
                text: message,
                entities: plain_vector(Vec::new()),
            },
        ))
    });
    Ok(InputInvoice::InputInvoiceStarGift(
        InputInvoiceStarGiftConstructor {
            flags,
            hide_name: opt_true(hide_name),
            include_upgrade: opt_true(include_upgrade),
            peer: Box::new(peer),
            gift_id,
            message: text,
        },
    ))
}

/// Price form for a gift, shown for confirmation before paying.
#[uniffi::export]
pub fn get_star_gift_payment_form(
    handle: u64,
    peer_id: i64,
    gift_id: i64,
    message: String,
    hide_name: bool,
    include_upgrade: bool,
) -> Result<PaymentFormDto, MtprotoError> {
    with_state(handle, |state| {
        let invoice = star_gift_invoice(state, peer_id, gift_id, message, hide_name, include_upgrade)?;
        let form: PaymentsPaymentForm = rpc(
            state,
            PaymentsGetPaymentFormRequest {
                flags: 0,
                invoice: Box::new(invoice),
                theme_params: None,
            },
        )?;
        payment_form_dto(form)
    })
}

#[uniffi::export]
pub fn send_star_gift_form(
    handle: u64,
    form_id: i64,
    peer_id: i64,
    gift_id: i64,
    message: String,
    hide_name: bool,
    include_upgrade: bool,
) -> Result<PaymentResultDto, MtprotoError> {
    with_state(handle, |state| {
        let invoice = star_gift_invoice(state, peer_id, gift_id, message, hide_name, include_upgrade)?;
        let result: PaymentsPaymentResult = rpc(
            state,
            PaymentsSendStarsFormRequest {
                form_id,
                invoice: Box::new(invoice),
            },
        )?;
        payment_result_dto(result)
    })
}

#[uniffi::export]
pub fn update_star_gift_collection_gifts(
    handle: u64,
    peer_id: i64,
    collection_id: i32,
    add: bool,
    msg_id: i32,
    saved_id: i64,
    slug: String,
) -> Result<CommerceRowDto, MtprotoError> {
    with_state(handle, |state| {
        let peer = input_peer(state, peer_id)?;
        let gift = saved_gift_input(state, peer_id, msg_id, saved_id, slug, false)?;
        let (flags, delete_stargift, add_stargift) = if add {
            (
                PaymentsUpdateStarGiftCollectionRequest::ADD_STARGIFT_FLAG,
                None,
                Some(boxed_vector(vec![gift])),
            )
        } else {
            (
                PaymentsUpdateStarGiftCollectionRequest::DELETE_STARGIFT_FLAG,
                Some(boxed_vector(vec![gift])),
                None,
            )
        };
        let result: StarGiftCollection = rpc(
            state,
            PaymentsUpdateStarGiftCollectionRequest {
                flags,
                peer: Box::new(peer),
                collection_id,
                title: None,
                delete_stargift,
                add_stargift,
                order: None,
            },
        )?;
        match result {
            StarGiftCollection::StarGiftCollection(collection) => Ok(CommerceRowDto {
                id: collection.collection_id.to_string(),
                title: collection.title,
                subtitle: String::new(),
                amount: collection.gifts_count as i64,
                extra: format!("hash={}", collection.hash),
            }),
            _ => Err(unknown("StarGiftCollection")),
        }
    })
}

/// Create a quick reply shortcut with its first message
/// (`messages.sendMessage` with `quick_reply_shortcut` to self).
#[uniffi::export]
pub fn create_quick_reply(
    handle: u64,
    shortcut: String,
    message: String,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        if shortcut.trim().is_empty() || message.trim().is_empty() {
            return Err(MtprotoError::Message(
                "FAILED create-quick-reply: shortcut and message must not be empty".into(),
            ));
        }
        let random_id = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|elapsed| elapsed.as_nanos() as i64)
            .unwrap_or(1);
        let _: Updates = rpc(
            state,
            MessagesSendMessageRequest {
                flags: MessagesSendMessageRequest::QUICK_REPLY_SHORTCUT_FLAG,
                no_webpage: None,
                silent: None,
                background: None,
                clear_draft: None,
                noforwards: None,
                update_stickersets_order: None,
                invert_media: None,
                allow_paid_floodskip: None,
                peer: Box::new(InputPeer::InputPeerSelf(InputPeerSelfConstructor {})),
                reply_to: None,
                message,
                random_id,
                reply_markup: None,
                entities: None,
                schedule_date: None,
                schedule_repeat_period: None,
                send_as: None,
                quick_reply_shortcut: Some(Box::new(
                    InputQuickReplyShortcut::InputQuickReplyShortcut(
                        InputQuickReplyShortcutConstructor { shortcut },
                    ),
                )),
                effect: None,
                allow_paid_stars: None,
                suggested_post: None,
                rich_message: None,
            },
        )?;
        Ok(())
    })
}

/// Paid-messages price (`channels.updatePaidMessagesPrice`); the peer must
/// be the account's channel/monoforum known to the peer cache.
#[uniffi::export]
pub fn update_paid_messages_price(
    handle: u64,
    peer_id: i64,
    stars: i64,
    broadcast_messages_allowed: bool,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        if stars < 0 {
            return Err(MtprotoError::Message(
                "FAILED paid-messages-price: stars must not be negative".into(),
            ));
        }
        let cached = require_usable_peer(&state.peers, peer_id)?;
        if cached.kind != PeerKind::Channel {
            return Err(MtprotoError::Message(format!(
                "FAILED paid-messages-price: peer {peer_id} is not a channel"
            )));
        }
        let _: Updates = rpc(
            state,
            ChannelsUpdatePaidMessagesPriceRequest {
                flags: if broadcast_messages_allowed {
                    ChannelsUpdatePaidMessagesPriceRequest::BROADCAST_MESSAGES_ALLOWED_FLAG
                } else {
                    0
                },
                broadcast_messages_allowed: opt_true(broadcast_messages_allowed),
                channel: Box::new(InputChannel::InputChannel(InputChannelConstructor {
                    channel_id: cached.id,
                    access_hash: cached.access_hash,
                })),
                send_paid_messages_stars: stars,
            },
        )?;
        Ok(())
    })
}

/// Upload one photo/video through the real upload pipeline
/// (`save_items` staging + `send_uploaded_metadata`) and send it as paid
/// media (`inputMediaPaidMedia` wrapping the uploaded media).
#[uniffi::export]
pub fn send_paid_media_upload(
    handle: u64,
    peer_id: i64,
    stars_amount: i64,
    item: crate::UploadItemDto,
    payload: String,
) -> Result<(), MtprotoError> {
    if stars_amount <= 0 {
        return Err(MtprotoError::Message(format!(
            "FAILED paid-media-amount: stars_amount {stars_amount} must be positive"
        )));
    }
    if item.width <= 0 || item.height <= 0 {
        return Err(MtprotoError::Message(format!(
            "FAILED paid-media-dimensions: width {} and height {} must be positive",
            item.width, item.height
        )));
    }
    if item.kind == "video" && item.duration <= 0 {
        return Err(MtprotoError::Message(format!(
            "FAILED paid-media-duration: duration {} must be positive",
            item.duration
        )));
    }
    if item.kind != "photo" && item.kind != "video" {
        return Err(MtprotoError::Message(format!(
            "FAILED paid-media-kind: kind must be photo or video, got {}",
            item.kind
        )));
    }
    let client = mono_proto_client::registry::get_client(handle)?;
    let api_id = client.data.lock().api_id;
    let staging = mono_proto_client::dispatch::save_items(
        &client,
        api_id,
        std::slice::from_ref(&item),
    )?;
    if staging.len() != 1 {
        return Err(MtprotoError::Message(format!(
            "FAILED paid-media-upload: upload staging returned {} items, expected 1",
            staging.len()
        )));
    }
    mono_proto_client::dispatch::send_uploaded_metadata(handle, peer_id, &staging, |state, staging| {
        let peer = input_peer(state, peer_id)?;
        let file = mono_proto_messages::upload_rpc::staged_input_file(&item, &staging[0]);
        let inner = if item.kind == "photo" {
            InputMedia::InputMediaUploadedPhoto(InputMediaUploadedPhotoConstructor {
                flags: 0,
                spoiler: None,
                live_photo: None,
                file: Box::new(file),
                stickers: None,
                ttl_seconds: None,
                video: None,
            })
        } else {
            let file_name = if item.file_name.trim().is_empty() {
                std::path::Path::new(&item.path)
                    .file_name()
                    .and_then(|name| name.to_str())
                    .unwrap_or("video.mp4")
                    .to_string()
            } else {
                item.file_name.clone()
            };
            let mime_type = if item.mime_type.trim().is_empty() {
                "video/mp4".to_string()
            } else {
                item.mime_type.clone()
            };
            InputMedia::InputMediaUploadedDocument(InputMediaUploadedDocumentConstructor {
                flags: 0,
                nosound_video: None,
                force_file: None,
                spoiler: None,
                file: Box::new(file),
                thumb: None,
                mime_type,
                attributes: boxed_vector(vec![
                    DocumentAttribute::DocumentAttributeFilename(
                        DocumentAttributeFilenameConstructor { file_name },
                    ),
                    DocumentAttribute::DocumentAttributeVideo(
                        DocumentAttributeVideoConstructor {
                            flags: DocumentAttributeVideoConstructor::SUPPORTS_STREAMING_FLAG,
                            round_message: None,
                            supports_streaming: opt_true(true),
                            nosound: None,
                            duration: f64::from(item.duration),
                            w: item.width,
                            h: item.height,
                            preload_prefix_size: None,
                            video_start_ts: None,
                            video_codec: None,
                        },
                    ),
                ]),
                stickers: None,
                ttl_seconds: None,
                video_cover: None,
                video_timestamp: None,
            })
        };
        let payload = (!payload.is_empty()).then_some(payload.clone());
        let media = InputMedia::InputMediaPaidMedia(InputMediaPaidMediaConstructor {
            flags: if payload.is_some() {
                InputMediaPaidMediaConstructor::PAYLOAD_FLAG
            } else {
                0
            },
            stars_amount,
            extended_media: boxed_vector(vec![inner]),
            payload,
        });
        let random_id = if item.random_id != 0 {
            item.random_id
        } else {
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|elapsed| elapsed.as_nanos() as i64)
                .unwrap_or(1)
        };
        let _: Updates = rpc(
            state,
            MessagesSendMediaRequest {
                flags: 0,
                silent: None,
                background: None,
                clear_draft: None,
                noforwards: None,
                update_stickersets_order: None,
                invert_media: None,
                allow_paid_floodskip: None,
                peer: Box::new(peer),
                reply_to: None,
                media: Box::new(media),
                message: item.caption.clone(),
                random_id,
                reply_markup: None,
                entities: None,
                schedule_date: None,
                schedule_repeat_period: None,
                send_as: None,
                quick_reply_shortcut: None,
                effect: None,
                allow_paid_stars: None,
                suggested_post: None,
            },
        )?;
        Ok(())
    })
}

/// Card checkout with a saved card (`payments.sendPaymentForm` +
/// `inputPaymentCredentialsSaved`). When the account has a Two-Step
/// Verification password, [password] is turned into an SRP proof and
/// exchanged for a temporary password (`account.getTmpPassword`); the
/// password and proof are never persisted or logged. An empty [password]
/// sends an empty temporary password, which the server accepts only when
/// no password is set. New-card entry needs payment-provider tokenization
/// and stays outside this layer.
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_payment_form(
    handle: u64,
    form_id: i64,
    peer_id: i64,
    msg_id: i32,
    slug: String,
    requested_info_id: Option<String>,
    shipping_option_id: Option<String>,
    saved_credentials_id: String,
    password: String,
    tip_amount: i64,
) -> Result<PaymentResultDto, MtprotoError> {
    if saved_credentials_id.trim().is_empty() {
        return Err(MtprotoError::Message(
            "FAILED card-checkout: no saved card selected".into(),
        ));
    }
    if tip_amount < 0 {
        return Err(MtprotoError::Message(format!(
            "FAILED card-checkout: tip {tip_amount} is negative"
        )));
    }
    with_state(handle, |state| {
        let invoice = invoice_input(state, peer_id, msg_id, slug)?;
        let tmp_password: Vec<u8> = if password.is_empty() {
            Vec::new()
        } else {
            let response: AccountPassword = rpc(state, AccountGetPasswordRequest {})?;
            let AccountPassword::AccountPassword(account) = response;
            let Some(algo) = account.current_algo else {
                return Err(MtprotoError::Message(
                    "FAILED card-checkout: a password was entered but the account has no Two-Step Verification password".into(),
                ));
            };
            let PasswordKdfAlgo::PasswordKdfAlgoSha256sha256pbkdf2hmacsha512iter100000Sha256ModPow(
                algo,
            ) = *algo
            else {
                return Err(MtprotoError::Message(
                    "FAILED card-checkout: unsupported password KDF (client outdated?)".into(),
                ));
            };
            let srp_b = account.srp_b.ok_or_else(|| {
                MtprotoError::Message("FAILED card-checkout: missing srp_B".into())
            })?;
            let srp_id = account.srp_id.ok_or_else(|| {
                MtprotoError::Message("FAILED card-checkout: missing srp_id".into())
            })?;
            let proof = mono_proto_runtime::srp::input_check_password(
                &password, &algo, &srp_b, srp_id,
            )
            .map_err(MtprotoError::Message)?;
            let tmp: AccountTmpPassword = rpc(
                state,
                AccountGetTmpPasswordRequest {
                    password: Box::new(proof),
                    period: 3600,
                },
            )?;
            match tmp {
                AccountTmpPassword::AccountTmpPassword(tmp) => tmp.tmp_password,
                _ => return Err(unknown("account.TmpPassword")),
            }
        };
        let mut flags = 0;
        if requested_info_id.is_some() {
            flags |= PaymentsSendPaymentFormRequest::REQUESTED_INFO_ID_FLAG;
        }
        if shipping_option_id.is_some() {
            flags |= PaymentsSendPaymentFormRequest::SHIPPING_OPTION_ID_FLAG;
        }
        if tip_amount > 0 {
            flags |= PaymentsSendPaymentFormRequest::TIP_AMOUNT_FLAG;
        }
        let result: PaymentsPaymentResult = rpc(
            state,
            PaymentsSendPaymentFormRequest {
                flags,
                form_id,
                invoice: Box::new(invoice),
                requested_info_id,
                shipping_option_id,
                credentials: Box::new(InputPaymentCredentials::InputPaymentCredentialsSaved(
                    InputPaymentCredentialsSavedConstructor {
                        id: saved_credentials_id,
                        tmp_password,
                    },
                )),
                tip_amount: (tip_amount > 0).then_some(tip_amount),
            },
        )?;
        payment_result_dto(result)
    })
}

/// Current Telegram Business settings from `users.getFullUser` (self), one
/// row per section so the UI can show what is set before editing. Unset
/// sections come back with amount -1 / empty fields.
#[uniffi::export]
pub fn get_business_settings(handle: u64) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let full = self_user_full(state)?;
        let mut rows = Vec::new();
        let greeting = match full.business_greeting_message.as_deref() {
            Some(BusinessGreetingMessage::BusinessGreetingMessage(message)) => CommerceRowDto {
                id: "greeting".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: message.shortcut_id as i64,
                extra: format!("days={}", message.no_activity_days),
            },
            Some(_) => return Err(unknown("BusinessGreetingMessage")),
            None => CommerceRowDto {
                id: "greeting".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: -1,
                extra: String::new(),
            },
        };
        rows.push(greeting);
        let away = match full.business_away_message.as_deref() {
            Some(BusinessAwayMessage::BusinessAwayMessage(message)) => {
                let schedule = match &*message.schedule {
                    BusinessAwayMessageSchedule::BusinessAwayMessageScheduleAlways(_) => {
                        "always".to_string()
                    }
                    BusinessAwayMessageSchedule::BusinessAwayMessageScheduleOutsideWorkHours(
                        _,
                    ) => "outside_work_hours".to_string(),
                    BusinessAwayMessageSchedule::BusinessAwayMessageScheduleCustom(custom) => {
                        format!("custom:{}:{}", custom.start_date, custom.end_date)
                    }
                    _ => return Err(unknown("BusinessAwayMessageSchedule")),
                };
                CommerceRowDto {
                    id: "away".into(),
                    title: String::new(),
                    subtitle: String::new(),
                    amount: message.shortcut_id as i64,
                    extra: format!(
                        "schedule={} offline_only={}",
                        schedule,
                        message.offline_only.is_some()
                    ),
                }
            }
            Some(_) => return Err(unknown("BusinessAwayMessage")),
            None => CommerceRowDto {
                id: "away".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: -1,
                extra: String::new(),
            },
        };
        rows.push(away);
        let work_hours = match full.business_work_hours.as_deref() {
            Some(BusinessWorkHours::BusinessWorkHours(hours)) => {
                let open = vector_boxed_items(&hours.weekly_open)
                    .map(|range| match range {
                        BusinessWeeklyOpen::BusinessWeeklyOpen(range) => {
                            Ok(format!("{}-{}", range.start_minute, range.end_minute))
                        }
                        _ => Err(unknown("BusinessWeeklyOpen")),
                    })
                    .collect::<Result<Vec<_>, _>>()?
                    .join(",");
                CommerceRowDto {
                    id: "work_hours".into(),
                    title: hours.timezone_id.clone(),
                    subtitle: String::new(),
                    amount: 0,
                    extra: format!("open={} open_now={}", open, hours.open_now.is_some()),
                }
            }
            Some(_) => return Err(unknown("BusinessWorkHours")),
            None => CommerceRowDto {
                id: "work_hours".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: -1,
                extra: String::new(),
            },
        };
        rows.push(work_hours);
        let location = match full.business_location.as_deref() {
            Some(BusinessLocation::BusinessLocation(location)) => {
                let (lat, long) = match location.geo_point.as_deref() {
                    Some(GeoPoint::GeoPoint(point)) => (point.lat, point.long),
                    Some(GeoPoint::GeoPointEmpty(_)) | None => (0.0, 0.0),
                    Some(_) => return Err(unknown("GeoPoint")),
                };
                CommerceRowDto {
                    id: "location".into(),
                    title: location.address.clone(),
                    subtitle: String::new(),
                    amount: 0,
                    extra: format!("lat={lat} long={long}"),
                }
            }
            Some(_) => return Err(unknown("BusinessLocation")),
            None => CommerceRowDto {
                id: "location".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: -1,
                extra: String::new(),
            },
        };
        rows.push(location);
        let intro = match full.business_intro.as_deref() {
            Some(BusinessIntro::BusinessIntro(intro)) => CommerceRowDto {
                id: "intro".into(),
                title: intro.title.clone(),
                subtitle: intro.description.clone(),
                amount: 0,
                extra: format!("sticker={}", intro.sticker.is_some()),
            },
            Some(_) => return Err(unknown("BusinessIntro")),
            None => CommerceRowDto {
                id: "intro".into(),
                title: String::new(),
                subtitle: String::new(),
                amount: -1,
                extra: String::new(),
            },
        };
        rows.push(intro);
        rows.push(CommerceRowDto {
            id: "paid_messages".into(),
            title: String::new(),
            subtitle: String::new(),
            amount: full.send_paid_messages_stars.unwrap_or(-1),
            extra: String::new(),
        });
        Ok(rows)
    })
}

/// Messages inside one quick reply shortcut
/// (`messages.getQuickReplyMessages`), for picking which message to send
/// or delete instead of typing a message id.
#[uniffi::export]
pub fn get_quick_reply_messages(
    handle: u64,
    shortcut_id: i32,
) -> Result<Vec<CommerceRowDto>, MtprotoError> {
    with_state(handle, |state| {
        let result: MessagesMessages = rpc(
            state,
            MessagesGetQuickReplyMessagesRequest {
                flags: 0,
                shortcut_id,
                id: None,
                hash: 0,
            },
        )?;
        let messages = match &result {
            MessagesMessages::MessagesMessages(messages) => &messages.messages,
            MessagesMessages::MessagesMessagesSlice(messages) => &messages.messages,
            MessagesMessages::MessagesChannelMessages(messages) => &messages.messages,
            MessagesMessages::MessagesMessagesNotModified(_) => {
                return Err(MtprotoError::Message(
                    "FAILED quick-reply-messages-not-modified: hash not tracked".into(),
                ));
            }
            _ => return Err(unknown("messages.Messages")),
        };
        let mut rows = Vec::new();
        for message in vector_boxed_items(messages) {
            match message {
                Message::Message(message) => rows.push(CommerceRowDto {
                    id: message.id.to_string(),
                    title: message.message.clone(),
                    subtitle: String::new(),
                    amount: message.date as i64,
                    extra: format!("media={}", message.media.is_some()),
                }),
                Message::MessageService(message) => rows.push(CommerceRowDto {
                    id: message.id.to_string(),
                    title: String::new(),
                    subtitle: String::new(),
                    amount: message.date as i64,
                    extra: "service=true".into(),
                }),
                Message::MessageEmpty(_) => {}
                _ => return Err(unknown("Message")),
            }
        }
        Ok(rows)
    })
}
