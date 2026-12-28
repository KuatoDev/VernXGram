//! Chat-list group operations: report, Saved Messages tags, invite text,
//! folder tags and suggested folders, per-chat auto-delete and wallpaper,
//! and quoted replies into another chat.
//! https://core.telegram.org/method/account.reportPeer
//! https://core.telegram.org/method/messages.report
//! https://core.telegram.org/method/messages.getSavedReactionTags
//! https://core.telegram.org/method/messages.updateSavedReactionTag
//! https://core.telegram.org/method/help.getInviteText
//! https://core.telegram.org/method/messages.toggleDialogFilterTags
//! https://core.telegram.org/method/messages.getSuggestedDialogFilters
//! https://core.telegram.org/method/messages.setHistoryTTL
//! https://core.telegram.org/method/messages.setChatWallPaper

use crate::MtprotoError;
use mono_proto::latest::api::{
    AccountReportPeerRequest, Bool, BoolFalseConstructor, BoolTrueConstructor, DialogFilter,
    HelpGetInviteTextRequest, HelpInviteText, InputMessagesFilterEmptyConstructor, InputPeer,
    InputPeerSelfConstructor, InputReplyTo, InputReplyToMessageConstructor, InputWallPaper,
    InputWallPaperConstructor, Message, MessagesFilter, MessagesGetDialogFiltersRequest,
    MessagesGetSavedReactionTagsRequest, MessagesGetSuggestedDialogFiltersRequest, MessagesMessages,
    MessagesReportRequest, MessagesSavedReactionTags, MessagesSearchRequest,
    MessagesSetChatWallPaperRequest, MessagesSetHistoryTtlRequest,
    MessagesToggleDialogFilterTagsRequest, MessagesUpdateDialogFilterRequest, WallPaperSettings,
    WallPaperSettingsConstructor,
    MessagesUpdateSavedReactionTagRequest, Reaction, ReactionCustomEmojiConstructor,
    ReportResult,
    ReactionEmojiConstructor, ReportReason, SavedReactionTag, TextWithEntities, True, TrueConstructor,
    Updates, Vector, VectorConstructor,
};
use mono_proto_client::access::with_client_mut;
use mono_proto_client::session::call_with_migrate;
use mono_proto_client::state::ClientState;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::{input_peer_from_cached, require_usable_peer, vector_boxed_items};

#[derive(uniffi::Record)]
pub struct SavedTagDto {
    pub emoticon: String,
    pub document_id: i64,
    pub title: String,
    pub count: i32,
}

#[derive(uniffi::Record)]
pub struct ReportOptionDto {
    pub text: String,
    pub option: Vec<u8>,
}

/// Decoded `ReportResult`: kind is `choose_option`, `add_comment`, or `reported`.
#[derive(uniffi::Record)]
pub struct ReportResultDto {
    pub kind: String,
    pub title: String,
    pub options: Vec<ReportOptionDto>,
    pub comment_option: Vec<u8>,
    pub comment_optional: bool,
}

#[derive(uniffi::Record)]
pub struct SavedTagMessageDto {
    pub id: i32,
    pub text: String,
    pub date: i32,
}

/// Server folder fields the folder DTO does not carry.
#[derive(uniffi::Record)]
pub struct FolderFieldsDto {
    pub exists: bool,
    pub color: Option<i32>,
    pub emoticon: String,
    pub title_noanimate: bool,
}

#[derive(uniffi::Record)]
pub struct FolderColorDto {
    pub folder_id: i32,
    pub color: Option<i32>,
}

#[derive(uniffi::Record)]
pub struct FolderTagsDto {
    pub tags_enabled: bool,
    pub colors: Vec<FolderColorDto>,
}

#[derive(uniffi::Record)]
pub struct SuggestedFolderDto {
    pub title: String,
    pub description: String,
}

fn vector<T>(items: Vec<T>) -> Vector<T> {
    Vector::Vector(VectorConstructor {
        field_0: items.len() as u32,
        field_1: items,
    })
}

fn input_peer(state: &ClientState, chat_id: i64) -> Result<InputPeer, MtprotoError> {
    if state.user_id == Some(chat_id) {
        return Ok(InputPeer::InputPeerSelf(InputPeerSelfConstructor {}));
    }
    Ok(input_peer_from_cached(require_usable_peer(
        &state.peers,
        chat_id,
    )?))
}

fn confirm_bool(result: Bool, what: &str) -> Result<(), MtprotoError> {
    match result {
        Bool::BoolTrue(_) => Ok(()),
        Bool::BoolFalse(_) => Err(MtprotoError::Message(format!("{what} rejected"))),
        _ => Err(MtprotoError::Message(format!("{what} rejected"))),
    }
}

