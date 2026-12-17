"""Shared timestamp, timezone, and schedule validation utilities."""

from __future__ import annotations

import time
from datetime import datetime, timedelta, timezone


def now_ms() -> int:
    """Return current UTC epoch time in milliseconds (matches Java System.currentTimeMillis)."""
    return int(time.time() * 1000)


def tz_from_offset(tz_offset_minutes: int = 0) -> timezone:
    """Build a fixed timezone from client UTC offset in minutes (e.g., +300 for PKT)."""
    return timezone(timedelta(minutes=tz_offset_minutes))


def start_of_day_ms(tz_offset_minutes: int = 0, days_ago: int = 0) -> int:
    tz = tz_from_offset(tz_offset_minutes)
    local_now = datetime.now(tz) - timedelta(days=days_ago)
    start = local_now.replace(hour=0, minute=0, second=0, microsecond=0)
    return int(start.timestamp() * 1000)


def end_of_day_ms(tz_offset_minutes: int = 0, days_ago: int = 0) -> int:
    tz = tz_from_offset(tz_offset_minutes)
    local_now = datetime.now(tz) - timedelta(days=days_ago)
    end = local_now.replace(hour=23, minute=59, second=59, microsecond=999000)
    return int(end.timestamp() * 1000)


def is_same_local_day(ts_ms: int, tz_offset_minutes: int = 0) -> bool:
    start = start_of_day_ms(tz_offset_minutes, days_ago=0)
    end = end_of_day_ms(tz_offset_minutes, days_ago=0)
    return start <= ts_ms <= end


def parse_date_strict(date_str: str) -> datetime:
    parsed = datetime.strptime(date_str, "%Y-%m-%d")
    if parsed.strftime("%Y-%m-%d") != date_str:
        raise ValueError("Invalid date format; expected yyyy-MM-dd.")
    return parsed


def parse_time_to_minutes(time_str: str) -> int:
    parsed = datetime.strptime(time_str, "%H:%M")
    if parsed.strftime("%H:%M") != time_str:
        raise ValueError("Invalid time format; expected HH:mm.")
    return parsed.hour * 60 + parsed.minute


def is_slot_in_past(date_str: str, start_time_str: str, tz_offset_minutes: int = 0) -> bool:
    tz = tz_from_offset(tz_offset_minutes)
    parsed_date = parse_date_strict(date_str)
    minutes = parse_time_to_minutes(start_time_str)
    slot_dt = parsed_date.replace(
        hour=minutes // 60,
        minute=minutes % 60,
        second=0,
        microsecond=0,
        tzinfo=tz,
    )
    return slot_dt < datetime.now(tz)


def time_ranges_overlap(start_a: int, end_a: int, start_b: int, end_b: int) -> bool:
    return start_a < end_b and start_b < end_a
