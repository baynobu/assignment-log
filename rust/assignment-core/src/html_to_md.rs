#![forbid(unsafe_code)]

use crate::envelope::{decode_request, encode_result, CoreError};
use serde::{Deserialize, Serialize};

const DEFAULT_MAX_CHARS: usize = 80_000;
const MIN_MAX_CHARS: usize = 500;
const MAX_ALLOWED_CHARS: usize = 500_000;
const MIN_MAIN_REGION_CHARS: usize = 80;
const TRUNCATION_NOTICE: &str = "\n\n*(Konten dipotong karena melebihi batas karakter)*";

fn default_max_chars() -> usize {
    DEFAULT_MAX_CHARS
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HtmlToMarkdownRequest {
    pub html: String,
    #[serde(default)]
    pub source_url: Option<String>,
    #[serde(default = "default_max_chars")]
    pub max_chars: usize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HtmlToMarkdownResponse {
    pub title: String,
    pub markdown: String,
    pub char_count: usize,
    pub looks_like_empty_js_page: bool,
}

struct ParsedStartTag {
    name: String,
    attrs: Vec<(String, String)>,
    self_closing: bool,
    next_pos: usize,
}

#[derive(Debug, Clone)]
enum Token {
    Text(String),
    StartTag {
        name: String,
        attrs: Vec<(String, String)>,
        self_closing: bool,
    },
    EndTag {
        name: String,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum ListKind {
    Unordered,
    Ordered(usize),
}

#[derive(Debug, Clone)]
struct LinkState {
    href: Option<String>,
    buffer: String,
}

#[derive(Debug, Clone)]
struct TableState {
    rows: Vec<Vec<String>>,
    current_row: Vec<String>,
    current_cell: Option<String>,
}

pub fn convert_html_to_markdown(
    req: &HtmlToMarkdownRequest,
) -> Result<HtmlToMarkdownResponse, CoreError> {
    if req.html.trim().is_empty() {
        return Err(CoreError::invalid_input("HTML input tidak boleh kosong"));
    }
    if req.max_chars < MIN_MAX_CHARS || req.max_chars > MAX_ALLOWED_CHARS {
        return Err(CoreError::out_of_range(format!(
            "maxChars harus antara {MIN_MAX_CHARS}..={MAX_ALLOWED_CHARS}"
        )));
    }

    let tokens = tokenize_html(&req.html);
    let has_script_tag = tokens.iter().any(|t| {
        matches!(
            t,
            Token::StartTag { name, .. } if name == "script"
        )
    });

    let doc_title = extract_title_tag(&tokens);
    let scoped_tokens = select_content_scope(&tokens);
    let base_url = req
        .source_url
        .as_deref()
        .map(str::trim)
        .filter(|u| !u.is_empty());

    let (raw_markdown, first_h1) = render_tokens_to_markdown(scoped_tokens, base_url);
    let cleaned_markdown = normalize_markdown(&raw_markdown);

    let title = doc_title
        .filter(|s| !s.is_empty())
        .or_else(|| first_h1.filter(|s| !s.is_empty()))
        .or_else(|| base_url.and_then(derive_title_from_url))
        .unwrap_or_else(|| "Materi Web".to_string());

    let looks_like_empty_js_page =
        detect_empty_js_page(&cleaned_markdown, has_script_tag, &req.html);

    let final_markdown = truncate_markdown(&cleaned_markdown, req.max_chars);
    let char_count = final_markdown.chars().count();

    Ok(HtmlToMarkdownResponse {
        title,
        markdown: final_markdown,
        char_count,
        looks_like_empty_js_page,
    })
}

pub fn convert_html_to_markdown_json(request_json: &str) -> String {
    let result = decode_request::<HtmlToMarkdownRequest>(request_json)
        .and_then(|req| convert_html_to_markdown(&req));
    encode_result(result)
}

fn is_void_tag(tag: &str) -> bool {
    matches!(
        tag,
        "area"
            | "base"
            | "br"
            | "col"
            | "embed"
            | "hr"
            | "img"
            | "input"
            | "link"
            | "meta"
            | "param"
            | "source"
            | "track"
            | "wbr"
    )
}

fn is_raw_text_tag(tag: &str) -> bool {
    matches!(tag, "script" | "style" | "noscript" | "template")
}

fn is_ignored_block_tag(tag: &str) -> bool {
    matches!(
        tag,
        "script"
            | "style"
            | "noscript"
            | "template"
            | "svg"
            | "iframe"
            | "nav"
            | "footer"
            | "aside"
            | "form"
            | "button"
            | "select"
            | "textarea"
            | "canvas"
            | "audio"
            | "video"
            | "dialog"
            | "head"
    )
}

fn has_noise_marker(tag: &str, attrs: &[(String, String)]) -> bool {
    if matches!(tag, "html" | "body" | "main" | "article") {
        return false;
    }
    for (k, v) in attrs {
        let val = v.to_ascii_lowercase();
        if k == "aria-hidden" && val == "true" {
            return true;
        }
        if k == "hidden" {
            return true;
        }
        if k == "role"
            && matches!(
                val.as_str(),
                "navigation" | "banner" | "contentinfo" | "complementary" | "search" | "dialog"
            )
        {
            return true;
        }
        if k == "class" || k == "id" {
            for token in val.split(|c: char| !c.is_ascii_alphanumeric() && c != '-' && c != '_') {
                if matches!(
                    token,
                    "sidebar"
                        | "side-bar"
                        | "navbar"
                        | "nav-bar"
                        | "nav-menu"
                        | "navigation"
                        | "breadcrumb"
                        | "breadcrumbs"
                        | "cookie-banner"
                        | "cookie-consent"
                        | "site-footer"
                        | "page-footer"
                        | "site-header"
                        | "page-nav"
                        | "toc-sidebar"
                        | "table-of-contents"
                        | "sr-only"
                        | "visually-hidden"
                ) {
                    return true;
                }
            }
        }
    }
    false
}

fn tokenize_html(input: &str) -> Vec<Token> {
    let bytes = input.as_bytes();
    let len = bytes.len();
    let mut pos = 0usize;
    let mut tokens = Vec::new();

    while pos < len {
        if bytes[pos] == b'<' {
            // HTML comment: <!-- ... -->
            if input[pos..].starts_with("<!--") {
                if let Some(end_rel) = input[pos + 4..].find("-->") {
                    pos = pos + 4 + end_rel + 3;
                } else {
                    break;
                }
                continue;
            }
            // Doctype / CDATA / processing instruction: <! ... > or <? ... >
            if pos + 1 < len && (bytes[pos + 1] == b'!' || bytes[pos + 1] == b'?') {
                if let Some(end_rel) = input[pos + 1..].find('>') {
                    pos = pos + 1 + end_rel + 1;
                } else {
                    break;
                }
                continue;
            }

            // End tag: </tag>
            if pos + 1 < len && bytes[pos + 1] == b'/' {
                if let Some(end_rel) = input[pos + 2..].find('>') {
                    let raw = input[pos + 2..pos + 2 + end_rel].trim();
                    let name = raw
                        .split_whitespace()
                        .next()
                        .unwrap_or("")
                        .to_ascii_lowercase();
                    if !name.is_empty() {
                        tokens.push(Token::EndTag { name });
                    }
                    pos = pos + 2 + end_rel + 1;
                    continue;
                }
            }

            // Start tag: <tag attr="val" ...>
            if let Some(parsed) = parse_start_tag(input, pos) {
                let raw_text = is_raw_text_tag(&parsed.name) && !parsed.self_closing;
                let tag_name = parsed.name;
                tokens.push(Token::StartTag {
                    name: tag_name.clone(),
                    attrs: parsed.attrs,
                    self_closing: parsed.self_closing || is_void_tag(&tag_name),
                });
                pos = parsed.next_pos;

                if raw_text {
                    let close_needle = format!("</{tag_name}");
                    if let Some(found_offset) =
                        find_ascii_case_insensitive(&input[pos..], &close_needle)
                    {
                        let close_start = pos + found_offset;
                        if let Some(gt_rel) = input[close_start..].find('>') {
                            tokens.push(Token::EndTag { name: tag_name });
                            pos = close_start + gt_rel + 1;
                        } else {
                            pos = len;
                        }
                    } else {
                        pos = len;
                    }
                }
                continue;
            }

            // Stray '<' character treated as text
            tokens.push(Token::Text("<".to_string()));
            pos += 1;
        } else {
            let start = pos;
            while pos < len && bytes[pos] != b'<' {
                pos += 1;
            }
            if pos > start {
                tokens.push(Token::Text(input[start..pos].to_string()));
            }
        }
    }

    tokens
}

fn find_ascii_case_insensitive(haystack: &str, needle_lower: &str) -> Option<usize> {
    let h = haystack.as_bytes();
    let n = needle_lower.as_bytes();
    if n.is_empty() || n.len() > h.len() {
        return None;
    }
    let last = h.len() - n.len();
    for i in 0..=last {
        if h[i..i + n.len()]
            .iter()
            .zip(n.iter())
            .all(|(hb, nb)| hb.to_ascii_lowercase() == *nb)
        {
            return Some(i);
        }
    }
    None
}

fn parse_start_tag(input: &str, start: usize) -> Option<ParsedStartTag> {
    let bytes = input.as_bytes();
    let len = bytes.len();
    let mut i = start + 1;
    if i >= len || !bytes[i].is_ascii_alphabetic() {
        return None;
    }

    let name_start = i;
    while i < len && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'-' || bytes[i] == b':') {
        i += 1;
    }
    let name = input[name_start..i].to_ascii_lowercase();
    let mut attrs = Vec::new();
    let mut self_closing = false;

    while i < len {
        while i < len && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i >= len {
            return None;
        }
        if bytes[i] == b'>' {
            return Some(ParsedStartTag {
                name,
                attrs,
                self_closing,
                next_pos: i + 1,
            });
        }
        if bytes[i] == b'/' {
            if i + 1 < len && bytes[i + 1] == b'>' {
                self_closing = true;
                return Some(ParsedStartTag {
                    name,
                    attrs,
                    self_closing,
                    next_pos: i + 2,
                });
            }
            i += 1;
            continue;
        }

        // Attribute name
        let attr_start = i;
        while i < len
            && !bytes[i].is_ascii_whitespace()
            && bytes[i] != b'='
            && bytes[i] != b'>'
            && bytes[i] != b'/'
        {
            i += 1;
        }
        if i == attr_start {
            i += 1;
            continue;
        }
        let attr_name = input[attr_start..i].to_ascii_lowercase();

        while i < len && bytes[i].is_ascii_whitespace() {
            i += 1;
        }

        let attr_val = if i < len && bytes[i] == b'=' {
            i += 1;
            while i < len && bytes[i].is_ascii_whitespace() {
                i += 1;
            }
            if i < len && (bytes[i] == b'"' || bytes[i] == b'\'') {
                let quote = bytes[i];
                i += 1;
                let val_start = i;
                while i < len && bytes[i] != quote {
                    i += 1;
                }
                let raw_val = &input[val_start..i];
                if i < len {
                    i += 1;
                }
                decode_html_entities(raw_val)
            } else {
                let val_start = i;
                while i < len
                    && !bytes[i].is_ascii_whitespace()
                    && bytes[i] != b'>'
                    && !(bytes[i] == b'/' && i + 1 < len && bytes[i + 1] == b'>')
                {
                    i += 1;
                }
                decode_html_entities(&input[val_start..i])
            }
        } else {
            String::new()
        };

        attrs.push((attr_name, attr_val));
    }

    None
}

fn extract_title_tag(tokens: &[Token]) -> Option<String> {
    let mut in_title = false;
    let mut buf = String::new();
    for token in tokens {
        match token {
            Token::StartTag {
                name,
                self_closing: false,
                ..
            } if name == "title" => {
                in_title = true;
            }
            Token::EndTag { name } if name == "title" && in_title => {
                break;
            }
            Token::Text(t) if in_title => {
                buf.push_str(t);
            }
            _ => {}
        }
    }
    let decoded = decode_html_entities(&buf);
    let collapsed = collapse_inline_whitespace(&decoded);
    let trimmed = collapsed.trim().to_string();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed)
    }
}

fn select_content_scope(tokens: &[Token]) -> &[Token] {
    if let Some(slice) = find_best_region(tokens, "main") {
        if estimate_visible_chars(slice) >= MIN_MAIN_REGION_CHARS {
            return slice;
        }
    }
    if let Some(slice) = find_best_region(tokens, "article") {
        if estimate_visible_chars(slice) >= MIN_MAIN_REGION_CHARS {
            return slice;
        }
    }
    if let Some(slice) = find_best_region(tokens, "body") {
        return slice;
    }
    tokens
}

fn find_best_region<'a>(tokens: &'a [Token], target_tag: &str) -> Option<&'a [Token]> {
    let mut best: Option<(&'a [Token], usize)> = None;
    let mut i = 0usize;
    while i < tokens.len() {
        if let Token::StartTag {
            name,
            self_closing: false,
            ..
        } = &tokens[i]
        {
            if name == target_tag {
                let start = i + 1;
                let mut depth = 1usize;
                let mut j = start;
                while j < tokens.len() && depth > 0 {
                    match &tokens[j] {
                        Token::StartTag {
                            name: inner,
                            self_closing: false,
                            ..
                        } if inner == target_tag => depth += 1,
                        Token::EndTag { name: inner } if inner == target_tag => depth -= 1,
                        _ => {}
                    }
                    if depth > 0 {
                        j += 1;
                    }
                }
                let slice = &tokens[start..j];
                let score = estimate_visible_chars(slice);
                if best.is_none_or(|(_, best_score)| score > best_score) {
                    best = Some((slice, score));
                }
                i = j + 1;
                continue;
            }
        }
        i += 1;
    }
    best.map(|(slice, _)| slice)
}

