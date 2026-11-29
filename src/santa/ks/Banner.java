// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The bedtime banner: rows from the Banner states setting, which one shows at a given moment, and the Dec 24 to 25
 * schedule handed to the HTML page. All the rules live here, so the page and the native advent view agree.
 */
final class Banner {
    private Banner() {}

    static final String DEC24 = "Dec 24", DEC25 = "Dec 25", NIGHTLY = "Every night, Dec 1–23";
    static final List<String> STYLES = Arrays.asList("Normal", "Highlight", "Red alert", "Sleep", "Morning");

    static final class Row {
        final boolean show;
        final String day, emoji, text, line2, style;
        final int minutes; // from local midnight

        Row(boolean show, String day, int minutes, String emoji, String text, String line2, String style) {
            this.show = show;
            this.day = day;
            this.minutes = minutes;
            this.emoji = emoji;
            this.text = text;
            this.line2 = line2;
            this.style = style;
        }

        @Override
        public String toString() {
            // Quoted, so a | typed in the text can't make two different rows compare equal.
            return show + "," + quote(day) + "," + minutes + "," + quote(emoji) + "," + quote(text) + "," + quote(line2) + "," + quote(style);
        }
    }

    /** The defaults in kiosk-satellite-plugin.json, for the Reset banner states action. tests/santa.test.js keeps them equal. */
    static final Object[][] DEFAULTS = {
        {DEC24, "12 PM", ":00", "🎄", "It's Christmas Eve!", "", "Normal"}, // not "taken off": in Tokyo that's 7 PM
        {DEC24, "6 PM", ":30", "🌙", "Bedtime soon. Santa is on his way", "", "Normal"},
        {DEC24, "7 PM", ":00", "🥛🍪", "Put out milk & cookies, and a carrot 🥕", "", "Highlight"},
        {DEC24, "7 PM", ":30", "🛌", "Pajamas on, teeth brushed", "", "Highlight"},
        {DEC24, "7 PM", ":45", "🚨", "RED ALERT: bedtime!", "Santa only comes when you're asleep", "Red alert"},
        {DEC24, "8 PM", ":00", "💤", "Shh… Santa is nearby", "", "Sleep"},
        {DEC25, "12 AM", ":00", "😴", "Too early! Back to bed until 7:00", "", "Sleep"},
        {DEC25, "7 AM", ":00", "🎁", "Santa has been! Go wake the grown-ups", "", "Morning"},
        {DEC25, "12 PM", ":00", "", "", "", "Normal"},
    };

    /**
     * The Hour and Minute selects' options. Two selects, since KS allows 32 options in one. Fixed ASCII strings,
     * never formatted with the device's locale, so saved values always parse.
     */
    static final List<String> HOURS = Arrays.asList("12 AM", "1 AM", "2 AM", "3 AM", "4 AM", "5 AM", "6 AM", "7 AM", "8 AM",
        "9 AM", "10 AM", "11 AM", "12 PM", "1 PM", "2 PM", "3 PM", "4 PM", "5 PM", "6 PM", "7 PM", "8 PM", "9 PM", "10 PM", "11 PM");
    static final List<String> MINUTES = Arrays.asList(":00", ":15", ":30", ":45");

    /** Minutes from midnight for an hour and minute choice, such as "7 PM" and ":45", or -1. */
    static int minutes(Object hour, Object minute) {
        int h = hour instanceof String ? HOURS.indexOf(((String) hour).trim()) : -1;
        int m = minute instanceof String ? MINUTES.indexOf(((String) minute).trim()) : -1;
        return h < 0 || m < 0 ? -1 : h * 60 + m * 15;
    }

