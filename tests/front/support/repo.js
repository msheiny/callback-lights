const fs = require('node:fs'), path = require('node:path');

const ROOT = path.join(__dirname, '..', '..', '..');
const read = file => fs.readFileSync(path.join(ROOT, file), 'utf8');

module.exports = { ROOT, read };