fn estimate_visible_chars(tokens: &[Token]) -> usize {
    let mut skip_stack: Vec<String> = Vec::new();
    let mut count = 0usize;
    for token in tokens {
        match token {
            Token::StartTag {
                name,
                attrs,
                self_closing,
            } => {
                if !self_closing
                    && (!skip_stack.is_empty()
                        || is_ignored_block_tag(name)
                        || has_noise_marker(name, attrs))
                {
                    skip_stack.push(name.clone());
                }
            }
            Token::EndTag { name } => {
                if let Some(pos) = skip_stack.iter().rposition(|t| t == name) {
                    skip_stack.truncate(pos);
                }
            }
            Token::Text(t) if skip_stack.is_empty() => {
                count += t.chars().filter(|c| !c.is_whitespace()).count();
            }
            _ => {}
        }
    }
    count
}

fn render_tokens_to_markdown(tokens: &[Token], base_url: Option<&str>) -> (String, Option<String>) {
    let mut out = String::new();
    let mut skip_stack: Vec<String> = Vec::new();
    let mut list_stack: Vec<ListKind> = Vec::new();
    let mut blockquote_depth = 0usize;
    let mut in_pre = false;
    let mut pre_lang = String::new();
    let mut pre_buf = String::new();
    let mut in_inline_code = false;
    let mut in_heading: Option<usize> = None;
    let mut heading_buf = String::new();
    let mut first_h1: Option<String> = None;
    let mut active_link: Option<LinkState> = None;
    let mut active_table: Option<TableState> = None;
    let mut bold_depth = 0usize;
    let mut italic_depth = 0usize;
    let mut strike_depth = 0usize;

    for token in tokens {
        match token {
            Token::StartTag {
                name,
                attrs,
                self_closing,
            } => {
                if !skip_stack.is_empty() {
                    if !self_closing {
                        skip_stack.push(name.clone());
                    }
                    continue;
                }

                if is_ignored_block_tag(name) || has_noise_marker(name, attrs) {
                    if !self_closing {
                        skip_stack.push(name.clone());
                    }
                    continue;
                }

                // Skip top-level <header> unless inside an <article> or small section;
                // in GitBook/docs pages, <header> outside main is top nav, while inside <article> it often wraps <h1>.
                if name == "header" && has_attr_containing(attrs, "role", "banner") {
                    if !self_closing {
                        skip_stack.push(name.clone());
                    }
                    continue;
                }

                match name.as_str() {
                    "h1" | "h2" | "h3" | "h4" | "h5" | "h6" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                        let level = name
                            .as_bytes()
                            .get(1)
                            .and_then(|b| (*b as char).to_digit(10))
                            .unwrap_or(2) as usize;
                        in_heading = Some(level);
                        heading_buf.clear();
                    }
                    "pre" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                        in_pre = true;
                        pre_lang = extract_code_lang(attrs).unwrap_or_default();
                        pre_buf.clear();
                    }
                    "code" => {
                        if in_pre {
                            if pre_lang.is_empty() {
                                if let Some(lang) = extract_code_lang(attrs) {
                                    pre_lang = lang;
                                }
                            }
                        } else if !in_inline_code {
                            in_inline_code = true;
                            push_text_target(
                                "`",
                                &mut out,
                                &mut heading_buf,
                                in_heading.is_some(),
                                &mut active_link,
                                &mut active_table,
                            );
                        }
                    }
                    "p" | "section" | "article" | "div" => {
                        if in_heading.is_some() {
                            flush_heading(
                                &mut in_heading,
                                &mut heading_buf,
                                &mut first_h1,
                                &mut out,
                            );
                        }
                        if active_table.is_none() && !in_pre {
                            if name == "p" {
                                ensure_blank_line(&mut out);
                            } else {
                                ensure_newline(&mut out);
                            }
                        }
                    }
                    "br" => {
                        if in_pre {
                            pre_buf.push('\n');
                        } else if let Some(table) = active_table.as_mut() {
                            if let Some(cell) = table.current_cell.as_mut() {
                                cell.push(' ');
                            }
                        } else if in_heading.is_some() {
                            heading_buf.push(' ');
                        } else if let Some(link) = active_link.as_mut() {
                            link.buffer.push(' ');
                        } else {
                            out.push('\n');
                            push_blockquote_prefix(&mut out, blockquote_depth);
                        }
                    }
                    "hr" => {
                        if active_table.is_none() && in_heading.is_none() && !in_pre {
                            ensure_blank_line(&mut out);
                            out.push_str("---\n\n");
                        }
                    }
                    "ul" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                        if list_stack.is_empty() {
                            ensure_blank_line(&mut out);
                        } else {
                            ensure_newline(&mut out);
                        }
                        list_stack.push(ListKind::Unordered);
                    }
                    "ol" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                        if list_stack.is_empty() {
                            ensure_blank_line(&mut out);
                        } else {
                            ensure_newline(&mut out);
                        }
                        list_stack.push(ListKind::Ordered(0));
                    }
                    "li" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                        ensure_newline(&mut out);
                        push_blockquote_prefix(&mut out, blockquote_depth);
                        let indent = list_stack.len().saturating_sub(1) * 2;
                        for _ in 0..indent {
                            out.push(' ');
                        }
                        match list_stack.last_mut() {
                            Some(ListKind::Ordered(counter)) => {
                                *counter += 1;
                                out.push_str(&format!("{}. ", *counter));
                            }
                            _ => {
                                out.push_str("- ");
                            }
                        }
                    }
                    "blockquote" => {
                        ensure_blank_line(&mut out);
                        blockquote_depth += 1;
                        push_blockquote_prefix(&mut out, blockquote_depth);
                    }
                    "strong" | "b" => {
                        if !in_pre && !in_inline_code && bold_depth == 0 {
                            push_text_target(
                                "**",
                                &mut out,
                                &mut heading_buf,
                                in_heading.is_some(),
                                &mut active_link,
                                &mut active_table,
                            );
                        }
                        bold_depth += 1;
                    }
                    "em" | "i" => {
                        if !in_pre && !in_inline_code && italic_depth == 0 {
                            push_text_target(
                                "*",
                                &mut out,
                                &mut heading_buf,
                                in_heading.is_some(),
                                &mut active_link,
                                &mut active_table,
                            );
                        }
                        italic_depth += 1;
                    }
                    "del" | "s" => {
                        if !in_pre && !in_inline_code && strike_depth == 0 {
                            push_text_target(
                                "~~",
                                &mut out,
                                &mut heading_buf,
                                in_heading.is_some(),
                                &mut active_link,
                                &mut active_table,
                            );
                        }
                        strike_depth += 1;
                    }
                    "a" => {
                        if !in_pre && active_link.is_none() {
                            let href =
                                get_attr(attrs, "href").and_then(|h| resolve_url(base_url, h));
                            active_link = Some(LinkState {
                                href,
                                buffer: String::new(),
                            });
                        }
                    }
                    "img" => {
                        if !in_pre {
                            let alt = get_attr(attrs, "alt").unwrap_or("").trim();
                            let src = get_attr(attrs, "src").and_then(|s| resolve_url(base_url, s));
                            if let Some(resolved) = src {
                                if !alt.is_empty() && !resolved.starts_with("data:") {
                                    let snippet = format!("![{alt}]({resolved})");
                                    push_text_target(
                                        &snippet,
                                        &mut out,
                                        &mut heading_buf,
                                        in_heading.is_some(),
                                        &mut active_link,
                                        &mut active_table,
                                    );
                                }
                            }
                        }
                    }
                    "table" => {
                        if active_table.is_none() {
                            ensure_blank_line(&mut out);
                            active_table = Some(TableState {
                                rows: Vec::new(),
                                current_row: Vec::new(),
                                current_cell: None,
                            });
                        }
                    }
                    "tr" => {
                        if let Some(table) = active_table.as_mut() {
                            table.current_row.clear();
                        }
                    }
                    "th" | "td" => {
                        if let Some(table) = active_table.as_mut() {
                            table.current_cell = Some(String::new());
                        }
                    }
                    _ => {}
                }
            }
            Token::EndTag { name } => {
                if !skip_stack.is_empty() {
                    if let Some(pos) = skip_stack.iter().rposition(|t| t == name) {
                        skip_stack.truncate(pos);
                    }
                    continue;
                }

                match name.as_str() {
                    "h1" | "h2" | "h3" | "h4" | "h5" | "h6" => {
                        flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
                    }
                    "pre" => {
                        if in_pre {
                            in_pre = false;
                            let code = pre_buf.trim_matches('\n');
                            let fence = if code.contains("```") { "````" } else { "```" };
                            ensure_blank_line(&mut out);
                            out.push_str(fence);
                            out.push_str(&pre_lang);
                            out.push('\n');
                            out.push_str(code);
                            out.push('\n');
                            out.push_str(fence);
                            out.push_str("\n\n");
                            pre_buf.clear();
                            pre_lang.clear();
                        }
                    }
                    "code" => {
                        if !in_pre && in_inline_code {
                            in_inline_code = false;
                            push_text_target(
                                "`",
                                &mut out,
                                &mut heading_buf,
                                in_heading.is_some(),
                                &mut active_link,
                                &mut active_table,
                            );
                        }
                    }
                    "p" => {
                        if active_table.is_none() && in_heading.is_none() && !in_pre {
                            ensure_blank_line(&mut out);
                        }
                    }
                    "div" | "section" | "article" => {
                        if active_table.is_none() && in_heading.is_none() && !in_pre {
                            ensure_newline(&mut out);
                        }
                    }
                    "ul" | "ol" => {
                        list_stack.pop();
                        if list_stack.is_empty() {
                            ensure_blank_line(&mut out);
                        } else {
                            ensure_newline(&mut out);
                        }
                    }
                    "li" => {
                        ensure_newline(&mut out);
                    }
                    "blockquote" => {
                        blockquote_depth = blockquote_depth.saturating_sub(1);
                        ensure_blank_line(&mut out);
                    }
                    "strong" | "b" => {
                        if bold_depth > 0 {
                            bold_depth -= 1;
                            if bold_depth == 0 && !in_pre && !in_inline_code {
                                push_text_target(
                                    "**",
                                    &mut out,
                                    &mut heading_buf,
                                    in_heading.is_some(),
                                    &mut active_link,
                                    &mut active_table,
                                );
                            }
                        }
                    }
                    "em" | "i" => {
                        if italic_depth > 0 {
                            italic_depth -= 1;
                            if italic_depth == 0 && !in_pre && !in_inline_code {
                                push_text_target(
                                    "*",
                                    &mut out,
                                    &mut heading_buf,
                                    in_heading.is_some(),
                                    &mut active_link,
                                    &mut active_table,
                                );
                            }
                        }
                    }
                    "del" | "s" => {
                        if strike_depth > 0 {
                            strike_depth -= 1;
                            if strike_depth == 0 && !in_pre && !in_inline_code {
                                push_text_target(
                                    "~~",
                                    &mut out,
                                    &mut heading_buf,
                                    in_heading.is_some(),
                                    &mut active_link,
                                    &mut active_table,
                                );
                            }
                        }
                    }
                    "a" => {
                        if let Some(link) = active_link.take() {
                            let label = collapse_inline_whitespace(&link.buffer).trim().to_string();
                            let rendered = match (label.is_empty(), link.href) {
                                (true, _) => String::new(),
                                (false, None) => label,
                                (false, Some(url)) => {
                                    if label == url {
                                        url
                                    } else {
                                        format!("[{label}]({url})")
                                    }
                                }
                            };
                            if !rendered.is_empty() {
                                push_text_target(
                                    &rendered,
                                    &mut out,
                                    &mut heading_buf,
                                    in_heading.is_some(),
                                    &mut None,
                                    &mut active_table,
                                );
                            }
                        }
                    }
                    "th" | "td" => {
                        if let Some(table) = active_table.as_mut() {
                            if let Some(cell) = table.current_cell.take() {
                                let cleaned =
                                    collapse_inline_whitespace(&cell).trim().replace('|', "\\|");
                                table.current_row.push(cleaned);
                            }
                        }
                    }
                    "tr" => {
                        if let Some(table) = active_table.as_mut() {
                            if !table.current_row.is_empty() {
                                let row = std::mem::take(&mut table.current_row);
                                table.rows.push(row);
                            }
                        }
                    }
                    "table" => {
                        if let Some(table) = active_table.take() {
                            render_gfm_table(&table.rows, &mut out);
                        }
                    }
                    _ => {}
                }
            }
            Token::Text(raw) => {
                if !skip_stack.is_empty() {
                    continue;
                }
                let decoded = decode_html_entities(raw);
                if in_pre {
                    pre_buf.push_str(&decoded.replace("\r\n", "\n"));
                } else {
                    let collapsed = collapse_inline_whitespace(&decoded);
                    if collapsed.is_empty() {
                        continue;
                    }
                    if collapsed == " "
                        && ends_with_space_or_newline(
                            &out,
                            &heading_buf,
                            in_heading.is_some(),
                            &active_link,
                            &active_table,
                        )
                    {
                        continue;
                    }
                    push_text_target(
                        &collapsed,
                        &mut out,
                        &mut heading_buf,
                        in_heading.is_some(),
                        &mut active_link,
                        &mut active_table,
                    );
                }
            }
        }
    }

    // Flush unclosed heading, table, or pre block gracefully
    flush_heading(&mut in_heading, &mut heading_buf, &mut first_h1, &mut out);
    if let Some(table) = active_table.take() {
        render_gfm_table(&table.rows, &mut out);
    }
    if in_pre && !pre_buf.trim().is_empty() {
        ensure_blank_line(&mut out);
        out.push_str("```\n");
        out.push_str(pre_buf.trim_matches('\n'));
        out.push_str("\n```\n");
    }

    (out, first_h1)
}

