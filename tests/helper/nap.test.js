// The loop: how long it waits, and what it applies when something changed.
// No test waits: a turn has a ring waiting in the pipe, or "read" is replaced.
const test = require('node:test'), assert = require('node:assert/strict'), fs = require('fs');
const { Phone, eachShell } = require('./harness.js');

const BELL = '/run/callback-lights-bell';

eachShell('nap', shell => {
  const phone = t => { const p = new Phone(t, shell); p.told('helper', '9.9.9'); return p; };
  const open = 'mkfifo -m 600 $BELL && exec 3<> $BELL; pipe=yes bell=; ';
  const rung = p => `callback-lights-keys bell ${p.files} ${BELL}`;

  test('without a pipe: three seconds', async t => {
    const r = await phone(t).call('pipe= bell= rang=yes; nap; echo "$?[$rang][$bell]"');
    assert.deepEqual([r.calls, r.out], [['sleep 3'], '0[][]\n']);
  });
  test('a ring ends it, where the shell can wait for one', async t => {
    const p = phone(t), r = await p.call(open + 'echo >&3; nap; echo "$?[$rang][$pipe]"; wait $bell');
    // dash has no "read -t": it goes on without the pipe.
    assert.equal(r.out, shell === 'dash' ? '0[][]\n' : '0[yes][yes]\n'); assert.deepEqual(r.calls, [rung(p)]);
  });
  for (const [name, code, out] of [['nobody rings', 142, '0[][yes]'], ['a shell that cannot wait', 2, '0[][]'], ['a ring', 0, '0[yes][yes]']]) {
    test(name, async t => {
      const p = phone(t), r = await p.call(open + `read() { echo "$*"; return ${code}; }; nap; echo "$?[$rang][$pipe]"; wait $bell`);
      assert.equal(r.out, `-r -t 3 _\n${out}\n`); assert.deepEqual(r.calls, [rung(p)]);
    });
  }
  test('the bell is started again only when it ended', async t => {
    const p = phone(t);
    assert.deepEqual((await p.call(open + 'read() { :; }; bell=$$; nap; [ "$bell" = $$ ] && echo same')).calls, []);
    assert.deepEqual((await p.call('rm -f $BELL; ' + open + 'read() { :; }; nap; wait $bell; nap; wait $bell')).calls, [rung(p), rung(p)]);
  });
  test('no bell without the app', async t => {
    const p = phone(t); p.remove(p.files); assert.deepEqual((await p.call(open + 'read() { :; }; nap; echo "[$bell]"')).calls, []);
  });
  test('saved: at most 20000 characters, and nothing without the file', async t => {
    const p = phone(t); p.save('front', 'x'.repeat(20001));
    assert.equal((await p.call('saved front')).out.length, 20000); assert.equal((await p.call('saved none')).out, '');
  });
});

