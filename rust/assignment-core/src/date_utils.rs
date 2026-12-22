#![forbid(unsafe_code)]

use crate::envelope::CoreError;

pub const MS_PER_SECOND: i64 = 1_000;
pub const MS_PER_MINUTE: i64 = 60 * MS_PER_SECOND;
pub const MS_PER_HOUR: i64 = 60 * MS_PER_MINUTE;
pub const MS_PER_DAY: i64 = 24 * MS_PER_HOUR;

pub const MIN_YEAR: i32 = 1970;
pub const MAX_YEAR: i32 = 2100;
pub const MIN_TZ_OFFSET_MINUTES: i32 = -720;
pub const MAX_TZ_OFFSET_MINUTES: i32 = 840;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub struct CivilDate {
    pub year: i32,
    pub month: u8,
    pub day: u8,
}

pub const fn is_leap_year(year: i32) -> bool {
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
}

pub const fn days_in_month(year: i32, month: u8) -> u8 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 => {
            if is_leap_year(year) {
                29
            } else {
                28
            }
        }
        _ => 0,
    }
}

pub fn validate_tz_offset(tz_offset_minutes: i32) -> Result<(), CoreError> {
    if !(MIN_TZ_OFFSET_MINUTES..=MAX_TZ_OFFSET_MINUTES).contains(&tz_offset_minutes) {
        return Err(CoreError::out_of_range(format!(
            "Offset zona waktu di luar batas ({MIN_TZ_OFFSET_MINUTES}..={MAX_TZ_OFFSET_MINUTES}): {tz_offset_minutes}"
        )));
    }
    Ok(())
}

impl CivilDate {
    pub fn new(year: i32, month: u8, day: u8) -> Result<Self, CoreError> {
        if !(MIN_YEAR..=MAX_YEAR).contains(&year) {
            return Err(CoreError::invalid_date(format!(
                "Tahun di luar batas ({MIN_YEAR}..={MAX_YEAR}): {year}"
            )));
        }
        if !(1..=12).contains(&month) {
            return Err(CoreError::invalid_date(format!(
                "Bulan tidak valid (1..=12): {month}"
            )));
        }
        let max_day = days_in_month(year, month);
        if day < 1 || day > max_day {
            return Err(CoreError::invalid_date(format!(
                "Tanggal tidak valid untuk {year:04}-{month:02}: {day}"
            )));
        }
        Ok(Self { year, month, day })
    }

    pub fn parse_iso(raw: &str) -> Result<Self, CoreError> {
        let trimmed = raw.trim();
        let mut parts = trimmed.split('-');
        let (Some(y_str), Some(m_str), Some(d_str), None) =
            (parts.next(), parts.next(), parts.next(), parts.next())
        else {
            return Err(CoreError::invalid_date(format!(
                "Format tanggal ISO harus YYYY-MM-DD: '{trimmed}'"
            )));
        };

        if y_str.len() != 4
            || m_str.len() != 2
            || d_str.len() != 2
            || !y_str.bytes().all(|b| b.is_ascii_digit())
            || !m_str.bytes().all(|b| b.is_ascii_digit())
            || !d_str.bytes().all(|b| b.is_ascii_digit())
        {
            return Err(CoreError::invalid_date(format!(
                "Format tanggal ISO harus YYYY-MM-DD: '{trimmed}'"
            )));
        }

        let year = y_str
            .parse::<i32>()
            .map_err(|_| CoreError::invalid_date(format!("Tahun tidak valid: '{y_str}'")))?;
        let month = m_str
            .parse::<u8>()
            .map_err(|_| CoreError::invalid_date(format!("Bulan tidak valid: '{m_str}'")))?;
        let day = d_str
            .parse::<u8>()
            .map_err(|_| CoreError::invalid_date(format!("Hari tidak valid: '{d_str}'")))?;

        Self::new(year, month, day)
    }

    pub fn format_iso(&self) -> String {
        format!("{:04}-{:02}-{:02}", self.year, self.month, self.day)
    }

    /// Howard Hinnant's proleptic Gregorian algorithm (`1970-01-01` -> `0`).
    pub fn to_epoch_days(&self) -> i64 {
        let m = i64::from(self.month);
        let d = i64::from(self.day);
        let y = i64::from(self.year) - i64::from(m <= 2);
        let era = if y >= 0 { y } else { y - 399 } / 400;
        let yoe = (y - era * 400) as u64;
        let m_adj = if m > 2 { m - 3 } else { m + 9 } as u64;
        let doy = (153 * m_adj + 2) / 5 + (d as u64) - 1;
        let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        era * 146_097 + (doe as i64) - 719_468
    }

