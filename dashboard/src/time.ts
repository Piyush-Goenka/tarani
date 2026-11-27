// Times on the dashboard are the parent's local time. Co-helper is India-only, and
// the Android reminders run on the same zone (ReminderMath.ZONE, CH-22), so "today"
// means today in India even when the adult child is abroad.
export const PARENT_TIME_ZONE = "Asia/Kolkata";

const DAY_MS = 24 * 60 * 60 * 1000;

const dateParts = new Intl.DateTimeFormat("en-US", {
  timeZone: PARENT_TIME_ZONE,
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});
const clockParts = new Intl.DateTimeFormat("en-US", {
  timeZone: PARENT_TIME_ZONE,
  hour: "numeric",
  minute: "2-digit",
  hour12: true,
});
const shortDate = new Intl.DateTimeFormat("en-GB", { timeZone: PARENT_TIME_ZONE, day: "numeric", month: "short" });
const shortDateWithYear = new Intl.DateTimeFormat("en-GB", {
  timeZone: PARENT_TIME_ZONE,
  day: "numeric",
  month: "short",
  year: "numeric",
});

function part(parts: Intl.DateTimeFormatPart[], type: Intl.DateTimeFormatPartTypes): string {
  return parts.find((p) => p.type === type)?.value ?? "";
}

/** The calendar day in India, as "YYYY-MM-DD". */
export function dayKey(date: Date): string {
  const parts = dateParts.formatToParts(date);
  return `${part(parts, "year")}-${part(parts, "month")}-${part(parts, "day")}`;
}

/** The time of day in India, such as "8:00 AM". */
export function formatClock(iso: string): string {
  const parts = clockParts.formatToParts(new Date(iso));
  return `${part(parts, "hour")}:${part(parts, "minute")} ${part(parts, "dayPeriod").toUpperCase()}`;
}

/** "Today", "Yesterday", or a short date such as "20 Nov" (with the year when it differs). */
export function formatDay(iso: string, now: Date): string {
  const date = new Date(iso);
  const day = dayKey(date);
  if (day === dayKey(now)) return "Today";
  // India has no daylight saving, so 24 hours back is always the previous day.
  if (day === dayKey(new Date(now.getTime() - DAY_MS))) return "Yesterday";
  return day.slice(0, 4) === dayKey(now).slice(0, 4) ? shortDate.format(date) : shortDateWithYear.format(date);
}

/**
 * When an event happened: the phone's client_ts, which the hash chain covers like
 * every other field shown here, or server_ts when client_ts cannot be read. They
 * differ when the phone was offline and sent its queued events later.
 */
export function eventTime(e: { client_ts: string; server_ts: string }): string {
  return Number.isNaN(Date.parse(e.client_ts)) ? e.server_ts : e.client_ts;
}

/** How long ago `iso` was: "just now", "2 min ago", "1 hour ago", "3 days ago". */
export function relativeTime(iso: string, now: Date): string {
  const minutes = Math.floor((now.getTime() - Date.parse(iso)) / 60_000);
  if (!(minutes >= 1)) return "just now"; // also a clock slightly ahead, or an unreadable time
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return hours === 1 ? "1 hour ago" : `${hours} hours ago`;
  const days = Math.floor(hours / 24);
  return days === 1 ? "1 day ago" : `${days} days ago`;
}