fn report_reason(reason: &str) -> Option<ReportReason> {
    use mono_proto::latest::api::{
        InputReportReasonChildAbuseConstructor, InputReportReasonCopyrightConstructor,
        InputReportReasonFakeConstructor, InputReportReasonGeoIrrelevantConstructor,
        InputReportReasonIllegalDrugsConstructor, InputReportReasonOtherConstructor,
        InputReportReasonPersonalDetailsConstructor, InputReportReasonPornographyConstructor,
        InputReportReasonSpamConstructor, InputReportReasonViolenceConstructor,
    };
    Some(match reason {
        "spam" => ReportReason::InputReportReasonSpam(InputReportReasonSpamConstructor {}),
        "violence" => ReportReason::InputReportReasonViolence(InputReportReasonViolenceConstructor {}),
        "pornography" => {
            ReportReason::InputReportReasonPornography(InputReportReasonPornographyConstructor {})
        }
        "child_abuse" => {
            ReportReason::InputReportReasonChildAbuse(InputReportReasonChildAbuseConstructor {})
        }
        "copyright" => ReportReason::InputReportReasonCopyright(InputReportReasonCopyrightConstructor {}),
        "fake" => ReportReason::InputReportReasonFake(InputReportReasonFakeConstructor {}),
        "illegal_drugs" => {
            ReportReason::InputReportReasonIllegalDrugs(InputReportReasonIllegalDrugsConstructor {})
        }
        "personal_details" => ReportReason::InputReportReasonPersonalDetails(
            InputReportReasonPersonalDetailsConstructor {},
        ),
        "geo_irrelevant" => {
            ReportReason::InputReportReasonGeoIrrelevant(InputReportReasonGeoIrrelevantConstructor {})
        }
        "other" => ReportReason::InputReportReasonOther(InputReportReasonOtherConstructor {}),
        _ => return None,
    })
}

/// `account.reportPeer` for the chat overflow Report item.
#[uniffi::export]
pub fn report_chat(
    handle: u64,
    chat_id: i64,
    reason: String,
    message: String,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let peer = input_peer(state, chat_id)?;
            let result: Bool = invoke_api(
                &mut state.snapshot,
                state.api_id,
                AccountReportPeerRequest {
                    peer: Box::new(peer),
                    reason: Box::new(report_reason(&reason).ok_or_else(|| {
                        MtprotoError::Message(format!("unknown report reason {reason}"))
                    })?),
                    message: message.clone(),
                },
            )?;
            confirm_bool(result, "report")
        })
    })
}

/// `messages.report` for one message. The server drives the flow through
/// `ReportResult`: choose an option, optionally add a comment, and only
/// `reportResultReported` means the report was sent.
#[uniffi::export]
pub fn report_message(
    handle: u64,
    chat_id: i64,
    message_id: i32,
    option: Vec<u8>,
    message: String,
) -> Result<ReportResultDto, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let peer = input_peer(state, chat_id)?;
            let result: ReportResult = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesReportRequest {
                    peer: Box::new(peer),
                    id: Box::new(vector(vec![message_id])),
                    option: option.clone(),
                    message: message.clone(),
                },
            )?;
            Ok(match result {
                ReportResult::ReportResultChooseOption(choose) => ReportResultDto {
                    kind: "choose_option".into(),
                    title: choose.title,
                    options: vector_boxed_items(&choose.options)
                        .filter_map(|option| match option {
                            mono_proto::latest::api::MessageReportOption::MessageReportOption(
                                option,
                            ) => Some(ReportOptionDto {
                                text: option.text.clone(),
                                option: option.option.clone(),
                            }),
                            _ => None,
                        })
                        .collect(),
                    comment_option: Vec::new(),
                    comment_optional: false,
                },
                ReportResult::ReportResultAddComment(comment) => ReportResultDto {
                    kind: "add_comment".into(),
                    title: String::new(),
                    options: Vec::new(),
                    comment_option: comment.option,
                    comment_optional: comment.optional.is_some(),
                },
                ReportResult::ReportResultReported(_) => ReportResultDto {
                    kind: "reported".into(),
                    title: String::new(),
                    options: Vec::new(),
                    comment_option: Vec::new(),
                    comment_optional: false,
                },
                _ => {
                    return Err(MtprotoError::Message(
                        "report result not recognized".into(),
                    ))
                }
            })
        })
    })
}

fn reaction_of(emoticon: &str, document_id: i64) -> Reaction {
    if document_id != 0 {
        Reaction::ReactionCustomEmoji(ReactionCustomEmojiConstructor { document_id })
    } else {
        Reaction::ReactionEmoji(ReactionEmojiConstructor {
            emoticon: emoticon.to_string(),
        })
    }
}

