// Render mock-ups at a phone viewport, light and dark.
//   node design/render.mjs <html file or dir under design/> [...]      (default: design/mock and design/final)
// Every <section class="screen" id="state"> becomes design/screens/<screen>/<name>-<state>-<theme>.png
import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

// require() so a globally installed Playwright (NODE_PATH) resolves as well as a local one.
const { chromium } = createRequire(import.meta.url)('playwright');
const here = path.dirname(fileURLToPath(import.meta.url));
const args = process.argv.slice(2);
const roots = args.length ? args.map(a => path.resolve(a)) : [path.join(here, 'mock'), path.join(here, 'final')];
const files = [];
const walk = p => fs.statSync(p).isDirectory() ? fs.readdirSync(p).sort().forEach(f => walk(path.join(p, f))) : p.endsWith('.html') && files.push(p);
roots.forEach(walk);

const browser = await chromium.launch();
for (const theme of ['light', 'dark']) {
  const ctx = await browser.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 2, colorScheme: theme });
  const page = await ctx.newPage();
  for (const file of files) {
    const rel = path.relative(here, file).split(path.sep);          // mock/<screen>/<name>.html | final/<screen>.html
    const isFinal = rel[0] === 'final';
    const screen = isFinal ? path.basename(file, '.html') : rel[1];
    const name = isFinal ? 'final' : path.basename(file, '.html');
    await page.goto(pathToFileURL(file).href);
    const ids = await page.$$eval('section.screen', els => els.map(e => e.id));
    const outDir = path.join(here, 'screens', screen);
    fs.mkdirSync(outDir, { recursive: true });
    for (const [i, id] of ids.entries()) {
      await page.goto(pathToFileURL(file).href + '#' + id);
      await page.evaluate(() => document.fonts.ready);
      // The first state of a final mock-up is the canonical render: final-light.png / final-dark.png.
      const stem = isFinal && i === 0 ? name : `${name}-${id}`;
      await page.screenshot({ path: path.join(outDir, `${stem}-${theme}.png`) });
    }
  }
  await ctx.close();
}
await browser.close();
console.log(`rendered ${files.length} file(s)`);
