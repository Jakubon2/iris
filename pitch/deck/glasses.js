/*
  Iris pitch – 3D chytré brýle podle Ray-Ban Meta Wayfarer: černý lesklý acetát, čirá skla, hranatá křidélka s velkou
  kamerou a kontrolkou, pevný roh obruby s kovovým pantem, vysoké nožičky s pádlem u ucha, spoušť nahoře na pravé
  nožičce, reproduktory zespodu, mikrofon v mostu. Bez log. Model je procedurální v three.js r158 (klasický skript
  window.THREE) → deck běží i z file:// bez serveru, bez souboru s modelem a bez internetu.
  Jednotky: centimetry (šířka 14,6; sklo 4,8 × 3,9; most 2,4; nožička 15). Přední strana míří na +Z, nahoře je +Y.

  IrisGlasses.viewer(el, cfg) vrací prohlížeč:
    setPose({theta, phi, r, at}, ms)  kamera na oběžné dráze kolem bodu `at` (azimut, polární úhel, vzdálenost);
                                      at = 'center' | 'tap' | 'camera' | 'speaker' | 'mic'
    setFx(name | null)                efekt u dané části: 'tap' (ťuknutí na nožičku), 'camera' (kamera se dívá),
                                      'speaker' (zvuk z reproduktoru), 'mic' (hlas do mikrofonu)
    enter({x, y, ry, rz}, ms)         příjezd modelu: z posunu/natočení do klidu
    active = true/false               kreslí se jen viditelný slide
    still = true                      bez vznášení (render PDF)
*/
(function (global) {
  'use strict';
  const T = global.THREE;

  const WRAP = 0.022;                    // prohnutí obruby dozadu: z -= WRAP · x²
  const DEPTH = 0.3;                     // tloušťka obruby bez zaoblení
  const BEVEL_T = 0.16, BEVEL_S = 0.12;  // zaoblené hrany acetátu
  const Z_FRONT = DEPTH + BEVEL_T, Z_BACK = -BEVEL_T;
  const LIME = 0xC6FF1A;

  // ---------- obrysy (cm, pohled zepředu; pravá polovina, levá je zrcadlová) ----------

  // Otvor pro pravé sklo: lichoběžník wayfareru jako superelipsa – nahoře širší a hranatější, dole užší a oblá,
  // lehce natočená (horní linka stoupá ke spánku). th = 0 u spánku, π/2 nahoře, π u nosu, −π/2 dole.
  const LENS = { cx: 3.62, cy: -0.04, a: 2.44, b: 1.88, nTop: 5, nBot: 3.1, taper: 0.11, rot: 0.055 };
  function lensPt(th, grow) {
    const c = Math.cos(th), s = Math.sin(th), n = s >= 0 ? LENS.nTop : LENS.nBot;
    const y0 = (LENS.b + grow) * Math.sign(s) * Math.pow(Math.abs(s), 2 / n);
    const x0 = (LENS.a + grow) * Math.sign(c) * Math.pow(Math.abs(c), 2 / n) * (1 + LENS.taper * y0 / LENS.b);
    const cr = Math.cos(LENS.rot), sr = Math.sin(LENS.rot);
    return [LENS.cx + x0 * cr - y0 * sr, LENS.cy + x0 * sr + y0 * cr];
  }
  // Pozor: obrysy jsou obrysy ČELA obruby. Zaoblení (BEVEL_S) k nim tělo obruby přidává, takže viditelný otvor
  // pro sklo je o BEVEL_S menší a vnější okraj o BEVEL_S větší. (Čelo se trianguluje přesně na svém obrysu –
  // se záporným bevelOffset by úhlopříčky čela zasahovaly do otvoru.)
  const HOLE_R = Array.from({ length: 72 }, (_, i) => lensPt(i / 72 * Math.PI * 2, BEVEL_S));
  // Vnější obrys (pravá polovina, po směru hodin): skoro rovná horní linka, hranaté křidélko (v něm je kamera),
  // pak kolem skla ve stálé vzdálenosti až k nosu a obloukem pod most.
  const RIM = 0.44;
  const OUTLINE_R = [[0, 2.24], [1.3, 2.27], [3.6, 2.38], [5.8, 2.5], [6.85, 2.54], [7.1, 2.46], [7.18, 2.2], [7.18, 1.5],
    [7.12, 1.08], [6.92, 0.74], [6.6, 0.28]]
    .concat(Array.from({ length: 19 }, (_, i) => lensPt(-0.1 - i / 18 * (Math.PI - 0.1 + 0.12), RIM - BEVEL_S)))
    .concat([[0.62, 1.0], [0, 1.22]]);
  const WING_X = 7.3;                                // vnější okraj křidélka (tělo obruby)
  const CAM = { x: 6.7, y: 2.0, r: 0.4 };            // kamera vpravo při pohledu zepředu (levá strana nositele)

  // Boční profily (u = dozadu, v = výška). Roh obruby je pevný kus za křidélkem, za ním pant a nožička:
  // u pantu vysoká (elektronika), k uchu se zužuje a končí pádlem ohnutým dolů.
  const TH = 0.56, TB = 0.1, T_OUT = TH + TB;        // tloušťka rohu a nožičky u pantu
  const CORNER_L = 1.45, SEAM = 0.035;
  const CORNER = [[0, 0.78], [CORNER_L, 0.78], [CORNER_L, -0.78], [0, -0.78]], CORNER_RAD = [0.03, 0.05, 0.05, 0.03];
  const TEMPLE = [[0, 0.78], [9.4, 0.62], [11.9, -0.2], [13.9, -2.35], [13.1, -2.85], [11.1, -0.95], [8.9, -0.42], [0, -0.78]];
  const TEMPLE_RAD = [0.05, 2.3, 1.5, 0.36, 0.36, 1.7, 2.5, 0.05];   // poloměry rohů čela (vypuklé −TB, vyduté +TB)
  const TAP_U = 3.4, SPEAKER_U = 7.3;                // dotyková plocha a reproduktor: vzdálenost od pantu

  // Uzavřená hladká křivka skrz body (dostředivý Catmull-Rom nepřestřeluje v rozích).
  function loopPts(points, n) {
    const c = new T.CatmullRomCurve3(points.map((p) => new T.Vector3(p[0], p[1], 0)), true, 'centripetal');
    const pts = c.getPoints(n).map((p) => new T.Vector2(p.x, p.y));
    pts.pop();
    return pts;
  }
  const ccw = (pts) => (T.ShapeUtils.isClockWise(pts) ? pts.slice().reverse() : pts);
  const mirror = (pts) => pts.map(([x, y]) => [-x, y]);

  // Mnohoúhelník se zaoblenými rohy (r[i] = vzdálenost od rohu i, kde začíná oblouk).
  function rounded(pts, r) {
    const s = new T.Shape(), n = pts.length, inP = [], outP = [];
    for (let i = 0; i < n; i++) {
      const [x, y] = pts[i], [px, py] = pts[(i - 1 + n) % n], [nx, ny] = pts[(i + 1) % n];
      const lp = Math.hypot(px - x, py - y), ln = Math.hypot(nx - x, ny - y);
      const dp = Math.min(r[i], lp * 0.5), dn = Math.min(r[i], ln * 0.5);
      inP.push([x + (px - x) / lp * dp, y + (py - y) / lp * dp]);
      outP.push([x + (nx - x) / ln * dn, y + (ny - y) / ln * dn]);
    }
    s.moveTo(outP[0][0], outP[0][1]);
    for (let k = 1; k <= n; k++) {
      const i = k % n, [ax, ay] = outP[k - 1], [bx, by] = inP[i];
      const seg = Math.max(1, Math.ceil(Math.hypot(bx - ax, by - ay) / 0.4));
      for (let j = 1; j <= seg; j++) s.lineTo(ax + (bx - ax) * j / seg, ay + (by - ay) * j / seg);
      s.quadraticCurveTo(pts[i][0], pts[i][1], outP[i][0], outP[i][1]);
    }
    return s;
  }
  // Zmenší mnohoúhelník o d (každou hranu posune dovnitř a sousední hrany znovu protne).
  function inset(pts, d) {
    let area = 0;
    for (let i = 0; i < pts.length; i++) { const a = pts[i], b = pts[(i + 1) % pts.length]; area += a[0] * b[1] - b[0] * a[1]; }
    const sgn = area > 0 ? 1 : -1, n = pts.length, lines = [];
    for (let i = 0; i < n; i++) {
      const a = pts[i], b = pts[(i + 1) % n], l = Math.hypot(b[0] - a[0], b[1] - a[1]);
      const nx = -(b[1] - a[1]) / l * sgn, ny = (b[0] - a[0]) / l * sgn;      // normála dovnitř
      lines.push([a[0] + nx * d, a[1] + ny * d, b[0] - a[0], b[1] - a[1]]);
    }
    return pts.map((_, i) => {
      const p = lines[(i - 1 + n) % n], q = lines[i], den = p[2] * q[3] - p[3] * q[2];
      const t = ((q[0] - p[0]) * q[3] - (q[1] - p[1]) * q[2]) / den;
      return [p[0] + p[2] * t, p[1] + p[3] * t];
    });
  }
  // Výška horní nebo dolní hrany uzavřeného obrysu v místě u.
  function edgeAt(pts, u, bottom) {
    let best = bottom ? Infinity : -Infinity;
    for (let i = 0; i < pts.length; i++) {
      const a = pts[i], b = pts[(i + 1) % pts.length];
      if (a.x === b.x || (a.x - u) * (b.x - u) > 0) continue;
      const v = a.y + (b.y - a.y) * (u - a.x) / (b.x - a.x);
      best = bottom ? Math.min(best, v) : Math.max(best, v);
    }
    return best;
  }

  // ---------- geometrie ----------

  // Spojí shodné vrcholy (hladké zaoblení), případně geometrii zdeformuje (warp) a ohne (wrap).
  // Rovná čela dostanou přesnou normálu – jinak by v odlescích byly vidět plošky dlouhých trojúhelníků.
  function finish(geo, zF, zB, wrap, warp) {
    const p = geo.getAttribute('position'), map = new Map(), v = [], idx = [], cap = [];
    for (let i = 0; i < p.count; i++) {
      const x = p.getX(i), y = p.getY(i), z = p.getZ(i);
      const key = Math.round(x * 2e3) + ',' + Math.round(y * 2e3) + ',' + Math.round(z * 2e3);
      let id = map.get(key);
      if (id === undefined) {
        id = v.length / 3; map.set(key, id);
        cap.push(Math.abs(z - zF) < 1e-4 ? 1 : Math.abs(z - zB) < 1e-4 ? -1 : 0);
        const q = warp ? warp(x, y, z) : [x, y, z];
        v.push(q[0], q[1], q[2] - wrap * q[0] * q[0]);
      }
      idx.push(id);
    }
    const g = new T.BufferGeometry();
    g.setAttribute('position', new T.Float32BufferAttribute(v, 3));
    g.setIndex(idx);
    g.computeVertexNormals();
    const nrm = g.getAttribute('normal');
    for (let i = 0; i < cap.length; i++) {
      if (!cap[i]) continue;
      const nx = 2 * wrap * v[i * 3], l = Math.hypot(nx, 1);
      nrm.setXYZ(i, cap[i] * nx / l, 0, cap[i] / l);
    }
    geo.dispose();
    return g;
  }

  const EXTRUDE = { bevelEnabled: true, bevelSegments: 8, curveSegments: 12 };
  // Boční díl (roh, nožička): profil vytažený do tloušťky a otočený tak, že u → −Z, v → Y, tloušťka → +X.
  function sidePiece(shape, warp) {
    const g = finish(new T.ExtrudeGeometry(shape, Object.assign({
      depth: TH, bevelThickness: TB, bevelSize: TB,
    }, EXTRUDE)), TH + TB, -TB, 0, warp);
    g.rotateY(Math.PI / 2);
    return g;
  }
  const fxMat = (color) => new T.MeshBasicMaterial({ color, transparent: true, opacity: 0, depthWrite: false, side: T.DoubleSide, toneMapped: false });

  // Kruhy rozbíhající se po povrchu (ťuknutí, kamera). Leží v rovině XY skupiny.
  function ripple(r0, r1, withDot) {
    const group = new T.Group(), rings = [];
    for (let i = 0; i < 2; i++) { const m = new T.Mesh(new T.RingGeometry(0.9, 1, 72), fxMat(LIME)); m.renderOrder = 10; group.add(m); rings.push(m); }
    let dot = null;
    if (withDot) { dot = new T.Mesh(new T.CircleGeometry(r0 * 0.8, 48), fxMat(LIME)); dot.renderOrder = 10; group.add(dot); }
    group.visible = false;
    return { kind: 'ripple', group, rings, dot, r0, r1 };
  }
  // Zvukové vlny v barvě Iris: tři oblouky kolem středu skupiny, mířící směrem `aim` (úhel v rovině XY skupiny).
  // dir = +1 zvuk ven (reproduktor), −1 dovnitř (mikrofon).
  function waves(aim, dir) {
    const group = new T.Group(), arcs = [];
    [0.48, 0.88, 1.28].forEach((r) => {
      const m = new T.Mesh(new T.RingGeometry(r - 0.055, r + 0.055, 64, 1, aim - 0.62, 1.24), fxMat(LIME));
      m.renderOrder = 10; group.add(m); arcs.push(m);
    });
    group.visible = false;
    return { kind: 'waves', group, arcs, dir };
  }
  function updateFx(f, w, t) {
    f.group.visible = w > 0.01;
    if (!f.group.visible) return;
    if (f.kind === 'ripple') {
      f.rings.forEach((m, i) => {
        const p = (t * 0.7 + i / f.rings.length) % 1, r = f.r0 + (f.r1 - f.r0) * (1 - Math.pow(1 - p, 2.2));
        m.scale.setScalar(r);
        m.material.opacity = w * Math.pow(1 - p, 1.3);
      });
      if (f.dot) f.dot.material.opacity = w;
    } else {
      f.arcs.forEach((m, i) => {
        const c = Math.max(0, Math.cos(Math.PI * 2 * (t * 1.1 - f.dir * i * 0.2)));
        m.material.opacity = w * (0.5 + 0.5 * c * c);
      });
    }
  }

  // ---------- model ----------

  function buildGlasses() {
    const frameMat = new T.MeshPhysicalMaterial({ color: 0x0b0c0e, roughness: 0.17, metalness: 0, clearcoat: 1, clearcoatRoughness: 0.03, envMapIntensity: 1.7 });
    // Čiré sklo: slabý chladný závoj + odlesky studia; u okraje (pohled pod ostrým úhlem) zhoustne.
    const lensMat = new T.MeshPhysicalMaterial({
      color: 0xa9bcc8, roughness: 0, metalness: 0, clearcoat: 1, clearcoatRoughness: 0, envMapIntensity: 1.4,
      transparent: true, opacity: 0.1, depthWrite: false, side: T.DoubleSide,
    });
    lensMat.onBeforeCompile = (sh) => {
      sh.fragmentShader = sh.fragmentShader.replace('#include <dithering_fragment>',
        '#include <dithering_fragment>\n float irisF = pow(1.0 - abs(dot(normalize(vNormal), normalize(vViewPosition))), 3.0);\n gl_FragColor.a = mix(gl_FragColor.a, 0.5, irisF);');
    };
    const metalMat = new T.MeshStandardMaterial({ color: 0xa3abb3, metalness: 1, roughness: 0.2 });
    const bezelMat = new T.MeshStandardMaterial({ color: 0x33373c, metalness: 1, roughness: 0.3 });
    const glassMat = new T.MeshPhysicalMaterial({ color: 0x030405, roughness: 0.03, metalness: 0.3, clearcoat: 1, clearcoatRoughness: 0.02, envMapIntensity: 1.8 });
    const tintMat = new T.MeshPhysicalMaterial({ color: 0x1f4a78, roughness: 0.06, metalness: 0.7, clearcoat: 1, envMapIntensity: 1.6 });
    const whiteMat = new T.MeshBasicMaterial({ color: 0xe9edf0 });
    const frostMat = new T.MeshStandardMaterial({ color: 0x8f959c, metalness: 0.1, roughness: 0.7 });
    const greyMat = new T.MeshStandardMaterial({ color: 0x4a5057, metalness: 0.7, roughness: 0.45 });
    const buttonMat = new T.MeshStandardMaterial({ color: 0x25282d, metalness: 0.1, roughness: 0.55 });
    const tabMat = new T.MeshStandardMaterial({ color: 0xb4b9bf, metalness: 0.3, roughness: 0.5 });

    const g = new T.Group(), fx = {}, marks = {};
    const mark = (name, parent, x, y, z) => { const o = new T.Object3D(); o.position.set(x, y, z); parent.add(o); marks[name] = o; };
    const add = (parent, geo, mat, x, y, z) => { const m = new T.Mesh(geo, mat); m.position.set(x, y, z); parent.add(m); return m; };

    // Obruba
    const outline = loopPts(OUTLINE_R.concat(mirror(OUTLINE_R.slice(1, -1)).reverse()), 480);
    const holes = [loopPts(HOLE_R, 200), loopPts(mirror(HOLE_R), 200)];
    const shape = new T.Shape(ccw(outline));
    holes.forEach((h) => shape.holes.push(new T.Path(h)));
    const front = finish(new T.ExtrudeGeometry(shape, Object.assign({
      depth: DEPTH, bevelThickness: BEVEL_T, bevelSize: BEVEL_S,
    }, EXTRUDE)), Z_FRONT, Z_BACK, WRAP);
    g.add(new T.Mesh(front, frameMat));

    // Skla: uprostřed tloušťky obruby, okraj schovaný v obrubě.
    for (const h of holes) {
      const cx = h.reduce((a, q) => a + q.x, 0) / h.length, cy = h.reduce((a, q) => a + q.y, 0) / h.length;
      const lg = new T.ShapeGeometry(new T.Shape(h.map((q) => new T.Vector2(cx + (q.x - cx) * 0.985, cy + (q.y - cy) * 0.985))), 1);
      const lp = lg.getAttribute('position'), ln = lg.getAttribute('normal');
      for (let i = 0; i < lp.count; i++) {
        const x = lp.getX(i), nx = 2 * WRAP * x, l = Math.hypot(nx, 1);
        lp.setZ(i, DEPTH * 0.5 - WRAP * x * x); ln.setXYZ(i, nx / l, 0, 1 / l);
      }
      g.add(new T.Mesh(lg, lensMat));
    }

    // Nosní opěrky (součást acetátu, za obrubou u nosu).
    for (const side of [1, -1]) {
      const pad = add(g, new T.SphereGeometry(1, 32, 24), frameMat, side * 1.2, -0.75, Z_BACK - 0.14);
      pad.scale.set(0.15, 0.5, 0.24);
      pad.rotation.set(0.1, side * 0.45, side * 0.3);
    }

    // Roh obruby (pevný kus za křidélkem), kovový pant se šroubkem a nožička.
    const cornerGeo = sidePiece(rounded(inset(CORNER, TB), CORNER_RAD));
    const templeShape = rounded(inset(TEMPLE, TB), TEMPLE_RAD), templePts = templeShape.getPoints(12);
    const bottomAt = (u) => edgeAt(templePts, u, true) - TB, topAt = (u) => edgeAt(templePts, u, false) + TB;   // hrany těla nožičky
    const templeGeo = sidePiece(templeShape, (u, v, t) => {
      const k = Math.min(1, Math.max(0, u / 13.5)), s = 1 - 0.36 * k * k * (3 - 2 * k), back = Math.max(0, u - 7.6);
      return [u, v, T_OUT - (T_OUT - t) * s - 0.012 * back * back];
    });
    const zCorner = Z_BACK - WRAP * 6.9 * 6.9 + 0.25, hinges = {};
    for (const side of [1, -1]) {
      const corner = new T.Group();
      corner.position.set(side * (WING_X - T_OUT), 1.74, zCorner);
      corner.scale.x = side;                             // levá strana je zrcadlová
      corner.add(new T.Mesh(cornerGeo, frameMat));
      for (const v of [-0.42, 0, 0.42]) add(corner, new T.CylinderGeometry(0.09, 0.09, 0.3, 24), metalMat, -0.04, v, -(CORNER_L + SEAM / 2));
      add(corner, new T.CylinderGeometry(0.075, 0.075, 0.03, 24), metalMat, 0.3, 0.785, -(CORNER_L - 0.2));    // šroubek pantu
      g.add(corner);

      const hinge = new T.Group();
      hinge.position.set(side * (WING_X - T_OUT), 1.74, zCorner - CORNER_L - SEAM);
      hinge.rotation.y = -side * 0.03;
      hinge.scale.x = side;
      hinge.add(new T.Mesh(templeGeo, frameMat));
      for (let i = 0; i < 5; i++) {                      // mřížka reproduktoru zespodu
        const u = SPEAKER_U - 0.36 + i * 0.18;
        add(hinge, new T.BoxGeometry(0.3, 0.014, 0.07), greyMat, 0.36, bottomAt(u) - 0.002, -u);
      }
      const tab = add(hinge, new T.CapsuleGeometry(0.2, 0.42, 8, 20), tabMat, -TB - 0.004, 0.1, -0.95);      // šedá ploška uvnitř u pantu
      tab.rotation.x = Math.PI / 2; tab.scale.set(0.12, 1, 1);
      g.add(hinge);
      hinges[side] = hinge;
    }
    // Spoušť nahoře na pravé nožičce nositele (−X).
    const button = add(hinges[-1], new T.CapsuleGeometry(0.11, 0.72, 8, 20), buttonMat, 0.33, topAt(1.2) + 0.004, -1.2);
    button.rotation.x = Math.PI / 2; button.scale.set(1, 1, 0.4);

    // Ťuknutí: dotyková plocha na vnější straně pravé nožičky nositele (−X).
    fx.tap = ripple(0.15, 0.62, true);
    fx.tap.group.position.set(T_OUT + 0.012, 0, -TAP_U);
    fx.tap.group.rotation.y = Math.PI / 2;
    hinges[-1].add(fx.tap.group);
    mark('tap', hinges[-1], T_OUT, 0, -TAP_U);

    // Reproduktor: zvuk jde ze spodní strany nožičky dolů a dozadu k uchu.
    const vSpeaker = bottomAt(SPEAKER_U);
    fx.speaker = waves(-Math.PI / 2 + 0.3, 1);
    fx.speaker.group.position.set(0.36, vSpeaker - 0.02, -SPEAKER_U);
    fx.speaker.group.rotation.y = Math.PI / 2;           // rovina oblouků = bok nožičky
    hinges[1].add(fx.speaker.group);
    mark('speaker', hinges[1], 0.36, vSpeaker - 0.5, -SPEAKER_U - 0.2);

    // Kamera (levá strana nositele) a kontrolka (pravá): velká kruhová okénka v křidélkách.
    [[1, true], [-1, false]].forEach(([side, isCamera]) => {
      const u = new T.Group(), x = side * CAM.x;
      const cyl = (r, h, mat, z) => { const m = new T.Mesh(new T.CylinderGeometry(r, r, h, 72), mat); m.rotation.x = Math.PI / 2; m.position.z = z; u.add(m); };
      const disc = (r, mat, z, dx, dy) => { const m = new T.Mesh(new T.CircleGeometry(r, 64), mat); m.position.set(dx || 0, dy || 0, z); u.add(m); };
      cyl(CAM.r, 0.05, bezelMat, 0);
      cyl(CAM.r - 0.035, 0.06, glassMat, 0.005);
      if (isCamera) {
        disc(0.25, bezelMat, 0.037); disc(0.2, glassMat, 0.039); disc(0.15, tintMat, 0.041); disc(0.07, glassMat, 0.043);
        disc(0.022, whiteMat, 0.045, 0.06, 0.07);
        fx.camera = ripple(CAM.r, 0.88, false);
        fx.camera.group.position.z = 0.05;
        u.add(fx.camera.group);
      } else { disc(0.15, frostMat, 0.037); disc(0.04, whiteMat, 0.039); }
      u.position.set(x, CAM.y, Z_FRONT - WRAP * x * x + 0.012);
      u.rotation.y = Math.atan(2 * WRAP * x);
      g.add(u);
      if (isCamera) mark('camera', g, x, CAM.y, u.position.z);
    });

    // Mikrofon v mostu: hlas přichází zdola.
    const mic = new T.Group();
    mic.add(new T.Mesh(new T.RingGeometry(0.05, 0.075, 32), metalMat));
    mic.add(new T.Mesh(new T.CircleGeometry(0.05, 32), greyMat));
    mic.position.set(0, 1.72, Z_FRONT + 0.006);
    g.add(mic);
    fx.mic = waves(-Math.PI / 2, -1);
    fx.mic.group.position.set(0, 1.0, Z_FRONT + 0.25);
    g.add(fx.mic.group);
    mark('mic', g, 0, 0.72, Z_FRONT);

    // Vycentrovat na střed obalového kvádru (kolem něj se otáčí kamera) a spočítat kotvy pro přiblížení.
    const box = new T.Box3().setFromObject(g), c = box.getCenter(new T.Vector3());
    g.position.sub(c);
    const root = new T.Group(); root.add(g);
    root.updateMatrixWorld(true);
    const anchors = { center: new T.Vector3() };
    for (const name in marks) anchors[name] = marks[name].getWorldPosition(new T.Vector3());
    root.userData = { size: box.getSize(new T.Vector3()), anchors, fx };
    return root;
  }

  // ---------- studio se softboxy (odlesky na černém acetátu a na skle) ----------

  function studio(renderer, cfg) {
    const s = new T.Scene();
    s.add(new T.Mesh(new T.BoxGeometry(30, 16, 30), new T.MeshBasicMaterial({ color: 0x474c53, side: T.BackSide })));
    const panel = (w, h, color, k, pos) => {
      const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ color: new T.Color(color).multiplyScalar(k), side: T.DoubleSide }));
      m.position.set(pos[0], pos[1], pos[2]); m.lookAt(0, 0, 0); s.add(m);
    };
    panel(16, 4, 0xffffff, 3.4, [0, 7.8, 1]);       // horní softbox
    panel(4, 9, 0xffffff, 2.6, [-14, 1, 4]);         // levý pruh
    panel(4, 9, 0xffffff, 1.8, [14, 1, -3]);         // pravý pruh
    panel(7, 2.5, 0xffffff, 0.8, [0, 5, 14]);        // přední výplň shora
    panel(22, 3, 0xffffff, 1.5, [0, -6.5, 12]);      // odraz od stolu: jemný lesk na čele obruby
    panel(6, 3, 0xffffff, 1.2, [0, 3, -14.5]);       // zadní světlo: hrany nožiček
    if (cfg.accent) {                                // limetkový odlesk zezadu
      panel(5, 12, cfg.accent, 3.0, [11, 2, -11]);
      panel(5, 12, cfg.accent, 1.6, [-11, 0, -11]);
    }
    const pm = new T.PMREMGenerator(renderer);
    const tex = pm.fromScene(s, 0.035).texture;
    pm.dispose();
    return tex;
  }

  function shadowPlane(size) {
    const c = document.createElement('canvas'); c.width = c.height = 256;
    const x = c.getContext('2d'), gr = x.createRadialGradient(128, 128, 0, 128, 128, 128);
    gr.addColorStop(0, 'rgba(15,17,19,0.34)'); gr.addColorStop(0.45, 'rgba(15,17,19,0.12)'); gr.addColorStop(1, 'rgba(15,17,19,0)');
    x.fillStyle = gr; x.fillRect(0, 0, 256, 256);
    const tex = new T.CanvasTexture(c); tex.colorSpace = T.SRGBColorSpace;
    const m = new T.Mesh(new T.PlaneGeometry(size.x * 1.25, size.z * 0.9), new T.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false, toneMapped: false }));
    m.rotation.x = -Math.PI / 2;
    return m;
  }

  // ---------- prohlížeč ----------

  const inOut = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
  const out = (t) => 1 - Math.pow(1 - t, 4);
  const KEYS = ['theta', 'phi', 'r', 'tx', 'ty', 'tz'];
  const viewers = [];

  function viewer(el, cfg) {
    cfg = cfg || {};
    const renderer = new T.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
    renderer.setClearColor(0x000000, 0);
    renderer.outputColorSpace = T.SRGBColorSpace;
    renderer.toneMapping = T.ACESFilmicToneMapping;
    renderer.toneMappingExposure = cfg.exposure || 1;
    renderer.domElement.style.cssText = 'position:absolute;inset:0;width:100%;height:100%;display:block';
    el.appendChild(renderer.domElement);

    const scene = new T.Scene();
    scene.environment = studio(renderer, cfg);
    const model = buildGlasses(), size = model.userData.size, anchors = model.userData.anchors, fx = model.userData.fx;
    scene.add(model);
    let shadow = null;
    if (cfg.shadow) { shadow = shadowPlane(size); shadow.position.y = -size.y / 2 - 1.3; scene.add(shadow); }

    const camera = new T.PerspectiveCamera(cfg.fov || 20, 1, 1, 500);
    const resolve = (p) => {
      const q = Object.assign({}, p);
      if (q.at) { const a = anchors[q.at] || anchors.center; q.tx = a.x; q.ty = a.y; q.tz = a.z; }
      delete q.at;
      return q;
    };
    const pose = Object.assign({ theta: 0, phi: 1.4, r: 60, tx: 0, ty: 0, tz: 0 }, resolve(cfg.pose || {}));
    let from = Object.assign({}, pose), to = Object.assign({}, pose), t0 = 0, dur = 0;
    let enterFrom = null, e0 = 0, eDur = 0, fxOn = null, last = 0;
    const fxW = {}; for (const name in fx) fxW[name] = 0;
    const baseRot = cfg.modelRotation || [0, 0, 0];

    const v = {
      active: false, still: false,
      setPose(p, ms) {
        from = Object.assign({}, pose); to = Object.assign({}, pose, resolve(p)); t0 = performance.now(); dur = ms || 0;
        if (!dur) Object.assign(pose, to);
      },
      setFx(name) { fxOn = name || null; },
      enter(f, ms) { enterFrom = ms ? f : null; e0 = performance.now(); eDur = ms || 0; },
      // Přesah (px rozvržení): prvek je o tolik větší než základní záběr, aby na okně jiného poměru než 16:9 brýle
      // nekončily před okrajem. Základní záběr zůstává stejný (velikost i poloha brýlí), projekce se jen prodlouží.
      bleed: { l: 0, t: 0, r: 0, b: 0 },
      resize() {
        const r = el.getBoundingClientRect(), dpr = Math.min(global.devicePixelRatio || 1, 2);
        const w = Math.max(2, Math.round(r.width * dpr)), h = Math.max(2, Math.round(r.height * dpr));
        renderer.setSize(w, h, false);
        const k = el.offsetWidth ? w / el.offsetWidth : 1, b = v.bleed;
        const fw = Math.max(2, w - (b.l + b.r) * k), fh = Math.max(2, h - (b.t + b.b) * k);
        const sx = cfg.screenX != null ? cfg.screenX : 0.5, sy = cfg.screenY != null ? cfg.screenY : 0.5;
        camera.aspect = fw / fh;
        camera.setViewOffset(fw, fh, Math.round(fw * (0.5 - sx) - b.l * k), Math.round(fh * (0.5 - sy) - b.t * k), w, h);
        camera.updateProjectionMatrix();
      },
      frame(now) {
        const dt = Math.min(0.1, Math.max(0, (now - last) / 1000)); last = now;
        if (dur) {
          const k = Math.min(1, (now - t0) / dur), e = inOut(k);
          for (const key of KEYS) pose[key] = from[key] + (to[key] - from[key]) * e;
          if (k >= 1) dur = 0;
        }
        let ox = 0, oy = 0, ory = 0, orz = 0;
        if (enterFrom) {
          const k = Math.min(1, (now - e0) / eDur), rest = 1 - out(k);
          ox = (enterFrom.x || 0) * rest; oy = (enterFrom.y || 0) * rest; ory = (enterFrom.ry || 0) * rest; orz = (enterFrom.rz || 0) * rest;
          if (k >= 1) enterFrom = null;
        }
        const t = v.still ? 0 : now / 1000, f = cfg.float || 0;
        model.position.set(ox, oy + f * Math.sin(t * 0.85), 0);
        model.rotation.set(baseRot[0] + f * 0.03 * Math.sin(t * 0.55), baseRot[1] + ory + f * 0.07 * Math.sin(t * 0.42),
          baseRot[2] + orz + f * 0.05 * Math.sin(t * 0.5), 'YXZ');
        for (const name in fx) {
          const target = name === fxOn ? 1 : 0;
          fxW[name] = v.still ? target : fxW[name] + (target - fxW[name]) * (1 - Math.exp(-dt / 0.16));
          updateFx(fx[name], fxW[name], v.still ? 0.3 : t);
        }
        if (shadow) {                                  // stín jen v celkovém pohledu, při přiblížení mizí
          const far = Math.min(1, Math.max(0, (pose.r - 36) / 22)), s = 1 - 0.1 * Math.sin(t * 0.85);
          shadow.visible = far > 0.01;
          shadow.scale.set(s, s, s); shadow.material.opacity = far * (0.9 - 0.2 * Math.sin(t * 0.85));
        }
        const sp = Math.sin(pose.phi);
        camera.position.set(pose.tx + pose.r * sp * Math.sin(pose.theta), pose.ty + pose.r * Math.cos(pose.phi), pose.tz + pose.r * sp * Math.cos(pose.theta));
        camera.lookAt(pose.tx, pose.ty, pose.tz);
        renderer.render(scene, camera);
      },
    };
    v.resize();
    viewers.push(v);
    return v;
  }

  function loop(now) {
    for (const v of viewers) if (v.active) v.frame(now);
    requestAnimationFrame(loop);
  }
  requestAnimationFrame(loop);
  global.addEventListener('resize', () => viewers.forEach((v) => v.resize()));

  global.IrisGlasses = {
    viewer,
    ready: Promise.resolve(),
    renderAll: (now) => viewers.forEach((v) => v.frame(now == null ? performance.now() : now)),
  };
})(window);