fn flush_heading(
    in_heading: &mut Option<usize>,
    heading_buf: &mut String,
    first_h1: &mut Option<String>,
    out: &mut String,
) {
    if let Some(level) = in_heading.take() {
        let text = collapse_inline_whitespace(heading_buf).trim().to_string();
        heading_buf.clear();
        if !text.is_empty() {
            if level == 1 && first_h1.is_none() {
                *first_h1 = Some(text.clone());
            }
            ensure_blank_line(out);
            for _ in 0..level.clamp(1, 6) {
                out.push('#');
            }
            out.push(' ');
            out.push_str(&text);
            out.push_str("\n\n");
        }
    }
}

fn push_text_target(
    text: &str,
    out: &mut String,
    heading_buf: &mut String,
    in_heading: bool,
    active_link: &mut Option<LinkState>,
    active_table: &mut Option<TableState>,
) {
    if let Some(link) = active_link.as_mut() {
        link.buffer.push_str(text);
    } else if let Some(table) = active_table.as_mut() {
        if let Some(cell) = table.current_cell.as_mut() {
            cell.push_str(text);
        }
    } else if in_heading {
        heading_buf.push_str(text);
    } else {
        out.push_str(text);
    }
}

fn ends_with_space_or_newline(
    out: &str,
    heading_buf: &str,
    in_heading: bool,
    active_link: &Option<LinkState>,
    active_table: &Option<TableState>,
) -> bool {
    let target = if let Some(link) = active_link.as_ref() {
        link.buffer.as_str()
    } else if let Some(table) = active_table.as_ref() {
        table.current_cell.as_deref().unwrap_or("")
    } else if in_heading {
        heading_buf
    } else {
        out
    };
    target.is_empty() || target.ends_with(' ') || target.ends_with('\n')
}

