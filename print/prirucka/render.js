// Vyrenderuje prirucka.html (8 stran A6 v pořadí čtení):
//  - prirucka-stranky.pdf – strany A6 popořadě (náhled, kontrola),
//  - prirucka-tisk-a5.pdf – sešitová vazba (V1): 2 listy A5 na šířku, oboustranně. Přeložit v půlce, vložit do sebe
//    (list 1 navrch), sešít sešívačkou v přehybu.
//    List 1 (vnější): líc [8 | 1] – vpravo obálka, vlevo zadní strana; rub [2 | 7].
//    List 2 (vnitřní): líc [6 | 3]; rub [4 | 5] – prostředek sešitu, tady jdou sponky.
//    Tisk: oboustranně, otáčet podél KRATŠÍ strany, měřítko 100 %.
//  - shots/NN.png – náhled každé strany. Hlídá přetečení obsahu přes patičku.
// Spuštění: NODE_PATH=<node_modules s playwright> node print/prirucka/render.js [prirucka|manual]
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
(async () => {
  let b;
  try { b = await chromium.launch(); } catch (e) { b = await chromium.launch({ channel: 'chrome' }); }
  const name = process.argv[2] || 'prirucka';
  const shots = name === 'prirucka' ? 'shots' : 'shots-' + name;
  const p = await b.newPage({ viewport: { width: 600, height: 900 }, deviceScaleFactor: 3 });
  await p.goto('file://' + path.join(__dirname, name + '.html'));
  await p.evaluate(() => document.fonts.ready);
  const fonts = await p.evaluate(() => [...document.fonts].filter(f => f.status === 'loaded').map(f => f.family + ' ' + f.weight));
  console.log('písma:', fonts.join(', ') || 'ŽÁDNÉ');
  const bad = await p.evaluate(() => [...document.querySelectorAll('.page')].map((pg, i) => {
    const r = pg.getBoundingClientRect(), mm = r.height / 148, limit = r.bottom - 9.5 * mm;
    const over = [...pg.children].filter(e => !e.classList.contains('foot') && !e.classList.contains('rings'))
      .filter(e => e.getBoundingClientRect().bottom > limit + 1).map(e => e.tagName + ':' + (e.textContent || '').trim().slice(0, 30));
    return { page: i + 1, over };
  }).filter(x => x.over.length));
  console.log(bad.length ? 'PŘETEČENÍ: ' + JSON.stringify(bad, null, 1) : 'bez přetečení');
  const n = await p.locator('.page').count();
  if (n % 4) console.log('POZOR: počet stran', n, 'není násobek 4');
  fs.mkdirSync(path.join(__dirname, shots), { recursive: true });
  for (let i = 0; i < n; i++)
    await p.locator('.page').nth(i).screenshot({ path: path.join(__dirname, shots, String(i + 1).padStart(2, '0') + '.png') });
  await p.emulateMedia({ media: 'print' });
  await p.pdf({ path: path.join(__dirname, name + '-stranky.pdf'), width: '105mm', height: '148mm', printBackground: true, preferCSSPageSize: true });

  // Sešitová vazba: list s (0 = vnější) má na líci [n-2s | 1+2s], na rubu [2+2s | n-1-2s].
  const order = [];
  for (let s = 0; s < n / 4; s++) order.push([n - 2 * s, 1 + 2 * s], [2 + 2 * s, n - 1 - 2 * s]);
  await p.evaluate((order) => {
    const st = document.createElement('style');
    st.textContent = '@page { size:210mm 148mm; margin:0; } .sheet { width:210mm; height:148mm; display:flex; position:relative;' +
      ' break-after:page; } .sheet:last-child { break-after:auto; } .sheet .page { margin:0 !important; box-shadow:none !important;' +
      ' break-after:auto !important; } .sheet::before, .sheet::after { content:""; position:absolute; left:105mm; width:0; height:3mm;' +
      ' border-left:.2mm dashed #9AA0A6; z-index:5; } .sheet::before { top:0; } .sheet::after { bottom:0; }';
    document.head.appendChild(st);
    const pages = [...document.querySelectorAll('.page')];
    for (const pr of order) {
      const sh = document.createElement('div'); sh.className = 'sheet';
      for (const k of pr) sh.appendChild(pages[k - 1].cloneNode(true));
      document.body.appendChild(sh);
    }
    pages.forEach(pg => pg.remove());
  }, order);
  await p.pdf({ path: path.join(__dirname, name + '-tisk-a5.pdf'), width: '210mm', height: '148mm', printBackground: true, preferCSSPageSize: true });
  console.log('stran:', n, '· listů A5:', n / 4, '· pořadí:', order.map(x => x.join('|')).join('  '));
  await b.close();
})();
