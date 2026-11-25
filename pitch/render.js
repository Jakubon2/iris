// Vyrenderuje slides.html → slides.pdf a kontrolní screenshoty (shots/NN.png). Kontroluje přetečení.
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  await p.goto('file://' + path.join(__dirname, 'slides.html'));
  await p.evaluate(() => document.fonts.ready);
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
  fs.mkdirSync(path.join(__dirname, 'shots'), { recursive: true });
  const n = await p.locator('.slide').count();
  for (let i = 0; i < n; i++) await p.locator('.slide').nth(i).screenshot({ path: path.join(__dirname, 'shots', String(i + 1).padStart(2, '0') + '.png') });
  await p.pdf({ path: path.join(__dirname, 'slides.pdf'), width: '1920px', height: '1080px', printBackground: true });
  console.log('slidů:', n);
  await b.close();
})();
