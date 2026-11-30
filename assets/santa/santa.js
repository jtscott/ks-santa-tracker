// SPDX-License-Identifier: Apache-2.0
// Santa Tracker screensaver. Everything comes from the clock: no network, no bridge back to KS.
'use strict';

var HOUR = 3600e3;
var FONTS = ['Storybook', 'Clean', 'Playful', 'Script', 'Typewriter']; // the font setting's options, as AdventView.FONTS
var FLIGHT = 25 * HOUR; // Google's route: takeoff Dec 24 10:00 UTC, landing 25 hours later

// [emoji, line] for Dec 1 to Dec 24, each emoji used once. Emoji 11 or older so Android 10's font has them all.
// Doors 13 to 24 count up through the Twelve Days of Christmas, so Christmas Eve gets the twelve drummers.
var DAYS = [
  ['🎄', 'The tree goes up today'],
  ['⛄', 'A snowman stands guard at the workshop'],
  ['🧦', 'Stockings are hung with care'],
  ['🦌', 'The reindeer are stretching their legs'],
  ['🍪', 'The elves taste-test the cookies'],
  ['🔔', 'The sleigh bells get polished'],
  ['🧸', 'The workshop starts on the teddy bears'],
  ['❄️', 'Fresh snow at the North Pole'],
  ['🎤', 'The elves practise their carols'],
  ['🕯️', 'A candle in every window'],
  ['🧣', 'Mrs. Claus knits Santa a new scarf'],
  ['🍬', 'Candy canes, freshly striped'],
  ['🍐', 'A partridge in a pear tree'],
  ['🕊️', 'Two turtle doves'],
  ['🐔', 'Three French hens'],
  ['🐦', 'Four calling birds'],
  ['💍', 'Five gold rings'],
  ['🥚', 'Six geese a-laying'],
  ['🦢', 'Seven swans a-swimming'],
  ['🐄', 'Eight maids a-milking'],
  ['💃', 'Nine ladies dancing'],
  ['👑', 'Ten lords a-leaping'],
  ['🎶', 'Eleven pipers piping'],
  ['🥁', 'Twelve drummers drumming']
];

// Door positions on the 6 × 4 grid, shuffled like a paper calendar.
var ORDER = [14, 3, 21, 9, 1, 18, 6, 24, 11, 16, 4, 20, 8, 13, 23, 2, 17, 10, 19, 7, 12, 22, 5, 15];


// Google's route, from route.js: [city, region, lat, lng, arrival s, departure s, presents], times from takeoff.
var STOPS = typeof ROUTE !== 'undefined' ? ROUTE : (typeof require === 'function' ? require('./route.js') : []);
var MAP_TOP = 85, MAP_HEIGHT = 160; // the map shows 85°N to 75°S, as tools/santa_data.py draws world.svg

