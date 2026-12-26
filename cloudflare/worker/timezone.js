export const DEFAULT_TIMEZONE = "Asia/Dhaka";

export function safeTimeZone(tz, fallback = DEFAULT_TIMEZONE) {
  const candidate = String(tz || "").trim() || fallback;
  try {
    Intl.DateTimeFormat("en-US", { timeZone: candidate });
    return candidate;
  } catch {
    try {
      Intl.DateTimeFormat("en-US", { timeZone: fallback });
      return fallback;
    } catch {
      return "UTC";
    }
  }
}

export function getZonedParts(epochMs, timeZoneId) {
  const tz = safeTimeZone(timeZoneId);
  const fmt = new Intl.DateTimeFormat("en-US", {
    timeZone: tz,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hour12: false,
  });
  const parts = fmt.formatToParts(new Date(epochMs));
  const map = {};
  for (const p of parts) {
    if (p.type !== "literal") map[p.type] = Number(p.value);
  }
  const hour = map.hour === 24 ? 0 : map.hour;
  return {
    year: map.year,
    month: map.month,
    day: map.day,
    hour,
    minute: map.minute,
    second: map.second,
    timeZone: tz,
  };
}

/**
 * Converts a local wall-clock time in an IANA timezone (e.g. Asia/Dhaka UTC+6)
 * into a UTC epoch millisecond timestamp.
 */
export function zonedDateTimeToUtcMs({ year, month, day, hour = 0, minute = 0, second = 0 }, timeZoneId) {
  const tz = safeTimeZone(timeZoneId);
  const approxUtc = Date.UTC(year, month - 1, day, hour, minute, second);
  // Two-pass offset refinement handles DST transitions cleanly.
  const firstParts = getZonedParts(approxUtc, tz);
  const asUtc1 = Date.UTC(
    firstParts.year,
    firstParts.month - 1,
    firstParts.day,
    firstParts.hour,
    firstParts.minute,
    firstParts.second
  );
  const offset1 = asUtc1 - approxUtc;
  const candidate = approxUtc - offset1;

  const secondParts = getZonedParts(candidate, tz);
  const asUtc2 = Date.UTC(
    secondParts.year,
    secondParts.month - 1,
    secondParts.day,
    secondParts.hour,
    secondParts.minute,
    secondParts.second
  );
  const offset2 = asUtc2 - candidate;
  return approxUtc - offset2;
}

export function formatInTimeZone(epochMs, timeZoneId) {
  if (!epochMs || epochMs <= 0) return "";
  const tz = safeTimeZone(timeZoneId);
  return new Intl.DateTimeFormat("en-GB", {
    timeZone: tz,
    year: "numeric",
    month: "short",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: true,
    timeZoneName: "short",
  }).format(new Date(epochMs));
}

export function computeNextOccurrenceMs(currentMs, recurrence, customIntervalHours, timeZoneId) {
  const tz = safeTimeZone(timeZoneId);
  const now = Date.now();
  const baseMs = Math.max(Number(currentMs || 0), now);

  if (recurrence === "once") return 0;

  if (recurrence === "custom") {
    const hrs = Math.max(1, Math.min(8760, Number(customIntervalHours || 24)));
    return baseMs + hrs * 3_600_000;
  }

  const parts = getZonedParts(baseMs, tz);
  if (recurrence === "daily") {
    const d = new Date(Date.UTC(parts.year, parts.month - 1, parts.day + 1));
    return zonedDateTimeToUtcMs(
      { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, day: d.getUTCDate(), hour: parts.hour, minute: parts.minute, second: 0 },
      tz
    );
  }
  if (recurrence === "weekly") {
    const d = new Date(Date.UTC(parts.year, parts.month - 1, parts.day + 7));
    return zonedDateTimeToUtcMs(
      { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, day: d.getUTCDate(), hour: parts.hour, minute: parts.minute, second: 0 },
      tz
    );
  }
  if (recurrence === "monthly") {
    const nextMonthIdx = parts.month; // 0-indexed next month (parts.month is 1-based current)
    const nextYear = parts.year + Math.floor(nextMonthIdx / 12);
    const nextMonth = (nextMonthIdx % 12) + 1;
    const lastDay = new Date(Date.UTC(nextYear, nextMonth, 0)).getUTCDate();
    return zonedDateTimeToUtcMs(
      { year: nextYear, month: nextMonth, day: Math.min(parts.day, lastDay), hour: parts.hour, minute: parts.minute, second: 0 },
      tz
    );
  }
  return 0;
}

/**
 * Checks whether `nowMs` falls within a daily HH:MM–HH:MM window in the user's timezone.
 * Supports overnight windows such as 22:00 to 07:00.
 */
export function isWithinDailySchedule(nowMs, startHhMm, endHhMm, timeZoneId) {
  const s = String(startHhMm || "").trim();
  const e = String(endHhMm || "").trim();
  if (!s || !e) return true;
  const sm = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(s);
  const em = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(e);
  if (!sm || !em) return true;

  const startMin = Number(sm[1]) * 60 + Number(sm[2]);
  const endMin = Number(em[1]) * 60 + Number(em[2]);
  if (startMin === endMin) return true;

  const parts = getZonedParts(nowMs, timeZoneId);
  const curMin = parts.hour * 60 + parts.minute;
  if (startMin < endMin) {
    return curMin >= startMin && curMin <= endMin;
  }
  // Overnight window (e.g. 22:00 -> 07:00)
  return curMin >= startMin || curMin <= endMin;
}
