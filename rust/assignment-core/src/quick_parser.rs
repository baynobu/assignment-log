#![forbid(unsafe_code)]

use crate::date_utils::CivilDate;
use crate::envelope::{decode_request, encode_result, CoreError};
use crate::models::{default_total_weeks, TaskType, WorkMode};
use serde::{Deserialize, Serialize};

const MAX_TOTAL_WEEKS: u32 = 52;

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct KnownCourse {
    pub id: i64,
    pub name: String,
    pub short_code: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct QuickParseRequest {
    pub raw_text: String,
    pub today_iso: String,
    #[serde(default)]
    pub semester_start_iso: Option<String>,
    #[serde(default = "default_total_weeks")]
    pub total_weeks: u32,
    #[serde(default)]
    pub known_courses: Vec<KnownCourse>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct QuickParseResponse {
    pub clean_title: String,
    pub work_mode: WorkMode,
    pub task_type: TaskType,
    pub matched_course_id: Option<i64>,
    pub week_number: Option<u32>,
    pub deadline_iso: Option<String>,
    pub confidence: f32,
}

fn clean_token_edges(token: &str) -> &str {
    token.trim_matches(|c: char| {
        matches!(c, '(' | ')' | '[' | ']' | '{' | '}' | ',' | ';' | ':' | '.')
    })
}

fn is_structural_pbl_marker(token: &str) -> bool {
    let lower = token.to_ascii_lowercase();
    matches!(
        lower.as_str(),
        "(pbl)"
            | "[pbl]"
            | "#pbl"
            | "pbl:"
            | "(kelompok)"
            | "[kelompok]"
            | "#kelompok"
            | "kelompok:"
    )
}

fn is_natural_pbl_word(token: &str) -> bool {
    let cleaned = clean_token_edges(token).to_ascii_lowercase();
    matches!(cleaned.as_str(), "pbl" | "kelompok")
}

fn parse_month_name(token: &str) -> Option<u8> {
    match clean_token_edges(token).to_ascii_lowercase().as_str() {
        "jan" | "januari" | "january" => Some(1),
        "feb" | "februari" | "february" => Some(2),
        "mar" | "maret" | "march" => Some(3),
        "apr" | "april" => Some(4),
        "mei" | "may" => Some(5),
        "jun" | "juni" | "june" => Some(6),
        "jul" | "juli" | "july" => Some(7),
        "agu" | "ags" | "agst" | "agustus" | "aug" | "august" => Some(8),
        "sep" | "sept" | "september" => Some(9),
        "okt" | "oktober" | "oct" | "october" => Some(10),
        "nov" | "november" => Some(11),
        "des" | "desember" | "dec" | "december" => Some(12),
        _ => None,
    }
}

fn infer_year_for_month_day(today: CivilDate, month: u8, day: u8) -> Option<CivilDate> {
    if let Ok(candidate) = CivilDate::new(today.year, month, day) {
        if candidate.days_since(today) < -30 {
            if let Ok(next_year) = CivilDate::new(today.year + 1, month, day) {
                return Some(next_year);
            }
        }
        return Some(candidate);
    }
    CivilDate::new(today.year + 1, month, day).ok()
}

fn normalize_year(raw: i32) -> Option<i32> {
    if (0..=99).contains(&raw) {
        Some(2000 + raw)
    } else if (1970..=2100).contains(&raw) {
        Some(raw)
    } else {
        None
    }
}

fn parse_numeric_date_token(token: &str, today: CivilDate) -> Option<CivilDate> {
    let cleaned = clean_token_edges(token);
    if let Ok(iso) = CivilDate::parse_iso(cleaned) {
        return Some(iso);
    }

    let sep = if cleaned.contains('/') {
        '/'
    } else if cleaned.contains('-') {
        '-'
    } else {
        return None;
    };

    let parts: Vec<&str> = cleaned.split(sep).collect();
    if parts.len() == 2 {
        let day = parts[0].parse::<u8>().ok()?;
        let month = parts[1].parse::<u8>().ok()?;
        return infer_year_for_month_day(today, month, day);
    }
    if parts.len() == 3 {
        let day = parts[0].parse::<u8>().ok()?;
        let month = parts[1].parse::<u8>().ok()?;
        let raw_year = parts[2].parse::<i32>().ok()?;
        let year = normalize_year(raw_year)?;
        return CivilDate::new(year, month, day).ok();
    }
    None
}

fn looks_like_time_token(token: &str) -> bool {
    let cleaned = token.trim_matches(|c: char| matches!(c, '(' | ')' | ',' | ';'));
    let sep = if cleaned.contains(':') {
        ':'
    } else if cleaned.contains('.') {
        '.'
    } else {
        return false;
    };
    let mut parts = cleaned.split(sep);
    let (Some(h_str), Some(m_str), None) = (parts.next(), parts.next(), parts.next()) else {
        return false;
    };
    if h_str.is_empty() || h_str.len() > 2 || m_str.len() != 2 {
        return false;
    }
    let Ok(hour) = h_str.parse::<u8>() else {
        return false;
    };
    let Ok(minute) = m_str.parse::<u8>() else {
        return false;
    };
    hour <= 23 && minute <= 59
}

fn consume_optional_time_tokens(tokens: &[&str], start_idx: usize) -> usize {
    if start_idx >= tokens.len() {
        return 0;
    }
    let first = clean_token_edges(tokens[start_idx]).to_ascii_lowercase();
    if matches!(first.as_str(), "jam" | "pukul" | "at") {
        if start_idx + 1 < tokens.len() && looks_like_time_token(tokens[start_idx + 1]) {
            return 2;
        }
        return 0;
    }
    if looks_like_time_token(tokens[start_idx]) {
        return 1;
    }
    0
}

fn split_deadline_trigger(token: &str) -> Option<&str> {
    let trimmed = token.trim_matches(|c: char| matches!(c, '(' | '[' | ',' | ';'));
    let lower = trimmed.to_ascii_lowercase();

    for prefix in ["dl:", "deadline:", "tenggat:", "due:"] {
        if lower.starts_with(prefix) {
            return Some(&trimmed[prefix.len()..]);
        }
    }
    if matches!(
        lower.as_str(),
        "dl" | "deadline" | "tenggat" | "due" | "kumpul"
    ) {
        return Some("");
    }
    None
}

fn parse_deadline_from_slice(
    tokens: &[&str],
    start_idx: usize,
    today: CivilDate,
) -> Option<(CivilDate, usize)> {
    let inline_tail = split_deadline_trigger(tokens[start_idx])?;

    // Case 1: inline value after colon, e.g. "dl:2027-02-20" or "dl:besok"
    if !inline_tail.is_empty() {
        let lower_tail = clean_token_edges(inline_tail).to_ascii_lowercase();
        let inline_date = match lower_tail.as_str() {
            "besok" => Some(today.add_days(1)),
            "lusa" => Some(today.add_days(2)),
            _ => parse_numeric_date_token(inline_tail, today),
        };
        if let Some(date) = inline_date {
            let extra = consume_optional_time_tokens(tokens, start_idx + 1);
            return Some((date, 1 + extra));
        }
    }

    let next_idx = start_idx + 1;
    if next_idx >= tokens.len() {
        return None;
    }

    let w1 = clean_token_edges(tokens[next_idx]).to_ascii_lowercase();
    let w2 = tokens
        .get(next_idx + 1)
        .map(|t| clean_token_edges(t).to_ascii_lowercase());

    // Relative keywords
    if w1 == "besok" {
        let extra = consume_optional_time_tokens(tokens, next_idx + 1);
        return Some((today.add_days(1), 2 + extra));
    }
    if w1 == "lusa" {
        let extra = consume_optional_time_tokens(tokens, next_idx + 1);
        return Some((today.add_days(2), 2 + extra));
    }
    if w1 == "hari" && w2.as_deref() == Some("ini") {
        let extra = consume_optional_time_tokens(tokens, next_idx + 2);
        return Some((today, 3 + extra));
    }
    if w1 == "minggu" && w2.as_deref() == Some("depan") {
        let extra = consume_optional_time_tokens(tokens, next_idx + 2);
        return Some((today.add_days(7), 3 + extra));
    }

    // Numeric date: YYYY-MM-DD, DD/MM/YYYY, DD-MM-YYYY, DD/MM, DD-MM
    if let Some(date) = parse_numeric_date_token(tokens[next_idx], today) {
        let extra = consume_optional_time_tokens(tokens, next_idx + 1);
        return Some((date, 2 + extra));
    }

    // Day + Month Name [+ Year], e.g. "2 Sep" or "14 Februari 2027"
    if let Ok(day) = w1.parse::<u8>() {
        if let Some(month_token) = tokens.get(next_idx + 1) {
            if let Some(month) = parse_month_name(month_token) {
                let mut consumed = 3; // trigger + day + month
                let date = if let Some(year_token) = tokens.get(next_idx + 2) {
                    let year_clean = clean_token_edges(year_token);
                    if year_clean.len() == 4 && year_clean.bytes().all(|b| b.is_ascii_digit()) {
                        if let Ok(y) = year_clean.parse::<i32>() {
                            if let Some(norm_y) = normalize_year(y) {
                                if let Ok(d) = CivilDate::new(norm_y, month, day) {
                                    consumed = 4;
                                    Some(d)
                                } else {
                                    None
                                }
                            } else {
                                None
                            }
                        } else {
                            None
                        }
                    } else {
                        infer_year_for_month_day(today, month, day)
                    }
                } else {
                    infer_year_for_month_day(today, month, day)
                };

                if let Some(valid_date) = date {
                    let extra = consume_optional_time_tokens(tokens, start_idx + consumed);
                    return Some((valid_date, consumed + extra));
                }
            }
        }
    }

    None
}

fn parse_week_number_value(raw: &str, total_weeks: u32) -> Option<u32> {
    let cleaned = clean_token_edges(raw);
    if cleaned.is_empty() || !cleaned.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    let val = cleaned.parse::<u32>().ok()?;
    if (1..=total_weeks).contains(&val) {
        Some(val)
    } else {
        None
    }
}

fn detect_explicit_week(
    tokens: &[&str],
    stripped: &[bool],
    total_weeks: u32,
) -> Option<(u32, Vec<usize>)> {
    for i in 0..tokens.len() {
        if stripped[i] {
            continue;
        }
        let cleaned = clean_token_edges(tokens[i]).to_ascii_lowercase();

        // Multi-token forms: "minggu 1", "minggu ke-3", "minggu ke 4", "pekan 2", "mg 5", "week 6"
        if matches!(cleaned.as_str(), "minggu" | "mgg" | "mg" | "pekan" | "week")
            && i + 1 < tokens.len()
            && !stripped[i + 1]
        {
            let next_clean = clean_token_edges(tokens[i + 1]).to_ascii_lowercase();
            if let Some(rest) = next_clean.strip_prefix("ke-") {
                if let Some(week) = parse_week_number_value(rest, total_weeks) {
                    return Some((week, vec![i, i + 1]));
                }
            } else if next_clean == "ke" {
                if i + 2 < tokens.len() && !stripped[i + 2] {
                    if let Some(week) = parse_week_number_value(tokens[i + 2], total_weeks) {
                        return Some((week, vec![i, i + 1, i + 2]));
                    }
                }
            } else if let Some(week) = parse_week_number_value(tokens[i + 1], total_weeks) {
                return Some((week, vec![i, i + 1]));
            }
        }

        // Single-token shorthand: "w1", "w12", "mgg3", "mg4"
        for prefix in ["mgg", "mg", "w"] {
            if let Some(rest) = cleaned.strip_prefix(prefix) {
                if let Some(week) = parse_week_number_value(rest, total_weeks) {
                    return Some((week, vec![i]));
                }
            }
        }
    }
    None
}

fn infer_week_from_date(
    date: CivilDate,
    semester_start: CivilDate,
    total_weeks: u32,
) -> Option<u32> {
    let days = date.days_since(semester_start);
    if days < 0 {
        return None;
    }
    let week = (days / 7) as u32 + 1;
    if week <= total_weeks {
        Some(week)
    } else {
        None
    }
}

fn is_leading_course_tag(token: &str) -> bool {
    (token.starts_with('[') && token.ends_with(']'))
        || (token.starts_with('(') && token.ends_with(')'))
        || token.ends_with(':')
}

fn match_course(
    tokens: &[&str],
    stripped: &[bool],
    normalized_lower: &str,
    known_courses: &[KnownCourse],
) -> (Option<i64>, Option<usize>) {
    // Priority 1: exact case-insensitive shortCode token match (longest shortCode wins)
    let mut best_code_match: Option<(usize, i64, usize)> = None; // (code_len, course_id, token_idx)
    for (idx, token) in tokens.iter().enumerate() {
        if stripped[idx] {
            continue;
        }
        let cleaned = clean_token_edges(token).to_ascii_lowercase();
        if cleaned.is_empty() {
            continue;
        }
        for course in known_courses {
            let code = course.short_code.trim().to_ascii_lowercase();
            if !code.is_empty() && cleaned == code {
                let is_better = best_code_match
                    .map(|(best_len, _, _)| code.len() > best_len)
                    .unwrap_or(true);
                if is_better {
                    best_code_match = Some((code.len(), course.id, idx));
                }
            }
        }
    }

    if let Some((_, course_id, token_idx)) = best_code_match {
        // Strip only if it appears as a leading structural prefix tag like "[ML]" or "PCDVK:"
        let first_unstripped = stripped.iter().position(|&s| !s);
        let strip_idx =
            if first_unstripped == Some(token_idx) && is_leading_course_tag(tokens[token_idx]) {
                Some(token_idx)
            } else {
                None
            };
        return (Some(course_id), strip_idx);
    }

    // Priority 2: case-insensitive course name phrase match (longest name >= 3 chars wins)
    let mut best_name_match: Option<(usize, i64)> = None;
    for course in known_courses {
        let name = course.name.trim().to_ascii_lowercase();
        if name.len() >= 3 && normalized_lower.contains(&name) {
            let is_better = best_name_match
                .map(|(best_len, _)| name.len() > best_len)
                .unwrap_or(true);
            if is_better {
                best_name_match = Some((name.len(), course.id));
            }
        }
    }

    (best_name_match.map(|(_, id)| id), None)
}

fn classify_task_type(tokens: &[&str], normalized_lower: &str) -> TaskType {
    let cleaned_words: Vec<String> = tokens
        .iter()
        .map(|t| clean_token_edges(t).to_ascii_lowercase())
        .collect();

    let has_word = |candidates: &[&str]| {
        cleaned_words
            .iter()
            .any(|w| candidates.iter().any(|c| w == c))
    };

    if has_word(&["jurnal", "journal", "paper", "ieee", "artikel"])
        || normalized_lower.contains("literature review")
    {
        return TaskType::Journal;
    }
    if has_word(&[
        "jobsheet",
        "praktikum",
        "modul",
        "codelab",
        "codelabs",
        "lab",
    ]) || normalized_lower.contains("job sheet")
    {
        return TaskType::Jobsheet;
    }
    if has_word(&["resume", "rangkuman", "ringkasan", "summary"]) {
        return TaskType::Resume;
    }
    if has_word(&[
        "presentasi",
        "presentation",
        "slide",
        "ppt",
        "pptx",
        "pitch",
        "demo",
    ]) {
        return TaskType::Presentation;
    }
    if has_word(&[
        "coding",
        "ngoding",
        "implementasi",
        "program",
        "aplikasi",
        "repo",
        "github",
        "api",
        "fitur",
        "bug",
    ]) {
        return TaskType::Coding;
    }

    TaskType::Other
}

fn trim_title_separators(raw: &str) -> String {
    raw.trim_matches(|c: char| c.is_whitespace() || matches!(c, '-' | ':' | ',' | ';'))
        .to_string()
}

pub fn parse_quick_input(request: &QuickParseRequest) -> Result<QuickParseResponse, CoreError> {
    if request.total_weeks == 0 || request.total_weeks > MAX_TOTAL_WEEKS {
        return Err(CoreError::out_of_range(format!(
            "totalWeeks harus berada di rentang 1..={MAX_TOTAL_WEEKS}, diterima: {}",
            request.total_weeks
        )));
    }

    let normalized_text = request
        .raw_text
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ");
    if normalized_text.is_empty() {
        return Err(CoreError::invalid_input(
            "Teks quick input tidak boleh kosong",
        ));
    }

    let today = CivilDate::parse_iso(&request.today_iso)?;
    let semester_start = match request.semester_start_iso.as_deref().map(str::trim) {
        Some(iso) if !iso.is_empty() => Some(CivilDate::parse_iso(iso)?),
        _ => None,
    };

    let tokens: Vec<&str> = normalized_text.split(' ').collect();
    let mut stripped = vec![false; tokens.len()];

    // 1. WorkMode detection (structural markers stripped, natural words preserved)
    let mut work_mode = WorkMode::Individual;
    let mut explicit_mode_detected = false;
    for (idx, token) in tokens.iter().enumerate() {
        if is_structural_pbl_marker(token) {
            work_mode = WorkMode::GroupPbl;
            explicit_mode_detected = true;
            stripped[idx] = true;
        } else if is_natural_pbl_word(token) {
            work_mode = WorkMode::GroupPbl;
            explicit_mode_detected = true;
        }
    }

    // 2. Deadline detection BEFORE explicit week so "DL minggu depan" is handled as deadline
    let mut parsed_deadline: Option<CivilDate> = None;
    for idx in 0..tokens.len() {
        if stripped[idx] {
            continue;
        }
        if let Some((date, span_len)) = parse_deadline_from_slice(&tokens, idx, today) {
            parsed_deadline = Some(date);
            for slot in stripped
                .iter_mut()
                .skip(idx)
                .take(span_len.min(tokens.len().saturating_sub(idx)))
            {
                *slot = true;
            }
            break;
        }
    }

    // 3. Explicit week detection
    let mut explicit_week_detected = false;
    let mut week_number = if let Some((week, indices)) =
        detect_explicit_week(&tokens, &stripped, request.total_weeks)
    {
        explicit_week_detected = true;
        for idx in indices {
            if let Some(slot) = stripped.get_mut(idx) {
                *slot = true;
            }
        }
        Some(week)
    } else {
        None
    };

    // 4. Fallback week inference from semesterStartIso (today first, then deadline)
    if week_number.is_none() {
        if let Some(sem_start) = semester_start {
            week_number =
                infer_week_from_date(today, sem_start, request.total_weeks).or_else(|| {
                    parsed_deadline
                        .and_then(|dl| infer_week_from_date(dl, sem_start, request.total_weeks))
                });
        }
    }

    // 5. Course matching
    let normalized_lower = normalized_text.to_ascii_lowercase();
    let (matched_course_id, strip_course_idx) = match_course(
        &tokens,
        &stripped,
        &normalized_lower,
        &request.known_courses,
    );
    if let Some(idx) = strip_course_idx {
        if let Some(slot) = stripped.get_mut(idx) {
            *slot = true;
        }
    }

    // 6. Task type classification
    let task_type = classify_task_type(&tokens, &normalized_lower);

    // 7. Build clean title with non-empty fallback
    let remaining: Vec<&str> = tokens
        .iter()
        .enumerate()
        .filter(|(idx, _)| !stripped[*idx])
        .map(|(_, tok)| *tok)
        .collect();
    let candidate_title = trim_title_separators(&remaining.join(" "));
    let clean_title = if candidate_title.is_empty() {
        normalized_text.clone()
    } else {
        candidate_title
    };

    // 8. Deterministic confidence score in [0.0, 1.0]
    let mut score: f32 = 0.35;
    if parsed_deadline.is_some() {
        score += 0.20;
    }
    if matched_course_id.is_some() {
        score += 0.15;
    }
    if explicit_week_detected || explicit_mode_detected {
        score += 0.15;
    }
    if task_type != TaskType::Other {
        score += 0.15;
    }
    let confidence = (score.min(1.0) * 100.0).round() / 100.0;

    Ok(QuickParseResponse {
        clean_title,
        work_mode,
        task_type,
        matched_course_id,
        week_number,
        deadline_iso: parsed_deadline.map(|d| d.format_iso()),
        confidence,
    })
}

pub fn parse_quick_input_json(raw_json: &str) -> String {
    let result =
        decode_request::<QuickParseRequest>(raw_json).and_then(|req| parse_quick_input(&req));
    encode_result(result)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::envelope::ErrorCode;
    use serde_json::Value;

    fn sample_courses() -> Vec<KnownCourse> {
        vec![
            KnownCourse {
                id: 1,
                name: "Machine Learning".to_string(),
                short_code: "ML".to_string(),
            },
            KnownCourse {
                id: 2,
                name: "Pengolahan Citra Digital dan Visi Komputer".to_string(),
                short_code: "PCDVK".to_string(),
            },
            KnownCourse {
                id: 3,
                name: "Business Intelligence".to_string(),
                short_code: "BI".to_string(),
            },
        ]
    }

    #[test]
    fn parses_wireflow_pbl_journal_example_accurately() {
        let req = QuickParseRequest {
            raw_text: "(PBL) Review 2 jurnal ML DL 2 Sep minggu 1".to_string(),
            today_iso: "2026-08-25".to_string(),
            semester_start_iso: Some("2026-08-24".to_string()),
            total_weeks: 17,
            known_courses: sample_courses(),
        };

        let Ok(res) = parse_quick_input(&req) else {
            panic!("wireflow example should parse");
        };

        assert_eq!(res.clean_title, "Review 2 jurnal ML");
        assert_eq!(res.work_mode, WorkMode::GroupPbl);
        assert_eq!(res.task_type, TaskType::Journal);
        assert_eq!(res.matched_course_id, Some(1));
        assert_eq!(res.week_number, Some(1));
        assert_eq!(res.deadline_iso.as_deref(), Some("2026-09-02"));
        assert!((res.confidence - 1.0).abs() < 0.001);
    }

    #[test]
    fn parses_jobsheet_without_deadline_and_infers_week_from_semester() {
        let req = QuickParseRequest {
            raw_text: "[PCDVK] Jobsheet 4 praktikum deteksi tepi".to_string(),
            today_iso: "2027-03-01".to_string(), // Week 4 of semester starting 2027-02-08
            semester_start_iso: Some("2027-02-08".to_string()),
            total_weeks: 17,
            known_courses: sample_courses(),
        };

        let Ok(res) = parse_quick_input(&req) else {
            panic!("jobsheet should parse");
        };

        assert_eq!(res.clean_title, "Jobsheet 4 praktikum deteksi tepi");
        assert_eq!(res.work_mode, WorkMode::Individual);
        assert_eq!(res.task_type, TaskType::Jobsheet);
        assert_eq!(res.matched_course_id, Some(2));
        assert_eq!(res.week_number, Some(4));
        assert_eq!(res.deadline_iso, None);
    }

    #[test]
    fn handles_relative_deadline_time_stripping_and_natural_group_word() {
        let req = QuickParseRequest {
            raw_text: "Tugas kelompok BI presentasi slide DL besok jam 17.00".to_string(),
            today_iso: "2027-02-15".to_string(),
            semester_start_iso: Some("2027-02-08".to_string()),
            total_weeks: 17,
            known_courses: sample_courses(),
        };

        let Ok(res) = parse_quick_input(&req) else {
            panic!("relative deadline should parse");
        };

        assert_eq!(res.clean_title, "Tugas kelompok BI presentasi slide");
        assert_eq!(res.work_mode, WorkMode::GroupPbl);
        assert_eq!(res.task_type, TaskType::Presentation);
        assert_eq!(res.matched_course_id, Some(3));
        assert_eq!(res.week_number, Some(2));
        assert_eq!(res.deadline_iso.as_deref(), Some("2027-02-16"));
    }

    #[test]
    fn rolls_over_year_for_december_to_february_deadline_and_parses_minggu_ke() {
        let req = QuickParseRequest {
            raw_text: "Resume materi Machine Learning minggu ke-3 DL 15 Feb".to_string(),
            today_iso: "2026-12-22".to_string(),
            semester_start_iso: None,
            total_weeks: 17,
            known_courses: sample_courses(),
        };

        let Ok(res) = parse_quick_input(&req) else {
            panic!("year rollover should parse");
        };

        assert_eq!(res.clean_title, "Resume materi Machine Learning");
        assert_eq!(res.task_type, TaskType::Resume);
        assert_eq!(res.matched_course_id, Some(1));
        assert_eq!(res.week_number, Some(3));
        assert_eq!(res.deadline_iso.as_deref(), Some("2027-02-15"));
    }

    #[test]
    fn handles_dl_minggu_depan_without_confusing_week_parser() {
        let req = QuickParseRequest {
            raw_text: "Coding API autentikasi DL minggu depan w5".to_string(),
            today_iso: "2027-02-10".to_string(),
            semester_start_iso: Some("2027-02-08".to_string()),
            total_weeks: 17,
            known_courses: sample_courses(),
        };

        let Ok(res) = parse_quick_input(&req) else {
            panic!("dl minggu depan should parse");
        };

        assert_eq!(res.clean_title, "Coding API autentikasi");
        assert_eq!(res.task_type, TaskType::Coding);
        assert_eq!(res.deadline_iso.as_deref(), Some("2027-02-17"));
        assert_eq!(res.week_number, Some(5));
    }

    #[test]
    fn rejects_empty_input_and_invalid_json_with_error_envelope() {
        let req = QuickParseRequest {
            raw_text: "   ".to_string(),
            today_iso: "2027-02-10".to_string(),
            semester_start_iso: None,
            total_weeks: 17,
            known_courses: vec![],
        };
        let Err(err) = parse_quick_input(&req) else {
            panic!("blank input should fail");
        };
        assert_eq!(err.code, ErrorCode::InvalidInput);

        let json_out = parse_quick_input_json("{bad json");
        let Ok(parsed) = serde_json::from_str::<Value>(&json_out) else {
            panic!("expected valid error envelope");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(false));
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("code"))
                .and_then(Value::as_str),
            Some("INVALID_JSON")
        );
    }
}
