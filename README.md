# Santa Tracker

| Before December | Advent calendar | Christmas Eve morning |
| --- | --- | --- |
| ![The off-season screen: fairy lights along the top, a starry sky with a faint aurora, a big 34 over "sleeps until Christmas Eve", the date of Christmas Eve, a gold takeoff countdown, and Santa's sleigh with two reindeer and Rudolph's red nose in silhouette across a full moon, above a row of snowy pines](docs/screenshots/offseason.png) | ![The advent calendar on December 7: 24 doors in a shuffled 6 by 4 grid, closed doors wrapped like presents in red, green and blue with gold ribbon and a bow, open doors showing a stocking, a bell, a reindeer, a snowman and other icons, today's door 7 open on a teddy bear with a gold edge, and "Day 7 · The workshop starts on the teddy bears" with the sleeps and takeoff countdown below](docs/screenshots/advent.png) | ![The pre-flight screen: door 24's drum, "Door 24 · Twelve drummers drumming", and a big gold "Takeoff in 4 h 0 m" with the local takeoff time below](docs/screenshots/preflight.png) |
| **Santa's flight** | **Bedtime banner** | **Christmas morning** |
| ![The live map: a world map with the stops Santa has visited lit in gold, a glowing trail of his last hops through Eastern Europe ending at a gold sleigh pulled by two reindeer, an "It's Christmas Eve!" banner at the top, a card reading Now over Bucharest, Romania, Next stop Sofia, Bulgaria in 1 min and Our house in 8 h 11 m, and a live presents count of 4,065,219,245](docs/screenshots/live.png) | ![The live map at 7:47 PM with a red pulsing banner reading "RED ALERT: bedtime! Santa only comes when you're asleep", the sleigh over West Africa and Our house in 3 h 54 m](docs/screenshots/bedtime.png) | ![Christmas morning: a green banner reading "Santa has been! Go wake the grown-ups" over the map with every stop lit, and a card reading Santa is back at the North Pole, 7,700,000,000 presents delivered at 418 stops, Merry Christmas!](docs/screenshots/home.png) |

A [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) plugin that adds a Christmas screensaver. It counts the sleeps to Christmas Eve, opens an advent calendar through December with a door for kids to tap each day, counts down to Santa's takeoff, then follows him around the world on a live map using Google Santa Tracker's route. A bedtime banner walks kids to bed on Christmas Eve and keeps them there until morning.

It runs entirely on the kiosk, from its clock and time zone, with no network access. Optionally, it can follow a Home Assistant weather entity, so the sky outside the window is the sky on screen.

> [!NOTE]
> This plugin was created with assistance from AI (Claude Code). Every change is tested and reviewed. See [Tested devices](#tested-devices) for the hardware it has run on.

## Installation

### Community Plugins (Recommended)

Santa Tracker is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=jtscott/ks-santa-tracker)

