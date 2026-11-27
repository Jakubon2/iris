// Export návrhů Iris do PNG: každý telefon (.phone) a plátno (.frame) ze všech stránek → png/<stránka>/NN-<popisek>.png (2×),
// plus ikona a logo → png/ikony/. Spuštění: node docs/design/iris/render.js [stránka.html …]
// Potřebuje playwright (stejně jako pitch/render.js) a internet kvůli písmům z Google Fonts.
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const os = require('os');

const DIR = __dirname;
const OUT = path.join(DIR, 'png');
const slug = s => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase()
  .replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 48) || 'obrazovka';

async function launch() {
  try { return await chromium.launch(); } catch { return await chromium.launch({ channel: 'chrome' }); }
}

async function exportPage(browser, file) {
  const p = await browser.newPage({ viewport: { width: 1600, height: 1000 }, deviceScaleFactor: 2 });
  await p.goto('file://' + path.join(DIR, file));
  await p.evaluate(() => document.fonts.ready);
  await p.waitForTimeout(400);
  const items = await p.evaluate(() => {
    const els = [...document.querySelectorAll('.phone, .frame')].filter(e => !e.parentElement.closest('.phone, .frame'));
    return els.map((e, i) => {
      e.setAttribute('data-export', i);
      const shot = e.closest('.shot');
      const cap = shot && shot.querySelector('.cap b');
      return (cap ? cap.textContent : (e.getAttribute('aria-label') || '')).trim();
    });
  });
  if (!items.length) { await p.close(); return 0; }
  const dir = path.join(OUT, path.basename(file, '.html'));
  fs.rmSync(dir, { recursive: true, force: true });
  fs.mkdirSync(dir, { recursive: true });
  for (let i = 0; i < items.length; i++) {
    const name = String(i + 1).padStart(2, '0') + '-' + slug(items[i]) + '.png';
    await p.locator(`[data-export="${i}"]`).screenshot({ path: path.join(dir, name), omitBackground: true });
  }
  await p.close();
  return items.length;
}

async function exportAsset(browser, svg, out, width, bg) {
  const tmp = path.join(os.tmpdir(), 'iris-asset-' + process.pid + '.html');
  fs.writeFileSync(tmp, `<!doctype html><html><body style="margin:0;background:${bg || 'transparent'}">` +
    `<img id="a" src="file://${path.join(DIR, 'assets', svg)}" style="display:block;width:${width}px"></body></html>`);
  const p = await browser.newPage({ viewport: { width, height: width * 2 }, deviceScaleFactor: 1 });
  await p.goto('file://' + tmp);
  await p.waitForFunction(() => document.getElementById('a').complete);
  await p.locator('#a').screenshot({ path: path.join(OUT, 'ikony', out), omitBackground: !bg });
  await p.close();
  fs.rmSync(tmp, { force: true });
}

(async () => {
  const args = process.argv.slice(2);
  const pages = args.length ? args : fs.readdirSync(DIR).filter(f => /^\d\d-.*\.html$/.test(f)).sort();
  const b = await launch();
  let total = 0;
  for (const f of pages) {
    const n = await exportPage(b, f);
    total += n;
    console.log(f.padEnd(24), n ? n + ' PNG' : '(nic k exportu)');
  }
  if (!args.length) {
    fs.mkdirSync(path.join(OUT, 'ikony'), { recursive: true });
    await exportAsset(b, 'ic_launcher_full.svg', 'iris-ikona-512.png', 512);            // Google Play (systém si ořízne masku)
    await exportAsset(b, 'iris-symbol.svg', 'iris-symbol-512.png', 512);
    await exportAsset(b, 'iris-logo-cs.svg', 'iris-logo-cs-1200.png', 1200);
    await exportAsset(b, 'iris-logo-cs-inverse.svg', 'iris-logo-cs-inverse-1200.png', 1200, '#0F1113');
    await exportAsset(b, 'iris-logo.svg', 'iris-logo-800.png', 800);
    console.log('ikony a loga           5 PNG');
  }
  await b.close();
  console.log('celkem', total, 'obrazovek →', path.relative(process.cwd(), OUT));
})();
