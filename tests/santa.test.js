// SPDX-License-Identifier: Apache-2.0
// Run by tools/test.py under several TZ values; every assertion must hold in any time zone.
'use strict';
const assert = require('assert');
const s = require('../assets/santa/santa.js');

const local = (y, m, d, h = 0, min = 0) => new Date(y, m - 1, d, h, min).getTime();
const HOUR = 3600e3;

for (const y of [2026, 2027, 2028]) {
  const t0 = s.takeoff(y), t1 = t0 + s.FLIGHT;

  // Flight is absolute: live at takeoff everywhere, even where it is still Dec 23 (UTC−11).
  assert.strictEqual(s.phaseAt(t0).phase, 'live');
  assert.strictEqual(s.phaseAt(t1 - 1).phase, 'live');
  assert.strictEqual(s.phaseAt(t0 - 1).phase === 'live', false);

  // Home after landing: at least 12 hours, and through the end of local Dec 25.
  assert.strictEqual(s.phaseAt(t1).phase, 'home');
  assert.strictEqual(s.phaseAt(t1 + 12 * HOUR - 1).phase, 'home');
  assert.strictEqual(s.phaseAt(Math.max(local(y, 12, 25, 23, 59), t1)).phase, 'home');
  assert.strictEqual(s.phaseAt(Math.max(local(y, 12, 26, 0, 0), t1 + 12 * HOUR)).phase, 'offseason');

  // Off-season counts to next year's Christmas Eve after Dec 25.
  const dec27 = s.phaseAt(local(y, 12, 27, 12));
  assert.strictEqual(dec27.phase, 'offseason');
  assert.strictEqual(dec27.sleeps, 362 + (new Date(y + 1, 1, 29).getDate() === 29 ? 1 : 0));
  assert.strictEqual(dec27.eve.getFullYear(), y + 1);

  // Sleeps are calendar days, so a DST change between now and Dec 24 doesn't shift them.
  const mar = s.phaseAt(local(y, 3, 1, 0, 30));
  const days = Math.round((Date.UTC(y, 11, 24) - Date.UTC(y, 2, 1)) / 864e5);
  assert.strictEqual(mar.sleeps, days);
  assert.strictEqual(s.phaseAt(local(y, 11, 30, 23, 59)).sleeps, 24);

  // Advent: Dec 1 to 23 local, unless the flight has already started.
  for (let d = 1; d <= 23; d++) {
    for (const h of [0, 12, 23]) {
      const t = local(y, 12, d, h, 59);
      const p = s.phaseAt(t);
      if (t >= t0) { assert.strictEqual(p.phase, 'live'); continue; }
      assert.deepStrictEqual([p.phase, p.day, p.sleeps], ['advent', d, 24 - d]);
    }
  }

  // Pre-flight: local Dec 24 before takeoff, counting to this year's takeoff.
  const morning = local(y, 12, 24, 0, 0);
  if (morning < t0) assert.deepStrictEqual(s.phaseAt(morning), { phase: 'preflight', takeoff: t0 });
}

// Leap day is an ordinary off-season day.
assert.strictEqual(s.phaseAt(local(2028, 2, 29, 12)).sleeps, Math.round((Date.UTC(2028, 11, 24) - Date.UTC(2028, 1, 29)) / 864e5));

