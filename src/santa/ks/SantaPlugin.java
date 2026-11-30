// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Registers the Santa Tracker screensaver under one key. During advent it is a native view that takes taps, so
 * today's door can be opened by hand. The rest of the year, and on KS releases without touch screensavers, it is
 * the HTML page in assets/santa, which works everything else out from the clock.
 */
public final class SantaPlugin implements KioskPlugin {
    static final String KEY = "santa", TITLE = "Christmas Countdown"; // KS lists it as "Christmas Countdown (Santa Tracker)"

    private final LongSupplier clock;
    private final Supplier<ZoneId> zone;
    // shortcut: kept in memory only, so a kiosk restart closes today's door again; persist it if anyone minds
    private final AtomicReference<String> openedDay = new AtomicReference<>("");
    // Previews open their own doors, so trying one never closes the real day's door.
    private final AtomicReference<String> previewOpenedDay = new AtomicReference<>("");
    // KS allows four publishes a second and throws past that; we stay under it ourselves.
    private final long[] recentPublishes = new long[4];
    private int nextPublish;
    private boolean retryScheduled;
    private volatile PluginHost host;
    private ScheduledExecutorService timer;
    private Map<String, Object> savedSettings = new LinkedHashMap<>();
    private String weatherEntity = "", haWeather = ""; // the chosen HA entity, and the look its condition gives

    /** The settings that shape the screen, and when they were set, swapped as one for the view's main thread. */
    static final class Shown {
        final String preview, previewTime, font;
        final String weatherPreview; // a Weather preview's look, or null to follow Home Assistant
        final boolean banner, takeoffCountdown, arrivalCountdown, seconds;
        final List<Banner.Row> rows;
        final long at;

        Shown(Map<String, Object> settings, long at) {
            Object p = settings.get("preview"), t = settings.get("previewTime");
            preview = p instanceof String ? (String) p : "Off";
            String time = t instanceof String ? ((String) t).trim() : "";
            previewTime = time.length() > 40 ? time.substring(0, 40) : time;
            banner = !Boolean.FALSE.equals(settings.get("banner"));
            takeoffCountdown = !Boolean.FALSE.equals(settings.get("countdownTakeoff"));
            arrivalCountdown = !Boolean.FALSE.equals(settings.get("countdownArrival"));
            seconds = Boolean.TRUE.equals(settings.get("countdownSeconds"));
            Object f = settings.get("font");
            font = Advent.FONTS.contains(f) ? (String) f : "Storybook";
            int w = Advent.WEATHER_PREVIEWS.indexOf(settings.get("weatherPreview"));
            weatherPreview = w > 0 ? Advent.WEATHER_LOOKS[w] : null;
            rows = settings.containsKey("bannerStates") ? Banner.rows(settings.get("bannerStates")) : Banner.defaults();
            this.at = at;
        }

        String key() { return preview + "|" + previewTime + "|" + font + "|" + banner + "|" + takeoffCountdown + arrivalCountdown + seconds + "|" + weatherPreview + "|" + rows; }
    }

    private volatile Shown shown;
    private boolean touchUnavailable;
    private String published; // what was published, and with what

    public SantaPlugin() { this(System::currentTimeMillis, ZoneId::systemDefault); }

    SantaPlugin(LongSupplier clock, Supplier<ZoneId> zone) {
        this.clock = clock;
        this.zone = zone;
    }

