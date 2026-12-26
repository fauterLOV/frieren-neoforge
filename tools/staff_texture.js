'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { deflateSync, crc32 } = require('node:zlib');
const assert = require('node:assert/strict');
const textures = path.resolve(__dirname, '../src/main/resources/assets/frieren/textures');
const uv = JSON.parse(fs.readFileSync(0, 'utf8'));
const size = 360;
const atlas = fs.readFileSync(path.resolve(__dirname, '../docs/models/Staff.png'));
assert.equal(atlas.readUInt32BE(16), size);
assert.equal(atlas.readUInt32BE(20), size);
const palette = {
  gold: ['77522e', '946c36', 'b58d4e', 'c19a55', 'd1ae67', 'e6c781', 'f0d999', 'fff0bb'],
  red: ['3c0d19', '59101f', '681322', '7b1924', '8e1d29', 'a92737', 'bd3543', 'db4b51'],
  ruby: ['4a0817', '680a19', '800b1f', '9a1127', 'a51626', 'd72840', 'cf3145', 'ff6870', 'ffadb5', 'ffebd9'],
};
const gold = palette.gold;
const red = palette.red;
const ruby = palette.ruby;

function chunk(type, data) {
  const chunkBytes = Buffer.alloc(data.length + 12);
  chunkBytes.writeUInt32BE(data.length);
  chunkBytes.write(type, 4, 'ascii');
  data.copy(chunkBytes, 8);
  chunkBytes.writeUInt32BE(crc32(chunkBytes.subarray(4, -4)), data.length + 8);
  return chunkBytes;
}

function png(pixels, side) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(side);
  header.writeUInt32BE(side, 4);
  header[8] = 8;
  header[9] = 6;
  const stride = side * 4;
  const rows = Buffer.alloc((stride + 1) * side);
  for (let row = 0; row < side; row++) {
    pixels.copy(rows, row * (stride + 1) + 1, row * stride, (row + 1) * stride);
  }
  return Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', header),
    chunk('IDAT', deflateSync(rows, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

function pixel(buffer, offset, color) {
  assert.match(color, /^[0-9a-f]{6}$/);
  buffer.writeUInt32BE(parseInt(color + 'ff', 16), offset);
}

// Use the supplied UV panel at its displayed size, preserving the RGB data.
for (const [name, [l,t,r,b]] of Object.entries(uv)) {
  assert.ok(Math.min(l,t,r,b) >= 0 && Math.max(l,t,r,b) <= size && l !== r && t !== b, name);
}
const entityFile = path.join(textures, 'entity/staff.png');
if (process.argv.includes('--check')) assert.ok(fs.readFileSync(entityFile).equals(atlas), 'Outdated ' + entityFile);
else fs.writeFileSync(entityFile, atlas);
console.log('staff atlas', size + 'x' + size, atlas.length + ' bytes');

function output(name, pixels, side, filename = 'staff.png') {
  const file = path.join(textures, name, filename);
  const data = png(pixels, side);
  if (process.argv.includes('--check')) assert.ok(fs.readFileSync(file).equals(data), 'Outdated ' + file);
  else fs.writeFileSync(file, data);
  console.log(name, side + 'x' + side, data.length + ' bytes');
}


const particles = Buffer.alloc(16 * 16 * 4);
for (let row = 0; row < 16; row++) {
  for (let col = 0; col < 16; col++) {
    const material = col < 4 || col > 12 ? gold : red;
    const band = [3, 5, 6, 4, 2, 3, 4, 4, 5, 5, 4, 3, 2, 4, 6, 4][col];
    pixel(particles, (row * 16 + col) * 4, material[band + ((row + 3*col)%13 === 1 ? 1 : 0)]);
  }
}
output('item', particles, 16);

// The projected mesh loses both ribbons and most of the crescent at GUI scale.
// Keep the gold points, setting and shaft on the same 32-pixel grid.
const icon = Buffer.alloc(32 * 32 * 4);
const ink = { a: gold[0], b: gold[2], c: gold[4], d: gold[5], e: gold[6], f: gold[7],
  r: red[1], s: red[3], t: red[5], u: red[6], v: ruby[2], w: ruby[4], x: ruby[6], y: ruby[8], z: ruby[9] };
function stamp(x, y, lines) {
  lines.forEach((line, dy) => [...line].forEach((symbol, dx) => {
    if (symbol !== '.') pixel(icon, 4 * ((y + dy) * 32 + x + dx), ink[symbol]);
  }));
}
for (let p = 12; p <= 28; p++) stamp(p - 1, p, ['rst']);
stamp(25, 25, ['...eb', '..ec', '.edbe', 'cbcec', '..dcb', '..ba']);
stamp(10, 10, ['..eb', '.fcd', 'ecaed', 'bcdba', '..ba']);
stamp(1, 1, [
  '....cdeee',
  '...efddcb',
  '..efca......e',
  '.efbd.......dc',
  'cfc.c.d.....ed',
  'edb..cxwc...dc',
  'ec..dxzxva..cb',
  'dc..cxwwvb..cb',
  'cb...bvvb...ca',
  '.db.d.bb.d.db',
  '.btr.....bdb',
  '..suts..dcba',
  '...rstuurb',
  '.....rstr',
  '......ststr',
  '......rts.sr',
  '.......st..sr',
  '.......rt...r',
  '........s',
  '........rt',
  '.........r',
]);
output('item', icon, 32, 'staff_icon.png');