Or search for `Santa Tracker` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/jtscott/ks-santa-tracker` and choose **Preview**.
3. Review the plugin and choose **Trust and install**, then enable it.

Then open **Settings > Screensaver > Screensaver mode** and choose **Christmas Countdown (Santa Tracker)**. It also works in screensaver schedules.

To see every screen now, set **Preview** in the plugin's settings to Advent, Live, Bedtime and so on. Set it back to Off when you're done.

## Support

If this plugin is useful to you, you can support its development here:

[![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/jtscott) [![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-00457C?logo=paypal&logoColor=white)](https://www.paypal.com/donate/?hosted_button_id=N34GTJYSF8WDW)

## Requirements

**Kiosk Satellite 2026.11.1 or later.** The manifest sets `minAppVersion`, so Kiosk Satellite 2026.10.40 and later refuse to install the plugin on an older release.

Tapping an advent door needs a Kiosk Satellite release with touch screensavers. On older releases the calendar is the web page instead, and today's door jiggles and opens by itself.

**Show alarms on the calendar** needs Kiosk Satellite 2026.12.10 or later. On older releases Kiosk Satellite's own alarm screen shows them, as with the switch off.

## Tested devices

| Model | Codename | Android | Supported firmware fingerprint | Kernel | Status |
| --- | --- | --- | --- | --- | --- |
| Meta Portal 10-inch (2nd generation) | omni | 10 | `Facebook/omni_prod/omni:10/QKQ1.210213.001/3051355900018050:user/prod-keys` | 4.9.227-perf+ | Tested |

The layout scales to any screen: landscape and square screens get the advent doors 6 across, portrait phones and tablets 4 across. Running it on something else? Open an issue or a pull request with your device's row. With ADB connected, this prints the codename, Android version, firmware fingerprint and kernel:

```sh
adb shell 'getprop ro.product.device; getprop ro.build.version.release; getprop ro.build.fingerprint; uname -r'
```

## How it works

| When (the kiosk's local time) | Screen |
| --- | --- |
| Dec 26 to Nov 30 | How many sleeps until Christmas Eve, its date, and a countdown to takeoff |
| Dec 1 to Dec 23 | The advent calendar. Today's door jiggles until someone taps it, then swings open with a burst of gold sparks. Earlier doors are already open. Doors 13 to 24 are the Twelve Days of Christmas |
| Dec 24, before takeoff | Door 24 and a big countdown to takeoff |
| Dec 24 10:00 UTC to Dec 25 11:00 UTC | The live map: the sleigh flying between Google Santa Tracker's 418 stops, each stop lighting up as he reaches it, a trail of his last few hops, where he is and where he's going next, when he reaches our house, and the presents count |
| After landing to the end of Dec 25 | Santa is back at the North Pole, with every stop lit and the final presents count |

- **The flight is the same moment everywhere.** Takeoff is 10:00 UTC on December 24, so it's early morning in North America and evening in Asia. In Hawaii and Samoa takeoff comes at or before midnight on the 24th, so those kiosks go straight from the advent calendar to the flight.
- **Our house.** Kiosk Satellite doesn't give plugins the device's location, so the countdown uses the stop named after the kiosk's time zone: America/Edmonton counts down to Edmonton, six minutes after Calgary. When the zone's city isn't on Santa's route, it uses the stop he reaches closest to local midnight.
- **The advent calendar is a native view, so doors can be tapped.** A double tap anywhere still closes the screensaver. An opened door is remembered until Kiosk Satellite restarts; after a restart, today's door needs another tap. Every other screen is a web page.
- **Festive touches everywhere.** Fairy lights twinkle across the top, two groups taking turns. The calendar and countdown screens have a starry sky, a faint aurora and snowy pines. Closed doors are wrapped like presents. Rudolph's red nose leads the sleigh on the moon and on the map.
- **The weather outside, if you like.** Choose a Home Assistant weather entity and the countdown and advent screens show a clear night, a sunny day, clouds, fog, rain, snow or a storm. Snow falls only when it's snowing, so a warm Christmas stays warm. Without an entity, kiosks in the northern hemisphere keep the snowy night, and southern ones (Australia, New Zealand, South America, southern Africa and every other time zone south of the equator) get a clear summer night with no snow. If Home Assistant can't be reached or the entity is unavailable, the default sky comes back. The live map doesn't change. On the tap-to-open advent calendar the rain and snow hold still, to save power.
- **Alarms on the calendar, if you like.** With **Show alarms on the calendar** on, an alarm from **Settings > Alarms** rings over the advent calendar instead of on Kiosk Satellite's alarm screen, from Dec 1 to Dec 23. A ring shows the alarm's name with big **Snooze** and **Stop** buttons; a sunrise shows its ring time and a snooze when it rings again, each with **Stop** (on a sunrise, Stop skips the ring). While it rings, a tap opens no door, and a double tap closes the screensaver and moves the alarm to its own screen. The switch is off by default.
- **Light on power.** Animations are compositor-only CSS or short native bursts. The page stops while the screen is hidden, and a Sleep banner holds everything still.

## Bedtime banner

On Christmas Eve a banner at the top of the screen walks kids toward bed, then keeps them there until morning. These are the defaults. Every row can be changed, switched off, deleted or added to under **Banner states**:

| Day | Starts | Banner |
| --- | --- | --- |
| Dec 24 | 12:00 PM | 🎄 It's Christmas Eve! |
| Dec 24 | 6:30 PM | 🌙 Bedtime soon. Santa is on his way |
| Dec 24 | 7:00 PM | 🥛🍪 Put out milk & cookies, and a carrot 🥕 (gold) |
| Dec 24 | 7:30 PM | 🛌 Pajamas on, teeth brushed (gold) |
| Dec 24 | 7:45 PM | 🚨 RED ALERT: bedtime! Santa only comes when you're asleep (red, pulsing) |
| Dec 24 | 8:00 PM | 💤 Shh… Santa is nearby (the whole screen dims) |
| Dec 25 | 12:00 AM | 😴 Too early! Back to bed until 7:00 (dimmed) |
| Dec 25 | 7:00 AM | 🎁 Santa has been! Go wake the grown-ups (green) |
| Dec 25 | 12:00 PM | No banner |

- A row shows from its start time until the next shown row on the same day starts. Dec 24's last row carries on past midnight until the first Dec 25 row.
- Turning a row's **Show** off skips it, so the row before it stays up. Turning **Bedtime banner** off hides them all and keeps your rows.
- Rows for **Every night, Dec 1–23** show over the advent calendar, for a bedtime nudge all month. There are none by default.
- Times are the kiosk's own. If you move the wake-up row, change the "until 7:00" in the Too early text to match.
- **Reset banner states** (a plugin action) puts the defaults back.

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| Numbers and titles font | Storybook | The font for door numbers, the big countdown, city names and the presents count: Storybook (serif), Clean (sans-serif), Playful (casual), Script (cursive) or Typewriter. Captions and banners stay sans-serif |
| Weather entity | Empty | Optional. A Home Assistant weather entity, such as `weather.home`. Its current condition sets the sky on the countdown and advent screens. Empty keeps the snowy night, or a clear one in southern time zones |
| Takeoff countdown | On | Days, hours and minutes to takeoff on the off-season and advent screens. Christmas Eve morning always counts down |
| Our house countdown | On | During the flight, how long until Santa reaches our house. See [How it works](#how-it-works) |
| Show seconds | Off | Every countdown ticks each second. The screen redraws every second, so it uses a little more power |
| Bedtime banner | On | Off hides every banner |
| Banner states | The rows above | Up to 16. Each has **Show**, **Day** (Dec 24, Dec 25, or every night Dec 1–23), **Hour** and **Minute** (every 15 minutes), **Emoji**, **Text**, **Second line** and **Style** (Normal, Highlight, Red alert, Sleep or Morning). Empty text hides the banner from that time |
| Show alarms on the calendar | Off | From Dec 1 to Dec 23 a sunrise, a ring and a snooze show on the advent calendar, with Snooze and Stop. On other days, and on Kiosk Satellite 2026.12.9 and older, Kiosk Satellite's own alarm screen shows them |
| Preview | Off | Shows the screensaver as it looks at another time of year: Off-season, Advent (Dec 7), Pre-flight, Live, Bedtime (red alert), Home or Custom. Time keeps moving from that moment, and a Preview label shows on screen |
| Preview time | Empty | Shown for Custom: a local date and time such as `2026-12-24 18:30` |
| Weather preview | Off | Shows one weather sky (Clear night, Sunny, Partly cloudy, Cloudy, Fog, Rain, Snow or Storm) in place of the entity's, to check each look |

## Data and privacy

The plugin uses the `screensaver`, `host.read` and `host.control` capabilities. `host.read` is used to follow the weather entity you choose, through Kiosk Satellite's own Home Assistant connection, and, with **Show alarms on the calendar** on, the kiosk's alarm state (whether one is ringing, snoozed or in its sunrise, its name and time; never the alarm list). `host.control` is only used for the panel's Snooze and Stop buttons, and only with that switch on. The plugin never sees the token, reads only that entity's condition, and changes nothing in Home Assistant. With no entity chosen it reads nothing. The screensaver has no network access and no access to Kiosk Satellite's settings. It stores nothing beyond its own settings and sends nothing anywhere.

## Credits

- Santa's route, with its stops, times and presents counts, is [Google Santa Tracker](https://santatracker.google.com)'s, with the place photos removed. Google states no license for it; it is used with credit. `tools/santa_data.py` rebuilds `assets/santa/route.js` from it.
- The world map is [Natural Earth](https://www.naturalearthdata.com) 1:110m land, public domain.
- The package carries these credits in `assets/santa/CREDITS.txt`.
- [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) by Javier Larrea, whose [plugin SDK and tools](https://github.com/jxlarrea/kiosk-satellite-plugins) (Apache-2.0) are in `sdk/` and `tools/`. `tools/community_plugins.py` carries the DEX size and forged-size checks from [Screensaver Agenda](https://github.com/jtscott/ks-screensaver-agenda).

## Development

Needs JDK 17+, Python 3, Node.js and an Android SDK with platform 35 and build-tools.

Maintenance follows a two-week cycle; see [MAINTENANCE.md](MAINTENANCE.md) for its scope and rules.

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk
python3 tools/test.py
python3 tools/build.py --android-platform 35
```

`tools/test.py` also runs `tests/santa.test.js` under five time zones (UTC−11, UTC−10, Los Angeles, New York and UTC+14), since the date rules change at the edges.

To test a local build, install `dist/santa-tracker-<version>.zip` with **Plugin Manager > Developer Tools > Install from ZIP**, on the kiosk or in the remote admin. Use **Preview** to step through every screen. To check alarms, turn on **Show alarms on the calendar**, set an alarm a few minutes ahead in **Settings > Alarms** (one with a sunrise too) and let it ring over the advent calendar: check Snooze, Stop, the snoozed line, Stop during the sunrise, a double tap, and the panel next to At a Glance and the corner widgets, in landscape and portrait. Preview **Advent** shows the calendar outside December.

Releases are built by GitHub Actions: publishing a GitHub release tagged `vX.Y.Z` runs `.github/workflows/build.yml`, which tests, builds and attaches the manifest, ZIP and checksum.

The icon is drawn in `docs/icon.svg`; after changing it, render `assets/icon.png` with `sips -s format png docs/icon.svg --out assets/icon.png` on macOS.

The design and every review are in [docs/DESIGN.md](docs/DESIGN.md). The screenshots are the web page rendered at 1280 × 800 in New York time.
