// Vyrenderuje deck: shots/NN.png (každý krok každého slidu) a deck.pdf (záloha bez animací, 1 krok = 1 stránka).
// Kontroluje písma, přetečení a chyby v konzoli (WebGL běží přes SwiftShader, bez GPU).
// Spuštění: NODE_PATH=<node_modules s playwright> node pitch/deck/render.js
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

(async () => {
  const args = ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'];
  let b;
  try { b = await chromium.launch({ args }); } catch (e) { b = await chromium.launch({ channel: 'chrome', args }); }
  const p = await b.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  p.on('console', (m) => { if (['error', 'warning'].includes(m.type()) && !/deprecated/.test(m.text())) console.log('konzole:', m.text().slice(0, 200)); });
  p.on('pageerror', (e) => console.log('CHYBA:', e.message));
  await p.goto('file://' + path.join(__dirname, 'index.html') + '?still');
  await p.evaluate(() => document.fonts.ready);
  await p.evaluate(() => window.IrisGlasses && IrisGlasses.ready.then(() => true));
  const fonts = await p.evaluate(() => [...document.fonts].filter((f) => f.status === 'loaded').map((f) => f.family + ' ' + f.weight));
  console.log('písma:', fonts.join(', ') || 'ŽÁDNÉ – chybí fonts/?');

  const overflow = await p.evaluate(() => [...document.querySelectorAll('.slide')].map((s, i) => {
    const r = s.getBoundingClientRect();
    const bad = [...s.querySelectorAll('*')].filter((e) => {
      if (e.closest('svg') || e.tagName === 'CANVAS') return false;
      const q = e.getBoundingClientRect();
      return q.width > 0 && (q.left < r.left - 1 || q.right > r.right + 1 || q.bottom > r.bottom + 1 || e.scrollWidth > e.clientWidth + 2);
    }).map((e) => e.tagName + '.' + e.className + ':' + (e.textContent || '').trim().slice(0, 40));
    return { slide: i + 1, bad };
  }).filter((x) => x.bad.length));
  console.log(overflow.length ? 'PŘETEČENÍ: ' + JSON.stringify(overflow, null, 1) : 'bez přetečení');

  const { count, steps } = await p.evaluate(() => ({ count: window.deck.count, steps: window.deck.steps }));
  const dir = path.join(__dirname, 'shots');
  fs.mkdirSync(dir, { recursive: true });
  const pages = [];
  let n = 0;
  for (let i = 0; i < count; i++) {
    for (let st = 0; st <= steps[i]; st++) {
      await p.evaluate(([i, st]) => window.deck.go(i, st, true), [i, st]);
      await p.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
      await p.evaluate(() => window.deck.renderGL());
      await p.waitForTimeout(250);
      n++;
      const name = String(n).padStart(2, '0') + `-s${i + 1}` + (steps[i] ? `-${st}` : '');
      await p.screenshot({ path: path.join(dir, name + '.png') });
      pages.push((await p.screenshot({ type: 'jpeg', quality: 90 })).toString('base64'));
    }
  }

  const pdf = await b.newPage();
  await pdf.setContent('<style>@page{size:1920px 1080px;margin:0}body{margin:0}img{display:block;width:1920px;height:1080px;break-after:page}</style>' +
    pages.map((d) => `<img src="data:image/jpeg;base64,${d}">`).join(''));
  await pdf.pdf({ path: path.join(__dirname, 'deck.pdf'), width: '1920px', height: '1080px', printBackground: true });
  console.log('snímků:', n, '→ shots/, deck.pdf');
  await b.close();
})();
