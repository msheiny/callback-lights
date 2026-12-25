// Main.qml: quiet hours, alarms, music names, the pages in turn and the weather.
const test = require('node:test'), assert = require('node:assert/strict');
const { sliceQml, clockAt } = require('./support/qml');

const main = (names, stubs) => sliceQml('helper/front/Main.qml', names, stubs);
const timer = () => ({ runs: 0, stops: 0, restart() { this.runs++; }, stop() { this.stops++; } });

test('hush follows the quiet hours and do not disturb', () => {
  const hush = (hour, quiet, disturb = false) =>
    main(['hush'], { Date: clockAt(2026, 5, 1, hour, 30), quiet: { value: quiet }, disturb: { value: disturb } }).hush();
  assert.deepEqual([22, 23, 0, 6, 7].map(h => hush(h, '23-7')), [false, true, true, true, false]);
  assert.deepEqual([8, 9, 16, 17].map(h => hush(h, '9-17')), [false, true, true, false]);
  assert.equal(hush(3, 'none'), false);
  assert.equal(hush(3, ''), false);
  assert.equal(hush(12, 'none', true), true);
});

test('text joins what a player gives as a list', () => {
  const { text } = main(['text']);
  assert.deepEqual([text(undefined), text(null), text('a'), text(['a', 'b']), text(7), text([])], ['', '', 'a', 'a, b', '7', '']);
});

test('start is at the music, unless something unseen came', () => {
  const start = (music, when, seen) => main(['start'], { music, news: when ? [{ when }] : [], seen }).start();
  assert.deepEqual([start(false, 5, 0), start(true, 0, 0), start(true, 5, 4), start(true, 5, 5)], [0, 0, 1, 0]);
});

test('turn goes round the pages', () => {
  const s = main(['turn', 'pageId'], { index: 0, pages: [{ source: 'a' }, { source: 'b', id: 'B' }, { source: 'c' }] });
  s.turn(-1);
  assert.equal(s.index, 2);
  s.turn(1);
  assert.equal(s.index, 0);
  s.index = 9;
  s.turn(1);
  assert.equal(s.index, 0, 'past the end counts as the last');
  assert.deepEqual([s.pageId(0), s.pageId(1), s.pageId(9)], ['a', 'B', 'c']);
});

// ---------- alarm ----------

test('day and alarmAt describe an alarm', () => {
  const s = main(['day', 'alarmAt']), d = new Date(2026, 11, 22, 7, 5);
  assert.equal(s.day(d), 'TUE 22');
  assert.equal(s.day(new Date(2026, 11, 27)), 'SUN 27');
  assert.deepEqual(s.alarmAt(d, 'TUE 22', false), { source: 'DotsAlarm.qml', hour: 7, minute: 5, below: 'TUE 22', rings: false });
});

test('pick takes the first clock alarm', () => {
  const seconds = (...local) => new Date(...local).getTime() / 1000;
  const s = main(['pick', 'day', 'alarmAt'], {
    nextAlarm: null, types: { 1: 'clock', 2: 'clock', 3: 'countdown' },
    waiting: { 1: seconds(2026, 11, 23, 8), 2: seconds(2026, 11, 22, 7, 30), 3: seconds(2026, 11, 22, 6), 4: seconds(2026, 11, 22, 5) },
  });
  s.pick();
  assert.deepEqual(s.nextAlarm, { source: 'DotsAlarm.qml', hour: 7, minute: 30, below: 'TUE 22', rings: false });
  s.waiting = { 3: 1 };
  s.pick();
  assert.equal(s.nextAlarm, null);
});

test('snoozed takes only a new time more than 20 s ahead', () => {
  const Date = clockAt(2026, 11, 22, 7), now = Date.now() / 1000;
  const run = (at, more) => {
    const s = main(['snoozed', 'alarmAt'], { Date, alarmState: 1, asked: true, alarmPage: null, snoozedAt: 0, lit: true, light() { }, done: timer(), ...more });
    s.snoozed(at);
    return s;
  };
  const s = run(now + 300);
  assert.equal(s.alarmState, 2);
  assert.deepEqual(s.alarmPage, { source: 'DotsAlarm.qml', hour: 7, minute: 5, below: 'SNOOZE', rings: false });
  assert.equal(run(now + 20).alarmState, 1);
  assert.equal(run(undefined).alarmState, 1);
  assert.equal(run(now + 300, { asked: false }).alarmState, 1);
});

