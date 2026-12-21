// SPDX-License-Identifier: Apache-2.0
package santa.ks;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import me.jxl.kiosk.plugins.KsTheme;
import me.jxl.kiosk.plugins.OverlayFactory;

/**
 * The advent calendar as a native screensaver, so today's door can be tapped open. It draws the same 1280 × 800
 * layout as santa.css, scaled to fit. Earlier doors are already open; today's jiggles until a tap swings it open.
 */
final class AdventView extends View {
    static final class Factory implements OverlayFactory {
        private final LongSupplier clock;
        private final Supplier<SantaPlugin.Shown> settings;
        private final ZoneId zone;
        private final AtomicReference<String> openedDay;
        private final boolean preview;
        private final String weather;
        private final Supplier<SantaPlugin.AlarmShown> alarm;
        private final Consumer<String> command;
        private final Set<View> views;

        Factory(LongSupplier clock, Supplier<SantaPlugin.Shown> settings, ZoneId zone, AtomicReference<String> openedDay, boolean preview,
                String weather, Supplier<SantaPlugin.AlarmShown> alarm, Consumer<String> command, Set<View> views) {
            this.clock = clock;
            this.settings = settings;
            this.zone = zone;
            this.openedDay = openedDay;
            this.preview = preview;
            this.weather = weather;
            this.alarm = alarm;
            this.command = command;
            this.views = views;
        }

        /** Where this view keeps today's opened door: the real one, or the preview's own. */
        AtomicReference<String> openedDay() { return openedDay; }

        /** The alarm this factory's views draw: always null unless it was published with the alarm flag. */
        SantaPlugin.AlarmShown alarm() { return alarm.get(); }

        /** What a panel button does. */
        Consumer<String> command() { return command; }

        @Override
        public View create(Context context, KsTheme theme) {
            AdventView view = new AdventView(context, theme, clock, settings, zone, openedDay, preview, weather, alarm, command);
            views.add(view);
            return view;
        }

        @Override
        public void onDestroy(View view) {
            views.remove(view);
            ((AdventView) view).stop();
        }
    }

    private static final float DOOR_W = Advent.DOOR_W, DOOR_H = Advent.DOOR_H, GAP = Advent.GAP, RADIUS = 14;
    private static final int INK = 0xFFF4F1EA, INK_DIM = 0xFFAAB3D6, GOLD = 0xFFFFCC4D, DOOR_TEXT = 0xFFF7E7C6;
    private static final int[][] DOOR_COLORS = {{0xFFA3262F, 0xFF7D1820}, {0xFF22704E, 0xFF164D36}, {0xFF2A3F82, 0xFF1C2B5C}};
    private static final long JIGGLE_EVERY = 4000, JIGGLE_FOR = 1200, FLIP_FOR = 700, BURST_FOR = 900;
    private static final int[] BULBS = {0xFFFFD166, 0xFFFF5C6C, 0xFF4CD98C, 0xFF7CC4FF, 0xFFFFF4D2};
    private static final int RIBBON = 0x9EFFD678;

    private final LongSupplier clock;
    private final Supplier<SantaPlugin.Shown> settings;
    private final ZoneId zone;
    private final AtomicReference<String> openedDay;
    private final boolean preview;
    private final String weather; // Advent.weatherLook's sky; a change republishes, so a new view
    private final Supplier<SantaPlugin.AlarmShown> alarm;
    private final Consumer<String> command;
    private Advent.AlarmPanel panel; // as last drawn, for taps
    // The panel is built once per alarm state, 24-hour setting and layout, not every frame.
    private SantaPlugin.AlarmShown panelAlarm;
    private boolean panelH24;
    private Advent.Layout panelLayout;
    private boolean h24; // the device's 24-hour setting, read on attach and each 30 s tick
    private boolean onPanel; // the finger went down on the panel, so this touch is the panel's
    private String pressed; // the command of the button it went down on, or null
    private final Paint background = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader[] doorShaders = new Shader[3];
    private final RectF rect = new RectF();
    private final Typeface bold, regular, display;
    private final Paint aurora = new Paint(Paint.ANTI_ALIAS_FLAG), aurora2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path pines = new Path(), wire = new Path();
    private float[] stars = new float[0], drops = new float[0];
    private final Paint cloud = new Paint(Paint.ANTI_ALIAS_FLAG), haze = new Paint();
    private float[][] bulbs = new float[0][];
    private Advent.Layout layout = Advent.Layout.of(1280, 800);
    private float scale = 1, offsetX, offsetY;
    private long flipStart = -1;
    private String description = "";

