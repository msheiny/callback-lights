// The committed outputs of dev/site.js and dev/front-preview.js are what the scripts make now.
// They run in a temporary copy of the files they read. The bytes of the PNGs depend on Node's zlib: Node 24.
const test = require('node:test'), assert = require('node:assert/strict');
const fs = require('node:fs'), os = require('node:os'), path = require('node:path'), zlib = require('node:zlib');
const { execFileSync } = require('node:child_process');
const { ROOT } = require('./support/repo');

const INPUTS = ['AndroidManifest.xml', 'CHANGELOG.md', 'assets', 'dev', 'docs', 'helper/front', 'licenses'];
const FOOTER = /<footer[\s\S]*<\/footer>/, VERSION = /(<span id="latest">)[^<]*/;

function copy(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'callback-lights-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  for (const input of INPUTS) fs.cpSync(path.join(ROOT, input), path.join(dir, input), { recursive: true });
  return dir;
}
const run = (dir, script) => execFileSync(process.execPath, [path.join(dir, script)], { encoding: 'utf8', stdio: 'pipe' });
const remove = (dir, files) => files.forEach(file => fs.rmSync(path.join(dir, file)));
function spoil(dir, file, pattern, text) {
  const at = path.join(dir, file), old = fs.readFileSync(at, 'utf8');
  assert.match(old, pattern, file);
  fs.writeFileSync(at, old.replace(pattern, text));
}
function files(dir) {
  return fs.readdirSync(dir, { recursive: true, withFileTypes: true }).filter(e => e.isFile()).map(e => path.relative(dir, path.join(e.parentPath, e.name))).sort();
}
// The picture in a PNG without its compression: its header, palette and rows
function picture(png) {
  const parts = [], data = [];
  for (let at = 8; at < png.length; at += 12 + png.readUInt32BE(at)) {
    const type = png.toString('latin1', at + 4, at + 8), body = png.subarray(at + 8, at + 8 + png.readUInt32BE(at));
    if (type === 'IDAT') data.push(body); else parts.push(Buffer.from(type), body);
  }
  return Buffer.concat([...parts, zlib.inflateSync(Buffer.concat(data))]);
}
function same(dir, folder) {
  assert.deepEqual(files(path.join(dir, folder)), files(path.join(ROOT, folder)), `the files in ${folder}`);
  for (const name of files(path.join(ROOT, folder))) {
    const file = path.join(folder, name), made = fs.readFileSync(path.join(dir, file)), committed = fs.readFileSync(path.join(ROOT, file));
    if (made.equals(committed)) continue;
    const packed = name.endsWith('.png') && picture(made).equals(picture(committed));
    assert.fail(packed ? `${file}: the same picture, compressed differently. Node 24 is expected, this is ${process.version}` : `${file} is out of date: run its script in dev/`);
  }
}

test('dev/site.js makes the committed website', t => {
  const dir = copy(t);
  remove(dir, ['docs/draw.js', 'docs/changes.html', 'docs/share.png', 'docs/SourceSans3-Regular.ttf', 'docs/SourceSans3-OFL.txt']);
  spoil(dir, 'docs/index.html', VERSION, '$1old');
  spoil(dir, 'docs/battery.html', FOOTER, '<footer></footer>');
  spoil(dir, 'docs/guide.html', FOOTER, '<footer></footer>');
  run(dir, 'dev/site.js');
  same(dir, 'docs');
});

test('dev/site.js refuses a version without a changelog entry', t => {
  const dir = copy(t);
  spoil(dir, 'AndroidManifest.xml', /android:versionName="[^"]+"/, 'android:versionName="99.0"');
  assert.throws(() => run(dir, 'dev/site.js'), /CHANGELOG\.md has no entry for 99\.0 on top/);
});

test('dev/front-preview.js makes the committed pictures', t => {
  const dir = copy(t);
  remove(dir, ['docs/front.png', ...files(path.join(dir, 'assets/front')).map(name => path.join('assets/front', name))]);
  run(dir, 'dev/front-preview.js');
  same(dir, 'assets');
  same(dir, 'docs');
});

test('the letters and widths printed for letters.png are the ones in the app', t => {
  const [, letters, widths] = /^LETTERS = (".*"), WIDTHS = (".*")$/m.exec(run(copy(t), 'dev/front-preview.js'));
  const src = path.join(ROOT, 'src'), java = files(src).filter(f => f.endsWith('.java')).map(f => fs.readFileSync(path.join(src, f), 'utf8')).join('\n');
  assert.ok(java.includes(letters), 'LETTERS');
  assert.ok(java.includes(widths), 'WIDTHS');
});