    /// Inverse of `to_epoch_days` (`0` -> `1970-01-01`).
    pub fn from_epoch_days(epoch_days: i64) -> Self {
        let z = epoch_days + 719_468;
        let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
        let doe = (z - era * 146_097) as u64;
        let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
        let y = (yoe as i64) + era * 400;
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        let mp = (5 * doy + 2) / 153;
        let d = doy - (153 * mp + 2) / 5 + 1;
        let m = if mp < 10 { mp + 3 } else { mp - 9 };
        let year = (y + i64::from(m <= 2)) as i32;
        Self {
            year,
            month: m as u8,
            day: d as u8,
        }
    }

    pub fn add_days(&self, delta: i64) -> Self {
        Self::from_epoch_days(self.to_epoch_days() + delta)
    }

    pub fn days_since(&self, earlier: Self) -> i64 {
        self.to_epoch_days() - earlier.to_epoch_days()
    }

    /// ISO-8601 weekday: `1` = Monday .. `7` = Sunday.
    pub fn iso_weekday(&self) -> u8 {
        ((self.to_epoch_days() + 3).rem_euclid(7) + 1) as u8
    }
}

pub fn local_datetime_to_epoch_ms(
    date: CivilDate,
    hour: u8,
    minute: u8,
    tz_offset_minutes: i32,
) -> Result<i64, CoreError> {
    if hour > 23 {
        return Err(CoreError::out_of_range(format!(
            "Jam tidak valid (0..=23): {hour}"
        )));
    }
    if minute > 59 {
        return Err(CoreError::out_of_range(format!(
            "Menit tidak valid (0..=59): {minute}"
        )));
    }
    validate_tz_offset(tz_offset_minutes)?;

    let local_ms = date.to_epoch_days() * MS_PER_DAY
        + i64::from(hour) * MS_PER_HOUR
        + i64::from(minute) * MS_PER_MINUTE;
    Ok(local_ms - i64::from(tz_offset_minutes) * MS_PER_MINUTE)
}

pub fn epoch_ms_to_local_parts(
    epoch_ms: i64,
    tz_offset_minutes: i32,
) -> Result<(CivilDate, u8, u8), CoreError> {
    validate_tz_offset(tz_offset_minutes)?;
    let local_ms = epoch_ms + i64::from(tz_offset_minutes) * MS_PER_MINUTE;
    let local_days = local_ms.div_euclid(MS_PER_DAY);
    let ms_of_day = local_ms.rem_euclid(MS_PER_DAY);
    let hour = (ms_of_day / MS_PER_HOUR) as u8;
    let minute = ((ms_of_day % MS_PER_HOUR) / MS_PER_MINUTE) as u8;
    Ok((CivilDate::from_epoch_days(local_days), hour, minute))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unix_epoch_is_day_zero_thursday() {
        let Ok(epoch) = CivilDate::parse_iso("1970-01-01") else {
            panic!("1970-01-01 should parse");
        };
        assert_eq!(epoch.to_epoch_days(), 0);
        assert_eq!(CivilDate::from_epoch_days(0), epoch);
        assert_eq!(epoch.iso_weekday(), 4);
    }

    #[test]
    fn leap_year_validation_works() {
        assert!(CivilDate::parse_iso("2028-02-29").is_ok());
        assert!(CivilDate::parse_iso("2027-02-29").is_err());
        assert!(CivilDate::parse_iso("2027-02-28").is_ok());
        assert!(CivilDate::parse_iso("2027-13-01").is_err());
        assert!(CivilDate::parse_iso("2027-2-8").is_err());
    }

    #[test]
    fn known_semester_dates_and_weekdays_match() {
        let Ok(tue) = CivilDate::parse_iso("2026-12-22") else {
            panic!("2026-12-22 should parse");
        };
        assert_eq!(tue.iso_weekday(), 2);

        let Ok(mon) = CivilDate::parse_iso("2027-02-08") else {
            panic!("2027-02-08 should parse");
        };
        assert_eq!(mon.iso_weekday(), 1);
        assert_eq!(mon.add_days(6).format_iso(), "2027-02-14");
        assert_eq!(mon.add_days(6).iso_weekday(), 7);
    }

    #[test]
    fn wib_epoch_ms_round_trips_accurately() {
        let Ok(date) = CivilDate::parse_iso("2027-02-08") else {
            panic!("valid date");
        };
        let Ok(epoch_ms) = local_datetime_to_epoch_ms(date, 7, 30, 420) else {
            panic!("valid local datetime");
        };
        // 2027-02-08 07:30 WIB == 2027-02-08 00:30 UTC
        let Ok(utc_epoch_ms) = local_datetime_to_epoch_ms(date, 0, 30, 0) else {
            panic!("valid utc datetime");
        };
        assert_eq!(epoch_ms, utc_epoch_ms);

        let Ok((back_date, back_h, back_m)) = epoch_ms_to_local_parts(epoch_ms, 420) else {
            panic!("valid reverse conversion");
        };
        assert_eq!(back_date, date);
        assert_eq!(back_h, 7);
        assert_eq!(back_m, 30);
    }
}
