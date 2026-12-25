// Main.qml: what a notice is, whose, how many, and the list made of them.
const test = require('node:test'), assert = require('node:assert/strict'), crypto = require('node:crypto');
const { sliceQml, clockAt } = require('./support/qml');
const { loadDraw } = require('./support/draw');

const KINDS = ['calling', 'buttons', 'known', 'wrote', 'person', 'sms', 'aside', 'wanted', 'tint'];
const NOTICE = { app: '', kind: '', who: '', body: '', origin: '', feel: '', rank: 100, fixed: false, items: 0, acts: undefined, alarm: false, stamp: undefined, n: null };
const notice = more => ({ ...NOTICE, ...more });
const whatsapp = more => notice({ app: 'WhatsApp', origin: 'com.whatsapp', ...more });
const acts = (...names) => names.map(name => ({ name: 'x', displayName: name }));
const timer = () => ({ runs: 0, restart() { this.runs++; }, stop() { } });

const main = sliceQml('helper/front/Main.qml', KINDS, { all: true, apps: { value: 'all' } });

test('tint knows the apps by a part of their name', () => {
  const colours = { 'WhatsApp Business': '#22c55e', Signal: '#3a76f0', Viber: '#7c3aed', Telegram: '#0ea5e9', Messages: '#3b82f6', Poruke: '#3b82f6', Gmail: '#eab308', Sport: '#a8a8a8' };
  for (const [app, colour] of Object.entries(colours)) assert.equal(main.tint(notice({ app })), colour, app);
  assert.equal(main.tint(notice({ app: 'Sport', feel: 'sms' })), '#3b82f6');
});

test('sms is only what the phone itself marks', () => {
  assert.equal(main.sms(notice({ feel: 'sms_exists' })), true);
  assert.equal(main.sms(notice({ kind: 'x-nemo.messaging.sms' })), true);
  assert.equal(main.sms(notice({ kind: 'x-nemo.messaging.error' })), false);
  assert.equal(main.sms(notice({ feel: 'sms', origin: 'com.app' })), false);
});

test('person is a known app or a message, not mail', () => {
  assert.equal(main.person(whatsapp()), true);
  assert.equal(main.person(notice({ app: 'Sport', kind: 'im.received' })), true);
  assert.equal(main.person(notice({ app: 'Gmail' })), false);
  assert.equal(main.person(notice({ app: 'Sport' })), false);
});

test('aside is what Android keeps silent or fixed', () => {
  assert.equal(main.aside(whatsapp({ rank: 75 })), false);
  assert.equal(main.aside(whatsapp({ rank: 74 })), true);
  assert.equal(main.aside(whatsapp({ fixed: true })), true);
  assert.equal(main.aside(whatsapp({ kind: 'progress' })), true);
  assert.equal(main.aside(notice({ rank: 0, fixed: true })), false, 'the phone itself');
});

test('wanted follows the apps chosen', () => {
  assert.equal(main.wanted(whatsapp(), false), true);
  const some = sliceQml('helper/front/Main.qml', KINDS, { all: false, apps: { value: 'com.whatsapp @sms' } });
  assert.equal(some.wanted(whatsapp(), false), true);
  assert.equal(some.wanted(whatsapp({ origin: 'com.whats' }), false), false);
  assert.equal(some.wanted(notice({ feel: 'sms' }), false), true);
  assert.equal(some.wanted(notice(), true), false);
  assert.equal(some.wanted(notice({ app: 'Other' }), false), false);
});

test('buttons leaves out the ones that every notice has', () => {
  const o = notice({ acts: [{ name: 'default' }, { name: 'app' }, { name: 'dismiss' }, { name: 'a', displayName: 'Answer' }, { name: 'b' }, {}] });
  assert.deepEqual(main.buttons(o), ['Answer', 'b', '?']);
  assert.deepEqual(main.buttons(notice()), []);
});