/// `messages.getSavedReactionTags`: the tags usable in Saved Messages.
#[uniffi::export]
pub fn get_saved_reaction_tags(handle: u64) -> Result<Vec<SavedTagDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let result: MessagesSavedReactionTags = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetSavedReactionTagsRequest {
                    flags: 0,
                    peer: None,
                    hash: 0,
                },
            )?;
            let tags = match result {
                MessagesSavedReactionTags::MessagesSavedReactionTags(tags) => tags.tags,
                _ => {
                    return Err(MtprotoError::Message(
                        "saved reaction tags unavailable".into(),
                    ));
                }
            };
            vector_boxed_items(&tags)
                .map(|tag| match tag {
                    SavedReactionTag::SavedReactionTag(tag) => {
                        let (emoticon, document_id) = match tag.reaction.as_ref() {
                            Reaction::ReactionEmoji(emoji) => (emoji.emoticon.clone(), 0),
                            Reaction::ReactionCustomEmoji(custom) => {
                                (String::new(), custom.document_id)
                            }
                            _ => {
                                return Err(MtprotoError::Message(
                                    "unknown saved tag reaction".into(),
                                ));
                            }
                        };
                        Ok(SavedTagDto {
                            emoticon,
                            document_id,
                            title: tag.title.clone().unwrap_or_default(),
                            count: tag.count,
                        })
                    }
                    _ => Err(MtprotoError::Message(
                        "unknown saved reaction tag".into(),
                    )),
                })
                .collect()
        })
    })
}

/// `messages.updateSavedReactionTag`: rename (or clear, with no title) a tag.
#[uniffi::export]
pub fn update_saved_reaction_tag(
    handle: u64,
    emoticon: String,
    document_id: i64,
    title: Option<String>,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let flags = if title.is_some() {
                MessagesUpdateSavedReactionTagRequest::TITLE_FLAG
            } else {
                0
            };
            let result: Bool = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesUpdateSavedReactionTagRequest {
                    flags,
                    reaction: Box::new(reaction_of(&emoticon, document_id)),
                    title: title.clone(),
                },
            )?;
            confirm_bool(result, "saved tag update")
        })
    })
}

/// Messages in Saved Messages carrying one tag, newest first
/// (`messages.search` with `saved_reaction`).
#[uniffi::export]
pub fn search_saved_tag_messages(
    handle: u64,
    emoticon: String,
    document_id: i64,
    offset_id: i32,
) -> Result<Vec<SavedTagMessageDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let result: MessagesMessages = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesSearchRequest {
                    flags: MessagesSearchRequest::SAVED_REACTION_FLAG,
                    peer: Box::new(InputPeer::InputPeerSelf(InputPeerSelfConstructor {})),
                    q: String::new(),
                    from_id: None,
                    saved_peer_id: None,
                    saved_reaction: Some(Box::new(vector(vec![Box::new(reaction_of(
                        &emoticon,
                        document_id,
                    ))]))),
                    top_msg_id: None,
                    filter: Box::new(MessagesFilter::InputMessagesFilterEmpty(
                        InputMessagesFilterEmptyConstructor {},
                    )),
                    min_date: 0,
                    max_date: 0,
                    offset_id,
                    add_offset: 0,
                    limit: 100,
                    max_id: 0,
                    min_id: 0,
                    hash: 0,
                },
            )?;
            let messages = match result {
                MessagesMessages::MessagesMessages(page) => page.messages,
                MessagesMessages::MessagesMessagesSlice(page) => page.messages,
                MessagesMessages::MessagesChannelMessages(page) => page.messages,
                _ => {
                    return Err(MtprotoError::Message(
                        "saved tag messages unavailable".into(),
                    ));
                }
            };
            vector_boxed_items(&messages)
                .filter_map(|message| match message {
                    Message::Message(message) => Some(Ok(SavedTagMessageDto {
                        id: message.id,
                        text: message.message.clone(),
                        date: message.date,
                    })),
                    Message::MessageService(message) => Some(Ok(SavedTagMessageDto {
                        id: message.id,
                        text: String::new(),
                        date: message.date,
                    })),
                    Message::MessageEmpty(_) => None,
                    _ => Some(Err(MtprotoError::Message(
                        "unknown saved tag message".into(),
                    ))),
                })
                .collect()
        })
    })
}

/// `help.getInviteText`: the server-provided Invite friends text.
#[uniffi::export]
pub fn get_invite_text(handle: u64) -> Result<String, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let result: HelpInviteText = invoke_api(
                &mut state.snapshot,
                state.api_id,
                HelpGetInviteTextRequest {},
            )?;
            match result {
                HelpInviteText::HelpInviteText(text) => Ok(text.message),
                _ => Err(MtprotoError::Message("invite text unavailable".into())),
            }
        })
    })
}

fn load_filters(
    state: &mut ClientState,
) -> Result<mono_proto::latest::api::MessagesDialogFilters, MtprotoError> {
    invoke_api(
        &mut state.snapshot,
        state.api_id,
        MessagesGetDialogFiltersRequest {},
    )
}

fn filter_title(title: &TextWithEntities) -> String {
    match title {
        TextWithEntities::TextWithEntities(title) => title.text.clone(),
        _ => String::new(),
    }
}

