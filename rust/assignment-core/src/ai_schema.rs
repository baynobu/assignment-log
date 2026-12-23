#![forbid(unsafe_code)]

use crate::date_utils::CivilDate;
use crate::envelope::{decode_request, encode_result, CoreError};
use crate::models::{TaskType, WorkMode};
use serde::{Deserialize, Serialize};
use serde_json::Value;

pub const DEFAULT_MAX_CONTEXT_CHARS: usize = 24_000;
const MIN_CONTEXT_CHARS: usize = 1_000;
const MAX_CONTEXT_CHARS_CAP: usize = 100_000;

const MAX_TITLE_CHARS: usize = 160;
const MAX_SUMMARY_CHARS: usize = 900;
const MAX_ITEM_CHARS: usize = 240;
const MAX_CRITERIA_ITEMS: usize = 15;
const MAX_STEP_ITEMS: usize = 15;
const MAX_FOCUS_ITEMS: usize = 8;
const MAX_PITFALL_ITEMS: usize = 6;

const fn default_max_context_chars() -> usize {
    DEFAULT_MAX_CONTEXT_CHARS
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum AiAction {
    ExtractTask,
    BreakdownSteps,
    StartGuide,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AiTaskContext {
    pub title: String,
    #[serde(default)]
    pub notes: String,
    #[serde(default)]
    pub course_name: Option<String>,
    #[serde(default)]
    pub week_number: Option<u32>,
    #[serde(default)]
    pub work_mode: Option<WorkMode>,
    #[serde(default)]
    pub group_name: Option<String>,
    #[serde(default)]
    pub task_type: Option<TaskType>,
    #[serde(default)]
    pub deadline_iso: Option<String>,
    #[serde(default)]
    pub existing_checklist: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BuildAiPromptRequest {
    pub action: AiAction,
    #[serde(default)]
    pub task_context: Option<AiTaskContext>,
    #[serde(default)]
    pub material_title: Option<String>,
    #[serde(default)]
    pub material_markdown: Option<String>,
    #[serde(default)]
    pub today_iso: Option<String>,
    #[serde(default = "default_max_context_chars")]
    pub max_context_chars: usize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BuildAiPromptResponse {
    pub system_prompt: String,
    pub user_prompt: String,
    pub truncated: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ValidateAiResponseRequest {
    pub action: AiAction,
    pub raw_model_output: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AiTaskDraft {
    pub title: String,
    pub summary: String,
    pub work_mode: WorkMode,
    pub task_type: TaskType,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub deadline_iso: Option<String>,
    pub criteria: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AiBreakdownDraft {
    pub summary: String,
    pub steps: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub estimated_minutes: Option<u32>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AiStartGuideDraft {
    pub first_step: String,
    pub strategy: String,
    pub checklist_focus: Vec<String>,
    pub pitfalls: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ValidateAiResponseResult {
    pub action: AiAction,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub task_draft: Option<AiTaskDraft>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub breakdown_draft: Option<AiBreakdownDraft>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub start_guide_draft: Option<AiStartGuideDraft>,
}

pub fn build_ai_prompt_json(raw_json: &str) -> String {
    let result = decode_request::<BuildAiPromptRequest>(raw_json).and_then(build_ai_prompt);
    encode_result(result)
}

pub fn validate_ai_response_json(raw_json: &str) -> String {
    let result =
        decode_request::<ValidateAiResponseRequest>(raw_json).and_then(validate_ai_response);
    encode_result(result)
}

pub fn build_ai_prompt(request: BuildAiPromptRequest) -> Result<BuildAiPromptResponse, CoreError> {
    let max_chars = request
        .max_context_chars
        .clamp(MIN_CONTEXT_CHARS, MAX_CONTEXT_CHARS_CAP);

    let material_text = request
        .material_markdown
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty());

    let task_ctx = request
        .task_context
        .as_ref()
        .filter(|ctx| !ctx.title.trim().is_empty() || !ctx.notes.trim().is_empty());

    match request.action {
        AiAction::ExtractTask => {
            if material_text.is_none() && task_ctx.is_none() {
                return Err(CoreError::invalid_input(
                    "Diperlukan isi materi atau catatan tugas untuk mengekstrak tugas dan syarat.",
                ));
            }
        }
        AiAction::BreakdownSteps | AiAction::StartGuide => {
            let has_title = request
                .task_context
                .as_ref()
                .is_some_and(|ctx| !ctx.title.trim().is_empty());
            if !has_title {
                return Err(CoreError::invalid_input(
                    "Konteks judul tugas diperlukan untuk aksi AI ini.",
                ));
            }
        }
    }

    let system_prompt = build_system_prompt(request.action);
    let mut header_sections = String::new();

    if let Some(today) = request
        .today_iso
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        header_sections.push_str(&format!("Tanggal hari ini: {today}\n\n"));
    }

    let mut truncated = false;

    if let Some(ctx) = task_ctx {
        header_sections.push_str("## Konteks Tugas\n");
        if !ctx.title.trim().is_empty() {
            header_sections.push_str(&format!("- Judul: {}\n", ctx.title.trim()));
        }
        if let Some(course) = ctx
            .course_name
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            header_sections.push_str(&format!("- Mata Kuliah: {course}\n"));
        }
        if let Some(week) = ctx.week_number {
            header_sections.push_str(&format!("- Minggu ke-: {week}\n"));
        }
        if let Some(mode) = ctx.work_mode {
            header_sections.push_str(&format!("- Mode Kerja: {}\n", work_mode_str(mode)));
        }
        if let Some(group) = ctx
            .group_name
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            header_sections.push_str(&format!("- Proyek/Kelompok: {group}\n"));
        }
        if let Some(task_type) = ctx.task_type {
            header_sections.push_str(&format!("- Tipe Tugas: {}\n", task_type_str(task_type)));
        }
        if let Some(dl) = ctx
            .deadline_iso
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            header_sections.push_str(&format!("- Deadline: {dl}\n"));
        }
        if !ctx.existing_checklist.is_empty() {
            header_sections.push_str("- Checklist yang sudah ada:\n");
            for item in ctx.existing_checklist.iter().take(20) {
                let clean = item.trim();
                if !clean.is_empty() {
                    header_sections.push_str(&format!("  * {clean}\n"));
                }
            }
        }
        if !ctx.notes.trim().is_empty() {
            let notes_budget = (max_chars / 3).max(400);
            let (notes_snippet, notes_cut) = truncate_chars(ctx.notes.trim(), notes_budget);
            if notes_cut {
                truncated = true;
            }
            header_sections.push_str(&format!("- Catatan Tugas:\n{notes_snippet}\n"));
        }
        header_sections.push('\n');
    }

    let action_instruction = build_user_instruction(request.action);

    let used_chars = header_sections.chars().count() + action_instruction.chars().count() + 128;
    let mut user_prompt = String::new();
    user_prompt.push_str(&header_sections);

    if let Some(material) = material_text {
        let mat_header = match request
            .material_title
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            Some(title) => format!("## Materi Referensi: {title}\n"),
            None => "## Materi Referensi\n".to_string(),
        };
        let remaining_budget = max_chars.saturating_sub(used_chars + mat_header.chars().count());
        let effective_budget = remaining_budget.max(300);
        let (mat_snippet, mat_cut) = truncate_chars(material, effective_budget);
        if mat_cut {
            truncated = true;
        }
        user_prompt.push_str(&mat_header);
        user_prompt.push_str(&mat_snippet);
        if mat_cut {
            user_prompt.push_str("\n[...materi dipotong karena batas konteks provider...]\n");
        }
        user_prompt.push('\n');
    }

    user_prompt.push_str(action_instruction);

    Ok(BuildAiPromptResponse {
        system_prompt,
        user_prompt,
        truncated,
    })
}

pub fn validate_ai_response(
    request: ValidateAiResponseRequest,
) -> Result<ValidateAiResponseResult, CoreError> {
    let raw = request
        .raw_model_output
        .trim_start_matches('\u{feff}')
        .trim();
    if raw.is_empty() {
        return Err(CoreError::invalid_input("Respons model AI kosong."));
    }

    let obj = extract_json_object(raw)?;

    match request.action {
        AiAction::ExtractTask => {
            let draft = parse_task_draft(&obj)?;
            Ok(ValidateAiResponseResult {
                action: AiAction::ExtractTask,
                task_draft: Some(draft),
                breakdown_draft: None,
                start_guide_draft: None,
            })
        }
        AiAction::BreakdownSteps => {
            let draft = parse_breakdown_draft(&obj)?;
            Ok(ValidateAiResponseResult {
                action: AiAction::BreakdownSteps,
                task_draft: None,
                breakdown_draft: Some(draft),
                start_guide_draft: None,
            })
        }
        AiAction::StartGuide => {
            let draft = parse_start_guide_draft(&obj)?;
            Ok(ValidateAiResponseResult {
                action: AiAction::StartGuide,
                task_draft: None,
                breakdown_draft: None,
                start_guide_draft: Some(draft),
            })
        }
    }
}

fn build_system_prompt(action: AiAction) -> String {
    let schema = match action {
        AiAction::ExtractTask => {
            r#"{
  "title": "string judul tugas singkat dan jelas (maks 120 karakter)",
  "summary": "string ringkasan singkat tugas & konteksnya (1-3 kalimat)",
  "workMode": "INDIVIDUAL" atau "GROUP_PBL",
  "taskType": "RESUME" | "JOBSHEET" | "JOURNAL" | "CODING" | "PRESENTATION" | "OTHER",
  "deadlineIso": "YYYY-MM-DD" atau null jika tidak disebutkan secara eksplisit,
  "criteria": ["syarat wajib / deliverables konkret 1", "syarat 2"]
}"#
        }
        AiAction::BreakdownSteps => {
            r#"{
  "summary": "string ringkasan alur pengerjaan (1-2 kalimat)",
  "steps": ["langkah kerja konkret dan terurut 1", "langkah 2", "..."],
  "estimatedMinutes": angka bulat estimasi total menit pengerjaan (opsional, boleh null)
}"#
        }
        AiAction::StartGuide => {
            r#"{
  "firstStep": "1 aksi paling konkret yang bisa dilakukan dalam 10-15 menit pertama",
  "strategy": "ringkasan strategi pengerjaan efektif sesuai tipe tugas dan materi (2-4 kalimat)",
  "checklistFocus": ["poin fokus/prioritas utama 1", "poin fokus 2"],
  "pitfalls": ["kesalahan umum yang harus dihindari 1", "kesalahan 2"]
}"#
        }
    };

    format!(
        "Kamu adalah asisten akademik pribadi untuk mahasiswa IT di aplikasi assignment-log.\n\
         Gunakan bahasa Indonesia yang ringkas, langsung ke inti, dan praktis.\n\
         Jangan mengarang deadline atau syarat yang tidak didukung konteks.\n\
         WAJIB balas HANYA dengan satu objek JSON valid tanpa teks pengantar, tanpa penjelasan tambahan, dan tanpa komentar.\n\
         Skema JSON yang wajib dipatuhi:\n{schema}"
    )
}

