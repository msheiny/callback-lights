// The Battery page: what the phone did since it was unplugged.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const START = '/run/callback-lights-unplugged', OUT = '/run/callback-lights-stats';
const line = s => 'battery-stats=' + s;

eachShell('stats', shell => {
  function phone(t, start) { const p = new Phone(t, shell); p.told('helper', '9.9.9'); p.battery('Discharging', 80); if (start) p.write(START, start); return p; }

  test('a line for the time, then one for each cause', async t => {
    const p = phone(t); p.wakeups([['alarmtimer', 3], ['ccci_fsm wake', 9]]);
    assert.equal((await p.call('snap')).out, 'T 1700000000 M 5000000000 S 7 P 80\nW 3 alarmtimer\nW 9 ccci_fsm wake\n');
  });
  test('without a start there is nothing to tell', async t => {
    const p = phone(t), r = await p.call('stats; echo $?'); assert.deepEqual([r.moved, r.out, p.read(OUT)], [[], '0\n', null]);
  });
  test('the difference, by kind', async t => {
    const p = phone(t, 'T 1699996400 M 2000000000 S 2 P 91\nW 1 alarmtimer\nW 10 WLAN rx lock\nW 5 ccci_fsm\nW 2 battery\nW 100 hall\n');
    p.wakeups([['alarmtimer', 4], ['WLAN rx lock', 30], ['ccci_fsm', 6], ['ccmni_md1', 2], ['battery', 7], ['mt6358-gauge', 1], ['hall', 100], ['keypad', 8], ['alarm-rtc', 1]]);
    const r = await p.call('stats'), told = 'since=3600 awake=3 sleeps=5 used=11 start=91 wifi=20 mobile=3 battery=6 alarm=4 other=8';
    assert.deepEqual([r.moved, r.err], [[line(told)], '']); assert.equal(p.read(OUT), told + '\n');
  });
  test('each kind by its names', async t => {
    const names = { wifi: ['WLAN', 'wlan0', 'Wlan', 'wifi', 'Wifi'], mobile: ['ccci', 'ccmni', 'modem', 'Modem', 'rild'],
      battery: ['auxadc', 'bat', 'Bat', 'gauge', 'charger', 'Charger', 'pmic'], alarm: ['alarm', 'rtc0'], other: ['hall', 'BAT', 'usb'] };
    const p = phone(t, 'T 1700000000 M 5000000000 S 7 P 80\n'); p.wakeups(Object.values(names).flat().map(n => [n, 1]));
    assert.deepEqual((await p.call('stats')).moved, [line('since=0 awake=0 sleeps=0 used=0 start=80 wifi=5 mobile=5 battery=7 alarm=2 other=3')]);
  });
  test('a counter that went back does not count', async t => {
    const p = phone(t, 'T 1700000000 M 5000000000 S 7 P 80\nW 9 hall\n'); p.wakeups([['hall', 2]]);
    assert.match((await p.call('stats')).moved[0], / other=0$/);
  });
  // Counters are told apart by name only: here nothing changed, but the first is compared with the second.
  test('two causes with one name are mixed up', async t => {
    const p = phone(t, 'T 1700000000 M 5000000000 S 7 P 80\nW 9 hall\nW 2 hall\n'); p.wakeups([['hall', 9], ['hall', 2]]);
    assert.match((await p.call('stats')).moved[0], / other=7$/);
  });
  test('fuller than at the start: counts from now', async t => {
    const p = phone(t, 'T 1699996400 M 2000000000 S 2 P 50\n'); p.wakeups([['hall', 9]]); const r = await p.call('stats');
    assert.deepEqual(r.moved, [line('since=0 awake=0 sleeps=0 used=0 start=80 wifi=0 mobile=0 battery=0 alarm=0 other=0')]);
    assert.equal(p.read(START), 'T 1700000000 M 5000000000 S 7 P 80\nW 9 hall\n');
  });
  test('charging, by what the battery says', async t => {
    // A charge that is paused ("Not charging") counts as unplugged.
    for (const [status, yes] of [['Charging', 'yes'], ['Full', 'yes'], ['Discharging', 'no'], ['Not charging', 'no'], ['Unknown', 'no']]) {
      const p = phone(t); p.battery(status, 80); assert.equal((await p.call('charging')).out, yes + '\n', status);
    }
  });
});
