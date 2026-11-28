// Vyrenderuje print/ukazka/index.html do print/ukazka/ukazka.pdf (A4) a vypíše velikost QR v cm.
// Volitelně uloží do složky screenshoty stran (pageN.png, 2×) a viditelný text stran (pageN.txt) pro kontrolu LinkGuardem.
// Spuštění: NODE_PATH=<node_modules s playwright> node print/ukazka/render.js [složka-pro-screenshoty]
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

(async () => {
  const shots = process.argv[2];
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 900, height: 1200 }, deviceScaleFactor: 2 });
  page.on('pageerror', (e) => console.log('CHYBA:', e.message));
  await page.goto('file://' + path.join(__dirname, 'index.html'));
  await page.waitForLoadState('networkidle');
  await page.evaluate(() => document.fonts.ready);
  const qr = await page.evaluate(() =>
    [...document.querySelectorAll('img')].filter((i) => /qr\//.test(i.getAttribute('src'))).map((i) => ({
      src: i.getAttribute('src'),
      cm: ((i.getBoundingClientRect().width / 96) * 2.54).toFixed(1),
      loaded: i.naturalWidth > 0,
    })),
  );
  console.log('QR:', JSON.stringify(qr));
  await page.pdf({
    path: path.join(__dirname, 'ukazka.pdf'),
    format: 'A4',
    printBackground: true,
    margin: { top: '0', right: '0', bottom: '0', left: '0' },
    preferCSSPageSize: true,
  });
  if (shots) {
    fs.mkdirSync(shots, { recursive: true });
    const pages = await page.$$('section.page');
    for (let i = 0; i < pages.length; i++) {
      await pages[i].screenshot({ path: path.join(shots, `page${i + 1}.png`) });
      fs.writeFileSync(path.join(shots, `page${i + 1}.txt`), await pages[i].innerText());
    }
    console.log('stran:', pages.length);
  }
  await browser.close();
})();
