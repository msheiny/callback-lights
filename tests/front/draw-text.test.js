// Draw.js: the functions that turn text, times and codes into something to draw.
const test = require('node:test'), assert = require('node:assert/strict');
const { loadDraw } = require('./support/draw');

const D = loadDraw();

test('two pads to two digits', () => {
  assert.equal(D.two(0), '00');
  assert.equal(D.two(9), '09');
  assert.equal(D.two(10), '10');
});

test('plain drops the separators of a number', () => {
  assert.equal(D.plain('+385 (91) 234-56/78'), '+385912345678');
});

test('twoLines breaks only numbers of more than nine characters', () => {
  assert.equal(D.twoLines('091 234 567'), '091234567');
  assert.equal(D.twoLines('0912345678'), '091 2345678');
  assert.equal(D.twoLines('+385 91 234 5678'), '+38591 2345678');
});

test('clock follows the 24 or 12 hour setting', () => {
  const own = loadDraw(), at = (h, m) => own.clock(new Date(2026, 5, 1, h, m));
  assert.deepEqual([at(0, 5), at(9, 30), at(12, 0), at(18, 40)], ['00:05', '09:30', '12:00', '18:40']);
  own.setTwelve(true);
  assert.deepEqual([at(0, 5), at(9, 30), at(12, 0), at(18, 40)], ['12:05', '9:30', '12:00', '6:40']);
  own.setTwelve(false);
  assert.equal(at(0, 5), '00:05');
});

test('wide counts the columns with one between letters', () => {
  assert.equal(D.wide(D.BIG, '18'), 13);
  assert.equal(D.wide(D.SMALL, '18:40'), 3 + 4 + 1 + 4 + 4 + 4);
  assert.equal(D.wide(D.SMALL, ''), -1);
});

