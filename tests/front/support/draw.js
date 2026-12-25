// Loads helper/front/Draw.js outside QML and paints its pages into an array of pixels.
const crypto = require('node:crypto');
const { read } = require('./repo');

const WIDTH = 128, HEIGHT = 160;

// Everything declared at the top level of Draw.js. A fresh copy each time: setTwelve() changes one.
function loadDraw() {
  const source = read('helper/front/Draw.js').replace(/^\.pragma library$/m, '');
  const names = [...source.matchAll(/^(?:function|var) (\w+)/gm)].map(m => m[1]);
  const consts = [...source.matchAll(/^var (WHITE = .*)$/gm)].flatMap(m => [...m[1].matchAll(/(\w+) = "/g)].map(c => c[1]));
  const Qt = { rgba: (r, g, b, a) => ({ r, g, b, a }) };
  return new Function('Qt', `${source}\nreturn { ${[...new Set([...names, ...consts])].join(', ')} }`)(Qt);
}

// A canvas with only what the pages use. Rectangles are clipped to the panel; anything that is not a
// whole pixel or a #rrggbb colour is an error.
function paint(draw) {
  const pixels = new Uint32Array(WIDTH * HEIGHT);
  draw({
    fillStyle: '#000000',
    fillRect(x, y, w, h) {
      if (![x, y, w, h].every(Number.isInteger)) throw new Error(`fillRect off the pixel grid: ${[x, y, w, h]}`);
      if (!/^#[0-9a-f]{6}$/.test(this.fillStyle)) throw new Error(`not a #rrggbb colour: ${this.fillStyle}`);
      const colour = parseInt(this.fillStyle.slice(1), 16);
      for (let j = Math.max(0, y); j < Math.min(HEIGHT, y + h); j++)
        for (let i = Math.max(0, x); i < Math.min(WIDTH, x + w); i++) pixels[j * WIDTH + i] = colour;
    },
  });
  return pixels;
}

const colourAt = (pixels, x, y) => '#' + pixels[y * WIDTH + x].toString(16).padStart(6, '0');

// Which cells of the 30 x 40 dot board have the colour, as text: rows from..to, '#' or '.'
function dotRows(pixels, colour, from, to) {
  const rows = [];
  for (let r = from; r <= to; r++) {
    let row = '';
    for (let c = 0; c < 30; c++) row += colourAt(pixels, 4 + c * 4, 1 + r * 4) === colour ? '#' : '.';
    rows.push(row);
  }
  return rows;
}

function hash(pixels) {
  const bytes = Buffer.alloc(pixels.length * 3);
  pixels.forEach((colour, i) => bytes.writeUIntBE(colour, i * 3, 3));
  return crypto.createHash('sha256').update(bytes).digest('hex').slice(0, 16);
}

module.exports = { loadDraw, paint, colourAt, dotRows, hash };
