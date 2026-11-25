// Vyrenderuje print/rekvizity.html do print/rekvizity.pdf (A4) a volitelně screenshoty stránek.
// node tools/render_print.js [složka-pro-screenshoty]
const { chromium } = require('playwright');
const path = require('path');

(async () => {
  const dir = path.resolve(__dirname, '..', 'print');
  const shots = process.argv[2];
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 900, height: 1200 }, deviceScaleFactor: 1 });
  await page.goto('file://' + path.join(dir, 'rekvizity.html'));
  await page.waitForLoadState('networkidle');
  const sizes = await page.evaluate(() =>
    [...document.querySelectorAll('img.qr')].map((i) => ({
      src: i.getAttribute('src'),
      cm: ((i.getBoundingClientRect().width / 96) * 2.54).toFixed(1),
      natural: i.naturalWidth,
    })),
  );
  console.log(JSON.stringify(sizes));
  await page.pdf({
    path: path.join(dir, 'rekvizity.pdf'),
    format: 'A4',
    printBackground: true,
    margin: { top: '0', right: '0', bottom: '0', left: '0' },
    preferCSSPageSize: true,
  });
  if (shots) {
    const pages = await page.$$('section.page');
    for (let i = 0; i < pages.length; i++) {
      await pages[i].screenshot({ path: path.join(shots, `page${i + 1}.png`) });
    }
    console.log('pages', pages.length);
  }
  await browser.close();
})();
