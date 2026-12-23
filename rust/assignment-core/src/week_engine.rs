#![forbid(unsafe_code)]

use crate::date_utils::{epoch_ms_to_local_parts, validate_tz_offset, CivilDate, MS_PER_HOUR};
use crate::envelope::{decode_request, encode_result, CoreError};
use crate::models::{
    default_total_weeks, default_wib_offset_minutes, MilestoneKind, UrgencyLevel, WorkMode,
};
use serde::{Deserialize, Serialize};

const MAX_TOTAL_WEEKS: u32 = 52;
const PBL_URGENCY_BONUS: i32 = 15;

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MilestoneInput {
    pub week: u32,
    pub label: String,
    #[serde(default)]
    pub kind: Option<MilestoneKind>,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WeekPlanRequest {
    pub semester_start_iso: String,
    pub today_iso: String,
    #[serde(default = "default_total_weeks")]
    pub total_weeks: u32,
    #[serde(default)]
    pub milestones: Vec<MilestoneInput>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum SemesterStatus {
    BeforeSemester,
    Active,
    AfterSemester,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MilestoneSummary {
    pub week: u32,
    pub label: String,
    pub kind: MilestoneKind,
    pub start_date_iso: String,
    pub end_date_iso: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WeekRange {
    pub week_number: u32,
    pub start_date_iso: String,
    pub end_date_iso: String,
    pub is_current: bool,
    pub milestones: Vec<MilestoneSummary>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WeekPlanResponse {
    pub semester_status: SemesterStatus,
    pub current_week: Option<u32>,
    pub focus_week: u32,
    pub days_until_next_milestone: Option<i64>,
    pub next_milestone: Option<MilestoneSummary>,
    pub weeks: Vec<WeekRange>,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TaskUrgencyInput {
    pub id: i64,
    pub work_mode: WorkMode,
    #[serde(default)]
    pub deadline_epoch_ms: Option<i64>,
    pub is_done: bool,
    pub week_number: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UrgencyRequest {
    pub now_epoch_ms: i64,
    #[serde(default)]
    pub current_week: Option<u32>,
    #[serde(default = "default_wib_offset_minutes")]
    pub timezone_offset_minutes: i32,
    pub tasks: Vec<TaskUrgencyInput>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TaskUrgencyScore {
    pub task_id: i64,
    pub level: UrgencyLevel,
    pub score: i32,
    pub hours_until_deadline: Option<i64>,
}

fn infer_milestone_kind(label: &str) -> MilestoneKind {
    let lower = label.to_ascii_lowercase();
    if lower.contains("uts") {
        MilestoneKind::Uts
    } else if lower.contains("uas") {
        MilestoneKind::Uas
    } else if lower.contains("pbl") {
        MilestoneKind::Pbl
    } else {
        MilestoneKind::Custom
    }
}

fn week_bounds(semester_start: CivilDate, week_number: u32) -> (CivilDate, CivilDate) {
    let offset_days = i64::from(week_number.saturating_sub(1)) * 7;
    let start = semester_start.add_days(offset_days);
    let end = start.add_days(6);
    (start, end)
}

pub fn compute_week_plan(request: &WeekPlanRequest) -> Result<WeekPlanResponse, CoreError> {
    if request.total_weeks == 0 || request.total_weeks > MAX_TOTAL_WEEKS {
        return Err(CoreError::out_of_range(format!(
            "totalWeeks harus berada di rentang 1..={MAX_TOTAL_WEEKS}, diterima: {}",
            request.total_weeks
        )));
    }

    let semester_start = CivilDate::parse_iso(&request.semester_start_iso)?;
    let today = CivilDate::parse_iso(&request.today_iso)?;

    let mut indexed_milestones: Vec<(usize, MilestoneSummary, CivilDate, CivilDate)> =
        Vec::with_capacity(request.milestones.len());

    for (idx, item) in request.milestones.iter().enumerate() {
        if item.week == 0 || item.week > request.total_weeks {
            return Err(CoreError::out_of_range(format!(
                "Minggu milestone ({}) harus berada di rentang 1..={}",
                item.week, request.total_weeks
            )));
        }
        let trimmed_label = item.label.trim();
        if trimmed_label.is_empty() {
            return Err(CoreError::invalid_input(
                "Label milestone tidak boleh kosong",
            ));
        }

        let (m_start, m_end) = week_bounds(semester_start, item.week);
        let summary = MilestoneSummary {
            week: item.week,
            label: trimmed_label.to_string(),
            kind: item
                .kind
                .unwrap_or_else(|| infer_milestone_kind(trimmed_label)),
            start_date_iso: m_start.format_iso(),
            end_date_iso: m_end.format_iso(),
        };
        indexed_milestones.push((idx, summary, m_start, m_end));
    }

    indexed_milestones.sort_by_key(|(idx, summary, _, _)| (summary.week, *idx));

    let days_from_start = today.days_since(semester_start);
    let total_days = i64::from(request.total_weeks) * 7;

    let (semester_status, current_week, focus_week) = if days_from_start < 0 {
        (SemesterStatus::BeforeSemester, None, 1)
    } else if days_from_start >= total_days {
        (SemesterStatus::AfterSemester, None, request.total_weeks)
    } else {
        let week_num = (days_from_start / 7) as u32 + 1;
        (SemesterStatus::Active, Some(week_num), week_num)
    };

    let mut weeks = Vec::with_capacity(request.total_weeks as usize);
    for week_number in 1..=request.total_weeks {
        let (start, end) = week_bounds(semester_start, week_number);
        let week_milestones: Vec<MilestoneSummary> = indexed_milestones
            .iter()
            .filter(|(_, summary, _, _)| summary.week == week_number)
            .map(|(_, summary, _, _)| summary.clone())
            .collect();

        weeks.push(WeekRange {
            week_number,
            start_date_iso: start.format_iso(),
            end_date_iso: end.format_iso(),
            is_current: current_week == Some(week_number),
            milestones: week_milestones,
        });
    }

    let next_entry = indexed_milestones
        .iter()
        .find(|(_, _, _, m_end)| *m_end >= today);

    let (next_milestone, days_until_next_milestone) = match next_entry {
        Some((_, summary, m_start, _)) => {
            let days = if today < *m_start {
                m_start.days_since(today)
            } else {
                0
            };
            (Some(summary.clone()), Some(days))
        }
        None => (None, None),
    };

    Ok(WeekPlanResponse {
        semester_status,
        current_week,
        focus_week,
        days_until_next_milestone,
        next_milestone,
        weeks,
    })
}

pub fn compute_week_plan_json(raw_json: &str) -> String {
    let result =
        decode_request::<WeekPlanRequest>(raw_json).and_then(|req| compute_week_plan(&req));
    encode_result(result)
}

pub fn compute_tasks_urgency(request: &UrgencyRequest) -> Result<Vec<TaskUrgencyScore>, CoreError> {
    if request.now_epoch_ms < 0 {
        return Err(CoreError::out_of_range(
            "nowEpochMs tidak boleh bernilai negatif",
        ));
    }
    validate_tz_offset(request.timezone_offset_minutes)?;
    let (now_date, _, _) =
        epoch_ms_to_local_parts(request.now_epoch_ms, request.timezone_offset_minutes)?;

    let mut scores = Vec::with_capacity(request.tasks.len());

    for task in &request.tasks {
        if task.is_done {
            scores.push(TaskUrgencyScore {
                task_id: task.id,
                level: UrgencyLevel::Completed,
                score: 0,
                hours_until_deadline: None,
            });
            continue;
        }

        let pbl_bonus = if task.work_mode == WorkMode::GroupPbl {
            PBL_URGENCY_BONUS
        } else {
            0
        };

        let Some(deadline_ms) = task.deadline_epoch_ms else {
            let base = if request
                .current_week
                .is_some_and(|cw| task.week_number <= cw)
            {
                300
            } else {
                150
            };
            scores.push(TaskUrgencyScore {
                task_id: task.id,
                level: UrgencyLevel::Unscheduled,
                score: base + pbl_bonus,
                hours_until_deadline: None,
            });
            continue;
        };

        let diff_ms = deadline_ms - request.now_epoch_ms;
        let hours = diff_ms / MS_PER_HOUR;

        let (level, base_score) = if diff_ms < 0 {
            let overdue_hours = (-hours).clamp(0, 300) as i32;
            (UrgencyLevel::Overdue, 1000 + overdue_hours)
        } else {
            let (dl_date, _, _) =
                epoch_ms_to_local_parts(deadline_ms, request.timezone_offset_minutes)?;
            if dl_date == now_date || diff_ms <= 24 * MS_PER_HOUR {
                (
                    UrgencyLevel::DueToday,
                    800 + (24 - hours.clamp(0, 24)) as i32,
                )
            } else if diff_ms <= 72 * MS_PER_HOUR {
                (
                    UrgencyLevel::DueSoon,
                    600 + (72 - hours.clamp(0, 72)) as i32,
                )
            } else if diff_ms <= 168 * MS_PER_HOUR {
                (
                    UrgencyLevel::ThisWeek,
                    400 + (168 - hours.clamp(0, 168)) as i32,
                )
            } else {
                (UrgencyLevel::Upcoming, 200)
            }
        };

        scores.push(TaskUrgencyScore {
            task_id: task.id,
            level,
            score: base_score + pbl_bonus,
            hours_until_deadline: Some(hours),
        });
    }

    Ok(scores)
}

pub fn compute_tasks_urgency_json(raw_json: &str) -> String {
    let result =
        decode_request::<UrgencyRequest>(raw_json).and_then(|req| compute_tasks_urgency(&req));
    encode_result(result)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::date_utils::local_datetime_to_epoch_ms;
    use crate::envelope::ErrorCode;
    use serde_json::Value;

    fn sample_milestones() -> Vec<MilestoneInput> {
        vec![
            MilestoneInput {
                week: 17,
                label: "UAS".to_string(),
                kind: None,
            },
            MilestoneInput {
                week: 8,
                label: "UTS".to_string(),
                kind: None,
            },
            MilestoneInput {
                week: 16,
                label: "Presentasi PBL".to_string(),
                kind: None,
            },
        ]
    }

    #[test]
    fn computes_active_week_and_next_milestone_countdown() {
        let req = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-03-01".to_string(), // Week 4 start (21 days after Feb 8)
            total_weeks: 17,
            milestones: sample_milestones(),
        };

        let Ok(plan) = compute_week_plan(&req) else {
            panic!("valid week plan should succeed");
        };

        assert_eq!(plan.semester_status, SemesterStatus::Active);
        assert_eq!(plan.current_week, Some(4));
        assert_eq!(plan.focus_week, 4);
        assert_eq!(plan.weeks.len(), 17);
        assert_eq!(plan.weeks[0].start_date_iso, "2027-02-08");
        assert_eq!(plan.weeks[0].end_date_iso, "2027-02-14");
        assert!(plan.weeks[3].is_current);

        // Week 8 (UTS) starts 2027-03-29 -> 28 days after 2027-03-01
        assert_eq!(plan.days_until_next_milestone, Some(28));
        let Some(next_m) = plan.next_milestone else {
            panic!("expected UTS milestone");
        };
        assert_eq!(next_m.week, 8);
        assert_eq!(next_m.kind, MilestoneKind::Uts);
        assert_eq!(next_m.start_date_iso, "2027-03-29");
    }

    #[test]
    fn milestone_countdown_is_zero_inside_milestone_week_and_advances_after() {
        // Inside Week 8 (2027-03-29..=2027-04-04)
        let req_during = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-04-01".to_string(),
            total_weeks: 17,
            milestones: sample_milestones(),
        };
        let Ok(plan_during) = compute_week_plan(&req_during) else {
            panic!("should succeed during UTS week");
        };
        assert_eq!(plan_during.current_week, Some(8));
        assert_eq!(plan_during.days_until_next_milestone, Some(0));
        assert_eq!(
            plan_during.next_milestone.as_ref().map(|m| m.kind),
            Some(MilestoneKind::Uts)
        );

        // First day of Week 9 (2027-04-05) -> advances to Presentasi PBL (Week 16)
        let req_after = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-04-05".to_string(),
            total_weeks: 17,
            milestones: sample_milestones(),
        };
        let Ok(plan_after) = compute_week_plan(&req_after) else {
            panic!("should succeed in week 9");
        };
        assert_eq!(plan_after.current_week, Some(9));
        let Some(next_m) = plan_after.next_milestone else {
            panic!("expected PBL milestone");
        };
        assert_eq!(next_m.week, 16);
        assert_eq!(next_m.kind, MilestoneKind::Pbl);
        assert_eq!(plan_after.days_until_next_milestone, Some(49));
    }

    #[test]
    fn handles_before_and_after_semester_bounds() {
        let req_before = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-02-01".to_string(),
            total_weeks: 17,
            milestones: sample_milestones(),
        };
        let Ok(before) = compute_week_plan(&req_before) else {
            panic!("before semester should succeed");
        };
        assert_eq!(before.semester_status, SemesterStatus::BeforeSemester);
        assert_eq!(before.current_week, None);
        assert_eq!(before.focus_week, 1);

        let req_after = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-07-01".to_string(),
            total_weeks: 17,
            milestones: sample_milestones(),
        };
        let Ok(after) = compute_week_plan(&req_after) else {
            panic!("after semester should succeed");
        };
        assert_eq!(after.semester_status, SemesterStatus::AfterSemester);
        assert_eq!(after.current_week, None);
        assert_eq!(after.focus_week, 17);
        assert_eq!(after.next_milestone, None);
        assert_eq!(after.days_until_next_milestone, None);
    }

    #[test]
    fn rejects_invalid_week_plan_inputs_with_structured_error() {
        let bad_total = WeekPlanRequest {
            semester_start_iso: "2027-02-08".to_string(),
            today_iso: "2027-02-10".to_string(),
            total_weeks: 0,
            milestones: vec![],
        };
        let Err(err) = compute_week_plan(&bad_total) else {
            panic!("expected error for totalWeeks=0");
        };
        assert_eq!(err.code, ErrorCode::OutOfRange);

        let json_out =
            compute_week_plan_json(r#"{"semesterStartIso":"2027-02-29","todayIso":"2027-02-10"}"#);
        let Ok(parsed) = serde_json::from_str::<Value>(&json_out) else {
            panic!("expected valid envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(false));
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("code"))
                .and_then(Value::as_str),
            Some("INVALID_DATE")
        );
    }

    #[test]
    fn scores_all_seven_urgency_levels_deterministically() {
        let Ok(now_date) = CivilDate::parse_iso("2027-03-01") else {
            panic!("valid date");
        };
        let Ok(now_ms) = local_datetime_to_epoch_ms(now_date, 9, 0, 420) else {
            panic!("valid now_ms");
        };

        let req = UrgencyRequest {
            now_epoch_ms: now_ms,
            current_week: Some(4),
            timezone_offset_minutes: 420,
            tasks: vec![
                TaskUrgencyInput {
                    id: 1,
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(now_ms - 5 * MS_PER_HOUR),
                    is_done: false,
                    week_number: 4,
                },
                TaskUrgencyInput {
                    id: 2,
                    work_mode: WorkMode::GroupPbl,
                    deadline_epoch_ms: Some(now_ms + 6 * MS_PER_HOUR),
                    is_done: false,
                    week_number: 4,
                },
                TaskUrgencyInput {
                    id: 3,
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(now_ms + 48 * MS_PER_HOUR),
                    is_done: false,
                    week_number: 4,
                },
                TaskUrgencyInput {
                    id: 4,
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(now_ms + 120 * MS_PER_HOUR),
                    is_done: false,
                    week_number: 5,
                },
                TaskUrgencyInput {
                    id: 5,
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(now_ms + 240 * MS_PER_HOUR),
                    is_done: false,
                    week_number: 6,
                },
                TaskUrgencyInput {
                    id: 6,
                    work_mode: WorkMode::GroupPbl,
                    deadline_epoch_ms: None,
                    is_done: false,
                    week_number: 3,
                },
                TaskUrgencyInput {
                    id: 7,
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(now_ms - MS_PER_HOUR),
                    is_done: true,
                    week_number: 3,
                },
            ],
        };

        let Ok(scores) = compute_tasks_urgency(&req) else {
            panic!("urgency scoring should succeed");
        };

        assert_eq!(scores[0].level, UrgencyLevel::Overdue);
        assert_eq!(scores[1].level, UrgencyLevel::DueToday);
        assert_eq!(scores[2].level, UrgencyLevel::DueSoon);
        assert_eq!(scores[3].level, UrgencyLevel::ThisWeek);
        assert_eq!(scores[4].level, UrgencyLevel::Upcoming);
        assert_eq!(scores[5].level, UrgencyLevel::Unscheduled);
        assert_eq!(scores[6].level, UrgencyLevel::Completed);

        assert!(scores[0].score > scores[1].score);
        assert!(scores[1].score > scores[2].score);
        assert!(scores[2].score > scores[3].score);
        assert!(scores[3].score > scores[5].score);
        assert_eq!(scores[5].score, 315); // 300 current/past week + 15 PBL bonus
        assert_eq!(scores[6].score, 0);
    }
}
