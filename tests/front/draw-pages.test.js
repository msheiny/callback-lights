// Draw.js: the pages, pixel by pixel. A few are read as dots; all are held by a hash of their pixels.
const test = require('node:test'), assert = require('node:assert/strict');
const { loadDraw, paint, colourAt, dotRows, hash } = require('./support/draw');

const D = loadDraw(), twelve = loadDraw();
twelve.setTwelve(true);

const at = new Date(2026, 11, 22, 18, 40);      // a Tuesday; the pages read local time only
const SIGNS = { mobile: 'bars', bars: 4, kind: 'LTE', wifi: 3 };
const LONG = 'The Very Long Name Of Somebody Who Writes';
const news = (kind, who, app, { from = 0, many = '', tint = '#22c55e', blink = true } = {}) =>
  c => D.news(c, kind, at, D.newsLines(kind, who, app), from, many, tint, blink, app);
const weather = (code, day, step, more) => c => D.weather(c, { city: 'Zagreb', now: 8, code, day, high: 9, low: 5, ...more }, step);
const music = (song, artist, from, skip) => c => D.music(c, at, D.musicLines(song, artist), from, skip);

test('board has dots on all rows but the first and the last', () => {
  const px = paint(D.board);
  assert.deepEqual(dotRows(px, '#1b1b1b', 0, 39), ['.'.repeat(30), ...Array(38).fill('#'.repeat(30)), '.'.repeat(30)]);
  assert.equal(colourAt(px, 3, 5), '#000000');
  assert.equal(colourAt(px, 4, 5), '#1b1b1b');
  assert.equal(colourAt(px, 7, 5), '#000000');
});

test('the clock shows time, date and battery', () => {
  const px = paint(c => D.face(c, at, 79, true, null));
  assert.deepEqual(dotRows(px, D.BLUE, 14, 25), [
    '..##....####.........##..####.',
    '.###...######.......###.######',
    '####...##..##......####.##..##',
    '..##...##..##.##..##.##.##..##',
    '..##...##..##.##.##..##.##..##',
    '..##....####.....##..##.##..##',
    '..##....####.....######.##..##',
    '..##...##..##.##.######.##..##',
    '..##...##..##.##.....##.##..##',
    '..##...##..##........##.##..##',
    '######.######........##.######',
    '######..####.........##..####.',
  ]);
  assert.deepEqual(dotRows(px, D.WHITE, 5, 9), [
    '.#####.#..#.####....###..###..',
    '...#...#..#.#..........#....#.',
    '...#...#..#.###......##...##..',
    '...#...#..#.#.......#....#....',
    '...#....##..####....####.####.',
  ]);
  assert.deepEqual(dotRows(px, D.WHITE, 30, 34), [
    '........####..##..##..#.......',
    '...........#.#..#.##.#........',
    '..........#...###...#.........',
    '.........#......#..#.##.......',
    '.........#....##..#..##.......',
  ]);
});

test('the battery turns red at 15 % and is left out while unknown', () => {
  const lit = (level, colour) => dotRows(paint(c => D.face(c, at, level, true, null)), colour, 30, 34).join('').includes('#');
  assert.deepEqual([lit(16, D.WHITE), lit(16, D.LOW)], [true, false]);
  assert.deepEqual([lit(15, D.WHITE), lit(15, D.LOW)], [false, true]);
  assert.deepEqual([lit(-1, D.WHITE), lit(-1, D.LOW)], [false, false]);
});

test('signal lights as many bars as there are', () => {
  for (let bars = 0; bars <= 5; bars++) {
    const px = paint(c => D.signal(c, { mobile: 'bars', bars, kind: '', wifi: 0 }));
    const lit = [0, 1, 2, 3, 4].map(i => colourAt(px, 5 + i * 5, 18));
    assert.deepEqual(lit, [0, 1, 2, 3, 4].map(i => i < bars ? D.WHITE : D.UNLIT));
  }
});

test('the arrow of the key pressed lights up', () => {
  const arrows = skip => { const px = paint(music('Hello', 'Adele', 0, skip)); return [colourAt(px, 4 + 3 * 4 + 5 * 4, 33), colourAt(px, 4 + 21 * 4, 33)]; };
  assert.deepEqual(arrows(0), [D.GREY, D.GREY]);
  assert.deepEqual(arrows(1), [D.GREY, D.YELLOW]);
  assert.deepEqual(arrows(-1), [D.YELLOW, D.GREY]);
});