fn render_gfm_table(rows: &[Vec<String>], out: &mut String) {
    let col_count = rows.iter().map(Vec::len).max().unwrap_or(0);
    if col_count == 0 {
        return;
    }
    ensure_blank_line(out);
    for (idx, row) in rows.iter().enumerate() {
        out.push('|');
        for col in 0..col_count {
            let val = row.get(col).map(String::as_str).unwrap_or("");
            out.push(' ');
            out.push_str(val);
            out.push_str(" |");
        }
        out.push('\n');
        if idx == 0 {
            out.push('|');
            for _ in 0..col_count {
                out.push_str(" --- |");
            }
            out.push('\n');
        }
    }
    out.push('\n');
}

fn ensure_newline(out: &mut String) {
    if !out.is_empty() && !out.ends_with('\n') {
        out.push('\n');
    }
}

fn ensure_blank_line(out: &mut String) {
    if out.is_empty() {
        return;
    }
    if out.ends_with("\n\n") {
        return;
    }
    if out.ends_with('\n') {
        out.push('\n');
    } else {
        out.push_str("\n\n");
    }
}

fn push_blockquote_prefix(out: &mut String, depth: usize) {
    for _ in 0..depth {
        out.push_str("> ");
    }
}

fn get_attr<'a>(attrs: &'a [(String, String)], key: &str) -> Option<&'a str> {
    attrs
        .iter()
        .find(|(k, _)| k == key)
        .map(|(_, v)| v.as_str())
}