    // The next frame when nothing is animating. One runnable, replaced each draw, so extra draws can't start a second chain.
    private final Runnable nextFrame = this::invalidate;
    private boolean bow;
    private final String[] doorEmoji = new String[24];
    private Shader highlight;
    private float highlightLeft = -1, highlightWidth;

    private final Runnable minute = new Runnable() {
        @Override
        public void run() {
            h24 = DateFormat.is24HourFormat(getContext());
            invalidate(); // the day can change while it shows
            postDelayed(this, 30_000);
        }
    };

    AdventView(Context context, KsTheme theme, LongSupplier clock, Supplier<SantaPlugin.Shown> settings, ZoneId zone,
               AtomicReference<String> openedDay, boolean preview, String weather, Supplier<SantaPlugin.AlarmShown> alarm,
               Consumer<String> command) {
        super(context);
        this.alarm = alarm;
        this.command = command;
        setClickable(true); // so TalkBack offers to activate it, which opens today's door
        this.clock = clock;
        this.settings = settings;
        this.zone = zone;
        this.openedDay = openedDay;
        this.preview = preview;
        this.weather = weather == null ? "" : weather;
        Typeface b = theme.typeface(700), r = theme.typeface(400);
        bold = b != null ? b : Typeface.DEFAULT_BOLD;
        regular = r != null ? r : Typeface.DEFAULT;
        int font = Math.max(0, Advent.FONTS.indexOf(settings.get().font)); // a font change republishes, so a new view
        // Glyph checks once, not per frame: the doors redraw during every jiggle and twinkle. Android 8 has no 🦢 or
        // 🧸 (Emoji 11), and missing glyphs draw as empty boxes.
        text.setTypeface(regular);
        text.setTextSize(22);
        bow = text.hasGlyph("🎀");
        for (int i = 0; i < 24; i++) doorEmoji[i] = text.hasGlyph(Advent.DAYS[i][0]) ? Advent.DAYS[i][0] : "🎁";
        display = Advent.FONT_FAMILIES[font] == null ? bold : Typeface.create(Advent.FONT_FAMILIES[font], Typeface.BOLD);
        line.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 3; i++) {
            // 160° in CSS: from the top left toward the bottom right
            doorShaders[i] = new LinearGradient(0, 0, DOOR_W * 0.35f, DOOR_H, DOOR_COLORS[i][0], DOOR_COLORS[i][1], Shader.TileMode.CLAMP);
        }
    }

    void stop() {
        removeCallbacks(minute);
        removeCallbacks(nextFrame);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        h24 = DateFormat.is24HourFormat(getContext());
        post(minute);
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0 || h <= 0) return; // a zero radius gradient throws, and a zero scale breaks hit-testing
        layout = Advent.Layout.of(w, h);
        scale = layout.scale(w, h);
        offsetX = (w - layout.width * scale) / 2;
        offsetY = (h - layout.height * scale) / 2;
        background.setShader(new RadialGradient(w / 2f, h * 1.2f, Math.max(w, h) * 1.1f,
            sky(), new float[] {0, 0.7f}, Shader.TileMode.CLAMP));
        buildScenery();
    }

    /** Stars, aurora, pines and the lights' wire, in stage units, as santa.js sceneryHtml and garlandHtml. */
    private void buildScenery() {
        float w = layout.width, h = layout.height;
        double[] r = Advent.randoms(7, 70 * 4);
        stars = new float[r.length];
        for (int i = 0; i < r.length; i += 4) {
            stars[i] = (float) (r[i] * w);
            stars[i + 1] = (float) (r[i + 1] * h * 0.6);
            stars[i + 2] = (float) (0.6 + r[i + 2] * 1.2);
            stars[i + 3] = (float) (0.35 + r[i + 3] * 0.5);
        }
        pines.rewind();
        r = Advent.randoms(11, (int) (w / 34) * 2 + 4);
        float base = h - 8;
        for (int x = 0, k = 0; x < w + 34; x += 34, k += 2) {
            float cx = (float) (x + (r[k] - 0.5) * 14), th = (float) (26 + r[k + 1] * 30), half = th * 0.36f;
            pines.moveTo(cx - half, base);
            pines.lineTo(cx, base - th);
            pines.lineTo(cx + half, base);
            pines.close();
        }
        // Rain streaks or snowflakes, held still: the page's fall is compositor-only CSS, here it would redraw every door.
        boolean rain = weather.equals("rain") || weather.equals("storm");
        // "" is the north's default snowy night, as the page's falling snow.
        drops = rain || weather.equals("snow") || weather.isEmpty() ? new float[120 * 4] : new float[0];
        r = Advent.randoms(13, drops.length);
        for (int i = 0; i < drops.length; i += 4) {
            drops[i] = (float) (r[i] * w);
            drops[i + 1] = (float) (r[i + 1] * h);
            drops[i + 2] = (float) (rain ? 10 + r[i + 2] * 10 : 1 + r[i + 2] * 1.8);
            drops[i + 3] = (float) (0.25 + r[i + 3] * 0.45);
        }
        cloud.setShader(new RadialGradient(0, 0, 1, 0x40AAB3D6, 0x00AAB3D6, Shader.TileMode.CLAMP));
        haze.setShader(new LinearGradient(0, h - 320, 0, h, 0x00AAB3D6, 0x59AAB3D6, Shader.TileMode.CLAMP));
        // The aurora: two soft ellipses, drawn as circles squashed by the canvas.
        aurora.setShader(new RadialGradient(0, 0, w * 0.45f, new int[] {0x214CD98C, 0x004CD98C}, new float[] {0, 0.7f}, Shader.TileMode.CLAMP));
        aurora2.setShader(new RadialGradient(0, 0, w * 0.40f, new int[] {0x1C7CA0FF, 0x007CA0FF}, new float[] {0, 0.7f}, Shader.TileMode.CLAMP));
        int swags = layout.columns == 4 ? 3 : 4;
        float span = w / swags;
        wire.rewind();
        wire.moveTo(0, 6);
        bulbs = new float[swags * 4][];
        for (int k = 0; k < swags; k++) wire.quadTo(k * span + span / 2, 32, (k + 1) * span, 6);
        for (int i = 0; i < bulbs.length; i++) {
            float u = (i % 4 + 0.5f) / 4;
            bulbs[i] = new float[] {(i / 4) * span + u * span, 6 + 52 * u * (1 - u)};
        }
    }

    /** The sky gradient's inner and outer colours for the weather, as santa.css .wx. */
    private int[] sky() {
        switch (weather) {
            case "cloudy": case "rain": case "storm": return new int[] {0xFF2A3346, 0xFF121722};
            case "snow": return new int[] {0xFF34405A, 0xFF161D2E};
            case "fog": return new int[] {0xFF2A3550, 0xFF111A33};
            case "sunny": return new int[] {0xFF26588F, 0xFF0F2C5C}; // a deep day blue, so the light text still reads
            default: return new int[] {0xFF1B2A5A, 0xFF0B1330};
        }
    }

    private void drawScenery(Canvas canvas) {
        float w = layout.width, h = layout.height;
        boolean clear = weather.isEmpty() || weather.equals("clear"), starry = clear || weather.equals("partly") || weather.equals("fog");
        fill.setShader(null);
        for (int i = 0; starry && i < stars.length; i += 4) {
            float a = weather.equals("fog") ? 0.3f : 1; // stars faint through the fog
            fill.setColor(Color.argb((int) (255 * stars[i + 3] * a), 255, 255, 255));
            canvas.drawCircle(stars[i], stars[i + 1], stars[i + 2], fill);
        }
        if (clear) {
            drawGlow(canvas, aurora, w * 0.28f, 40 + 300 * 0.45f, w * 0.45f, 300 * 0.40f);
            drawGlow(canvas, aurora2, w * 0.70f, 40 + 300 * 0.35f, w * 0.40f, 300 * 0.35f);
        }
        int clouds = weather.equals("partly") ? 3 : weather.matches("cloudy|rain|snow|storm") ? Advent.CLOUDS.length : 0; // as santa.js cloudsHtml
        for (int i = 0; i < clouds; i++) {
            float[] c = Advent.CLOUDS[i];
            canvas.save();
            canvas.translate(c[0] * w, c[1] * h);
            canvas.scale(c[2] * w, c[3] * h);
            canvas.drawCircle(0, 0, 1, cloud);
            canvas.restore();
        }
        fill.setColor(0xFF0D1636);
        canvas.drawPath(pines, fill);
        fill.setColor(0x29DCE6FF);
        canvas.drawRect(0, h - 10, w, h, fill);
        if (weather.equals("fog")) canvas.drawRect(0, h - 320, w, h, haze);
        boolean rain = weather.equals("rain") || weather.equals("storm");
        line.setStrokeWidth(1.5f);
        for (int i = 0; i < drops.length; i += 4) {
            float x = drops[i], y = drops[i + 1], size = drops[i + 2];
            int a = (int) (255 * drops[i + 3]);
            if (rain) {
                line.setColor(Color.argb(a, 180, 200, 255));
                canvas.drawLine(x, y, x - size * 0.2f, y + size, line);
            } else {
                fill.setColor(Color.argb(a, 255, 255, 255));
                canvas.drawCircle(x, y, size, fill);
            }
        }
    }

    private static void drawGlow(Canvas canvas, Paint paint, float cx, float cy, float rx, float ry) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(1, ry / rx);
        canvas.drawCircle(0, 0, rx, paint);
        canvas.restore();
    }

    private void drawGarland(Canvas canvas, long uptime, boolean still) {
        line.setStrokeWidth(1.5f);
        line.setColor(0x4DFFE8B9);
        canvas.drawPath(wire, line);
        fill.setShader(null);
        for (int i = 0; i < bulbs.length; i++) {
            float level = still ? 1 : Advent.twinkle((uptime + (i % 2) * Advent.TWINKLE / 2) % Advent.TWINKLE);
            int c = BULBS[i % BULBS.length] & 0xFFFFFF;
            float x = bulbs[i][0], y = bulbs[i][1];
            fill.setColor(c | (int) (0x30 * level) << 24); // the glow, in place of the page's box-shadow
            canvas.drawCircle(x, y + 6.5f, 14, fill);
            fill.setColor(c | (int) (0x60 * level) << 24);
            canvas.drawCircle(x, y + 6.5f, 8, fill);
            fill.setColor(c | (int) (255 * level) << 24);
            rect.set(x - 4.5f, y, x + 4.5f, y + 13);
            canvas.drawOval(rect, fill);
        }
    }

    /** Eight gold sparks flying out of today's door once it has swung open, as santa.css .burst. */
    private void drawBurst(Canvas canvas, float p) {
        float e = 1 - (1 - p) * (1 - p), dist = 84 * e, radius = 4 * (0.4f + 0.6f * e);
        int alpha = (int) (255 * (1 - p));
        fill.setShader(null);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4 * k;
            float x = (float) (Math.sin(a) * dist), y = (float) (-Math.cos(a) * dist);
            fill.setColor(Color.argb(alpha / 3, 255, 204, 77));
            canvas.drawCircle(x, y, radius * 2.5f, fill);
            fill.setColor(Color.argb(alpha, 255, 224, 138));
            canvas.drawCircle(x, y, radius, fill);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = clock.getAsLong();
        int day = Advent.adventDay(now, zone);
        boolean open = Advent.dayKey(now, zone).equals(openedDay.get());
        // The plugin swaps to the HTML page within 30 seconds once advent ends; until then show all 23 doors open.
        if (day == 0) {
            day = 23;
            open = true;
        }
        long uptime = SystemClock.uptimeMillis();
        boolean animating = false;
        SantaPlugin.Shown s = settings.get();
        Banner.Row banner = Banner.active(s.rows, s.banner, Instant.ofEpochMilli(now).atZone(zone));
        boolean sleeping = banner != null && banner.style.equals("Sleep");

        long wait = Long.MAX_VALUE; // when the next frame is due, if nothing is animating
        canvas.drawPaint(background);
        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);
        canvas.clipRect(0, 0, layout.width, layout.height); // as #stage's overflow: hidden, so pines stop at the stage
        drawScenery(canvas);
        for (int i = 0; i < 24; i++) {
            int n = Advent.ORDER[i];
            canvas.save();
            canvas.translate(layout.doorX(i), layout.doorY(i));
            if (n < day) {
                drawOpen(canvas, n, false);
            } else if (n > day) {
                drawClosed(canvas, n, i + 1, false);
            } else if (!sleeping && flipStart >= 0 && uptime - flipStart < FLIP_FOR) {
                // A door swinging on its hinge, flattened to a horizontal squeeze: closed, then open.
                float p = (uptime - flipStart) / (float) FLIP_FOR;
                canvas.scale(Math.abs(1 - 2 * p), 1, DOOR_W / 2, DOOR_H / 2);
                if (p < 0.5f) drawClosed(canvas, n, i + 1, true); else drawOpen(canvas, n, true);
                animating = true;
            } else if (open) {
                drawOpen(canvas, n, true);
            } else if (sleeping) {
                drawClosed(canvas, n, i + 1, true); // held still at night
            } else {
                long phase = uptime % JIGGLE_EVERY;
                if (phase < JIGGLE_FOR) {
                    float envelope = (float) Math.sin(Math.PI * phase / JIGGLE_FOR);
                    canvas.rotate(6 * envelope * (float) Math.sin(2 * Math.PI * phase / 300.0), DOOR_W / 2, DOOR_H / 2);
                    animating = true;
                } else {
                    wait = Math.min(wait, JIGGLE_EVERY - phase);
                }
                drawClosed(canvas, n, i + 1, true);
            }
            canvas.restore();
        }
        long sinceFlip = flipStart < 0 ? -1 : uptime - flipStart;
        // A tap at night opens the door without the show.
        if (!sleeping && sinceFlip >= FLIP_FOR && sinceFlip < FLIP_FOR + BURST_FOR) {
            int i = indexOf(day);
            canvas.save();
            canvas.translate(layout.doorX(i) + DOOR_W / 2, layout.doorY(i) + DOOR_H / 2);
            drawBurst(canvas, (sinceFlip - FLIP_FOR) / (float) BURST_FOR);
            canvas.restore();
            animating = true;
        }

        String lead = "Day " + day;
        String rest = open ? " · " + Advent.DAYS[day - 1][1] : " · Tap door " + day + " to open it";
        drawPair(canvas, lead, GOLD, display, rest, INK, regular, layout.captionY, 30);
        int sleeps = 24 - day;
        String meta = sleeps + (sleeps == 1 ? " sleep" : " sleeps") + " until Christmas Eve";
        long left = Advent.takeoff(Instant.ofEpochMilli(now).atZone(zone).getYear()) - now;
        // At UTC−11 takeoff comes late on Dec 23; the page takes over within 30 seconds, so just drop the countdown.
        if (s.takeoffCountdown && left > 0) {
            // As the page: "17 sleeps until Christmas Eve · Takeoff in 16 d 14 h 5 m", the time in gold, in
            // fixed-width digits so the line doesn't shift as they tick.
            text.setFontFeatureSettings("tnum");
            drawPair(canvas, meta + " · Takeoff in ", INK_DIM, regular, Advent.countdown(left, s.seconds && !sleeping), GOLD, bold, layout.metaY, 22);
            text.setFontFeatureSettings(null);
            long period = s.seconds ? 1000 : 60_000;
            if (!sleeping) wait = Math.min(wait, period - Math.floorMod(now, period));
        } else {
            drawText(canvas, meta, layout.metaY, 22, INK_DIM, regular);
        }
        drawText(canvas, "Double tap anywhere to close", layout.hintY, 15, 0x99AAB3D6, regular);
        drawGarland(canvas, uptime, sleeping);
        if (!sleeping) {
            long phase = uptime % (Advent.TWINKLE / 2), fadeAt = Advent.TWINKLE / 2 - Advent.TWINKLE_FADE;
            // The fade runs at 30 frames a second: smooth enough for a slow dim, half the redraws of every display frame.
            wait = Math.min(wait, phase >= fadeAt ? 33 : fadeAt - phase);
        }
        if (banner != null) {
            // Sleep turns everything down so the screen doesn't keep anyone awake.
            if (sleeping) canvas.drawColor(0x99000000);
            // Red alert's slow pulse needs no more than 20 frames a second.
            if (drawBanner(canvas, banner, uptime)) wait = Math.min(wait, 50);
        }
        if (preview) drawText(canvas, "Preview", layout.height - 52, 15, GOLD, bold);
        SantaPlugin.AlarmShown a = alarm.get();
        if (a == null || a.phase.equals("idle")) {
            panel = null;
            panelAlarm = null;
        } else if (a != panelAlarm || h24 != panelH24 || layout != panelLayout) {
            panel = Advent.AlarmPanel.of(layout, a, h24);
            panelAlarm = a;
            panelH24 = h24;
            panelLayout = layout;
        }
        if (panel != null) drawAlarm(canvas, panel);
        canvas.restore();

        String next = panel != null ? panel.title + ". " + lead + rest : lead + rest;
        if (!next.equals(description)) {
            description = next;
            setContentDescription(next);
        }
        removeCallbacks(nextFrame);
        if (animating) postInvalidateOnAnimation();
        else if (wait != Long.MAX_VALUE) postDelayed(nextFrame, wait);
    }

    /** The alarm over the caption: opaque, after the Sleep scrim, so it reads at night. */
    private void drawAlarm(Canvas canvas, Advent.AlarmPanel p) {
        rect.set(p.left, p.top, p.right, p.bottom);
        fill.setShader(null);
        fill.setColor(0xFF7D1820);
        canvas.drawRoundRect(rect, 24, 24, fill);
        line.setStrokeWidth(3);
        line.setColor(GOLD);
        canvas.drawRoundRect(rect, 24, 24, line);
        text.setTextAlign(p.centered ? Paint.Align.CENTER : Paint.Align.LEFT);
        text.setTypeface(display);
        float size = 40;
        text.setTextSize(size);
        float room = p.centered ? (p.titleRight - p.left - 24) : p.titleRight - p.titleX, width = text.measureText(p.title);
        if (width > room) text.setTextSize(size * room / width); // a long label shrinks rather than running under a button
        text.setColor(INK);
        Paint.FontMetrics m = text.getFontMetrics();
        canvas.drawText(p.title, p.titleX, p.titleY - (m.ascent + m.descent) / 2, text);
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < p.boxes.length; i++) {
            float[] b = p.boxes[i];
            rect.set(b[0], b[1], b[2], b[3]);
            fill.setColor(p.buttons[i][1].equals(pressed) ? 0xFFFFE08A : GOLD);
            canvas.drawRoundRect(rect, 18, 18, fill);
            drawText(canvas, p.buttons[i][0], (b[1] + b[3]) / 2, 34, 0xFF3A0A10, bold, (b[0] + b[2]) / 2);
        }
    }

    /**
     * The bedtime banner, centered at the top, with its emoji in a gold badge, as santa.css .banner. Long text shrinks
     * to fit rather than wrapping. Returns true while Red alert's pulse needs more frames.
     */
    private boolean drawBanner(Canvas canvas, Banner.Row b, long uptime) {
        boolean two = !b.line2.isEmpty(), badge = !b.emoji.isEmpty(), pulsing = b.style.equals("Red alert");
        Typeface face = b.style.equals("Sleep") ? regular : bold;
        text.setTextAlign(Paint.Align.LEFT);
        text.setTypeface(face);
        text.setTextSize(24);
        float words = text.measureText(b.text);
        if (two) {
            text.setTypeface(regular);
            text.setTextSize(17);
            words = Math.max(words, text.measureText(b.line2));
        }
        text.setTextSize(34);
        float badgeW = badge ? Math.max(52, text.measureText(b.emoji) + 16) : 0;
        // The badge reaches 16 into the left padding, as the page's negative margin.
        float inner = (badge ? badgeW - 16 + 14 : 0) + words;
        float k = Math.min(1, (layout.width - 80 - 60) / inner);
        float width = inner * k + 60, height = Math.max(badge ? 52 : 0, two ? 51 : 30) * k + 28;
        float left = (layout.width - width) / 2, top = layout.bannerY, cy = top + height / 2;
        rect.set(left, top, left + width, top + height);
        int background = 0xB8080C20, edge = 0x59FFCC4D, ink = INK;
        switch (b.style) {
            case "Highlight": edge = GOLD; break;
            case "Red alert": background = 0xD9780A14; edge = 0xFFFF4D5E; break;
            case "Sleep": background = 0x80080C20; ink = INK_DIM; break;
            case "Morning": background = 0xD91F6B4A; edge = 0xFF6FD6A0; break;
            default: break;
        }
        if (pulsing) {
            // A slow 2 second glow behind the banner.
            float glow = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * (uptime % 2000) / 2000.0));
            fill.setShader(null);
            fill.setColor(Color.argb((int) (140 * glow), 255, 77, 94));
            canvas.drawRoundRect(rect.left - 12 * glow, rect.top - 12 * glow, rect.right + 12 * glow, rect.bottom + 12 * glow,
                height / 2 + 12, height / 2 + 12, fill);
        }
        fill.setColor(0xFF000000);
        // Highlight glows warm gold on the left, fading to the night sky.
        if (b.style.equals("Highlight") && (left != highlightLeft || width != highlightWidth)) {
            highlight = new LinearGradient(left, 0, left + width, 0, 0xD96E3E0C, 0xC7080C20, Shader.TileMode.CLAMP);
            highlightLeft = left;
            highlightWidth = width;
        }
        fill.setShader(b.style.equals("Highlight") ? highlight : null);
        if (fill.getShader() == null) fill.setColor(background);
        canvas.drawRoundRect(rect, height / 2, height / 2, fill);
        fill.setShader(null);
        line.setStrokeWidth(2);
        line.setColor(edge);
        canvas.drawRoundRect(rect, height / 2, height / 2, line);
        float x = left + 30;
        if (badge) {
            float bx = x - 16 * k, half = 26 * k;
            rect.set(bx, cy - half, bx + badgeW * k, cy + half);
            fill.setColor(0x29FFCC4D);
            canvas.drawRoundRect(rect, half, half, fill);
            line.setStrokeWidth(1);
            line.setColor(0x73FFCC4D);
            canvas.drawRoundRect(rect, half, half, line);
            text.setTextAlign(Paint.Align.CENTER);
            drawText(canvas, b.emoji, cy, 34 * k, INK, regular, bx + badgeW * k / 2);
            text.setTextAlign(Paint.Align.LEFT);
            x = bx + (badgeW + 14) * k;
        }
        text.setTypeface(face);
        text.setTextSize(24 * k);
        text.setColor(ink);
        if (two) {
            canvas.drawText(b.text, x, cy - 3 * k, text);
            text.setTypeface(regular);
            text.setTextSize(17 * k);
            canvas.drawText(b.line2, x, cy + 20 * k, text);
        } else {
            Paint.FontMetrics m = text.getFontMetrics();
            canvas.drawText(b.text, x, cy - (m.ascent + m.descent) / 2, text);
        }
        text.setTextAlign(Paint.Align.CENTER);
        return pulsing;
    }

    private void drawClosed(Canvas canvas, int n, int position, boolean today) {
        rect.set(0, 0, DOOR_W, DOOR_H);
        fill.setColor(0xFF000000); // opaque: Paint alpha also scales the shader, and drawOpen leaves it low
        fill.setShader(doorShaders[Advent.doorColor(position)]);
        canvas.drawRoundRect(rect, RADIUS, RADIUS, fill);
        fill.setShader(null);
        // Wrapped like a present: a ribbon each way, crossing under a bow, beside the number. As santa.css .door.
        fill.setColor(RIBBON);
        canvas.drawRect(DOOR_W * 0.71f, 0, DOOR_W * 0.80f, DOOR_H, fill);
        canvas.drawRect(0, DOOR_H * 0.68f, DOOR_W, DOOR_H * 0.80f, fill);
        line.setStrokeWidth(today ? 3 : 2);
        line.setColor(today ? GOLD : 0x8CFFD678);
        rect.inset(line.getStrokeWidth() / 2, line.getStrokeWidth() / 2);
        canvas.drawRoundRect(rect, RADIUS, RADIUS, line);
        text.setShadowLayer(4, 0, 1, 0x99000000);
        drawText(canvas, String.valueOf(n), DOOR_H / 2, 42, DOOR_TEXT, display, DOOR_W / 2);
        text.clearShadowLayer();
        if (bow) drawText(canvas, "🎀", DOOR_H * 0.74f, 22, INK, regular, DOOR_W * 0.755f);
    }

    private void drawOpen(Canvas canvas, int n, boolean today) {
        rect.set(0, 0, DOOR_W, DOOR_H);
        fill.setColor(today ? 0x1FFFCC4D : 0x0FFFFFFF);
        canvas.drawRoundRect(rect, RADIUS, RADIUS, fill);
        line.setStrokeWidth(today ? 3 : 2);
        line.setColor(today ? GOLD : 0x1FFFFFFF);
        rect.inset(line.getStrokeWidth() / 2, line.getStrokeWidth() / 2);
        canvas.drawRoundRect(rect, RADIUS, RADIUS, line);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTypeface(display);
        text.setTextSize(15);
        text.setColor(INK_DIM);
        canvas.drawText(String.valueOf(n), 10, 21, text);
        text.setTextAlign(Paint.Align.CENTER);
        String emoji = doorEmoji[n - 1];
        drawText(canvas, emoji, DOOR_H / 2, today ? 58 : 50, INK, regular, DOOR_W / 2);
    }

    /** Two runs of text in their own faces and colors, centered as one line, shrinking to fit a narrow stage. */
    private void drawPair(Canvas canvas, String a, int aColor, Typeface aFace, String b, int bColor, Typeface bFace, float y, float size) {
        text.setTextSize(size);
        text.setTypeface(aFace);
        float aWidth = text.measureText(a);
        text.setTypeface(bFace);
        float width = aWidth + text.measureText(b), room = layout.width - 48;
        if (width > room) {
            // Long lines on a narrow portrait stage shrink to fit rather than run off the edge.
            text.setTextSize(size * room / width);
            text.setTypeface(aFace);
            aWidth = text.measureText(a);
            width = room;
        }
        float x = (layout.width - width) / 2;
        text.setTextAlign(Paint.Align.LEFT);
        text.setTypeface(bFace);
        text.setColor(bColor);
        canvas.drawText(b, x + aWidth, y, text);
        text.setTypeface(aFace);
        text.setColor(aColor);
        canvas.drawText(a, x, y, text);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void drawText(Canvas canvas, String s, float baseline, float size, int color, Typeface face) {
        text.setTypeface(face);
        text.setTextSize(size);
        text.setColor(color);
        canvas.drawText(s, layout.width / 2, baseline, text);
    }

    /** Centers text on (x, middle). */
    private void drawText(Canvas canvas, String s, float middle, float size, int color, Typeface face, float x) {
        text.setTypeface(face);
        text.setTextSize(size);
        text.setColor(color);
        Paint.FontMetrics m = text.getFontMetrics();
        canvas.drawText(s, x, middle - (m.ascent + m.descent) / 2, text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float sx = (event.getX() - offsetX) / scale, sy = (event.getY() - offsetY) / scale;
        Advent.AlarmPanel p = panel;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onPanel = p != null && p.hit(sx, sy) != Advent.AlarmPanel.OUTSIDE;
                pressed = onPanel ? p.commandAt(sx, sy) : null;
                if (pressed != null) invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (pressed != null) invalidate();
                onPanel = false;
                pressed = null;
                return true;
            case MotionEvent.ACTION_UP:
                break;
            default:
                return onPanel;
        }
        String down = pressed;
        boolean panelTouch = onPanel;
        onPanel = false;
        pressed = null;
        if (panelTouch) {
            // The panel took this tap: a button only if it still sends what the finger went down on, never a door.
            String run = Advent.AlarmPanel.tap(down, p, sx, sy);
            if (down != null) invalidate();
            if (run != null) command.accept(run);
            return true;
        }
        if (ringing()) return true;
        int day = Advent.adventDay(clock.getAsLong(), zone);
        if (day == 0) return true;
        int i = indexOf(day);
        float x = sx - layout.doorX(i);
        float y = sy - layout.doorY(i);
        // A little slack around the door: small fingers.
        if (x >= -GAP && x <= DOOR_W + GAP && y >= -GAP && y <= DOOR_H + GAP) performClick();
        return true;
    }

    /** Opens today's door. A tap on it lands here, and so does TalkBack's activate. */
    @Override
    public boolean performClick() {
        long now = clock.getAsLong();
        String key = Advent.dayKey(now, zone);
        // While an alarm rings, a tap is for Snooze or Stop, not today's door.
        if (!ringing() && Advent.adventDay(now, zone) > 0 && !key.equals(openedDay.get())) {
            openedDay.set(key);
            flipStart = SystemClock.uptimeMillis();
            invalidate();
        }
        return super.performClick();
    }

    private boolean ringing() {
        SantaPlugin.AlarmShown a = alarm.get();
        return a != null && a.ringing();
    }

    private static int indexOf(int door) {
        for (int i = 0; i < Advent.ORDER.length; i++) if (Advent.ORDER[i] == door) return i;
        throw new IllegalArgumentException("no door " + door);
    }
}
