// The light behind the number keys.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const DIM = '/run/callback-lights-dim', KEPT = '/var/lib/callback-lights/keypad-light';
const MCE = 'dbus-send --system --print-reply --dest=com.nokia.mce /com/nokia/mce/request com.nokia.mce.request.', KEY = 'string:/system/osso/dsm/keypadbacklight/enabled';
const set = b => `${MCE}set_config ${KEY} variant:boolean:${b}`, get = `${MCE}get_config ${KEY}`;
const START = 'systemctl start callback-lights-dim', STOP = 'systemctl stop callback-lights-dim', ACTIVE = 'systemctl -q is-active callback-lights-dim', CAN = 'callback-lights-keys dim';

eachShell('keypad', shell => {
  function phone(t, { chosen, told, kept } = {}) {
    const p = new Phone(t, shell); p.told('helper', '9.9.9');
    if (chosen) p.save('keypad-light', chosen);
    if (told) p.told('keypad-light', told);
    if (kept) p.write(KEPT, kept + '\n');
    return p;
  }
  const check = (name, options, expected) => test(name, async t => {
    const p = phone(t, options); if (options.answer) p.answer(...options.answer);
    const r = await p.call('keypad; echo $?');
    assert.deepEqual({ calls: r.calls, moved: r.moved, dim: p.read(DIM), kept: p.read(KEPT), code: Number(r.out) }, { dim: null, kept: null, code: 0, moved: [], ...expected });
  });

  check('nothing chosen', { kept: '40' }, { calls: [STOP] });
  check('not a level', { chosen: '100 1', kept: '40' }, { calls: [STOP] });
  check('a percentage, chosen just now', { chosen: '40 7' }, { calls: [CAN, START, set(true)], moved: ['keypad-light=40 7'], dim: '40 show 1000\n', kept: '40\n' });
  check('a percentage, after a restart', { chosen: '40 7', told: '40 7', kept: '40' }, { calls: [CAN, START], moved: ['keypad-light=40 7'], dim: '40\n', kept: '40\n' });
  check('another percentage replaces the one kept', { chosen: '5 8', told: '40 7', kept: '40' }, { calls: [CAN, START, set(true)], moved: ['keypad-light=5 8'], dim: '5 show 1000\n', kept: '5\n' });
  check('a percentage the phone cannot do', { chosen: '40 7', answer: ['callback-lights-keys', { code: 1 }] }, { calls: [CAN], moved: ['keypad-light=no 40 7'] });
  check('full, chosen just now', { chosen: 'full 7', kept: '40' }, { calls: [START, set(true)], moved: ['keypad-light=full 7'], dim: '100 show 1000\n' });
  check('full, after a restart', { chosen: 'full 7', told: 'full 7' }, { calls: [STOP], moved: ['keypad-light=full 7'] });
  check('off, chosen just now', { chosen: 'off 7', kept: '40' }, { calls: [CAN, START, set(false)], moved: ['keypad-light=off 7'], dim: '0\n' });
  check('off, on a phone that cannot keep it dark', { chosen: 'off 7', answer: ['callback-lights-keys', { code: 1 }] }, { calls: [CAN, set(false), STOP], moved: ['keypad-light=off 7'] });
  check('off, after a restart', { chosen: 'off 7', told: 'off 7' }, { calls: [CAN, get, START], moved: ['keypad-light=off 7'], dim: '0\n' });
  check("off, but on again in the phone's settings", { chosen: 'off 7', told: 'off 7', answer: [MCE + 'get_config', { out: '   variant       boolean true\n' }] },
    { calls: [CAN, get, STOP], moved: ['keypad-light=off 7'] });
  check('the phone refuses: tried again later', { chosen: '40 7', answer: [MCE + 'set_config', { code: 1 }] }, { calls: [CAN, START, set(true)], dim: '40 show 1000\n', code: 1 });
  check('only plain letters and digits are used', { chosen: '40 7;$(x)\n' }, { calls: [CAN, START, set(true)], moved: ['keypad-light=40 7x'], dim: '40 show 1000\n', kept: '40\n' });

  const locked = (name, options, expected) => test('before /home is open: ' + name, async t => {
    const p = phone(t, options); p.remove('/home/.appsupport'); if (options.answer) p.answer(...options.answer);
    const r = await p.call('keypad; echo $?');
    assert.deepEqual([r.calls, p.read(DIM), r.moved, r.out], [...expected, [], '1\n']);
  });
  locked('as bright as before', { kept: '40' }, [[ACTIVE, CAN, START], '40\n']);
  locked('already on', { kept: '40', answer: [ACTIVE, {}] }, [[ACTIVE], null]);
  locked('nothing kept', {}, [[], null]);
  locked('something else kept', { kept: 'x' }, [[], null]);

  const flip = (name, value, options, expected) => test('switch: ' + name, async t => {
    const p = phone(t, options); if (options.answer) p.answer(...options.answer);
    const r = await p.call(`keypad_switch '${value}'`);
    assert.deepEqual([r.calls, r.moved, p.read(DIM)], expected);
  });
  flip('on, after Off in the app', 'variant boolean true', { chosen: 'off 7' }, [[STOP], ['keypad-switch=on'], null]);
  flip('off, after Off in the app', 'variant boolean false', { chosen: 'off 7' }, [[ACTIVE, CAN, START], ['keypad-switch=off'], '0\n']);
  flip('off, and kept dark already', 'variant boolean false', { chosen: 'off 7', answer: [ACTIVE, {}] }, [[ACTIVE], ['keypad-switch=off'], null]);
  flip('off, on a phone that cannot keep it dark', 'variant boolean false', { chosen: 'off 7', answer: ['callback-lights-keys', { code: 1 }] }, [[ACTIVE, CAN], ['keypad-switch=off'], null]);
  flip('with a percentage in the app', 'variant boolean false', { chosen: '40 7' }, [[], ['keypad-switch=off'], null]);
  flip('no answer from the phone', '', { chosen: 'off 7' }, [[], [], null]);
});