/// Folder tags state: `messages.dialogFilters.tags_enabled` plus each
/// folder's `dialogFilter.color`, which the folder DTO does not carry.
#[uniffi::export]
pub fn get_folder_tags(handle: u64) -> Result<FolderTagsDto, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let filters = load_filters(state)?;
            let (tags_enabled, colors) = match filters {
                mono_proto::latest::api::MessagesDialogFilters::MessagesDialogFilters(filters) => {
                    let colors = vector_boxed_items(&filters.filters)
                        .filter_map(|filter| match filter {
                            DialogFilter::DialogFilter(filter) => Some(Ok(FolderColorDto {
                                folder_id: filter.id,
                                color: filter.color,
                            })),
                            DialogFilter::DialogFilterChatlist(filter) => {
                                Some(Ok(FolderColorDto {
                                    folder_id: filter.id,
                                    color: filter.color,
                                }))
                            }
                            DialogFilter::DialogFilterDefault(_) => None,
                            _ => Some(Err(MtprotoError::Message(
                                "unknown folder filter".into(),
                            ))),
                        })
                        .collect::<Result<Vec<_>, _>>()?;
                    (filters.tags_enabled.is_some(), colors)
                }
                _ => {
                    return Err(MtprotoError::Message(
                        "folder tags unavailable".into(),
                    ));
                }
            };
            Ok(FolderTagsDto {
                tags_enabled,
                colors,
            })
        })
    })
}

/// `messages.toggleDialogFilterTags` (Premium folder tags on/off).
#[uniffi::export]
pub fn set_folder_tags_enabled(handle: u64, enabled: bool) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let result: Bool = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesToggleDialogFilterTagsRequest {
                    enabled: Box::new(if enabled {
                        Bool::BoolTrue(BoolTrueConstructor {})
                    } else {
                        Bool::BoolFalse(BoolFalseConstructor {})
                    }),
                },
            )?;
            confirm_bool(result, "folder tags toggle")
        })
    })
}

/// Set or clear one folder's tag color, preserving every other field of the
/// server filter (read-modify-write through `messages.updateDialogFilter`).
#[uniffi::export]
pub fn set_folder_color(
    handle: u64,
    folder_id: i32,
    color: Option<i32>,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let filters = load_filters(state)?;
            let filters = match filters {
                mono_proto::latest::api::MessagesDialogFilters::MessagesDialogFilters(filters) => {
                    filters.filters
                }
                _ => return Err(MtprotoError::Message("folders unavailable".into())),
            };
            let existing = vector_boxed_items(&filters)
                .find(|filter| match filter {
                    DialogFilter::DialogFilter(filter) => filter.id == folder_id,
                    DialogFilter::DialogFilterChatlist(filter) => filter.id == folder_id,
                    _ => false,
                })
                .cloned()
                .ok_or_else(|| MtprotoError::Message(format!("folder {folder_id} not found")))?;
            let updated = match existing {
                DialogFilter::DialogFilter(mut filter) => {
                    filter.color = color;
                    if color.is_some() {
                        filter.flags |=
                            mono_proto::latest::api::DialogFilterConstructor::COLOR_FLAG;
                    } else {
                        filter.flags &=
                            !mono_proto::latest::api::DialogFilterConstructor::COLOR_FLAG;
                    }
                    DialogFilter::DialogFilter(filter)
                }
                DialogFilter::DialogFilterChatlist(mut filter) => {
                    filter.color = color;
                    if color.is_some() {
                        filter.flags |=
                            mono_proto::latest::api::DialogFilterChatlistConstructor::COLOR_FLAG;
                    } else {
                        filter.flags &=
                            !mono_proto::latest::api::DialogFilterChatlistConstructor::COLOR_FLAG;
                    }
                    DialogFilter::DialogFilterChatlist(filter)
                }
                _ => {
                    return Err(MtprotoError::Message(format!(
                        "unknown folder {folder_id} filter"
                    )));
                }
            };
            let result: Bool = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesUpdateDialogFilterRequest {
                    flags: MessagesUpdateDialogFilterRequest::FILTER_FLAG,
                    id: folder_id,
                    filter: Some(Box::new(updated)),
                },
            )?;
            confirm_bool(result, "folder color update")
        })
    })
}

/// `messages.getSuggestedDialogFilters`.
#[uniffi::export]
pub fn get_suggested_folders(handle: u64) -> Result<Vec<SuggestedFolderDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let result: Vector<Box<mono_proto::latest::api::DialogFilterSuggested>> = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesGetSuggestedDialogFiltersRequest {},
            )?;
            vector_boxed_items(&result)
                .map(|suggested| match suggested {
                    mono_proto::latest::api::DialogFilterSuggested::DialogFilterSuggested(
                        suggested,
                    ) => {
                        let title = match suggested.filter.as_ref() {
                            DialogFilter::DialogFilter(filter) => filter_title(&filter.title),
                            DialogFilter::DialogFilterChatlist(filter) => {
                                filter_title(&filter.title)
                            }
                            _ => {
                                return Err(MtprotoError::Message(
                                    "unknown suggested folder filter".into(),
                                ));
                            }
                        };
                        Ok(SuggestedFolderDto {
                            title,
                            description: suggested.description.clone(),
                        })
                    }
                    _ => Err(MtprotoError::Message(
                        "unknown suggested folder".into(),
                    )),
                })
                .collect()
        })
    })
}