fn has_attr_containing(attrs: &[(String, String)], key: &str, needle_lower: &str) -> bool {
    get_attr(attrs, key).is_some_and(|v| v.to_ascii_lowercase().contains(needle_lower))
}

fn extract_code_lang(attrs: &[(String, String)]) -> Option<String> {
    if let Some(lang) = get_attr(attrs, "data-lang").or_else(|| get_attr(attrs, "data-language")) {
        let cleaned = sanitize_lang_token(lang);
        if !cleaned.is_empty() {
            return Some(cleaned);
        }
    }
    if let Some(classes) = get_attr(attrs, "class") {
        for part in classes.split_whitespace() {
            let lower = part.to_ascii_lowercase();
            if let Some(rest) = lower
                .strip_prefix("language-")
                .or_else(|| lower.strip_prefix("lang-"))
            {
                let cleaned = sanitize_lang_token(rest);
                if !cleaned.is_empty() {
                    return Some(cleaned);
                }
            }
        }
    }
    None
}

fn sanitize_lang_token(raw: &str) -> String {
    raw.chars()
        .filter(|c| c.is_ascii_alphanumeric() || matches!(c, '-' | '_' | '+' | '#'))
        .take(24)
        .collect()
}

fn resolve_url(base_url: Option<&str>, href: &str) -> Option<String> {
    let trimmed = href.trim();
    if trimmed.is_empty() || trimmed.starts_with('#') {
        return None;
    }
    let lower = trimmed.to_ascii_lowercase();
    if lower.starts_with("javascript:") || lower.starts_with("mailto:") || lower.starts_with("tel:")
    {
        return None;
    }
    if lower.starts_with("http://") || lower.starts_with("https://") {
        return Some(trimmed.to_string());
    }
    if trimmed.starts_with("//") {
        return Some(format!("https:{trimmed}"));
    }
    let base = base_url?;
    let scheme_end = base.find("://")?;
    let after_scheme = &base[scheme_end + 3..];
    let authority_end = after_scheme.find('/').unwrap_or(after_scheme.len());
    let origin = &base[..scheme_end + 3 + authority_end];

    if trimmed.starts_with('/') {
        return Some(format!("{origin}{trimmed}"));
    }

    let path_without_query = base.split(['?', '#']).next().unwrap_or(base);
    if let Some(last_slash) = path_without_query.rfind('/') {
        if last_slash >= scheme_end + 3 {
            return Some(format!("{}/{trimmed}", &path_without_query[..last_slash]));
        }
    }
    Some(format!("{origin}/{trimmed}"))
}

