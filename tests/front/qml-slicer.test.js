// The slicer has to fail when a function is renamed, doubled or cut off, or uses something unknown.
const test = require('node:test'), assert = require('node:assert/strict');
const { sliceFunction, sliceQml } = require('./support/qml');

test('a function is cut out whole, past braces in strings, patterns and comments', () => {
  const body = '    function a(x) {      // {\n        if (/[{]/.test("{")) return "}"\n        return x\n    }\n';
  assert.equal(sliceFunction(`Item {\n${body}    property int b: 1\n}`, 'a'), body);
  assert.equal(sliceFunction('Item {\n    function a() { return 1 }   // one\n    function b() { }\n}', 'a'), '    function a() { return 1 }   // one\n');
});

test('functions of inner objects do not count', () => {
  assert.match(sliceFunction('Item {\n    Timer {\n        function a() { return 1 }\n    }\n    function a() { return 2 }\n}', 'a'), /return 2/);
});

test('a missing, doubled or unfinished function is an error', () => {
  assert.throws(() => sliceFunction('Item { }', 'a'), /function a: expected once in the QML, found 0 times/);
  assert.throws(() => sliceFunction('    function a() { }\n    function a() { }\n', 'a'), /found 2 times/);
  assert.throws(() => sliceFunction('    function a() {\n', 'a'), /its end was not found/);
  assert.throws(() => sliceQml('helper/front/Main.qml', ['noSuchFunction']), /noSuchFunction: expected once/);
});

test('a name without a stub is an error', () => {
  assert.throws(() => sliceQml('helper/front/Main.qml', ['start']).start(), /music has no stub/);
  assert.throws(() => sliceQml('helper/front/Main.qml', ['begin']).begin(), /since is set but has no stub/);
});
