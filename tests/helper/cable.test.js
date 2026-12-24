// "cable" keeps a file while something that gives power is plugged in.
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const FILE = '/run/callback-lights-cable', PORT = '/sys/class/typec/port0', MONITOR = 'udevadm monitor --kernel --subsystem-match=typec';
const line = (what, end = 'port0/port0-partner') => `KERNEL[12.345678] ${what}      /devices/platform/usb/typec/${end} (typec)\n`;

eachShell('cable', shell => {
  function plug(p, role, accessory) { p.write(PORT + '/power_role', role + '\n'); p.write(PORT + '-partner/accessory_mode', accessory + '\n'); }
  async function run(p, out, sh) { p.answer('udevadm', { out, sh }); const r = await p.script(['cable']); assert.deepEqual([r.calls, r.err], [[MONITOR], '']); return p.read(FILE); }

  test('nothing plugged in: a file from before goes', async t => { const p = new Phone(t, shell); p.write(FILE, ''); assert.equal(await run(p, ''), null); });
  test('a charger at the start', async t => { const p = new Phone(t, shell); plug(p, 'source [sink]', 'none'); assert.equal(await run(p, ''), ''); });
  test('a stick takes power', async t => { const p = new Phone(t, shell); plug(p, '[source] sink', 'none'); assert.equal(await run(p, ''), null); });
  test('a headset is no charger', async t => { const p = new Phone(t, shell); plug(p, 'source [sink]', 'audio_adapter_accessory'); assert.equal(await run(p, ''), null); });
  test('a charger comes', async t => {
    const p = new Phone(t, shell); plug(p, 'source [sink]', 'none');
    const fs = require('fs'), at = p.root + PORT + '-partner'; fs.renameSync(at, p.root + '/run/later');
    assert.equal(await run(p, line('add'), `[ ! -e '${p.root + FILE}' ] && mv '${p.root}/run/later' '${at}'`), '');
  });
  test('the charger goes', async t => { const p = new Phone(t, shell); plug(p, 'source [sink]', 'none'); assert.equal(await run(p, line('remove')), null); });
  test('other changes of the port do not count', async t => {
    const p = new Phone(t, shell); plug(p, 'source [sink]', 'none');
    assert.equal(await run(p, line('remove', 'port0/port0-cable') + line('change')), '');
  });
});