test('calling: missed calls are 3', () => {
  for (const o of [
    notice({ kind: 'x-nemo.call.missed' }), notice({ kind: 'missed_call', origin: 'com.app' }), notice({ feel: 'call_missed' }),
    whatsapp({ body: 'Missed voice call' }), whatsapp({ body: '2 missed calls' }), whatsapp({ body: 'Propušteni poziv' }),
    whatsapp({ kind: 'im.received', body: 'Missed video call' }), whatsapp({ kind: 'im.received', body: '3 propuštena poziva' }),
  ]) assert.equal(main.calling(o), 3, JSON.stringify(o));
});

test('calling: a call that rings is 1', () => {
  for (const o of [
    whatsapp({ body: 'Incoming voice call' }), whatsapp({ body: 'Dolazni poziv' }), whatsapp({ body: 'Mia', acts: acts('Decline', 'Answer') }),
    notice({ app: 'Other', origin: 'com.app', kind: 'call', body: 'llamada', acts: acts('Rechazar', 'Contestar') }),
  ]) assert.equal(main.calling(o), 1, JSON.stringify(o));
});

test('calling: a call being talked is 2', () => {
  for (const o of [
    whatsapp({ body: 'Ongoing voice call' }), whatsapp({ body: 'Calling…' }), whatsapp({ body: 'Ringing…' }), whatsapp({ body: 'Poziv u tijeku' }),
    notice({ app: 'Other', origin: 'com.app', kind: 'call', body: 'llamada', acts: acts('Colgar') }),
  ]) assert.equal(main.calling(o), 2, JSON.stringify(o));
});

test('calling: what somebody wrote is 0', () => {
  for (const o of [
    whatsapp({ kind: 'im.received', body: 'Incoming call' }), whatsapp({ kind: 'im.received', body: 'I missed your call' }),
    whatsapp({ body: 'See you at 8' }), notice({ app: 'Sport', body: 'Incoming call' }), notice({ feel: 'sms', body: 'Missed call' }),
    whatsapp({ body: 'Missed the bus today, so I will be quite a bit late for the call' }),
  ]) assert.equal(main.calling(o), 0, JSON.stringify(o));
});

test('words and stamp of a notice', () => {
  const s = sliceQml('helper/front/Main.qml', ['words', 'stamp']);
  assert.deepEqual([s.words({ body: 'a', previewBody: 'b' }), s.words({ previewBody: 'b' }), s.words({})], ['a', 'b', '']);
  assert.deepEqual([s.stamp({ timestamp: new Date(5000) }), s.stamp({})], [5000, 0]);
});

// ---------- how many ----------

const md5 = text => crypto.createHash('md5').update(text).digest('hex');
const counter = (stored = '') => sliceQml('helper/front/Main.qml', ['count', 'sinceWiped'], { Qt: { md5 }, wiped: { value: stored }, last: null, tally: {} });
const one = (when, words, more) => ({ id: 'mia', when, words, said: 0, own: false, ...more });

test('count: each change of the words is one more', () => {
  const s = counter();
  assert.equal(s.count([one(1, 'a')]), 1);
  assert.equal(s.count([one(1, 'a')]), 1, 'read again');
  assert.equal(s.count([one(2, 'b')]), 2);
  assert.equal(s.count([one(1, 'c')]), 2, 'older than the last');
  assert.equal(s.tally.mia.when, 1);
});

test('count: notices that come and go', () => {
  const s = counter();
  assert.equal(s.count([one(1, 'a'), one(2, 'b')]), 2);
  assert.equal(s.count([one(1, 'a'), one(2, 'b'), one(3, 'c')]), 3);
  assert.equal(s.count([one(3, 'c')]), 1);
});

test('count: the phone\'s own number is right as it is', () => {
  const s = counter();
  assert.equal(s.count([one(1, 'a', { said: 4, own: true })]), 4);
  assert.equal(s.count([one(2, 'b', { said: 1, own: true })]), 1);
  assert.equal(s.wiped.value, '');
});

