// "parse" reads what dbus-monitor prints and tells the app about it.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const signal = (iface, member) => `signal time=1700000000.123456 sender=:1.23 -> destination=(null destination) serial=55 path=/a/b; interface=${iface}; member=${member}\n`;
const mce = member => signal('com.nokia.mce.signal', member);
const request = member => `method call time=1700000000.1 sender=:1.40 -> destination=com.nokia.mce serial=9 path=/com/nokia/mce/request; interface=com.nokia.mce.request; member=${member}\n`;
const string = s => `   string "${s}"\n`;
const entry = (k, v) => `      dict entry(\n         string "${k}"\n         variant             string "${v}"\n      )\n`;
const sms = (text, sender) => signal('org.ofono.MessageManager', 'IncomingMessage') + string(text) +
  '   array [\n' + entry('LocalSentTime', '2026-01-02T03:04:05+0100') + entry('SentTime', '2026-01-02T02:04:05+0000') + entry('Sender', sender) + '   ]\n';
const call = number => signal('org.ofono.VoiceCallManager', 'CallAdded') + '   object path "/ril_0/voicecall01"\n   array [\n' +
  entry('State', 'incoming') + entry('LineIdentification', number) + entry('Name', '12345') + '   ]\n';
const switched = value => mce('config_change_ind') + string('/system/osso/dsm/keypadbacklight/enabled') + `   variant       boolean ${value}\n`;
const routed = (...routes) => signal('org.nemomobile.Route.Manager', 'AudioRouteChanged') + routes.map(([n, type]) => string(n) + `   uint32 ${type}\n`).join('');

eachShell('parse', shell => {
  /** The events the app sees, in order, after the one with the version. */
  async function events(t, input, prepare = () => {}) {
    const p = new Phone(t, shell); p.told('helper', '1.0'); prepare(p);
    const r = await p.script(['parse'], input);
    assert.equal(r.err, ''); assert.equal(r.out, '');
    // Twice: an unknown version is told by itself, and then once more.
    assert.deepEqual(r.moved.splice(0, 2), ['helper=9.9.9', 'helper=9.9.9']);
    return { p, events: r.moved, calls: r.calls };
  }
  const check = (name, input, expected) => test(name, async t => assert.deepEqual((await events(t, input)).events, expected));

  check('nothing heard', '', []);
  check('the first word of a call, charger, battery and lock signal',
    mce('sig_call_state_ind') + string('ringing') + string('normal') + mce('sig_call_state_ind') + string('none') + string('normal') +
    mce('charger_state_ind') + string('on') + mce('battery_status_ind') + string('low') + mce('tklock_mode_ind') + string('unlocked'),
    ['call=ringing', 'call=none', 'charger=on', 'battery=low', 'lock=unlocked']);
  check('a missed call, by the light the phone shows for it',
    request('req_led_pattern_activate') + string('PatternCommunicationCall') + request('req_led_pattern_deactivate') + string('PatternCommunicationCall'),
    ['missed=on', 'missed=off']);
  check('other lights of the phone are ignored', request('req_led_pattern_activate') + string('PatternCommunicationIM') + request('req_led_pattern_deactivate') + string('PatternBatteryFull'), []);
  check('unknown signals are ignored', signal('some.Other', 'NameOwnerChanged') + string('ringing') + string(':1.5'), []);
  check('a string after another signal does not count for the one before', mce('sig_call_state_ind') + mce('something_else') + string('ringing'), []);

  check('an SMS: when it came and the number, never the text', sms('Hello there', '+31612345678'), ['sms=1700000000', 'sender=+31612345678']);
  check('a sender with a name stays out', sms('Your code is 1234', 'MyBank'), ['sms=1700000000']);
  check('an empty sender stays out', sms('x', ''), ['sms=1700000000']);
  check('two SMS', sms('a', '123') + sms('b', '456'), ['sms=1700000000', 'sender=123', 'sms=1700000000', 'sender=456']);
  check('an SMS of several lines', sms('one\ntwo "three"\n\nstring "four"', '+4412'), ['sms=1700000000', 'sender=+4412']);
  // Lines of the text are read as if dbus-monitor wrote them: an SMS can make up any event.
  check('an SMS whose text looks like a signal is taken for one', sms('x\nsignal member=sig_call_state_ind\nstring "ringing"', '+4412'),
    ['sms=1700000000', 'call=ringing']);

  check('a call: the last number is cleared, then the new one', call('+31201234567'), ['caller=', 'caller=+31201234567']);
  check('a hidden number stays out, and the name is no number', call(''), ['caller=']);
  check('a number in words stays out', call('anonymous'), ['caller=']);

  check('sound moved: only the active output', routed(['speaker', 134217729], ['earpiece', 1]), ['route=speaker']);
  check('sound moved: input alone does not count', routed(['microphone', 134217730]), []);
  check('Bluetooth sound can be used', routed(['bluetootha2dp', 33554577], ['speaker', 134217729]), ['bluetooth=yes', 'route=speaker']);
  check('Bluetooth sound is gone', routed(['bluetootha2dp', 145]), ['bluetooth=no']);
  check('Bluetooth sound is where sound goes', routed(['bluetootha2dp', 134217729 + 33554432 + 144]), ['route=bluetootha2dp', 'bluetooth=yes']);
  check('a type without a name is ignored', signal('org.nemomobile.Route.Manager', 'AudioRouteChanged') + '   uint32 134217729\n', []);

  test('off the charger: the counters are kept for the Battery page', async t => {
    const { p, events: e } = await events(t, mce('charger_state_ind') + string('off'), p => p.wakeups([['alarmtimer', 3], ['WLAN rx', 4]]));
    assert.deepEqual(e, ['charger=off']);
    assert.equal(p.read('/run/callback-lights-unplugged'), 'T 1700000000 M 5000000000 S 7 P 80\nW 3 alarmtimer\nW 4 WLAN rx\n');
  });

  test('on the charger: no counters', async t => {
    const { p } = await events(t, mce('charger_state_ind') + string('on'));
    assert.equal(p.read('/run/callback-lights-unplugged'), null);
  });

  test('Wi-Fi changed: the loop is asked to look again', async t => {
    const { p, events: e } = await events(t, signal('net.connman.Manager', 'PropertyChanged') + string('State') + '   variant       string "online"\n');
    assert.deepEqual(e, []);
    assert.equal(p.read('/run/callback-lights-wifi'), '');
  });

  test("the phone's keypad switch", async t => {
    const { events: e, calls } = await events(t, switched('true') + switched('false'));
    assert.deepEqual(e, ['keypad-switch=on', 'keypad-switch=off']);
    assert.deepEqual(calls, []);
  });

  test('another setting of the phone with text in it is no switch', async t => {
    const { events: e } = await events(t, mce('config_change_ind') + string('/a/b') + '   variant       string "true"\n');
    assert.deepEqual(e, []);
  });
});

