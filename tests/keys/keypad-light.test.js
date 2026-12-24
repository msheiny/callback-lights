// "dim [FILE]": the light behind the number keys, on made-up files and a made-up clock.
'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { before, beforeEach, test } = require('node:test');
const { faked, fill, folder, run } = require('./harness');

const LIGHT = 'sys/keylight_ctrl/control';
const GPIOS = 'sys/kernel/debug/gpio';
const PINS = 'sys/kernel/debug/pinctrl/10005000.pinctrl-pinctrl_mtk_v2/pinmux-select';
const TURN = 2.5;               // ms
const NOW = 'show 1000';        // the made-up clock begins at 1000 seconds
const BEGIN = ['setscheduler 0 1 10', 'mlockall all'];
const LIT = 'pins GPIO19 func0', DARK = 'pins GPIO19 func2';

let binary, root;

const gpios = (base, pin) => `gpiochip0: GPIOs ${base}-${base + 179}, parent: platform/10005000.pinctrl:\n`
  + ` gpio-${base + 2}   (                    |other               ) out hi\n`
  + ` gpio-${pin}  (                    |keylight            ) out lo\n`;

before(() => { binary = faked(); });
beforeEach(() => {
  root = folder();
  fill(root, { [GPIOS]: gpios(0, 19), [LIGHT]: '0', [PINS]: '', 'dev/cpu_dma_latency': '',
    'sys/power/wake_lock': '', 'sys/power/wake_unlock': '', chosen: '' });
});

const known = (...args) => run(binary, ['dim', ...args], { FAKE_ROOT: root }).status;

// Runs with the light and FILE as given, and what happens then: { status, log: [{ at, what }], light }
function dim({ light = '0', chosen, script = [] }) {
  fill(root, { [LIGHT]: light, chosen, script: script.map(line => `${line}\n`).join('') });
  const result = run(binary, ['dim', path.join(root, 'chosen')], { FAKE_ROOT: root });
  assert.equal(result.stderr, '');
  const log = fs.readFileSync(path.join(root, 'log'), 'utf8').trim().split('\n').map(line => {
    const [, ns, what] = line.match(/^(\d+) (.*)$/);
    return { at: ns / 1e6, what: what.replace(/^\/(\S+\/)/, '').replace('pinmux-select', 'pins') };
  });
  return { status: result.status, log, light: fs.readFileSync(path.join(root, LIGHT), 'utf8') };
}

const all = result => result.log.map(line => line.what);

// Everything but the pins, which change 800 times a second
const outline = result => all(result).filter(what => !what.startsWith('pins '));

const pinsOf = result => result.log.filter(line => line.what.startsWith('pins '));
const between = (result, from, to) => pinsOf(result).filter(line => line.at >= from && line.at < to);

// The share of the time the light is lit, from complete turns
function share(turns) {
  const first = turns.findIndex(line => line.what === LIT);
  let lit = 0, end = first;
  for (let i = first; i + 2 < turns.length; i += 2) {
    assert.deepEqual([turns[i].what, turns[i + 1].what], [LIT, DARK]);
    lit += turns[i + 1].at - turns[i].at;
    end = i + 2;
  }
  return lit / (turns[end].at - turns[first].at);
}

const near = (value, wanted, by) => assert.ok(Math.abs(value - wanted) <= by, `${value} is not near ${wanted}`);

// ---- Can it be done here? ----

test('without FILE it ends with 0 where the light is on its pin', () => {
  assert.equal(known(), 0);
  assert.equal(known('a', 'b'), 0);
  fill(root, { [GPIOS]: gpios(300, 319) });
  assert.equal(known(), 0);
});

test('it ends with 2 on another phone', () => {
  const file = path.join(root, 'chosen');
  for (const text of [gpios(0, 20), gpios(300, 19), gpios(0, 19).replace('keylight', 'torch'),
    gpios(0, 19).replace('gpiochip0', 'gpiochip1'), '']) {
    fill(root, { [GPIOS]: text });
    assert.equal(known(), 2);
    assert.equal(known(file), 2);
  }
});

for (const missing of [GPIOS, LIGHT, PINS]) {
  test(`it ends with 2 without ${path.basename(missing)}`, () => {
    fs.unlinkSync(path.join(root, missing));
    assert.equal(known(), 2);
  });
}