test('every glyph has rows of one width', () => {
  for (const [set, height] of [[D.BIG, 12], [D.SMALL, 5]])
    for (const [letter, rows] of Object.entries(set)) {
      if (letter !== ' ') assert.equal(rows.length, height, `height of ${letter}`);
      assert.equal(new Set(rows.map(r => r.length)).size, 1, `rows of ${letter}`);
      assert.match(rows.join(''), /^[#.]+$/, `cells of ${letter}`);
    }
  for (const [name, rows] of Object.entries(D.SIGNS)) {
    assert.equal(rows.length, 26, name);
    assert.ok(rows.every(r => /^[.cwk]{26}$/.test(r)), name);
  }
});

test('glow mixes white into a colour', () => {
  assert.deepEqual(D.glow([255, 0, 51], 0), { r: 1, g: 0, b: 0.2, a: 1 });
  assert.deepEqual(D.glow([255, 0, 51], 1), { r: 1, g: 1, b: 1, a: 1 });
  assert.equal(D.glow([0, 0, 0], 0.5).g, 0.5);
});

test('word gives the lit cells and the width', () => {
  assert.deepEqual(D.word('i'), {
    cells: [[0, 0, false], [1, 0, false], [2, 0, false], [1, 1, false], [1, 2, false], [1, 3, false], [0, 4, false], [1, 4, false], [2, 4, false]],
    width: 3,
  });
  assert.deepEqual(D.word(''), { cells: [], width: 0 });
  assert.equal(D.word('Mia').width, 5 + 1 + 3 + 1 + 4);
  assert.equal(D.word('N').width, 5, 'the wide N');
});

test('word skips what it has no letter for', () => {
  assert.deepEqual(D.word('A\u4e2dA'), D.word('AA'));
  assert.equal(D.word('\u4e2d').width, 0);
});

test('word sets marks above the letter', () => {
  const above = text => D.word(text).cells.filter(c => c[1] < 0);
  assert.deepEqual(above('Č'), [[0, -3], [3, -3], [1, -2], [2, -2]]);
  assert.deepEqual(above('ć'), [[2, -3], [1, -2]]);
  assert.deepEqual(above('C'), []);
  assert.equal(D.word('Č').width, D.word('C').width);
});

test('word flags the cells of a heart', () => {
  assert.ok(D.word('♥').cells.every(c => c[2] === true));
  assert.ok(D.word('O').cells.every(c => c[2] === false));
});

test('faces turns hearts into one heart', () => {
  for (const heart of ['<3', '<333', '❤', '♡', '\u{1F495}', '\u{1F5A4}', '\u{1F90D}'])
    assert.equal(D.faces(`a ${heart} b`), 'a ♥ b', heart);
});

test('faces leaves out broken hearts, keycaps and typed faces', () => {
  assert.equal(D.faces('a </3 b'), 'a   b');
  assert.equal(D.faces('5\uFE0F\u20E3'), ' ');
  assert.equal(D.faces('hi :-)'), 'hi  ');
  assert.equal(D.faces('hi :D'), 'hi ');
  assert.equal(D.faces('8:30'), '8:30');
  assert.equal(D.faces('note:Do'), 'note:Do');
});

test('latin writes other letters with the ones there are', () => {
  assert.equal(D.latin('Éric Müller'), 'ERIC MULLER');
  assert.equal(D.latin('Љубица Џајић'), 'LJUBICA DŽAJIĆ');
  assert.equal(D.latin('Ωμέγα'), 'OMEGA');
  assert.equal(D.latin('Straße [live] – it’s'), 'STRASSE (LIVE) - IT\'S');
  assert.equal(D.latin('čćšžđ'), 'ČĆŠŽĐ');
  assert.equal(D.latin('中'), '中');
});

test('readable is empty when nothing can be shown', () => {
  assert.equal(D.readable('Mia'), 'Mia');
  assert.equal(D.readable('中文'), '');
});

test('bandName leaves out what video sites add', () => {
  assert.equal(D.bandName('Matt Gray - Topic'), 'MATT GRAY');
  assert.equal(D.bandName('AdeleVEVO'), 'ADELE');
  assert.equal(D.bandName('Topic'), 'TOPIC');
});

test('songName leaves out the band and the notes about the video', () => {
  assert.equal(D.songName('Adele - Hello (Official Video)', 'ADELE'), 'HELLO');
  assert.equal(D.songName('Hello (Live)', 'ADELE'), 'HELLO (LIVE)');
  assert.equal(D.songName('Song [HD]', ''), 'SONG');
  assert.equal(D.songName('(Official Video)', ''), '(OFFICIAL VIDEO)');
});

test('wrap fills lines and cuts words that are too long', () => {
  assert.deepEqual(D.wrap('AAA AAA AAA', 32), ['AAA AAA', 'AAA']); // 14 + 1 + 2 + 1 + 14 columns
  assert.deepEqual(D.wrap('AAA AAA AAA', 31), ['AAA', 'AAA', 'AAA']);
  assert.deepEqual(D.wrap('AAAAA', 14), ['AAA', 'AA']);
  assert.deepEqual(D.wrap('中 A 文', 14), ['A']);
  assert.deepEqual(D.wrap('', 14), []);
});

test('musicLines shares five lines between song and band', () => {
  assert.deepEqual(D.musicLines('Last Ninja 2', 'Matt Gray'), { song: ['LAST NINJA 2'], band: ['MATT GRAY'], room: 4 });
  assert.deepEqual(D.musicLines('Hello', ''), { song: ['HELLO'], band: [], room: 5 });
  const band = 'The Very Long Band Name Orchestra', two = D.musicLines('Hello', band);
  assert.deepEqual(two, { song: ['HELLO'], band: ['THE VERY', 'LONG BAND'], room: 3 });
  const one = D.musicLines('One two three four five six seven eight nine ten', band);
  assert.deepEqual(one, { song: ['ONE TWO', 'THREE FOUR', 'FIVE SIX', 'SEVEN EIGHT', 'NINE TEN'], band: ['THE VERY'], room: 4 });
});

test('newsLines puts the group above the person', () => {
  assert.deepEqual(D.newsLines('message', 'Family: Mia', 'WhatsApp'), { group: ['FAMILY'], who: ['MIA'], room: 3 });
  assert.deepEqual(D.newsLines('missed', 'Family: Mia', ''), { group: [], who: ['FAMILY: MIA'], room: 4 });
});

test('newsLines names the app only when nothing else says it', () => {
  assert.deepEqual(D.newsLines('message', 'Mia', 'WhatsApp').group, []);
  assert.deepEqual(D.newsLines('message', 'Goal', 'Sport'), { group: ['SPORT'], who: ['GOAL'], room: 3 });
  assert.deepEqual(D.newsLines('message', 'Sport today', 'Sport').group, []);
  assert.deepEqual(D.newsLines('call', 'Mia', 'WhatsApp').group, ['WHATSAPP']);
  assert.deepEqual(D.newsLines('call', 'Mia', 'Dialer').group, []);
});

test('newsLines breaks a phone number over two lines', () => {
  assert.deepEqual(D.newsLines('missed', '+385 91 234 5678', '').who, ['+38591', '2345678']);
  assert.deepEqual(D.newsLines('missed', '+385 91 234 56789', '').who, ['+385912', '3456789']);
});

test('newsLines has words for a name without letters', () => {
  assert.deepEqual(D.newsLines('message', '中', '').who, ['NEW MESSAGE']);
  assert.deepEqual(D.newsLines('missed', '中', '').who, ['MISSED CALL']);
  assert.deepEqual(D.newsLines('call', '中', '').who, ['INCOMING', 'CALL']);
  assert.deepEqual(D.newsLines('message', 'Family: 中', 'WhatsApp'), { group: [], who: ['FAMILY'], room: 4 });
});

test('newsLines shortens a long group to what the four lines leave', () => {
  const group = 'The neighbours of the old street committee';
  assert.deepEqual(D.newsLines('message', `${group}: Mia`, 'WhatsApp'), { group: ['THE', 'NEIGHBOURS OF', 'THE OLD..'], who: ['MIA'], room: 1 });
  assert.deepEqual(D.newsLines('message', `${group}: Maximiliana Konstantinopolska Junior`, 'WhatsApp'),
    { group: ['THE..'], who: ['MAXIMILIANA', 'KONSTANTINO', 'POLSKA JUNIOR'], room: 3 });
});

test('sign finds the app by a part of its name', () => {
  assert.equal(D.sign('WhatsApp Business'), D.SIGNS.whatsapp);
  assert.equal(D.sign('Gmail'), D.SIGNS.mail);
  assert.equal(D.sign('Sport'), null);
});

test('clearLines keeps two lines and marks what was cut', () => {
  assert.deepEqual(D.clearLines('message', 'Family: Mia', 'WhatsApp'), { group: ['FAMILY'], who: ['MIA'] });
  assert.deepEqual(D.clearLines('message', 'Mia', 'WhatsApp'), { group: [], who: ['MIA'] });
  assert.deepEqual(D.clearLines('missed', 'One two three four five six seven eight nine ten', ''),
    { group: [], who: ['ONE TWO', 'THREE FOUR..'] });
});

test('sky sorts the WMO codes', () => {
  const kinds = { clear: [0, 1], partly: [2], cloud: [3, 44], fog: [45, 48], rain: [51, 61, 67, 70, 78, 80, 84], snow: [71, 77, 85, 94], storm: [95, 99] };
  for (const [kind, codes] of Object.entries(kinds)) for (const code of codes) assert.equal(D.sky(code), kind, `code ${code}`);
});