// Countdown text.
assert.strictEqual(s.countdown((2 * 60 + 14) * 60e3), '2 h 14 m');
assert.strictEqual(s.countdown(59 * 60e3 + 1), '1 h 0 m');
assert.strictEqual(s.countdown(30e3), '1 m');
// Days and seconds. SantaTest checks Advent.countdown gives the same strings.
assert.strictEqual(s.countdown(((16 * 24 + 4) * 60 + 5) * 60e3), '16 d 4 h 5 m');
assert.strictEqual(s.countdown(((16 * 24 + 4) * 60 + 5) * 60e3 + 9e3, true), '16 d 4 h 05 m 09 s');
assert.strictEqual(s.countdown(65e3, true), '01 m 05 s');
assert.strictEqual(s.countdown(-5e3, true), '00 m 00 s');
assert.strictEqual(s.countdown(-5e3), '1 m');
// A whole day reads in hours, so Christmas Eve morning at UTC+14 fits the screen; a moment more is a day.
assert.strictEqual(s.countdown(864e5), '24 h 0 m');
assert.strictEqual(s.countdown(864e5, true), '24 h 00 m 00 s');
assert.strictEqual(s.countdown(864e5 + 1), '1 d 0 h 1 m');
assert.strictEqual(s.countdown(864e5 + 1, true), '1 d 0 h 00 m 01 s');
assert.strictEqual(s.countdown(3600e3, true), '1 h 00 m 00 s');
assert.strictEqual(s.countdownText(10, 20, false, 'in ', 'Santa has been! 🎁'), 'Santa has been! 🎁');
// Our house: the stop named after the time zone when there is one, or the stop nearest local midnight.
{
  const t0 = s.takeoff(2026), at = name => t0 + s.STOPS.find(x => x[0] === name)[4] * 1e3;
  assert.strictEqual(s.arrivalHere(t0, 'America/Edmonton'), at('Edmonton'), 'Calgary kiosks get Edmonton, not Winnipeg at midnight');
  assert.strictEqual(s.arrivalHere(t0, 'America/Los_Angeles'), at('Los Angeles'), 'underscores are spaces');
  const midnight = new Date(2026, 11, 25).getTime(), here = s.arrivalHere(t0, 'Nowhere/Atlantis');
  const nearest = Math.min(...s.STOPS.slice(1, -1).map(x => Math.abs(t0 + x[4] * 1e3 - midnight)));
  assert.strictEqual(Math.abs(here - midnight), nearest, 'no zone city on the route: the stop nearest local midnight');
  assert.ok(here > t0 && here < t0 + s.FLIGHT);
}
// The countdowns on screen tick, and turn to "Santa has been!" once he has (fake elements: no DOM in node).
{
  const el = { textContent: '', attrs: { 'data-to': '120000', 'data-pre': 'in ', 'data-done': 'Santa has been! 🎁' }, getAttribute(k) { return this.attrs[k] || null; } };
  const stage = { querySelectorAll: () => [el] };
  s.updateCountdowns(stage, 0, false);
  assert.strictEqual(el.textContent, 'in 2 m');
  s.updateCountdowns(stage, 120000, false);
  assert.strictEqual(el.textContent, 'Santa has been! 🎁');
}
// Countdowns: on by default, each can be turned off, and seconds can be turned on.
{
  const off = { phase: 'offseason', sleeps: 30, eve: new Date(2026, 11, 24), takeoff: s.takeoff(2026) };
  assert.ok(s.view(off, s.takeoff(2026) - 30 * 864e5).includes('Takeoff in <b class="cd'));
  assert.ok(!s.view(off, 0, { countdownTakeoff: false }).includes('Takeoff in'));
  const adv = s.view({ phase: 'advent', day: 7, sleeps: 17, takeoff: s.takeoff(2026) }, s.takeoff(2026) - 60e3, { countdownSeconds: true });
  assert.ok(adv.includes('17 sleeps until Christmas Eve · Takeoff in <b class="cd"') && adv.includes('>01 m 00 s</b>'));
  const live = { phase: 'live', takeoff: s.takeoff(2026) };
  assert.ok(s.view(live, s.takeoff(2026)).includes('Our house'));
  assert.ok(s.view(live, s.takeoff(2026)).includes('data-to="' + s.arrivalHere(s.takeoff(2026), Intl.DateTimeFormat().resolvedOptions().timeZone) + '"'), 'the house countdown carries its time');
  assert.ok(!s.view(live, s.takeoff(2026), { countdownArrival: false }).includes('Our house'));
}

