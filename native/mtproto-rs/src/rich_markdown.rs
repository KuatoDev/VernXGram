use mono_proto::latest::api::{
    InputRichMessage, InputRichMessageMarkdownConstructor, PageBlock, PageListItem, PageTableCell,
    PageTableRow, RichMessage, RichText,
};
use mono_proto_types::peers::vector_boxed_items;

use crate::MtprotoError;

pub(crate) fn markdown_document(markdown: &str) -> InputRichMessage {
    InputRichMessage::InputRichMessageMarkdown(InputRichMessageMarkdownConstructor {
        flags: 0,
        rtl: None,
        noautolink: None,
        markdown: markdown.to_string(),
        files: None,
    })
}

/// Rebuild editable markdown from a fetched rich document. Blocks or inline
/// nodes that markdown cannot represent fail by name instead of being dropped,
/// so an edit never silently loses part of the original message.
pub(crate) fn document_to_markdown(document: &RichMessage) -> Result<String, MtprotoError> {
    let RichMessage::RichMessage(body) = document;
    if body.part.is_some() {
        return Err(MtprotoError::Message(
            "rich document is only partially loaded".into(),
        ));
    }
    if body.rtl.is_some() {
        return Err(unsupported("rtl document"));
    }
    if vector_boxed_items(&body.photos).next().is_some()
        || vector_boxed_items(&body.documents).next().is_some()
    {
        return Err(unsupported("media document"));
    }
    blocks_to_markdown(vector_boxed_items(&body.blocks))
}

fn blocks_to_markdown<'a>(
    blocks: impl Iterator<Item = &'a PageBlock>,
) -> Result<String, MtprotoError> {
    let mut parts: Vec<String> = Vec::new();
    for block in blocks {
        parts.push(block_to_markdown(block)?);
    }
    Ok(parts
        .into_iter()
        .filter(|part| !part.is_empty())
        .collect::<Vec<_>>()
        .join("\n\n"))
}

fn unsupported(kind: &str) -> MtprotoError {
    MtprotoError::Message(format!(
        "rich document contains a {kind} block that cannot be edited as markdown"
    ))
}

fn inline_unsupported(kind: &str) -> MtprotoError {
    MtprotoError::Message(format!(
        "rich document contains a {kind} that cannot be edited as markdown"
    ))
}