    private static String text(Object value, int max) {
        String s = value instanceof String ? ((String) value).trim() : "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Rows from the setting's saved list. Rows with an unknown day or time are skipped; an unknown style is Normal. */
    static List<Row> rows(Object setting) {
        List<Row> out = new ArrayList<>();
        if (!(setting instanceof List)) return out;
        for (Object item : (List<?>) setting) {
            if (!(item instanceof Map) || out.size() == 16) continue;
            Map<?, ?> m = (Map<?, ?>) item;
            Object day = m.get("day");
            int minutes = minutes(m.get("hour"), m.get("minute"));
            if (!(DEC24.equals(day) || DEC25.equals(day) || NIGHTLY.equals(day)) || minutes < 0) continue;
            String style = text(m.get("style"), 20);
            out.add(new Row(!Boolean.FALSE.equals(m.get("show")), (String) day, minutes, text(m.get("emoji"), 16),
                text(m.get("text"), 80), text(m.get("line2"), 80), STYLES.contains(style) ? style : "Normal"));
        }
        return out;
    }

    static List<Row> defaults() {
        List<Row> out = new ArrayList<>();
        for (Object[] d : DEFAULTS) out.add(new Row(true, (String) d[0], minutes(d[1], d[2]), (String) d[3], (String) d[4], (String) d[5], (String) d[6]));
        return out;
    }

    /** The default rows as the setting stores them, for Reset banner states. */
    static List<Map<String, Object>> defaultSetting() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object[] d : DEFAULTS) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("show", true);
            m.put("day", d[0]);
            m.put("hour", d[1]);
            m.put("minute", d[2]);
            m.put("emoji", d[3]);
            m.put("text", d[4]);
            m.put("line2", d[5]);
            m.put("style", d[6]);
            out.add(m);
        }
        return out;
    }

    private static String kind(LocalDate d) {
        if (d.getMonthValue() != 12) return null;
        if (d.getDayOfMonth() == 24) return DEC24;
        if (d.getDayOfMonth() == 25) return DEC25;
        return d.getDayOfMonth() <= 23 ? NIGHTLY : null;
    }

    /** The shown row of this kind that started most recently by `minutes`. On a tie, the later row in the list. */
    private static Row latest(List<Row> rows, String kind, int minutes) {
        Row best = null;
        for (Row r : rows) {
            if (r.show && r.day.equals(kind) && r.minutes <= minutes && (best == null || r.minutes >= best.minutes)) best = r;
        }
        return best;
    }

    /**
     * The banner showing at this local moment, or null. A row runs until the next shown row of the same day starts.
     * Dec 24's last row carries past midnight into Dec 25 until a Dec 25 row starts; nothing else crosses midnight.
     * A row with empty text hides the banner.
     */
    static Row active(List<Row> rows, boolean enabled, ZonedDateTime t) {
        if (!enabled) return null;
        String kind = kind(t.toLocalDate());
        if (kind == null) return null;
        Row r = latest(rows, kind, t.getHour() * 60 + t.getMinute());
        if (r == null && kind.equals(DEC25)) r = latest(rows, DEC24, 24 * 60);
        return r == null || r.text.isEmpty() ? null : r;
    }

    private static long at(LocalDate day, int minutes, ZoneId zone) {
        return ZonedDateTime.of(day, LocalTime.of(minutes / 60, minutes % 60), zone).toInstant().toEpochMilli();
    }

    /**
     * [start ms, end ms, emoji, text, line2, style] spans in JSON, for the HTML page, which shows whichever span holds
     * the current time: Dec 24 and 25 of `year`, and, when `night` is a day from Dec 1 to 23, that day's Every night
     * rows. The page only shows advent on KS releases without touch screensavers, so `night` is passed only then.
     */
    static String plan(List<Row> rows, boolean enabled, int year, LocalDate night, ZoneId zone) {
        TreeSet<Long> edges = new TreeSet<>();
        TreeSet<Long> ends = new TreeSet<>(); // where a block of spans stops, rather than a new row starting
        if (night != null && NIGHTLY.equals(kind(night))) {
            edges.add(at(night, 0, zone));
            for (Row r : rows) if (r.day.equals(NIGHTLY)) edges.add(at(night, r.minutes, zone));
            if (night.getDayOfMonth() < 23) ends.add(at(night.plusDays(1), 0, zone)); // Dec 24 rows take over at its midnight
        }
        edges.add(at(LocalDate.of(year, 12, 24), 0, zone));
        edges.add(at(LocalDate.of(year, 12, 25), 0, zone));
        for (Row r : rows) {
            int day = r.day.equals(DEC24) ? 24 : r.day.equals(DEC25) ? 25 : 0;
            if (day > 0) edges.add(at(LocalDate.of(year, 12, day), r.minutes, zone));
        }
        ends.add(at(LocalDate.of(year, 12, 26), 0, zone));
        edges.addAll(ends);
        StringBuilder json = new StringBuilder("[");
        Long start = null;
        Row open = null;
        for (long edge : edges) {
            boolean stop = ends.contains(edge);
            Row r = stop ? null : active(rows, enabled, Instant.ofEpochMilli(edge).atZone(zone));
            if (r == open && !stop) continue;
            if (open != null) {
                if (json.length() > 1) json.append(',');
                json.append('[').append(start).append(',').append(edge).append(',').append(quote(open.emoji)).append(',')
                    .append(quote(open.text)).append(',').append(quote(open.line2)).append(',').append(quote(open.style)).append(']');
            }
            open = r;
            start = edge;
        }
        return json.append(']').toString();
    }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20 || c == ' ' || c == ' ') b.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

}