test('it ends with 1 when FILE is missing', () => {
  assert.equal(known(path.join(root, 'none')), 1);
  assert.ok(!fs.existsSync(path.join(root, 'log')));
});

// ---- Weaker ----

for (const percent of [1, 2, 5, 10, 25, 50, 99]) {
  test(`${percent} %: lit for that share of each turn`, () => {
    const result = dim({ light: '1', chosen: `${percent}\n`, script: ['1000 term'] });
    assert.equal(result.status, 0);
    const turns = between(result, 100, 900);
    near(share(turns), percent / 100, 0.002);
    const starts = turns.filter(line => line.what === LIT).map(line => line.at);
    for (let i = 1; i < starts.length; i++) near(starts[i] - starts[i - 1], TURN, 0.02);
  });
}

test('it begins dark, holds the processor awake, and gives the pin back at the end', () => {
  const result = dim({ light: '1', chosen: '50', script: ['100 term'] });
  assert.deepEqual(all(result).slice(0, 7), [...BEGIN, DARK, 'cpu_dma_latency open', 'cpu_dma_latency 100', LIT, DARK]);
  assert.deepEqual(all(result).slice(-2), ['script term', LIT]);
  assert.equal(result.light, '1');
});

test('a late end is made up for in the next turns', () => {
  const result = dim({ light: '1', chosen: '50', script: ['1 late 300000', '1000 term'] });
  near(share(between(result, 100, 900)), 0.5, 0.01);
});

test('being late by much each time, it is lit for a quarter of its share at least', () => {
  const result = dim({ light: '1', chosen: '25', script: ['1 late 1000000', '1000 term'] });
  const turns = between(result, 100, 900);
  const lit = [];
  for (let i = turns.findIndex(line => line.what === LIT); i + 1 < turns.length; i += 2) lit.push(turns[i + 1].at - turns[i].at);
  near(Math.min(...lit), TURN * 0.25 / 4, 0.01);
});

test('it makes up for one turn at most, and is back in step soon', () => {
  const result = dim({ light: '1', chosen: '25', script: ['500 late 50000000', '501 late 0', '1000 term'] });
  near(share(between(result, 560, 800)), 0.25, 0.01);
});

