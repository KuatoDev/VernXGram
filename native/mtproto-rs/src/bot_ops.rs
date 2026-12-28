//! Bot surface the vendored client does not expose: per-message send-as
//! (`messages.sendMessage`/`sendMedia` with `send_as`), bot request-peer
//! buttons (`messages.sendBotRequestedPeer`), and the WebApp calls behind
//! the `Telegram.WebApp` bridge (custom methods such as CloudStorage,
//! write access, prolong, emoji status, prepared inline messages).
//!
//! The reply-markup JSON the vendored types produce drops
//! `button_id`/`peer_type`/`max_quantity` from request-peer buttons, so
//! the button spec is recovered here from a fresh server read of the bot
//! message instead of trusting the cached markup.

use mono_proto::latest::api::*;
use mono_proto_client::access::{ensure_ready, with_client_mut, with_interactive_client_mut};
use mono_proto_client::management::{cache_response_peers, enqueue_response};
use mono_proto_client::registry::get_client;
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_messages::messages::mapping::{input_reply_to_thread, outgoing_random_id, send_message_request};
use mono_proto_messages::messages_send_result::{implicit_ack, send_result};
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::message_entities::input_entities_from_json;
use mono_proto_types::peers::{
    PeerKind, input_peer_from_cached, require_usable_peer, vector_boxed_items,
};

use crate::{MtprotoError, OutgoingMessageResult};

fn with_state<T>(
    handle: u64,
    op: impl FnOnce(&mut ClientState) -> Result<T, MtprotoError>,
) -> Result<T, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        op(state)
    })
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

fn input_peer(state: &ClientState, peer_id: i64) -> Result<InputPeer, MtprotoError> {
    Ok(input_peer_from_cached(require_usable_peer(
        &state.peers,
        peer_id,
    )?))
}

fn input_user(state: &ClientState, peer_id: i64) -> Result<InputUser, MtprotoError> {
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

fn bool_value(value: &Bool) -> bool {
    matches!(value, Bool::BoolTrue(_))
}

/// Outbox sends settle from the native receipt journal, so a send-as send
/// stages its receipt exactly like the vendored options route does.
fn send_with_receipt(
    handle: u64,
    random_id: i64,
    mut send: impl FnMut(&mut ClientState) -> Result<OutgoingMessageResult, MtprotoError>,
) -> Result<OutgoingMessageResult, MtprotoError> {
    let client = get_client(handle)?;
    if random_id == 0 {
        return Err(MtprotoError::Message(
            "send options require a persisted random id".into(),
        ));
    }
    let (result, session_id) = with_interactive_client_mut(handle, |state| {
        ensure_ready(state)?;
        let generation = state.journal.account_generation;
        if !state.journal.admission_open() {
            return Err(MtprotoError::Message(
                "outgoing receipt journal requires acknowledgment".into(),
            ));
        }
        let result = mono_proto_runtime::rpc::with_rpc_timeout_secs(15, || {
            call_with_migrate(state, |state| send(state))
        })?;
        let session_id = mono_proto_client::updates::stage_outgoing_results(
            &client,
            generation,
            vec![(random_id, result.clone())],
        )?;
        Ok((result, session_id))
    })?;
    mono_proto_client::persist::persist_journal_sync(&client, session_id)?;
    Ok(result)
}

fn map_send(
    state: &mut ClientState,
    updates: Updates,
    chat_id: i64,
    fallback: &str,
    random_id: i64,
) -> Result<OutgoingMessageResult, MtprotoError> {
    let mapped = send_result(
        updates.clone(),
        chat_id,
        fallback,
        random_id,
        &state.peers,
        &mut state.media,
    );
    if let Ok(ref result) = mapped
        && let Some(ack) = implicit_ack(&updates, result, random_id)
    {
        mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &ack)?;
    }
    mono_proto_runtime::rpc::enqueue_response(state.snapshot.dc_id, &updates)?;
    mapped
}

// ---------------------------------------------------------------- send as