// The same seeded sequence as AdventView.random, so stars and pines sit in the same places in both views.
function randoms(seed) {
  return function () { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
}

// [x, y, radius, opacity] for a static starfield over the top 60% of the sky.
function stars(w, h) {
  var r = randoms(7), out = [];
  for (var i = 0; i < 70; i++) out.push([r() * w, r() * h * 0.6, 0.6 + r() * 1.2, 0.35 + r() * 0.5]);
  return out;
}

// A row of pines along the bottom 60 px, as one SVG path in a 0..w × 0..60 box.
function pines(w) {
  var r = randoms(11), d = '';
  for (var x = 0; x < w + 34; x += 34) {
    var cx = x + (r() - 0.5) * 14, h = 26 + r() * 30, half = h * 0.36;
    d += 'M' + (cx - half).toFixed(1) + ' 60L' + cx.toFixed(1) + ' ' + (60 - h).toFixed(1) + 'L' + (cx + half).toFixed(1) + ' 60Z';
  }
  return d;
}

function skyHtml(w, h) {
  return '<svg class="stars" viewBox="0 0 ' + w + ' ' + h + '">' + stars(w, h).map(function (s) {
    return '<circle cx="' + s[0].toFixed(1) + '" cy="' + s[1].toFixed(1) + '" r="' + s[2].toFixed(2) + '" fill-opacity="' + s[3].toFixed(2) + '"/>';
  }).join('') + '</svg>';
}

// The weather looks from Advent.weatherLook; '' is the usual snowy night.
var WEATHERS = ['clear', 'sunny', 'partly', 'cloudy', 'fog', 'rain', 'snow', 'storm'];
// Soft clouds as [x, y, x radius, y radius], fractions of the stage, as Advent.CLOUDS. Partly cloudy uses the first three.
var CLOUDS = [[0.18, 0.14, 0.30, 0.09], [0.55, 0.09, 0.34, 0.10], [0.86, 0.18, 0.26, 0.08], [0.36, 0.28, 0.30, 0.08], [0.74, 0.33, 0.30, 0.07]];

function cloudsHtml(weather) {
  var n = weather === 'partly' ? 3 : ['cloudy', 'rain', 'snow', 'storm'].indexOf(weather) >= 0 ? CLOUDS.length : 0;
  if (!n) return '';
  return '<div class="clouds" style="background:' + CLOUDS.slice(0, n).map(function (c) {
    return 'radial-gradient(ellipse ' + c[2] * 100 + '% ' + c[3] * 100 + '% at ' + c[0] * 100 + '% ' + c[1] * 100 + '%, rgba(170,179,214,.25), rgba(170,179,214,0))';
  }).join(',') + '"></div>';
}

// Stars, a faint aurora and pines on the snowy skyline, one set per stage shape, the other hidden by CSS. The weather
// layer comes first, so CSS can restyle the sky and snow after it; fog's haze and storm's flash come last, over the pines.
function sceneryHtml(weather) {
  var wx = WEATHERS.indexOf(weather) >= 0 ? weather : '';
  return '<div class="wx is-' + wx + '"></div><div class="sky l">' + skyHtml(1280, 800) + '</div><div class="sky p">' + skyHtml(800, 1280) + '</div><div class="aurora"></div>' + cloudsHtml(wx) +
    '<svg class="pines l" viewBox="0 0 1280 60"><path d="' + pines(1280) + '"/></svg>' +
    '<svg class="pines p" viewBox="0 0 800 60"><path d="' + pines(800) + '"/></svg><div class="ground"></div>' + (wx === 'fog' || wx === 'storm' ? '<div class="haze is-' + wx + '"></div>' : '');
}

var BULBS = ['#ffd166', '#ff5c6c', '#4cd98c', '#7cc4ff', '#fff4d2'];

// Fairy lights along the top edge: a wire sagging in swags, four bulbs a swag. Two groups take turns to dim.
// AdventView.drawGarland hangs the same lights.
function garlandHtml(w, cls) {
  var swags = w === 800 ? 3 : 4, span = w / swags, wire = 'M0 6', groups = ['', ''];
  for (var k = 0; k < swags; k++) wire += 'Q' + (k * span + span / 2) + ' 32 ' + ((k + 1) * span) + ' 6';
  for (var i = 0; i < swags * 4; i++) {
    var u = (i % 4 + 0.5) / 4, x = Math.floor(i / 4) * span + u * span, y = 6 + 52 * u * (1 - u), c = BULBS[i % BULBS.length];
    groups[i % 2] += '<i style="left:' + x.toFixed(1) + 'px;top:' + y.toFixed(1) + 'px;background:' + c + ';box-shadow:0 0 12px 3px ' + c + '"></i>';
  }
  return '<div class="garland ' + cls + '"><svg viewBox="0 0 ' + w + ' 46"><path d="' + wire + '"/></svg>' +
    '<div class="ga">' + groups[0] + '</div><div class="gb">' + groups[1] + '</div></div>';
}

// Santa's sleigh and two reindeer in silhouette, heading west, for the moon. Drawn rather than emoji: Android's
// 🦌 is only a head.
var DEER = '<path d="M9 18C12 15.4 20 15.2 25 16.3C27.6 16.9 28.3 20 26.6 22.6C23 24.2 15 24.6 11 23.6C8.8 23 8 20.4 9 18Z"/>' + // body
  '<path d="M8.6 20.6L13.2 17L8.8 10.2L4.2 12.6Z"/>' + // neck
  '<path d="M8 10.2C7 9.3 5.4 9.5 4.6 10.6L1.6 12.5C0.7 13.1 1.1 14.4 2.1 14.2L5.4 13.6C7.2 13.2 8.6 11.8 8 10.2Z"/>' + // head
  '<path d="M7.4 10.4L10.2 9.2L8.4 11.6Z"/><path d="M27.4 17.4L29.6 15.9L28.9 18.5Z"/>' + // ear, tail
  '<path class="antler" d="M6.6 10C6.8 7 8.4 4.8 10.8 3.2M7.4 7.2L5.2 5M8.8 5.2L8 2.6M5.6 10.2C5 7.8 5.2 6 6 4.4M5.4 7.4L3.4 6.2"/>' +
  '<path d="M9.4 19.6L14 21.4L11.6 24.8Z"/><path d="M21.8 20.4L27 20.2L25.4 24.6Z"/>' + // shoulder, haunch
  '<path class="leg" d="M11.4 23.6L6.6 26.4L3.6 27.4M13.2 24L9.2 28.2L6.6 29.6M25 23.4L29.4 26.2L32.6 26.8M23.4 23.8L27 28.4L30.4 30"/>';
var TEAM = '<svg class="team" viewBox="0 0 120 40">' + '<g>' + DEER + '</g><g transform="translate(34 0)">' + DEER + '</g>' +
  // Rudolph leads: a glowing red nose on the front reindeer.
  '<circle class="glow" cx="1.3" cy="13.4" r="4.6"/><circle class="glow" cx="1.3" cy="13.4" r="3"/><circle class="nose" cx="1.3" cy="13.4" r="1.6"/>' +
  '<path class="line" d="M27 19.5L74 24M70 34L108 34Q114 34 113 28M78 30L78 34M100 30L100 34"/>' +
  '<path d="M74 31L76 22L104 22L107 17L110 17L107 31Z"/><path d="M84 22Q85 15 90 16Q95 15 96 22Z"/><circle cx="90" cy="13" r="3.2"/>' +
  '<path d="M87 11L94 11L97 7Z"/><circle cx="101" cy="17" r="5"/></svg>';

// Door wrapping by grid position, as Advent.doorColor: red, green or blue.
function doorColor(position) { return position % 4 === 1 ? 2 : position % 3 === 0 ? 1 : 0; }

// Gold sparks that burst out of today's door once it has swung open.
var BURST = '<div class="burst">' + [0, 45, 90, 135, 180, 225, 270, 315].map(function (a) {
  return '<span style="transform:rotate(' + a + 'deg)"><i></i></span>';
}).join('') + '</div>';

function takeoff(year) { return Date.UTC(year, 11, 24, 10); }

// Whole local calendar days, immune to DST.
function dayNumber(y, m, d) { return Date.UTC(y, m, d) / 864e5; }

function phaseAt(now) {
  var d = new Date(now), y = d.getFullYear(), m = d.getMonth(), day = d.getDate();
  var t0 = takeoff(y), t1 = t0 + FLIGHT;
  // The flight is absolute time and wins over the local date.
  if (now >= t0 && now < t1) return { phase: 'live', takeoff: t0, landing: t1 };
  // Home lasts to the end of local Dec 25, and at least 12 hours where landing is already Dec 26.
  if (now >= t1 && now < Math.max(new Date(y, 11, 26).getTime(), t1 + 12 * HOUR)) return { phase: 'home' };
  var nextYear = now < t0 ? y : y + 1;
  var sleeps = dayNumber(nextYear, 11, 24) - dayNumber(y, m, day);
  var next = takeoff(nextYear);
  if (m === 11 && day === 24) return { phase: 'preflight', takeoff: next };
  if (m === 11 && day <= 23) return { phase: 'advent', day: day, sleeps: sleeps, takeoff: next };
  return { phase: 'offseason', sleeps: sleeps, eve: new Date(nextYear, 11, 24), takeoff: next };
}

// Where Santa is `s` seconds after takeoff. Between stops he flies straight on the map, the short way round
// the 180° line, and the presents count climbs with him.
function positionAt(s) {
  var last = STOPS.length - 1;
  if (s >= STOPS[last][4]) return { i: last, lat: STOPS[last][2], lng: STOPS[last][3], presents: STOPS[last][6], at: STOPS[last] };
  for (var i = 1; i <= last; i++) {
    var stop = STOPS[i], prev = STOPS[i - 1];
    if (s < stop[4]) {
      if (s <= prev[5]) return { i: i - 1, lat: prev[2], lng: prev[3], presents: prev[6], at: prev, next: stop, eta: stop[4] - s };
      var f = (s - prev[5]) / (stop[4] - prev[5]), dl = stop[3] - prev[3];
      if (dl > 180) dl -= 360;
      if (dl < -180) dl += 360;
      var lng = prev[3] + dl * f;
      if (lng > 180) lng -= 360;
      if (lng < -180) lng += 360;
      return { i: i - 1, lat: prev[2] + (stop[2] - prev[2]) * f, lng: lng, presents: prev[6] + (stop[6] - prev[6]) * f, next: stop, eta: stop[4] - s };
    }
    if (s <= stop[5]) return { i: i, lat: stop[2], lng: stop[3], presents: stop[6], at: stop, next: STOPS[i + 1], eta: STOPS[i + 1][4] - s };
  }
}

// The previewed moment at `now`, or null with no preview. The plugin sends the moment the preview starts and
// when it was set, so a page opened hours later carries on rather than starting over.
function previewNow(options, now) {
  return typeof options.previewBase === 'number' ? options.previewBase + (now - (options.previewAt || now)) : null;
}

// The banner span from the plugin's plan ([start, end, emoji, text, line2, style] in ms) that holds `now`.
function bannerAt(plan, now) {
  for (var i = 0; i < plan.length; i++) if (now >= plan[i][0] && now < plan[i][1]) return plan[i];
  return null;
}

function pad(n) { return (n < 10 ? '0' : '') + n; }

// "16 d 4 h 5 m", or with seconds "16 d 4 h 05 m 09 s". Days only past 24 hours, so Christmas Eve morning
// at UTC+14 reads "24 h 0 m" and fits. As Advent.countdown.
function countdown(ms, seconds) {
  if (seconds) {
    var t = Math.max(0, Math.ceil(ms / 1000)), sd = t > 86400 ? Math.floor(t / 86400) : 0, sh = Math.floor((t - sd * 86400) / 3600);
    return (sd ? sd + ' d ' : '') + (sd || sh ? sh + ' h ' : '') + pad(Math.floor(t % 3600 / 60)) + ' m ' + pad(t % 60) + ' s';
  }
  var min = Math.max(1, Math.ceil(ms / 60e3)), d = min > 1440 ? Math.floor(min / 1440) : 0, h = Math.floor((min - d * 1440) / 60);
  return (d ? d + ' d ' : '') + (d || h ? h + ' h ' : '') + (min % 60) + ' m';
}

function plain(s) { return s.normalize ? s.normalize('NFD').replace(/[\u0300-\u036f]/g, '') : s; }

// When Santa reaches our house. Plugins get no device location, so: the stop named after the kiosk's time zone
// (America/Edmonton is Edmonton, which is minutes from Calgary), or failing that the stop he reaches closest to
// local midnight. He flies each place roughly around its midnight, give or take two hours.
function arrivalHere(t0, zone) {
  var midnight = new Date(new Date(t0).getFullYear(), 11, 25).getTime(), city = plain(String(zone || '').split('/').pop().replace(/_/g, ' '));
  var best = -1, near = 1;
  for (var i = 1; i < STOPS.length - 1; i++) {
    var off = Math.abs(t0 + STOPS[i][4] * 1e3 - midnight);
    if (city && plain(STOPS[i][0]) === city && (best < 0 || off < Math.abs(t0 + STOPS[best][4] * 1e3 - midnight))) best = i;
    if (off < Math.abs(t0 + STOPS[near][4] * 1e3 - midnight)) near = i;
  }
  return t0 + STOPS[best >= 0 ? best : near][4] * 1e3;
}

function zoneName() {
  try { return Intl.DateTimeFormat().resolvedOptions().timeZone || ''; } catch (e) { return ''; }
}

// A countdown to `to`, kept current by updateCountdowns: `pre` before the time, then `done` once it has passed.
function countdownText(to, now, seconds, pre, done) {
  return to > now ? (pre || '') + countdown(to - now, seconds) : (done || countdown(0, seconds));
}

function countdownHtml(to, now, o, pre, done) {
  return '<b class="cd" data-to="' + to + '"' + (pre ? ' data-pre="' + esc(pre) + '"' : '') + (done ? ' data-done="' + esc(done) + '"' : '') + '>' +
    esc(countdownText(to, now, o.countdownSeconds, pre, done)) + '</b>';
}

function updateCountdowns(stage, now, seconds) {
  var all = stage.querySelectorAll('.cd');
  for (var i = 0; i < all.length; i++) {
    var el = all[i], text = countdownText(+el.getAttribute('data-to'), now, seconds, el.getAttribute('data-pre'), el.getAttribute('data-done'));
    if (el.textContent !== text) el.textContent = text;
  }
}

function esc(s) {
  return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; });
}