test('while the light is off it sleeps; the phone switches it on and off', () => {
  const result = dim({ chosen: '10', script: ['1000 light 1', '2000 light 0', '3000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(outline(result), [...BEGIN, 'script light 1', 'cpu_dma_latency open', 'cpu_dma_latency 100',
    'script light 0', 'cpu_dma_latency close', 'script term']);
  assert.equal(between(result, 0, 1000).length, 0);
  near(share(between(result, 1000, 2000)), 0.1, 0.002);
  assert.deepEqual(between(result, 2000, 9999).map(line => line.what), [LIT, LIT]);
});

test('it looks once a second and finds that the light went out unnoticed', () => {
  const result = dim({ light: '1', chosen: '10', script: ['1100 silent 0', '5000 term'] });
  const closed = result.log.find(line => line.what === 'cpu_dma_latency close').at;
  near(closed, 2000, 5);
  assert.deepEqual(between(result, closed + 0.001, 9999).map(line => line.what), [LIT]);
});

test('another share is taken over while lit', () => {
  const result = dim({ light: '1', chosen: '10', script: ['1000 choose 50', '2000 term'] });
  near(share(between(result, 100, 1000)), 0.1, 0.002);
  near(share(between(result, 1010, 1990)), 0.5, 0.002);
  assert.equal(all(result).filter(what => what === 'cpu_dma_latency open').length, 1);
});

// ---- Full ----

for (const chosen of ['100', '101', '-5', 'x', '', ' 0', '100 show 990']) {
  test(`"${chosen}" is full: it gives the pin back and ends`, () => {
    const result = dim({ light: '1', chosen, script: ['1000 term'] });
    assert.equal(result.status, 0);
    assert.deepEqual(all(result), [...BEGIN, LIT]);
  });
}

test('full, chosen while it is weaker, ends it', () => {
  const result = dim({ light: '1', chosen: '10', script: ['1000 choose 100', '2000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(all(result).slice(-3), [DARK, 'script choose 100', LIT]);
});

// ---- Off ----

test('0 keeps it dark whatever the phone does', () => {
  const result = dim({ light: '1', chosen: '0', script: ['1000 light 0', '2000 light 1', '3000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(all(result), [...BEGIN, DARK, 'script light 0', DARK, 'script light 1', DARK, 'script term', LIT]);
  assert.equal(result.light, '1');
});

test('0 just chosen does not show the light', () => {
  const result = dim({ chosen: `0 ${NOW}`, script: ['1000 term'] });
  assert.deepEqual(all(result), [...BEGIN, DARK, 'script term', LIT]);
});

test('after 0 another share gives the pin back first', () => {
  const result = dim({ chosen: '0', script: ['1000 choose 10', '2000 term'] });
  assert.deepEqual(all(result), [...BEGIN, DARK, 'script choose 10', LIT, 'script term', LIT]);
});

test('0 chosen while weaker takes the pin and lets the processor sleep', () => {
  const result = dim({ light: '1', chosen: '10', script: ['1000 choose 0', '2000 term'] });
  assert.deepEqual(all(result).slice(-5), ['script choose 0', 'cpu_dma_latency close', DARK, 'script term', LIT]);
});

// ---- Just chosen: shown for four seconds ----

test('just chosen, it shows the light for four seconds', () => {
  const result = dim({ chosen: `10 ${NOW}`, script: ['9000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(outline(result), [...BEGIN, 'wake_lock callback-lights-dim 6000000000', 'control 1',
    'cpu_dma_latency open', 'cpu_dma_latency 100', 'control 0', 'wake_unlock callback-lights-dim',
    'cpu_dma_latency close', 'script term']);
  near(share(between(result, 100, 3900)), 0.1, 0.002);
  near(result.log.find(line => line.what === 'control 0').at, 4000, 5);
  assert.equal(result.light, '0');
});

test('full, just chosen, is shown for four seconds and ends', () => {
  const result = dim({ chosen: `100 ${NOW}`, script: ['9000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(all(result), [...BEGIN, 'wake_lock callback-lights-dim 6000000000', 'control 1', 'control 0',
    'wake_unlock callback-lights-dim', LIT]);
  near(result.log.find(line => line.what === 'control 0').at, 4000, 5);
});

test('"just" is less than five seconds ago, or ahead', () => {
  const shown = seconds => {
    fs.rmSync(path.join(root, 'log'), { force: true });
    return all(dim({ chosen: `10 show ${seconds}`, script: ['10 term'] })).includes('control 1');
  };
  assert.deepEqual([995, 996, 1004, 1005].map(shown), [false, true, true, false]);
  assert.equal(shown('996.52'), true);          // as /proc/uptime has it
});

test('it is not shown when the phone has it lit already', () => {
  const result = dim({ light: '1', chosen: `10 ${NOW}`, script: ['9000 term'] });
  assert.ok(!all(result).some(what => /^(control|wake)/.test(what)));
  assert.equal(result.light, '1');
});

test('chosen again while shown: four seconds from then', () => {
  const result = dim({ chosen: `10 ${NOW}`, script: ['3000 choose 50 show 1003', '9000 term'] });
  assert.deepEqual(outline(result).filter(what => what.startsWith('control')), ['control 1', 'control 1', 'control 0']);
  near(result.log.find(line => line.what === 'control 0').at, 7000, 5);
});

test('the phone switches while it is shown: the light is the phone\'s again', () => {
  const result = dim({ chosen: `10 ${NOW}`, script: ['1000 light 1', '9000 term'] });
  assert.deepEqual(outline(result).filter(what => /^(control|wake)/.test(what)),
    ['wake_lock callback-lights-dim 6000000000', 'control 1']);
  near(share(between(result, 5000, 8000)), 0.1, 0.002);
  assert.equal(result.light, '1');
});

test('0 chosen while it is shown puts it out', () => {
  const result = dim({ chosen: `10 ${NOW}`, script: ['1000 choose 0 show 1001', '9000 term'] });
  const after = all(result).slice(all(result).indexOf('script choose 0 show 1001') + 1);
  assert.deepEqual(after.filter(what => what !== DARK), ['control 0', 'wake_unlock callback-lights-dim',
    'cpu_dma_latency close', 'script term', LIT]);
  assert.equal(result.light, '0');
});

test('ended while it is shown, it puts the light out and gives the pin back', () => {
  const result = dim({ chosen: `10 ${NOW}`, script: ['1000 term'] });
  assert.equal(result.status, 0);
  assert.deepEqual(all(result).slice(-3), ['script term', 'control 0', LIT]);
  assert.equal(result.light, '0');
});
