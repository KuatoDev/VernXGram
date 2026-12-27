//! Bot command menu (https://core.telegram.org/api/bots#bot-commands).
//!
//! Commands live in `userFull.bot_info.commands`, returned by
//! `users.getFullUser`. The vendored profile fetch discards `bot_info`, so
//! this lives in the app layer, like `contacts`; the TL types and client
//! access helpers it needs are public.

use mono_proto::latest::api::{
    BotCommand, BotInfo, InputUser, InputUserConstructor, UserFull, UsersGetFullUserRequest,
    UsersUserFull,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{PeerKind, require_usable_peer, vector_boxed_items};

use crate::{BotCommandDto, MtprotoError};

pub fn get_bot_commands(handle: u64, peer_id: i64) -> Result<Vec<BotCommandDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let cached = require_usable_peer(&state.peers, peer_id)?;
        if cached.kind != PeerKind::User {
            return Err(MtprotoError::Message("bot peer is not a user".into()));
        }
        let input_user = InputUser::InputUser(InputUserConstructor {
            user_id: cached.id,
            access_hash: cached.access_hash,
        });
        let response: UsersUserFull = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                UsersGetFullUserRequest {
                    id: Box::new(input_user.clone()),
                },
            )
        })?;
        let UsersUserFull::UsersUserFull(full) = response;
        let UserFull::UserFull(info) = *full.full_user;
        let Some(bot_info) = info.bot_info else {
            return Ok(Vec::new());
        };
        let BotInfo::BotInfo(bot_info) = *bot_info;
        let Some(commands) = bot_info.commands else {
            return Ok(Vec::new());
        };
        Ok(vector_boxed_items(&commands)
            .filter_map(|command| match command {
                BotCommand::BotCommand(command) if !command.command.is_empty() => {
                    Some(BotCommandDto {
                        command: command.command.clone(),
                        description: command.description.clone(),
                    })
                }
                _ => None,
            })
            .collect())
    })
}
