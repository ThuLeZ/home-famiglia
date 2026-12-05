package com.cosyhome.tv;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The next few things on the family calendar, from an iCalendar (.ics) file such as the private
 * address Google Calendar gives each calendar. Reads what a TV row needs and no more: the title, the
 * start (a day, or a day and a time, in UTC, local or a named zone), and yearly or weekly repeats,
 * which covers birthdays and the weekly match.
 */
final class Agenda {

    static final class Event {
        final long start;
        final boolean allDay;
        final String title;

        Event(long start, boolean allDay, String title) {
            this.start = start;
            this.allDay = allDay;
            this.title = title;
        }
    }

    private Agenda() {
    }

    /** Events starting from {@code from} (the start of today) up to {@code days} later, soonest first. */
    static List<Event> upcoming(String ics, long from, int days, int max) {
        List<Event> out = new ArrayList<>();
        long to = from + days * 86_400_000L;
        String title = null, start = null, startParams = "", rule = null;
        boolean inEvent = false;
        for (String line : unfold(ics)) {
            if (line.equals("BEGIN:VEVENT")) {
                inEvent = true;
                title = start = rule = null;
                startParams = "";
            } else if (line.equals("END:VEVENT")) {
                inEvent = false;
                if (title == null || start == null) continue;
                Event first = parse(start, startParams, title);
                if (first == null) continue;
                if (rule == null) {
                    if (first.start >= from - (first.allDay ? 0 : 3_600_000L) && first.start < to) out.add(first);
                    continue;
                }
                // A repeating event: every time it falls in the window.
                long after = from;
                for (int n = 0; n < 60; n++) {
                    Event next = nextOccurrence(first, rule, after);
                    if (next == null || next.start >= to) break;
                    out.add(next);
                    after = next.start + (next.allDay ? 86_400_000L : 3_600_001L);
                }
            } else if (inEvent) {
                int colon = line.indexOf(':');
                if (colon < 0) continue;
                String head = line.substring(0, colon), value = line.substring(colon + 1);
                String name = head.contains(";") ? head.substring(0, head.indexOf(';')) : head;
                switch (name) {
                    case "SUMMARY":
                        title = unescape(value);
                        break;
                    case "DTSTART":
                        start = value;
                        startParams = head;
                        break;
                    case "RRULE":
                        rule = value;
                        break;
                    default:
                }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(a.start, b.start));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /** Lines with their folded continuations (a leading space or tab) joined back on. */
    private static List<String> unfold(String ics) {
        List<String> lines = new ArrayList<>();
        for (String raw : ics.split("\r?\n")) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && !lines.isEmpty()) {
                int last = lines.size() - 1;
                lines.set(last, lines.get(last) + raw.substring(1));
            } else {
                lines.add(raw.trim());
            }
        }
        return lines;
    }

    private static String unescape(String s) {
        return s.replace("\\n", " ").replace("\\N", " ").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\").trim();
    }

    /** 20261207 (a whole day), 20261207T193000Z (UTC), 20261207T193000 with or without TZID=…. */
    private static Event parse(String value, String params, String title) {
        try {
            int y = Integer.parseInt(value.substring(0, 4)), mo = Integer.parseInt(value.substring(4, 6)) - 1,
                    d = Integer.parseInt(value.substring(6, 8));
            boolean allDay = value.length() == 8 || params.contains("VALUE=DATE");
            TimeZone zone = TimeZone.getDefault();
            if (!allDay && value.endsWith("Z")) zone = TimeZone.getTimeZone("UTC");
            int tz = params.indexOf("TZID=");
            if (!allDay && tz >= 0) {
                String id = params.substring(tz + 5);
                if (id.contains(";")) id = id.substring(0, id.indexOf(';'));
                zone = TimeZone.getTimeZone(id.replace("\"", ""));
            }
            Calendar c = Calendar.getInstance(zone, Locale.ROOT);
            c.clear();
            if (allDay) {
                c = Calendar.getInstance();
                c.clear();
                c.set(y, mo, d, 0, 0, 0);
            } else {
                c.set(y, mo, d, Integer.parseInt(value.substring(9, 11)), Integer.parseInt(value.substring(11, 13)), 0);
            }
            return new Event(c.getTimeInMillis(), allDay, title);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The first time a repeating event falls on or after {@code from}: yearly and weekly repeats. */
    private static Event nextOccurrence(Event first, String rule, long from) {
        String freq = part(rule, "FREQ");
        int interval = 1;
        try {
            String i = part(rule, "INTERVAL");
            if (i != null) interval = Math.max(1, Integer.parseInt(i));
        } catch (NumberFormatException ignored) {
        }
        String until = part(rule, "UNTIL");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(first.start);
        int field;
        if ("YEARLY".equals(freq)) field = Calendar.YEAR;
        else if ("WEEKLY".equals(freq)) field = Calendar.WEEK_OF_YEAR;
        else if ("MONTHLY".equals(freq)) field = Calendar.MONTH;
        else if ("DAILY".equals(freq)) field = Calendar.DAY_OF_YEAR;
        else return first;
        long margin = first.allDay ? 0 : 3_600_000L;
        for (int guard = 0; c.getTimeInMillis() < from - margin && guard < 5000; guard++) c.add(field, interval);
        if (until != null && until.length() >= 8) {
            Event end = parse(until.substring(0, 8), ";VALUE=DATE", "");
            if (end != null && c.getTimeInMillis() > end.start + 86_400_000L) return null;
        }
        return new Event(c.getTimeInMillis(), first.allDay, first.title);
    }

    private static String part(String rule, String key) {
        for (String p : rule.split(";")) {
            if (p.startsWith(key + "=")) return p.substring(key.length() + 1);
        }
        return null;
    }
}
