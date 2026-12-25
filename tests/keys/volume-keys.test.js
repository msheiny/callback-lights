// Without arguments: the volume keys, on made-up input devices.
'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { afterEach, before, beforeEach, test } = require('node:test');
const { faked, fill, folder, run, start, stopAll, until } = require('./harness');

const UP = 115, DOWN = 114, POWER = 116;
const READY = 'run/callback-lights-key', UP_FILE = 'run/callback-lights-key-up', DOWN_FILE = 'run/callback-lights-key-down';

let binary, root;

before(() => { binary = faked(); });
beforeEach(() => {
  root = folder();
  fill(root, { 'run/other': '', 'state/none': '' });
});
afterEach(stopAll);

function device(name, keys, switches = []) {
  fill(root, { [`dev/input/${name}`]: 'events', [`state/${name}.keys`]: keys.join(' '),
    [`state/${name}.switches`]: switches.join(' '), [`state/${name}.down`]: '' });
}

const exists = file => fs.existsSync(path.join(root, file));
const running = () => fs.readdirSync(path.join(root, 'run')).sort();

async function keys(args = []) {
  const child = start(binary, args, { FAKE_ROOT: root });
  child.ended.then(() => { child.over = true; });
  await until('the list and the ready file', () => (child.output && exists(READY)) || child.over);
  assert.equal(child.errors, '');
  return child;
}

const once = (args = []) => run(binary, args, { FAKE_ROOT: root });

// Sets which keys are down, without anyone reading the device
function set(name, down) {
  const file = path.join(root, `state/${name}.down`);
  fs.writeFileSync(`${file}.new`, down.join(' '));
  fs.renameSync(`${file}.new`, file);
}

// The phone's service reads the device
const read = name => fs.readFileSync(path.join(root, 'dev/input', name));

function press(name, down) {
  set(name, down);
  read(name);
}

const appears = file => until(`${file} to appear`, () => exists(file));
const goes = file => until(`${file} to go`, () => !exists(file));

test('is ready, with no key down', async () => {
  device('event0', [UP, DOWN]);
  const child = await keys();
  assert.deepEqual(running(), ['callback-lights-key', 'other']);
  assert.equal(child.output, '/dev/input/event0\n');
  assert.equal(fs.statSync(path.join(root, READY)).size, 0);
});

test('a file is there while its key is held', async () => {
  device('event0', [UP, DOWN]);
  await keys();
  press('event0', [UP]);
  await appears(UP_FILE);
  assert.ok(!exists(DOWN_FILE));
  press('event0', [UP, DOWN]);
  await appears(DOWN_FILE);
  assert.ok(exists(UP_FILE));
  press('event0', [DOWN]);
  await goes(UP_FILE);
  assert.ok(exists(DOWN_FILE));
  press('event0', []);
  await goes(DOWN_FILE);
  assert.ok(exists(READY));
});

test('other keys do nothing', async () => {
  device('event0', [UP, DOWN, POWER]);
  await keys();
  press('event0', [POWER, 113, 1, 767]);
  press('event0', [POWER, DOWN]);
  await appears(DOWN_FILE);
  assert.deepEqual(running(), ['callback-lights-key', 'callback-lights-key-down', 'other']);
});

test('a key is noticed only when the device is read', async () => {
  device('event0', [UP, DOWN]);
  device('event1', [UP, DOWN]);
  await keys();
  set('event0', [UP]);
  press('event1', [DOWN]);
  await appears(DOWN_FILE);
  assert.ok(!exists(UP_FILE));
  read('event0');
  await appears(UP_FILE);
});

test('a held key does not make its file again', async () => {
  device('event0', [UP, DOWN]);
  await keys();
  press('event0', [UP]);
  await appears(UP_FILE);
  fs.unlinkSync(path.join(root, UP_FILE));
  press('event0', [UP, DOWN]);
  await appears(DOWN_FILE);
  assert.ok(!exists(UP_FILE));
});

test('nothing changes when the kernel does not answer', async () => {
  device('event0', [UP]);
  device('event1', [DOWN]);
  await keys();
  press('event0', [UP]);
  await appears(UP_FILE);
  fs.unlinkSync(path.join(root, 'state/event0.down'));
  read('event0');
  press('event1', [DOWN]);
  await appears(DOWN_FILE);
  assert.ok(exists(UP_FILE));
});

test('with a key held on two devices, the first release removes the file', async () => {
  device('event0', [UP]);
  device('event1', [UP, DOWN]);
  await keys();
  press('event0', [UP]);
  await appears(UP_FILE);
  press('event1', [UP, DOWN]);
  await appears(DOWN_FILE);
  press('event0', []);
  await goes(UP_FILE);
});

test('uses only the phone\'s own volume keys', async () => {
  device('event0', [POWER]);
  device('event1', [DOWN]);
  device('event2', [UP, DOWN], [2]);    // the headphone socket
  device('event10', [UP]);
  device('mouse0', [UP, DOWN]);
  fs.symlinkSync('none', path.join(root, 'dev/input/event3'));
  const child = await keys();
  assert.deepEqual(child.output.trim().split('\n').sort(), ['/dev/input/event1', '/dev/input/event10']);
});

test('uses eight devices at most', async () => {
  for (let i = 0; i < 10; i++) device(`event${i}`, [UP]);
  const child = await keys();
  child.kill('SIGTERM');
  await child.ended;
  assert.equal(child.output.trim().split('\n').length, 8);
});

test('removes files left from before', async () => {
  device('event0', [UP, DOWN]);
  fill(root, { [UP_FILE]: '', [DOWN_FILE]: '', [READY]: 'old' });
  await keys();
  await until('the old ready file to be replaced', () => exists(READY) && !fs.statSync(path.join(root, READY)).size);
  assert.deepEqual(running(), ['callback-lights-key', 'other']);
});

for (const signal of ['SIGTERM', 'SIGINT']) {
  test(`${signal} removes all files and ends with 0`, async () => {
    device('event0', [UP, DOWN]);
    const child = await keys();
    press('event0', [UP, DOWN]);
    await appears(UP_FILE);
    await appears(DOWN_FILE);
    child.kill(signal);
    assert.deepEqual(await child.ended, { code: 0, signal: null });
    assert.deepEqual(running(), ['other']);
  });
}

test('ends with 1 when there is no key to watch, and leaves old files', () => {
  fill(root, { [UP_FILE]: '' });
  assert.equal(once().status, 1);               // no /dev/input
  device('event0', [POWER]);
  const result = once();
  assert.equal(result.status, 1);
  assert.equal(result.stdout, '');
  assert.deepEqual(running(), ['callback-lights-key-up', 'other']);
});

test('arguments it does not know are ignored', async () => {
  device('event0', [UP]);
  const child = await keys(['bell', root]);     // the pipe is missing
  assert.equal(child.output, '/dev/input/event0\n');
});