function timeText(ms) { return new Date(ms).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }); }

function count(n) { return Math.round(n).toLocaleString(); }

function mapXY(lat, lng) { return [lng + 180, MAP_TOP - Math.max(MAP_TOP - MAP_HEIGHT, Math.min(MAP_TOP, lat))]; }

function dots(from, to, cls) {
  var out = '';
  for (var i = from; i < to; i++) {
    var p = mapXY(STOPS[i][2], STOPS[i][3]);
    out += '<circle class="' + cls + '" cx="' + p[0] + '" cy="' + p[1] + '" r="' + (cls === 'seen' ? 0.75 : 0.5) + '"/>';
  }
  return out;
}

function mapHtml(seenUpTo, live) {
  return '<div class="map"><img src="world.svg" alt=""><svg viewBox="0 0 360 160" preserveAspectRatio="none">' +
    dots(1, STOPS.length - 1, 'stop') + '<g class="seen">' + dots(1, seenUpTo, 'seen') + '</g>' +
    (live ? '<path class="trail-glow" d=""/><path class="trail" d=""/>' : '') + '</svg>' +
    (live ? '<div class="sleigh"><span class="beacon"></span>' + TEAM + '</div>' : '') + '</div>';
}

// `o`: the plugin's options; countdowns default on, seconds off, as the manifest.
function view(s, now, o) {
  o = o || {};
  var sleeps = s.sleeps === 1 ? 'sleep' : 'sleeps', takeoffShown = o.countdownTakeoff !== false;
  var weather = o.weather; // the plugin's choice: '' snowy night in the north, clear in the south, or HA's weather
  switch (s.phase) {
    case 'offseason':
      return sceneryHtml(weather) + '<div class="snow"></div><div class="snow b"></div><div class="moon">' + TEAM + '</div>' +
        '<div class="center"><div class="big">' + s.sleeps + '</div>' +
        '<div class="sub">' + sleeps + ' until Christmas Eve</div>' +
        '<div class="meta">Christmas Eve · ' + esc(s.eve.toLocaleDateString([], { weekday: 'long', day: 'numeric', month: 'long' })) + '</div>' +
        (takeoffShown ? '<div class="meta">Takeoff in ' + countdownHtml(s.takeoff, now, o) + '</div>' : '') + '</div>';
    case 'advent':
      return sceneryHtml(weather) + '<div class="snow b"></div><div class="advent">' + ORDER.map(function (n, i) {
        var c = ' c' + doorColor(i + 1);
        if (n > s.day) return '<div class="door' + c + '">' + n + '</div>';
        return '<div class="door open' + (n === s.day ? ' today' : '') + '"><small>' + n + '</small>' + DAYS[n - 1][0] +
          (n === s.day ? '<div class="flap' + c + '">' + n + '</div>' + BURST : '') + '</div>';
      }).join('') + '</div>' +
        '<div class="caption"><div class="line"><b>Day ' + s.day + '</b> · ' + esc(DAYS[s.day - 1][1]) + '</div>' +
        '<div class="meta">' + s.sleeps + ' ' + sleeps + ' until Christmas Eve' +
        (takeoffShown ? ' · Takeoff in ' + countdownHtml(s.takeoff, now, o) : '') + '</div></div>';
    case 'preflight':
      return sceneryHtml(weather) + '<div class="snow"></div><div class="snow b"></div><div class="center">' +
        '<div class="door24">' + DAYS[23][0] + '</div><div class="meta">Door 24 · ' + esc(DAYS[23][1]) + '</div>' +
        '<div class="label">Takeoff in</div><div class="big count' + (o.countdownSeconds ? ' secs' : '') + '">' + countdownHtml(s.takeoff, now, o) + '</div>' +
        '<div class="meta">Santa leaves the North Pole at ' + esc(timeText(s.takeoff)) + '</div></div>';
    case 'live':
      return mapHtml(0, true) +
        '<div class="card now' + (o.countdownArrival !== false ? ' house' : '') + '"><div class="label">Now over</div><div class="city"></div><div class="region"></div>' +
        (o.countdownArrival !== false ? '<div class="pair"><div class="a">' : '') +
        '<div class="label next-label">Next stop</div><div class="next"></div>' +
        (o.countdownArrival !== false ? '</div><div class="b"><div class="label next-label">Our house</div><div class="house">' +
          countdownHtml(arrivalHere(s.takeoff, zoneName()), now, o, 'in ', 'Santa has been! 🎁') + '</div></div></div>' : '') + '</div>' +
        '<div class="card gifts"><div class="live">Live</div><div class="label">Presents delivered</div><div class="presents"></div></div>' +
        '<div class="credit">Route: Google Santa Tracker</div>';
    default:
      var end = STOPS[STOPS.length - 1];
      return mapHtml(STOPS.length - 1, false) + '<div class="center"><div class="card home">' +
        '<div class="door24">🎅🏠</div><div class="city">Santa is back at the North Pole</div>' +
        '<div class="presents">' + count(end[6]) + '</div>' +
        '<div class="region">presents delivered at ' + (STOPS.length - 2) + ' stops</div>' +
        '<div class="meta">Merry Christmas!</div></div></div><div class="credit">Route: Google Santa Tracker</div>';
  }
}