fn block_to_markdown(block: &PageBlock) -> Result<String, MtprotoError> {
    match block {
        PageBlock::PageBlockTitle(_) => Err(unsupported("title")),
        PageBlock::PageBlockSubtitle(_) => Err(unsupported("subtitle")),
        PageBlock::PageBlockHeader(_) => Err(unsupported("header")),
        PageBlock::PageBlockSubheader(_) => Err(unsupported("subheader")),
        PageBlock::PageBlockKicker(_) => Err(unsupported("kicker")),
        PageBlock::PageBlockParagraph(body) => inline(&body.text),
        PageBlock::PageBlockHeading1(body) => Ok(format!("# {}", inline(&body.text)?)),
        PageBlock::PageBlockHeading2(body) => Ok(format!("## {}", inline(&body.text)?)),
        PageBlock::PageBlockHeading3(body) => Ok(format!("### {}", inline(&body.text)?)),
        PageBlock::PageBlockHeading4(body) => Ok(format!("#### {}", inline(&body.text)?)),
        PageBlock::PageBlockHeading5(body) => Ok(format!("##### {}", inline(&body.text)?)),
        PageBlock::PageBlockHeading6(body) => Ok(format!("###### {}", inline(&body.text)?)),
        PageBlock::PageBlockFooter(_) => Err(unsupported("footer")),
        PageBlock::PageBlockPreformatted(body) => {
            let code = inline_plain(&body.text)?;
            if body.language.contains(char::is_whitespace) || code.contains("```") {
                return Err(unsupported("preformatted"));
            }
            Ok(format!("```{}\n{}\n```", body.language, code))
        }
        PageBlock::PageBlockDivider(_) => Ok("---".to_string()),
        PageBlock::PageBlockAnchor(_) => Err(unsupported("anchor")),
        PageBlock::PageBlockMath(body) => {
            if body.source.contains("$$") {
                return Err(unsupported("math"));
            }
            Ok(format!("$$\n{}\n$$", body.source))
        }
        PageBlock::PageBlockBlockquote(body) => {
            if !inline(&body.caption)?.is_empty() {
                return Err(unsupported("blockquote caption"));
            }
            Ok(quote_lines(&inline(&body.text)?))
        }
        PageBlock::PageBlockBlockquoteBlocks(body) => {
            if !inline(&body.caption)?.is_empty() {
                return Err(unsupported("blockquote caption"));
            }
            let inner = blocks_to_markdown(vector_boxed_items(&body.blocks))?;
            Ok(quote_lines(&inner))
        }
        PageBlock::PageBlockPullquote(_) => Err(unsupported("pullquote")),
        PageBlock::PageBlockList(body) => {
            let mut lines = Vec::new();
            for item in vector_boxed_items(&body.items) {
                lines.push(list_item(item, "-")?);
            }
            Ok(lines.join("\n"))
        }
        PageBlock::PageBlockOrderedList(body) => {
            if body.type_.is_some() {
                return Err(unsupported("ordered list type"));
            }
            let start = body.start.unwrap_or(1);
            let mut lines = Vec::new();
            for (index, item) in vector_boxed_items(&body.items).enumerate() {
                let number = if body.reversed.is_some() {
                    start - index as i32
                } else {
                    start + index as i32
                };
                lines.push(ordered_item(item, number)?);
            }
            Ok(lines.join("\n"))
        }
        PageBlock::PageBlockDetails(body) => {
            if inline(&body.title)?.contains('\n') {
                return Err(unsupported("details title"));
            }
            let inner = blocks_to_markdown(vector_boxed_items(&body.blocks))?;
            Ok(format!(
                "<details{}>\n<summary>{}</summary>\n\n{}\n\n</details>",
                if body.open.is_some() { " open" } else { "" },
                inline(&body.title)?,
                inner
            ))
        }
        PageBlock::PageBlockTable(body) => table_to_markdown(body),
        PageBlock::PageBlockAuthorDate(_) => Err(unsupported("author/date")),
        PageBlock::PageBlockPhoto(_) => Err(unsupported("photo")),
        PageBlock::PageBlockVideo(_) => Err(unsupported("video")),
        PageBlock::PageBlockCover(_) => Err(unsupported("cover")),
        PageBlock::PageBlockEmbed(_) => Err(unsupported("embed")),
        PageBlock::PageBlockEmbedPost(_) => Err(unsupported("embedded post")),
        PageBlock::PageBlockCollage(_) => Err(unsupported("collage")),
        PageBlock::PageBlockSlideshow(_) => Err(unsupported("slideshow")),
        PageBlock::PageBlockChannel(_) => Err(unsupported("channel")),
        PageBlock::PageBlockAudio(_) => Err(unsupported("audio")),
        PageBlock::PageBlockDocument(_) => Err(unsupported("document")),
        PageBlock::PageBlockMap(_) => Err(unsupported("map")),
        PageBlock::InputPageBlockMap(_) => Err(unsupported("map")),
        PageBlock::PageBlockRelatedArticles(_) => Err(unsupported("related articles")),
        PageBlock::PageBlockButtonRow(_) => Err(unsupported("button row")),
        PageBlock::PageBlockThinking(_) => Err(unsupported("thinking")),
        PageBlock::PageBlockUnsupported(_) => Err(unsupported("unsupported")),
    }
}

fn quote_lines(text: &str) -> String {
    text.lines()
        .map(|line| {
            if line.is_empty() {
                ">".to_string()
            } else {
                format!("> {line}")
            }
        })
        .collect::<Vec<_>>()
        .join("\n")
}

fn list_item(item: &PageListItem, marker: &str) -> Result<String, MtprotoError> {
    match item {
        PageListItem::PageListItemText(body) => {
            let checkbox = if body.checkbox.is_some() {
                if body.checked.is_some() {
                    "[x] "
                } else {
                    "[ ] "
                }
            } else {
                ""
            };
            Ok(format!("{marker} {checkbox}{}", inline(&body.text)?))
        }
        PageListItem::PageListItemBlocks(body) => {
            let checkbox = if body.checkbox.is_some() {
                if body.checked.is_some() {
                    "[x] "
                } else {
                    "[ ] "
                }
            } else {
                ""
            };
            let inner = blocks_to_markdown(vector_boxed_items(&body.blocks))?;
            let mut lines = inner.lines();
            let first = lines.next().unwrap_or_default();
            let mut out = format!("{marker} {checkbox}{first}");
            for line in lines {
                out.push_str(&format!("\n  {line}"));
            }
            Ok(out)
        }
    }
}

