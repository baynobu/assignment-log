#![deny(clippy::unwrap_used, clippy::expect_used)]

pub mod ai_schema;
pub mod date_utils;
pub mod envelope;
pub mod ffi;
pub mod html_to_md;
pub mod models;
pub mod quick_parser;
pub mod reminder_engine;
pub mod week_engine;

pub use ai_schema::{
    build_ai_prompt, build_ai_prompt_json, validate_ai_response, validate_ai_response_json,
    AiAction, AiBreakdownDraft, AiStartGuideDraft, AiTaskContext, AiTaskDraft,
    BuildAiPromptRequest, BuildAiPromptResponse, ValidateAiResponseRequest,
    ValidateAiResponseResult,
};
pub use date_utils::CivilDate;
pub use envelope::{decode_request, encode_result, ApiEnvelope, CoreError, ErrorCode};
pub use html_to_md::{
    convert_html_to_markdown, convert_html_to_markdown_json, HtmlToMarkdownRequest,
    HtmlToMarkdownResponse,
};
pub use models::{MilestoneKind, ReminderKind, TaskType, UrgencyLevel, WorkMode};
pub use quick_parser::{
    parse_quick_input, parse_quick_input_json, KnownCourse, QuickParseRequest, QuickParseResponse,
};
pub use reminder_engine::{
    compute_reminders, compute_reminders_json, ReminderRequest, ReminderSettings,
    ReminderTaskInput, ScheduledReminder,
};
pub use week_engine::{
    compute_tasks_urgency, compute_tasks_urgency_json, compute_week_plan, compute_week_plan_json,
    MilestoneInput, MilestoneSummary, SemesterStatus, TaskUrgencyInput, TaskUrgencyScore,
    UrgencyRequest, WeekPlanRequest, WeekPlanResponse, WeekRange,
};
