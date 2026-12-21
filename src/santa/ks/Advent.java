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

    /**
     * The alarm panel over the caption and meta lines, in stage units, with the hint below it left showing. Landscape
     * puts the line on the left and the buttons on the right; portrait puts the buttons under the line.
     */
    static final class AlarmPanel {
        static final int OUTSIDE = -1, PANEL = -2; // hit(): a tap off the panel, or on it but beside the buttons
        final float left, top, right, bottom, titleX, titleY, titleRight;
        final boolean centered; // portrait centers the line
        final String title;
        final String[][] buttons; // [label, command]
        final float[][] boxes; // [left, top, right, bottom] for each button

        private AlarmPanel(Layout l, String title, String[][] buttons) {
            this.title = title;
            this.buttons = buttons;
            boolean portrait = l.columns == 4;
            left = 32;
            right = l.width - 32;
            top = l.captionY - 40; // just under the doors' tap slack
            bottom = l.hintY - 24;
            centered = portrait;
            boxes = new float[buttons.length][];
            float w = portrait ? 300 : 200, h = portrait ? 96 : 76, gap = 24;
            float row = buttons.length * w + Math.max(0, buttons.length - 1) * gap;
            float x = portrait ? (l.width - row) / 2 : right - 24 - row;
            float y = portrait ? top + 140 : (top + bottom - h) / 2;
            for (int i = 0; i < buttons.length; i++, x += w + gap) boxes[i] = new float[] {x, y, x + w, y + h};
            titleX = portrait ? l.width / 2 : left + 32;
            titleY = portrait ? top + 70 : (top + bottom) / 2;
            titleRight = portrait ? right - 24 : (buttons.length > 0 ? boxes[0][0] : right) - 24;
        }

        /** The panel for this alarm, or null when it is unknown or idle. */
        static AlarmPanel of(Layout l, SantaPlugin.AlarmShown alarm, boolean h24) {
            String title = alarm == null ? null : alarm.title(h24);
            return title == null ? null : new AlarmPanel(l, title, alarm.buttons());
        }

        /** The button under a stage point, PANEL elsewhere on the panel, or OUTSIDE. */
        int hit(float x, float y) {
            if (x < left || x > right || y < top || y > bottom) return OUTSIDE;
            for (int i = 0; i < boxes.length; i++) {
                float[] b = boxes[i];
                if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) return i;
            }
            return PANEL;
        }

        /** The command of the button under a stage point, or null. */
        String commandAt(float x, float y) {
            int i = hit(x, y);
            return i >= 0 ? buttons[i][1] : null;
        }

        /**
         * What a lift runs: the command the finger went down on, only if the button under it now has the same one. A
         * phase change mid-press can put Stop where Snooze was, and that must not send Stop.
         */
        static String tap(String down, AlarmPanel up, float x, float y) {
            return down != null && up != null && down.equals(up.commandAt(x, y)) ? down : null;
        }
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

    /** The Weather preview options, and the look each one shows. */
    static final List<String> WEATHER_PREVIEWS = Arrays.asList("Off", "Clear night", "Sunny", "Partly cloudy", "Cloudy", "Fog", "Rain", "Snow", "Storm");
    static final String[] WEATHER_LOOKS = {null, "clear", "sunny", "partly", "cloudy", "fog", "rain", "snow", "storm"};

    /** Soft clouds as [x, y, x radius, y radius], fractions of the stage, as santa.js CLOUDS. Partly cloudy uses the first three. */
    static final float[][] CLOUDS = {{0.18f, 0.14f, 0.30f, 0.09f}, {0.55f, 0.09f, 0.34f, 0.10f}, {0.86f, 0.18f, 0.26f, 0.08f},
        {0.36f, 0.28f, 0.30f, 0.08f}, {0.74f, 0.33f, 0.30f, 0.07f}};

    /**
     * The sky for a Home Assistant weather condition: clear, sunny, partly, cloudy, fog, rain, snow or storm. Snow falls
     * only in snow: not everyone has a white Christmas. "" (unknown states, or no entity) is the usual snowy night.
     */
    static String weatherLook(String condition) {
        if (condition == null) return "";
        switch (condition) {
            case "partlycloudy": case "windy-variant": return "partly";
            case "cloudy": return "cloudy";
            case "fog": return "fog";
            case "rainy": case "pouring": return "rain";
            case "snowy": case "snowy-rainy": return "snow";
            case "lightning": case "lightning-rainy": case "hail": return "storm";
            case "sunny": return "sunny";
            case "clear-night": case "windy": case "exceptional": return "clear";
            default: return "";
        }
    }

    // Zones south of the equator in tzdata's zone.tab, and the ICU and old names Android may report for them.
    private static final String SOUTH = " Africa/Blantyre Africa/Brazzaville Africa/Bujumbura Africa/Dar_es_Salaam Africa/Gaborone Africa/Harare Africa/Johannesburg Africa/Kigali Africa/Kinshasa Africa/Luanda Africa/Lubumbashi Africa/Lusaka Africa/Maputo Africa/Maseru Africa/Mbabane Africa/Nairobi Africa/Windhoek" +
        " America/Araguaina America/Asuncion America/Bahia America/Belem America/Buenos_Aires America/Campo_Grande America/Catamarca America/Cordoba America/Coyhaique America/Cuiaba America/Eirunepe America/Fortaleza America/Guayaquil America/Jujuy America/La_Paz America/Lima America/Maceio America/Manaus America/Mendoza America/Montevideo America/Noronha America/Porto_Acre America/Porto_Velho America/Punta_Arenas America/Recife America/Rio_Branco America/Rosario America/Santarem America/Santiago America/Sao_Paulo" +
        " Asia/Dili Asia/Jakarta Asia/Jayapura Asia/Makassar Asia/Pontianak Asia/Ujung_Pandang" +
        " Atlantic/South_Georgia Atlantic/St_Helena Atlantic/Stanley" +
        " Indian/Antananarivo Indian/Chagos Indian/Christmas Indian/Cocos Indian/Comoro Indian/Kerguelen Indian/Mahe Indian/Mauritius Indian/Mayotte Indian/Reunion" +
        " Pacific/Apia Pacific/Auckland Pacific/Bougainville Pacific/Chatham Pacific/Easter Pacific/Efate Pacific/Enderbury Pacific/Fakaofo Pacific/Fiji Pacific/Funafuti Pacific/Galapagos Pacific/Gambier Pacific/Guadalcanal Pacific/Kanton Pacific/Marquesas Pacific/Nauru Pacific/Niue Pacific/Norfolk Pacific/Noumea Pacific/Pago_Pago Pacific/Pitcairn Pacific/Port_Moresby Pacific/Rarotonga Pacific/Samoa Pacific/Tahiti Pacific/Tongatapu Pacific/Wallis" +
        " US/Samoa" + " ";

    /**
     * Christmas is summer south of the equator, so the default sky there is a clear night, not falling snow. Plugins get
     * no location, so the zone decides: the list above, every Australia/, Antarctica/, America/Argentina/, Brazil/,
     * Chile/ and NZ zone, or any zone whose daylight saving runs in January.
     */
    static boolean southern(ZoneId zone) {
        String id = zone.getId();
        if (id.matches("(Australia|Antarctica|America/Argentina|Brazil|Chile)/.*|NZ.*") || SOUTH.contains(" " + id + " ")) return true;
        int year = java.time.Year.now(zone).getValue();
        return zone.getRules().isDaylightSavings(ZonedDateTime.of(year, 1, 15, 12, 0, 0, 0, zone).toInstant());
    }

    static int doorColor(int position) {
        if (position % 4 == 1) return 2;
        return position % 3 == 0 ? 1 : 0;
    }
}
