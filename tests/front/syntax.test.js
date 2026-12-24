// The scripts of the website parse. They are not run: they need a browser.
const test = require('node:test'), vm = require('node:vm');
const { read } = require('./support/repo');

for (const file of ['docs/site.js', 'docs/guide.js']) test(`${file} parses`, () => { new vm.Script(read(file), { filename: file }); });