fn build_user_instruction(action: AiAction) -> &'static str {
    match action {
        AiAction::ExtractTask => {
            "## Instruksi\n\
             Ekstrak informasi tugas kuliah dan daftar syarat/kriteria wajib dari konteks di atas.\n\
             Jika tidak ada tanggal deadline yang pasti, isi \"deadlineIso\": null.\n\
             Buat 3 sampai 10 poin \"criteria\" yang konkret dan bisa dicentang. Balas HANYA JSON valid."
        }
        AiAction::BreakdownSteps => {
            "## Instruksi\n\
             Pecah tugas di atas menjadi 4 sampai 10 langkah kerja praktis yang berurutan (\"steps\").\n\
             Hindari menduplikasi item yang sudah ada di checklist jika tidak perlu. Balas HANYA JSON valid."
        }
        AiAction::StartGuide => {
            "## Instruksi\n\
             Berikan panduan singkat \"Mulai dari Mana?\" untuk tugas di atas berdasarkan tipe tugas dan materi referensi yang tersedia.\n\
             Fokus pada langkah pertama yang menghilangkan kebingungan awal, strategi utama, poin fokus, dan kesalahan yang perlu dihindari. Balas HANYA JSON valid."
        }
    }
}

fn work_mode_str(mode: WorkMode) -> &'static str {
    match mode {
        WorkMode::Individual => "INDIVIDUAL",
        WorkMode::GroupPbl => "GROUP_PBL",
    }
}