fn ordered_item(
    item: &mono_proto::latest::api::PageListOrderedItem,
    number: i32,
) -> Result<String, MtprotoError> {
    use mono_proto::latest::api::PageListOrderedItem;
    match item {
        PageListOrderedItem::PageListOrderedItemText(body) => {
            if body.num.is_some() || body.value.is_some() || body.type_.is_some() {
                return Err(unsupported("ordered list item"));
            }
            let checkbox = if body.checkbox.is_some() {
                if body.checked.is_some() {
                    "[x] "
                } else {
                    "[ ] "
                }
            } else {
                ""
            };
            Ok(format!("{number}. {checkbox}{}", inline(&body.text)?))
        }
        PageListOrderedItem::PageListOrderedItemBlocks(body) => {
            if body.num.is_some() || body.value.is_some() || body.type_.is_some() {
                return Err(unsupported("ordered list item"));
            }
            let checkbox = if body.checkbox.is_some() {
                if body.checked.is_some() {
                    "[x] "
                } else {
                    "[ ] "
                }
            } else {
                ""
            };
            let inner = blocks_to_markdown(vector_boxed_items(&body.blocks))?;
            let mut lines = inner.lines();
            let first = lines.next().unwrap_or_default();
            let mut out = format!("{number}. {checkbox}{first}");
            for line in lines {
                out.push_str(&format!("\n   {line}"));
            }
            Ok(out)
        }
    }
}

fn table_to_markdown(
    body: &mono_proto::latest::api::PageBlockTableConstructor,
) -> Result<String, MtprotoError> {
    if body.bordered.is_some() || body.striped.is_some() || body.compact.is_some() {
        return Err(unsupported("styled table"));
    }
    let title = inline(&body.title)?;
    if !title.is_empty() {
        return Err(unsupported("titled table"));
    }
    let mut rows: Vec<Vec<String>> = Vec::new();
    for row in vector_boxed_items(&body.rows) {
        let PageTableRow::PageTableRow(row) = row;
        let mut cells = Vec::new();
        for cell in vector_boxed_items(&row.cells) {
            cells.push(table_cell(cell)?);
        }
        rows.push(cells);
    }
    if rows.is_empty() {
        return Err(unsupported("empty table"));
    }
    let width = rows[0].len();
    if width == 0 || rows.iter().any(|row| row.len() != width) {
        return Err(unsupported("ragged table"));
    }
    let mut lines = Vec::new();
    for (index, row) in rows.iter().enumerate() {
        lines.push(format!("| {} |", row.join(" | ")));
        if index == 0 {
            lines.push(format!("|{}|", " --- |".repeat(width)));
        }
    }
    Ok(lines.join("\n"))
}

fn table_cell(cell: &PageTableCell) -> Result<String, MtprotoError> {
    let PageTableCell::PageTableCell(body) = cell;
    if body.header.is_some()
        || body.align_center.is_some()
        || body.align_right.is_some()
        || body.valign_middle.is_some()
        || body.valign_bottom.is_some()
        || body.colspan.is_some()
        || body.rowspan.is_some()
    {
        return Err(unsupported("styled table cell"));
    }
    match &body.text {
        Some(text) => {
            let rendered = inline(text)?;
            if rendered.contains('\n') {
                return Err(unsupported("multiline table cell"));
            }
            Ok(rendered)
        }
        None => Ok(String::new()),
    }
}

fn inline_plain(text: &RichText) -> Result<String, MtprotoError> {
    match text {
        RichText::TextEmpty(_) => Ok(String::new()),
        RichText::TextPlain(body) => Ok(body.text.clone()),
        RichText::TextConcat(body) => {
            let mut out = String::new();
            for part in vector_boxed_items(&body.texts) {
                out.push_str(&inline_plain(part)?);
            }
            Ok(out)
        }
        _ => Err(MtprotoError::Message(
            "rich document contains formatted code that cannot be edited as markdown".into(),
        )),
    }
}

