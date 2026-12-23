#![forbid(unsafe_code)]

use crate::date_utils::{
    epoch_ms_to_local_parts, local_datetime_to_epoch_ms, validate_tz_offset, MS_PER_HOUR,
};
use crate::envelope::{decode_request, encode_result, CoreError};
use crate::models::{default_wib_offset_minutes, ReminderKind, WorkMode};
use serde::{Deserialize, Serialize};

const H3_LEAD_HOURS: i64 = 72;
const H1_LEAD_HOURS: i64 = 24;

const fn default_true() -> bool {
    true
}

const fn default_digest_hour() -> u8 {
    7
}

const fn default_weekly_unscheduled_day() -> u8 {
    6
}

const fn default_unscheduled_hour() -> u8 {
    19
}

const fn default_h0_lead_hours() -> u8 {
    3
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReminderTaskInput {
    pub id: i64,
    pub title: String,
    pub work_mode: WorkMode,
    #[serde(default)]
    pub deadline_epoch_ms: Option<i64>,
    pub is_done: bool,
    pub week_number: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReminderSettings {
    #[serde(default = "default_true")]
    pub digest_enabled: bool,
    #[serde(default = "default_digest_hour")]
    pub digest_hour: u8,
    #[serde(default)]
    pub digest_minute: u8,
    #[serde(default = "default_true")]
    pub unscheduled_reminder_enabled: bool,
    #[serde(default = "default_weekly_unscheduled_day")]
    pub weekly_unscheduled_day: u8,
    #[serde(default = "default_unscheduled_hour")]
    pub unscheduled_hour: u8,
    #[serde(default)]
    pub unscheduled_minute: u8,
    #[serde(default = "default_h0_lead_hours")]
    pub h0_lead_hours: u8,
    #[serde(default = "default_wib_offset_minutes")]
    pub timezone_offset_minutes: i32,
}

impl Default for ReminderSettings {
    fn default() -> Self {
        Self {
            digest_enabled: default_true(),
            digest_hour: default_digest_hour(),
            digest_minute: 0,
            unscheduled_reminder_enabled: default_true(),
            weekly_unscheduled_day: default_weekly_unscheduled_day(),
            unscheduled_hour: default_unscheduled_hour(),
            unscheduled_minute: 0,
            h0_lead_hours: default_h0_lead_hours(),
            timezone_offset_minutes: default_wib_offset_minutes(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReminderRequest {
    pub tasks: Vec<ReminderTaskInput>,
    pub now_epoch_ms: i64,
    #[serde(default)]
    pub settings: ReminderSettings,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ScheduledReminder {
    pub id: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub task_id: Option<i64>,
    pub kind: ReminderKind,
    pub trigger_at_epoch_ms: i64,
    pub title: String,
    pub body: String,
}

fn validate_settings(settings: &ReminderSettings) -> Result<(), CoreError> {
    if settings.digest_hour > 23 {
        return Err(CoreError::out_of_range(format!(
            "digestHour harus 0..=23, diterima: {}",
            settings.digest_hour
        )));
    }
    if settings.digest_minute > 59 {
        return Err(CoreError::out_of_range(format!(
            "digestMinute harus 0..=59, diterima: {}",
            settings.digest_minute
        )));
    }
    if !(1..=7).contains(&settings.weekly_unscheduled_day) {
        return Err(CoreError::out_of_range(format!(
            "weeklyUnscheduledDay harus 1..=7 (ISO Senin..Minggu), diterima: {}",
            settings.weekly_unscheduled_day
        )));
    }
    if settings.unscheduled_hour > 23 {
        return Err(CoreError::out_of_range(format!(
            "unscheduledHour harus 0..=23, diterima: {}",
            settings.unscheduled_hour
        )));
    }
    if settings.unscheduled_minute > 59 {
        return Err(CoreError::out_of_range(format!(
            "unscheduledMinute harus 0..=59, diterima: {}",
            settings.unscheduled_minute
        )));
    }
    if !(1..=12).contains(&settings.h0_lead_hours) {
        return Err(CoreError::out_of_range(format!(
            "h0LeadHours harus 1..=12, diterima: {}",
            settings.h0_lead_hours
        )));
    }
    validate_tz_offset(settings.timezone_offset_minutes)
}

pub fn compute_reminders(request: &ReminderRequest) -> Result<Vec<ScheduledReminder>, CoreError> {
    if request.now_epoch_ms < 0 {
        return Err(CoreError::out_of_range(
            "nowEpochMs tidak boleh bernilai negatif",
        ));
    }
    validate_settings(&request.settings)?;

    let active_tasks: Vec<&ReminderTaskInput> =
        request.tasks.iter().filter(|task| !task.is_done).collect();
    if active_tasks.is_empty() {
        return Ok(Vec::new());
    }

    let mut reminders = Vec::new();
    let now = request.now_epoch_ms;
    let settings = &request.settings;

    // 1. Tiered deadline reminders (H-3, H-1, H-0)
    for task in &active_tasks {
        let Some(deadline_ms) = task.deadline_epoch_ms else {
            continue;
        };
        if deadline_ms <= now {
            continue;
        }

        let display_title = {
            let trimmed = task.title.trim();
            if trimmed.is_empty() {
                "Tugas tanpa judul"
            } else {
                trimmed
            }
        };
        let prefix = if task.work_mode == WorkMode::GroupPbl {
            "[PBL] "
        } else {
            ""
        };

        let tiers = [
            (
                ReminderKind::DeadlineH3,
                format!("task-{}-h3", task.id),
                deadline_ms - H3_LEAD_HOURS * MS_PER_HOUR,
                format!("{prefix}H-3 Deadline Tugas"),
                format!(
                    "{display_title} (Minggu {}) jatuh tempo 3 hari lagi.",
                    task.week_number
                ),
            ),
            (
                ReminderKind::DeadlineH1,
                format!("task-{}-h1", task.id),
                deadline_ms - H1_LEAD_HOURS * MS_PER_HOUR,
                format!("{prefix}Besok Deadline!"),
                format!(
                    "{display_title} (Minggu {}) jatuh tempo dalam 24 jam.",
                    task.week_number
                ),
            ),
            (
                ReminderKind::DeadlineH0,
                format!("task-{}-h0", task.id),
                deadline_ms - i64::from(settings.h0_lead_hours) * MS_PER_HOUR,
                format!("{prefix}Segera Kumpulkan!"),
                format!(
                    "{display_title} jatuh tempo dalam {} jam.",
                    settings.h0_lead_hours
                ),
            ),
        ];

        for (kind, id, trigger_at_epoch_ms, title, body) in tiers {
            if trigger_at_epoch_ms > now {
                reminders.push(ScheduledReminder {
                    id,
                    task_id: Some(task.id),
                    kind,
                    trigger_at_epoch_ms,
                    title,
                    body,
                });
            }
        }
    }

    let (now_date, _, _) = epoch_ms_to_local_parts(now, settings.timezone_offset_minutes)?;

    // 2. Daily morning digest
    if settings.digest_enabled {
        let today_digest = local_datetime_to_epoch_ms(
            now_date,
            settings.digest_hour,
            settings.digest_minute,
            settings.timezone_offset_minutes,
        )?;
        let trigger_at_epoch_ms = if today_digest > now {
            today_digest
        } else {
            local_datetime_to_epoch_ms(
                now_date.add_days(1),
                settings.digest_hour,
                settings.digest_minute,
                settings.timezone_offset_minutes,
            )?
        };

        let due_soon_count = active_tasks
            .iter()
            .filter(|task| {
                task.deadline_epoch_ms
                    .is_some_and(|dl| dl <= now + H3_LEAD_HOURS * MS_PER_HOUR)
            })
            .count();
        let pbl_count = active_tasks
            .iter()
            .filter(|task| task.work_mode == WorkMode::GroupPbl)
            .count();

        reminders.push(ScheduledReminder {
            id: "digest-daily".to_string(),
            task_id: None,
            kind: ReminderKind::DailyDigest,
            trigger_at_epoch_ms,
            title: "Ringkasan Tugas Hari Ini".to_string(),
            body: format!(
                "{} tugas aktif ({due_soon_count} mendekati deadline, {pbl_count} kelompok/PBL).",
                active_tasks.len()
            ),
        });
    }

    // 3. Weekly unscheduled tasks reminder (for tasks without deadline)
    let unscheduled: Vec<&ReminderTaskInput> = active_tasks
        .iter()
        .copied()
        .filter(|task| task.deadline_epoch_ms.is_none())
        .collect();

    if settings.unscheduled_reminder_enabled && !unscheduled.is_empty() {
        let mut days_ahead = (i64::from(settings.weekly_unscheduled_day)
            - i64::from(now_date.iso_weekday()))
        .rem_euclid(7);
        let mut candidate_ms = local_datetime_to_epoch_ms(
            now_date.add_days(days_ahead),
            settings.unscheduled_hour,
            settings.unscheduled_minute,
            settings.timezone_offset_minutes,
        )?;
        if candidate_ms <= now {
            days_ahead += 7;
            candidate_ms = local_datetime_to_epoch_ms(
                now_date.add_days(days_ahead),
                settings.unscheduled_hour,
                settings.unscheduled_minute,
                settings.timezone_offset_minutes,
            )?;
        }

        let first_title = unscheduled
            .first()
            .map(|t| t.title.trim())
            .filter(|t| !t.is_empty())
            .unwrap_or("Tugas tanpa deadline");
        let body = if unscheduled.len() == 1 {
            format!("Ada 1 tugas tanpa deadline yang belum selesai: {first_title}.")
        } else {
            format!(
                "Ada {} tugas tanpa deadline yang belum selesai (mis. {first_title}).",
                unscheduled.len()
            )
        };

        reminders.push(ScheduledReminder {
            id: "weekly-unscheduled".to_string(),
            task_id: None,
            kind: ReminderKind::WeeklyUnscheduled,
            trigger_at_epoch_ms: candidate_ms,
            title: "Cek Tugas Tanpa Deadline".to_string(),
            body,
        });
    }

    reminders.sort_by(|a, b| {
        a.trigger_at_epoch_ms
            .cmp(&b.trigger_at_epoch_ms)
            .then_with(|| a.id.cmp(&b.id))
    });

    Ok(reminders)
}

pub fn compute_reminders_json(raw_json: &str) -> String {
    let result =
        decode_request::<ReminderRequest>(raw_json).and_then(|req| compute_reminders(&req));
    encode_result(result)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::date_utils::CivilDate;
    use crate::envelope::ErrorCode;
    use serde_json::Value;

    fn wib_ms(iso_date: &str, hour: u8, minute: u8) -> i64 {
        let Ok(date) = CivilDate::parse_iso(iso_date) else {
            panic!("invalid test date {iso_date}");
        };
        let Ok(ms) = local_datetime_to_epoch_ms(date, hour, minute, 420) else {
            panic!("invalid test time");
        };
        ms
    }

    #[test]
    fn schedules_h3_h1_h0_for_future_pbl_task_and_skips_completed() {
        let now = wib_ms("2027-02-08", 8, 0); // Monday 08:00 WIB
        let dl_far = wib_ms("2027-02-15", 23, 0); // 7 days ahead -> H3, H1, H0 all future
        let dl_near = wib_ms("2027-02-10", 8, 0); // 48h ahead -> H3 past, H1 & H0 future

        let req = ReminderRequest {
            now_epoch_ms: now,
            settings: ReminderSettings {
                digest_enabled: false,
                unscheduled_reminder_enabled: false,
                ..ReminderSettings::default()
            },
            tasks: vec![
                ReminderTaskInput {
                    id: 10,
                    title: "Review Jurnal ML".to_string(),
                    work_mode: WorkMode::GroupPbl,
                    deadline_epoch_ms: Some(dl_far),
                    is_done: false,
                    week_number: 1,
                },
                ReminderTaskInput {
                    id: 11,
                    title: "Jobsheet 1".to_string(),
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(dl_near),
                    is_done: false,
                    week_number: 1,
                },
                ReminderTaskInput {
                    id: 12,
                    title: "Sudah selesai".to_string(),
                    work_mode: WorkMode::Individual,
                    deadline_epoch_ms: Some(dl_far),
                    is_done: true,
                    week_number: 1,
                },
            ],
        };

        let Ok(reminders) = compute_reminders(&req) else {
            panic!("compute_reminders should succeed");
        };

        // Task 10: 3 tiers; Task 11: 2 tiers (H1, H0); Task 12: 0 tiers
        assert_eq!(reminders.len(), 5);
        assert!(reminders.iter().all(|r| r.task_id != Some(12)));
        assert!(reminders.iter().all(|r| r.trigger_at_epoch_ms > now));

        // Sorted ascending by trigger_at_epoch_ms
        for pair in reminders.windows(2) {
            assert!(pair[0].trigger_at_epoch_ms <= pair[1].trigger_at_epoch_ms);
        }

        let Some(pbl_h3) = reminders.iter().find(|r| r.id == "task-10-h3") else {
            panic!("expected task-10-h3");
        };
        assert_eq!(pbl_h3.kind, ReminderKind::DeadlineH3);
        assert!(pbl_h3.title.starts_with("[PBL] "));
    }

    #[test]
    fn rolls_daily_digest_to_tomorrow_when_past_digest_hour() {
        // Before 07:00 WIB -> schedules today at 07:00 WIB
        let morning_early = wib_ms("2027-02-08", 6, 30);
        let task = ReminderTaskInput {
            id: 1,
            title: "Resume BI".to_string(),
            work_mode: WorkMode::Individual,
            deadline_epoch_ms: None,
            is_done: false,
            week_number: 1,
        };
        let req_before = ReminderRequest {
            now_epoch_ms: morning_early,
            settings: ReminderSettings {
                digest_enabled: true,
                digest_hour: 7,
                digest_minute: 0,
                unscheduled_reminder_enabled: false,
                ..ReminderSettings::default()
            },
            tasks: vec![task.clone()],
        };
        let Ok(before) = compute_reminders(&req_before) else {
            panic!("should schedule today digest");
        };
        assert_eq!(before.len(), 1);
        assert_eq!(before[0].kind, ReminderKind::DailyDigest);
        assert_eq!(before[0].task_id, None);
        assert_eq!(before[0].trigger_at_epoch_ms, wib_ms("2027-02-08", 7, 0));

        // After 07:00 WIB -> schedules tomorrow at 07:00 WIB
        let morning_late = wib_ms("2027-02-08", 8, 15);
        let req_after = ReminderRequest {
            now_epoch_ms: morning_late,
            settings: req_before.settings,
            tasks: vec![task],
        };
        let Ok(after) = compute_reminders(&req_after) else {
            panic!("should schedule tomorrow digest");
        };
        assert_eq!(after.len(), 1);
        assert_eq!(after[0].trigger_at_epoch_ms, wib_ms("2027-02-09", 7, 0));
    }

    #[test]
    fn schedules_weekly_unscheduled_reminder_on_target_iso_weekday() {
        // 2027-02-08 is Monday (weekday 1); target Saturday (weekday 6) at 19:00 WIB -> 2027-02-13 19:00 WIB
        let now = wib_ms("2027-02-08", 10, 0);
        let req = ReminderRequest {
            now_epoch_ms: now,
            settings: ReminderSettings {
                digest_enabled: false,
                unscheduled_reminder_enabled: true,
                weekly_unscheduled_day: 6,
                unscheduled_hour: 19,
                unscheduled_minute: 0,
                ..ReminderSettings::default()
            },
            tasks: vec![ReminderTaskInput {
                id: 5,
                title: "Jobsheet Praktikum 2".to_string(),
                work_mode: WorkMode::Individual,
                deadline_epoch_ms: None,
                is_done: false,
                week_number: 1,
            }],
        };

        let Ok(reminders) = compute_reminders(&req) else {
            panic!("weekly unscheduled should succeed");
        };
        assert_eq!(reminders.len(), 1);
        assert_eq!(reminders[0].id, "weekly-unscheduled");
        assert_eq!(reminders[0].kind, ReminderKind::WeeklyUnscheduled);
        assert_eq!(reminders[0].task_id, None);
        assert_eq!(
            reminders[0].trigger_at_epoch_ms,
            wib_ms("2027-02-13", 19, 0)
        );

        // If already Saturday 20:00 WIB -> pushes to next Saturday 2027-02-20 19:00 WIB
        let sat_late = wib_ms("2027-02-13", 20, 0);
        let req_next = ReminderRequest {
            now_epoch_ms: sat_late,
            ..req
        };
        let Ok(next_week) = compute_reminders(&req_next) else {
            panic!("next week unscheduled should succeed");
        };
        assert_eq!(
            next_week[0].trigger_at_epoch_ms,
            wib_ms("2027-02-20", 19, 0)
        );
    }

    #[test]
    fn returns_empty_when_all_tasks_are_done_and_validates_settings() {
        let req_done = ReminderRequest {
            now_epoch_ms: wib_ms("2027-02-08", 9, 0),
            settings: ReminderSettings::default(),
            tasks: vec![ReminderTaskInput {
                id: 1,
                title: "Done".to_string(),
                work_mode: WorkMode::Individual,
                deadline_epoch_ms: None,
                is_done: true,
                week_number: 1,
            }],
        };
        let Ok(empty) = compute_reminders(&req_done) else {
            panic!("all-done should return empty vec");
        };
        assert!(empty.is_empty());

        let bad_settings = ReminderRequest {
            now_epoch_ms: wib_ms("2027-02-08", 9, 0),
            settings: ReminderSettings {
                weekly_unscheduled_day: 9,
                ..ReminderSettings::default()
            },
            tasks: vec![],
        };
        let Err(err) = compute_reminders(&bad_settings) else {
            panic!("invalid weekday must fail");
        };
        assert_eq!(err.code, ErrorCode::OutOfRange);

        // JSON envelope returns data as an array directly
        let json_out = compute_reminders_json(
            r#"{"tasks":[],"nowEpochMs":1700000000000,"settings":{"digestHour":7,"digestMinute":0,"weeklyUnscheduledDay":6}}"#,
        );
        let Ok(parsed) = serde_json::from_str::<Value>(&json_out) else {
            panic!("valid envelope json expected");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(true));
        assert!(parsed.get("data").and_then(Value::as_array).is_some());
    }
}