fn derive_title_from_url(url: &str) -> Option<String> {
    let clean = url.split(['?', '#']).next()?.trim_end_matches('/');
    let segment = clean.rsplit('/').next()?.trim();
    if segment.is_empty() || segment.contains(':') {
        return None;
    }
    let readable = segment
        .trim_end_matches(".html")
        .trim_end_matches(".htm")
        .trim_end_matches(".md")
        .replace(['-', '_'], " ");
    let trimmed = readable.trim();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed.to_string())
    }
}

fn collapse_inline_whitespace(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut last_was_ws = false;
    for ch in input.chars() {
        if ch.is_whitespace() {
            if !last_was_ws {
                out.push(' ');
                last_was_ws = true;
            }
        } else {
            out.push(ch);
            last_was_ws = false;
        }
    }
    out
}

fn normalize_markdown(input: &str) -> String {
    let mut lines: Vec<String> = Vec::new();
    let mut in_fence = false;
    let mut blank_run = 0usize;

    for raw_line in input.replace("\r\n", "\n").lines() {
        let trimmed_start = raw_line.trim_start();
        if trimmed_start.starts_with("```") {
            in_fence = !in_fence;
            blank_run = 0;
            lines.push(raw_line.trim_end().to_string());
            continue;
        }
        if in_fence {
            lines.push(raw_line.to_string());
            continue;
        }
        let line = raw_line.trim_end().to_string();
        if line.trim().is_empty() {
            blank_run += 1;
            if blank_run <= 1 && !lines.is_empty() {
                lines.push(String::new());
            }
        } else {
            blank_run = 0;
            lines.push(line);
        }
    }

    while lines.last().is_some_and(|l| l.is_empty()) {
        lines.pop();
    }

    lines.join("\n")
}