fn task_type_str(task_type: TaskType) -> &'static str {
    match task_type {
        TaskType::Resume => "RESUME",
        TaskType::Jobsheet => "JOBSHEET",
        TaskType::Journal => "JOURNAL",
        TaskType::Coding => "CODING",
        TaskType::Presentation => "PRESENTATION",
        TaskType::Other => "OTHER",
    }
}

fn truncate_chars(text: &str, max_chars: usize) -> (String, bool) {
    let mut chars = text.chars();
    let taken: String = chars.by_ref().take(max_chars).collect();
    let was_truncated = chars.next().is_some();
    (taken, was_truncated)
}

fn extract_json_object(raw: &str) -> Result<serde_json::Map<String, Value>, CoreError> {
    if let Some(map) = try_parse_object(raw) {
        return Ok(map);
    }

    // Search fenced code blocks (prioritize ```json blocks first)
    let mut json_fences = Vec::new();
    let mut other_fences = Vec::new();
    let mut rest = raw;
    while let Some(open_idx) = rest.find("```") {
        let after_open = &rest[open_idx + 3..];
        let Some(newline_idx) = after_open.find('\n') else {
            break;
        };
        let lang = after_open[..newline_idx].trim().to_ascii_lowercase();
        let body_start = &after_open[newline_idx + 1..];
        let Some(close_idx) = body_start.find("```") else {
            // Unclosed fence: try the remainder anyway
            if lang == "json" {
                json_fences.push(body_start.trim());
            } else {
                other_fences.push(body_start.trim());
            }
            break;
        };
        let block = body_start[..close_idx].trim();
        if lang == "json" {
            json_fences.push(block);
        } else {
            other_fences.push(block);
        }
        rest = &body_start[close_idx + 3..];
    }

    for candidate in json_fences.into_iter().chain(other_fences) {
        if let Some(map) = try_parse_object(candidate) {
            return Ok(map);
        }
    }

    // Fallback: scan for the first balanced JSON object `{ ... }`
    let bytes = raw.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'{' {
            if let Some(end_idx) = find_balanced_object_end(raw, i) {
                let candidate = &raw[i..=end_idx];
                if let Some(map) = try_parse_object(candidate) {
                    return Ok(map);
                }
                i = end_idx + 1;
                continue;
            }
        }
        i += 1;
    }

    Err(CoreError::invalid_json(
        "Output AI tidak memuat objek JSON yang valid.",
    ))
}

