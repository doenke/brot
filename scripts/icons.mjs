import { createRequire } from 'node:module';
// sharp comes with the server package.
const sharp = createRequire(new URL('../apps/server/package.json', import.meta.url))('sharp');
import { readFileSync } from 'node:fs';
// Generates the PNG icons from apps/web/public/icon.svg: node scripts/icons.mjs
const dir = new URL('../apps/web/public', import.meta.url).pathname;
const svg = readFileSync(`${dir}/icon.svg`);
for (const [name, size] of [['icon-192.png', 192], ['icon-512.png', 512], ['apple-touch-icon.png', 180]]) {
  await sharp(svg, { density: 300 }).resize(size, size).png().toFile(`${dir}/${name}`);
}
// Maskable: full-bleed background, artwork inside the 80 % safe zone.
const inner = await sharp(svg, { density: 300 }).resize(380, 380).png().toBuffer();
await sharp({ create: { width: 512, height: 512, channels: 4, background: '#2B2118' } }).composite([{ input: inner, gravity: 'center' }]).png().toFile(`${dir}/icon-maskable-512.png`);
