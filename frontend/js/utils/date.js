const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Validate YYYY-MM-DD calendar dates without timezone drift.
 */
export function isValidIsoDate(value) {
  if (typeof value !== 'string' || !ISO_DATE_RE.test(value)) return false;
  const [y, m, d] = value.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return (
    dt.getUTCFullYear() === y &&
    dt.getUTCMonth() === m - 1 &&
    dt.getUTCDate() === d
  );
}

export function compareIsoDates(a, b) {
  if (!a || !b) return 0;
  return a < b ? -1 : a > b ? 1 : 0;
}

export function getTodayIso() {
  return new Date().toISOString().slice(0, 10);
}

export function getTodayIsoInZone(timeZone) {
  if (!timeZone) return getTodayIso();
  try {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    }).formatToParts(new Date());
    const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
    return `${values.year}-${values.month}-${values.day}`;
  } catch {
    return getTodayIso();
  }
}

export function formatWeekday(isoDate) {
  if (!isValidIsoDate(isoDate)) return '';
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Intl.DateTimeFormat(undefined, {
    weekday: 'long',
    timeZone: 'UTC',
  }).format(new Date(Date.UTC(y, m - 1, d)));
}

export function addDaysIso(isoDate, delta) {
  const d = new Date(`${isoDate}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + delta);
  return d.toISOString().slice(0, 10);
}

export function addMonthsIso(isoDate, delta) {
  const d = new Date(`${isoDate}T00:00:00Z`);
  d.setUTCMonth(d.getUTCMonth() + delta);
  return d.toISOString().slice(0, 10);
}

export function startOfWeekMonday(isoDate) {
  const d = new Date(`${isoDate}T00:00:00Z`);
  const day = d.getUTCDay();
  const diff = day === 0 ? -6 : 1 - day;
  d.setUTCDate(d.getUTCDate() + diff);
  return d.toISOString().slice(0, 10);
}

export function formatIsoDate(value) {
  if (!value) return '—';
  if (!isValidIsoDate(value)) return String(value);
  const [y, m, d] = value.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    timeZone: 'UTC',
  }).format(dt);
}

export function formatMonthHeading(isoDate) {
  if (!isValidIsoDate(isoDate)) return 'Scheduled dates';
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'long',
    timeZone: 'UTC',
  }).format(dt);
}

export function formatDateTimeUtc(value) {
  if (!value) return '—';
  const dt = new Date(value);
  if (Number.isNaN(dt.getTime())) return String(value);
  return `${new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
    timeZone: 'UTC',
  }).format(dt)} UTC`;
}

/**
 * Convert an ISO date-time string to a datetime-local input value (UTC-trimmed).
 */
export function toDateTimeLocalValue(isoString) {
  if (!isoString) return '';
  const dt = new Date(isoString);
  if (Number.isNaN(dt.getTime())) return '';
  return dt.toISOString().slice(0, 16);
}

/**
 * Convert a datetime-local string (or empty) to UTC RFC 3339 date-time or null.
 */
export function fromDateTimeLocalValue(localValue) {
  if (!localValue || !String(localValue).trim()) return null;
  const trimmed = String(localValue).trim();
  const dt = new Date(trimmed.endsWith('Z') ? trimmed : `${trimmed}:00Z`);
  if (Number.isNaN(dt.getTime())) return null;
  return dt.toISOString();
}
