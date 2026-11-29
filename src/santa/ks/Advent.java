// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dates and door content shared by the plugin and the native advent view. santa.js has the same doors and phases. */
final class Advent {
    private Advent() {}

    /** [emoji, line] for Dec 1 to Dec 24. tests/santa.test.js checks this matches santa.js. */
    static final String[][] DAYS = {
        {"🎄", "The tree goes up today"},
        {"⛄", "A snowman stands guard at the workshop"},
        {"🧦", "Stockings are hung with care"},
        {"🦌", "The reindeer are stretching their legs"},
        {"🍪", "The elves taste-test the cookies"},
        {"🔔", "The sleigh bells get polished"},
        {"🧸", "The workshop starts on the teddy bears"},
        {"❄️", "Fresh snow at the North Pole"},
        {"🎤", "The elves practise their carols"},
        {"🕯️", "A candle in every window"},
        {"🧣", "Mrs. Claus knits Santa a new scarf"},
        {"🍬", "Candy canes, freshly striped"},
        {"🍐", "A partridge in a pear tree"},
        {"🕊️", "Two turtle doves"},
        {"🐔", "Three French hens"},
        {"🐦", "Four calling birds"},
        {"💍", "Five gold rings"},
        {"🥚", "Six geese a-laying"},
        {"🦢", "Seven swans a-swimming"},
        {"🐄", "Eight maids a-milking"},
        {"💃", "Nine ladies dancing"},
        {"👑", "Ten lords a-leaping"},
        {"🎶", "Eleven pipers piping"},
        {"🥁", "Twelve drummers drumming"},
    };

    /** Door numbers in grid order, 6 across and 4 down. */
    static final int[] ORDER = {14, 3, 21, 9, 1, 18, 6, 24, 11, 16, 4, 20, 8, 13, 23, 2, 17, 10, 19, 7, 12, 22, 5, 15};

    private static final long HOUR = 3_600_000L;
    static final long FLIGHT = 25 * HOUR;