    private ZoneId zone() { return zone.get(); }

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        published = null;
        touchUnavailable = false;
        retryScheduled = false;
        weatherEntity = ""; // KS revoked the old session's subscriptions; configure subscribes again
        haWeather = "";
        timer = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "santa-tracker");
            thread.setDaemon(true);
            return thread;
        });
        // Switches renderer when advent starts or ends, including while a preview's clock runs.
        timer.scheduleWithFixedDelay(this::refreshQuietly, 30, 30, TimeUnit.SECONDS);
        configure(settings);
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        savedSettings = new LinkedHashMap<>(settings);
        followWeather(settings.get("weatherEntity"));
        Shown old = shown;
        // A running preview keeps its clock when only the banner rows change.
        Shown probe = new Shown(settings, 0);
        boolean samePreview = old != null && old.preview.equals(probe.preview) && old.previewTime.equals(probe.previewTime);
        Shown next = new Shown(settings, samePreview ? old.at : clock.getAsLong());
        if (old == null || !next.key().equals(old.key())) shown = next;
        refresh();
    }

    /** Follows the chosen weather entity's condition through KS, or stops when the choice is cleared. */
    private void followWeather(Object setting) {
        String entity = setting instanceof String ? ((String) setting).trim() : "";
        if (entity.equals(weatherEntity) || host == null) return;
        String old = weatherEntity;
        // Forget the old entity first, so its events are ignored even if unsubscribing fails.
        weatherEntity = "";
        haWeather = "";
        try {
            if (!old.isEmpty()) host.unsubscribe("ha.entity." + old);
        } catch (RuntimeException | NoSuchMethodError e) {
            // revoked or older KS: nothing more to stop
        }
        if (entity.isEmpty()) return;
        try {
            host.subscribe("ha.entity." + entity);
            weatherEntity = entity; // only once subscribed, so the next configure retries a failure
        } catch (RuntimeException | NoSuchMethodError e) {
            // Without host.read, or a bad ID: keep the usual sky.
            try {
                host.log("Santa Tracker can't follow " + entity + ": " + e);
            } catch (RuntimeException revoked) {
                // the session ended
            }
        }
    }

    private Long previewBase(Shown s) {
        return Advent.previewStart(s.preview, s.previewTime, s.at, zone(), s.rows);
    }

    /** The time the screensaver shows: real time, or a preview's moment moving forward from when it was set. */
    long shownTime() {
        Shown s = shown;
        long now = clock.getAsLong();
        Long base = previewBase(s);
        return base == null ? now : base + (now - s.at);
    }

    /** The current settings, for the native view's banner. */
    Shown shownSettings() { return shown; }

    synchronized void refresh() {
        if (host == null) return;
        Shown s = shown;
        Long base = previewBase(s);
        ZoneId z = zone();
        long t = shownTime();
        boolean tappable = !touchUnavailable && Advent.adventDay(t, z) > 0;
        // Dec 24 and 25 of this year, or of next year once they have passed.
        int year = Instant.ofEpochMilli(t).atZone(z).getYear();
        if (t >= ZonedDateTime.of(year, 12, 26, 0, 0, 0, 0, z).toInstant().toEpochMilli()) year++;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("previewBase", base == null ? null : (Object) (double) base);
        data.put("font", s.font);
        String weather = s.weatherPreview != null ? s.weatherPreview : haWeather;
        // The live map and Home screens have no sky, so a weather change there would only reload the map. The 30
        // second tick publishes the weather once the scenery is back, at the end of Home as santa.js phaseAt.
        int thisYear = Instant.ofEpochMilli(t).atZone(z).getYear(); // not year, which has moved on after Dec 25
        long t0 = Advent.takeoff(thisYear);
        long homeEnd = Math.max(t0 + Advent.FLIGHT + 12 * 3_600_000L, ZonedDateTime.of(thisYear, 12, 26, 0, 0, 0, 0, z).toInstant().toEpochMilli());
        if (s.weatherPreview == null && t >= t0 && t < homeEnd) weather = "";
        // No weather: falling snow in the north, a clear summer night in the south.
        else if (weather.isEmpty() && Advent.southern(z)) weather = "clear";
        data.put("weather", weather);
        data.put("countdownTakeoff", s.takeoffCountdown);
        data.put("countdownArrival", s.arrivalCountdown);
        data.put("countdownSeconds", s.seconds);
        // The page works out our house's time from its zone; a new zone republishes it, even with nothing else changed.
        data.put("zone", z.getId());
        data.put("previewAt", (double) s.at); // so the page's preview clock runs from the same moment as ours
        // The page shows advent only on KS without touch screensavers; then it also needs today's Every night rows.
        data.put("bannerPlan", Banner.plan(s.rows, s.banner, year, tappable ? null : Instant.ofEpochMilli(t).atZone(z).toLocalDate(), z));
        // The zone and rows are part of it: the tap view works out today's door and banner with them.
        String next = (tappable ? "native " + z.getId() + s.key() : "html") + data;
        // Each publish rebuilds what's on screen, and KS calls configure on every save.
        if (next.equals(published) || !mayPublish()) return;
        if (tappable) {
            try {
                AtomicReference<String> opened = base != null ? previewOpenedDay : openedDay;
                host.publishScreensaverView(KEY, TITLE, new AdventView.Factory(this::shownTime, this::shownSettings, z, opened, base != null, weather), true);
                published = next;
                return;
            } catch (UnsupportedOperationException | NoSuchMethodError e) {
                // Older KS: the SDK default throws, or KS's own interface lacks the method. The HTML page opens
                // today's door by itself.
                touchUnavailable = true;
                // The page shows advent now, so it needs tonight's Every night rows too.
                data.put("bannerPlan", Banner.plan(s.rows, s.banner, year, Instant.ofEpochMilli(t).atZone(z).toLocalDate(), z));
                next = "html" + data;
                if (next.equals(published)) return;
            }
        }
        host.publishScreensaverAsset(KEY, TITLE, "santa/index.html", data);
        published = next;
    }

    /** Records a publish, or, at four in the last second, retries the latest settings a moment later instead. */
    private boolean mayPublish() {
        long now = clock.getAsLong(), oldest = recentPublishes[nextPublish];
        long wait = oldest + 1100 - now; // a little margin over KS's one second
        // now < oldest: the clock was set back, so the old stamps say nothing about the last second.
        if (oldest != 0 && wait > 0 && now >= oldest) {
            if (!retryScheduled && timer != null) {
                retryScheduled = true;
                timer.schedule(() -> {
                    synchronized (SantaPlugin.this) {
                        retryScheduled = false;
                    }
                    refreshQuietly();
                }, wait, TimeUnit.MILLISECONDS);
            }
            return false;
        }
        recentPublishes[nextPublish] = now;
        nextPublish = (nextPublish + 1) % recentPublishes.length;
        return true;
    }

    private void refreshQuietly() {
        try {
            refresh();
        } catch (RuntimeException e) {
            PluginHost h = host;
            try {
                if (h != null) h.log("Santa Tracker refresh failed: " + e);
            } catch (RuntimeException revoked) {
                // the session ended while this tick ran
            }
        }
    }

    @Override
    public synchronized void execute(String command, Map<String, Object> arguments) {
        if (!"resetBanner".equals(command) || host == null) return;
        Map<String, Object> reset = new LinkedHashMap<>();
        reset.put("bannerStates", Banner.defaultSetting());
        Map<String, Object> next = new LinkedHashMap<>(savedSettings);
        next.putAll(reset);
        try {
            host.updateSettings(reset); // saves only this setting, and does not call configure
        } catch (UnsupportedOperationException | NoSuchMethodError e) {
            host.saveSettings(next); // older KS: save them all
        }
        configure(next);
    }

    @Override
    public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null || payload == null || weatherEntity.isEmpty() || !("ks.ha.entity." + weatherEntity).equals(event)) return;
        Object status = payload.get("status"), state = payload.get("state");
        if ("connecting".equals(status)) return; // keep the sky while KS reconnects; disconnected (or signed out) clears it
        String look = "available".equals(status) && state instanceof String ? Advent.weatherLook((String) state) : "";
        if (look.equals(haWeather)) return;
        haWeather = look;
        refreshQuietly(); // a new look republishes; a callback that throws would get the plugin disabled
    }

    @Override
    public void stop() {
        ScheduledExecutorService t;
        synchronized (this) {
            t = timer;
            timer = null;
            host = null; // a tick that is already running sees this and publishes nothing
            published = null;
        }
        if (t == null) return;
        t.shutdownNow();
        try {
            // Outside the lock, so a tick waiting for it can finish.
            t.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
