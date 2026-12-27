//! Synced-contact removal (https://core.telegram.org/method/contacts.resetSaved).
//!
//! `contacts.resetSaved` removes the contacts previously imported from a
//! device address book that have no associated Telegram account. It lives in
//! the app layer, like `calls`, because the vendored client exposes contact
//! import but no deletion entry point; the TL request type and the client
//! access helpers it needs are public.

use mono_proto::latest::api::{Bool, ContactsResetSavedRequest};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;

use crate::MtprotoError;

pub fn delete_synced_contacts(handle: u64) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let response: Bool = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                ContactsResetSavedRequest {},
            )
        })?;
        match response {
            Bool::BoolTrue(_) => Ok(()),
            Bool::BoolFalse(_) => Err(MtprotoError::Message(
                "contacts.resetSaved returned false".into(),
            )),
        }
    })
}
