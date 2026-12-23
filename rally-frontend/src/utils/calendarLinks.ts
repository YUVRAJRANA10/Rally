export interface CalendarEventSpec {
  uid: string;
  title: string;
  description?: string | null;
  location?: string | null;
  startAt: string | Date;
  durationMinutes?: number;
}

function toIcsUtcStamp(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return (
    String(date.getUTCFullYear()) +
    pad(date.getUTCMonth() + 1) +
    pad(date.getUTCDate()) +
    'T' +
    pad(date.getUTCHours()) +
    pad(date.getUTCMinutes()) +
    pad(date.getUTCSeconds()) +
    'Z'
  );
}

function escapeIcsText(value: string): string {
  return value
    .replace(/\\/g, '\\\\')
    .replace(/\r\n|\r|\n/g, '\\n')
    .replace(/,/g, '\\,')
    .replace(/;/g, '\\;');
}

export function buildGoogleCalendarUrl(spec: CalendarEventSpec): string {
  const start = spec.startAt instanceof Date ? spec.startAt : new Date(spec.startAt);
  if (Number.isNaN(start.getTime())) {
    return 'https://calendar.google.com/calendar/render?action=TEMPLATE';
  }
  const durationMs = Math.max(15, spec.durationMinutes ?? 30) * 60_000;
  const end = new Date(start.getTime() + durationMs);
  const params = new URLSearchParams({
    action: 'TEMPLATE',
    text: spec.title,
    dates: `${toIcsUtcStamp(start)}/${toIcsUtcStamp(end)}`,
  });
  if (spec.description) {
    params.set('details', spec.description);
  }
  if (spec.location) {
    params.set('location', spec.location);
  }
  return `https://calendar.google.com/calendar/render?${params.toString()}`;
}

export function buildIcsContent(spec: CalendarEventSpec): string {
  const start = spec.startAt instanceof Date ? spec.startAt : new Date(spec.startAt);
  const durationMs = Math.max(15, spec.durationMinutes ?? 30) * 60_000;
  const end = new Date(start.getTime() + durationMs);

  const lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Rally//Workspace Calendar//EN',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    'BEGIN:VEVENT',
    `UID:${escapeIcsText(spec.uid)}@joinrally.dev`,
    `DTSTAMP:${toIcsUtcStamp(new Date())}`,
    `DTSTART:${toIcsUtcStamp(start)}`,
    `DTEND:${toIcsUtcStamp(end)}`,
    `SUMMARY:${escapeIcsText(spec.title)}`,
  ];
  if (spec.description) {
    lines.push(`DESCRIPTION:${escapeIcsText(spec.description)}`);
  }
  if (spec.location) {
    lines.push(`LOCATION:${escapeIcsText(spec.location)}`);
    lines.push(`URL:${escapeIcsText(spec.location)}`);
  }
  lines.push('END:VEVENT', 'END:VCALENDAR');
  return `${lines.join('\r\n')}\r\n`;
}

export function downloadCalendarIcs(spec: CalendarEventSpec, filename = 'rally-event.ics'): void {
  const ics = buildIcsContent(spec);
  const blob = new Blob([ics], { type: 'text/calendar;charset=utf-8' });
  const objectUrl = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = filename;
  link.rel = 'noopener';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
}