eachShell('watch', shell => {
  const ALL = 'for f in wifi blue sound route keypad front show guard stats unplugged keypad_switch; do eval "$f() { echo $f \\$*; }"; done; ';
  /** The loop with one turn for each of these lines, run just before it. Everything it calls only says its name. */
  async function turns(p, steps, extra = '') {
    const cases = steps.map((s, i) => `${i}) ${s || ':'} ;;`).join(' ');
    const r = await p.call(`${ALL}${extra} turn=0; nap() { case $turn in ${cases} *) return 1 ;; esac; turn=$((turn + 1)); echo "-- $turn"; }; watch`);
    assert.equal(r.err, ''); r.turns = r.out.split(/^-- \d+\n/m).map(s => s.split('\n').map(l => l.trim()).filter(Boolean)); return r;
  }
  const phone = t => { const p = new Phone(t, shell); p.told('front', 'off '); return p; };
  const save = (p, name, text) => `echo '${text}' >| '${p.root}${p.files}/${name}'`;

  test('the first turn: only what must be known, then nothing until something changes', async t => {
    const p = phone(t), r = await turns(p, ['', '']);
    assert.deepEqual(r.turns, [['keypad_switch'], ['route', 'keypad', 'front', 'show', 'guard'], ['guard']]);
    assert.ok(fs.statSync(p.root + BELL).isFIFO()); assert.equal(fs.statSync(p.root + BELL).mode & 0o777, 0o600);
  });
  test('each choice is applied once', async t => {
    const p = phone(t), steps = [['wifi-ipv6', 'off', 'wifi'], ['blue-light', 'on', 'blue'], ['sound', 'speaker', 'sound'], ['keypad-light', '40 1', 'keypad'], ['front', 'id=1', 'front'], ['show', '3', 'show'], ['battery-ask', '1', 'stats']];
    const r = await turns(p, ['', ...steps.map(([n, v]) => save(p, n, v)), '']);
    assert.deepEqual(r.turns.slice(2), [...steps.map(s => [s[2], 'guard']), ['guard']]);
  });
  test('what was saved before the start is applied', async t => {
    const p = phone(t); for (const [n, v] of [['wifi-ipv6', 'on'], ['blue-light', 'off'], ['sound', 'auto'], ['battery-ask', '9']]) p.save(n, v);
    assert.deepEqual((await turns(p, [''])).turns[1], ['stats', 'wifi', 'blue', 'sound', 'keypad', 'front', 'show', 'guard']);
  });
  test('what failed is tried again in the next turn', async t => {
    const again = 'keypad() { echo keypad; [ $turn -gt 1 ]; }; front() { echo front; [ $turn -gt 1 ]; }; show() { echo show; [ $turn -gt 1 ]; };';
    assert.deepEqual((await turns(phone(t), ['', '', ''], again)).turns.slice(1), [['route', 'keypad', 'front', 'show', 'guard'], ['keypad', 'front', 'show', 'guard'], ['guard']]);
  });
  // sound ends with route, which fails when there is no Bluetooth device: then route runs once more.
  test('route runs twice when sound ends without a Bluetooth device', async t => {
    const p = phone(t); p.save('sound', 'speaker');
    assert.deepEqual((await turns(p, [''], 'sound() { echo sound; route; false; };')).turns[1].slice(0, 3), ['sound', 'route', 'route']);
  });
  test('Wi-Fi changed: applied again', async t => {
    const p = phone(t), r = await turns(p, ['', 'kick']);
    assert.deepEqual(r.turns[2], ['wifi', 'guard']); assert.equal(p.read('/run/callback-lights-wifi'), null);
  });
  test('the app came later: the front screen is told again', async t => {
    const p = phone(t), r = await turns(p, ['', `rm -f '${p.root}${p.files}/events/front'`]);
    assert.deepEqual(r.turns[2], ['front', 'guard']);
  });
  test('taken off the charger: counts from then, once', async t => {
    const p = phone(t), r = await turns(p, ['', `echo Discharging >| '${p.root}/sys/class/power_supply/battery/status'`, '']);
    assert.deepEqual(r.turns.slice(2), [['unplugged', 'guard'], ['guard']]);
  });
  test('started off the charger: counts from now, unless it did already', async t => {
    const p = phone(t); p.battery('Discharging', 50); assert.deepEqual((await turns(p, [])).turns[0], ['keypad_switch', 'unplugged']);
    p.write('/run/callback-lights-unplugged', 'T'); assert.deepEqual((await turns(p, [])).turns[0], ['keypad_switch']);
  });
  test('early after a restart: waits for the battery, a minute at most', async t => {
    const p = phone(t); p.battery('Charging', -1);
    assert.deepEqual((await turns(p, [])).calls.filter(c => c.startsWith('sleep')), Array(20).fill('sleep 3'));
  });
  test('before /home is open the keypad is looked at first', async t => {
    const p = phone(t); p.remove('/home/.appsupport'); assert.deepEqual((await turns(p, [])).turns[0], ['keypad', 'keypad_switch']);
  });
  test("the phone's keypad switch is read at the start", async t => {
    const p = phone(t); p.answer('dbus-send', { out: 'method return time=1.2\n   variant       boolean true\n' });
    assert.deepEqual((await turns(p, [])).turns[0], ['keypad_switch variant boolean true']);
  });
});

eachShell('without a command', shell => {
  test('listens to these signals, and tells what comes', async t => {
    const p = new Phone(t, shell), mce = "type='signal',interface='com.nokia.mce.signal',member=", ask = "type='method_call',interface='com.nokia.mce.request',member=";
    p.answer('dbus-monitor', { out: 'signal x; member=tklock_mode_ind\n   string "locked"\n' }); p.told('helper', '9.9.9');
    // The loop beside it writes too: it is left out here, and has tests of its own.
    fs.writeFileSync(p.root + '/script', p.code.replace(/^watch &$/m, ':'));
    const r = await p.script();
    assert.deepEqual(r.calls, ['dbus-monitor --system ' + [ask + "'req_led_pattern_activate'", ask + "'req_led_pattern_deactivate'", mce + "'sig_call_state_ind'", mce + "'charger_state_ind'",
      mce + "'battery_status_ind'", mce + "'tklock_mode_ind'", mce + "'config_change_ind',arg0='/system/osso/dsm/keypadbacklight/enabled'",
      "type='signal',interface='org.ofono.MessageManager',member='IncomingMessage'", "type='signal',interface='org.ofono.VoiceCallManager',member='CallAdded'",
      "type='signal',interface='net.connman.Manager',member='PropertyChanged'", "type='signal',interface='org.nemomobile.Route.Manager',member='AudioRouteChanged'"].map(a => `'${a}'`).join(' ')]);
    assert.deepEqual(r.moved, ['helper=9.9.9', 'lock=locked']);
  });
});
