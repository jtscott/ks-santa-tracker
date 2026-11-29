# Santa Tracker — Festive Styling Design Review & Implementation Plan

## Goal & Visual Direction

**Read-only design review** of [santa.css](../assets/santa/santa.css), [santa.js](../assets/santa/santa.js), [index.html](../assets/santa/index.html), [AdventView.java](../src/santa/ks/AdventView.java), and [mockup.html](../docs/mockup.html).

Right now, the plugin's architecture, clock math, and layout discipline are rock solid—and the bundle is only **64 KiB** out of the **4 MiB** limit—but visually it reads closer to a **clean dark-mode dashboard** than a **magical Christmas storybook**:
- The sky is a flat two-stop blue gradient with no stars, aurora, or winter groundline (and `AdventView.java` has no sky atmosphere or snow at all).
- Closed advent doors are plain rounded rectangles; open doors are faint translucent boxes; and HTML `.flap` is always red even on green/blue doors.
- Every screen uses plain `Roboto` / `system-ui` sans-serif without festive display accents, and `santa.css` omits `tabular-nums` on the live presents counter and countdown.
- The live map continents (`#22305f` on `#0b1330`) are barely legible, the sleigh has no reindeer team or radar halo, and the Home screen's `"Merry Christmas!"` is rendered as dim gray metadata.

**Target Aesthetic: "Cozy Starry Polar Night"**
Keep the calm, high-contrast midnight canvas that kids can read from across the room and that won't glare at bedtime, while layering warm **candlelight gold**, **holly crimson & pine green**, **fairy-light halos**, **boreal sky glow**, **gift-wrapped advent doors**, and **phase-specific festive delights**—with strict HTML ↔ Native `AdventView.java` parity and near-zero all-day CPU overhead.

### Hard Constraints Verified Against Every Proposal

| Constraint | How Every Recommendation Complies |
| --- | --- |
| **No network / 4 MiB cap** | Pure CSS, inline SVG (`< 2 KiB` total), and Canvas `Path`/`Shader`. Adds `< 12 KiB` to the 64 KiB bundle. Zero external URLs or fonts. |
| **Low all-day CPU** | CSS animates **only** `transform` and `opacity` (removing the existing `box-shadow` repaint on Red alert). `AdventView.java` keeps **0% idle CPU** (static backdrop cached in `onSizeChanged()`, animating only on jiggle, door flip + short sparkle tail, and throttled Red alert). Everything pauses on `.paused` and `.sleep`. |
| **Android 8+ WebView** | Strictly 6-digit `#rrggbb` and `rgba(r, g, b, a)` (zero 3/4/8-digit hex); zero `flex` `gap` (margins only; grid keeps `grid-gap`); zero `backdrop-filter` or `inset`. |
| **Emoji 11 or older** | Every suggested emoji is **Emoji 5.0 or older** (`🎄`, `🎅`, `🏠`, `🛷`, `🦌`, `🎁`, `✨`, `⭐`, `🌟`, `🔔`, `🌙`, `🛌`, `🚨`, `💤`, `😴`, `🥛`, `🍪`, `🥕`, `🥁`, `📍`)—safe on both Android 10 and Android 8. |
| **Kid readability & KS safe zones** | Keeps `Advent.Layout` geometry intact (`top: 160px` landscape / `200px` portrait), leaves KS top-left widget zone (`40, 32, 300×120`) unobstructed, and uses serif strictly for large decorative numerals/titles while keeping captions, city names, and banners crisp sans-serif. |

---

## Ranked Recommendations (Biggest Festive Impact per Effort First)

| Rank | Improvement | Phases | Surfaces | Dimensions | Idle CPU | Effort |
| --- | --- | --- | --- | --- | --- | --- |
| **1** | **Top Fairy-Light Garland & Warm Bulb Halos** | All | HTML + Native | Decorations, Lighting, Motion | Very Low (CSS opacity) / **0%** Native | Small |
| **2** | **Gift-Wrapped Advent Doors, Gold Trim & Today Halo** | Advent | HTML + Native | Color, Lighting, Decorations | **0%** (HTML/Native) | Small |
| **3** | **Starfield, Subtle Aurora Borealis & Snowy Pine Horizon** | All (horizon on non-map) | HTML + Native | Color, Lighting, Decorations | Very Low (CSS opacity) / **0%** Native | Medium |
| **4** | **Storybook Serif Display Accents, `tabular-nums` & Gold Glow** | All | HTML + Native | Typography, Lighting | **0%** | Tiny |
| **5** | **Live Map Glow-Up: Coastline Contrast, Reindeer Sleigh, Stardust Trail & Beacon** | Live | HTML + `world.svg` | Color, Lighting, Motion, Delight | Low (1 fps DOM + CSS transform) | Medium |
| **6** | **Bedtime Banner Festive Badges & GPU-Friendly Red Alert** | Banner (All) | HTML + Native | Color, Decorations, Motion | **0%** (20 fps / CSS transform on Red alert only) | Small |
| **7** | **Advent Door Opening Celebration (Matched Flap + Sparkle Burst)** | Advent | HTML + Native | Motion, Delight | **0%** idle (one-shot 0.9s burst) | Small |
| **8** | **Pre-Flight Ornament Medallion & Christmas Eve Anticipation** | Pre-flight | HTML | Lighting, Decorations, Delight | Very Low (CSS transform) | Small |
| **9** | **Home Keepsake Card & Falling Golden Sparkles** | Home | HTML | Color, Decorations, Motion, Delight | Very Low (CSS transform) | Small |
| **10** | **Off-Season Moon Craters, Floating Sleigh Silhouette & Ornament Divider** | Off-season | HTML | Lighting, Motion, Delight | Very Low (CSS transform) | Tiny |
| **11** | **Diagonal Drifting Snow (HTML) & Cached Static Backdrop / Flurries (Native)** | All | HTML + Native | Motion, Parity, Perf | Very Low (HTML) / **0%** Native | Small |
| **12** | **Sync `docs/mockup.html` & Fix Remaining Android 8 WebView Landmines** | All | Mockup + `santa.css` | Parity, Maintenance | **0%** | Small |

---

## Detailed Design Sketches

### 1. Top Fairy-Light Garland & Warm Bulb Halos
**Why #1:** A single draped strand of glowing Christmas bulbs along the top edge (`y = 0..34px`) instantly transforms every phase from "dark UI" into "holiday lights" while staying clear of the KS top-left clock/At a Glance zone (`top: 32px`) and sitting gracefully behind or framing the bedtime banner.

- **What to change:**
  - Add a shallow scalloped wire along the top edge with alternating colored bulbs: warm gold (`#ffd166`), holly red (`#ff5c6c`), emerald (`#4cd98c`), ice blue (`#7cc4ff`), and warm cream (`#fff4d2`).
  - Place **odd** and **even** bulbs in two separate groups so CSS gently cross-fades their `opacity` (`0.55` ↔ `1.0` over 4.5s) for a cozy slow twinkle.
  - Keep bulbs warmly lit and static in `AdventView.java` (zero extra animation frames!) with two-pass soft radial halos.