// Advent content: 24 days, every door once, and the view escapes text.
assert.strictEqual(s.DAYS.length, 24);
assert.strictEqual(new Set(s.DAYS.map(d => d[0])).size, 24, 'every door has its own emoji');
assert.strictEqual(s.DAYS[12][1], 'A partridge in a pear tree');
assert.strictEqual(s.DAYS[23][1], 'Twelve drummers drumming');
assert.deepStrictEqual([...s.ORDER].sort((a, b) => a - b), Array.from({ length: 24 }, (_, i) => i + 1));
assert.strictEqual(s.esc('<b>&"'), '&lt;b&gt;&amp;&quot;');
const html = s.view({ phase: 'advent', day: 7, sleeps: 17, takeoff: s.takeoff(2026) }, 0);
assert.strictEqual((html.match(/class="door open/g) || []).length, 7);
assert.strictEqual((html.match(/class="flap c\d"/g) || []).length, 1, 'the flap matches its door');
assert.strictEqual((html.match(/class="burst"/g) || []).length, 1, 'sparks for today only');
assert.strictEqual((html.match(/class="door c\d"/g) || []).length, 17, 'closed doors are wrapped');
// Wrapping colors by position, as Advent.doorColor: blue every fourth from the first, else green every third, else red.
assert.deepStrictEqual([1, 2, 3, 4, 5, 6, 9, 12].map(s.doorColor), [2, 0, 1, 0, 2, 1, 2, 1]);
assert.ok(html.includes('17 sleeps until Christmas Eve'));
assert.ok(s.view({ phase: 'advent', day: 23, sleeps: 1 }, 0).includes('1 sleep until'));


// Scenery: the same seeded stars and pines as AdventView (SantaTest checks Java gets these numbers too).
assert.strictEqual(s.stars(1280, 800).length, 70);
assert.strictEqual(s.stars(1280, 800)[1][0].toFixed(4), '933.5944');
assert.ok(s.pines(800).startsWith('M-21.2 60L-7.0 20.6L7.2 60Z'));
assert.strictEqual(s.garlandHtml(1280, 'l').match(/<i /g).length, 16, 'four bulbs a swag, four swags');
assert.strictEqual(s.garlandHtml(800, 'p').match(/<i /g).length, 12);

// The native advent view (src/santa/ks/Advent.java) must show the same doors as the page.
const java = require('fs').readFileSync(require('path').join(__dirname, '../src/santa/ks/Advent.java'), 'utf8');
const javaDays = [...java.matchAll(/\{"([^"]+)", "([^"]+)"\}/g)].map(m => [m[1], m[2]]);
assert.deepStrictEqual(javaDays, s.DAYS, 'Advent.java DAYS match santa.js');
const javaOrder = /ORDER = \{([^}]+)\}/.exec(java)[1].split(',').map(Number);
assert.deepStrictEqual(javaOrder, s.ORDER, 'Advent.java ORDER matches santa.js');

// santa.css: catch damaged values such as a stray suffix after rgba(...) or a hex color of the wrong length.
const css = require('fs').readFileSync(require('path').join(__dirname, '../assets/santa/santa.css'), 'utf8');
assert.strictEqual(/rgba\([^)]*\)[^\s,;)]/.test(css), false, 'rgba() is followed by a separator');
for (const hex of css.match(/#[0-9a-fA-F]+\b/g)) assert.ok([4, 7].includes(hex.length), 'hex color ' + hex + ': Android 8 has no alpha hex');
assert.strictEqual((css.match(/\{/g) || []).length, (css.match(/\}/g) || []).length, 'braces balance');

// A page opened hours after the preview was set carries on from the moment the plugin sent.
{
  const set = local(2026, 6, 1, 12), base = local(2026, 12, 24, 3), hours5 = 5 * HOUR;
  assert.strictEqual(s.previewNow({ previewBase: base, previewAt: set }, set + hours5), base + hours5);
  assert.strictEqual(s.previewNow({ previewBase: null, previewAt: set }, set), null);
  assert.strictEqual(s.previewNow({}, set), null);
}

// The route: 420 stops over 25 hours, and the sleigh's position along it.
{
  const R = s.STOPS, last = R.length - 1;
  assert.strictEqual(R.length, 420);
  assert.strictEqual(R[last][4], 25 * 3600);
  for (let i = 1; i < R.length; i++) assert.ok(R[i - 1][5] <= R[i][4] && R[i][4] <= R[i][5], 'stops in time order at ' + i);
  assert.deepStrictEqual(s.positionAt(0).at, R[0]);
  assert.deepStrictEqual(s.positionAt(R[1][4]).at, R[1], 'at a stop on arrival');
  const mid = (R[1][5] + R[2][4]) / 2, p = s.positionAt(mid);
  assert.ok(!p.at && p.i === 1 && p.next === R[2], 'between stops');
  assert.ok(p.presents > R[1][6] && p.presents < R[2][6], 'presents climb in flight');
  assert.deepStrictEqual(s.positionAt(R[last][4] + 999).at, R[last], 'home after landing');
  // Every hop, including across the 180° line, stays on the map and moves the short way.
  for (let i = 1; i < R.length; i++) {
    if (R[i][4] === R[i - 1][5]) continue;
    const q = s.positionAt((R[i - 1][5] + R[i][4]) / 2);
    assert.ok(q.lng >= -180 && q.lng <= 180, 'longitude in range at ' + i);
    let gap = Math.abs(q.lng - R[i - 1][3]); if (gap > 180) gap = 360 - gap;
    let hop = Math.abs(R[i][3] - R[i - 1][3]); if (hop > 180) hop = 360 - hop;
    assert.ok(gap <= hop / 2 + 1e-6, 'halfway, the short way round, at ' + i);
  }
  // The trail ends at the sleigh, and a hop across the 180° line starts a new segment rather than crossing the map.
  const wrap = R.findIndex((r, i) => i > 0 && Math.abs(r[3] - R[i - 1][3]) > 180);
  assert.ok(wrap > 0, 'the route crosses the 180° line');
  const path = s.trailPath(wrap, [10, 20]);
  assert.ok(path.startsWith('M') && path.endsWith('L10.00 20.00'), path.slice(-30));
  assert.strictEqual((path.match(/M/g) || []).length, 2, 'two segments either side of the 180° line');
  const xy = s.mapXY(90, 180);
  assert.deepStrictEqual(xy, [360, 0], 'the pole clamps to the top of the map');
  // Views draw without a DOM, and text from the route is escaped.
  const live = s.view({ phase: 'live', takeoff: 0, landing: 0 }, 0);
  assert.ok(live.includes('class="sleigh"') && live.includes('Route: Google Santa Tracker'));
  const home = s.view({ phase: 'home' }, 0);
  assert.ok(home.includes('418 stops') && (home.match(/<circle class="seen"/g) || []).length === 418);
}

// Banner spans from the plugin: [start, end, emoji, text, line2, style].
{
  const plan = [[100, 200, '🌙', 'Soon', '', 'Normal'], [200, 300, '🚨', 'Bed!', '<b>now</b>', 'Red alert']];
  assert.strictEqual(s.bannerAt(plan, 99), null);
  assert.strictEqual(s.bannerAt(plan, 100), plan[0]);
  assert.strictEqual(s.bannerAt(plan, 200), plan[1], 'a span starts where the last one ends');
  assert.strictEqual(s.bannerAt(plan, 300), null);
  const html = s.bannerHtml(plan[1]);
  assert.ok(html.includes('class="banner red-alert"') && html.includes('&lt;b&gt;now'), 'style class, escaped text');
  assert.strictEqual(s.bannerHtml(null), '');
  assert.ok(!s.bannerHtml([0, 1, '', 'Words only', '', 'Normal']).includes('class="e"'), 'no emoji, no gap for one');
}

// The manifest's default banner rows must be the ones Reset banner states restores (Banner.java DEFAULTS).
{
  const fs = require('fs'), path = require('path');
  const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, '../kiosk-satellite-plugin.json'), 'utf8'));
  const rows = manifest.settings.find(x => x.key === 'bannerStates').default.map(r => [r.day, r.hour, r.minute, r.emoji, r.text, r.line2, r.style]);
  const banner = fs.readFileSync(path.join(__dirname, '../src/santa/ks/Banner.java'), 'utf8');
  const names = { DEC24: 'Dec 24', DEC25: 'Dec 25', NIGHTLY: 'Every night, Dec 1–23' };
  const javaRows = [...banner.matchAll(/\{(DEC24|DEC25|NIGHTLY), "(.*?)", "(.*?)", "(.*?)", "(.*?)", "(.*?)", "(.*?)"\}/g)]
    .map(m => [names[m[1]], m[2], m[3], m[4], m[5], m[6], m[7]]);
  assert.deepStrictEqual(javaRows, rows, 'Banner.java DEFAULTS match the manifest');
  const fields = manifest.settings.find(x => x.key === 'bannerStates').fields;
  const hours = fields.find(f => f.key === 'hour').options, minutes = fields.find(f => f.key === 'minute').options;
  assert.strictEqual(hours.length * minutes.length, 96, 'every quarter hour can be chosen');
  for (const r of rows) assert.ok(hours.includes(r[1]) && minutes.includes(r[2]), 'default time ' + r[1] + r[2] + ' is an option');
  // KS refuses a select with more than 32 options, or a default that isn't one of them.
  const selects = [...manifest.settings, ...fields].filter(f => f.type === 'select');
  for (const f of selects) {
    assert.ok(f.options.length <= 32 && new Set(f.options).size === f.options.length, f.key + ' has at most 32 unique options');
    assert.ok(f.options.includes(f.default), f.key + ' default is an option');
  }
  // The font setting's options are the page's and the native view's.
  const view = require('fs').readFileSync(require('path').join(__dirname, '../src/santa/ks/Advent.java'), 'utf8');
  const javaFonts = /FONTS = Arrays\.asList\(([^)]*)\)/.exec(view)[1].match(/"(.*?)"/g).map(x => x.slice(1, -1));
  assert.deepStrictEqual(manifest.settings.find(x => x.key === 'font').options, s.FONTS, 'manifest fonts match santa.js');
  assert.deepStrictEqual(javaFonts, s.FONTS, 'Advent.java FONTS match santa.js');
  for (const f of s.FONTS) assert.ok(css.includes('.font-' + f.toLowerCase()) || f === 'Storybook', 'CSS for font ' + f);
  const javaHours = /HOURS = Arrays\.asList\(([^)]*)\)/.exec(banner)[1].match(/"(.*?)"/g).map(x => x.slice(1, -1));
  assert.deepStrictEqual(javaHours, hours, 'Banner.java HOURS match the manifest');
}