test('count: the number an app says goes on after a wipe, but is counted from there', () => {
  const s = counter();
  assert.equal(s.count([one(1, 'a', { said: 3 })]), 3);
  s.tally = {};                                         // wiped away
  assert.equal(s.count([one(2, 'b', { said: 4 })]), 1);
  assert.equal(s.count([one(3, 'c', { said: 5 })]), 2);
  s.tally = {};
  assert.equal(s.count([one(4, 'd', { said: 2 })]), 2, 'lower: they were read');
  assert.deepEqual(JSON.parse(s.wiped.value), { [md5('mia')]: [2, 0] });
});

test('sinceWiped: the numbers are kept over a restart', () => {
  const s = counter(JSON.stringify({ [md5('mia')]: [3, 0] }));
  assert.equal(s.sinceWiped('mia', 5, {}), 2);
  assert.deepEqual(JSON.parse(s.wiped.value), { [md5('mia')]: [5, 3] });
  assert.equal(counter(JSON.stringify({ [md5('mia')]: 3 })).sinceWiped('mia', 5, {}), 2, 'a bare number');
  assert.equal(counter('not JSON').sinceWiped('mia', 5, {}), 5);
});

test('sinceWiped: the oldest of more than 60 is dropped', () => {
  const s = counter();
  for (let i = 0; i < 61; i++) s.sinceWiped(`p${i}`, 1, {});
  const kept = Object.keys(JSON.parse(s.wiped.value));
  assert.equal(kept.length, 60);
  assert.ok(!kept.includes(md5('p0')));
  assert.ok(kept.includes(md5('p60')));
});

test('forget waits three seconds for a notice to come back', () => {
  const Date = clockAt(2026, 11, 22, 12), t0 = Date.now(), sweep = timer();
  const s = sliceQml('helper/front/Main.qml', ['forget'], { Date, sweep, tally: { here: {}, gone: {}, said: { base: 0 } } });
  s.forget({ here: [] });
  assert.deepEqual(s.tally, { here: {}, gone: { gone: t0 } });
  assert.equal(sweep.runs, 1);
  Date.at(t0 + 3000);
  s.forget({ here: [] });
  assert.ok(s.tally.gone);
  Date.at(t0 + 3001);
  s.forget({ here: [] });
  assert.deepEqual(s.tally, { here: {} });
  assert.equal(sweep.runs, 2);
});

// ---------- the list ----------

test('byApp makes one entry for an app, without names', () => {
  const s = sliceQml('helper/front/Main.qml', ['byApp'], { D: loadDraw() });
  const entry = (app, source, when, count, more) => ({ id: app + when, app, source, sms: false, person: true, tint: '#1', when, count, all: [{ when }], who: 'secret', ...more });
  const out = s.byApp([
    entry('WhatsApp', 'DotsMessage.qml', 5, 2), entry('Phone', 'DotsMissed.qml', 7, 1), entry('WhatsApp', 'DotsMessage.qml', 9, 1),
    entry('Sport', 'DotsMessage.qml', 1, 4), entry('Messages', 'DotsMessage.qml', 2, 1, { sms: true }),
  ]);
  assert.deepEqual(out.map(a => [a.app, a.who, a.count, a.when]), [
    ['WhatsApp', 'New messages', 3, 9], ['Phone', 'Missed call', 1, 7], ['Sport', 'Sport', 4, 1], ['Messages', 'New message', 1, 2],
  ]);
  assert.deepEqual(out[0].all, [{ when: 9 }, { when: 5 }]);
  assert.equal(out[0].id, 'app\u0001DotsMessage.qml\u0001WhatsApp');
});

function collector(list, more) {
  const calls = [];
  const s = sliceQml('helper/front/Main.qml', [...KINDS, 'collect', 'count', 'sinceWiped', 'forget', 'byApp'], {
    all: true, apps: { value: 'all' }, notes: { get count() { return list.length; }, objectAt: i => list[i] },
    Qt: { md5 }, wiped: { value: '' }, last: null, tally: {}, sweep: timer(), D: loadDraw(), Date: clockAt(2026, 11, 22, 12),
    nameless: false, news: [], callDone: '', appCall: null, first: 1, index: 3, music: false,
    drop: () => calls.push('drop'), check: () => calls.push('check'), greet: () => calls.push('greet'), ...more,
  });
  return { s, calls };
}

