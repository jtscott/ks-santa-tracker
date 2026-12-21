// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.PluginHost;

public final class SantaTest {
    static final ZoneId NY = ZoneId.of("America/New_York");

    static long at(int y, int mo, int d, int h, int mi, ZoneId zone) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli();
    }

    /** Records what the plugin publishes. touch false acts like a KS release without touch screensavers. */
    static class Host implements PluginHost {
        final List<String> publishes = new ArrayList<>();
        final List<Map<String, Object>> options = new ArrayList<>();
        final List<OverlayFactory> factories = new ArrayList<>();
        final boolean touch;
        final java.util.Set<String> subscribed = new java.util.HashSet<>();

        Host(boolean touch) { this.touch = touch; }

        @Override public void showWindow(String title, String message, String buttonLabel) {}
        @Override public void hideWindow() {}
        @Override public void log(String message) {}
        boolean alarmView; // the 5-argument publish, KS 2026.12.10 and later
        boolean alarmEvents = true; // alarm.state, KS 2026.11.30 and later
        int alarmPublishes; // 5-argument calls, including refused ones
        int alarmSubscribes; // alarm.state subscribes, including refused ones
        final List<String> commands = new ArrayList<>();
        final List<CommandCallback> callbacks = new ArrayList<>();

        @Override public void subscribe(String event) {
            if (SantaPlugin.ALARM_EVENT.equals(event)) alarmSubscribes++;
            if (!alarmEvents && SantaPlugin.ALARM_EVENT.equals(event)) throw new IllegalArgumentException("Unknown event");
            subscribed.add(event);
        }
        @Override public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            commands.add(command);
            callbacks.add(callback);
        }
        @Override
        public void publishScreensaverView(String key, String title, OverlayFactory factory, boolean touches, boolean alarms) {
            alarmPublishes++;
            if (!alarmView) throw new UnsupportedOperationException("Alarm screensavers are unavailable");
            assert touches && alarms && subscribed.contains(SantaPlugin.ALARM_EVENT) : "subscribed before publishing with alarms";
            publishes.add("alarm");
            factories.add(factory);
            options.add(null);
        }
        AdventView.Factory factory() { return (AdventView.Factory) factories.get(factories.size() - 1); }
        @Override public void unsubscribe(String event) { subscribed.remove(event); }

        @Override
        public void publishScreensaverAsset(String key, String title, String entry, Map<String, Object> data) {
            assert "santa".equals(key) && "santa/index.html".equals(entry);
            publishes.add("html");
            options.add(data);
        }

        @Override
        public void publishScreensaverView(String key, String title, OverlayFactory factory, boolean touches) {
            if (!touch) throw new UnsupportedOperationException("Touch screensavers are unavailable");
            assert "santa".equals(key) && touches && factory != null;
            publishes.add("native");
            factories.add(factory);
            options.add(null);
        }

        String last() { return publishes.get(publishes.size() - 1); }

        Map<String, Object> last(int unused) { return options.get(options.size() - 1); }
    }

    public static void main(String[] args) throws Exception {
        rateLimit();
        zoneChange();
        previewDoors();
        renderers();
        olderKs();
        previews();
        dates();
        layouts();
        banner();
        reset();
        resetOnOlderKs();
        previewKeepsTime();
        look();
        finalReview();
        weather();
        alarms();
        alarmPanel();
        System.out.println("SantaTest passed");
    }

    static void rateLimit() {
        AtomicLong now = new AtomicLong(at(2026, 6, 1, 12, 0, NY));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("preview", "Custom");
        plugin.start(host, settings);
        for (int i = 0; i < 8; i++) {
            settings.put("previewTime", "2026-11-0" + (i + 1)); // a text field saving on every keystroke
            plugin.configure(settings);
            now.addAndGet(50);
        }
        assert host.publishes.size() == 4 : "never more than four publishes in a second, got " + host.publishes.size();
        now.addAndGet(1200);
        plugin.refresh();
        assert host.publishes.size() == 5 : "the latest settings go out once there is room";
        assert ((Double) host.options.get(4).get("previewBase")) == (double) at(2026, 11, 8, 0, 0, NY) : "and they are the latest";
        plugin.stop();
    }

    static void zoneChange() {
        AtomicLong now = new AtomicLong(ZonedDateTime.of(2026, 12, 8, 0, 30, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli());
        java.util.concurrent.atomic.AtomicReference<ZoneId> zone = new java.util.concurrent.atomic.AtomicReference<>(ZoneId.of("UTC"));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, zone::get);
        plugin.start(host, new HashMap<>());
        assert host.publishes.size() == 1 && host.last().equals("native");
        zone.set(ZoneId.of("America/Los_Angeles")); // now local Dec 7, still advent
        plugin.refresh();
        assert host.publishes.size() == 2 && host.last().equals("native") : "a new time zone rebuilds the tap view";
        plugin.refresh();
        assert host.publishes.size() == 2 : "and only once";
        plugin.stop();
    }

    static void previewDoors() {
        // The real door and the preview door are kept apart: the factory gets a different store for each.
        AtomicLong now = new AtomicLong(at(2026, 12, 10, 12, 0, NY));
        Host host = new Host(true);
        List<OverlayFactory> factories = host.factories;
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        plugin.start(host, settings);
        settings.put("preview", "Advent");
        plugin.configure(settings);
        assert factories.size() == 2 && factories.get(0) != factories.get(1);
        assert ((AdventView.Factory) factories.get(0)).openedDay() != ((AdventView.Factory) factories.get(1)).openedDay() : "previews keep their own opened door";
        plugin.stop();
    }

    static void renderers() {
        AtomicLong now = new AtomicLong(at(2026, 12, 7, 12, 0, NY));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        plugin.start(host, settings);
        assert host.publishes.size() == 1 && host.last().equals("native") : "advent publishes the tap view";

        plugin.configure(new HashMap<>(settings));
        plugin.refresh();
        assert host.publishes.size() == 1 : "an unchanged save or tick does not rebuild the screensaver";

        now.set(at(2026, 12, 23, 23, 59, NY));
        plugin.refresh();
        assert host.publishes.size() == 1 : "still advent on Dec 23";

        now.set(at(2026, 12, 24, 0, 0, NY));
        plugin.refresh();
        assert host.last().equals("html") : "Dec 24 hands over to the page";
        assert host.options.get(1).get("previewBase") == null : "no preview by default";
        assert ((String) host.options.get(1).get("bannerPlan")).contains("It's Christmas Eve!") : "the page gets this year's banner plan";

        now.set(at(2026, 12, 26, 0, 0, NY));
        plugin.refresh();
        assert host.publishes.size() == 3 : "once Christmas is over, the page gets next year's banner plan";
        now.set(at(2027, 6, 1, 0, 0, NY));
        plugin.refresh();
        assert host.publishes.size() == 3 : "and nothing else until next December";

        settings.put("previewTime", "  2026-12-24 18:30  ");
        settings.put("preview", "Custom");
        plugin.configure(settings);
        assert ((Double) host.options.get(3).get("previewBase")) == (double) at(2026, 12, 24, 18, 30, NY) : "preview time is trimmed";
        settings.put("previewTime", new String(new char[100]).replace('\0', 'x'));
        assert new SantaPlugin.Shown(settings, 0).previewTime.length() == 40 : "preview time is capped";
        plugin.configure(settings);

        now.set(at(2027, 12, 1, 0, 0, NY));
        settings.put("preview", "Off");
        plugin.configure(settings);
        assert host.last().equals("native") : "next December switches back to the tap view";

        plugin.stop();
        plugin.start(host, settings);
        assert host.publishes.size() == 7 && host.last().equals("native") : "a new session publishes again";
        plugin.stop();
    }

    static void olderKs() {
        AtomicLong now = new AtomicLong(at(2026, 12, 7, 12, 0, NY));
        Host host = new Host(false);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        plugin.start(host, new HashMap<>());
        assert host.publishes.size() == 1 && host.last().equals("html") : "without touch, advent uses the page";
        now.set(at(2026, 12, 8, 12, 0, NY));
        plugin.refresh();
        assert host.publishes.size() == 1 : "it does not keep retrying the tap view";
        plugin.stop();

        // Starting outside advent on older KS, then crossing into Dec 1, must not reload the page for nothing.
        now.set(at(2026, 11, 30, 23, 59, NY));
        Host older = new Host(false);
        SantaPlugin later = new SantaPlugin(now::get, () -> NY);
        later.start(older, new HashMap<>());
        now.set(at(2026, 12, 1, 0, 1, NY));
        later.refresh();
        assert older.publishes.size() == 1 : "falling back to the same page publishes nothing";
        later.stop();
        later.stop(); // stopping twice is harmless
    }

    static void previews() {
        AtomicLong now = new AtomicLong(at(2026, 6, 1, 12, 0, NY));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("preview", "Advent");
        plugin.start(host, settings);
        assert host.last().equals("native") : "the Advent preview shows the tap view in June";
        assert Advent.adventDay(plugin.shownTime(), NY) == 7 : "the Advent preview starts on Dec 7";
        now.addAndGet(5 * 3_600_000L);
        assert Advent.adventDay(plugin.shownTime(), NY) == 8 : "preview time moves forward";

        settings.put("preview", "Live");
        plugin.configure(settings);
        assert host.last().equals("html") : "the Live preview uses the page";

        settings.put("preview", "Custom");
        settings.put("previewTime", "not a date");
        plugin.configure(settings);
        assert plugin.shownTime() == now.get() : "an unreadable custom time shows real time";
        plugin.stop();
    }

    static void dates() {
        for (String id : new String[] {"Pacific/Pago_Pago", "Pacific/Honolulu", "America/Los_Angeles", "America/New_York", "Pacific/Kiritimati"}) {
            ZoneId zone = ZoneId.of(id);
            for (int y : new int[] {2026, 2027, 2028}) {
                long t0 = Advent.takeoff(y);
                assert Advent.adventDay(at(y, 11, 30, 23, 59, zone), zone) == 0 : id + " Nov 30 is not advent";
                assert Advent.adventDay(at(y, 12, 1, 0, 0, zone), zone) == 1 : id + " Dec 1 opens door 1";
                long dec23 = at(y, 12, 23, 23, 59, zone);
                assert Advent.adventDay(dec23, zone) == (dec23 < t0 ? 23 : 0) : id + " Dec 23, unless the flight started";
                assert Advent.adventDay(t0, zone) == 0 : id + " never advent once Santa takes off";
                assert Advent.adventDay(at(y, 12, 24, 0, 0, zone), zone) == 0 : id + " Dec 24 is not advent";
                for (String p : new String[] {"Off-season", "Pre-flight", "Live", "Bedtime (red alert)", "Home"}) {
                    assert Advent.adventDay(Advent.previewStart(p, "", at(y, 6, 1, 12, 0, zone), zone, Banner.defaults()), zone) == 0 : id + " " + p + " preview is not advent";
                }
                assert Advent.adventDay(Advent.previewStart("Advent", "", at(y, 6, 1, 12, 0, zone), zone, Banner.defaults()), zone) == 7 : id + " Advent preview";
            }
        }
        assert Advent.parseLocal("2026-12-24 18:30", NY) == at(2026, 12, 24, 18, 30, NY);
        assert Advent.parseLocal(" 2026-12-07 ", NY) == at(2026, 12, 7, 0, 0, NY);
        for (String bad : new String[] {"2026-02-30", "2026-12-24 18:99", "2026-12-24 24:00", "0026-12-24", "tomorrow", "", null}) {
            assert Advent.parseLocal(bad, NY) == null : "rejects " + bad;
        }
        assert Advent.previewStart("Off", "", 0, NY, Banner.defaults()) == null;
        assert Advent.dayKey(at(2026, 12, 7, 23, 59, NY), NY).equals("2026-12-07");
    }

    static ZonedDateTime ny(int month, int day, int h, int m) { return ZonedDateTime.of(2026, month, day, h, m, 0, 0, NY); }

    static String shown(List<Banner.Row> rows, boolean on, ZonedDateTime t) {
        Banner.Row r = Banner.active(rows, on, t);
        return r == null ? null : r.text;
    }

    static Map<String, Object> row(boolean show, String day, String time, String text, String style) {
        Map<String, Object> m = new HashMap<>();
        m.put("show", show);
        m.put("day", day);
        String[] hm = time.split(":| ");
        m.put("hour", hm[0] + " " + hm[2]);
        m.put("minute", ":" + hm[1]);
        m.put("emoji", "");
        m.put("text", text);
        m.put("line2", "");
        m.put("style", style);
        return m;
    }

    static void banner() {
        List<Banner.Row> d = Banner.defaults();
        assert d.size() == 9 && d.get(4).minutes == 19 * 60 + 45 : "every default row has a valid time";
        assert shown(d, true, ny(12, 24, 11, 59)) == null : "nothing before the first row";
        assert "It's Christmas Eve!".equals(shown(d, true, ny(12, 24, 12, 0)));
        assert "RED ALERT: bedtime!".equals(shown(d, true, ny(12, 24, 19, 50)));
        assert "Shh… Santa is nearby".equals(shown(d, true, ny(12, 24, 23, 59)));
        assert "Too early! Back to bed until 7:00".equals(shown(d, true, ny(12, 25, 5, 0)));
        assert "Santa has been! Go wake the grown-ups".equals(shown(d, true, ny(12, 25, 11, 59)));
        assert shown(d, true, ny(12, 25, 12, 0)) == null : "an empty row hides it";
        assert shown(d, false, ny(12, 24, 19, 50)) == null : "the master switch hides everything";
        assert shown(d, true, ny(12, 23, 19, 50)) == null && shown(d, true, ny(12, 26, 1, 0)) == null : "no default rows on other days";

        List<Object> setting = new ArrayList<>();
        setting.add(row(true, Banner.DEC24, "7:30 PM", "Pajamas", "Highlight"));
        setting.add(row(false, Banner.DEC24, "7:45 PM", "Red alert", "Red alert"));
        setting.add(row(true, Banner.NIGHTLY, "7:30 PM", "Elves", "Normal"));
        setting.add(row(true, Banner.NIGHTLY, "7:30 PM", "Elves later in the list", "Normal"));
        setting.add(row(true, "Someday", "7:30 PM", "bad day", "Normal"));
        setting.add(row(true, Banner.DEC24, "7:50 PM", "bad time", "Normal")); // :50 isn't a Minute choice
        setting.add(row(true, Banner.DEC25, "6:00 AM", "Morning", "Nope"));
        setting.add("not a row");
        List<Banner.Row> rows = Banner.rows(setting);
        assert rows.size() == 5 : "rows with an unknown day or time are skipped";
        assert rows.get(4).style.equals("Normal") : "an unknown style is Normal";
        assert "Pajamas".equals(shown(rows, true, ny(12, 24, 19, 50))) : "an off row lets the one before it carry on";
        assert "Pajamas".equals(shown(rows, true, ny(12, 25, 3, 0))) : "Dec 24 carries past midnight";
        assert "Elves later in the list".equals(shown(rows, true, ny(12, 7, 20, 0))) : "a tie goes to the later row";
        assert shown(rows, true, ny(12, 8, 7, 0)) == null : "nightly rows don't cross midnight";
        assert Banner.rows(null).isEmpty() && Banner.rows("x").isEmpty();
        List<Object> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add(row(true, Banner.DEC24, "7:00 PM", "r" + i, "Normal"));
        assert Banner.rows(many).size() == 16 : "at most 16 rows";

        // The page's plan: spans that join end to start, and quotes that survive JSON.
        String plan = Banner.plan(d, true, 2026, null, NY);
        assert plan.startsWith("[[" + at(2026, 12, 24, 12, 0, NY) + "," + at(2026, 12, 24, 18, 30, NY) + ",") : plan.substring(0, 80);
        assert plan.contains("[" + at(2026, 12, 24, 20, 0, NY) + "," + at(2026, 12, 25, 0, 0, NY) + ",\"💤\"") : "Sleep runs to midnight";
        assert plan.endsWith("," + at(2026, 12, 25, 12, 0, NY) + ",\"🎁\",\"Santa has been! Go wake the grown-ups\",\"\",\"Morning\"]]");
        assert Banner.plan(d, false, 2026, null, NY).equals("[]") : "nothing when switched off";
        // On KS without touch screensavers the page shows advent, so it gets that day's Every night rows too.
        String nightly = Banner.plan(rows, true, 2026, java.time.LocalDate.of(2026, 12, 7), NY);
        assert nightly.startsWith("[[" + at(2026, 12, 7, 19, 30, NY) + "," + at(2026, 12, 8, 0, 0, NY) + ",\"\",\"Elves later in the list\"") : nightly.substring(0, 90);
        assert Banner.plan(rows, true, 2026, java.time.LocalDate.of(2026, 11, 7), NY).equals(Banner.plan(rows, true, 2026, null, NY)) : "no nightly rows outside advent";

        // Saved choices are plain ASCII, so a device in Arabic still reads them.
        java.util.Locale was = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"));
        try {
            assert Banner.rows(Banner.defaultSetting()).size() == 9 : "every default row parses in Arabic";
            assert Banner.quote("\n").equals("\"\\u000a\"") : "escapes use ASCII digits";
        } finally {
            java.util.Locale.setDefault(was);
        }
        assert Banner.quote("a\"b\\c\n").equals("\"a\\\"b\\\\c\\u000a\"");

        // The Bedtime preview starts two minutes into Red alert.
        Long bedtime = Advent.previewStart("Bedtime (red alert)", "", at(2026, 6, 1, 0, 0, NY), NY, d);
        assert bedtime == at(2026, 12, 24, 19, 47, NY);
        assert "RED ALERT: bedtime!".equals(shown(d, true, Instant.ofEpochMilli(bedtime).atZone(NY)));
        List<Object> tie = new ArrayList<>();
        tie.add(row(true, Banner.DEC24, "7:00 PM", "Hidden alert", "Red alert"));
        tie.add(row(true, Banner.DEC24, "7:00 PM", "Wins the tie", "Normal"));
        tie.add(row(true, Banner.DEC24, "8:15 PM", "Real alert", "Red alert"));
        Long tied = Advent.previewStart("Bedtime (red alert)", "", 0, NY, Banner.rows(tie));
        assert "Real alert".equals(shown(Banner.rows(tie), true, Instant.ofEpochMilli(tied).atZone(NY))) : "skips a Red alert row that never shows";
    }

    static void look() {
        // The font setting reaches the page, and an unknown value falls back to Storybook.
        Host host = new Host(false);
        SantaPlugin plugin = new SantaPlugin(() -> at(2026, 6, 1, 12, 0, NY), () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("font", "Typewriter");
        plugin.start(host, settings);
        assert "Typewriter".equals(host.last(0).get("font"));
        settings.put("font", "Wingdings");
        plugin.configure(settings);
        assert "Storybook".equals(host.last(0).get("font")) : "unknown font falls back";
        plugin.stop();
        assert Advent.FONTS.size() == Advent.FONT_FAMILIES.length;
        // The same stars as santa.js: tests/santa.test.js checks the page's second star sits at x 933.5944.
        double[] r = Advent.randoms(7, 8);
        assert String.format(java.util.Locale.ROOT, "%.4f", r[4] * 1280).equals("933.5944");
        // The lights: bright, a short fade, dim, a short fade back.
        assert Advent.twinkle(0) == 1 && Advent.twinkle(3599) == 1;
        assert Advent.twinkle(4000) == 0.4f && Advent.twinkle(7599) == 0.4f;
        assert Math.abs(Advent.twinkle(3800) - 0.7f) < 1e-4;
        assert Math.abs(Advent.twinkle(7800) - 0.7f) < 1e-4 : "and back up";
        // Door wrapping matches santa.js doorColor (tests/santa.test.js checks the same positions).
        int[] colors = new int[8], positions = {1, 2, 3, 4, 5, 6, 9, 12};
        for (int i = 0; i < 8; i++) colors[i] = Advent.doorColor(positions[i]);
        assert java.util.Arrays.equals(colors, new int[] {2, 0, 1, 0, 2, 1, 2, 1});
        // Countdown text, as tests/santa.test.js checks santa.js countdown.
        long minute = 60_000;
        assert Advent.countdown(((16 * 24 + 4) * 60 + 5) * minute, false).equals("16 d 4 h 5 m");
        assert Advent.countdown(((16 * 24 + 4) * 60 + 5) * minute + 9_000, true).equals("16 d 4 h 05 m 09 s");
        assert Advent.countdown(65_000, true).equals("01 m 05 s");
        assert Advent.countdown(-5_000, true).equals("00 m 00 s");
        assert Advent.countdown(30_000, false).equals("1 m");
        assert Advent.countdown(-5_000, false).equals("1 m") && Advent.countdown(-500, true).equals("00 m 00 s");
        assert Advent.countdown(86_400_000, false).equals("24 h 0 m") && Advent.countdown(86_400_000, true).equals("24 h 00 m 00 s");
        assert Advent.countdown(86_400_001, false).equals("1 d 0 h 1 m") && Advent.countdown(86_400_001, true).equals("1 d 0 h 00 m 01 s");
        assert Advent.countdown(3_600_000, true).equals("1 h 00 m 00 s");
        // The countdown settings reach the page: on, on, off by default.
        Host page = new Host(false);
        SantaPlugin p2 = new SantaPlugin(() -> at(2026, 6, 1, 12, 0, NY), () -> NY);
        p2.start(page, new HashMap<>());
        assert Boolean.TRUE.equals(page.last(0).get("countdownTakeoff")) && Boolean.TRUE.equals(page.last(0).get("countdownArrival"));
        assert Boolean.FALSE.equals(page.last(0).get("countdownSeconds"));
        assert "America/New_York".equals(page.last(0).get("zone")) : "the page gets the zone, so a new zone republishes it";
        p2.stop();
    }

    static Map<String, Object> entity(String status, String state) {
        Map<String, Object> m = new HashMap<>();
        m.put("status", status);
        m.put("state", state);
        return m;
    }

    static void weather() {
        assert Advent.weatherLook("pouring").equals("rain") && Advent.weatherLook("snowy-rainy").equals("snow");
        assert Advent.weatherLook("lightning-rainy").equals("storm") && Advent.weatherLook("partlycloudy").equals("partly");
        assert Advent.weatherLook("sunny").equals("sunny") && Advent.weatherLook("clear-night").equals("clear");
        assert Advent.weatherLook("21.5").isEmpty() && Advent.weatherLook(null).isEmpty();
        assert Advent.WEATHER_PREVIEWS.size() == Advent.WEATHER_LOOKS.length;

        Host host = new Host(false);
        // Each read moves the clock a second, past the four-publishes-a-second guard.
        AtomicLong now = new AtomicLong(at(2026, 6, 1, 12, 0, NY));
        SantaPlugin plugin = new SantaPlugin(() -> now.addAndGet(1000), () -> NY);
        Map<String, Object> settings = new HashMap<>();
        plugin.start(host, settings);
        assert host.subscribed.isEmpty() && "".equals(host.last(0).get("weather")) : "no entity, no subscription, clear sky";
        settings.put("weatherEntity", "weather.home");
        plugin.configure(settings);
        assert host.subscribed.equals(java.util.Collections.singleton("ha.entity.weather.home"));
        plugin.onEvent("ks.ha.entity.weather.home", entity("available", "snowy"));
        assert "snow".equals(host.last(0).get("weather"));
        int n = host.publishes.size();
        plugin.onEvent("ks.ha.entity.weather.home", entity("connecting", null));
        plugin.onEvent("ks.ha.entity.weather.other", entity("available", "rainy"));
        assert host.publishes.size() == n : "a reconnect keeps the sky, and other entities are ignored";
        plugin.onEvent("ks.ha.entity.weather.home", entity("disconnected", null));
        assert "".equals(host.last(0).get("weather")) : "signed out or offline: no stale storm";
        plugin.onEvent("ks.ha.entity.weather.home", entity("available", "snowy"));
        plugin.onEvent("ks.ha.entity.weather.home", entity("unavailable", "unavailable"));
        assert "".equals(host.last(0).get("weather")) : "an unavailable entity shows the usual sky";
        // The Weather preview wins over the entity.
        settings.put("weatherPreview", "Storm");
        plugin.configure(settings);
        assert "storm".equals(host.last(0).get("weather"));
        settings.put("weatherPreview", "Off");
        settings.put("weatherEntity", "");
        plugin.configure(settings);
        assert host.subscribed.isEmpty() && "".equals(host.last(0).get("weather")) : "clearing the entity unsubscribes";
        plugin.stop();
        // A restart subscribes again: KS revoked the old session's subscriptions.
        settings.put("weatherEntity", "weather.home");
        Host again = new Host(false);
        plugin.start(again, settings);
        assert again.subscribed.contains("ha.entity.weather.home");
        plugin.stop();
        // A weather change republishes the tap view too, so it draws the new sky.
        Host touch = new Host(true);
        SantaPlugin advent = new SantaPlugin(() -> at(2026, 12, 7, 12, 0, NY), () -> NY);
        advent.start(touch, settings);
        int views = touch.factories.size();
        advent.onEvent("ks.ha.entity.weather.home", entity("available", "fog"));
        assert touch.factories.size() == views + 1 && "native".equals(touch.last());
        advent.stop();

        // During the flight the map has no sky: a weather change publishes nothing.
        Host flight = new Host(false);
        SantaPlugin live = new SantaPlugin(() -> at(2026, 12, 24, 12, 0, NY), () -> NY);
        live.start(flight, settings);
        int before = flight.publishes.size();
        live.onEvent("ks.ha.entity.weather.home", entity("available", "pouring"));
        assert flight.publishes.size() == before && "".equals(flight.last(0).get("weather"));
        live.stop();

        // Weather comes back once Home ends: on Boxing Day in Sydney the scenery shows the weather again.
        ZoneId syd = ZoneId.of("Australia/Sydney");
        Host boxing = new Host(false);
        SantaPlugin dec26 = new SantaPlugin(() -> at(2026, 12, 26, 12, 0, syd), () -> syd);
        dec26.start(boxing, settings);
        dec26.onEvent("ks.ha.entity.weather.home", entity("available", "sunny"));
        assert "sunny".equals(boxing.last(0).get("weather")) : boxing.last(0).get("weather");
        dec26.onEvent(null, null); // a malformed event can't throw
        dec26.stop();

        // No weather: snow in the north, a clear night in the south, by zone, including names Android may report.
        for (String z : new String[] {"Australia/Sydney", "Pacific/Auckland", "NZ", "America/Sao_Paulo", "America/Buenos_Aires",
            "America/Argentina/Cordoba", "Africa/Harare", "America/La_Paz", "Pacific/Pago_Pago", "US/Samoa", "America/Santiago", "Asia/Jakarta"}) {
            assert Advent.southern(ZoneId.of(z)) : z;
        }
        for (String z : new String[] {"America/Edmonton", "Europe/London", "Asia/Tokyo", "Pacific/Honolulu", "America/Bogota", "UTC"}) {
            assert !Advent.southern(ZoneId.of(z)) : z;
        }
        Host south = new Host(false);
        SantaPlugin aus = new SantaPlugin(() -> at(2026, 6, 1, 12, 0, syd), () -> syd);
        aus.start(south, new HashMap<>());
        assert "clear".equals(south.last(0).get("weather"));
        aus.stop();

        // A host that throws can't escape onEvent, and a failed subscribe is retried on the next save.
        Host broken = new Host(false) {
            boolean fail = true;
            @Override public void subscribe(String event) {
                if (fail) { fail = false; throw new IllegalStateException("not yet"); }
                super.subscribe(event);
            }
            @Override public void publishScreensaverAsset(String key, String title, String entry, Map<String, Object> data) {
                if ("storm".equals(data.get("weather"))) throw new IllegalStateException("rate_limited");
                super.publishScreensaverAsset(key, title, entry, data);
            }
        };
        SantaPlugin retry = new SantaPlugin(() -> now.addAndGet(1000), () -> NY);
        retry.start(broken, settings);
        assert broken.subscribed.isEmpty();
        retry.configure(settings);
        assert broken.subscribed.contains("ha.entity.weather.home") : "retried";
        retry.onEvent("ks.ha.entity.weather.home", entity("available", "lightning"));
        retry.stop();
    }

    /** Regressions from the v0.4.0 pre-release reviews. */
    static void finalReview() {
        // Rows with a | in their text still compare by their real fields.
        Map<String, Object> a = row(true, "Dec 24", "7:00 PM", "A|B", "Normal"), b = row(true, "Dec 24", "7:00 PM", "A", "Normal");
        a.put("line2", "C");
        b.put("line2", "B|C");
        assert !Banner.rows(java.util.Arrays.asList(a)).toString().equals(Banner.rows(java.util.Arrays.asList(b)).toString());
        // On Dec 23 the page's plan still starts a Dec 24 12 AM row at midnight.
        List<Banner.Row> rows = Banner.rows(java.util.Arrays.asList(row(true, "Dec 24", "12:00 AM", "Midnight!", "Normal")));
        String plan = Banner.plan(rows, true, 2026, java.time.LocalDate.of(2026, 12, 23), NY);
        assert plan.contains("[" + at(2026, 12, 24, 0, 0, NY) + ",") && plan.contains("Midnight!") : plan;
        // A clock set back a day doesn't hold publishes back until the old stamps come round again.
        AtomicLong now = new AtomicLong(at(2026, 6, 2, 12, 0, NY));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        plugin.start(host, settings);
        for (int i = 1; i <= 4; i++) {
            settings.put("font", Advent.FONTS.get(i));
            plugin.configure(settings);
        }
        now.addAndGet(-86_400_000L);
        settings.put("font", "Storybook");
        plugin.configure(settings);
        assert "Storybook".equals(host.last(0).get("font")) : "published despite the clock going back";
        plugin.stop();
        // KS without touch screensavers: the first page already has tonight's Every night rows.
        Host old = new Host(false);
        SantaPlugin p3 = new SantaPlugin(() -> at(2026, 12, 7, 20, 0, NY), () -> NY);
        Map<String, Object> nightly = new HashMap<>();
        nightly.put("bannerStates", java.util.Arrays.asList(row(true, "Every night, Dec 1–23", "7:30 PM", "Lights out", "Sleep")));
        p3.start(old, nightly);
        assert ((String) old.options.get(0).get("bannerPlan")).contains("Lights out") : "first publish has tonight's row";
        p3.stop();
    }

    static void previewKeepsTime() {
        // Editing a banner row while a preview runs must not send the preview back to its start.
        AtomicLong now = new AtomicLong(at(2026, 6, 1, 12, 0, NY));
        Host host = new Host(true);
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("preview", "Live");
        plugin.start(host, settings);
        long first = plugin.shownTime();
        now.addAndGet(3 * 3_600_000L);
        settings.put("banner", false);
        plugin.configure(settings);
        assert plugin.shownTime() == first + 3 * 3_600_000L : "the preview keeps running";
        settings.put("preview", "Home");
        plugin.configure(settings);
        assert plugin.shownTime() == Advent.previewStart("Home", "", now.get(), NY, Banner.defaults()) : "a new preview starts fresh";
        plugin.stop();
    }

    static void resetOnOlderKs() {
        AtomicLong now = new AtomicLong(at(2026, 12, 24, 19, 0, NY));
        Map<String, Object> saved = new HashMap<>();
        Host host = new Host(true) {
            @Override public void saveSettings(Map<String, Object> values) { saved.putAll(values); }
        };
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("bannerStates", new ArrayList<>());
        settings.put("preview", "Off");
        plugin.start(host, settings);
        plugin.execute("resetBanner", new HashMap<>());
        assert saved.get("bannerStates").equals(Banner.defaultSetting()) && "Off".equals(saved.get("preview")) : "without updateSettings, all settings are saved";
        plugin.stop();
    }

    static void reset() {
        AtomicLong now = new AtomicLong(at(2026, 12, 24, 19, 0, NY));
        Map<String, Object> saved = new HashMap<>();
        Host host = new Host(true) {
            @Override public void updateSettings(Map<String, Object> values) { saved.putAll(values); }
        };
        SantaPlugin plugin = new SantaPlugin(now::get, () -> NY);
        Map<String, Object> settings = new HashMap<>();
        settings.put("bannerStates", new ArrayList<>());
        plugin.start(host, settings);
        assert host.options.get(0).get("bannerPlan").equals("[]") : "no rows, no banner";
        plugin.execute("resetBanner", new HashMap<>());
        assert saved.get("bannerStates").equals(Banner.defaultSetting()) : "Reset saves the default rows";
        assert ((String) host.last(1).get("bannerPlan")).contains("RED ALERT") : "and shows them straight away";
        plugin.stop();
    }

    static void layouts() {
        float[][] screens = {{1280, 800}, {800, 1280}, {1920, 1080}, {1080, 2400}, {2400, 1080}, {1024, 1024}, {768, 1024}};
        for (float[] s : screens) {
            Advent.Layout l = Advent.Layout.of(s[0], s[1]);
            assert l.columns == (s[1] > s[0] ? 4 : 6) : "portrait screens get 4 columns";
            for (int i = 0; i < 24; i++) {
                assert l.doorX(i) >= 0 && l.doorX(i) + Advent.DOOR_W <= l.width : "door " + i + " inside the stage";
                assert l.doorY(i) >= 120 && l.doorY(i) + Advent.DOOR_H < l.captionY - 30 : "door " + i + " clear of the top widgets and the caption";
            }
            assert l.captionY < l.metaY && l.metaY + 20 < l.hintY - 15 && l.hintY < l.height : "text in order and on the stage";
            float scale = l.scale(s[0], s[1]);
            assert l.width * scale <= s[0] + 0.01 && l.height * scale <= s[1] + 0.01 : "the scaled stage fits the screen";
            assert scale * Advent.DOOR_W >= 0.1 * Math.min(s[0], s[1]) : "doors stay a usable size";
        }
    }

    static Map<String, Object> alarm(String phase, String label, String at, String snoozedUntil) {
        Map<String, Object> m = new HashMap<>();
        m.put("phase", phase);
        m.put("label", label);
        m.put("at", at);
        m.put("snoozedUntil", snoozedUntil);
        m.put("next", null);
        return m;
    }

    static Host alarmHost() {
        Host h = new Host(true);
        h.alarmView = true;
        return h;
    }

    static void alarms() {
        AtomicLong now = new AtomicLong(at(2026, 12, 7, 12, 0, NY));
        java.util.function.LongSupplier ticking = () -> now.addAndGet(1000); // past the four-publishes-a-second guard
        Map<String, Object> on = new HashMap<>();
        on.put("alarms", true);

        // Off by default: no subscription and no alarm publish.
        Host host = alarmHost();
        SantaPlugin plugin = new SantaPlugin(ticking, () -> NY);
        List<Runnable> tasks = new ArrayList<>();
        List<Long> delays = new ArrayList<>();
        plugin.later = (task, millis) -> { tasks.add(task); delays.add(millis); };
        Map<String, Object> settings = new HashMap<>();
        plugin.start(host, settings);
        assert "native".equals(host.last()) && host.alarmPublishes == 0 && host.subscribed.isEmpty() && host.commands.isEmpty();
        // Switched on during advent: subscribe, then the 5-argument publish, then the read.
        plugin.configure(on);
        assert "alarm".equals(host.last()) && host.subscribed.contains("alarm.state") : host.publishes;
        assert host.commands.equals(java.util.Arrays.asList("getAlarmState"));
        assert host.factory().alarm() == null : "nothing drawn until KS answers";
        int n = host.publishes.size();
        plugin.configure(on);
        plugin.refresh();
        assert host.publishes.size() == n && host.commands.size() == 1 : "the same switch publishes and reads nothing more";
        // A failed read retries with backoff; it never gives up on the feature.
        host.callbacks.get(0).onResult(false, null, "timeout");
        assert host.factory().alarm() == null && tasks.size() == 1 && delays.get(0) == 1000;
        tasks.get(0).run();
        assert host.commands.size() == 2;
        host.callbacks.get(1).onResult(true, alarm("bogus", "", null, null), null); // an unknown phase counts as a failed read
        assert tasks.size() == 2 && delays.get(1) == 2000;
        tasks.get(1).run();
        // An event wins over a read still on its way.
        plugin.onEvent("ks.alarm.state", alarm("ringing", "Wake up", "2026-12-07T12:00:00Z", null));
        assert host.factory().alarm().ringing() && "Wake up".equals(host.factory().alarm().title(false));
        host.callbacks.get(2).onResult(true, alarm("idle", "", null, null), null);
        assert host.factory().alarm().ringing() : "the older read lost";
        assert tasks.size() == 2 : "and nothing retries";
        // A button goes to KS.
        host.factory().command().accept("snoozeAlarm");
        assert "snoozeAlarm".equals(host.commands.get(host.commands.size() - 1));
        host.callbacks.get(host.callbacks.size() - 1).onResult(false, null, "no alarm is ringing"); // logged, not thrown

        // While it rings a weather-only republish waits, and the ring's end lets it out.
        on.put("weatherEntity", "weather.home");
        plugin.configure(on);
        n = host.publishes.size();
        plugin.onEvent("ks.ha.entity.weather.home", entity("available", "snowy"));
        assert host.publishes.size() == n : "held while ringing";
        plugin.onEvent("ks.alarm.state", alarm("snoozed", "Wake up", "2026-12-07T12:00:00Z", "2026-12-07T12:09:00Z"));
        assert host.publishes.size() == n + 1 && "alarm".equals(host.last()) : "published once the ring ends";
        assert host.factory().alarm().title(false).startsWith("Snoozed until 7:09") || !java.util.Locale.getDefault().getLanguage().equals("en");
        // Turning the switch off republishes without the flag and unsubscribes; the panel can't draw.
        AdventView.Factory withAlarms = host.factory();
        on.put("alarms", false);
        plugin.configure(on);
        assert "native".equals(host.last()) && !host.subscribed.contains("alarm.state") && withAlarms.alarm() == null;
        assert host.factory().alarm() == null;
        on.put("alarms", true);
        plugin.configure(on);
        assert "alarm".equals(host.last()) && host.factory().alarm() == null : "on again: state unknown until read";
        // Outside advent the page shows, so no alarms there.
        now.set(at(2026, 12, 24, 12, 0, NY));
        plugin.refresh();
        assert "html".equals(host.last()) && !host.subscribed.contains("alarm.state");
        n = host.publishes.size();
        on.put("alarms", false);
        plugin.configure(on);
        on.put("alarms", true);
        plugin.configure(on);
        assert host.publishes.size() == n : "the switch doesn't touch the page";
        plugin.stop();
        host.factory().command().accept("stopAlarm"); // a button after stop() doesn't throw
        on.remove("weatherEntity");

        // One read at a time: republishes while the state is unknown start no second chain.
        now.set(at(2026, 12, 7, 12, 0, NY));
        Host chains = alarmHost();
        SantaPlugin p6 = new SantaPlugin(ticking, () -> NY);
        List<Runnable> waits = new ArrayList<>();
        p6.later = (task, millis) -> waits.add(task);
        Map<String, Object> watched = new HashMap<>(on);
        watched.put("weatherEntity", "weather.home");
        p6.start(chains, watched);
        p6.onEvent("ks.ha.entity.weather.home", entity("available", "snowy"));
        p6.onEvent("ks.ha.entity.weather.home", entity("available", "rainy"));
        assert chains.publishes.size() == 3 && chains.commands.size() == 1 : "one read for three publishes, got " + chains.commands;
        chains.callbacks.get(0).onResult(false, null, "timeout");
        p6.onEvent("ks.ha.entity.weather.home", entity("available", "fog"));
        assert chains.commands.size() == 1 && waits.size() == 1 : "the retry is the only chain";
        waits.get(0).run();
        chains.callbacks.get(1).onResult(true, alarm("idle", "", null, null), null);
        assert chains.factory().alarm() != null && chains.commands.size() == 2;
        // stop() forgets the live views.
        p6.views.add(null);
        p6.stop();
        assert p6.views.isEmpty() : "stop clears the views";

        // Off and on again inside a rate-limited second still reads, though nothing republishes.
        AtomicLong fixed = new AtomicLong(at(2026, 12, 7, 12, 0, NY));
        Host limited = alarmHost();
        SantaPlugin p7 = new SantaPlugin(fixed::get, () -> NY);
        p7.later = (task, millis) -> {};
        p7.start(limited, on);
        limited.callbacks.get(0).onResult(true, alarm("idle", "", null, null), null);
        Map<String, Object> fonts = new HashMap<>(on);
        for (int i = 1; i <= 3; i++) {
            fonts.put("font", Advent.FONTS.get(i));
            p7.configure(fonts); // four publishes this second
        }
        n = limited.publishes.size();
        fonts.put("alarms", false);
        p7.configure(fonts);
        fonts.put("alarms", true);
        p7.configure(fonts);
        assert limited.publishes.size() == n && "alarm".equals(limited.last()) : "rate limited: the flagged view stays";
        assert limited.commands.size() == 2 && "getAlarmState".equals(limited.commands.get(1)) : "and it is read again: " + limited.commands;
        p7.stop();

        // June with the switch on: never subscribes.
        now.set(at(2026, 6, 1, 12, 0, NY));
        Host june = alarmHost();
        SantaPlugin summer = new SantaPlugin(ticking, () -> NY);
        summer.start(june, on);
        assert "html".equals(june.last()) && june.subscribed.isEmpty() && june.alarmPublishes == 0;
        summer.stop();

        // A busy subscribe publishes with touch alone; a later refresh subscribes and publishes with the flag.
        now.set(at(2026, 12, 7, 12, 0, NY));
        Host busy = new Host(true) {
            boolean fail = true;
            @Override public void subscribe(String event) {
                if (fail) { fail = false; throw new IllegalStateException("busy"); }
                super.subscribe(event);
            }
        };
        busy.alarmView = true;
        SantaPlugin retry = new SantaPlugin(ticking, () -> NY);
        retry.start(busy, on);
        assert "native".equals(busy.last()) && busy.alarmPublishes == 0 : "busy is not too old";
        AdventView.Factory touchOnly = busy.factory();
        retry.refresh();
        assert "alarm".equals(busy.last()) && busy.commands.contains("getAlarmState");
        retry.onEvent("ks.alarm.state", alarm("ringing", "", null, null));
        assert busy.factory().alarm() != null && touchOnly.alarm() == null : "a view published without the flag never draws the panel";
        retry.stop();

        // KS with alarm.state and touch, but before the 5-argument publish: no subscription and no panel.
        Host older = new Host(true);
        SantaPlugin p2 = new SantaPlugin(ticking, () -> NY);
        p2.start(older, on);
        assert "native".equals(older.last()) && !older.subscribed.contains("alarm.state") && older.commands.isEmpty() : older.publishes;
        p2.onEvent("ks.alarm.state", alarm("ringing", "", null, null));
        assert older.factory().alarm() == null : "draws no panel";
        n = older.publishes.size();
        on.put("alarms", false);
        p2.configure(on);
        on.put("alarms", true);
        p2.configure(on);
        p2.refresh();
        assert older.publishes.size() == n && older.alarmPublishes == 1 : "toggling on an older host republishes nothing and tries once";
        p2.stop();
        // start() resets the flags: a new session on a newer KS gets alarms, even without a stop() between.
        p2.start(new Host(true), on);
        Host newer = alarmHost();
        p2.start(newer, on);
        assert "alarm".equals(newer.last()) && newer.factory().alarm() == null;
        // and it forgets the last session's alarm
        p2.onEvent("ks.alarm.state", alarm("ringing", "", null, null));
        p2.stop();
        Host third = alarmHost();
        p2.start(third, on);
        assert third.factory().alarm() == null : "a new session starts unknown";
        newer.callbacks.get(0).onResult(true, alarm("ringing", "", null, null), null); // the old session's read is dropped
        assert third.factory().alarm() == null;
        p2.stop();

        // KS 2026.11.1: every call throws; 5 → 4 → HTML without throwing.
        Host ancient = new Host(false);
        ancient.alarmEvents = false;
        SantaPlugin p3 = new SantaPlugin(ticking, () -> NY);
        p3.start(ancient, on);
        p3.refresh();
        p3.onEvent("ks.alarm.state", alarm("ringing", "", null, null));
        assert "html".equals(ancient.last()) && ancient.subscribed.isEmpty() && ancient.alarmPublishes == 0;
        p3.stop();
        // Touch but no alarm.state (KS 2026.11.29 and older): the tap view, and the refusal is remembered.
        Host noEvents = new Host(true);
        noEvents.alarmEvents = false;
        p3.start(noEvents, on);
        p3.refresh();
        p3.configure(on);
        assert "native".equals(noEvents.last()) && noEvents.alarmSubscribes == 1 && noEvents.alarmPublishes == 0 : "too old is not asked again";
        p3.stop();
        // Subscribe works but the 5-argument call is a LinkageError and touch is unsupported: HTML, unsubscribed.
        Host linkage = new Host(false) {
            @Override public void publishScreensaverView(String key, String title, OverlayFactory factory, boolean touches, boolean alarms) {
                alarmPublishes++;
                throw new NoSuchMethodError("publishScreensaverView");
            }
        };
        SantaPlugin p4 = new SantaPlugin(ticking, () -> NY);
        p4.start(linkage, on);
        p4.refresh();
        assert "html".equals(linkage.last()) && !linkage.subscribed.contains("alarm.state") && linkage.alarmPublishes == 1;
        p4.stop();

        // A busy read retries; a button whose host throws, or whose log throws, stays inside.
        Host thrower = new Host(true) {
            int reads;
            @Override public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
                if ("getAlarmState".equals(command) && reads++ == 0) throw new IllegalStateException("rate_limited");
                if ("stopAlarm".equals(command)) throw new IllegalStateException("revoked");
                if ("snoozeAlarm".equals(command)) throw new NoSuchMethodError("executeCommand");
                super.executeCommand(command, arguments, callback);
            }
            @Override public void log(String message) { throw new IllegalStateException("revoked"); }
        };
        thrower.alarmView = true;
        SantaPlugin p5 = new SantaPlugin(ticking, () -> NY);
        List<Runnable> later = new ArrayList<>();
        p5.later = (task, millis) -> later.add(task);
        p5.start(thrower, on);
        assert later.size() == 1 && thrower.commands.isEmpty() : "a busy read retries";
        later.get(0).run();
        assert thrower.commands.equals(java.util.Arrays.asList("getAlarmState"));
        for (String c : new String[] {"stopAlarm", "snoozeAlarm"}) {
            try {
                thrower.factory().command().accept(c);
            } catch (Throwable t) {
                throw new AssertionError("a button let " + t + " out onto the main thread");
            }
        }
        p5.stop();
        later.get(0).run(); // a retry after stop() does nothing
        assert thrower.commands.size() == 1;
    }

    static void alarmPanel() {
        try {
            alarmTimes();
        } catch (java.time.DateTimeException e) {
            throw new AssertionError("a bad alarm time threw " + e);
        }
    }

    static void alarmTimes() {
        assert SantaPlugin.AlarmShown.time(null, NY) == null && SantaPlugin.AlarmShown.time("soon", NY) == null;
        assert SantaPlugin.AlarmShown.time(42, NY) == null && SantaPlugin.AlarmShown.time("2026-13-40T99:00:00Z", NY) == null;
        assert SantaPlugin.AlarmShown.clock(SantaPlugin.AlarmShown.time("2026-12-07T12:00:00Z", NY), false).startsWith("7:00");
        java.time.ZonedDateTime evening = SantaPlugin.AlarmShown.time("2026-12-08T00:00:00Z", NY);
        assert SantaPlugin.AlarmShown.clock(evening, true).equals("19:00") && SantaPlugin.AlarmShown.clock(evening, false).startsWith("7:00") : "the device's 24-hour setting";
        assert SantaPlugin.AlarmShown.of(alarm("ringing?", "", null, null), NY) == null;
        assert SantaPlugin.AlarmShown.of(alarm(null, "", null, null), NY) == null;
        SantaPlugin.AlarmShown ringing = SantaPlugin.AlarmShown.of(alarm("ringing", "  ", "bad", null), NY);
        assert ringing.at == null && "Alarm".equals(ringing.title(false)) : "an empty label reads Alarm and a bad time is no time";
        Map<String, Object> odd = alarm("ringing", null, null, null);
        odd.put("label", 7);
        assert "Alarm".equals(SantaPlugin.AlarmShown.of(odd, NY).title(false));
        SantaPlugin.AlarmShown sunrise = SantaPlugin.AlarmShown.of(alarm("sunrise", "Work", "2026-12-07T12:00:00Z", null), NY);
        assert sunrise.title(false).startsWith("Sunrise · alarm at 7:00") && "Sunrise".equals(SantaPlugin.AlarmShown.of(alarm("sunrise", "", null, null), NY).title(false));
        SantaPlugin.AlarmShown snoozed = SantaPlugin.AlarmShown.of(alarm("snoozed", "", "2026-12-07T12:00:00Z", "2026-12-07T12:09:00Z"), NY);
        assert snoozed.title(false).startsWith("Snoozed until 7:09") && "Snoozed".equals(SantaPlugin.AlarmShown.of(alarm("snoozed", "", null, "x"), NY).title(false));
        assert snoozed.title(true).equals("Snoozed until 7:09") && SantaPlugin.AlarmShown.of(alarm("sunrise", "", "2026-12-08T00:00:00Z", null), NY).title(true).equals("Sunrise · alarm at 19:00");
        SantaPlugin.AlarmShown idle = SantaPlugin.AlarmShown.of(alarm("idle", "", null, null), NY);
        assert idle.title(false) == null && idle.buttons().length == 0;
        assert ringing.buttons().length == 2 && "snoozeAlarm".equals(ringing.buttons()[0][1]) && "stopAlarm".equals(ringing.buttons()[1][1]);
        assert sunrise.buttons().length == 1 && "stopAlarm".equals(sunrise.buttons()[0][1]) : "Stop on a sunrise is stopAlarm, never endAlarmSunrise";
        assert snoozed.buttons().length == 1 && "stopAlarm".equals(snoozed.buttons()[0][1]);

        Advent.Layout tall = Advent.Layout.of(800, 1280);
        Advent.AlarmPanel ring = Advent.AlarmPanel.of(tall, ringing, false), snooze = Advent.AlarmPanel.of(tall, snoozed, false);
        float edge = ring.boxes[0][2] - 2, middle = (ring.boxes[0][1] + ring.boxes[0][3]) / 2;
        assert "snoozeAlarm".equals(ring.commandAt(edge, middle)) && "stopAlarm".equals(snooze.commandAt(edge, middle)) : "portrait: Snooze's edge is under Stop";
        assert Advent.AlarmPanel.tap("snoozeAlarm", snooze, edge, middle) == null : "a press on Snooze never sends Stop";
        float[][] screens = {{1280, 800}, {800, 1280}, {1920, 1080}, {1080, 2400}, {1024, 1024}, {768, 1024}};
        for (float[] s : screens) {
            Advent.Layout l = Advent.Layout.of(s[0], s[1]);
            assert Advent.AlarmPanel.of(l, null, false) == null && Advent.AlarmPanel.of(l, idle, false) == null : "unknown or idle: no panel";
            for (SantaPlugin.AlarmShown a : new SantaPlugin.AlarmShown[] {ringing, sunrise, snoozed}) {
                Advent.AlarmPanel p = Advent.AlarmPanel.of(l, a, false);
                float doorsEnd = l.doorY(23) + Advent.DOOR_H + Advent.GAP; // the last row's tap slack
                assert p.left >= 0 && p.right <= l.width && p.top > doorsEnd && p.bottom < l.hintY - 15 : "over the caption, under the doors, hint left showing";
                assert p.top < l.captionY - 30 && p.bottom > l.metaY : "covers the caption and meta lines";
                assert p.boxes.length == a.buttons().length;
                for (int i = 0; i < p.boxes.length; i++) {
                    float[] b = p.boxes[i];
                    assert b[0] >= p.left && b[2] <= p.right && b[1] >= p.top && b[3] <= p.bottom : "button inside the panel";
                    assert b[2] - b[0] >= 180 && b[3] - b[1] >= 72 : "big buttons";
                    assert i == 0 || b[0] > p.boxes[i - 1][2] : "buttons apart";
                    assert p.hit((b[0] + b[2]) / 2, (b[1] + b[3]) / 2) == i;
                    assert p.hit(b[0] - 1, (b[1] + b[3]) / 2) == Advent.AlarmPanel.PANEL : "beside a button the panel takes it";
                }
                assert p.centered || p.titleRight <= p.boxes[0][0] : "the line stays clear of the buttons";
                assert p.hit(p.left + 2, p.bottom - 2) == Advent.AlarmPanel.PANEL && p.hit(p.right - 2, p.top + 2) == Advent.AlarmPanel.PANEL;
                assert p.hit(p.left + 10, p.top - 1) == Advent.AlarmPanel.OUTSIDE && p.hit(p.left + 10, p.bottom + 1) == Advent.AlarmPanel.OUTSIDE;
                assert p.hit(l.doorX(0) + 10, l.doorY(0) + 10) == Advent.AlarmPanel.OUTSIDE : "doors stay outside";
                // A finger held through a phase change sends nothing, even with another command's button under it.
                for (SantaPlugin.AlarmShown b : new SantaPlugin.AlarmShown[] {ringing, sunrise, snoozed}) {
                    Advent.AlarmPanel q = Advent.AlarmPanel.of(l, b, false);
                    for (float[] box : p.boxes) {
                        for (float x = box[0]; x <= box[2]; x += 5) {
                            float y = (box[1] + box[3]) / 2;
                            String down = p.commandAt(x, y), run = Advent.AlarmPanel.tap(down, q, x, y);
                            assert run == null || run.equals(down) : "went down on " + down + ", sent " + run;
                            assert a != b || down.equals(run) : "the same panel sends what was pressed";
                        }
                    }
                }
                assert Advent.AlarmPanel.tap(null, p, p.left + 2, p.top + 2) == null && Advent.AlarmPanel.tap("stopAlarm", null, 0, 0) == null;
                float scale = l.scale(s[0], s[1]);
                assert scale * (p.boxes[0][3] - p.boxes[0][1]) >= 0.05 * Math.min(s[0], s[1]) : "buttons a finger's size on screen";
            }
        }
    }
}