    static long takeoff(int year) {
        return ZonedDateTime.of(year, 12, 24, 10, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    /** The advent day, 1 to 23, or 0 outside the advent phase. The flight wins over the local date. */
    static int adventDay(long now, ZoneId zone) {
        ZonedDateTime t = Instant.ofEpochMilli(now).atZone(zone);
        if (t.getMonthValue() != 12 || t.getDayOfMonth() > 23 || now >= takeoff(t.getYear())) return 0;
        return t.getDayOfMonth();
    }

    /** "2026-12-07": which day a door was opened on. */
    static String dayKey(long now, ZoneId zone) {
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString();
    }

    private static final Pattern LOCAL = Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[ T](\\d{1,2}):(\\d{2}))?$");

    /** "2026-12-24 18:30" or "2026-12-24" in local time, or null when it isn't a real date. */
    static Long parseLocal(String text, ZoneId zone) {
        Matcher m = LOCAL.matcher(text == null ? "" : text.trim());
        if (!m.matches()) return null;
        int year = Integer.parseInt(m.group(1));
        if (year < 100) return null; // as santa.js, where Date maps years below 100 to 19xx
        try {
            LocalDateTime t = LocalDateTime.of(year, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                m.group(4) == null ? 0 : Integer.parseInt(m.group(4)), m.group(5) == null ? 0 : Integer.parseInt(m.group(5)));
            return t.atZone(zone).toInstant().toEpochMilli();
        } catch (DateTimeException e) {
            return null;
        }
    }

    /**
     * The moment a Preview setting starts at, or null for Off and an unreadable Custom time. The page gets this
     * moment from the plugin, so the rules live only here. Bedtime starts two minutes into the first shown Red alert
     * row on Dec 24, or at 7:47 PM.
     */
    static Long previewStart(String preview, String text, long now, ZoneId zone, java.util.List<Banner.Row> rows) {
        int y = Instant.ofEpochMilli(now).atZone(zone).getYear();
        long t0 = takeoff(y);
        switch (preview == null ? "" : preview) {
            case "Off-season": return ZonedDateTime.of(y, 11, 28, 19, 0, 0, 0, zone).toInstant().toEpochMilli();
            case "Advent": return ZonedDateTime.of(y, 12, 7, 19, 0, 0, 0, zone).toInstant().toEpochMilli();
            case "Pre-flight": return Math.max(ZonedDateTime.of(y, 12, 24, 0, 0, 0, 0, zone).toInstant().toEpochMilli(), t0 - (2 * 60 + 14) * 60_000L);
            case "Live": return t0 + 2 * HOUR;
            case "Home": return t0 + FLIGHT + HOUR;
            case "Custom": return parseLocal(text, zone);
            case "Bedtime (red alert)": {
                int minutes = 19 * 60 + 45;
                for (Banner.Row r : rows) {
                    // The first Red alert row that actually shows: switched on, with text, not overridden by a tie.
                    ZonedDateTime when = ZonedDateTime.of(y, 12, 24, 0, 0, 0, 0, zone).plusMinutes(r.minutes);
                    if (r.day.equals(Banner.DEC24) && r.style.equals("Red alert") && Banner.active(rows, true, when) == r) {
                        minutes = r.minutes;
                        break;
                    }
                }
                return ZonedDateTime.of(y, 12, 24, 0, 0, 0, 0, zone).plusMinutes(minutes + 2).toInstant().toEpochMilli();
            }
            default: return null;
        }
    }

    static final float DOOR_W = 136, DOOR_H = 104, GAP = 14;

    /**
     * Where everything sits on a stage that is then scaled to fit the screen, as santa.css. Landscape and square
     * screens get a 1280 × 800 stage with doors 6 across; portrait phones and tablets get 800 × 1280 with doors 4 across.
     */
    static final class Layout {
        final float width, height, left, top, captionY, metaY, hintY, bannerY;
        final int columns;

        private Layout(boolean portrait) {
            width = portrait ? 800 : 1280;
            height = portrait ? 1280 : 800;
            columns = portrait ? 4 : 6;
            int rows = 24 / columns;
            left = (width - (columns * DOOR_W + (columns - 1) * GAP)) / 2;
            top = portrait ? 200 : 160;
            float bottom = top + rows * DOOR_H + (rows - 1) * GAP;
            captionY = bottom + 56;
            metaY = captionY + 44;
            hintY = height - 28;
            bannerY = portrait ? 96 : 20; // top of the bedtime banner, above the doors
        }

        static Layout of(float screenWidth, float screenHeight) {
            return new Layout(screenHeight > screenWidth);
        }

        float scale(float screenWidth, float screenHeight) {
            return Math.min(screenWidth / width, screenHeight / height);
        }

        float doorX(int index) { return left + (index % columns) * (DOOR_W + GAP); }

        float doorY(int index) { return top + (index / columns) * (DOOR_H + GAP); }
    }

    /** Door color for a grid position counted from 1, as santa.css: 0 red, 1 green, 2 blue. */
    /** The font setting's options, and the Android font family for each; null is the KS theme's own. As santa.js FONTS. */
    static final List<String> FONTS = Arrays.asList("Storybook", "Clean", "Playful", "Script", "Typewriter");
    static final String[] FONT_FAMILIES = {"serif", null, "casual", "cursive", "serif-monospace"};

    /** The same seeded sequence as santa.js randoms, so stars and pines sit in the same places in both views. */
    static double[] randoms(long seed, int n) {
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            seed = seed * 16807 % 2147483647;
            out[i] = seed / 2147483647.0;
        }
        return out;
    }

    // The lights: two groups take turns, each bright for about 4 seconds, with a short fade between. As santa.css.
    static final long TWINKLE = 8000, TWINKLE_FADE = 400;

    /** A light group's brightness at a point in the twinkle cycle, as santa.css @keyframes twinkle. */
    static float twinkle(long phase) {
        long half = TWINKLE / 2, fadeAt = half - TWINKLE_FADE;
        if (phase < fadeAt) return 1;
        if (phase < half) return 1 - 0.6f * (phase - fadeAt) / TWINKLE_FADE;
        if (phase < TWINKLE - TWINKLE_FADE) return 0.4f;
        return 0.4f + 0.6f * (phase - (TWINKLE - TWINKLE_FADE)) / TWINKLE_FADE;
    }

    /** "16 d 4 h 5 m", or with seconds "16 d 4 h 05 m 09 s"; days only past 24 hours. As santa.js countdown. */
    static String countdown(long ms, boolean seconds) {
        if (seconds) {
            long t = Math.max(0, Math.floorDiv(ms + 999, 1000)), d = t > 86400 ? t / 86400 : 0, h = (t - d * 86400) / 3600;
            return (d > 0 ? d + " d " : "") + (d > 0 || h > 0 ? h + " h " : "") + pad(t % 3600 / 60) + " m " + pad(t % 60) + " s";
        }
        long min = Math.max(1, Math.floorDiv(ms + 59_999, 60_000)), d = min > 1440 ? min / 1440 : 0, h = (min - d * 1440) / 60;
        return (d > 0 ? d + " d " : "") + (d > 0 || h > 0 ? h + " h " : "") + min % 60 + " m";
    }

    private static String pad(long n) { return (n < 10 ? "0" : "") + n; }

    static int doorColor(int position) {
        if (position % 4 == 1) return 2;
        return position % 3 == 0 ? 1 : 0;
    }
}