/// `messages.sendMessage` (or `sendMedia` for a webpage preview) with the
/// per-message `send_as` peer chosen from `channels.getSendAs`.
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_text_message_send_as(
    handle: u64,
    chat_id: i64,
    text: String,
    reply_to_msg_id: i32,
    entities_json: Option<String>,
    top_msg_id: i32,
    webpage_url: Option<String>,
    client_random_id: i64,
    options: crate::SendOptions,
    send_as_id: i64,
) -> Result<OutgoingMessageResult, MtprotoError> {
    options.validate(client_random_id)?;
    send_with_receipt(handle, client_random_id, |state| {
        let outgoing_id = outgoing_random_id(client_random_id);
        let cached = require_usable_peer(&state.peers, chat_id)?.clone();
        let send_as = Box::new(input_peer(state, send_as_id)?);
        let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
        let (entities_flag, entities) =
            input_entities_from_json(entities_json.as_deref(), &state.peers)?;
        let peer = Box::new(input_peer_from_cached(&cached));
        let updates: Updates = if let Some(url) = webpage_url
            .as_deref()
            .filter(|_| !options.no_webpage)
            .map(str::trim)
            .filter(|url| !url.is_empty())
        {
            let mut request = MessagesSendMediaRequest {
                flags: reply_flag | entities_flag | MessagesSendMediaRequest::SEND_AS_FLAG,
                silent: None,
                background: None,
                clear_draft: None,
                noforwards: None,
                update_stickersets_order: None,
                invert_media: None,
                allow_paid_floodskip: None,
                peer,
                reply_to,
                media: Box::new(InputMedia::InputMediaWebPage(
                    InputMediaWebPageConstructor {
                        flags: InputMediaWebPageConstructor::OPTIONAL_FLAG,
                        force_large_media: None,
                        force_small_media: None,
                        optional: Some(Box::new(True::True(TrueConstructor {}))),
                        url: url.to_string(),
                    },
                )),
                message: text.clone(),
                random_id: outgoing_id,
                reply_markup: None,
                entities,
                schedule_date: None,
                schedule_repeat_period: None,
                send_as: Some(send_as),
                quick_reply_shortcut: None,
                effect: None,
                allow_paid_stars: None,
                suggested_post: None,
            };
            options.apply_media(&mut request);
            invoke_api(&mut state.snapshot, state.api_id, request)?
        } else {
            let mut request = send_message_request(
                reply_flag | entities_flag | MessagesSendMessageRequest::SEND_AS_FLAG,
                peer,
                reply_to,
                text.clone(),
                outgoing_id,
                entities,
            );
            request.send_as = Some(send_as);
            options.apply_text(&mut request);
            invoke_api(&mut state.snapshot, state.api_id, request)?
        };
        let mut result = map_send(state, updates, chat_id, &text, outgoing_id)?;
        let dto = match &mut result {
            OutgoingMessageResult::Sent { message } => message,
            OutgoingMessageResult::Scheduled { message } => &mut message.message,
        };
        if dto.entities_json.is_none() {
            dto.entities_json = entities_json
                .as_deref()
                .map(str::trim)
                .filter(|value| !value.is_empty())
                .map(str::to_string);
        }
        Ok(result)
    })
}

/// `messages.sendMedia` with `inputMediaDice` and `send_as`.
#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn send_dice_send_as(
    handle: u64,
    chat_id: i64,
    emoticon: String,
    reply_to_msg_id: i32,
    top_msg_id: i32,
    client_random_id: i64,
    options: crate::SendOptions,
    send_as_id: i64,
) -> Result<OutgoingMessageResult, MtprotoError> {
    if !matches!(emoticon.as_str(), "🎲" | "🎯" | "🏀" | "⚽" | "🎳" | "🎰") {
        return Err(MtprotoError::Message("dice emoticon invalid".into()));
    }
    options.validate(client_random_id)?;
    send_with_receipt(handle, client_random_id, |state| {
        let outgoing_id = outgoing_random_id(client_random_id);
        let cached = require_usable_peer(&state.peers, chat_id)?.clone();
        let (reply_flag, reply_to) = input_reply_to_thread(reply_to_msg_id, top_msg_id);
        let mut request = MessagesSendMediaRequest {
            flags: reply_flag | MessagesSendMediaRequest::SEND_AS_FLAG,
            silent: None,
            background: None,
            clear_draft: None,
            noforwards: None,
            update_stickersets_order: None,
            invert_media: None,
            allow_paid_floodskip: None,
            peer: Box::new(input_peer_from_cached(&cached)),
            reply_to,
            media: Box::new(InputMedia::InputMediaDice(InputMediaDiceConstructor {
                emoticon: emoticon.clone(),
            })),
            message: String::new(),
            random_id: outgoing_id,
            reply_markup: None,
            entities: None,
            schedule_date: None,
            schedule_repeat_period: None,
            send_as: Some(Box::new(input_peer(state, send_as_id)?)),
            quick_reply_shortcut: None,
            effect: None,
            allow_paid_stars: None,
            suggested_post: None,
        };
        options.apply_media(&mut request);
        let updates: Updates = invoke_api(&mut state.snapshot, state.api_id, request)?;
        map_send(state, updates, chat_id, "", outgoing_id)
    })
}