fn inline(text: &RichText) -> Result<String, MtprotoError> {
    match text {
        RichText::TextEmpty(_) => Ok(String::new()),
        RichText::TextPlain(body) => Ok(escape_markdown(&body.text)),
        RichText::TextConcat(body) => {
            let mut out = String::new();
            for part in vector_boxed_items(&body.texts) {
                out.push_str(&inline(part)?);
            }
            Ok(out)
        }
        RichText::TextBold(body) => Ok(format!("**{}**", inline(&body.text)?)),
        RichText::TextItalic(body) => Ok(format!("*{}*", inline(&body.text)?)),
        RichText::TextUnderline(body) => Ok(format!("<u>{}</u>", inline(&body.text)?)),
        RichText::TextStrike(body) => Ok(format!("~~{}~~", inline(&body.text)?)),
        RichText::TextFixed(body) => {
            let code = inline_plain(&body.text)?;
            if code.contains('`') {
                return Err(inline_unsupported("fixed text"));
            }
            Ok(format!("`{code}`"))
        }
        RichText::TextSpoiler(body) => Ok(format!("||{}||", inline(&body.text)?)),
        RichText::TextMarked(body) => Ok(format!("=={}==", inline(&body.text)?)),
        RichText::TextSubscript(body) => Ok(format!("<sub>{}</sub>", inline(&body.text)?)),
        RichText::TextSuperscript(body) => Ok(format!("<sup>{}</sup>", inline(&body.text)?)),
        RichText::TextUrl(body) => {
            if body.webpage_id != 0 || body.url.contains([' ', ')']) {
                return Err(inline_unsupported("link"));
            }
            Ok(format!("[{}]({})", inline(&body.text)?, body.url))
        }
        RichText::TextEmail(body) => {
            if body.email.contains([' ', ')']) {
                return Err(inline_unsupported("email link"));
            }
            Ok(format!("[{}](mailto:{})", inline(&body.text)?, body.email))
        }
        RichText::TextPhone(body) => {
            if body.phone.contains([' ', ')']) {
                return Err(inline_unsupported("phone link"));
            }
            Ok(format!("[{}](tel:{})", inline(&body.text)?, body.phone))
        }
        RichText::TextMath(body) => {
            if body.source.contains('$') {
                return Err(inline_unsupported("math"));
            }
            Ok(format!("${}$", body.source))
        }
        RichText::TextCustomEmoji(_) => Err(inline_unsupported("custom emoji")),
        RichText::TextMentionName(_) => Err(inline_unsupported("mention")),
        RichText::TextAutoUrl(body) => inline(&body.text),
        RichText::TextAutoEmail(body) => inline(&body.text),
        RichText::TextAutoPhone(body) => inline(&body.text),
        RichText::TextHashtag(body) => inline(&body.text),
        RichText::TextCashtag(body) => inline(&body.text),
        RichText::TextBotCommand(body) => inline(&body.text),
        RichText::TextMention(body) => inline(&body.text),
        RichText::TextBankCard(body) => inline(&body.text),
        RichText::TextTonAddress(body) => inline(&body.text),
        RichText::TextAnchor(_) => Err(inline_unsupported("anchor")),
        RichText::TextImage(_) => Err(MtprotoError::Message(
            "rich document contains an inline image that cannot be edited as markdown".into(),
        )),
        RichText::TextButton(_) => Err(MtprotoError::Message(
            "rich document contains a button that cannot be edited as markdown".into(),
        )),
        RichText::TextDate(_) => Err(MtprotoError::Message(
            "rich document contains a date that cannot be edited as markdown".into(),
        )),
        RichText::TextDiff(_) => Err(MtprotoError::Message(
            "rich document contains a diff that cannot be edited as markdown".into(),
        )),
    }
}

fn escape_markdown(text: &str) -> String {
    text.split('\n')
        .map(escape_markdown_line)
        .collect::<Vec<_>>()
        .join("\n")
}

fn escape_markdown_line(line: &str) -> String {
    let mut out = String::with_capacity(line.len());
    let bytes = line.as_bytes();
    let ordered_marker = {
        let digits = bytes.iter().take_while(|b| b.is_ascii_digit()).count();
        digits > 0
            && bytes
                .get(digits)
                .map_or(false, |b| *b == b'.' || *b == b')')
            && bytes
                .get(digits + 1)
                .map_or(true, |b| *b == b' ' || *b == b'\t')
    };
    for (index, ch) in line.char_indices() {
        let line_start_marker = index == 0 && matches!(ch, '#' | '-' | '+' | '=');
        let ordered_dot = ordered_marker && matches!(ch, '.' | ')') && index > 0
            && line[..index].bytes().all(|b| b.is_ascii_digit());
        if line_start_marker
            || ordered_dot
            || matches!(ch, '\\' | '`' | '*' | '_' | '[' | ']' | '~' | '|' | '<' | '>')
        {
            out.push('\\');
        }
        out.push(ch);
    }
    out
}
