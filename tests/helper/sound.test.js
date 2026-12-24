// Where sound goes, and the phone's blue light for chats.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const R = 'busctl --system call org.nemomobile.Route.Manager /org/nemomobile/Route/Manager org.nemomobile.Route.Manager ';
const RELEASE = [R + 'Prefer suu speaker 1 0', R + 'Prefer suu bluetootha2dp 145 0'], ASK = [R + 'ActiveRoutes', R + 'Routes'];

eachShell('sound', shell => {
  function phone(t, choice, type = 33554577) {
    const p = new Phone(t, shell); if (choice) p.save('sound', choice);
    p.answer(R + 'ActiveRoutes', { out: 'susu "speaker" 1 "microphone" 2\n' });
    p.answer(R + 'Routes', { out: `a(su) 3 "speaker" 1 "bluetootha2dp" ${type} "microphone" 2\n` });
    return p;
  }
  for (const [choice, told, extra] of [['speaker 1', 'speaker', [R + 'Prefer suu speaker 1 1']], ['bluetooth 2', 'bluetooth', [R + 'Prefer suu bluetootha2dp 145 1']],
    ['auto 3', 'auto', []], [null, 'auto', []]]) {
    test(`chosen: ${choice}`, async t => {
      const r = await phone(t, choice).call('sound');
      assert.deepEqual(r.calls, [...RELEASE, ...extra, ...ASK]);
      assert.deepEqual(r.moved, ['helper=9.9.9', 'sound=' + told, 'route=speaker', 'bluetooth=yes']);
    });
  }
  test('sound-auto only lets go, and says nothing', async t => {
    const p = phone(t, 'speaker'); p.rules = []; p.answer('busctl', { out: 'noise', code: 1 });
    const r = await p.script(['sound-auto']);
    assert.deepEqual([r.calls, r.moved, r.out, r.err, r.code], [RELEASE, [], '', '', 0]);
  });
  test('a Bluetooth device that is not connected', async t => {
    assert.deepEqual((await phone(t, null, 145).call('route')).moved, ['helper=9.9.9', 'route=speaker', 'bluetooth=no']);
  });
  test('a phone that does not answer', async t => {
    const r = await new Phone(t, shell).call('route; echo $?');
    assert.deepEqual([r.calls, r.moved, r.out], [ASK, [], '1\n']);
  });
  test('ready: by one bit of the type', async t => {
    const r = await new Phone(t, shell).call('ready 33554432; ready 33554431; ready 67108863; ready 0');
    assert.deepEqual(r.moved, ['helper=9.9.9', 'bluetooth=yes', 'bluetooth=no', 'bluetooth=yes', 'bluetooth=no']);
  });
});

eachShell('blue light', shell => {
  const set = b => `dbus-send --system --print-reply --dest=com.nokia.mce /com/nokia/mce/request com.nokia.mce.request.set_config string:/system/osso/dsm/leds/PatternCommunicationIM variant:boolean:${b}`;
  for (const [choice, told, b] of [['on', 'on', true], ['off', 'off', false], [null, 'off', false]]) {
    test(`chosen: ${choice}`, async t => {
      const p = new Phone(t, shell); if (choice) p.save('blue-light', choice);
      const r = await p.call('blue');
      assert.deepEqual([r.calls, r.moved], [[set(b)], ['helper=9.9.9', 'blue=' + told]]);
    });
  }
  test('the app is not told when the phone refused', async t => {
    const p = new Phone(t, shell); p.answer('dbus-send', { code: 1 });
    assert.deepEqual((await p.call('blue')).moved, []);
  });
});