fn try_parse_object(candidate: &str) -> Option<serde_json::Map<String, Value>> {
    let parsed = serde_json::from_str::<Value>(candidate.trim()).ok()?;
    match parsed {
        Value::Object(map) => Some(map),
        Value::Array(mut items) => {
            if let Some(Value::Object(map)) = items.drain(..).next() {
                Some(map)
            } else {
                None
            }
        }
        _ => None,
    }
}

fn find_balanced_object_end(text: &str, start_byte: usize) -> Option<usize> {
    let mut depth: usize = 0;
    let mut in_string = false;
    let mut escaped = false;

    for (rel_idx, ch) in text[start_byte..].char_indices() {
        if in_string {
            if escaped {
                escaped = false;
            } else if ch == '\\' {
                escaped = true;
            } else if ch == '"' {
                in_string = false;
            }
            continue;
        }

        match ch {
            '"' => in_string = true,
            '{' => depth += 1,
            '}' => {
                depth = depth.saturating_sub(1);
                if depth == 0 {
                    return Some(start_byte + rel_idx);
                }
            }
            _ => {}
        }
    }
    None
}

fn get_field<'a>(map: &'a serde_json::Map<String, Value>, keys: &[&str]) -> Option<&'a Value> {
    for key in keys {
        if let Some(v) = map.get(*key) {
            return Some(v);
        }
    }
    None
}

fn extract_clean_string(
    map: &serde_json::Map<String, Value>,
    keys: &[&str],
    max_chars: usize,
) -> String {
    let raw = get_field(map, keys)
        .and_then(Value::as_str)
        .map(normalize_whitespace)
        .unwrap_or_default();
    let (clipped, _) = truncate_chars(&raw, max_chars);
    clipped
}

fn extract_string_list(
    map: &serde_json::Map<String, Value>,
    keys: &[&str],
    max_items: usize,
) -> Vec<String> {
    let Some(val) = get_field(map, keys) else {
        return Vec::new();
    };

    let raw_items: Vec<String> = match val {
        Value::Array(arr) => arr
            .iter()
            .filter_map(|elem| match elem {
                Value::String(s) => Some(s.clone()),
                Value::Object(obj) => get_field(obj, &["text", "step", "title", "item", "label"])
                    .and_then(Value::as_str)
                    .map(ToString::to_string),
                _ => None,
            })
            .collect(),
        Value::String(s) => s.lines().map(ToString::to_string).collect(),
        _ => Vec::new(),
    };

    let mut out = Vec::new();
    let mut seen_lower = Vec::new();
    for item in raw_items {
        let stripped = strip_list_prefix(&item);
        let normalized = normalize_whitespace(stripped);
        if normalized.is_empty() {
            continue;
        }
        let (clipped, _) = truncate_chars(&normalized, MAX_ITEM_CHARS);
        let key = clipped.to_ascii_lowercase();
        if !seen_lower.contains(&key) {
            seen_lower.push(key);
            out.push(clipped);
            if out.len() >= max_items {
                break;
            }
        }
    }
    out
}