// ------------------------------------------------------------ request peer

/// The `keyboardButtonRequestPeer` fields the reply-markup JSON drops.
/// `kind` is `user`, `chat`, `broadcast`, or `create_bot`.
#[derive(Debug, Clone, uniffi::Record)]
pub struct RequestPeerButtonDto {
    pub button_id: i32,
    pub kind: String,
    pub max_quantity: i32,
    pub bot: Option<bool>,
    pub premium: Option<bool>,
    pub creator: bool,
    pub bot_participant: bool,
    pub has_username: Option<bool>,
    pub forum: Option<bool>,
    pub suggested_name: Option<String>,
    pub suggested_username: Option<String>,
}

fn request_peer_dto(
    button_id: i32,
    peer_type: &RequestPeerType,
    max_quantity: i32,
) -> Result<RequestPeerButtonDto, MtprotoError> {
    let base = RequestPeerButtonDto {
        button_id,
        kind: String::new(),
        max_quantity,
        bot: None,
        premium: None,
        creator: false,
        bot_participant: false,
        has_username: None,
        forum: None,
        suggested_name: None,
        suggested_username: None,
    };
    Ok(match peer_type {
        RequestPeerType::RequestPeerTypeUser(value) => RequestPeerButtonDto {
            kind: "user".into(),
            bot: value.bot.as_deref().map(bool_value),
            premium: value.premium.as_deref().map(bool_value),
            ..base
        },
        RequestPeerType::RequestPeerTypeChat(value) => RequestPeerButtonDto {
            kind: "chat".into(),
            creator: value.creator.is_some(),
            bot_participant: value.bot_participant.is_some(),
            has_username: value.has_username.as_deref().map(bool_value),
            forum: value.forum.as_deref().map(bool_value),
            ..base
        },
        RequestPeerType::RequestPeerTypeBroadcast(value) => RequestPeerButtonDto {
            kind: "broadcast".into(),
            creator: value.creator.is_some(),
            has_username: value.has_username.as_deref().map(bool_value),
            ..base
        },
        RequestPeerType::RequestPeerTypeCreateBot(value) => RequestPeerButtonDto {
            kind: "create_bot".into(),
            suggested_name: value.suggested_name.clone(),
            suggested_username: value.suggested_username.clone(),
            ..base
        },
        _ => {
            return Err(MtprotoError::Message(
                "FAILED unknown-constructor: RequestPeerType".into(),
            ));
        }
    })
}