eachShell('telling the app', shell => {
  test('without the app nothing is written', async t => {
    const p = new Phone(t, shell); p.remove(p.files);
    const r = await p.script(['parse'], mce('sig_call_state_ind') + string('ringing'));
    assert.deepEqual(r.moved, []); assert.equal(p.read(p.files + '/events/call'), null); assert.equal(r.code, 0);
  });

  test('not through a link instead of the folder', async t => {
    const p = new Phone(t, shell); p.write('/var/lib/other/keep', 'x');
    p.remove(p.files + '/events'); require('fs').symlinkSync(p.root + '/var/lib/other', p.root + p.files + '/events');
    const r = await p.call('tell call ringing; echo $?');
    assert.equal(r.out, '1\n'); assert.deepEqual(r.moved, []);
    assert.deepEqual(require('fs').readdirSync(p.root + '/var/lib/other'), ['keep']);
  });

  test('not through a link instead of the file', async t => {
    const p = new Phone(t, shell), fs = require('fs'), dir = p.root + p.files + '/events/'; p.write('/var/lib/victim', 'mine');
    for (const link of ['.call', 'call']) fs.symlinkSync(p.root + '/var/lib/victim', dir + link);
    await p.call('tell call ringing');
    assert.equal(p.read('/var/lib/victim'), 'mine'); assert.equal(p.read(p.files + '/events/call'), 'ringing\n');
    assert.ok(!fs.lstatSync(dir + 'call').isSymbolicLink());
    assert.deepEqual(fs.readdirSync(dir).sort(), ['call', 'helper']);
  });

  test('the version comes along only when the app does not have it', async t => {
    const p = new Phone(t, shell); p.told('helper', '9.9.9');
    assert.deepEqual((await p.call('tell lock locked')).moved, ['lock=locked']);
    p.told('helper', '1.0');
    assert.deepEqual((await p.call('tell lock locked')).moved, ['helper=9.9.9', 'lock=locked']);
  });
});