fn strip_list_prefix(raw: &str) -> &str {
    let s = raw.trim();
    if let Some(rest) = s
        .strip_prefix("- [ ] ")
        .or_else(|| s.strip_prefix("- [x] "))
        .or_else(|| s.strip_prefix("- [X] "))
        .or_else(|| s.strip_prefix("- "))
        .or_else(|| s.strip_prefix("* "))
        .or_else(|| s.strip_prefix("• "))
    {
        return rest.trim();
    }

    let bytes = s.as_bytes();
    let mut idx = 0;
    while idx < bytes.len() && bytes[idx].is_ascii_digit() {
        idx += 1;
    }
    if idx > 0 && idx < bytes.len() && (bytes[idx] == b'.' || bytes[idx] == b')') {
        let after = &s[idx + 1..];
        if after.starts_with(' ') {
            return after.trim();
        }
    }
    s
}

fn normalize_whitespace(raw: &str) -> String {
    raw.split_whitespace().collect::<Vec<_>>().join(" ")
}

fn parse_work_mode_tolerant(val: Option<&Value>) -> WorkMode {
    let Some(raw) = val.and_then(Value::as_str) else {
        return WorkMode::Individual;
    };
    let upper = raw.trim().to_ascii_uppercase();
    if upper.contains("GROUP") || upper.contains("PBL") || upper.contains("KELOMPOK") {
        WorkMode::GroupPbl
    } else {
        WorkMode::Individual
    }
}

fn parse_task_type_tolerant(val: Option<&Value>) -> TaskType {
    let Some(raw) = val.and_then(Value::as_str) else {
        return TaskType::Other;
    };
    match raw.trim().to_ascii_uppercase().as_str() {
        "RESUME" | "RANGKUMAN" | "SUMMARY" => TaskType::Resume,
        "JOBSHEET" | "PRAKTIKUM" | "LAB" | "MODUL" => TaskType::Jobsheet,
        "JOURNAL" | "JURNAL" | "PAPER" | "REVIEW" => TaskType::Journal,
        "CODING" | "PROGRAM" | "CODE" | "IMPLEMENTASI" => TaskType::Coding,
        "PRESENTATION" | "PRESENTASI" | "SLIDE" | "PPT" => TaskType::Presentation,
        _ => TaskType::Other,
    }
}

fn parse_optional_deadline(map: &serde_json::Map<String, Value>) -> Option<String> {
    let raw = get_field(map, &["deadlineIso", "deadline_iso", "deadline"])?.as_str()?;
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    // Allow ISO datetime strings like "2027-03-15T23:59:00Z" by taking the date prefix
    let date_candidate = if trimmed.len() >= 10 {
        &trimmed[..10]
    } else {
        trimmed
    };
    CivilDate::parse_iso(date_candidate)
        .ok()
        .map(|d| d.format_iso())
}

fn parse_task_draft(map: &serde_json::Map<String, Value>) -> Result<AiTaskDraft, CoreError> {
    let title = extract_clean_string(map, &["title", "judul"], MAX_TITLE_CHARS);
    let summary = extract_clean_string(map, &["summary", "ringkasan", "notes"], MAX_SUMMARY_CHARS);
    let criteria = extract_string_list(
        map,
        &["criteria", "requirements", "syarat", "checklist"],
        MAX_CRITERIA_ITEMS,
    );

    if title.is_empty() && criteria.is_empty() {
        return Err(CoreError::invalid_input(
            "Respons AI tidak memuat judul maupun daftar syarat tugas.",
        ));
    }

    let final_title = if title.is_empty() {
        "Tugas dari Materi".to_string()
    } else {
        title
    };

    Ok(AiTaskDraft {
        title: final_title,
        summary,
        work_mode: parse_work_mode_tolerant(get_field(map, &["workMode", "work_mode"])),
        task_type: parse_task_type_tolerant(get_field(map, &["taskType", "task_type"])),
        deadline_iso: parse_optional_deadline(map),
        criteria,
    })
}

