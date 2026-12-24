// Draws the app icon, which is the Android one, in each size: node tools/make-icons.mjs
import { createRequire } from 'node:module';
import { writeFileSync } from 'node:fs';
const { chromium } = createRequire('/')('playwright');
const picture = (box, corner) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${box}"><defs>
<linearGradient id="s" gradientUnits="userSpaceOnUse" x1="44" y1="14" x2="64" y2="100"><stop stop-color="#1C1129"/><stop offset=".42" stop-color="#3C2148"/><stop offset=".74" stop-color="#8A3B5C"/><stop offset="1" stop-color="#E59A6E"/></linearGradient>
<linearGradient id="m" gradientUnits="userSpaceOnUse" x1="72" y1="36" x2="50" y2="80"><stop stop-color="#FFF8EA"/><stop offset="1" stop-color="#FBDDAA"/></linearGradient></defs>
<rect x="${corner ? 18 : 0}" y="${corner ? 18 : 0}" width="${corner ? 72 : 108}" height="${corner ? 72 : 108}" rx="${corner}" fill="url(#s)"/>
<circle cx="54" cy="54" r="24" fill="#F4EAF2" fill-opacity=".14"/>
<path d="M62 31.37A24 24 0 1 1 33.1 65.8A22.5 22.5 0 1 0 62 31.37z" fill="url(#m)"/></svg>`;
const rounded = picture('18 18 72 72', 16), full = picture('12 12 84 84', 0);
writeFileSync('icons/icon.svg', rounded);
const browser = await chromium.launch();
for (const [name, size, svg] of [['icon-192', 192, rounded], ['icon-512', 512, rounded], ['icon-maskable-512', 512, full], ['icon-180', 180, full]]) {
  const page = await browser.newPage({ viewport: { width: size, height: size } });
  await page.setContent(`<style>body{margin:0}svg{display:block}</style>${svg}`);
  await page.screenshot({ path: `icons/${name}.png`, omitBackground: true });
}
await browser.close();
