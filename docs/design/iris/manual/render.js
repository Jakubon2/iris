// Vyrenderuje manual.html (brand manuál Iris) → manual.pdf a kontrolní screenshoty shots/NN.png. Kontroluje přetečení.
// Upravená kopie docs/pitch-v2/render.js: čeká na lokální Geist + ikony a na vykreslení canvasů (window.__ready),
// předtím nafotí dvě tiskoviny z ../tiskoviny/ do img/ (kartička pro porotu, podvodná SMS), aby manuál ukazoval jejich aktuální podobu.
// Spuštění: NODE_PATH=<node_modules s playwright> node docs/design/iris/manual/render.js
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const dir = __dirname;
(async () => {
  let b;
  try { b = await chromium.launch(); } catch (e) { b = await chromium.launch({ channel: 'chrome' }); }

  // 1) Tiskoviny → img/ (2×)
  fs.mkdirSync(path.join(dir, 'img'), { recursive: true });
  const t = await b.newPage({ viewport: { width: 900, height: 1300 }, deviceScaleFactor: 2 });
  await t.goto('file://' + path.join(dir, '../tiskoviny/karticky-porota.html'));
  await t.evaluate(() => document.fonts.ready);
  await t.locator('.card').first().screenshot({ path: path.join(dir, 'img/tisk-karticka.png') });
  await t.goto('file://' + path.join(dir, '../tiskoviny/podvodna-sms.html'));
  await t.evaluate(() => document.fonts.ready);
  await t.locator('.phone').first().screenshot({ path: path.join(dir, 'img/tisk-sms.png') });
  await t.close();

  // 2) Manuál
  const p = await b.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  await p.goto('file://' + path.join(dir, 'manual.html'));
  await p.evaluate(() => document.fonts.ready);
  await p.waitForFunction(() => window.__ready === true, null, { timeout: 15000 });
  await p.evaluate(() => Promise.all([...document.images].map(i => i.complete ? 0 : new Promise(r => { i.onload = i.onerror = r; }))));
  const fonts = await p.evaluate(() => [...document.fonts].filter(f => f.status === 'loaded').map(f => f.family + ' ' + f.weight));
  console.log('písma:', fonts.join(', ') || 'ŽÁDNÉ – chybí fonty?');
  const broken = await p.evaluate(() => [...document.images].filter(i => !i.naturalWidth).map(i => i.getAttribute('src')));
  console.log(broken.length ? 'CHYBÍ OBRÁZKY: ' + broken.join(', ') : 'obrázky v pořádku');
  const overflow = await p.evaluate(() =>
    [...document.querySelectorAll('.slide')].map((s, i) => {
      const r = s.getBoundingClientRect();
      const bad = [...s.querySelectorAll('*')].filter(e => {
        if (e.closest('svg') && e.tagName.toLowerCase() !== 'svg') return false; // vnitřek SVG ořezává viewBox
        const q = e.getBoundingClientRect();
        return q.width > 0 && (q.right > r.right + 1 || q.bottom > r.bottom + 1 || q.left < r.left - 1 || e.scrollWidth > e.clientWidth + 2);
      }).map(e => e.tagName + '.' + (e.className && e.className.baseVal === undefined ? e.className : '') + ':' + (e.textContent || '').trim().slice(0, 40));
      return { slide: i + 1, bad };
    }).filter(x => x.bad.length));
  console.log(overflow.length ? 'PŘETEČENÍ: ' + JSON.stringify(overflow, null, 1) : 'bez přetečení');
  fs.mkdirSync(path.join(dir, 'shots'), { recursive: true });
  const n = await p.locator('.slide').count();
  for (let i = 0; i < n; i++) await p.locator('.slide').nth(i).screenshot({ path: path.join(dir, 'shots', String(i + 1).padStart(2, '0') + '.png') });
  await p.pdf({ path: path.join(dir, 'manual.pdf'), width: '1920px', height: '1080px', printBackground: true });
  console.log('stran:', n);
  await b.close();
})();
