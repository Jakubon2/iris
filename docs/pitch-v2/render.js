// Vyrenderuje tym.html (pitch v2 pro tým) → pitch-v2-pro-tym.pdf a kontrolní screenshoty shots/NN.png. Kontroluje přetečení.
// Stejně jako pitch/render.js; navíc čeká na lokální Geist a při chybě Chromia z Playwrightu zkusí systémový Chrome.
// Spuštění: NODE_PATH=<node_modules s playwright> node docs/pitch-v2/render.js [jméno]
//   bez jména: tym.html → pitch-v2-pro-tym.pdf, shots/
//   video-higgsfield: video-higgsfield.html → video-higgsfield.pdf, shots-video-higgsfield/
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const name = process.argv[2] || 'tym';
const outPdf = name === 'tym' ? 'pitch-v2-pro-tym.pdf' : name + '.pdf';
const shotsDir = name === 'tym' ? 'shots' : 'shots-' + name;
(async () => {
  let b;
  try { b = await chromium.launch(); } catch (e) { b = await chromium.launch({ channel: 'chrome' }); }
  const p = await b.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  await p.goto('file://' + path.join(__dirname, name + '.html'));
  await p.evaluate(() => document.fonts.ready);
  const fonts = await p.evaluate(() => [...document.fonts].filter(f => f.status === 'loaded').map(f => f.family + ' ' + f.weight));
  console.log('písma:', fonts.join(', ') || 'ŽÁDNÉ – chybí fonts/?');
  const overflow = await p.evaluate(() =>
    [...document.querySelectorAll('.slide')].map((s, i) => {
      const r = s.getBoundingClientRect();
      const bad = [...s.querySelectorAll('*')].filter(e => {
        const q = e.getBoundingClientRect();
        return q.width > 0 && (q.right > r.right + 1 || q.bottom > r.bottom + 1 || e.scrollWidth > e.clientWidth + 2);
      }).map(e => e.tagName + ':' + (e.textContent || '').trim().slice(0, 40));
      return { slide: i + 1, bad };
    }).filter(x => x.bad.length));
  console.log(overflow.length ? 'PŘETEČENÍ: ' + JSON.stringify(overflow, null, 1) : 'bez přetečení');
  fs.mkdirSync(path.join(__dirname, shotsDir), { recursive: true });
  const n = await p.locator('.slide').count();
  for (let i = 0; i < n; i++) await p.locator('.slide').nth(i).screenshot({ path: path.join(__dirname, shotsDir, String(i + 1).padStart(2, '0') + '.png') });
  await p.pdf({ path: path.join(__dirname, outPdf), width: '1920px', height: '1080px', printBackground: true });
  console.log('slidů:', n);
  await b.close();
})();
