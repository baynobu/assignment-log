#![forbid(unsafe_code)]

use serde::{Deserialize, Serialize};

pub const DEFAULT_TOTAL_WEEKS: u32 = 17;
pub const DEFAULT_WIB_OFFSET_MINUTES: i32 = 420;

pub const fn default_total_weeks() -> u32 {
    DEFAULT_TOTAL_WEEKS
}

pub const fn default_wib_offset_minutes() -> i32 {
    DEFAULT_WIB_OFFSET_MINUTES
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum WorkMode {
    Individual,
    GroupPbl,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum TaskType {
    Resume,
    Jobsheet,
    Journal,
    Coding,
    Presentation,
    Other,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum MilestoneKind {
    Uts,
    Uas,
    Pbl,
    Custom,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum UrgencyLevel {
    Overdue,
    DueToday,
    DueSoon,
    ThisWeek,
    Upcoming,
    Unscheduled,
    Completed,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ReminderKind {
    DeadlineH3,
    DeadlineH1,
    DeadlineH0,
    DailyDigest,
    WeeklyUnscheduled,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn serializes_enums_in_screaming_snake_case() {
        let Ok(work_mode) = serde_json::to_string(&WorkMode::GroupPbl) else {
            panic!("failed to serialize WorkMode");
        };
        assert_eq!(work_mode, "\"GROUP_PBL\"");

        let Ok(task_type) = serde_json::to_string(&TaskType::Jobsheet) else {
            panic!("failed to serialize TaskType");
        };
        assert_eq!(task_type, "\"JOBSHEET\"");

        let Ok(reminder_kind) = serde_json::to_string(&ReminderKind::DeadlineH3) else {
            panic!("failed to serialize ReminderKind");
        };
        assert_eq!(reminder_kind, "\"DEADLINE_H3\"");

        let Ok(urgency) = serde_json::to_string(&UrgencyLevel::DueToday) else {
            panic!("failed to serialize UrgencyLevel");
        };
        assert_eq!(urgency, "\"DUE_TODAY\"");
    }
}
