// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import android.view.View;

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

    /** What the kiosk's alarm is doing, from alarm.state, for the advent view's panel. */
    static final class AlarmShown {
        final String phase, label;
        final ZonedDateTime at, snoozedUntil; // in the kiosk's zone, or null

        private AlarmShown(String phase, String label, ZonedDateTime at, ZonedDateTime snoozedUntil) {
            this.phase = phase;
            this.label = label;
            this.at = at;
            this.snoozedUntil = snoozedUntil;
        }

        /** The getAlarmState fields, or null when the phase is not one KS documents. */
        static AlarmShown of(Map<?, ?> state, ZoneId zone) {
            Object phase = state.get("phase"), label = state.get("label");
            if (!"idle".equals(phase) && !"sunrise".equals(phase) && !"ringing".equals(phase) && !"snoozed".equals(phase)) return null;
            return new AlarmShown((String) phase, label instanceof String ? ((String) label).trim() : "",
                time(state.get("at"), zone), time(state.get("snoozedUntil"), zone));
        }

        /** An ISO 8601 UTC time in the kiosk's zone, or null for null or a value that doesn't parse. */
        static ZonedDateTime time(Object iso, ZoneId zone) {
            if (!(iso instanceof String)) return null;
            try {
                return OffsetDateTime.parse((String) iso).atZoneSameInstant(zone);
            } catch (DateTimeException e) {
                return null;
            }
        }

        /** "7:00 AM", or "19:00" with the device's 24-hour setting. */
        static String clock(ZonedDateTime t, boolean h24) {
            return t.format(DateTimeFormatter.ofPattern(h24 ? "H:mm" : "h:mm a", Locale.getDefault()));
        }

        boolean ringing() { return phase.equals("ringing"); }

        /** The panel's line, or null when nothing is going. */
        String title(boolean h24) {
            switch (phase) {
                case "ringing": return label.isEmpty() ? "Alarm" : label;
                case "sunrise": return at == null ? "Sunrise" : "Sunrise · alarm at " + clock(at, h24);
                case "snoozed": return snoozedUntil == null ? "Snoozed" : "Snoozed until " + clock(snoozedUntil, h24);
                default: return null;
            }
        }

        /** [label, command] for each button. Stop on a sunrise skips its ring: stopAlarm, never endAlarmSunrise. */
        String[][] buttons() {
            if (ringing()) return new String[][] {{"Snooze", "snoozeAlarm"}, {"Stop", "stopAlarm"}};
            return phase.equals("idle") ? new String[0][] : new String[][] {{"Stop", "stopAlarm"}};
        }
    }

    static final String ALARM_EVENT = "alarm.state";

    /** Runs a task later, off the caller's thread. The tests run it by hand. */
    interface Later { void run(Runnable task, long millis); }

    Later later = (task, millis) -> {
        ScheduledExecutorService t = timer;
        try {
            if (t != null) t.schedule(task, millis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException stopped) {
            // stop() shut the timer down
        }
    };

    private volatile Shown shown;
    private boolean touchUnavailable;
    private String published; // what was published, and with what
    private String publishedShape; // the same without the weather, to hold a weather republish while an alarm rings
    private boolean alarmsSetting; // the Show alarms on the calendar switch
    private boolean alarmsUnavailable; // KS has no alarm.state or no 5-argument publish
    private boolean alarmSubscribed;
    private boolean alarmReading; // one getAlarmState chain at a time
    private boolean publishedAlarms; // the view on screen was published with the alarm flag
    private volatile AlarmShown alarm; // null until KS answers, and whenever the panel can't show
    private volatile int alarmRevision; // bumped by events and resets, so an older read never wins
    final Set<View> views = new CopyOnWriteArraySet<>(); // live advent views, redrawn when the alarm changes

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
        resetAlarms();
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
        alarmsSetting = Boolean.TRUE.equals(settings.get("alarms"));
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
        // Subscribe before publishing with alarms, so the view knows what rings once KS sends it there.
        if (tappable && alarmsSetting && !alarmsUnavailable) subscribeAlarms();
        else stopAlarms();
        readIfUnknown(); // even when nothing is republished below
        boolean alarms = tappable && alarmSubscribed;
        String prefix = tappable ? "native " + z.getId() + s.key() + (alarms ? " alarms" : "") : "html";
        String next = prefix + data;
        Map<String, Object> shape = new LinkedHashMap<>(data);
        shape.remove("weather");
        // A republish replaces the view, mid-tap on Snooze; a new sky can wait for the ring to end.
        AlarmShown a = alarm;
        if (alarms && a != null && a.ringing() && (prefix + shape).equals(publishedShape)) return;
        // Each publish rebuilds what's on screen, and KS calls configure on every save.
        if (next.equals(published) || !mayPublish()) return;
        if (tappable) {
            AtomicReference<String> opened = base != null ? previewOpenedDay : openedDay;
            if (alarms) {
                try {
                    host.publishScreensaverView(KEY, TITLE, factory(z, opened, base != null, weather, true), true, true);
                    published = next;
                    publishedShape = prefix + shape;
                    publishedAlarms = true;
                    readIfUnknown();
                    return;
                } catch (UnsupportedOperationException | LinkageError olderHost) {
                    // KS before 2026.12.10: its own alarm screen shows them, so publish with touch alone.
                    alarmsUnavailable = true;
                    stopAlarms();
                    prefix = "native " + z.getId() + s.key();
                    next = prefix + data;
                    if (next.equals(published)) return;
                }
            }
            try {
                host.publishScreensaverView(KEY, TITLE, factory(z, opened, base != null, weather, false), true);
                publishedAlarms = false;
                published = next;
                publishedShape = prefix + shape;
                return;
            } catch (UnsupportedOperationException | LinkageError e) {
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
        publishedShape = null;
        publishedAlarms = false;
    }

    private AdventView.Factory factory(ZoneId z, AtomicReference<String> opened, boolean preview, String weather, boolean alarms) {
        // The panel draws only in a view published with the alarm flag.
        return new AdventView.Factory(this::shownTime, this::shownSettings, z, opened, preview, weather,
            alarms ? () -> alarm : () -> null, this::alarmCommand, views);
    }

    /**
     * Subscribes to alarm.state. Only an IllegalArgumentException means KS is too old; a busy KS throws
     * IllegalStateException, and the next refresh, at most 30 seconds on, tries again.
     */
    private void subscribeAlarms() {
        if (alarmSubscribed) return;
        try {
            host.subscribe(ALARM_EVENT);
            alarmSubscribed = true;
            alarmRevision++;
        } catch (IllegalArgumentException olderHost) {
            alarmsUnavailable = true;
        } catch (IllegalStateException busy) {
            // retried on the next refresh
        }
    }

    /** The switch is off or the view can't take taps: unsubscribe, and the panel shows nothing. */
    private void stopAlarms() {
        if (!alarmSubscribed && alarm == null) return;
        if (alarmSubscribed) {
            alarmSubscribed = false;
            try {
                host.unsubscribe(ALARM_EVENT);
            } catch (RuntimeException | LinkageError e) {
                // revoked: KS drops the session's subscriptions itself
            }
        }
        alarm = null;
        alarmReading = false;
        alarmRevision++;
    }

    /** For start() and stop(): KS dropped the old session's subscriptions, so forget them without unsubscribing. */
    private void resetAlarms() {
        alarmsUnavailable = false;
        alarmSubscribed = false;
        alarmReading = false;
        publishedAlarms = false;
        alarm = null;
        alarmRevision++;
        publishedShape = null;
    }

    /** Starts the one read chain while a flagged view is up and its state unknown; the view draws nothing until KS answers. */
    private void readIfUnknown() {
        if (!alarmSubscribed || !publishedAlarms || alarm != null || alarmReading) return;
        alarmReading = true;
        readAlarm(host, alarmRevision, 1);
    }

    /** Reads getAlarmState once subscribed, again after 1, 2, 4 … 30 seconds while KS fails or is busy. */
    private synchronized void readAlarm(final PluginHost h, final int seen, final int delaySeconds) {
        if (h != host || !alarmSubscribed || seen != alarmRevision) return;
        try {
            h.executeCommand("getAlarmState", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                synchronized (SantaPlugin.this) {
                    if (h != host || !alarmSubscribed || seen != alarmRevision) return; // stopped, or an event was newer
                    AlarmShown read = ok && data instanceof Map ? AlarmShown.of((Map<?, ?>) data, zone()) : null;
                    if (read != null) showAlarm(read);
                    else retryAlarm(h, seen, delaySeconds);
                }
            });
        } catch (IllegalStateException busy) {
            retryAlarm(h, seen, delaySeconds);
        }
    }

    private void retryAlarm(PluginHost h, int seen, int delaySeconds) {
        later.run(() -> readAlarm(h, seen, Math.min(30, delaySeconds * 2)), delaySeconds * 1000L);
    }

    private void showAlarm(AlarmShown next) {
        AlarmShown old = alarm;
        alarm = next;
        alarmReading = false; // a pending read now finds its revision old, or is this one
        for (View v : views) v.postInvalidate();
        if (old != null && old.ringing() && !next.ringing()) refreshQuietly(); // a republish held back for the ring
    }

    /** A panel button. It runs on the main thread, where a throw would end KS, so nothing gets out. */
    void alarmCommand(String name) {
        PluginHost h = host;
        if (h == null) return;
        try {
            h.executeCommand(name, Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                if (!ok) log(h, "Santa Tracker " + name + " failed: " + error);
            });
        } catch (RuntimeException | LinkageError e) {
            log(h, "Santa Tracker " + name + " failed: " + e);
        }
    }

    private static void log(PluginHost h, String message) {
        try {
            h.log(message);
        } catch (RuntimeException | LinkageError revoked) {
            // the session ended
        }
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
        if (host == null || payload == null) return;
        if (("ks." + ALARM_EVENT).equals(event)) {
            AlarmShown next = alarmSubscribed ? AlarmShown.of(payload, zone()) : null;
            if (next == null) return;
            alarmRevision++; // an event wins over a read still on its way
            showAlarm(next);
            return;
        }
        if (weatherEntity.isEmpty() || !("ks.ha.entity." + weatherEntity).equals(event)) return;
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
            resetAlarms();
            views.clear(); // KS destroys them with the session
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
