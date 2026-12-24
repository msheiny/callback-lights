// "bell FOLDER PIPE": the real program on a real folder and pipe.
'use strict';
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { afterEach, before, beforeEach, test } = require('node:test');
const { folder, real, run, start, stopAll, until } = require('./harness');

const SAVED = ['front', 'show', 'wifi-ipv6', 'blue-light', 'sound', 'keypad-light', 'battery-ask'];

let binary, root, app, pipe, reader;

before(() => { binary = real(); });

beforeEach(() => {
  root = folder();
  app = path.join(root, 'app');
  pipe = path.join(root, 'pipe');
  fs.mkdirSync(app);
  execFileSync('mkfifo', [pipe], { timeout: 5000 });
  reader = fs.openSync(pipe, fs.constants.O_RDWR | fs.constants.O_NONBLOCK);
});

afterEach(async () => {
  await stopAll();
  fs.closeSync(reader);
});

const save = name => fs.writeFileSync(path.join(app, name), 'x');

// What is in the pipe now, without waiting
function drain() {
  const buffer = Buffer.alloc(65536);
  let text = '';
  for (;;) {
    try {
      text += buffer.toString('latin1', 0, fs.readSync(reader, buffer));
    } catch (error) {
      if (error.code === 'EAGAIN') return text;
      throw error;
    }
  }
}

async function rings() {
  let text = '';
  await until('the bell', () => (text += drain()));
  return text;
}

// Is the folder being watched?
function watching(pid) {
  return fs.readdirSync(`/proc/${pid}/fdinfo`).some(fd => {
    try {
      return fs.readFileSync(`/proc/${pid}/fdinfo/${fd}`, 'utf8').includes('inotify wd:');
    } catch {
      return false;     // closed in the meantime
    }
  });
}

async function bell() {
  const child = start(binary, ['bell', app, pipe]);
  await until('the watch', () => watching(child.pid));
  return child;
}

// Removing the folder ends the program after it has seen everything that happened before
async function removeFolder(child) {
  fs.rmSync(app, { recursive: true });
  assert.deepEqual(await child.ended, { code: 0, signal: null });
}

for (const name of SAVED) {
  test(`rings when ${name} is written`, async () => {
    await bell();
    save(name);
    assert.match(await rings(), /^\n+$/);
  });
}

test('rings when a file is renamed to a known name', async () => {
  fs.writeFileSync(path.join(root, 'front.new'), 'x');
  await bell();
  fs.renameSync(path.join(root, 'front.new'), path.join(app, 'front'));
  assert.equal(await rings(), '\n');
});

test('rings when a file is opened for writing and closed unchanged', async () => {
  save('front');
  await bell();
  fs.closeSync(fs.openSync(path.join(app, 'front'), 'a'));
  assert.equal(await rings(), '\n');
});

test('does not ring for other names', async () => {
  const child = await bell();
  for (const name of ['front.new', 'fron', 'Front', 'number', 'x']) save(name);
  await removeFolder(child);
  assert.equal(drain(), '');
});

test('does not ring for reading, deleting, moving away or a folder of that name', async () => {
  save('front');
  save('show');
  const child = await bell();
  fs.readFileSync(path.join(app, 'front'));
  fs.unlinkSync(path.join(app, 'front'));
  fs.renameSync(path.join(app, 'show'), path.join(root, 'show'));
  fs.mkdirSync(path.join(app, 'sound'));
  await removeFolder(child);
  assert.equal(drain(), '');
});

test('rings once for several files that come together', async () => {
  const child = await bell();
  child.kill('SIGSTOP');
  await until('the stop', () => / T /.test(fs.readFileSync(`/proc/${child.pid}/stat`, 'utf8')));
  save('front');
  save('other');
  save('show');
  child.kill('SIGCONT');
  assert.equal(await rings(), '\n');
  await removeFolder(child);
  assert.equal(drain(), '');
});

test('does not wait when the pipe is full', async () => {
  const child = await bell();
  const block = Buffer.alloc(4096, 'x');
  assert.throws(() => { for (;;) fs.writeSync(reader, block); }, { code: 'EAGAIN' });
  save('front');
  await new Promise(resolve => setTimeout(resolve, 100));   // time to ring before the folder goes
  await removeFolder(child);
  assert.match(drain(), /^x+$/);
});

test('ends with 1 when it cannot start', () => {
  const file = path.join(root, 'file');
  fs.writeFileSync(file, '');
  assert.equal(run(binary, ['bell', path.join(root, 'none'), pipe]).status, 1);
  assert.equal(run(binary, ['bell', file, pipe]).status, 1);
  assert.equal(run(binary, ['bell', app, path.join(root, 'none')]).status, 1);
});
