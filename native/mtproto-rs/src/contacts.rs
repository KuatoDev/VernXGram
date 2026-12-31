//! Synced-contact removal.
//!
//! `contacts.resetSaved` alone (https://core.telegram.org/method/contacts.resetSaved)
//! removes only imported contacts without a Telegram account, so every
//! imported contact who is on Telegram stayed in the contact list and the
//! deletion looked like it did nothing. Removing synced contacts therefore
//! takes three server steps: read the contact list
//! (`contacts.getContacts`), delete the phone-bearing contacts from it
//! (`contacts.deleteContacts`, https://core.telegram.org/method/contacts.deleteContacts),
//! then reset the saved non-Telegram imports. A final read-back proves the
//! result instead of reporting success on trust: any imported contact or
//! saved entry still on the server is a named failure, never a silent pass.
//!
//! It lives in the app layer, like `calls`, because the vendored client
//! exposes contact import but no deletion entry point; the TL request types
//! and the client access helpers it needs are public.

use std::collections::HashSet;

use mono_proto::latest::api::{
    Bool, Contact, ContactsContacts, ContactsContactsConstructor, ContactsDeleteContactsRequest,
    ContactsGetContactsRequest, ContactsResetSavedRequest, InputUser, InputUserConstructor,
    Updates, User, Vector, VectorConstructor,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::vector_boxed_items;

use crate::MtprotoError;

/// Contacts are deleted in batches so one request never carries an
/// unbounded address book.
const DELETE_BATCH: usize = 100;

/// One user from the `contacts.getContacts` reply, reduced to the fields
/// that decide whether the contact came from a phone import.
struct Candidate {
    user_id: i64,
    access_hash: i64,
    phone: Option<String>,
    is_self: bool,
    deleted: bool,
    bot: bool,
}

/// The synced contacts among [candidates]: in the account's contact list
/// and carrying a phone number, which is how an imported (or phone-added)
/// contact appears server-side. Contacts added by username have no phone
/// number and are left alone, as are the account itself, deleted accounts,
/// and bots.
fn synced_targets(candidates: &[Candidate], contact_ids: &HashSet<i64>) -> Vec<InputUser> {
    candidates
        .iter()
        .filter(|candidate| {
            contact_ids.contains(&candidate.user_id)
                && !candidate.is_self
                && !candidate.deleted
                && !candidate.bot
                && candidate
                    .phone
                    .as_deref()
                    .is_some_and(|phone| !phone.trim().is_empty())
        })
        .map(|candidate| {
            InputUser::InputUser(InputUserConstructor {
                user_id: candidate.user_id,
                access_hash: candidate.access_hash,
            })
        })
        .collect()
}

fn candidates(body: &ContactsContactsConstructor) -> Vec<Candidate> {
    vector_boxed_items(&body.users)
        .filter_map(|user| match user {
            User::User(user) => Some(Candidate {
                user_id: user.id,
                access_hash: user.access_hash.unwrap_or(0),
                phone: user.phone.clone(),
                is_self: user.self_.is_some(),
                deleted: user.deleted.is_some(),
                bot: user.bot.is_some(),
            }),
            _ => None,
        })
        .collect()
}

fn contact_ids(body: &ContactsContactsConstructor) -> HashSet<i64> {
    vector_boxed_items(&body.contacts)
        .map(|Contact::Contact(contact)| contact.user_id)
        .collect()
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

fn get_contacts(state: &mut ClientState) -> Result<ContactsContactsConstructor, MtprotoError> {
    let response: ContactsContacts = rpc(state, ContactsGetContactsRequest { hash: 0 })?;
    match response {
        ContactsContacts::ContactsContacts(body) => Ok(body),
        ContactsContacts::ContactsContactsNotModified(_) => Err(MtprotoError::Message(
            "FAILED delete synced contacts: server returned no contact list".into(),
        )),
    }
}

pub fn delete_synced_contacts(handle: u64) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;

        // 1. Imported contacts who are on Telegram: remove them from the
        //    account's contact list.
        let body = get_contacts(state)?;
        let targets = synced_targets(&candidates(&body), &contact_ids(&body));
        for batch in targets.chunks(DELETE_BATCH) {
            let _: Updates = rpc(
                state,
                ContactsDeleteContactsRequest {
                    id: Box::new(Vector::Vector(VectorConstructor {
                        field_0: batch.len() as u32,
                        field_1: batch.iter().cloned().map(Box::new).collect(),
                    })),
                },
            )?;
        }

        // 2. Imported contacts without a Telegram account.
        let response: Bool = rpc(state, ContactsResetSavedRequest {})?;
        if !matches!(response, Bool::BoolTrue(_)) {
            return Err(MtprotoError::Message(
                "FAILED delete synced contacts: contacts.resetSaved returned false".into(),
            ));
        }

        // 3. Read back: success only when nothing imported remains.
        let after = get_contacts(state)?;
        let remaining = synced_targets(&candidates(&after), &contact_ids(&after)).len();
        if remaining > 0 || after.saved_count > 0 {
            return Err(MtprotoError::Message(format!(
                "FAILED delete synced contacts: {remaining} imported contacts and {} \
                 saved contacts still on the server",
                after.saved_count
            )));
        }
        Ok(())
    })
}

#[cfg(test)]
#[path = "../tests/unit/contacts_tests.rs"]
mod tests;