/// Add one suggested folder by title, keeping the server filter as-is and
/// assigning a free folder id when the suggestion carries none or collides.
#[uniffi::export]
pub fn add_suggested_folder(handle: u64, title: String) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let suggested: Vector<Box<mono_proto::latest::api::DialogFilterSuggested>> =
                invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    MessagesGetSuggestedDialogFiltersRequest {},
                )?;
            let mut filter = vector_boxed_items(&suggested)
                .find_map(|item| match item {
                    mono_proto::latest::api::DialogFilterSuggested::DialogFilterSuggested(
                        item,
                    ) => {
                        let item_title = match item.filter.as_ref() {
                            DialogFilter::DialogFilter(filter) => filter_title(&filter.title),
                            DialogFilter::DialogFilterChatlist(filter) => {
                                filter_title(&filter.title)
                            }
                            _ => return None,
                        };
                        (item_title == title).then(|| (*item.filter).clone())
                    }
                    _ => None,
                })
                .ok_or_else(|| {
                    MtprotoError::Message(format!("suggested folder {title} not found"))
                })?;
            let filters = load_filters(state)?;
            let existing_ids: Vec<i32> = match filters {
                mono_proto::latest::api::MessagesDialogFilters::MessagesDialogFilters(filters) => {
                    vector_boxed_items(&filters.filters)
                        .filter_map(|filter| match filter {
                            DialogFilter::DialogFilter(filter) => Some(filter.id),
                            DialogFilter::DialogFilterChatlist(filter) => Some(filter.id),
                            _ => None,
                        })
                        .collect()
                }
                _ => Vec::new(),
            };
            let wanted_id = match &filter {
                DialogFilter::DialogFilter(filter) => filter.id,
                DialogFilter::DialogFilterChatlist(filter) => filter.id,
                _ => 0,
            };
            let folder_id = if wanted_id > 1 && !existing_ids.contains(&wanted_id) {
                wanted_id
            } else {
                existing_ids.iter().copied().max().unwrap_or(1).max(1) + 1
            };
            match &mut filter {
                DialogFilter::DialogFilter(filter) => filter.id = folder_id,
                DialogFilter::DialogFilterChatlist(filter) => filter.id = folder_id,
                _ => {}
            }
            let result: Bool = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesUpdateDialogFilterRequest {
                    flags: MessagesUpdateDialogFilterRequest::FILTER_FLAG,
                    id: folder_id,
                    filter: Some(Box::new(filter)),
                },
            )?;
            confirm_bool(result, "suggested folder add")
        })
    })
}

/// `messages.setHistoryTTL`: per-chat auto-delete period in seconds (0 = off).
#[uniffi::export]
pub fn set_history_ttl(handle: u64, chat_id: i64, period: i32) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let peer = input_peer(state, chat_id)?;
            let _: Updates = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesSetHistoryTtlRequest {
                    peer: Box::new(peer),
                    period,
                },
            )?;
            Ok(())
        })
    })
}

/// `messages.setChatWallPaper` for one chat. `wallpaper_id == 0` reverts to
/// the default wallpaper for this chat.
#[uniffi::export]
pub fn set_chat_wallpaper_blur(
    handle: u64,
    chat_id: i64,
    wallpaper_id: i64,
    access_hash: i64,
    for_both: bool,
    blur: bool,
    intensity: Option<i32>,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let peer = input_peer(state, chat_id)?;
            let revert = wallpaper_id == 0;
            let mut flags = 0u32;
            if for_both && !revert {
                flags |= MessagesSetChatWallPaperRequest::FOR_BOTH_FLAG;
            }
            if revert {
                flags |= MessagesSetChatWallPaperRequest::REVERT_FLAG;
            } else {
                flags |= MessagesSetChatWallPaperRequest::WALLPAPER_FLAG;
                // Settings always ride along so turning blur off is explicit
                // instead of falling back to the wallpaper's own blur.
                flags |= MessagesSetChatWallPaperRequest::SETTINGS_FLAG;
            }
            let _: Updates = invoke_api(
                &mut state.snapshot,
                state.api_id,
                MessagesSetChatWallPaperRequest {
                    flags,
                    for_both: (for_both && !revert).then(|| Box::new(True::True(TrueConstructor {}))),
                    revert: revert.then(|| Box::new(True::True(TrueConstructor {}))),
                    peer: Box::new(peer),
                    wallpaper: (!revert).then(|| {
                        Box::new(InputWallPaper::InputWallPaper(InputWallPaperConstructor {
                            id: wallpaper_id,
                            access_hash,
                        }))
                    }),
                    settings: (!revert).then(|| {
                        let mut settings_flags = 0u32;
                        if blur {
                            settings_flags |= WallPaperSettingsConstructor::BLUR_FLAG;
                        }
                        if intensity.is_some() {
                            settings_flags |= WallPaperSettingsConstructor::INTENSITY_FLAG;
                        }
                        Box::new(WallPaperSettings::WallPaperSettings(
                            WallPaperSettingsConstructor {
                                flags: settings_flags,
                                blur: blur
                                    .then(|| Box::new(True::True(TrueConstructor {}))),
                                motion: None,
                                background_color: None,
                                second_background_color: None,
                                third_background_color: None,
                                fourth_background_color: None,
                                intensity,
                                rotation: None,
                                emoticon: None,
                            },
                        ))
                    }),
                    id: None,
                },
            )?;
            Ok(())
        })
    })
}