// ---------- weather ----------

const ZAGREB = 'Zagreb|45.81|15.98', OSLO = 'Oslo|59.91|10.75';
const NOON = 1782043200;                                // 2026-06-21 12:00 UTC, in seconds; the answers count in these too
const midnight = NOON - 12 * 3600, day = 86400;
const answer = more => ({
  start: midnight, temp: Array.from({ length: 72 }, (_, i) => i + 0.4), code: Array(72).fill(3), light: Array.from({ length: 72 }, (_, i) => i % 24 > 5 ? 1 : 0),
  days: [midnight, midnight + day, midnight + 2 * day], high: [20.5, 21.5, 22.5], low: [9.4, 10.4, 11.4], ...more,
});
const forecaster = (stored, seconds, more) => main(['told', 'look'], {
  Date: clockAt(seconds * 1000), unit: 'celsius', forecast: { value: typeof stored === 'string' ? stored : JSON.stringify(stored) },
  places: [ZAGREB, OSLO], weather: [], toWeather() { }, ...more,
});

test('told gives an answer only in the unit chosen', () => {
  const stored = { unit: 'celsius', asked: 1, at: {} };
  assert.deepEqual(forecaster(stored, NOON).told(), stored);
  assert.equal(forecaster(stored, NOON, { unit: 'fahrenheit' }).told(), null);
  assert.equal(forecaster('', NOON).told(), null);
  assert.equal(forecaster({ unit: 'celsius' }, NOON).told(), null);
});

test('look finds this hour and this day', () => {
  const look = seconds => { const s = forecaster({ unit: 'celsius', at: { [ZAGREB]: answer() } }, seconds); s.look(); return s.weather; };
  assert.deepEqual(look(NOON), [{ place: ZAGREB, city: 'Zagreb', now: 12, code: 3, day: true, high: 21, low: 9 }]);
  assert.deepEqual(look(midnight + day + 3 * 3600), [{ place: ZAGREB, city: 'Zagreb', now: 27, code: 3, day: false, high: 22, low: 10 }]);
  assert.equal(look(midnight + day - 1)[0].high, 21);
  assert.equal(look(midnight + day)[0].high, 22);
  assert.equal(look(midnight + 3 * day - 1)[0].now, 71);
  assert.deepEqual(look(midnight + 3 * day), [], 'the answer has run out');
  assert.deepEqual(look(midnight - 1), [], 'it has not begun');
});

test('look keeps the order of the places and the same list when nothing changed', () => {
  const s = forecaster({ unit: 'celsius', at: { [OSLO]: answer(), [ZAGREB]: answer() } }, NOON);
  s.look();
  assert.deepEqual(s.weather.map(w => w.city), ['Zagreb', 'Oslo']);
  const before = s.weather;
  s.look();
  assert.equal(s.weather, before);
});

function asker(places, more) {
  const sent = [];
  class XMLHttpRequest {
    static DONE = 4;
    open(method, url) { this.method = method; this.url = url; }
    send() { sent.push(this); }
    reply(text) { this.readyState = 4; this.responseText = text; this.onreadystatechange(); }
  }
  const s = main(['ask', 'told'], { Date: clockAt(NOON * 1000), XMLHttpRequest, places, unit: 'celsius', forecast: { value: '' }, request: null, tries: 0, late: timer(), again: timer(), ...more });
  return { s, sent };
}
const reply = temp => ({ hourly: { time: [midnight], temperature_2m: [temp], weather_code: [61], is_day: [1] }, daily: { time: [midnight], temperature_2m_max: [9], temperature_2m_min: [5] } });