// The names say what is shown. A new hash after a wanted change is in the failure message.
const PAGES = {
  'clock with signal': [c => D.face(c, at, 79, true, SIGNS), '49056c791098b10b'],
  'clock without signs': [c => D.face(c, at, 79, true, null), '4492de365e540b99'],
  'clock, colon off': [c => D.face(c, at, 79, false, null), 'd07bc5edafdd3209'],
  'clock, 12 hours': [c => twelve.face(c, at, 100, true, null), 'ce483dd03ea9c652'],
  'clock, battery low': [c => D.face(c, at, 7, true, SIGNS), 'fd7e10af91c6faff'],
  'clock, plane': [c => D.face(c, at, 79, true, { mobile: 'plane', wifi: 1 }), 'af90b3c4b56190f5'],
  'clock, no SIM': [c => D.face(c, at, 79, true, { mobile: 'none', wifi: 2 }), 'd33336ea680411dc'],
  'clock, 5G': [c => D.face(c, at, 79, true, { mobile: 'bars', bars: 1, kind: '5G', wifi: 0 }), 'fe6ea66fd4f63e7b'],
  'clock, 3G': [c => D.face(c, at, 79, true, { mobile: 'bars', bars: 5, kind: '3G', wifi: 0 }), '2c1f409c80ea8da5'],
  'clock, 2G': [c => D.face(c, at, 79, true, { mobile: 'bars', bars: 0, kind: '2G', wifi: 0 }), '525f6f31f50dcffa'],
  'message, WhatsApp': [news('message', 'Mia', 'WhatsApp', { many: '3' }), 'bf9459f29d40b1ee'],
  'message, Signal': [news('message', 'Mia', 'Signal', { tint: '#3a76f0' }), '89d9be81703f6c1c'],
  'message, Viber': [news('message', 'Mia', 'Viber', { tint: '#7c3aed' }), '61f06ec2a3ebacd0'],
  'message, Telegram': [news('message', 'Mia', 'Telegram', { tint: '#0ea5e9', many: '12' }), '67e7e7b8d2e0bc84'],
  'message, mail': [news('message', 'Mia', 'Gmail', { tint: '#eab308' }), '1b934851969fe050'],
  'message, bubble': [news('message', 'Goal', 'Sport', { tint: '#a8a8a8' }), 'c497fffd2def98fe'],
  'message, group': [news('message', 'Family: Mia', 'WhatsApp'), 'b71e57832acf85c0'],
  'message, long name': [news('message', LONG, 'WhatsApp'), '5d971047990d53cc'],
  'message, long name, one line on': [news('message', LONG, 'WhatsApp', { from: 1 }), '2c67e983819aa896'],
  'missed call': [news('missed', 'Marko', ''), '8abe207948617b96'],
  'missed call, number': [news('missed', '+385 91 234 56789', '', { many: '2' }), '9ceae197ee7d35e8'],
  'call': [news('call', 'Mia', 'WhatsApp'), '37fc71dec2815d88'],
  'call, waves off': [news('call', 'Mia', 'WhatsApp', { blink: false }), '4dec734afab4ae91'],
  'clear message': [c => D.clear(c, D.clearLines('message', 'Mia', 'WhatsApp'), false), '74566d7ef11ccdcf'],
  'clear, group': [c => D.clear(c, D.clearLines('message', 'Family: Mia', 'WhatsApp'), false), '307b03197860e3cf'],
  'cleared': [c => D.clear(c, D.clearLines('message', 'Mia', 'WhatsApp'), true), 'b6d412599c24d57e'],
  'music': [music('Last Ninja 2', 'Matt Gray', 0, 0), '8f57dbd1358f104c'],
  'music, next': [music('Last Ninja 2', 'Matt Gray', 0, 1), 'dbf13051fd11958c'],
  'music, heart': [music('I ♥ You', '', 0, 0), '4b193a5cebb67372'],
  'music, long name, one line on': [music(LONG + ' And Sings All Day', 'Matt Gray', 1, -1), '813265b7d94291a5'],
  'alarm': [c => D.alarm(c, 7, 0, 'TUE 22', false), '80c4cff99a53b019'],
  'alarm rings': [c => D.alarm(c, 7, 0, 'ALARM', true), '1e5a63a0e8165915'],
  'alarm snoozed': [c => D.alarm(c, 7, 9, 'SNOOZE', false), '505cff84bfd8bd88'],
  'weather, sun': [weather(0, true, 0), '2c557984f6306327'],
  'weather, sun, other rays': [weather(0, true, 3), 'a6b9e638f0c0fc51'],
  'weather, moon': [weather(0, false, 0), '592d608afddfb690'],
  'weather, partly by day': [weather(2, true, 0), '0196acca83a1ab9c'],
  'weather, partly by night': [weather(2, false, 0), '441f08c1d31d139b'],
  'weather, cloud': [weather(3, true, 0), '66ebf57af9f3690e'],
  'weather, fog': [weather(45, true, 4), 'bed5b8f33c385c0e'],
  'weather, rain': [weather(61, true, 3), 'd52d36f45ede37f4'],
  'weather, snow': [weather(71, true, 3), '3c53e9fe8627b4d5'],
  'weather, storm': [weather(95, true, 0), '4f1048e6ed877988'],
  'weather, storm, no flash': [weather(95, true, 1), '098d1052037d2f93'],
  'weather, below zero': [weather(71, false, 0, { now: -12, high: -3, low: -15 }), 'c695fd14ab6467cd'],
  'weather, long city': [weather(3, true, 0, { city: 'San Francisco de Macorís' }), 'b3e59ecd7337dc4d'],
  'weather, long city, next line': [weather(3, true, 8, { city: 'San Francisco de Macorís' }), 'bb4391b88315de86'],
};

for (const [name, [draw, expected]] of Object.entries(PAGES))
  test(`page: ${name}`, () => assert.equal(hash(paint(draw)), expected));

test('no two pages are the same', () => {
  assert.equal(new Set(Object.values(PAGES).map(([draw]) => hash(paint(draw)))).size, Object.keys(PAGES).length);
});