// The moving parts of the live map, updated every second without rebuilding the page.
function updateLive(stage, state, now, seconds) {
  var p = positionAt((now - state.takeoff) / 1000), xy = mapXY(p.lat, p.lng);
  var sleigh = stage.querySelector('.sleigh');
  sleigh.style.left = (xy[0] / 3.6) + '%';
  sleigh.style.top = (xy[1] / 1.6) + '%';
  stage.querySelector('.presents').textContent = count(p.presents);
  var here = p.at || STOPS[p.i];
  stage.querySelector('.now .label').textContent = p.at ? 'Now over' : 'Just left';
  stage.querySelector('.now .city').textContent = here[0];
  stage.querySelector('.now .region').textContent = here[1];
  stage.querySelector('.now .next').textContent = p.next ? p.next[0] + ', ' + p.next[1] + ' · ' +
    (seconds ? 'in ' + countdown(p.eta * 1e3, true) : p.eta < 60 ? 'now' : 'in ' + Math.round(p.eta / 60) + ' min') : '';
  var d = trailPath(p.i, xy);
  stage.querySelector('.trail').setAttribute('d', d);
  stage.querySelector('.trail-glow').setAttribute('d', d);
  if (state.seen === p.i) return;
  // Each stop he reaches lights up.
  stage.querySelector('.seen').innerHTML = dots(1, p.i + 1, 'seen');
  state.seen = p.i;
}