test('ask tells the service the places and nothing else', () => {
  const { s, sent } = asker([ZAGREB, OSLO]);
  s.ask();
  assert.equal(sent.length, 1);
  assert.equal(sent[0].method, 'GET');
  const url = new URL(sent[0].url);
  assert.equal(url.origin + url.pathname, 'https://api.open-meteo.com/v1/forecast');
  assert.deepEqual(Object.fromEntries(url.searchParams), {
    latitude: '45.81,59.91', longitude: '15.98,10.75', hourly: 'temperature_2m,weather_code,is_day', daily: 'temperature_2m_max,temperature_2m_min',
    timeformat: 'unixtime', timezone: 'auto', forecast_days: '3', temperature_unit: 'celsius',
  });
  s.ask();
  assert.equal(sent.length, 1, 'one question at a time');
});

test('ask keeps the answer for each place, also a single one', () => {
  const kept = (start, temp) => ({ start, temp: [temp], code: [61], light: [1], days: [start], high: [9], low: [5] });
  const two = asker([ZAGREB, OSLO]);
  two.s.ask();
  two.sent[0].reply(JSON.stringify([reply(1), reply(2)]));
  assert.deepEqual(JSON.parse(two.s.forecast.value), { unit: 'celsius', asked: NOON, at: { [ZAGREB]: kept(midnight, 1), [OSLO]: kept(midnight, 2) } });
  assert.equal(two.s.request, null);
  const one = asker([ZAGREB]);
  one.s.ask();
  one.sent[0].reply(JSON.stringify(reply(3)));
  assert.deepEqual(JSON.parse(one.s.forecast.value).at, { [ZAGREB]: kept(midnight, 3) });
});

test('ask tries again after a bad answer and drops one that is too late', () => {
  const { s, sent } = asker([ZAGREB]);
  s.ask();
  sent[0].reply('');
  assert.deepEqual([s.forecast.value, s.again.runs, s.request], ['', 1, null]);
  s.ask();
  s.request = null;
  sent[1].reply(JSON.stringify(reply(1)));
  assert.equal(s.forecast.value, '');
});

test('ask waits an hour, asks at once for a new place, and gives up after three', () => {
  const asks = (places, age, more) => {
    const { s, sent } = asker(places, { forecast: { value: JSON.stringify({ unit: 'celsius', asked: NOON - age, at: { [ZAGREB]: answer() } }) }, ...more });
    s.ask();
    return sent.length;
  };
  assert.equal(asks([ZAGREB], 3599), 0);
  assert.equal(asks([ZAGREB], 3600), 1);
  assert.equal(asks([ZAGREB], -60), 1, 'the clock was set back');
  assert.equal(asks([ZAGREB, OSLO], 10), 1);
  assert.equal(asks([], 9999), 0);
  assert.equal(asks([ZAGREB], 9999, { tries: 3 }), 0);
});

test('toWeather turns to the city chosen, for 12 seconds', () => {
  const at = (waited, more) => {
    const s = main(['toWeather'], { Date: clockAt(NOON * 1000), first: NOON * 1000 - waited, shut: true, lit: true, greeting: false, index: 0,
      place: { value: OSLO }, pages: [{ source: 'Dots.qml' }, { id: 'weather ' + ZAGREB }, { id: 'weather ' + OSLO }], ...more });
    s.toWeather();
    return [s.index, s.first === 0];
  };
  assert.deepEqual(at(12000), [2, false]);
  assert.deepEqual(at(12001), [0, true]);
  assert.deepEqual(at(0, { lit: false }), [0, false]);
});

// ---------- Network.qml ----------

test('Wi-Fi arcs go down only when the signal is clearly less', () => {
  const s = sliceQml('helper/front/Network.qml', ['take'], { arcs: 0 });
  const arcs = [49, 50, 47, 46, 54, 55, 52, 51, 46].map(v => { s.take(v); return s.arcs; });
  assert.deepEqual(arcs, [1, 2, 2, 1, 2, 3, 3, 2, 1]);
});