fn parse_breakdown_draft(
    map: &serde_json::Map<String, Value>,
) -> Result<AiBreakdownDraft, CoreError> {
    let summary = extract_clean_string(map, &["summary", "ringkasan"], MAX_SUMMARY_CHARS);
    let steps = extract_string_list(
        map,
        &["steps", "langkah", "subtasks", "checklist"],
        MAX_STEP_ITEMS,
    );

    if steps.is_empty() {
        return Err(CoreError::invalid_input(
            "Respons AI tidak memuat daftar langkah kerja (steps).",
        ));
    }

    let estimated_minutes = get_field(map, &["estimatedMinutes", "estimated_minutes"])
        .and_then(Value::as_u64)
        .and_then(|v| u32::try_from(v).ok())
        .filter(|&m| (5..=10_000).contains(&m));

    Ok(AiBreakdownDraft {
        summary,
        steps,
        estimated_minutes,
    })
}

fn parse_start_guide_draft(
    map: &serde_json::Map<String, Value>,
) -> Result<AiStartGuideDraft, CoreError> {
    let first_step = extract_clean_string(
        map,
        &["firstStep", "first_step", "langkahPertama"],
        MAX_SUMMARY_CHARS,
    );
    let strategy = extract_clean_string(
        map,
        &["strategy", "strategi", "approach", "summary"],
        MAX_SUMMARY_CHARS,
    );
    let checklist_focus = extract_string_list(
        map,
        &["checklistFocus", "checklist_focus", "focus", "fokus"],
        MAX_FOCUS_ITEMS,
    );
    let pitfalls = extract_string_list(
        map,
        &["pitfalls", "mistakes", "hindari", "warnings"],
        MAX_PITFALL_ITEMS,
    );

    if first_step.is_empty() && strategy.is_empty() {
        return Err(CoreError::invalid_input(
            "Respons AI tidak memuat langkah awal maupun strategi pengerjaan.",
        ));
    }

    let resolved_first = if first_step.is_empty() {
        strategy.clone()
    } else {
        first_step
    };

    Ok(AiStartGuideDraft {
        first_step: resolved_first,
        strategy,
        checklist_focus,
        pitfalls,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::envelope::ErrorCode;

    fn sample_task_context() -> AiTaskContext {
        AiTaskContext {
            title: "Jobsheet 4 Room Database Android".to_string(),
            notes: "Implementasikan DAO dan relasi 1-N dengan Compose".to_string(),
            course_name: Some("Pemrograman Mobile".to_string()),
            week_number: Some(4),
            work_mode: Some(WorkMode::Individual),
            group_name: None,
            task_type: Some(TaskType::Jobsheet),
            deadline_iso: Some("2027-03-05".to_string()),
            existing_checklist: vec!["Buat entity Course".to_string()],
        }
    }

    #[test]
    fn builds_prompt_for_all_actions_and_truncates_safely() {
        let long_material = format!("# Modul Praktikum\n{}", "Halo dunia 🚀 ".repeat(400));
        let req = BuildAiPromptRequest {
            action: AiAction::ExtractTask,
            task_context: Some(sample_task_context()),
            material_title: Some("Modul 4 Room".to_string()),
            material_markdown: Some(long_material),
            today_iso: Some("2027-02-28".to_string()),
            max_context_chars: 1_200,
        };

        let Ok(res) = build_ai_prompt(req) else {
            panic!("prompt build should succeed");
        };
        assert!(res.truncated);
        assert!(res.system_prompt.contains("JSON"));
        assert!(res.user_prompt.contains("Modul 4 Room"));
        assert!(res.user_prompt.contains("dipotong"));
    }

    #[test]
    fn rejects_breakdown_without_task_title() {
        let req = BuildAiPromptRequest {
            action: AiAction::BreakdownSteps,
            task_context: None,
            material_title: None,
            material_markdown: Some("Materi saja".to_string()),
            today_iso: None,
            max_context_chars: DEFAULT_MAX_CONTEXT_CHARS,
        };
        let Err(err) = build_ai_prompt(req) else {
            panic!("expected invalid input error");
        };
        assert_eq!(err.code, ErrorCode::InvalidInput);
    }

    #[test]
    fn validates_fenced_json_task_draft_and_sanitizes_invalid_deadline() {
        let raw = r#"
Berikut hasil ekstraksi tugasnya:
```json
{
  "title": "  Review 2 Jurnal Machine Learning  ",
  "summary": "Ringkas metodologi dan metrik evaluasi dari 2 paper terbaru.",
  "workMode": "pbl",
  "taskType": "journal",
  "deadlineIso": "2027-02-30",
  "criteria": [
    "1. Minimal 2 jurnal terindeks 2023-2026",
    "- Sertakan tabel perbandingan akurasi",
    "Minimal 2 jurnal terindeks 2023-2026",
    "   "
  ]
}
```
Semoga membantu!
"#;
        let Ok(res) = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::ExtractTask,
            raw_model_output: raw.to_string(),
        }) else {
            panic!("should validate fenced json");
        };

        let Some(draft) = res.task_draft else {
            panic!("taskDraft should be present");
        };
        assert_eq!(draft.title, "Review 2 Jurnal Machine Learning");
        assert_eq!(draft.work_mode, WorkMode::GroupPbl);
        assert_eq!(draft.task_type, TaskType::Journal);
        assert_eq!(draft.deadline_iso, None); // 2027-02-30 invalid -> safely dropped
        assert_eq!(
            draft.criteria,
            vec![
                "Minimal 2 jurnal terindeks 2023-2026",
                "Sertakan tabel perbandingan akurasi",
            ]
        );
    }

    #[test]
    fn validates_breakdown_with_prose_and_object_steps() {
        let raw = r#"Baik, ini langkahnya:
        {"summary":"Kerjakan bertahap dari skema ke UI.","steps":[{"step":"1. Definisikan Entity Room"},{"text":"2. Buat DAO dan query Flow"},{"text":"3. Uji unit test converter"}],"estimated_minutes":90}
        Selesai."#;
        let Ok(res) = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::BreakdownSteps,
            raw_model_output: raw.to_string(),
        }) else {
            panic!("should parse prose-wrapped breakdown");
        };
        let Some(draft) = res.breakdown_draft else {
            panic!("breakdownDraft expected");
        };
        assert_eq!(draft.steps.len(), 3);
        assert_eq!(draft.steps[0], "Definisikan Entity Room");
        assert_eq!(draft.estimated_minutes, Some(90));
    }

    #[test]
    fn validates_start_guide_and_accepts_valid_iso_datetime_deadline() {
        let raw = r#"{
            "firstStep": "Buka repositori dan buat branch fitur baru",
            "strategy": "Mulai dari membaca spesifikasi rubrik sebelum menulis kode.",
            "checklistFocus": ["- Cek format pengumpulan PDF", "- Uji di perangkat fisik"],
            "pitfalls": ["Lupa commit file migrasi"]
        }"#;
        let Ok(res) = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::StartGuide,
            raw_model_output: raw.to_string(),
        }) else {
            panic!("start guide should validate");
        };
        let Some(guide) = res.start_guide_draft else {
            panic!("startGuideDraft expected");
        };
        assert_eq!(
            guide.first_step,
            "Buka repositori dan buat branch fitur baru"
        );
        assert_eq!(guide.checklist_focus.len(), 2);
        assert_eq!(guide.pitfalls, vec!["Lupa commit file migrasi"]);

        // Also check valid ISO datetime prefix extraction on EXTRACT_TASK
        let task_raw = r#"{"title":"Tugas Akhir","deadlineIso":"2027-03-15T23:59:00Z","criteria":["Push repo"]}"#;
        let Ok(task_res) = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::ExtractTask,
            raw_model_output: task_raw.to_string(),
        }) else {
            panic!("task draft should validate");
        };
        assert_eq!(
            task_res.task_draft.and_then(|d| d.deadline_iso),
            Some("2027-03-15".to_string())
        );
    }

    #[test]
    fn rejects_non_json_or_empty_breakdown_gracefully() {
        let err_plain = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::StartGuide,
            raw_model_output: "Maaf, saya tidak bisa membantu saat ini.".to_string(),
        });
        assert!(err_plain.is_err());

        let err_empty_steps = validate_ai_response(ValidateAiResponseRequest {
            action: AiAction::BreakdownSteps,
            raw_model_output: r#"{"summary":"Kosong","steps":[]}"#.to_string(),
        });
        assert!(err_empty_steps.is_err());
    }
}