/// Reply to a message in another chat: `messages.sendMessage` with
/// `inputReplyToMessage` carrying `reply_to_peer_id` and the quote text.
#[uniffi::export]
pub fn send_quoted_reply(
    handle: u64,
    target_chat_id: i64,
    source_chat_id: i64,
    source_message_id: i32,
    quote_text: String,
    text: String,
    random_id: i64,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let target = input_peer(state, target_chat_id)?;
            let source = input_peer(state, source_chat_id)?;
            let quote = quote_text.trim().to_string();
            let mut reply_flags = InputReplyToMessageConstructor::REPLY_TO_PEER_ID_FLAG;
            if !quote.is_empty() {
                reply_flags |= InputReplyToMessageConstructor::QUOTE_TEXT_FLAG;
            }
            let _: Updates = invoke_api(
                &mut state.snapshot,
                state.api_id,
                mono_proto::latest::api::MessagesSendMessageRequest {
                    flags: mono_proto::latest::api::MessagesSendMessageRequest::REPLY_TO_FLAG,
                    no_webpage: None,
                    silent: None,
                    background: None,
                    clear_draft: None,
                    noforwards: None,
                    update_stickersets_order: None,
                    invert_media: None,
                    allow_paid_floodskip: None,
                    peer: Box::new(target),
                    reply_to: Some(Box::new(InputReplyTo::InputReplyToMessage(
                        InputReplyToMessageConstructor {
                            flags: reply_flags,
                            reply_to_msg_id: source_message_id,
                            top_msg_id: None,
                            reply_to_peer_id: Some(Box::new(source)),
                            quote_text: (!quote.is_empty()).then_some(quote),
                            quote_entities: None,
                            quote_offset: None,
                            monoforum_peer_id: None,
                            todo_item_id: None,
                            poll_option: None,
                            quote_rich: None,
                        },
                    ))),
                    message: text.clone(),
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
                    rich_message: None,
                },
            )?;
            Ok(())
        })
    })
}

/// Current per-chat auto-delete period (`dialog.ttl_period`, 0 = off).
#[uniffi::export]
pub fn get_history_ttl(handle: u64, chat_id: i64) -> Result<i32, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let peer = input_peer(state, chat_id)?;
            let result: mono_proto::latest::api::MessagesPeerDialogs = invoke_api(
                &mut state.snapshot,
                state.api_id,
                mono_proto::latest::api::MessagesGetPeerDialogsRequest {
                    peers: Box::new(vector(vec![Box::new(
                        mono_proto::latest::api::InputDialogPeer::InputDialogPeer(
                            mono_proto::latest::api::InputDialogPeerConstructor {
                                peer: Box::new(peer),
                            },
                        ),
                    )])),
                },
            )?;
            let dialogs = match result {
                mono_proto::latest::api::MessagesPeerDialogs::MessagesPeerDialogs(page) => {
                    page.dialogs
                }
                _ => {
                    return Err(MtprotoError::Message(
                        "history TTL unavailable".into(),
                    ));
                }
            };
            vector_boxed_items(&dialogs)
                .find_map(|dialog| match dialog {
                    mono_proto::latest::api::Dialog::Dialog(dialog) => {
                        Some(Ok(dialog.ttl_period.unwrap_or(0)))
                    }
                    mono_proto::latest::api::Dialog::DialogFolder(_) => None,
                    _ => Some(Err(MtprotoError::Message(
                        "unknown dialog for history TTL".into(),
                    ))),
                })
                .unwrap_or_else(|| {
                    Err(MtprotoError::Message(
                        "history TTL dialog not found".into(),
                    ))
                })
        })
    })
}

fn find_filter(
    state: &mut ClientState,
    folder_id: i32,
) -> Result<Option<DialogFilter>, MtprotoError> {
    let filters = load_filters(state)?;
    let filters = match filters {
        mono_proto::latest::api::MessagesDialogFilters::MessagesDialogFilters(filters) => {
            filters.filters
        }
        _ => return Err(MtprotoError::Message("folders unavailable".into())),
    };
    Ok(vector_boxed_items(&filters)
        .find(|filter| match filter {
            DialogFilter::DialogFilter(filter) => filter.id == folder_id,
            DialogFilter::DialogFilterChatlist(filter) => filter.id == folder_id,
            _ => false,
        })
        .cloned())
}

fn write_filter(
    state: &mut ClientState,
    folder_id: i32,
    filter: DialogFilter,
    what: &str,
) -> Result<(), MtprotoError> {
    let result: Bool = invoke_api(
        &mut state.snapshot,
        state.api_id,
        MessagesUpdateDialogFilterRequest {
            flags: MessagesUpdateDialogFilterRequest::FILTER_FLAG,
            id: folder_id,
            filter: Some(Box::new(filter)),
        },
    )?;
    confirm_bool(result, what)
}