// A line through the last dozen stops to the sleigh; the route zigzags down each time zone, so the whole route
// would be a tangle. A hop across the 180° line starts a new segment instead of crossing the map.
function trailPath(i, sleigh) {
  var points = [];
  for (var k = Math.max(0, i - 12); k <= i; k++) points.push(mapXY(STOPS[k][2], STOPS[k][3]));
  points.push(sleigh);
  return points.map(function (p, k) {
    var jump = k === 0 || Math.abs(p[0] - points[k - 1][0]) > 180;
    return (jump ? 'M' : 'L') + p[0].toFixed(2) + ' ' + p[1].toFixed(2);
  }).join('');
}

function bannerHtml(b) {
  if (!b) return '';
  return '<div class="banner ' + b[5].toLowerCase().replace(' ', '-') + '">' + (b[2] ? '<span class="e">' + esc(b[2]) + '</span>' : '') + '<span>' + esc(b[3]) +
    (b[4] ? '<br><small>' + esc(b[4]) + '</small>' : '') + '</span></div>';
}

function start() {
  var options = {};
  try { options = JSON.parse(decodeURIComponent(location.hash.slice(1) || '%7B%7D')); } catch (e) {}
  var plan = [];
  try { plan = JSON.parse(options.bannerPlan || '[]'); } catch (e) {}
  var preview = previewNow(options, Date.now()) !== null;
  // Numbers and titles font, from the Look setting; the CSS maps each to a system font family.
  document.body.classList.add('font-' + (FONTS.indexOf(options.font) >= 0 ? options.font : 'Storybook').toLowerCase());
  var stage = document.getElementById('stage'), banner = document.getElementById('banner');
  var lastMinute = -1, lastKey = '', live = null, shownBanner = null;

  function now() { var t = Date.now(); return preview ? previewNow(options, t) : t; }

  function tick() {
    if (document.hidden) return; // the screen is off: nothing to draw
    var t = now(), minute = Math.floor(t / 60e3);
    var b = bannerAt(plan, t), sleeping = !!b && b[5] === 'Sleep';
    if (b !== shownBanner) {
      shownBanner = b;
      banner.innerHTML = bannerHtml(b);
      // Sleep turns everything down and holds still, so the screen doesn't keep anyone awake.
      document.body.classList.toggle('sleep', sleeping);
    }
    if (live && !sleeping) updateLive(stage, live, t, options.countdownSeconds);
    // Through Sleep too, at minute steps, so "Santa has been!" shows once he has, even under the dimmed screen.
    updateCountdowns(stage, t, options.countdownSeconds && !sleeping);
    if (minute === lastMinute) return;
    lastMinute = minute;
    var s = phaseAt(t), key = s.phase + '|' + s.day + '|' + s.sleeps + '|' + s.takeoff;
    // Rebuild only when the phase or day changes, so today's door animates once and the snow never restarts.
    if (key !== lastKey) {
      lastKey = key;
      stage.innerHTML = view(s, t, options) + garlandHtml(1280, 'l') + garlandHtml(800, 'p') + (preview ? '<div class="preview">Preview</div>' : '');
      live = s.phase === 'live' ? { takeoff: s.takeoff, seen: -1 } : null;
      // Any bars around the stage take the weather's sky too; the map screens keep the night.
      document.body.setAttribute('data-sky', s.phase === 'live' || s.phase === 'home' ? '' : options.weather || '');
      if (live) updateLive(stage, live, t, options.countdownSeconds);
    }
  }

  // Two layouts, as Advent.Layout: 1280 × 800 for landscape and square screens, 800 × 1280 for portrait.
  function fit() {
    var w = document.documentElement.clientWidth, h = document.documentElement.clientHeight, portrait = h > w;
    var scale = portrait ? Math.min(w / 800, h / 1280) : Math.min(w / 1280, h / 800);
    [stage, banner].forEach(function (el) {
      el.className = portrait ? 'portrait' : '';
      el.style.transform = 'translate(-50%, -50%) scale(' + scale + ')';
    });
  }

  addEventListener('resize', fit);
  document.addEventListener('visibilitychange', function () {
    document.body.classList.toggle('paused', document.hidden);
    if (!document.hidden) tick();
  });
  fit();
  tick();
  setInterval(tick, 1000);
}

if (typeof module === 'object' && module.exports) {
  module.exports = { takeoff: takeoff, phaseAt: phaseAt, positionAt: positionAt, trailPath: trailPath, previewNow: previewNow, bannerAt: bannerAt,
    countdown: countdown, arrivalHere: arrivalHere, countdownText: countdownText, updateCountdowns: updateCountdowns, esc: esc, stars: stars, pines: pines, CLOUDS: CLOUDS, WEATHERS: WEATHERS, garlandHtml: garlandHtml, doorColor: doorColor, FONTS: FONTS, view: view, bannerHtml: bannerHtml, mapXY: mapXY, DAYS: DAYS, ORDER: ORDER, FLIGHT: FLIGHT, STOPS: STOPS };
} else {
  start();
}