/// Recover one request-peer button from the server copy of the bot
/// message. `button_index` is the flattened keyboard position the UI
/// pressed; -1 selects the first request-peer button with `button_text`.
#[uniffi::export]
pub fn get_request_peer_button(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
    button_index: i32,
    button_text: String,
) -> Result<RequestPeerButtonDto, MtprotoError> {
    with_state(handle, |state| {
        let cached = require_usable_peer(&state.peers, chat_id)?.clone();
        let ids = Box::new(Vector::Vector(VectorConstructor {
            field_0: 1,
            field_1: vec![Box::new(InputMessage::InputMessageId(
                InputMessageIdConstructor { id: msg_id },
            ))],
        }));
        let response: MessagesMessages = if cached.kind == PeerKind::Channel {
            rpc(
                state,
                ChannelsGetMessagesRequest {
                    channel: Box::new(InputChannel::InputChannel(InputChannelConstructor {
                        channel_id: cached.id,
                        access_hash: cached.access_hash,
                    })),
                    id: ids,
                },
            )?
        } else {
            rpc(state, MessagesGetMessagesRequest { id: ids })?
        };
        let (messages, chats, users) = match response {
            MessagesMessages::MessagesMessages(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesMessagesSlice(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesChannelMessages(value) => {
                (value.messages, value.chats, value.users)
            }
            MessagesMessages::MessagesMessagesNotModified(_) => {
                return Err(MtprotoError::Message(
                    "FAILED request-peer: bot message not returned by the server".into(),
                ));
            }
        };
        mono_proto_messages::dialogs::cache_from_users_chats(
            &mut state.peers,
            &mut state.media,
            vector_boxed_items(&users).cloned(),
            vector_boxed_items(&chats).cloned(),
        );
        let message = vector_boxed_items(&messages)
            .find_map(|message| match message {
                Message::Message(value) if value.id == msg_id => Some(value),
                _ => None,
            })
            .ok_or_else(|| {
                MtprotoError::Message(
                    "FAILED request-peer: bot message not returned by the server".into(),
                )
            })?;
        let Some(markup) = message.reply_markup.as_deref() else {
            return Err(MtprotoError::Message(
                "FAILED request-peer: bot message has no reply keyboard".into(),
            ));
        };
        let ReplyMarkup::ReplyKeyboardMarkup(markup) = markup else {
            return Err(MtprotoError::Message(
                "FAILED request-peer: bot message has no reply keyboard".into(),
            ));
        };
        let buttons: Vec<&KeyboardButton> = vector_boxed_items(&markup.rows)
            .flat_map(|row| match row {
                KeyboardButtonRow::KeyboardButtonRow(row) => {
                    vector_boxed_items(&row.buttons).collect::<Vec<_>>()
                }
            })
            .collect();
        let pressed = if button_index >= 0 {
            buttons.get(button_index as usize).copied()
        } else {
            buttons.iter().copied().find(|button| {
                let KeyboardButton::KeyboardButton(button) = button;
                button.text == button_text
                    && matches!(
                        button.type_.as_ref(),
                        ButtonType::ButtonTypeRequestPeer(_)
                            | ButtonType::InputButtonTypeRequestPeer(_)
                    )
            })
        };
        let Some(KeyboardButton::KeyboardButton(button)) = pressed else {
            return Err(MtprotoError::Message(
                "FAILED request-peer: pressed button is not in the server keyboard".into(),
            ));
        };
        match button.type_.as_ref() {
            ButtonType::ButtonTypeRequestPeer(value) => {
                request_peer_dto(value.button_id, &value.peer_type, value.max_quantity)
            }
            ButtonType::InputButtonTypeRequestPeer(value) => {
                request_peer_dto(value.button_id, &value.peer_type, value.max_quantity)
            }
            _ => Err(MtprotoError::Message(
                "FAILED request-peer: pressed button is not a request-peer button".into(),
            )),
        }
    })
}

/// `messages.sendBotRequestedPeer`: hand the chosen peers to the bot.
#[uniffi::export]
pub fn send_bot_requested_peer(
    handle: u64,
    chat_id: i64,
    msg_id: i32,
    button_id: i32,
    peer_ids: Vec<i64>,
) -> Result<(), MtprotoError> {
    if peer_ids.is_empty() {
        return Err(MtprotoError::Message(
            "FAILED request-peer: no peer selected".into(),
        ));
    }
    with_state(handle, |state| {
        let peer = Box::new(input_peer(state, chat_id)?);
        let requested: Vec<Box<InputPeer>> = peer_ids
            .iter()
            .map(|peer_id| input_peer(state, *peer_id).map(Box::new))
            .collect::<Result<_, _>>()?;
        let updates: Updates = rpc(
            state,
            MessagesSendBotRequestedPeerRequest {
                flags: MessagesSendBotRequestedPeerRequest::MSG_ID_FLAG,
                peer,
                msg_id: Some(msg_id),
                webapp_req_id: None,
                button_id,
                requested_peers: Box::new(Vector::Vector(VectorConstructor {
                    field_0: requested.len() as u32,
                    field_1: requested,
                })),
            },
        )?;
        cache_response_peers(state, &updates);
        enqueue_response(state.snapshot.dc_id, &updates)
    })
}

// ------------------------------------------------------------------ WebApp

/// `bots.allowSendMessage` behind `Telegram.WebApp.requestWriteAccess`.
#[uniffi::export]
pub fn allow_bot_send_message(handle: u64, bot_peer_id: i64) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let bot = Box::new(input_user(state, bot_peer_id)?);
        let result: Bool = rpc(state, BotsAllowSendMessageRequest { bot })?;
        Ok(bool_value(&result))
    })
}