- **Where:**
  - [index.html](../assets/santa/index.html) / [santa.js](../assets/santa/santa.js) (`view()` or static child inside `#stage` rendered once in `start()`)
  - [santa.css](../assets/santa/santa.css) (new `.garland`, `.garland .g-a`, `.garland .g-b`, `@keyframes twinkle`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (new helper `drawGarland(Canvas)` called in `onDraw()` or baked into cached backdrop)
- **Rough Sketch:**
  ```html
  <!-- Injected once into #stage or view() header (viewBox 0 0 1280 46; portrait crops/scales cleanly) -->
  <svg class="garland" viewBox="0 0 1280 46" preserveAspectRatio="none" aria-hidden="true">
    <path class="wire" d="M0 6 Q160 32 320 10 Q480 34 640 10 Q800 34 960 10 Q1120 32 1280 6"/>
    <!-- 16 bulbs placed along the quadratic arcs, split into .g-a and .g-b -->
    <g class="g-a">
      <circle cx="80" cy="18" r="11" fill="rgba(255,209,102,0.22)"/>
      <circle cx="80" cy="18" r="3.8" fill="#ffd166"/>
      <circle cx="240" cy="20" r="11" fill="rgba(76,217,140,0.22)"/>
      <circle cx="240" cy="20" r="3.8" fill="#4cd98c"/>
      <!-- ...repeat across 1280px -->
    </g>
    <g class="g-b">
      <circle cx="160" cy="24" r="11" fill="rgba(255,92,108,0.22)"/>
      <circle cx="160" cy="24" r="3.8" fill="#ff5c6c"/>
      <circle cx="320" cy="14" r="11" fill="rgba(124,196,255,0.22)"/>
      <circle cx="320" cy="14" r="3.8" fill="#7cc4ff"/>
      <!-- ...repeat across 1280px -->
    </g>
  </svg>
  ```
  ```css
  /* santa.css */
  .garland { position: absolute; top: 0; left: 0; width: 100%; height: 46px; pointer-events: none; }
  .garland .wire { fill: none; stroke: rgba(255, 232, 185, 0.28); stroke-width: 1.5; }
  .garland .g-a { animation: twinkle 4.6s ease-in-out infinite; }
  .garland .g-b { animation: twinkle 4.6s ease-in-out 2.3s infinite; }
  @keyframes twinkle { 0%, 100% { opacity: 1; } 50% { opacity: 0.52; } }
  ```
  ```java
  // AdventView.java — pre-allocated Path + 5 bulb color ints; drawn on stage coords (width = 1280 or 800)
  private static final int[] BULB_COLORS = {0xFFFFD166, 0xFFFF5C6C, 0xFF4CD98C, 0xFF7CC4FF, 0xFFFFF4D2};

  private void drawGarland(Canvas canvas) {
      int swags = layout.columns == 4 ? 3 : 4;
      float span = layout.width / swags;
      garlandPath.rewind();
      garlandPath.moveTo(0, 6);
      for (int s = 0; s < swags; s++) {
          garlandPath.quadTo(s * span + span * 0.5f, 32, (s + 1) * span, 8);
      }
      line.setStrokeWidth(1.5f);
      line.setColor(0x47FFE8B9);
      canvas.drawPath(garlandPath, line);
      fill.setShader(null);
      int count = swags * 4;
      for (int i = 0; i < count; i++) {
          float t = (i + 0.5f) / 4f;
          int s = (int) t;
          float u = t - s;
          float x = s * span + u * span;
          // Quadratic Bezier y(u) with y0=6..8, y1=32, y2=8
          float y = (1 - u) * (1 - u) * 8 + 2 * (1 - u) * u * 32 + u * u * 8;
          int c = BULB_COLORS[i % BULB_COLORS.length];
          fill.setColor((c & 0x00FFFFFF) | 0x38000000); // soft halo, no blur filter needed
          canvas.drawCircle(x, y + 3, 11f, fill);
          fill.setColor(c);
          canvas.drawCircle(x, y + 3, 3.8f, fill);
      }
  }
  ```
- **CPU Cost:**
  - HTML: Compositor-only `opacity` on two small `<g>` layers (~0.1% CPU; pauses on `.paused`/`.sleep`).
  - Native: **0% idle CPU** (static; even cheaper if baked into the `onSizeChanged` backdrop cache in #11).
- **Risks:**
  - **Banner overlap:** In landscape, `.banner` sits at `top: 20px`. Keeping `#banner` above `#stage` (already true!) and keeping garland bulbs subtle (`height: 46px`, max sag `y ≈ 24px`) lets the banner cleanly float over the center swag without clashing.
  - **KS top-left widget:** KS widgets start around `top: 32px`; keeping sag ≤ 26px keeps the wire above the clock digits.

---

### 2. Gift-Wrapped Advent Doors, Gold Trim & Warm Today Halo
**Why #2:** Kids look at the 24 advent doors every morning for 23 days. Right now they are flat tinted boxes, and `AdventView.java` is missing the warm golden glow around today's door that `santa.css` already gives it.

- **What to change:**
  - **Closed doors:** Deepen and warm the 3 holiday paper gradients—crimson (`#b82936` → `#75141d`), pine (`#1f7a53` → `#124831`), royal blue (`#2e4794` → `#19295c`)—and overlay a **crossed satin gift ribbon** (vertical + horizontal translucent gold bands, `14px` wide, `rgba(255, 226, 168, 0.14)`) behind the door number, plus an inner hairline gold foil frame (`4px` inset) and top bevel sheen (`rgba(255, 248, 225, 0.18)`).
  - **Open doors:** Recessed dark-velvet "window" (`rgba(8, 13, 34, 0.58)` with crisp `rgba(255, 214, 130, 0.22)` border) so colorful emojis pop cleanly against the sky, with the door number in warm muted gold (`#d6c49a`).
  - **Today's door:** Add a warm radial gold glow behind it in **both** HTML and `AdventView.java` (currently missing from `AdventView.java`!), plus a subtle pulsing `opacity` glow ring (`::before`) on HTML so kids immediately spot today's door.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`.door`, `.door:nth-child(...)`, `.door.open`, `.door.today`, `.door small`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (`DOOR_COLORS`, `drawClosed()`, `drawOpen()`, and a pre-allocated `todayGlow` `RadialGradient`)
- **Rough Sketch:**
  ```css
  /* santa.css — layered gradients create the crossed satin ribbon with zero extra DOM! */
  .door {
    height: 104px; border-radius: 14px; position: relative;
    display: flex; align-items: center; justify-content: center;
    font-size: 42px; font-weight: 700; color: #fff0cf;
    text-shadow: 0 2px 6px rgba(0, 0, 0, 0.45);
    background-image:
      linear-gradient(90deg, transparent 44%, rgba(255, 228, 168, 0.16) 44%, rgba(255, 228, 168, 0.16) 56%, transparent 56%),
      linear-gradient(0deg, transparent 43%, rgba(255, 228, 168, 0.14) 43%, rgba(255, 228, 168, 0.14) 57%, transparent 57%),
      linear-gradient(160deg, #b82936, #75141d);
    box-shadow: inset 0 1px 0 rgba(255, 245, 220, 0.28), inset 0 0 0 2px rgba(255, 220, 160, 0.30), 0 4px 10px rgba(0, 0, 0, 0.28);
  }
  .door:nth-child(3n) {
    background-image:
      linear-gradient(90deg, transparent 44%, rgba(255, 228, 168, 0.16) 44%, rgba(255, 228, 168, 0.16) 56%, transparent 56%),
      linear-gradient(0deg, transparent 43%, rgba(255, 228, 168, 0.14) 43%, rgba(255, 228, 168, 0.14) 57%, transparent 57%),
      linear-gradient(160deg, #1f7a53, #124831);
  }
  .door:nth-child(4n+1) {
    background-image:
      linear-gradient(90deg, transparent 44%, rgba(255, 228, 168, 0.16) 44%, rgba(255, 228, 168, 0.16) 56%, transparent 56%),
      linear-gradient(0deg, transparent 43%, rgba(255, 228, 168, 0.14) 43%, rgba(255, 228, 168, 0.14) 57%, transparent 57%),
      linear-gradient(160deg, #2e4794, #19295c);
  }
  .door.open {
    background-image: none;
    background-color: rgba(8, 13, 34, 0.56);
    box-shadow: inset 0 2px 8px rgba(0, 0, 0, 0.45), inset 0 0 0 1.5px rgba(255, 214, 130, 0.22);
    font-size: 52px; font-weight: 400; text-shadow: none;
  }
  .door small { position: absolute; left: 10px; top: 6px; font-size: 15px; color: #d6c49a; font-weight: 600; }
  .door.today {
    background-color: rgba(255, 204, 77, 0.14);
    box-shadow: inset 0 0 0 3px var(--gold), 0 0 32px rgba(255, 204, 77, 0.40);
    font-size: 60px;
  }
  ```
  ```java
  // AdventView.java — inside drawClosed() and drawOpen()
  // Pre-allocated in constructor:
  // todayGlow = new RadialGradient(DOOR_W / 2, DOOR_H / 2, DOOR_W * 0.72f,
  //     new int[]{0x55FFCC4D, 0x00FFCC4D}, new float[]{0.35f, 1f}, Shader.TileMode.CLAMP);

  private void drawTodayHalo(Canvas canvas) {
      fill.setColor(0xFF000000);
      fill.setShader(todayGlow);
      canvas.drawCircle(DOOR_W / 2, DOOR_H / 2, DOOR_W * 0.72f, fill);
      fill.setShader(null);
  }

  private void drawClosed(Canvas canvas, int n, int position, boolean today) {
      if (today) drawTodayHalo(canvas);
      rect.set(0, 0, DOOR_W, DOOR_H);
      fill.setColor(0xFF000000);
      fill.setShader(doorShaders[Advent.doorColor(position)]);
      canvas.drawRoundRect(rect, RADIUS, RADIUS, fill);
      fill.setShader(null);
      // Crossed satin ribbon (clipped cleanly by staying inside RADIUS corners)
      fill.setColor(0x28FFE4A8);
      canvas.drawRect(DOOR_W * 0.44f, 2, DOOR_W * 0.56f, DOOR_H - 2, fill);
      fill.setColor(0x22FFE4A8);
      canvas.drawRect(2, DOOR_H * 0.43f, DOOR_W - 2, DOOR_H * 0.57f, fill);
      // Outer foil border + inner hairline
      line.setStrokeWidth(today ? 3 : 2);
      line.setColor(today ? GOLD : 0x4DFFDCA0);
      rect.inset(line.getStrokeWidth() / 2, line.getStrokeWidth() / 2);
      canvas.drawRoundRect(rect, RADIUS, RADIUS, line);
      if (!today) {
          line.setStrokeWidth(1);
          line.setColor(0x24FFF5DC);
          rect.inset(5, 5);
          canvas.drawRoundRect(rect, RADIUS - 4, RADIUS - 4, line);
      }
      drawText(canvas, String.valueOf(n), DOOR_H / 2, 42, 0xFFFFF0CF, serifBold, DOOR_W / 2);
  }
  ```
- **CPU Cost:** **0%** ongoing CPU (pure static gradients and rects).
- **Risks:**
  - Verify `tests/santa.test.js` line 67 (`class="door open"`) and line 83 (all hex colors 6-digit `#rrggbb`) remain untouched.
  - Keep ribbon opacity subtle (`0.14–0.16`) so white/cream door numbers maintain > 7:1 contrast for kids reading across the room.

---

### 3. Starfield, Subtle Aurora Borealis & Snowy Pine Horizon
**Why #3:** Replaces the sterile navy backdrop with an unmistakably North Pole midnight sky and gentle snowy horizon—shared across Off-season, Advent, Pre-flight (and starfield + aurora behind Live/Home maps).

- **What to change:**
  - **Starfield:** Two sparse CSS radial-gradient dot layers (tiny 1–2px warm-white `#fff7dc` and ice-blue `#cfe0ff` stars) with slow alternating `opacity` fade (`7s` and `11s`) in HTML; 32 deterministic static stars in `AdventView.java`.
  - **Aurora Borealis:** Soft, static translucent emerald-to-teal-to-indigo diagonal ribbon (`rgba(46, 213, 155, 0.10)` and `rgba(98, 146, 255, 0.08)`) across the upper third of the sky using pure radial/linear gradients (no `filter: blur()`!).
  - **Snowy Horizon & Tiny Pines:** Low-profile snowdrift + distant evergreen silhouettes along the very bottom `58px` of non-map phases (Off-season, Advent, Pre-flight) in muted midnight snow (`#13224a` / `#1c2f63` with a soft moonlit rim `rgba(210, 230, 255, 0.16)`), sitting cleanly *behind* `AdventView`'s bottom hint (`hintY = height - 28`) and `.preview` badge so text stays crisp.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`html, body`, new `.stars`, `.aurora`, `.horizon`)
  - [santa.js](../assets/santa/santa.js) (`view()` — include `<div class="stars"></div><div class="aurora"></div>` on all phases and `<svg class="horizon" ...>` on `offseason`, `advent`, `preflight`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (`onSizeChanged()` / `drawBackdrop()`)
- **Rough Sketch:**
  ```css
  /* santa.css */
  .aurora {
    position: absolute; top: -40px; left: -100px; right: -100px; height: 340px; pointer-events: none;
    background:
      radial-gradient(ellipse 65% 45% at 28% 35%, rgba(46, 213, 155, 0.11), transparent 70%),
      radial-gradient(ellipse 55% 40% at 72% 28%, rgba(100, 152, 255, 0.10), transparent 70%);
  }
  .stars {
    position: absolute; top: 0; right: 0; bottom: 0; left: 0; pointer-events: none;
    background-image:
      radial-gradient(1.5px 1.5px at 90px 70px, rgba(255, 247, 220, 0.85), transparent),
      radial-gradient(1px 1px at 210px 130px, rgba(207, 224, 255, 0.70), transparent),
      radial-gradient(2px 2px at 340px 55px, rgba(255, 232, 168, 0.80), transparent),
      radial-gradient(1px 1px at 460px 150px, rgba(255, 255, 255, 0.65), transparent);
    background-size: 520px 260px;
    animation: starlight 9s ease-in-out infinite;
  }
  @keyframes starlight { 0%, 100% { opacity: 0.9; } 50% { opacity: 0.45; } }
  .horizon { position: absolute; left: 0; right: 0; bottom: 0; width: 100%; height: 68px; pointer-events: none; }
  ```
  ```java
  // AdventView.java — deterministic star coordinates (0..1 normalized) + aurora + snowy hill Path
  private static final float[] STARS = {0.07f,0.11f, 0.16f,0.22f, 0.29f,0.08f, 0.44f,0.14f, 0.58f,0.09f, 0.74f,0.18f, 0.88f,0.12f, 0.93f,0.28f /* ...24 pairs */};

  // In onSizeChanged(): prebuild auroraShader (RadialGradient) and hillPath + tiny pine triangles along y = layout.height - 56..layout.height
  ```
- **CPU Cost:**
  - HTML: Aurora and horizon are static (`0%`); `.stars` animates `opacity` only (~0.1% CPU).
  - Native: **0% idle CPU** (all static, ideal for bitmap-caching in `onSizeChanged()`).
- **Risks:**
  - Keep aurora opacity ≤ `0.11` so the sky still feels deep and dark in a dim bedroom and never washes out white text or map dots.
  - Ensure the bottom snowdrift is dark indigo (`#13224a`), NOT bright white, so `"Double tap anywhere to close"` (`0x99AAB3D6`) and `"Preview"` (`#ffcc4d`) remain readable over it.

---

### 4. Storybook Serif Display Accents, `tabular-nums` & Warm Gold Glow
**Why #4:** Tiny effort, massive shift in mood. Pairing Android's built-in serif (`Georgia, "Noto Serif", serif` / `Typeface.SERIF`) for **numbers and holiday headlines** with clean sans-serif for **reading lines** makes the whole screensaver feel like a classic Christmas book while keeping city names and bedtime rules effortlessly scannable for kids.

- **What to change:**
  - Define `--display: Georgia, "Noto Serif", serif;` in `santa.css` and `Typeface.create(Typeface.SERIF, Typeface.BOLD)` in `AdventView.java`.
  - Apply serif ONLY to: `.door` closed numbers, `.big` countdown numbers, `.caption .line b` (`"Day N"`), and Home's `"Merry Christmas!"`. Keep `.sub`, `.meta`, `.card .city`, `.card .next`, and `.banner` in crisp sans-serif!
  - Add `font-variant-numeric: tabular-nums;` on `.big.count` and `.card .presents` (present in `mockup.html`, missing in `santa.css`!) so the per-second live presents ticker never wiggles sideways.
  - Add subtle warm gold glow (`text-shadow: 0 0 24px rgba(255, 204, 77, 0.28);`) on hero gold elements.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`:root`, `.big`, `.big.count`, `.door`, `.flap`, `.caption .line b`, `.card .presents`, `.home .merry`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (add `private final Typeface serifBold;` in constructor; use in `drawClosed()` and `"Day N"` lead in `drawCaption()`)
- **Rough Sketch:**
  ```css
  :root {
    --sky-top: #09112b; --sky-bot: #1a2a5c; --ink: #f6f2e8; --ink-dim: #b2bddf; --gold: #ffcc4d;
    --display: Georgia, "Noto Serif", serif;
  }
  .big, .door:not(.open), .flap, .caption .line b { font-family: var(--display); }
  .big.count, .card .presents { font-variant-numeric: tabular-nums; }
  .big, .card .presents { text-shadow: 0 2px 24px rgba(255, 204, 77, 0.25); }
  ```
  ```java
  // AdventView.java constructor (safe without plugin AssetManager!):
  private final Typeface serifBold = Typeface.create(Typeface.SERIF, Typeface.BOLD);
  // Use serifBold for closed door numbers and `lead` ("Day " + day) in drawCaption().
  ```
- **CPU Cost:** **0%** (static text rendering; `tabular-nums` actually *reduces* layout recalculations on every live tick!).
- **Risks:**
  - Do **not** load a custom `.ttf` via `Context.getAssets()` in `AdventView.java`—`Context` belongs to the Kiosk Satellite host app, not the plugin archive. System `Typeface.SERIF` (`Noto Serif` on Android 8–10) works everywhere offline with 0 extra bytes.
  - In `drawCaption()`, measure `leadWidth` with `serifBold` before drawing (already measures `lead` and `rest` separately, so shrinkage math stays exact).

---

### 5. Live Map Glow-Up: Polar Coastlines, Reindeer Sleigh Team, Stardust Trail & Pulsing Beacon
**Why #5:** On Dec 24–25, families gather around the live map. Making continents crisp, giving Santa his reindeer team + glowing beacon, and adding a shimmering stardust trail makes Santa leap off the screen from across the room.

- **What to change:**
  - **Map legibility (`world.svg` + `.map svg`):** Brighten land fill slightly from `#22305f` to `#283b72` with a crisp frosted coastline (`stroke="#425d9e" stroke-width="0.32"`) in [world.svg](../assets/santa/world.svg), plus subtle static graticule lines (`rgba(255, 255, 255, 0.06)`) and a golden North Pole star marker at `(348, 0.4)` inside `mapHtml()`.
  - **Layered Stardust Trail:** Draw two `<path>`s using the same `d` string: a wide soft glow (`stroke: rgba(255, 204, 77, 0.28); stroke-width: 2.0;`) underneath a crisp dashed gold spark line (`stroke: #ffe07a; stroke-width: 0.7; stroke-dasharray: 2.2 1.2; stroke-linecap: round;`)—zero SVG `<feGaussianBlur>` needed!
  - **Reindeer Sleigh Team + Heading Flip + Radar Halo:** Change `.sleigh` markup to `<div class="sleigh"><span class="halo"></span><span class="team">🦌🛷</span></div>` (both Emoji 3.0–5.0, naturally facing **west/left**, which matches Santa's primary direction around the globe!). When Santa flies eastward between two stops (`dl > 0`), toggle `.east` (`transform: scaleX(-1)` on `.team`). Replace `filter: drop-shadow(...)` with a pure CSS radial `.halo` + expanding beacon ring (`transform: scale()` + `opacity`) and gentle 2.6s vertical bobbing (`translateY(-4px)`).
  - **Festive HUD Cards (`.card.now`, `.card.gifts`):** Add a subtle top gold hairline highlight, warm midnight fill (`rgba(9, 15, 38, 0.76)`), gently pulsing `.live::before` dot (`opacity`/`scale`), and a crisp `🎁` beside `"Presents delivered"` so early readers immediately recognize the big golden number.
- **Where:**
  - [world.svg](../assets/santa/world.svg) (single `<path>` `fill` + `stroke`)
  - [santa.js](../assets/santa/santa.js) (`mapHtml()`, `updateLive()`, `view()` live branch)
  - [santa.css](../assets/santa/santa.css) (`.map .trail`, `.map .trail-glow`, `.sleigh`, `.sleigh .halo`, `.card`, `.live::before`)
- **Rough Sketch:**
  ```css
  .map .trail-glow { fill: none; stroke: rgba(255, 204, 77, 0.26); stroke-width: 2.1; stroke-linejoin: round; stroke-linecap: round; }
  .map .trail { fill: none; stroke: #ffe07a; stroke-width: 0.7; stroke-linejoin: round; stroke-linecap: round; stroke-dasharray: 2.2 1.1; }
  .map .seen { fill: #ffe38f; }
  .sleigh { position: absolute; font-size: 36px; line-height: 1; transform: translate(-50%, -60%); will-change: transform; }
  .sleigh .team { display: inline-block; animation: bob 2.6s ease-in-out infinite; }
  .sleigh.east .team { animation: bob-east 2.6s ease-in-out infinite; }
  .sleigh .halo {
    position: absolute; left: 50%; top: 50%; width: 64px; height: 64px; margin: -32px 0 0 -32px; border-radius: 50%;
    background: radial-gradient(circle, rgba(255, 204, 77, 0.42), rgba(255, 204, 77, 0) 70%);
    animation: beacon 2.4s ease-out infinite;
  }
  @keyframes bob { 0%, 100% { transform: translateY(0); } 50% { transform: translateY(-4px); } }
  @keyframes bob-east { 0%, 100% { transform: scaleX(-1) translateY(0); } 50% { transform: scaleX(-1) translateY(-4px); } }
  @keyframes beacon { 0% { transform: scale(0.75); opacity: 0.9; } 100% { transform: scale(1.65); opacity: 0; } }
  .card {
    position: absolute; background: rgba(9, 15, 38, 0.76);
    border: 1px solid rgba(255, 214, 130, 0.24); border-radius: 18px; padding: 20px 26px;
    box-shadow: inset 0 1px 0 rgba(255, 232, 175, 0.22), 0 8px 24px rgba(0, 0, 0, 0.35);
  }
  .live::before { animation: live-dot 1.8s ease-in-out infinite; }
  @keyframes live-dot { 0%, 100% { opacity: 1; transform: scale(1); } 50% { opacity: 0.45; transform: scale(0.85); } }
  ```
- **CPU Cost:** Low. Eliminates `filter: drop-shadow` repaint on the moving sleigh and avoids expensive SVG `<feGaussianBlur>` on 418 stop circles; all motion is compositor-only `transform`/`opacity` plus the existing 1 Hz `updateLive()`.
- **Risks:**
  - `tests/santa.test.js` asserts `live.includes('class="sleigh"')`, `home.includes('418 stops')`, and `(home.match(/<circle class="seen"/g) || []).length === 418`. Keep those exact class names and circle counts intact!
  - Adding `stroke` to `world.svg` slightly increases paint work once when the map loads (cached as an `<img>` raster), NOT every second.

---

### 6. Bedtime Banner Festive Badges & GPU-Friendly Red Alert
**Why #6:** Elevates all 5 bedtime banner states into cozy holiday medallions and fixes the one existing expensive CSS animation (`@keyframes pulse` animating `box-shadow` in `santa.css` line 107).

- **What to change (both HTML and Native `AdventView.java`):**
  - **Normal:** Warm midnight glass (`rgba(11, 18, 44, 0.78)`) with soft gold edge (`rgba(255, 214, 130, 0.32)`).
  - **Highlight** (milk & cookies / pajamas): Warm gingerbread-amber tint (`rgba(68, 44, 12, 0.84)`), bright gold border (`#ffcc4d`), and small flanking golden diamond accents (`✦` via CSS/Canvas, not emoji).
  - **Red alert:** Rich holly crimson (`rgba(138, 14, 28, 0.90)`) with a subtle diagonal **candy-cane sheen** (`repeating-linear-gradient(-45deg, rgba(255,255,255,0.06) 0 10px, transparent 10px 20px)` in CSS; crisp inner warm crimson highlight in Canvas). Replace `box-shadow` keyframe animation in `santa.css` with a `.red-alert::before` halo animating strictly `opacity` + `transform: scale(1.03)`. In `AdventView.java`, throttle Red alert redraws from 60 fps (`postInvalidateOnAnimation()`) to ~20 fps (`postInvalidateDelayed(50)`).
  - **Sleep:** Calm moonlit indigo (`rgba(8, 12, 32, 0.65)`), soft cool edge (`rgba(170, 190, 240, 0.20)`), zero animation.
  - **Morning:** Evergreen pine gradient (`#227a52` → `#165238`) with **gold** border (`#ffd166`) instead of flat mint `#6fd6a0`, giving Christmas morning a real gift-wrapped pop.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`.banner`, `.banner.highlight`, `.banner.red-alert`, `.banner.sleep`, `.banner.morning`, `@keyframes pulse`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (`drawBanner()` and `onDraw()` animation scheduling)
- **Rough Sketch:**
  ```css
  .banner {
    background: rgba(11, 18, 44, 0.78);
    border: 1.5px solid rgba(255, 214, 130, 0.32);
    box-shadow: 0 6px 22px rgba(0, 0, 0, 0.38);
  }
  .banner.highlight {
    background: rgba(68, 44, 12, 0.84);
    border-color: #ffcc4d;
  }
  .banner.red-alert {
    background-color: rgba(138, 14, 28, 0.92);
    background-image: repeating-linear-gradient(-45deg, rgba(255, 255, 255, 0.06) 0, rgba(255, 255, 255, 0.06) 10px, transparent 10px, transparent 20px);
    border: 2px solid #ff5c6c;
    animation: none;
  }
  .banner.red-alert::before {
    content: ""; position: absolute; top: -6px; right: -6px; bottom: -6px; left: -6px; border-radius: 99px;
    border: 4px solid rgba(255, 77, 94, 0.65); pointer-events: none;
    animation: alert-ring 1.8s ease-in-out infinite;
  }
  @keyframes alert-ring { 0%, 100% { opacity: 0.25; transform: scale(1); } 50% { opacity: 0.95; transform: scale(1.03); } }
  .banner.morning {
    background: linear-gradient(180deg, rgba(34, 122, 82, 0.92), rgba(22, 82, 56, 0.92));
    border: 2px solid #ffd166;
  }
  ```
  ```java
  // AdventView.java — drawBanner() style switch parity
  int background = 0xC70B122C, edge = 0x52FFD682, ink = INK;
  switch (b.style) {
      case "Highlight": background = 0xD6442C0C; edge = GOLD; break;
      case "Red alert": background = 0xEB8A0E1C; edge = 0xFFFF5C6C; break;
      case "Sleep":     background = 0xA6080C20; edge = 0x33AABEF0; ink = INK_DIM; break;
      case "Morning":   background = 0xEB1D6B48; edge = 0xFFFFD166; break;
      default: break;
  }
  // In onDraw(): if pulsing and not flipping/jiggling, use postInvalidateDelayed(50) (~20fps).
  ```
- **CPU Cost:** **Strictly lower** than today on both WebView (removes `box-shadow` repaint) and Canvas (20 fps vs. 60 fps during the 15-minute Red alert window; 0% all other styles).
- **Risks:**
  - `tests/santa.test.js` checks `class="banner red-alert"` and no `class="e"` when emoji is empty; keep `bannerHtml()` DOM structure unchanged.
  - Keep `Red alert` diagonal stripes at `0.06` alpha so white text remains razor-sharp.

---

### 7. Advent Door Opening Celebration (Matched Flap Color + One-Shot Sparkle Burst)
**Why #7:** Opening today's door is the signature daily delight for kids. Fixing the HTML flap color mismatch and adding a crisp 0.9s golden sparkle burst makes tapping/opening today's door feel genuinely magical.

- **What to change:**
  - **Fix `.flap` color bug in HTML:** Currently `.flap` is hard-coded red (`#a3262f`) even when today's door is in a green (`3n`) or blue (`4n+1`) slot! Compute the door's color index in `santa.js` (`c0` / `c1` / `c2`, using the exact same rule as `Advent.doorColor(i + 1)`) and apply it to `.flap` so the door flap matches its gift wrap and crossed ribbon seamlessly.
  - **One-shot Sparkle Burst:**
    - HTML: Add 6 tiny golden sparkle dots inside `.door.today` (`<i class="sp s1"></i>`…`s6`) that burst outward (`transform: translate(...) scale(...)` + `opacity: 1 → 0`) once right as `.flap` swings open (`3.6s` delay, `0.85s` duration, `forwards`) and then stay dormant (`opacity: 0`, **0% CPU**).
    - Native (`AdventView.java`): Extend `flipStart` animation window by `BURST_FOR = 650ms` after the midpoint (`p >= 0.5`) to draw 8 pre-computed golden 4-point sparkles radiating from the door center with ease-out and alpha fade, plus a gentle emoji pop (`scale 0.8 → 1.08 → 1.0`).
- **Where:**
  - [santa.js](../assets/santa/santa.js) (`view()` advent branch)
  - [santa.css](../assets/santa/santa.css) (`.flap.c0`, `.flap.c1`, `.flap.c2`, `.sp`, `@keyframes burst`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (`onDraw()` flip block + new `drawSparkleBurst(Canvas, float progress)`)
- **Rough Sketch:**
  ```css
  /* santa.css */
  .flap { background-image:
    linear-gradient(90deg, transparent 44%, rgba(255, 228, 168, 0.16) 44%, rgba(255, 228, 168, 0.16) 56%, transparent 56%),
    linear-gradient(0deg, transparent 43%, rgba(255, 228, 168, 0.14) 43%, rgba(255, 228, 168, 0.14) 57%, transparent 57%),
    linear-gradient(160deg, #b82936, #75141d); }
  .flap.c1 { background-image: /* same ribbons + */ linear-gradient(160deg, #1f7a53, #124831); }
  .flap.c2 { background-image: /* same ribbons + */ linear-gradient(160deg, #2e4794, #19295c); }
  .sp { position: absolute; left: 50%; top: 50%; width: 8px; height: 8px; margin: -4px 0 0 -4px; border-radius: 50%;
    background: #ffe07a; opacity: 0; pointer-events: none; animation: sp1 0.85s ease-out 3.6s forwards; }
  .sp.s2 { background: #ffffff; animation-name: sp2; }
  /* 6 radial directions via transform: translate(dx, dy) scale(0.2) */
  @keyframes sp1 { 0% { opacity: 0; transform: scale(0.3); } 25% { opacity: 1; } 100% { opacity: 0; transform: translate(-54px, -42px) scale(0.2); } }
  @keyframes sp2 { 0% { opacity: 0; transform: scale(0.3); } 25% { opacity: 1; } 100% { opacity: 0; transform: translate(56px, -38px) scale(0.2); } }
  ```
  ```java
  // AdventView.java — precomputed unit vectors for 8 sparkles (zero allocations in onDraw)
  private static final float[] SPARK_DX = {0.95f, 0.65f, 0.0f, -0.65f, -0.95f, -0.70f, 0.0f, 0.70f};
  private static final float[] SPARK_DY = {-0.25f, -0.75f, -0.95f, -0.75f, -0.25f, 0.70f, 0.90f, 0.70f};

  private void drawSparkleBurst(Canvas canvas, float t) { // t in [0..1]
      float ease = 1f - (1f - t) * (1f - t);
      int alpha = (int) (255 * Math.max(0f, 1f - t));
      fill.setShader(null);
      for (int k = 0; k < 8; k++) {
          float cx = DOOR_W / 2 + SPARK_DX[k] * 68f * ease;
          float cy = DOOR_H / 2 + SPARK_DY[k] * 56f * ease;
          float r = (k % 2 == 0 ? 5.5f : 3.8f) * (1f - 0.5f * t);
          fill.setColor((k % 2 == 0 ? 0x00FFE07A : 0x00FFFFFF) | (alpha << 24));
          canvas.drawCircle(cx, cy, r, fill);
      }
  }
  ```
- **CPU Cost:** **0% idle CPU** (runs once for `< 1s` when today's door opens).
- **Risks:**
  - `tests/santa.test.js` line 68 asserts `(html.match(/class="flap"/g) || []).length === 1`! **Important catch:** Either change the flap selector to a data attribute (`<div class="flap" data-c="1">`) or use CSS `:nth-child` inheritance from `.door` via a CSS custom property (`--d1`, `--d2` on `.door` inherited by `.flap`) so `class="flap"` stays **exact** and `santa.test.js` passes without modifying tests! Using `--d1`/`--d2` on `.door` (supported in Chrome 49+ / Android 8 WebView!) is cleaner AND keeps `class="flap"` exact!

---

### 8. Pre-Flight "Christmas Eve Anticipation" Medallion
**Why #8:** On Dec 24 morning before 10:00 UTC, kids are eagerly counting down to launch. Giving Door 24 a glowing ornament wreath frame and a festive takeoff badge builds real launch-day excitement.

- **What to change:**
  - Wrap `.door24` (`🥁`) in a circular **golden ornament medallion** (`172×172px`, subtle emerald-gold radial glow, double gold ring, gentle 4s `scale(1 → 1.04)` breathing transform).
  - Style `"Takeoff in"` as a crisp crimson-and-gold pill badge (`background: rgba(163, 38, 47, 0.45); border: 1px solid rgba(255, 204, 77, 0.55); border-radius: 99px;`).
  - Give `.big.count` warm gold text color (`#ffe082`) with `tabular-nums` and subtle warm glow.
  - Place a small static sleigh-prep vignette (`🛷 🦌 🦌` or `🎁 🛷 🦌`) perched above the snowy horizon at the bottom edge.
- **Where:**
  - [santa.js](../assets/santa/santa.js) (`view()` `preflight` branch)
  - [santa.css](../assets/santa/santa.css) (`.medallion`, `.preflight-badge`, `.big.count`, `.prep-sleigh`)
- **Rough Sketch:**
  ```css
  .medallion {
    width: 176px; height: 176px; border-radius: 50%; margin-bottom: 12px;
    display: flex; align-items: center; justify-content: center; font-size: 104px; line-height: 1;
    background: radial-gradient(circle, rgba(255, 204, 77, 0.24), rgba(31, 122, 83, 0.16) 58%, rgba(11, 19, 48, 0) 74%);
    border: 2px solid rgba(255, 204, 77, 0.55);
    box-shadow: inset 0 0 0 6px rgba(31, 122, 83, 0.28), 0 0 42px rgba(255, 204, 77, 0.25);
    animation: breathe 4.2s ease-in-out infinite;
  }
  @keyframes breathe { 0%, 100% { transform: scale(1); } 50% { transform: scale(1.04); } }
  .preflight-badge {
    margin-top: 32px; padding: 6px 20px; border-radius: 99px;
    background: rgba(163, 38, 47, 0.45); border: 1px solid rgba(255, 204, 77, 0.50);
    font-size: 16px; font-weight: 700; letter-spacing: 0.14em; text-transform: uppercase; color: #ffe6a3;
  }
  .big.count { color: #ffe082; margin-top: 8px; }
  ```
- **CPU Cost:** Very Low (one `transform: scale` animation, paused on `.paused`/`.sleep`).
- **Risks:** Keep vertical spacing tight enough in portrait (`800×1280`) and landscape (`1280×800`) so the medallion + countdown + meta stay comfortably between the top bedtime banner (`top: 20px / 96px`) and bottom snowy horizon (`height: 68px`).

---

### 9. Home ("Merry Christmas!") Keepsake Card & Golden Sparkles
**Why #9:** On Christmas Day, the screen celebrates Santa's safe return. Right now `"Merry Christmas!"` is dim 22px gray metadata on a plain dark card.

- **What to change:**
  - Style `.card.home` as a warm evergreen-and-midnight **Christmas keepsake card** with a rich double gold border (`border: 2px solid rgba(255, 204, 77, 0.65); box-shadow: inset 0 0 0 6px rgba(31, 122, 83, 0.25), 0 12px 48px rgba(0, 0, 0, 0.55);`).
  - Elevate `"Merry Christmas!"` into a bright warm gold serif headline (`font-family: var(--display); font-size: 36px; color: #ffd166;`) framed with subtle `✦` stars, and frame the centerpiece (`🎄 🎅 🏠 🎄` or `🎅🏠` with a warm hearth radial glow behind it).
  - Slightly soften the underlying full-route map (`opacity: 0.68`) and add a slow CSS-only **falling golden sparkle** layer (reusing `.snow`'s `translateY` animation with warm `#ffd970` radial dots).
- **Where:**
  - [santa.js](../assets/santa/santa.js) (`view()` `default`/`home` branch)
  - [santa.css](../assets/santa/santa.css) (`.card.home`, `.home .merry`, `.sparkles`)
- **Rough Sketch:**
  ```css
  .card.home {
    position: static; text-align: center; padding: 36px 56px;
    background: radial-gradient(circle at 50% 0%, rgba(34, 112, 78, 0.52), rgba(10, 16, 40, 0.88) 72%);
    border: 2px solid rgba(255, 204, 77, 0.65);
    box-shadow: inset 0 0 0 6px rgba(255, 204, 77, 0.10), 0 0 56px rgba(255, 204, 77, 0.18);
  }
  .home .merry {
    margin-top: 18px; font-family: var(--display); font-size: 36px; font-weight: 700;
    color: #ffd166; text-shadow: 0 2px 18px rgba(255, 204, 77, 0.35);
  }
  .sparkles {
    position: absolute; top: -240px; right: 0; bottom: 0; left: 0; pointer-events: none;
    background-image:
      radial-gradient(2.5px 2.5px at 70px 50px, rgba(255, 217, 112, 0.75), transparent),
      radial-gradient(2px 2px at 220px 140px, rgba(255, 244, 210, 0.65), transparent),
      radial-gradient(2px 2px at 360px 80px, rgba(255, 195, 77, 0.60), transparent);
    background-size: 440px 240px; animation: fall 24s linear infinite;
  }
  ```
- **CPU Cost:** Very Low (same compositor-only `translateY` as `.snow`; paused on `.paused`/`.sleep`).
- **Risks:** Keep `418 stops` text and all `<circle class="seen">` elements intact for `tests/santa.test.js` line 127.

---

### 10. Off-Season Moon Craters, Floating Sleigh Silhouette & Ornament Divider
**Why #10:** Off-season displays 11 months of the year, so subtle storybook polish with zero extra paint cost makes checking the countdown in autumn feel charming and calm.

- **What to change:**
  - Layer subtle crater shading onto `.moon` via stacked `radial-gradient`s (zero extra DOM!) and warm up its outer halo slightly.
  - Add a very slow, gentle vertical glide (`translateY(-5px)` over `7s` ease-in-out) to `.sleigh-moon` (`🛷🦌🦌`) so the silhouette feels alive in the moonlit sky.
  - Add a subtle golden star divider (`<div class="divider">✦</div>` with `::before`/`::after` tapered hairline bars) between `.sub` and `.meta`.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`.moon`, `.sleigh-moon`, `.divider`)
  - [santa.js](../assets/santa/santa.js) (`view()` `offseason` branch)
- **Rough Sketch:**
  ```css
  .moon {
    background:
      radial-gradient(circle at 62% 38%, rgba(168, 152, 108, 0.32) 0, rgba(168, 152, 108, 0) 18%),
      radial-gradient(circle at 42% 66%, rgba(168, 152, 108, 0.26) 0, rgba(168, 152, 108, 0) 14%),
      radial-gradient(circle at 35% 35%, #fff9e6, #ebdcb2 60%, #c6b482);
    box-shadow: 0 0 90px 26px rgba(255, 238, 188, 0.18);
  }
  .sleigh-moon { animation: moon-glide 7.5s ease-in-out infinite; }
  @keyframes moon-glide { 0%, 100% { transform: translateY(0); } 50% { transform: translateY(-6px); } }
  .divider { display: flex; align-items: center; justify-content: center; margin-top: 18px; color: rgba(255, 204, 77, 0.75); font-size: 16px; }
  .divider::before, .divider::after { content: ""; width: 72px; height: 1px; background: rgba(255, 204, 77, 0.35); margin: 0 14px; }
  ```
- **CPU Cost:** Negligible (one tiny text layer animating `translateY`; craters and divider are static).
- **Risks:** None; does not use flex `gap` (uses `margin: 0 14px`).

---

### 11. Diagonal Drifting Snow (HTML) & Cached Static Backdrop with Soft Flurries (Native `AdventView.java`)
**Why #11:** HTML snow currently drops rigidly straight down, while `AdventView.java` has **no snow at all**—the biggest visual gap between native and HTML advent modes. Caching the static backdrop in `AdventView` actually **reduces** per-frame Canvas work while adding rich festive atmosphere!

- **What to change:**
  - **HTML (`santa.css`):** Widen `.snow` (`left: -40px; right: -40px;`) and switch `@keyframes fall` to `translate3d(24px, 240px, 0)` (layer A) and a second keyframe `fall-b` `translate3d(-18px, 240px, 0)` (layer B) with slightly softer, varied flake radii (`1.5px–3.2px`). Still 100% GPU `transform` (never `background-position`!).
  - **Native (`AdventView.java`):** In `onSizeChanged()`, render the entire static backdrop—sky gradient, aurora, 32 stars, fairy-light garland, snowy pine horizon, and ~35 soft translucent snow bokeh dots—**once** into a cached `Bitmap` (`backdrop`), then `canvas.drawBitmap(backdrop, 0, 0, null)` at the top of `onDraw()`. Recycle on `onSizeChanged()` / `stop()`.
- **Where:**
  - [santa.css](../assets/santa/santa.css) (`.snow`, `.snow.b`, `@keyframes fall`, `@keyframes fall-b`)
  - [AdventView.java](../src/santa/ks/AdventView.java) (`onSizeChanged()`, `onDraw()`, `stop()`)
- **Rough Sketch:**
  ```css
  .snow { position: absolute; top: -240px; right: -48px; bottom: 0; left: -48px; pointer-events: none;
    background-image:
      radial-gradient(2.5px 2.5px at 20px 30px, rgba(255, 255, 255, 0.65), transparent),
      radial-gradient(1.5px 1.5px at 140px 90px, rgba(255, 255, 255, 0.50), transparent),
      radial-gradient(3px 3px at 260px 40px, rgba(255, 255, 255, 0.72), transparent),
      radial-gradient(1.5px 1.5px at 330px 160px, rgba(255, 255, 255, 0.45), transparent),
      radial-gradient(2px 2px at 80px 200px, rgba(255, 255, 255, 0.55), transparent);
    background-size: 380px 240px; animation: fall 18s linear infinite; }
  .snow.b { background-size: 520px 240px; opacity: 0.58; animation: fall-b 30s linear infinite; }
  @keyframes fall { to { transform: translate3d(24px, 240px, 0); } }
  @keyframes fall-b { to { transform: translate3d(-18px, 240px, 0); } }
  ```
  ```java
  // AdventView.java — cache static backdrop on resize (0% idle CPU, faster active frames!)
  private Bitmap backdrop;

  private void rebuildBackdrop(int w, int h) {
      if (backdrop != null) backdrop.recycle();
      backdrop = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); // ~2 MiB at 1280x800, crisp & opaque
      Canvas c = new Canvas(backdrop);
      c.drawPaint(background);
      c.save();
      c.translate(offsetX, offsetY);
      c.scale(scale, scale);
      drawAurora(c);
      drawStarsAndFlurries(c);
      drawGarland(c);
      drawSnowHorizon(c);
      c.restore();
  }
  ```
- **CPU Cost:**
  - HTML: Identical compositor-only cost to existing `.snow` (~0.3% CPU).
  - Native: **0% idle CPU**, and **faster** active frames (1 bitmap blit vs. recalculating gradients + 70+ vector draws during jiggle/flip).
- **Risks:**
  - **Seamless tile wrap:** When `.snow` translates horizontally by `24px`, `background-size: 380px 240px` would visibly jump horizontally on wrap **unless** horizontal shift is either an exact multiple of tile width OR handled via a gentle separate sway keyframe (`0% → 50% → 100%` returning to `x = 0` at `100%` while `y` goes `0 → 240px`!). **Use a sinusoidal 3-stop keyframe** (`0% { translate3d(0,0,0) } 50% { translate3d(18px,120px,0) } 100% { translate3d(0,240px,0) }`) so the loop is 100% seamless!
  - **Bitmap memory on huge tablets:** Clamp cached bitmap or fall back to direct vector drawing if `w * h > 2_500_000` (e.g., 4K TV), and always recycle `backdrop` in `stop()` / `onDetachedFromWindow()` to avoid leaks.

---

### 12. Sync `docs/mockup.html` & Clean Up Remaining Android 8 WebView Landmines
**Why #12:** Keeps the visual reference faithful and removes minor latent issues already present in the files.

- **What to change:**
  - In [santa.css](../assets/santa/santa.css) line 109: replace 3-digit short hex `#000` with `#000000`.
  - In [mockup.html](../docs/mockup.html): replace 4/8-digit hexes (`#fff9`, `#ffcc4d22`, `#8fa6ff66`, `#ffffff10`), replace `🪥` (Emoji 13.0) on line 190 with `🛌` (matching `Banner.java`), align advent grid (`top: 160px`, `136px` doors, `14px` gap), and mirror the fairy lights, gift-wrapped doors, aurora, snowy horizon, and updated banner/home styling.
- **Where:** [santa.css](../assets/santa/santa.css#L109), [mockup.html](../docs/mockup.html)
- **CPU Cost:** **0%**.
- **Risks:** None (`mockup.html` is documentation only, not bundled into the plugin zip).

---

## Native (`AdventView.java`) ↔ HTML (`santa.css` / `santa.js`) Parity Matrix

| Visual Element | HTML WebView (`santa.css` / `santa.js`) | Native Canvas (`AdventView.java`) |
| --- | --- | --- |
| **Sky & Aurora** | Radial midnight gradient + `.aurora` dual radial band | `RadialGradient` sky + matching aurora `RadialGradient`s (cached) |
| **Starfield & Snow** | `.stars` subtle twinkle + `.snow` gentle drift | Deterministic 32 stars + 35 soft snow bokeh dots (cached, 0% idle CPU) |
| **Top Fairy Lights** | Inline `<svg class="garland">` with 2-group opacity twinkle | `drawGarland()` Bezier swags + same 5 bulb colors & soft halos (cached) |
| **Snowy Horizon** | Inline `<svg class="horizon">` dark-indigo drifts + pines | `drawSnowHorizon()` matching `Path` (cached) |
| **Closed Advent Doors** | 3 holiday gradients + crossed gold satin ribbon + foil trim + serif number | Same 3 `LinearGradient`s + crossed ribbon rects + double stroke + `Typeface.SERIF` bold |
| **Open Advent Doors** | Dark recessed window (`rgba(8,13,34,0.56)`), warm gold small number, large emoji | Same dark fill + warm gold corner number + centered emoji (`hasGlyph` fallback preserved) |
| **Today's Door & Open Celebration** | Warm gold glow + color-matched `.flap` via `--d1`/`--d2` + 6-spark one-shot burst | `todayGlow` `RadialGradient` + horizontal flip + 8-spark one-shot burst |
| **Bedtime Banner (5 styles)** | Updated glass/gingerbread/candy-stripe red/sleep/evergreen-gold pills + GPU `::before` ring | Exact matching ARGB fills, borders, and ~20 fps glow on Red alert |

---

## Open Questions & Decisions for Review

> [!IMPORTANT]
> Before implementing any of these changes, please confirm your preferences on the following design choices:
> 1. **Scope:** Would you like to implement **all 12 items** in one pass, or start with a quick high-impact subset (e.g., **Ranks 1–6**, which cover fairy lights, gift-wrapped doors, aurora/stars/horizon, typography, live map, and banners)?
> 2. **Native Snow Motion vs. 0% Idle CPU:** In `AdventView.java`, do you prefer **static frosted bokeh snow + twinkling fairy lights baked into the cached backdrop (strictly 0% idle CPU)**, or would you like a very gentle low-rate twinkle (e.g., flipping bulb glow once every 3–5 seconds via `postInvalidateDelayed`)?
> 3. **Serif Display Font:** Are you happy with zero-byte system serif (`Georgia, "Noto Serif", serif` / `Typeface.SERIF`) for full native ↔ HTML parity, or would you prefer to keep everything sans-serif on both?
> 4. **Snowy Horizon on Advent Portrait/Landscape:** Should the subtle snowy tree-line appear at the bottom of the Advent screen (behind the `"Double tap anywhere to close"` hint), or only on Off-season and Pre-flight to keep Advent ultra-clean?

---

## Verification Plan (Once Approved)

### Automated Tests
1. Run `python3 tools/test.py` (executes `tests/santa.test.js` across multiple time zones including CSS hex/rgba checks, door/banner/route assertions, plus `tests/santa/ks/SantaTest.java`).
2. Run `python3 tools/build.py` and verify the resulting `dist/santa-tracker-*.zip` stays well under the 4 MiB limit (expected `< 80 KiB`).

### Manual Visual & Device Verification
1. Open [mockup.html](../docs/mockup.html) (and toggle the KS widget overlay checkbox) to confirm zero overlap with top-left KS widgets across all 6 screens.
2. Cycle every **Preview** preset on Portal / Android 8+ tablet (`Off-season`, `Advent`, `Pre-flight`, `Live`, `Home`, `Bedtime (red alert)` + custom `Sleep` and `Morning` times) in **landscape**, **portrait**, and **Now Playing** resized viewports.
3. Verify native `AdventView` (tap-to-open) and HTML fallback advent view side-by-side for visual parity, sparkle burst completion, and `Sleep` mode dimming/freezing.
4. Confirm CPU usage stays minimal over an extended idle run on Portal.
