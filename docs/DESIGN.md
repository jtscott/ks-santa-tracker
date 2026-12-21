# Santa Tracker: design

Status: v0.6.0 in progress (Show alarms on the calendar: with the switch on, from Dec 1 to Dec 23 a sunrise, a ring or a snooze shows on the native advent view through the 5-argument `publishScreensaverView`, `alarm.state` and `snoozeAlarm` / `stopAlarm`, which adds `host.control`; off by default, and older KS falls back to the 4-argument view and then the page). Released as v0.5.1 (2026-12-06, the SDK refresh and donate links; v0.5.0 added the optional Home Assistant weather sky, v0.4.1 added the Community Plugins install badge to the README, v0.4.2 the plugin icon): every phase, the tap-to-open advent calendar, the live map, the bedtime banner, and the festive styling from agy's review (see `docs/festive-review.md`, items 1 to 7). Where the build differs from the text below:

- Festive styling, the same in the page and the native view: fairy lights (two groups, each bright about 4 s, a 0.4 s fade; held still during Sleep), stars, aurora and pines from one seeded sequence (`Advent.randoms`, `santa.js randoms`), doors wrapped with ribbon and a 🎀 bow, flaps that match their door, gold sparks when today's door opens, the emoji in a gold badge on banners, reindeer and a beacon on the live map, brighter coastlines. Red alert's page pulse fades a glow layer rather than animating `box-shadow`; the native one draws at 20 frames a second.
- A **Countdown** group: Takeoff countdown (on; off-season and advent, page and native), Our house countdown (on; live flight; KS gives plugins no device location, so it counts to the route stop named after the kiosk's time zone, such as Edmonton for America/Edmonton, or else to the stop nearest local midnight; the label never names the city, since the zone's city isn't necessarily ours), and Show seconds (off; every countdown ticks, which redraws each second). `santa.js countdown` and `Advent.countdown` format the same strings, checked by both test suites.
- A **Numbers and titles font** setting (Look group): Storybook (Android `serif`, the default), Clean (the KS theme's sans), Playful (`casual`), Script (`cursive`), Typewriter (`serif-monospace`).

- Emoji come from the device's own font, not bundled Twemoji, and every emoji is from Emoji 11 or older. The default Get ready row uses 🛌, since 🪥 isn't on Android 10.
- Red alert's default start is 7:45 PM, because start times go in 15-minute steps (an Hour select and a Minute select, since KS allows 32 options in one select).
- The banner rules live only in Java (`Banner.java`). The HTML page gets a ready-made schedule for Dec 24–25, and the preview's start moment, from the plugin.
- Credits ship in `assets/santa/CREDITS.txt`, since the packaged `LICENSE` is the Apache text.

## What it is

A Kiosk Satellite plugin that adds one screensaver mode, **Santa Tracker**. What it shows depends on the date:

| When (kiosk local time unless noted) | Phase | Screen |
| --- | --- | --- |
| Dec 26 to Nov 30 | Off-season | Countdown to takeoff ("26 sleeps until Santa leaves"), slow snowfall |
| Dec 1 to Dec 23 | Advent | 24-door calendar. Doors up to today are open; today's door opens with a short animation when the screensaver starts |
| Dec 24, before takeoff | Pre-flight | Advent door 24 open, takeoff countdown in hours and minutes |
| Takeoff to landing (UTC, about Dec 24 10:00 to Dec 25 11:00) | Live | World map, Santa's trail so far, sleigh between stops, "Now over / Next stop", presents counter |
| After landing to Dec 25 end | Home | "Santa is back at the North Pole", final presents total, the full trail |

It is one mode with phases, not several modes. Users pick it once in December and leave it alone.

### Phase rules at the edges

The table above is the simple version. The exact rules come from two clocks, the kiosk's local calendar day and absolute UTC time, and the flight rules win:

- **Live** is takeoff ≤ now < landing, whatever the local date. In UTC−11, takeoff happens on the evening of Dec 23 local time, so Live starts before door 24 opens. That's fine.
- **Home** runs from landing until the later of local Dec 25 23:59 and landing + 12 h. In UTC+13 and UTC+14, landing is already Dec 26, so Home still gets 12 hours there.
- **Off-season** counts down to the *next* takeoff: from Dec 26 to 31 that is next year's.
- "Sleeps" counts local calendar days (difference of `Date.UTC(y, m, d)` values), never `ms / 86400000`, so DST changes don't shift it.
- The page works out its phase and date again every second and on `visibilitychange`. Screen-off **pauses** the WebView rather than recreating it, so the page has to notice that midnight has passed. When the day changes, today's door plays its opening animation.

## Constraints from Kiosk Satellite

These come from `ks-hello-world-template/docs/screensavers.md` and the sibling plugins.

- A plugin screensaver is an HTML document in a WebView, bundled under `assets/` and registered with `host.publishScreensaverAsset(key, title, entry, data)`.
- **The WebView cannot reach the network.** Bundled files and same-origin fetches only. Java code in the plugin can make network requests, but it can only pass the page scalar options (32 KiB in total), and republishing the options recreates the page.
- **The WebView gets no taps.** Input belongs to KS, so advent doors cannot be tapped open on the screensaver surface.
- The whole package is capped at 4 MiB and 512 files, code and art together.
- KS owns idle timeout, dismissal, brightness, pixel shift, widgets and Now Playing. We render the content and nothing else.
- Animate with `requestAnimationFrame` and handle resizes (Now Playing shrinks the viewport).
- Target is the Portal 10" (omni, Android 10), as for the other plugins.

## Architecture

The original sketch, kept for the reasoning. As built: the route is `route.js`, door icons are emoji in `Advent.java` and `santa.js`, the sleigh team is an inline SVG, Java runs a 30-second timer to switch between the native advent view and the page, and the screensaver is titled "Christmas Countdown" (KS lists it as "Christmas Countdown (Santa Tracker)").

The Java side is as small as it can be. Everything the screen shows can be worked out from the clock and bundled data, so the page does the work.

```
kiosk-satellite-plugin.json   capabilities: ["screensaver"]
src/santa/ks/SantaPlugin.java  start(): publishScreensaverAsset("santa", "Santa Tracker", "santa/index.html", options)
                               configure(settings): publish again only if the options map changed
assets/santa/index.html
assets/santa/santa.js          phase choice, advent, position math, drawing
assets/santa/santa.css
assets/santa/route.json        stops: name, region, lat, lng, arrival, departure, presents
assets/santa/advent.json       24 entries: icon file + one line of text
assets/santa/world.svg         land outline
assets/santa/art/*.svg         Santa, sleigh, reindeer, gift, tree, door icons
tests/...                      see Testing
```

- **No network; Home Assistant only for the weather.** `screensaver`, plus `host.read` (v0.5.0) to follow one optional weather entity through KS's own HA connection (`ha.entity.<id>`, as the sibling plugins do). The plugin maps the condition to a look in `Advent.weatherLook` and republishes; the page restyles its scenery by CSS class, and the native advent view draws the same sky with still rain or snow. With an entity, snow falls only when it says it's snowing. Without one, `Advent.southern` picks the default from the time zone (tzdata's zone.tab coordinates, ICU aliases, and January daylight saving): falling snow in the north, a clear summer night in the south, since not every kiosk has a white Christmas. Java decides and sends the page the result, so both renderers agree. The picker has `"domain": "weather"`, which KS reads on the device and in the remote admin (plugin_settings.dart, plugins.js) though the plugin docs don't list it yet; releases without it show every entity, and any non-weather state keeps the default sky. The review round (Neon and codex, adversarial) fixed: preview labels out of step with Java, event-driven publishes that could throw, entity switches that failed silently, weather reloading the live map, stale weather after a disconnect, missed southern zones, the native calendar lacking default snow, letterbox bars in the wrong sky, low contrast on Sunny, and a storm flash frozen by Sleep. Nobody has to trust an outside server.
- Java publishes once at start, then again from `configure(settings)` only when the options actually changed. KS calls `configure` on every save, and each publish reloads the page and counts against the limit of 4 per second. Java has no timer.
- The page reads `Date.now()` and the time zone the device reports, and keeps running on its own.
- Redraw rate: map and sleigh at most 1 frame per second. Snow is a CSS `@keyframes` transform, not a `requestAnimationFrame` loop, so it costs little across 11 months of off-season. The door flip is a CSS transition. All motion pauses while `document.hidden`, and frame timing resets on resume (as `dvd.js` does) so nothing jumps.
- Layout: keep generous safe margins, more at the top, since KS draws its widgets and At a Glance above the page and pixel shift moves it.
- Browser support: ES2018 JS and plain Grid/Flex CSS for the Portal's Android 10 WebView. No build step.

### Position math

Each stop has an absolute arrival and departure time. Between one stop's departure and the next stop's arrival, the sleigh moves in a straight line on the map, so it stays on the trail drawn between the stops, at a speed that matches the time. While Santa is at a stop, the sleigh sits on it. Crossing the 180° meridian is handled by taking the short way round and wrapping the longitude. The presents counter is interpolated the same way. This is about 40 lines of JS and the one part that needs a real test.

The route is the same every year. It is stored with times relative to takeoff, and the year's takeoff is computed as Dec 24 10:00 UTC. Google's 2026 takeoff, from its live API, is Dec 24 09:59 UTC, so this matches it.

## Santa data: options

We found three real sources.

| | A. Our own route | B. Google's route, bundled (chosen) | C. Google's route, fetched in Java |
| --- | --- | --- | --- |
| What | A one-time script builds about 100 hand-picked stops from Natural Earth populated places (public domain). Each city gets a time near its real local midnight on Dec 24/25. The script resolves the city's IANA time zone and its UTC offset that night, because longitude alone gets southern-hemisphere summer time and wide zones like China and India wrong | Google's `santa_en.json` (420 stops, 727 KB, unchanged since 2019) with the photos stripped, down to 45 KB | Java downloads the same file on Dec 24 and hands it to the page |
| Network | None | None | Java fetches from Firebase Storage |
| License | Clean: our script plus public-domain data | Unclear. The code is Apache-2.0 and the images are CC-BY-NC, but the route file is not in the repo and has no stated license | Same unclear data, and it relies on an undocumented endpoint staying up |
| Matches what Google shows | No, it's "a Santa", not "Google's Santa" | Yes | Yes |
| Works offline, in 2030, if Google drops it | Yes | Yes | No |

**Decision (owner, 2026-11-28): B, with credit.** The plugin bundles Google's route and credits it. A one-time script, `tools/route.py`, strips the downloaded `santa_en.json` to name, region, lat, lng, arrival, departure and presents, with times made relative to takeoff. That gives `assets/santa/route.json`, about 45 KB. Google's place photos are dropped: they are Maps contributors' photos, and loading them would need the network anyway. The README, the packaged `LICENSE` and a small line on the live screen ("Route: Google Santa Tracker") give the credit. The script stays in the repo so the file can be refreshed if Google ever changes the route.

Known risk: Google states no license for the route file. If Google objects, option A is the fallback. Option C is out because the stripped route (45 KB) is over the 32 KiB limit on page options.

No NORAD API exists. NORAD's tracker is built on Cesium and its data is not published.

Sources: [Google's open-source announcement](https://developers.googleblog.com/santa-tracker-open-sourced-and-delivered/) (code Apache-2.0, art CC-BY-NC), [freeCodeCamp tutorial](https://www.freecodecamp.org/news/create-your-own-santa-tracker-with-gatsby-and-react-leaflet) (the route URL), [HomeAssistant-Santa-Tracker](https://github.com/chrisefrost/HomeAssistant-Santa-Tracker) (uses `santa-api.appspot.com/info`), [Mapbox write-up](https://mapbox.com/blog/mapbox-santa-tracker-how-we-built-it) (route comes from NORAD data).

## Art: options

| | Source | License | Fit |
| --- | --- | --- | --- |
| 1 (recommended for v1) | [Twemoji](https://github.com/jdecked/twemoji) SVGs: 🎅 🛷 🦌 🎁 🎄 ⛄ ⭐ 🍪 🔔 🧦 and about 20 more for the doors | CC-BY 4.0. Full credit and license link in the packaged `LICENSE` and in the README | One consistent flat style, tiny files, crisp at any size |
| 2 | [OpenMoji](https://openmoji.org) | CC-BY-SA 4.0 | Same idea in an outlined style. Share-alike makes any edited SVG CC-BY-SA too. Avoid it unless the files ship unchanged |
| 3 | Google Santa Tracker art | CC-BY-NC | Looks great, but non-commercial and recognisably Google's. Skip |
| 4 | OpenGameArt / itch.io packs | Mixed. A few are CC0, most are paid or need credit | No complete CC0 set with Santa, sleigh and reindeer turned up |
| 5 | Commissioned or AI-generated set | Ours | Best look, costs time. A later swap: v1 keeps every image in `assets/santa/art/`, so replacing files is the whole job |

Map: [Natural Earth](https://www.naturalearthdata.com) 1:110m land, public domain, simplified to one SVG path (about 60 to 100 KB). Equirectangular projection, cropped to 75°S to 85°N so the 16:10 Portal screen is mostly land and sea, not polar empty space. Dark night-blue sea, muted land, a warm glow for the trail.

Trail: every stop visited so far is a glowing dot, and a line joins only the last dozen hops up to the sleigh. Google's route works north to south down each time-zone band, so one line through all of it is a tangle (seen in the mockup). Screens: [mockup.html](mockup.html).

The advent doors are plain CSS: a 6 × 4 grid of rounded doors with numbers. An open door shows its Twemoji and its line of text. No art is needed for the doors themselves.

Total art budget: well under 1 MiB of the 4 MiB.

## Advent calendar

- 24 doors in a 6 × 4 grid. The numbers are shuffled into a fixed order, like a paper calendar.
- The day comes from the kiosk's local date. Doors 1 to (today − 1) are open. When the screensaver starts, and when the date changes while it runs, today's door flips open in place over 1.5 seconds and stays highlighted. No camera zoom: it would have to cope with Now Playing resizing the viewport.
- Each door holds one Twemoji and one short line we write ourselves ("Day 7: The reindeer are practising take-offs"). All 24 lines live in `advent.json`, so they are easy to edit.
- Doors 13 to 24 follow the Twelve Days of Christmas: 13 is the partridge in a pear tree, and 24 (Christmas Eve) is the twelve drummers. Every door's emoji is different.
- Today's door jiggles for about 3 seconds, then swings open.
- v0.1 uses the system emoji font (Noto on the Portal), not Twemoji. Every emoji is from Emoji 11 or older, so Android 10 has them all.
- **Tap to open (v0.2):** KS gives HTML screensavers no taps, so from Dec 1 to Dec 23 the plugin publishes a native Android view instead (`publishScreensaverView(..., touch = true)`), drawn on a Canvas in `AdventView.java` from the same layout. Today's door jiggles in short bursts until a tap, or TalkBack's activate, swings it open. A double tap anywhere closes the screensaver; that's KS's rule. A 30-second timer in the plugin switches between the native view and the HTML page when advent starts and ends. KS releases without touch screensavers get the HTML page, where today's door jiggles and opens by itself. Opened doors are kept in memory, so a KS restart closes today's door again.
- **Every screen size:** both renderers lay out a 1280 × 800 stage (6 doors across) or, on portrait screens, 800 × 1280 (4 across), scaled to fit. `Advent.Layout` holds the numbers, and tests check seven screen shapes. Long captions shrink to fit. Emoji missing from older Android fonts (🦢 and 🧸 on Android 8) are drawn as 🎁 in the native view. A tap dismisses the screensaver as usual.
- Under the grid: "N sleeps until Christmas Eve".

## Bedtime banner

A pill at the top center of the screen that nudges kids toward bed on Christmas Eve, and keeps them there until morning. It's driven by the kiosk's local clock. Google's route reaches each time zone around local midnight, so the local clock is a fair stand-in for "Santa is getting close" without knowing where the house is.

It sits top center (about 640 px wide, 24 px from the top) so it stays clear of the KS clock and At a Glance in the top-left corner. One line, a large emoji, and a slow fade between states, with an optional smaller second line (Red alert uses it). On the live screen, the "Live" badge sits inside the presents card so the banner has the top of the screen to itself.

### Every state is a row you can edit

The banner is one `list` setting, **Banner states**, built like the agenda plugin's **Calendars** list. Each row is one state, with its own start time. A state shows from its start time until the next row's start time on that day. So you can move any state, change its text, delete it or add your own ("🛁 Bath time"). These are the default rows:

| Day | Starts | Emoji | Text | Second line | Style |
| --- | --- | --- | --- | --- | --- |
| Dec 24 | 12:00 PM | 🎄 | It's Christmas Eve! | | Normal |
| Dec 24 | 6:30 PM | 🌙 | Bedtime soon. Santa is on his way | | Normal |
| Dec 24 | 7:00 PM | 🥛🍪 | Put out milk & cookies, and a carrot 🥕 | | Highlight |
| Dec 24 | 7:30 PM | 🛌 | Pajamas on, teeth brushed | | Highlight |
| Dec 24 | 7:45 PM | 🚨 | RED ALERT: bedtime! | Santa only comes when you're asleep | Red alert |
| Dec 24 | 8:00 PM | 💤 | Shh… Santa is nearby | | Sleep |
| Dec 25 | 12:00 AM | 😴 | Too early! Back to bed until 7:00 | | Sleep |
| Dec 25 | 7:00 AM | 🎁 | Santa has been! Go wake the grown-ups | | Morning |
| Dec 25 | 12:00 PM | | *(empty: hides the banner)* | | Normal |

### Turning banners on and off

People can pick all of the banners, some of them, or none:

- **Bedtime banner** (boolean, default on) is the master switch, at the top of the banner settings group. Off hides every banner. The rows stay as they are, and the row list is hidden in settings (`visibleWhen`).
- Each row has its own **Show** switch (default on). Turn off Red alert, for example, and keep the rest. An off row is skipped, so the state before it carries on until the next shown row starts. With Red alert off, "Pajamas on" stays up until 8:00 PM.
- Deleting a row works too, but switching it off keeps its time and text for next year.
- The Sleep dimming belongs to the row. If both Sleep rows are off, the screen stays at full brightness overnight.

Row fields:

| Field | Type | Notes |
| --- | --- | --- |
| Show | boolean | Default on. Off skips this row (see above) |
| Day | select | Dec 24 / Dec 25 / Every night, Dec 1–23 |
| Hour, Minute | select | 24 hours (12 AM to 11 PM) and :00, :15, :30, :45. Two selects, since KS allows 32 options in one and SDK 1 has no time picker |
| Emoji | string | One or two emoji. Empty for none |
| Text | string | Empty hides the banner from this time on |
| Second line | string | Optional, smaller |
| Style | select | Normal / Highlight (gold edge) / Red alert (red, slow pulse: the only animated style) / Sleep (dim banner, and the whole screen dims to about 40% with snow and counters stopped) / Morning (green) |

- A row's state runs until the next row on the same day starts. A state that's still showing at midnight on Dec 24 carries on into Dec 25 until the first Dec 25 row starts, so Sleep lasts the night.
- The "Every night" rows run each evening of Dec 1–23, during the advent phase. There are no default rows of this kind. An example to add: 7:30 PM 🧝 "The elves are watching: bedtime at 8:00".
- Up to 16 rows. Rows can be in any order; the page sorts them by day and time.
- Text is plain and literal. The page renders it as text, never as HTML.
- A **Reset banner states** command (a plugin action button, like the agenda's Show preview) restores the defaults above.
- The countdowns are written into the text as times ("Back to bed until 7:00"), not as a ticking clock, which keeps the screen calm. If you move the wake-up row, edit that text too. Auto-filling the time is not worth the template syntax.
- In the settings list, each row shows its text as the title and its start time as the subtitle. Whether KS marks a row that is switched off is still to be checked on a device.

The Preview setting gets a "Bedtime (red alert)" preset so the banner can be checked on the device. Preview **Custom** also shows whichever row matches the custom time.

Later, with Home Assistant's home location (see Later): "Santa is 3 time zones away", or "Santa just left Toronto, the nearest stop to you".

## Settings

Kept small on purpose.

| Setting | Default | Why it exists |
| --- | --- | --- |
| Numbers and titles font | Storybook | Five system font families for numbers and titles; captions and banners stay sans-serif |
| Preview | Off | A select: Off, Off-season, Advent (Dec 7), Pre-flight, Live (2 h in), Home, Custom. This lets every phase be checked on the device in November. Simulated time starts at that moment and keeps moving with `performance.now()`, so the sleigh flies. A "Preview" label shows on screen. SDK 1 has no date picker |
| Preview time | empty | A string such as `2026-12-24 18:30`, shown only for Custom |

No clock-format setting. Times are relative ("in 3 h 20 m") or follow the device locale. The time zone comes from Android. There is no "home location" in v1 (see Later).

## Testing

- Position and phase logic live in `santa.js` as pure functions: `phaseAt(now, tz)`, `positionAt(now)`, `doorsOpen(date)`.
- The sibling repos test in Java through `tools/test.py`. The JS functions run under `node` from `tools/test.py` too, so CI (ubuntu-24.04, which has node) fails the build when they break. A Java test covers the republish-only-on-change rule.
- Cases that must pass: before takeoff, exactly at takeoff, at a stop, between stops, across the 180° meridian, the last stop, after landing, Dec 26 to 31 counting to next year, takeoff in UTC−11 (Live before door 24), landing in UTC+14 (Home gets 12 h), sleeps across a DST change, local midnight passing while the page runs, and a leap year. Banner: rows out of order, two rows at the same time (the later row in the list wins), a Dec 24 Sleep row carrying past midnight into Dec 25, a row with empty text hiding the banner, the master switch off, an off row letting the previous state carry on, every row off, no rows at all, and text containing `<b>`, which must show as literal text.
- On the device: Preview date set to each phase. Check Now Playing resizing, a 24-hour run for CPU use and heat, and the WebView recreated after the screen turns off.

## Timeline risk

Today is Nov 28. The advent phase starts **Dec 1**, in three days, and is only useful if it ships by then or soon after. Suggested order:

1. Skeleton plugin, phase switch, off-season countdown and advent (the most time-sensitive part).
2. Route strip script and the live map, by about Dec 15, so there is a week of device testing before Dec 24.

## Later, not in v1

- **"Santa is near you"**: read Home Assistant's home location with the `ha` capability and show "Santa reaches your area in about 40 minutes". The most-requested kind of tracker feature, but it brings in HA permissions and a settings picker.
- A tappable advent door through a native overlay. Overlays do get taps, but that means a second surface to keep in sync.
- Following the Clock screensaver's night colors, as the agenda plugin does with `host.read`.
- Sound, other languages, a 3D globe.

## Decisions

The first draft left these open. The agy (Gemini 4 Neon) review agreed with each recommendation, and they stand until the owner says otherwise.

1. Data: option B, Google's route bundled with credit. The owner chose this over our own route.
2. Art: Twemoji first. Every image sits in `assets/santa/art/`, so swapping later means replacing files.
3. JS tests: `node` from `tools/test.py`. In-page asserts never fail a build.
4. Modes: one. KS schedules can already switch modes by time, and a second renderer key can come later.
5. Plugin id: `santa-tracker`. The advent calendar fits inside it.

## Review log

- 2026-11-28, agy / Gemini 4 Neon: 9 findings, all applied above (time zone and phase edges, WebView pause, `configure` callback, preview presets, CSS snow, real time zones per city, safe margins and ES2018, license notice, scope cuts).
- 2026-11-28, agy / Gemini 4 Neon, code review of v0.1.0: Pre-flight preview landing in advent west of UTC−8, per-second re-rendering and snow restarting every minute, short hex colors and `gap` on Android 8 WebViews, and impossible preview times. All fixed, with tests. Emoji 11 glyphs on Android 8 were left as they are, since the target is Android 10.
- 2026-11-28, agy / Gemini 4 Neon, code review of v0.2.0 (native tap view): door paint alpha, 0×0 view crash, a broken moon color, torn preview reads across threads, timer shutdown race, caption typeface, Dec 24 handover. All fixed; a CSS check and an older-KS test were added. Drawing itself is untested without a device.
- 2026-11-28, agy and codex, code reviews of v0.3.0. Both found that the 96-option Starts select breaks KS's 32-option limit, so KS would have refused to install it; it is now an Hour select and a Minute select. Also fixed: banner rows lost under locales with non-ASCII digits, Reset failing on KS without `updateSettings`, Every night rows missing on KS without touch screensavers, the trail freezing between stops and erasing itself at the 180° line, the sleigh sweeping across the map at the 180° line, Sleep not freezing the map or dimming the sky, banner layout (flex `gap`, long text, empty emoji), portrait cards overlapping, the Bedtime preview picking a Red alert row that never shows, and banner edits restarting a running preview. Not changed: codex asked for great-circle flight; the sleigh flies straight on the map so it stays on its drawn trail, and this doc now says so.
- 2026-11-28, codex / GPT-6.2 Astra: design review skipped (usage limit), so the banner and on/off design has not had an outside review.
- 2026-11-28, codex / GPT-6.2 Astra, code review of v0.2.0: rapid settings saves could pass KS's 4 publishes a second (now throttled, with the latest settings sent once there is room), the HTML page restarted a preview's clock on each open (Java now sends `previewAt`), a time-zone change kept the old zone in the tap view (the zone is now part of what's compared), TalkBack couldn't activate the door (`setClickable`), and preview taps overwrote the real opened door (separate store). All fixed with tests.
- 2026-11-29, agy, festive styling review (`docs/festive-review.md`). Built items 1 to 7, with the native lights twinkling slowly (the review suggested holding them still) and a font setting in place of a fixed serif. Not taken: its claim that `#000` breaks Android 8 (only 4- and 8-digit hex does), and items 8 to 12.
- 2026-11-29, agy and codex, code reviews of v0.4.0. Fixed: the Red alert glow kept animating while hidden (`.paused *` doesn't match `::before`); the page's sparks showed as a gold dot on today's closed door until the burst (fill mode `both`); a two-emoji banner badge could wrap in portrait; a tap during a Sleep banner ran the native flip and sparks at full frame rate; extra native draws could start a second 20 fps chain (now one `nextFrame` runnable); native twinkle fades now draw at 30 fps, not every display frame; the coastline stroked the map's crop edge along the bottom (edge-cut land now gets a separate outline without the cut); pines drew past the native stage edge (now clipped); today's flap now has the native view's gold border; the bow glyph check and Highlight gradient are cached; the CSS test now rejects 4- and 8-digit hex.
- 2026-11-29, agy and codex, reviews of the countdown change. Fixed: Our house could be up to two hours early or late (the stop nearest midnight is often far away: Winnipeg at midnight for a Calgary kiosk, when Santa reaches Edmonton at 1:24 AM), now the zone's city when it is on the route; Our house stayed frozen through Sleep, so "Santa has been!" never showed (countdowns now step each minute under Sleep); a time zone change didn't republish the page with banners off (the zone is now in the page options) and a clock year jump didn't rebuild it; the taller live card covered the sleigh over South America (Next stop and Our house now sit side by side in landscape); Show seconds left the next-stop time in minutes; a full day read "1 d 0 h 0 m" and wrapped on portrait Christmas Eve at UTC+14 (days now start past 24 hours); the native countdown shifted sideways as digits changed (fixed-width digits) and could say "Takeoff in 1 m" after takeoff at UTC−11; countdown text could wrap mid-time; pre-1970 previews could skip a native tick. Not changed: pausing the native view's 30-second timer while hidden (it predates this change) and skipping the page's per-second check when nothing ticks (a few attribute reads).

- 2026-11-29, agy and codex (with the ponytail review skill), final pre-release review of v0.4.0. Both would ship after small fixes. Fixed: the README's install step named the old screensaver title; Rudolph's glow was clipped by the SVG edge; the default noon banner said "Santa has taken off!" while Asia's screen still counted down to takeoff (now "It's Christmas Eve!"); the off-season caption said "until Santa leaves the North Pole" over a count of sleeps to local Christmas Eve (now "until Christmas Eve"; the takeoff countdown gives the exact time); a clock set back could hold publishes back for a day (the rate limit now ignores stamps from the future); two banner rows differing only around a typed `|` compared equal; the page plan on Dec 23 dropped a Dec 24 12 AM row; the first page on KS without touch screensavers lacked tonight's Every night rows; the native countdown showed frozen seconds under Sleep; the live card's first second showed minutes with Show seconds on; long banner words overflowed on WebViews before 80; door emoji glyph checks ran every frame (now once); dead imports and constants. Documented, not changed: in Hawaii and Samoa takeoff is at or before Dec 24 midnight, so there is no Pre-flight screen and its preview shows the flight.