/// `bots.invokeWebViewCustomMethod`: CloudStorage and the other custom
/// methods the official script routes through here. Params and result
/// are the raw JSON the script speaks.
#[uniffi::export]
pub fn invoke_web_view_custom_method(
    handle: u64,
    bot_peer_id: i64,
    custom_method: String,
    params_json: String,
) -> Result<String, MtprotoError> {
    with_state(handle, |state| {
        let bot = Box::new(input_user(state, bot_peer_id)?);
        let result: DataJson = rpc(
            state,
            BotsInvokeWebViewCustomMethodRequest {
                bot,
                custom_method,
                params: Box::new(DataJson::DataJson(DataJsonConstructor {
                    data: params_json,
                })),
            },
        )?;
        let DataJson::DataJson(body) = result;
        Ok(body.data)
    })
}

/// `messages.prolongWebView`: keeps a keyboard-button WebApp session
/// (and its `query_id` for `sendData`) alive while it stays open.
#[uniffi::export]
pub fn prolong_web_view(
    handle: u64,
    peer_id: i64,
    bot_peer_id: i64,
    query_id: i64,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let peer = Box::new(input_peer(state, peer_id)?);
        let bot = Box::new(input_user(state, bot_peer_id)?);
        let result: Bool = rpc(
            state,
            MessagesProlongWebViewRequest {
                flags: 0,
                silent: None,
                peer,
                bot,
                query_id,
                reply_to: None,
                send_as: None,
            },
        )?;
        Ok(bool_value(&result))
    })
}

/// `account.updateEmojiStatus` behind `Telegram.WebApp.setEmojiStatus`.
/// `document_id` 0 clears the status; `until` is a Unix timestamp, 0
/// means no expiry.
#[uniffi::export]
pub fn set_own_emoji_status(
    handle: u64,
    document_id: i64,
    until: i32,
) -> Result<bool, MtprotoError> {
    with_state(handle, |state| {
        let status = if document_id == 0 {
            EmojiStatus::EmojiStatusEmpty(EmojiStatusEmptyConstructor {})
        } else {
            EmojiStatus::EmojiStatus(EmojiStatusConstructor {
                flags: if until > 0 {
                    EmojiStatusConstructor::UNTIL_FLAG
                } else {
                    0
                },
                document_id,
                until: (until > 0).then_some(until),
            })
        };
        let result: Bool = rpc(
            state,
            AccountUpdateEmojiStatusRequest {
                emoji_status: Box::new(status),
            },
        )?;
        Ok(bool_value(&result))
    })
}

/// `Telegram.WebApp.shareMessage`: resolve the prepared inline message
/// and send it to the peer the user picked.
#[uniffi::export]
pub fn send_prepared_inline_message(
    handle: u64,
    peer_id: i64,
    bot_peer_id: i64,
    prepared_id: String,
) -> Result<(), MtprotoError> {
    with_state(handle, |state| {
        let bot = Box::new(input_user(state, bot_peer_id)?);
        let prepared: MessagesPreparedInlineMessage = rpc(
            state,
            MessagesGetPreparedInlineMessageRequest {
                bot,
                id: prepared_id,
            },
        )?;
        let MessagesPreparedInlineMessage::MessagesPreparedInlineMessage(prepared) = prepared;
        let result_id = match *prepared.result {
            BotInlineResult::BotInlineResult(result) => result.id,
            BotInlineResult::BotInlineMediaResult(result) => result.id,
        };
        let peer = Box::new(input_peer(state, peer_id)?);
        let updates: Updates = rpc(
            state,
            MessagesSendInlineBotResultRequest {
                flags: 0,
                silent: None,
                background: None,
                clear_draft: None,
                hide_via: None,
                peer,
                reply_to: None,
                random_id: outgoing_random_id(0),
                query_id: prepared.query_id,
                id: result_id,
                schedule_date: None,
                send_as: None,
                quick_reply_shortcut: None,
                allow_paid_stars: None,
            },
        )?;
        cache_response_peers(state, &updates);
        enqueue_response(state.snapshot.dc_id, &updates)
    })
}