// Weather: the page draws the look the plugin sends, ignores anything else, and shares Advent.java's clouds.
{
  const fs = require('fs'), path = require('path');
  const advent = fs.readFileSync(path.join(__dirname, '../src/santa/ks/Advent.java'), 'utf8');
  const javaClouds = advent.match(/CLOUDS = \{([^;]+)\};/)[1].match(/\{[^{}]+\}/g).map(c => c.match(/[\d.]+/g).map(Number));
  assert.deepStrictEqual(javaClouds, s.CLOUDS, 'Advent.java CLOUDS match santa.js');
  const javaLooks = advent.match(/WEATHER_LOOKS = \{null, ([^}]+)\}/)[1].match(/"([^"]+)"/g).map(x => x.slice(1, -1));
  assert.deepStrictEqual(javaLooks, s.WEATHERS, 'every Java look has a page look');
  const css = fs.readFileSync(path.join(__dirname, '../assets/santa/santa.css'), 'utf8');
  for (const w of s.WEATHERS) assert.ok(css.includes('.wx.is-' + w), 'santa.css styles ' + w);
  const off = s.phaseAt(local(2026, 6, 1, 12));
  assert.ok(s.view(off, local(2026, 6, 1, 12), { weather: 'rain' }).includes('<div class="wx is-rain">'));
  assert.ok(s.view(off, local(2026, 6, 1, 12), { weather: 'partly' }).includes('class="clouds"'));
  const odd = s.view(off, local(2026, 6, 1, 12), { weather: '"><script>' });
  assert.ok(odd.includes('<div class="wx is-">') && !odd.includes('<script>'), 'unknown weather is the usual sky');
  assert.ok(!s.view(off, local(2026, 6, 1, 12), {}).includes('class="clouds"'));
  // The Weather preview options are the ones Java reads.
  const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, '../kiosk-satellite-plugin.json'), 'utf8'));
  const javaPreviews = advent.match(/WEATHER_PREVIEWS = Arrays.asList\(([^)]+)\)/)[1].match(/"([^"]+)"/g).map(x => x.slice(1, -1));
  assert.deepStrictEqual(manifest.settings.find(x => x.key === 'weatherPreview').options, javaPreviews);
  // Look classes never collide with the page's own, as "snow" once did with the falling snow layer.
  assert.ok(!/class="(wx|haze) (?!is-)/.test(s.view(off, local(2026, 6, 1, 12), { weather: 'snow' })));
}
console.log('santa.test.js passed in ' + (process.env.TZ || 'local time'));