fn peer_matches(peer: &InputPeer, chat_id: i64, self_id: Option<i64>) -> bool {
    match peer {
        InputPeer::InputPeerSelf(_) => self_id == Some(chat_id),
        InputPeer::InputPeerUser(user) => user.user_id == chat_id,
        InputPeer::InputPeerChat(chat) => -chat.chat_id == chat_id,
        InputPeer::InputPeerChannel(channel) => {
            -(1_000_000_000_000i64 + channel.channel_id) == chat_id
        }
        _ => false,
    }
}

fn peers_without(
    peers: &Vector<Box<InputPeer>>,
    chat_id: i64,
    self_id: Option<i64>,
) -> Vec<Box<InputPeer>> {
    vector_boxed_items(peers)
        .filter(|item| !peer_matches(item, chat_id, self_id))
        .cloned()
        .map(Box::new)
        .collect()
}

fn peers_contain(peers: &[Box<InputPeer>], chat_id: i64, self_id: Option<i64>) -> bool {
    peers.iter().any(|item| peer_matches(item, chat_id, self_id))
}

/// Add or remove one chat in a folder by read-modify-write of the server
/// filter, preserving color, emoticon, title_noanimate and every other field.
/// Adding clears `exclude_peers` (exclusion wins over inclusion server-side);
/// removing from a rule-based folder writes `exclude_peers`, otherwise the
/// folder rules would keep showing the chat.
#[uniffi::export]
pub fn update_folder_membership(
    handle: u64,
    folder_id: i32,
    chat_id: i64,
    included: bool,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let existing = find_filter(state, folder_id)?
                .ok_or_else(|| MtprotoError::Message(format!("folder {folder_id} not found")))?;
            let self_id = state.user_id;
            let peer = input_peer(state, chat_id)?;
            let updated = match existing {
                DialogFilter::DialogFilter(mut filter) => {
                    let rule_based = filter.contacts.is_some()
                        || filter.non_contacts.is_some()
                        || filter.groups.is_some()
                        || filter.broadcasts.is_some()
                        || filter.bots.is_some();
                    let mut include = peers_without(&filter.include_peers, chat_id, self_id);
                    let pinned: Vec<Box<InputPeer>> = if included {
                        vector_boxed_items(&filter.pinned_peers)
                            .cloned()
                            .map(Box::new)
                            .collect()
                    } else {
                        peers_without(&filter.pinned_peers, chat_id, self_id)
                    };
                    let mut exclude = peers_without(&filter.exclude_peers, chat_id, self_id);
                    if included {
                        if !peers_contain(&pinned, chat_id, self_id) {
                            include.push(Box::new(peer));
                        }
                    } else if rule_based {
                        exclude.push(Box::new(peer));
                    }
                    filter.include_peers = Box::new(vector(include));
                    filter.pinned_peers = Box::new(vector(pinned));
                    filter.exclude_peers = Box::new(vector(exclude));
                    DialogFilter::DialogFilter(filter)
                }
                DialogFilter::DialogFilterChatlist(mut filter) => {
                    let mut include = peers_without(&filter.include_peers, chat_id, self_id);
                    let pinned: Vec<Box<InputPeer>> = if included {
                        vector_boxed_items(&filter.pinned_peers)
                            .cloned()
                            .map(Box::new)
                            .collect()
                    } else {
                        peers_without(&filter.pinned_peers, chat_id, self_id)
                    };
                    if included && !peers_contain(&pinned, chat_id, self_id) {
                        include.push(Box::new(peer));
                    }
                    filter.include_peers = Box::new(vector(include));
                    filter.pinned_peers = Box::new(vector(pinned));
                    DialogFilter::DialogFilterChatlist(filter)
                }
                _ => {
                    return Err(MtprotoError::Message(format!(
                        "unknown folder {folder_id} filter"
                    )));
                }
            };
            write_filter(state, folder_id, updated, "folder membership update")
        })
    })
}

/// Pin or unpin one chat inside a custom folder (`dialogFilter.pinned_peers`
/// read-modify-write). Main and archive pins use `messages.toggleDialogPin`.
#[uniffi::export]
pub fn pin_chat_in_folder(
    handle: u64,
    folder_id: i32,
    chat_id: i64,
    pinned: bool,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let existing = find_filter(state, folder_id)?
                .ok_or_else(|| MtprotoError::Message(format!("folder {folder_id} not found")))?;
            let self_id = state.user_id;
            let peer = input_peer(state, chat_id)?;
            let updated = match existing {
                DialogFilter::DialogFilter(mut filter) => {
                    let mut pins = peers_without(&filter.pinned_peers, chat_id, self_id);
                    if pinned {
                        pins.push(Box::new(peer));
                        filter.exclude_peers = Box::new(vector(peers_without(
                            &filter.exclude_peers,
                            chat_id,
                            self_id,
                        )));
                    }
                    filter.pinned_peers = Box::new(vector(pins));
                    DialogFilter::DialogFilter(filter)
                }
                DialogFilter::DialogFilterChatlist(mut filter) => {
                    let mut pins = peers_without(&filter.pinned_peers, chat_id, self_id);
                    if pinned {
                        pins.push(Box::new(peer));
                    }
                    filter.pinned_peers = Box::new(vector(pins));
                    DialogFilter::DialogFilterChatlist(filter)
                }
                _ => {
                    return Err(MtprotoError::Message(format!(
                        "unknown folder {folder_id} filter"
                    )));
                }
            };
            write_filter(state, folder_id, updated, "folder pin update")
        })
    })
}

