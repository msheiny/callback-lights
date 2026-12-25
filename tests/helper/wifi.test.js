// IPv6 on Wi-Fi: "wifi" applies the choice, "wifi on" puts it back when the helper is removed.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const HOME = '/net/connman/service/wifi_0011_686f6d65_managed_psk', CAFE = '/net/connman/service/wifi_0011_63616665_managed_none';
const BASE = 'gdbus call --system --dest net.connman --object-path ';
const LIST = BASE + '/ --method net.connman.Manager.GetServices';
const get = s => `${BASE}${s} --method net.connman.Service.GetProperties`;
const set = (s, to) => `${BASE}${s} --method net.connman.Service.SetProperty IPv6.Configuration '<{'Method': <'${to}'>}>'`;

eachShell('wifi', shell => {
  function phone(t, choice, home, cafe) {
    const p = new Phone(t, shell); if (choice !== null) p.save('wifi-ipv6', choice);
    p.answer(LIST, { out: `([(objectpath '${HOME}', {'Type': <'wifi'>}), ('/net/connman/service/cellular_1', {}), ('${CAFE}', {})],)\n` });
    for (const [s, m] of [[HOME, home], [CAFE, cafe]]) p.answer(get(s), { out: `({'Type': <'wifi'>, 'IPv4.Configuration': <{'Method': <'dhcp'>}>, 'IPv6.Configuration': <{'Method': <'${m}'>}>},)\n` });
    return p;
  }

  test('off: networks on auto are switched, others are left alone', async t => {
    const p = phone(t, 'off\n', 'auto', 'manual'), r = await p.script(['wifi']);
    assert.deepEqual(r.calls, [LIST, get(HOME), set(HOME, 'off'), get(CAFE)]);
    assert.deepEqual(r.moved, ['helper=9.9.9', 'wifi=off']); assert.equal(r.code, 0);
  });
  test('on: networks that are off are switched', async t => {
    const r = await phone(t, 'on', 'auto', 'off').script(['wifi']);
    assert.deepEqual(r.calls, [LIST, get(HOME), get(CAFE), set(CAFE, 'auto')]);
    assert.deepEqual(r.moved, ['helper=9.9.9', 'wifi=on']);
  });
  test('without a choice nothing is touched', async t => {
    for (const choice of [null, '', 'maybe']) {
      const r = await phone(t, choice, 'auto', 'off').script(['wifi']);
      assert.deepEqual([r.calls, r.moved, r.code], [[], [], 0]);
    }
  });
  test('put back: after off, without telling the app', async t => {
    const r = await phone(t, 'off', 'off', 'auto').script(['wifi', 'on']);
    assert.deepEqual(r.calls, [LIST, get(HOME), set(HOME, 'auto'), get(CAFE)]); assert.deepEqual(r.moved, []);
  });
  test('put back: nothing to do after on', async t => {
    const r = await phone(t, 'on', 'off', 'off').script(['wifi', 'on']);
    assert.deepEqual([r.calls, r.moved, r.code], [[], [], 0]);
  });
  test('kick leaves a request that is there already', async t => {
    const p = new Phone(t, shell); p.write('/run/callback-lights-wifi', 'x');
    assert.equal((await p.call('kick')).code, 0); assert.equal(p.read('/run/callback-lights-wifi'), 'x');
  });
});