fn detect_empty_js_page(markdown: &str, has_script_tag: bool, raw_html: &str) -> bool {
    let non_ws_chars = markdown.chars().filter(|c| !c.is_whitespace()).count();
    if non_ws_chars < 40 {
        return true;
    }

    let lower_md = markdown.to_ascii_lowercase();
    if non_ws_chars < 400
        && (lower_md.contains("enable javascript")
            || lower_md.contains("javascript is required")
            || lower_md.contains("javascript disabled")
            || lower_md.contains("turn on javascript")
            || lower_md.contains("aktifkan javascript"))
    {
        return true;
    }

    if has_script_tag && non_ws_chars < 120 {
        let lower_html = raw_html.to_ascii_lowercase();
        if lower_html.contains("id=\"root\"")
            || lower_html.contains("id=\"app\"")
            || lower_html.contains("id=\"__next\"")
            || lower_html.contains("id=\"__nuxt\"")
            || lower_html.contains("gitbook")
            || lower_html.contains("noscript")
        {
            return true;
        }
    }

    false
}

fn truncate_markdown(markdown: &str, max_chars: usize) -> String {
    let total_chars = markdown.chars().count();
    if total_chars <= max_chars {
        return markdown.to_string();
    }
    let notice_chars = TRUNCATION_NOTICE.chars().count();
    let keep = max_chars.saturating_sub(notice_chars);
    let mut truncated: String = markdown.chars().take(keep).collect();
    // Avoid cutting in the middle of a line when possible
    if let Some(last_nl) = truncated.rfind('\n') {
        if last_nl > truncated.len() / 2 {
            truncated.truncate(last_nl);
        }
    }
    truncated.push_str(TRUNCATION_NOTICE);
    truncated
}

fn decode_html_entities(input: &str) -> String {
    if !input.contains('&') {
        return input.to_string();
    }
    let mut out = String::with_capacity(input.len());
    let bytes = input.as_bytes();
    let len = bytes.len();
    let mut i = 0usize;

    while i < len {
        if bytes[i] == b'&' {
            if let Some(semi_rel) = input[i + 1..].find(';') {
                if semi_rel <= 12 {
                    let entity = &input[i + 1..i + 1 + semi_rel];
                    if let Some(decoded) = decode_single_entity(entity) {
                        out.push_str(&decoded);
                        i = i + 1 + semi_rel + 1;
                        continue;
                    }
                }
            }
        }
        if let Some(ch) = input[i..].chars().next() {
            out.push(ch);
            i += ch.len_utf8();
        } else {
            break;
        }
    }
    out
}

