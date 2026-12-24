// Compiles the program and runs it in a temp folder. See fake-phone.c for what stands in for the phone.
// CC and CFLAGS in the environment choose another compiler or add flags, such as -fsanitize=address,undefined.
'use strict';
const { execFileSync, spawn, spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const HELPER = path.join(__dirname, '../../helper');
const SOURCES = ['main.c', 'bell.c', 'volume_keys.c', 'keypad_light.c'].map(file => path.join(HELPER, 'keys', file));
const WRAPPED = ['open', 'close', 'access', 'unlink', 'opendir', 'fopen', 'write', 'ioctl', 'inotify_add_watch',
  'syscall', 'mlockall', 'poll', 'ppoll', 'clock_gettime', 'clock_nanosleep'];
const LIMIT = 10000;    // ms: no program and no wait takes longer

const work = fs.mkdtempSync(path.join(os.tmpdir(), 'keys-test-'));
const children = new Set();

process.on('exit', () => {
  for (const child of children) child.kill('SIGKILL');
  fs.rmSync(work, { recursive: true, force: true });
});

function compile(name, extra) {
  const binary = path.join(work, name);
  const flags = ['-O2', '-Wall', '-Wextra', '-Werror', ...(process.env.CFLAGS || '').split(' ').filter(Boolean)];
  execFileSync(process.env.CC || 'gcc', [...flags, '-o', binary, ...SOURCES, ...extra], { timeout: 60000 });
  return binary;
}

// The program as it is
const real = () => compile('keys', []);

// The program on the made-up phone
const faked = () => compile('keys-fake',
  [path.join(__dirname, 'fake-phone.c'), ...WRAPPED.map(name => `-Wl,--wrap=${name}`)]);

const folder = () => fs.mkdtempSync(path.join(work, 'run-'));

// Writes files given as { 'path/in/root': 'text' }
function fill(root, files) {
  for (const [name, text] of Object.entries(files)) {
    const file = path.join(root, name);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, text);
  }
}

// Runs to the end. A program that hangs is killed and has the status null.
function run(binary, args, env = {}) {
  return spawnSync(binary, args,
    { env: { ...process.env, ...env }, encoding: 'utf8', timeout: LIMIT, killSignal: 'SIGKILL' });
}

// Starts a program that is to go on. `ended` gives { code, signal }.
function start(binary, args, env = {}) {
  const child = spawn(binary, args, { env: { ...process.env, ...env }, stdio: ['ignore', 'pipe', 'pipe'] });
  const limit = setTimeout(() => child.kill('SIGKILL'), LIMIT);
  children.add(child);
  child.output = '';
  child.errors = '';
  child.stdout.on('data', data => { child.output += data; });
  child.stderr.on('data', data => { child.errors += data; });
  child.ended = new Promise((resolve, reject) => {
    child.on('error', reject);
    child.on('close', (code, signal) => {
      clearTimeout(limit);
      children.delete(child);
      resolve({ code, signal });
    });
  });
  return child;
}

// Ends whatever a test left running
async function stopAll() {
  for (const child of [...children]) {
    child.kill('SIGKILL');
    await child.ended;
  }
}

async function until(what, condition) {
  const end = Date.now() + LIMIT;
  while (!condition()) {
    if (Date.now() > end) throw new Error(`Waited too long: ${what}`);
    await new Promise(resolve => setTimeout(resolve, 5));
  }
}

module.exports = { real, faked, folder, fill, run, start, stopAll, until };