/// Server facts the dialog list does not carry, for filtering request-peer
/// targets by `premium`/`creator`/`has_username`/`bot_participant`.
/// `None` means the server did not prove the fact either way.
#[derive(Debug, Clone, uniffi::Record)]
pub struct RequestPeerTargetDto {
    pub peer_id: i64,
    pub premium: Option<bool>,
    pub creator: Option<bool>,
    pub has_username: Option<bool>,
    pub bot_participant: Option<bool>,
}

#[uniffi::export]
pub fn get_request_peer_target_flags(
    handle: u64,
    bot_peer_id: i64,
    peer_ids: Vec<i64>,
    need_premium: bool,
    need_creator: bool,
    need_has_username: bool,
    need_bot_participant: bool,
) -> Result<Vec<RequestPeerTargetDto>, MtprotoError> {
    with_state(handle, |state| {
        let mut unique_peer_ids: Vec<i64> = Vec::new();
        for peer_id in &peer_ids {
            if !unique_peer_ids.contains(peer_id) {
                unique_peer_ids.push(*peer_id);
            }
        }
        let peer_ids = &unique_peer_ids;
        let mut out: Vec<RequestPeerTargetDto> = peer_ids
            .iter()
            .map(|peer_id| RequestPeerTargetDto {
                peer_id: *peer_id,
                premium: None,
                creator: None,
                has_username: None,
                bot_participant: None,
            })
            .collect();
        let mut users: Vec<Box<InputUser>> = Vec::new();
        let mut basic_chats: Vec<i64> = Vec::new();
        let mut channels: Vec<Box<InputChannel>> = Vec::new();
        for peer_id in peer_ids {
            let Ok(cached) = require_usable_peer(&state.peers, *peer_id) else {
                continue;
            };
            match cached.kind {
                PeerKind::User if need_premium || need_has_username => {
                    users.push(Box::new(InputUser::InputUser(
                        InputUserConstructor {
                            user_id: cached.id,
                            access_hash: cached.access_hash,
                        },
                    )))
                }
                PeerKind::Chat if need_creator || need_has_username => {
                    basic_chats.push(cached.id)
                }
                PeerKind::Channel if need_creator || need_has_username => {
                    channels.push(Box::new(InputChannel::InputChannel(
                        InputChannelConstructor {
                            channel_id: cached.id,
                            access_hash: cached.access_hash,
                        },
                    )))
                }
                _ => {}
            }
        }
        for chunk in users.chunks(100) {
            let result: Vector<User> = rpc(
                state,
                UsersGetUsersRequest {
                    id: Box::new(Vector::Vector(VectorConstructor {
                        field_0: chunk.len() as u32,
                        field_1: chunk.to_vec(),
                    })),
                },
            )?;
            let Vector::Vector(users) = result;
            for user in &users.field_1 {
                if let User::User(user) = user
                    && let Some(row) = out.iter_mut().find(|row| row.peer_id == user.id)
                {
                    row.premium = Some(user.premium.is_some());
                    row.has_username =
                        Some(user.username.as_deref().is_some_and(|name| !name.is_empty()));
                }
            }
        }
        fn apply_chats(out: &mut [RequestPeerTargetDto], chats: &Vector<Box<Chat>>) {
            for chat in vector_boxed_items(chats) {
                match chat {
                    Chat::Chat(chat) => {
                        if let Some(row) = out.iter_mut().find(|row| row.peer_id == -chat.id) {
                            row.creator = Some(chat.creator.is_some());
                            row.has_username = Some(false);
                        }
                    }
                    Chat::Channel(channel) => {
                        let peer_id = -(1_000_000_000_000i64 + channel.id);
                        if let Some(row) = out.iter_mut().find(|row| row.peer_id == peer_id) {
                            row.creator = Some(channel.creator.is_some());
                            row.has_username = Some(
                                channel
                                    .username
                                    .as_deref()
                                    .is_some_and(|name| !name.is_empty()),
                            );
                        }
                    }
                    _ => {}
                }
            }
        }
        for chunk in basic_chats.chunks(100) {
            let result: MessagesChats = rpc(
                state,
                MessagesGetChatsRequest {
                    id: Box::new(Vector::Vector(VectorConstructor {
                        field_0: chunk.len() as u32,
                        field_1: chunk.to_vec(),
                    })),
                },
            )?;
            match result {
                MessagesChats::MessagesChats(value) => apply_chats(&mut out, value.chats.as_ref()),
                MessagesChats::MessagesChatsSlice(value) => {
                    apply_chats(&mut out, value.chats.as_ref())
                }
            }
        }
        for chunk in channels.chunks(100) {
            let result: MessagesChats = rpc(
                state,
                ChannelsGetChannelsRequest {
                    id: Box::new(Vector::Vector(VectorConstructor {
                        field_0: chunk.len() as u32,
                        field_1: chunk.to_vec(),
                    })),
                },
            )?;
            match result {
                MessagesChats::MessagesChats(value) => apply_chats(&mut out, value.chats.as_ref()),
                MessagesChats::MessagesChatsSlice(value) => {
                    apply_chats(&mut out, value.chats.as_ref())
                }
            }
        }
        // Bot participation is one server check per group/channel target,
        // so it runs only when the button actually demands it.
        if need_bot_participant
            && let Ok(bot_peer) = input_peer(state, bot_peer_id)
        {
            for peer_id in peer_ids {
                let Ok(cached) = require_usable_peer(&state.peers, *peer_id) else {
                    continue;
                };
                let cached = cached.clone();
                let participant = match cached.kind {
                    PeerKind::User => continue,
                    PeerKind::Channel => {
                        let result: Result<ChannelsChannelParticipant, MtprotoError> = rpc(
                            state,
                            ChannelsGetParticipantRequest {
                                channel: Box::new(InputChannel::InputChannel(
                                    InputChannelConstructor {
                                        channel_id: cached.id,
                                        access_hash: cached.access_hash,
                                    },
                                )),
                                participant: Box::new(bot_peer.clone()),
                            },
                        );
                        match result {
                            Ok(_) => Some(true),
                            Err(error)
                                if error.to_string().contains("USER_NOT_PARTICIPANT") =>
                            {
                                Some(false)
                            }
                            Err(_) => None,
                        }
                    }
                    PeerKind::Chat => {
                        let result: Result<MessagesChatFull, MtprotoError> = rpc(
                            state,
                            MessagesGetFullChatRequest { chat_id: cached.id },
                        );
                        match result {
                            Ok(MessagesChatFull::MessagesChatFull(full)) => {
                                match full.full_chat.as_ref() {
                                    ChatFull::ChatFull(chat_full) => {
                                        match chat_full.participants.as_ref() {
                                            ChatParticipants::ChatParticipants(participants) => {
                                                Some(
                                                    vector_boxed_items(
                                                        &participants.participants,
                                                    )
                                                    .any(|participant| match participant {
                                                        ChatParticipant::ChatParticipant(p) => {
                                                            p.user_id == bot_peer_id
                                                        }
                                                        ChatParticipant::ChatParticipantCreator(
                                                            p,
                                                        ) => p.user_id == bot_peer_id,
                                                        ChatParticipant::ChatParticipantAdmin(
                                                            p,
                                                        ) => p.user_id == bot_peer_id,
                                                    }),
                                                )
                                            }
                                            ChatParticipants::ChatParticipantsForbidden(_) => None,
                                        }
                                    }
                                    _ => None,
                                }
                            }
                            Err(_) => None,
                        }
                    }
                };
                if let Some(row) = out.iter_mut().find(|row| row.peer_id == *peer_id) {
                    row.bot_participant = participant;
                }
            }
        }
        Ok(out)
    })
}