test('collect groups by app and person, newest first, and greets something new', () => {
  const list = [
    whatsapp({ who: 'Mia', body: 'a', stamp: new Date(1000) }), whatsapp({ who: 'Mia', body: 'b', stamp: new Date(3000) }),
    whatsapp({ who: 'Family (3 messages): Ana', body: 'c', stamp: new Date(2000) }), notice({ who: 'Marko', kind: 'x-nemo.call.missed', stamp: new Date(4000) }),
    notice({ who: 'Alarm', alarm: true }), notice(), whatsapp({ who: 'Backup', body: 'x', rank: 25 }),
    notice({ who: 'Call recorded', kind: 'x-jolla.voicecall.callrecordings' }),
  ];
  const { s, calls } = collector(list);
  s.collect();
  assert.deepEqual(s.news.map(e => [e.source, e.who, e.count, e.when, e.person]), [
    ['DotsMissed.qml', 'Marko', 1, 4000, true], ['DotsMessage.qml', 'Mia', 2, 3000, true], ['DotsMessage.qml', 'Family: Ana', 3, 2000, true],
  ]);
  assert.deepEqual(calls, ['drop', 'greet']);
  assert.deepEqual([s.index, s.first], [0, 0]);
  calls.length = 0;
  s.collect();
  assert.deepEqual(calls, ['check'], 'nothing new');
});

test('collect: something new comes after the music', () => {
  const { s } = collector([whatsapp({ who: 'Mia', stamp: new Date(1000) })], { music: true });
  s.collect();
  assert.equal(s.index, 1);
});

test('collect: a ringing app is a call, not news, until it rang too long', () => {
  const list = [whatsapp({ who: 'Mia', body: 'Incoming voice call', stamp: new Date(1000) })], id = 'call\u0001WhatsApp\u0001Mia';
  const { s } = collector(list);
  s.collect();
  assert.deepEqual(s.appCall, { who: 'Mia', app: 'WhatsApp', id });
  assert.deepEqual(s.news, []);
  s.callDone = id;
  s.collect();
  assert.equal(s.appCall, null);
  assert.equal(s.callDone, '');
});

test('collect: without names the news are put together by app', () => {
  const list = [whatsapp({ who: 'Mia', stamp: new Date(1000) }), whatsapp({ who: 'Ana', stamp: new Date(2000) })];
  const { s } = collector(list, { nameless: true });
  s.collect();
  assert.deepEqual(s.news.map(e => [e.who, e.count, e.when]), [['New messages', 2, 2000]]);
});

test('check drops the question when the notice asked about changes', () => {
  const was = [{ when: 1, words: 'a' }];
  const run = (now, more) => {
    let dropped = 0;
    const s = sliceQml('helper/front/Main.qml', ['check'], {
      clearing: { id: 'mia', all: was }, cleared: false, asking: true, removing: false, stuck: timer(), sign: timer(), drop: () => dropped++, ...more });
    s.check(now ? { mia: now } : {});
    return { dropped, cleared: s.cleared, removing: s.removing, sign: s.sign.runs };
  };
  assert.equal(run([{ when: 1, words: 'a' }]).dropped, 0);
  assert.equal(run([{ when: 1, words: 'b' }]).dropped, 1);
  assert.equal(run([{ when: 2, words: 'a' }]).dropped, 1);
  assert.equal(run([...was, ...was]).dropped, 1);
  assert.equal(run(null).dropped, 1);
  assert.equal(run(null, { asking: false }).dropped, 0);
  assert.deepEqual(run(null, { removing: true }), { dropped: 0, cleared: true, removing: false, sign: 1 });
  assert.deepEqual(run(was, { removing: true }), { dropped: 0, cleared: false, removing: true, sign: 0 });
});