fn decode_single_entity(entity: &str) -> Option<String> {
    match entity {
        "amp" => Some("&".to_string()),
        "lt" => Some("<".to_string()),
        "gt" => Some(">".to_string()),
        "quot" => Some("\"".to_string()),
        "apos" | "#39" | "#x27" => Some("'".to_string()),
        "nbsp" => Some(" ".to_string()),
        "ndash" => Some("–".to_string()),
        "mdash" => Some("—".to_string()),
        "hellip" => Some("…".to_string()),
        "copy" => Some("©".to_string()),
        "rarr" => Some("→".to_string()),
        "larr" => Some("←".to_string()),
        _ => {
            if let Some(hex) = entity
                .strip_prefix("#x")
                .or_else(|| entity.strip_prefix("#X"))
            {
                u32::from_str_radix(hex, 16)
                    .ok()
                    .and_then(char::from_u32)
                    .map(|c| c.to_string())
            } else if let Some(dec) = entity.strip_prefix('#') {
                dec.parse::<u32>()
                    .ok()
                    .and_then(char::from_u32)
                    .map(|c| c.to_string())
            } else {
                None
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::Value;

    #[test]
    fn converts_gitbook_style_module_html_to_clean_markdown() {
        let html = r#"
        <!doctype html>
        <html>
          <head>
            <title>Modul 3: Jetpack Compose &amp; Room — Kuliah Mobile</title>
            <style>.nav { color: red; }</style>
            <script>console.log("ignore me <p>fake</p>");</script>
          </head>
          <body>
            <nav class="sidebar"><a href="/home">Beranda</a><a href="/m2">Minggu 2</a></nav>
            <main>
              <h1>Modul 3: Jetpack Compose &amp; Room</h1>
              <p>Pada praktikum ini kita membuat <strong>database lokal</strong> menggunakan <code>Room</code>.</p>
              <h2>Langkah Pengerjaan</h2>
              <ol>
                <li>Tambahkan dependensi <em>Room</em> di <a href="/docs/gradle">Gradle Guide</a>.</li>
                <li>Buat entity <code>TaskEntity</code> dan DAO.</li>
              </ol>
              <pre><code class="language-kotlin">@Entity(tableName = "tasks")
data class TaskEntity(val id: Long)</code></pre>
              <table>
                <tr><th>Komponen</th><th>Fungsi</th></tr>
                <tr><td>Entity</td><td>Skema tabel SQLite</td></tr>
                <tr><td>DAO</td><td>Query &amp; transaksi</td></tr>
              </table>
              <blockquote>Pastikan semua query berjalan di Coroutine IO.</blockquote>
            </main>
            <footer>Copyright 2026</footer>
          </body>
        </html>
        "#;

        let req = HtmlToMarkdownRequest {
            html: html.to_string(),
            source_url: Some("https://modul.kampus.ac.id/mobile/minggu-3".to_string()),
            max_chars: DEFAULT_MAX_CHARS,
        };

        let Ok(res) = convert_html_to_markdown(&req) else {
            panic!("expected successful conversion");
        };

        assert_eq!(res.title, "Modul 3: Jetpack Compose & Room — Kuliah Mobile");
        assert!(!res.looks_like_empty_js_page);
        assert!(res.markdown.contains("# Modul 3: Jetpack Compose & Room"));
        assert!(res.markdown.contains("**database lokal**"));
        assert!(res.markdown.contains("`Room`"));
        assert!(res
            .markdown
            .contains("1. Tambahkan dependensi *Room* di [Gradle Guide](https://modul.kampus.ac.id/docs/gradle)."));
        assert!(res
            .markdown
            .contains("```kotlin\n@Entity(tableName = \"tasks\")"));
        assert!(res.markdown.contains("| Komponen | Fungsi |"));
        assert!(res.markdown.contains("| DAO | Query & transaksi |"));
        assert!(res
            .markdown
            .contains("> Pastikan semua query berjalan di Coroutine IO."));
        assert!(!res.markdown.contains("Beranda"));
        assert!(!res.markdown.contains("Copyright 2026"));
        assert!(!res.markdown.contains("console.log"));
    }

    #[test]
    fn detects_empty_js_spa_shell_page() {
        let html = r#"
        <html>
          <head><title>GitBook App</title></head>
          <body>
            <div id="__next"></div>
            <noscript>You need to enable JavaScript to run this app.</noscript>
            <script src="/bundle.js"></script>
          </body>
        </html>
        "#;

        let req = HtmlToMarkdownRequest {
            html: html.to_string(),
            source_url: Some("https://docs.example.com/modul-1".to_string()),
            max_chars: DEFAULT_MAX_CHARS,
        };

        let Ok(res) = convert_html_to_markdown(&req) else {
            panic!("expected ok response with empty js flag");
        };
        assert!(res.looks_like_empty_js_page);
        assert_eq!(res.title, "GitBook App");
    }

    #[test]
    fn truncates_cleanly_on_utf8_boundaries() {
        let paragraph =
            "Pemrograman Android dengan Kotlin & Rust — cepat, aman, lokal! ".repeat(40);
        let html = format!("<article><h1>Ringkasan</h1><p>{paragraph}</p></article>");

        let req = HtmlToMarkdownRequest {
            html,
            source_url: None,
            max_chars: 600,
        };

        let Ok(res) = convert_html_to_markdown(&req) else {
            panic!("expected successful truncation");
        };
        assert!(res.char_count <= 600);
        assert!(res.markdown.contains("Konten dipotong"));
    }

    #[test]
    fn handles_malformed_html_and_json_envelope_without_panic() {
        let json = convert_html_to_markdown_json(
            r#"{"html":"<div><h2>Jobsheet 4<p>Item 1 &rarr; selesai<br><ul><li>Satu<li>Dua","sourceUrl":"https://codelabs.dev/lab-4/"}"#,
        );
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("expected valid envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(true));
        let md = parsed
            .get("data")
            .and_then(|d| d.get("markdown"))
            .and_then(Value::as_str)
            .unwrap_or("");
        assert!(md.contains("→"));
        assert!(md.contains("- Satu"));
    }

    #[test]
    fn rejects_empty_html_with_invalid_input_error() {
        let json = convert_html_to_markdown_json(r#"{"html":"   "}"#);
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("expected valid error envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(false));
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("code"))
                .and_then(Value::as_str),
            Some("INVALID_INPUT")
        );
    }
}
