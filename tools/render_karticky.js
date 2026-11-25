// Vyrenderuje print/karticky-porota.html do print/karticky-porota.pdf (A4) a vypíše velikost QR v cm.
// node tools/render_karticky.js
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const dir = path.resolve(__dirname, '..', 'print');
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 900, height: 1200 }, deviceScaleFactor: 1 });
  await page.goto('file://' + path.join(dir, 'karticky-porota.html'));
  await page.waitForLoadState('networkidle');
  const sizes = await page.evaluate(() =>
    [...document.querySelectorAll('img.qr')].map((i) => ({ src: i.getAttribute('src'), cm: ((i.getBoundingClientRect().width / 96) * 2.54).toFixed(1) })),
  );
  console.log(JSON.stringify(sizes));
  await page.pdf({ path: path.join(dir, 'karticky-porota.pdf'), format: 'A4', printBackground: true, preferCSSPageSize: true, margin: { top: '0', right: '0', bottom: '0', left: '0' } });
  await browser.close();
})();
