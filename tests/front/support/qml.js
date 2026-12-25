// Cuts functions out of a QML file, which needs Sailfish to load, and runs them with stubs.
const { read } = require('./repo');

function parses(text) {
  try { new Function(`return (${text}\n)`); return true; } catch { return false; }
}

// The text of one function of the QML root, so indented by four spaces. It ends at the first line where
// it parses.
function sliceFunction(source, name) {
  const lines = source.split('\n'), starts = [];
  lines.forEach((line, i) => { if (new RegExp(`^ {4}function ${name}\\(`).test(line)) starts.push(i); });
  if (starts.length !== 1) throw new Error(`function ${name}: expected once in the QML, found ${starts.length} times`);
  let text = '';
  for (let i = starts[0]; i < lines.length; i++) {
    text += lines[i] + '\n';
    if (parses(text)) return text;
  }
  throw new Error(`function ${name}: its end was not found`);
}

// An object holding the functions and the stubs, which the functions see as QML properties, also under
// the name root. A name that is neither a stub nor a JavaScript global is an error, read or written.
function sliceQml(file, names, stubs = {}) {
  const source = read(file);
  const target = { ...stubs };
  const scope = new Proxy(target, {
    has: (t, key) => typeof key === 'string',
    get(t, key) {
      if (key === Symbol.unscopables) return undefined;
      if (key in t) return t[key];
      if (key in globalThis) return globalThis[key];
      throw new ReferenceError(`${String(key)} has no stub`);
    },
    set(t, key, value) {
      if (!(key in t)) throw new ReferenceError(`${String(key)} is set but has no stub`);
      t[key] = value;
      return true;
    },
  });
  target.root = scope;
  for (const name of names) target[name] = new Function('scope', `with (scope) { return (${sliceFunction(source, name)}\n) }`)(scope);
  return target;
}

// Date with a clock that stands still at the given local time; at() moves it.
function clockAt(...local) {
  let now = new Date(...local).getTime();
  return class extends Date {
    constructor(...args) { super(...(args.length ? args : [now])); }
    static now() { return now; }
    static at(...next) { now = next.length > 1 ? new Date(...next).getTime() : next[0]; }
  };
}

module.exports = { sliceFunction, sliceQml, clockAt };
