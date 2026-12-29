//! Chat-theme catalog.
//!
//! `account.getChatThemes` returns `account.Themes`
//! (`account.themes#9a3d8c6d`), the emoticon `Theme` list; the unique-gift
//! catalog is the separate `account.getUniqueGiftChatThemes`, which returns
//! `account.ChatThemes`. The vendored `get_chat_themes` decodes the first
//! method's response as `account.ChatThemes`, so every call fails with
//! `Unknown constructor 0x9a3d8c6d at byte 0`. This lives in the app layer,
//! like `bot_menu`, until the vendored client is corrected.
//! https://core.telegram.org/method/account.getChatThemes
//! https://core.telegram.org/method/account.getUniqueGiftChatThemes

use std::collections::HashSet;

use mono_proto::latest::api::{
    AccountChatThemes, AccountGetChatThemesRequest, AccountGetUniqueGiftChatThemesRequest,
    AccountThemes, ChatTheme, StarGift, Theme,
};
use mono_proto_client::access::{ensure_ready, with_client_mut};
use mono_proto_client::session::call_with_migrate;
use mono_proto_runtime::api_invoke::invoke_api;
use mono_proto_types::peers::vector_boxed_items;

use crate::{ChatThemeDto, MtprotoError};

fn emoticon_dto(emoticon: &str) -> Option<ChatThemeDto> {
    let emoticon = emoticon.trim();
    if emoticon.is_empty() {
        return None;
    }
    Some(ChatThemeDto {
        emoticon: Some(emoticon.to_owned()),
        gift_slug: None,
        gift_title: None,
    })
}

/// Append `dto` unless an entry with the same emoticon or gift slug is
/// already present; the two catalogs can overlap on emoticon themes.
fn push_unique(rows: &mut Vec<ChatThemeDto>, dto: ChatThemeDto) {
    let duplicate = rows.iter().any(|row| {
        (dto.emoticon.is_some() && row.emoticon == dto.emoticon)
            || (dto.gift_slug.is_some() && row.gift_slug == dto.gift_slug)
    });
    if !duplicate {
        rows.push(dto);
    }
}

pub fn get_chat_themes(handle: u64) -> Result<Vec<ChatThemeDto>, MtprotoError> {
    with_client_mut(handle, |state| {
        ensure_ready(state)?;
        let mut rows: Vec<ChatThemeDto> = Vec::new();

        let result: AccountThemes = call_with_migrate(state, |state| {
            invoke_api(
                &mut state.snapshot,
                state.api_id,
                AccountGetChatThemesRequest { hash: 0 },
            )
        })?;
        match result {
            AccountThemes::AccountThemes(themes) => {
                for theme in vector_boxed_items(&themes.themes) {
                    let Theme::Theme(theme) = theme;
                    if let Some(dto) = theme.emoticon.as_deref().and_then(emoticon_dto) {
                        push_unique(&mut rows, dto);
                    }
                }
            }
            AccountThemes::AccountThemesNotModified(_) => {
                return Err(MtprotoError::Message(
                    "FAILED: account.getChatThemes returned themesNotModified for hash 0".into(),
                ));
            }
        }

        let mut offset = String::new();
        let mut seen_offsets: HashSet<String> = HashSet::new();
        loop {
            if !seen_offsets.insert(offset.clone()) {
                return Err(MtprotoError::Message(format!(
                    "FAILED: account.getUniqueGiftChatThemes pagination repeated offset \
                     ({rows} chat themes loaded)",
                    rows = rows.len(),
                )));
            }
            let page_offset = offset.clone();
            let result: AccountChatThemes = call_with_migrate(state, |state| {
                invoke_api(
                    &mut state.snapshot,
                    state.api_id,
                    AccountGetUniqueGiftChatThemesRequest {
                        offset: page_offset.clone(),
                        limit: 100,
                        hash: 0,
                    },
                )
            })?;
            let themes = match result {
                AccountChatThemes::AccountChatThemes(themes) => themes,
                AccountChatThemes::AccountChatThemesNotModified(_) => {
                    return Err(MtprotoError::Message(
                        "FAILED: account.getUniqueGiftChatThemes returned \
                         chatThemesNotModified for hash 0"
                            .into(),
                    ));
                }
            };
            for theme in vector_boxed_items(&themes.themes) {
                match theme {
                    ChatTheme::ChatTheme(theme) => {
                        if let Some(dto) = emoticon_dto(&theme.emoticon) {
                            push_unique(&mut rows, dto);
                        }
                    }
                    ChatTheme::ChatThemeUniqueGift(theme) => {
                        let (slug, title) = match theme.gift.as_ref() {
                            StarGift::StarGiftUnique(gift) => {
                                (Some(gift.slug.clone()), Some(gift.title.clone()))
                            }
                            _ => (None, None),
                        };
                        push_unique(
                            &mut rows,
                            ChatThemeDto {
                                emoticon: None,
                                gift_slug: slug,
                                gift_title: title,
                            },
                        );
                    }
                }
            }
            match themes.next_offset {
                Some(next) if !next.is_empty() => offset = next,
                _ => break,
            }
        }

        Ok(rows)
    })
}

#[cfg(test)]
#[path = "../tests/unit/chat_themes_tests.rs"]
mod tests;