/// Server folder fields that `update_folder` must not lose.
#[uniffi::export]
pub fn get_folder_fields(handle: u64, folder_id: i32) -> Result<FolderFieldsDto, MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            Ok(match find_filter(state, folder_id)? {
                Some(DialogFilter::DialogFilter(filter)) => FolderFieldsDto {
                    exists: true,
                    color: filter.color,
                    emoticon: filter.emoticon.unwrap_or_default(),
                    title_noanimate: filter.title_noanimate.is_some(),
                },
                Some(DialogFilter::DialogFilterChatlist(filter)) => FolderFieldsDto {
                    exists: true,
                    color: filter.color,
                    emoticon: filter.emoticon.unwrap_or_default(),
                    title_noanimate: filter.title_noanimate.is_some(),
                },
                None => FolderFieldsDto {
                    exists: false,
                    color: None,
                    emoticon: String::new(),
                    title_noanimate: false,
                },
                Some(_) => {
                    return Err(MtprotoError::Message(format!(
                        "unknown folder {folder_id} filter"
                    )));
                }
            })
        })
    })
}

/// Restore color/emoticon/title_noanimate after a folder write that does not
/// carry them, again by read-modify-write of the server filter.
#[uniffi::export]
pub fn restore_folder_fields(
    handle: u64,
    folder_id: i32,
    color: Option<i32>,
    emoticon: String,
    title_noanimate: bool,
) -> Result<(), MtprotoError> {
    with_client_mut(handle, |state| {
        call_with_migrate(state, |state| {
            let existing = match find_filter(state, folder_id)? {
                Some(filter) => filter,
                None => {
                    return Err(MtprotoError::Message(format!(
                        "folder {folder_id} not found for fields restore"
                    )));
                }
            };
            let emoticon = (!emoticon.is_empty()).then(|| emoticon.clone());
            let updated = match existing {
                DialogFilter::DialogFilter(mut filter) => {
                    if filter.color == color
                        && filter.emoticon == emoticon
                        && filter.title_noanimate.is_some() == title_noanimate
                    {
                        return Ok(());
                    }
                    filter.color = color;
                    filter.emoticon = emoticon.clone();
                    filter.title_noanimate =
                        title_noanimate.then(|| Box::new(True::True(TrueConstructor {})));
                    filter.flags = folder_flags(
                        filter.flags,
                        color.is_some(),
                        filter.emoticon.is_some(),
                        title_noanimate,
                        mono_proto::latest::api::DialogFilterConstructor::COLOR_FLAG,
                        mono_proto::latest::api::DialogFilterConstructor::EMOTICON_FLAG,
                        mono_proto::latest::api::DialogFilterConstructor::TITLE_NOANIMATE_FLAG,
                    );
                    DialogFilter::DialogFilter(filter)
                }
                DialogFilter::DialogFilterChatlist(mut filter) => {
                    if filter.color == color
                        && filter.emoticon == emoticon
                        && filter.title_noanimate.is_some() == title_noanimate
                    {
                        return Ok(());
                    }
                    filter.color = color;
                    filter.emoticon = emoticon.clone();
                    filter.title_noanimate =
                        title_noanimate.then(|| Box::new(True::True(TrueConstructor {})));
                    filter.flags = folder_flags(
                        filter.flags,
                        color.is_some(),
                        filter.emoticon.is_some(),
                        title_noanimate,
                        mono_proto::latest::api::DialogFilterChatlistConstructor::COLOR_FLAG,
                        mono_proto::latest::api::DialogFilterChatlistConstructor::EMOTICON_FLAG,
                        mono_proto::latest::api::DialogFilterChatlistConstructor::TITLE_NOANIMATE_FLAG,
                    );
                    DialogFilter::DialogFilterChatlist(filter)
                }
                _ => {
                    return Err(MtprotoError::Message(format!(
                        "unknown folder {folder_id} filter"
                    )));
                }
            };
            write_filter(state, folder_id, updated, "folder fields restore")
        })
    })
}

fn folder_flags(
    mut flags: u32,
    color: bool,
    emoticon: bool,
    title_noanimate: bool,
    color_flag: u32,
    emoticon_flag: u32,
    title_noanimate_flag: u32,
) -> u32 {
    for (set, flag) in [
        (color, color_flag),
        (emoticon, emoticon_flag),
        (title_noanimate, title_noanimate_flag),
    ] {
        if set {
            flags |= flag;
        } else {
            flags &= !flag;
        }
    }
    flags
}
