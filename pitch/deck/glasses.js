/*
  Iris pitch – 3D chytré brýle: wayfarer ve stylu Ray-Ban Meta (černý lesklý acetát, čirá skla, kamera a kontrolka
  v rozích, silné nožičky), bez log. Model je procedurální v three.js r158 (klasický skript window.THREE)
  → deck běží i z file:// bez serveru, bez souboru s modelem a bez internetu.
  Jednotky: centimetry (šířka 14,6; sklo 4,7 × 4,1; most 2,6). Přední strana míří na +Z, nahoře je +Y.

  IrisGlasses.viewer(el, cfg) vrací prohlížeč:
    setPose({theta, phi, r}, ms)   kamera na oběžné dráze kolem brýlí (azimut, polární úhel, vzdálenost)
    enter({x, y, ry, rz}, ms)      příjezd modelu: z posunu/natočení do klidu
    active = true/false            kreslí se jen viditelný slide
    still = true                   bez vznášení (render PDF)
*/
(function (global) {
  'use strict';
  const T = global.THREE;

  const WRAP = 0.022;                    // prohnutí obruby dozadu: z -= WRAP · x²
  const DEPTH = 0.3;                     // tloušťka obruby bez zaoblení
  const BEVEL_T = 0.16, BEVEL_S = 0.12;  // zaoblené hrany acetátu
  const Z_FRONT = DEPTH + BEVEL_T, Z_BACK = -BEVEL_T;

  // ---------- obrysy (cm, pohled zepředu; pravá polovina, levá je zrcadlová) ----------

  // Otvor pro pravé sklo: lichoběžník wayfareru jako superelipsa – nahoře širší a hranatější, dole užší a oblá,
  // lehce natočená (horní linka stoupá ke spánku). th = 0 u spánku, π/2 nahoře, π u nosu, −π/2 dole.
  const LENS = { cx: 3.74, cy: -0.06, a: 2.3, b: 2.02, nTop: 4.2, nBot: 2.6, taper: 0.07, rot: 0.04 };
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
  // Vnější obrys (pravá polovina, po směru hodin): rovná horní linka, křidélko s pantem, pak kolem skla
  // ve stálé vzdálenosti (obruba 0,5 cm) až k nosu a obloukem pod most.
  const RIM = 0.5;
  const OUTLINE_R = [[0, 2.14], [1.3, 2.2], [3.7, 2.38], [5.9, 2.52], [6.78, 2.54], [7.04, 2.3], [7.06, 1.6], [6.94, 0.94]]
    .concat(Array.from({ length: 19 }, (_, i) => lensPt(-0.1 - i / 18 * (Math.PI - 0.1 + 0.12), RIM - BEVEL_S)))
    .concat([[0.6, 0.96], [0, 1.2]]);
  // Nožička z boku (u = dozadu od pantu, v = výška): u pantu silná (elektronika), u ucha ohyb dolů.
  const TEMPLE = [[0, 0.75], [9.6, 0.55], [12.9, -0.25], [14.7, -2.05], [14.15, -2.3], [12.4, -0.8], [9.4, -0.42], [0, -0.72]];
  const TEMPLE_R = [0.32, 2.6, 1.5, 0.38, 0.38, 1.5, 2.6, 0.32];
  const CAM = { x: 6.62, y: 2.14, r: 0.27 };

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

  function buildGlasses() {
    const frameMat = new T.MeshPhysicalMaterial({ color: 0x0a0b0d, roughness: 0.2, metalness: 0, clearcoat: 1, clearcoatRoughness: 0.03 });
    // Čiré sklo: slabý chladný závoj + odlesky studia; u okraje (pohled pod ostrým úhlem) zhoustne.
    const lensMat = new T.MeshPhysicalMaterial({
      color: 0xa9bcc8, roughness: 0, metalness: 0, clearcoat: 1, clearcoatRoughness: 0, envMapIntensity: 1.4,
      transparent: true, opacity: 0.1, depthWrite: false, side: T.DoubleSide,
    });
    lensMat.onBeforeCompile = (sh) => {
      sh.fragmentShader = sh.fragmentShader.replace('#include <dithering_fragment>',
        '#include <dithering_fragment>\n float irisF = pow(1.0 - abs(dot(normalize(vNormal), normalize(vViewPosition))), 3.0);\n gl_FragColor.a = mix(gl_FragColor.a, 0.5, irisF);');
    };
    const metalMat = new T.MeshStandardMaterial({ color: 0x7d858d, metalness: 1, roughness: 0.25 });
    const glassMat = new T.MeshPhysicalMaterial({ color: 0x030405, roughness: 0.04, metalness: 0.3, clearcoat: 1, clearcoatRoughness: 0.02, envMapIntensity: 1.6 });
    const tintMat = new T.MeshPhysicalMaterial({ color: 0x1d4064, roughness: 0.08, metalness: 0.6, clearcoat: 1 });
    const ledMat = new T.MeshBasicMaterial({ color: 0xe9edf0 });

    const g = new T.Group();

    // Obruba
    const outline = loopPts(OUTLINE_R.concat(mirror(OUTLINE_R.slice(1, -1)).reverse()), 420);
    const holes = [loopPts(HOLE_R, 200), loopPts(mirror(HOLE_R), 200)];
    const shape = new T.Shape(ccw(outline));
    holes.forEach((h) => shape.holes.push(new T.Path(h)));
    const front = finish(new T.ExtrudeGeometry(shape, Object.assign({
      depth: DEPTH, bevelThickness: BEVEL_T, bevelSize: BEVEL_S,
    }, EXTRUDE)), Z_FRONT, Z_BACK, WRAP);
    g.add(new T.Mesh(front, frameMat));

    // Skla: o kousek větší než otvor, uprostřed tloušťky obruby.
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

    // Nožičky: ke špičce se ztenčují a stáčejí k hlavě.
    const TH = 0.52, TB = 0.1, T_OUT = TH + TB;
    const templeGeo = finish(new T.ExtrudeGeometry(rounded(TEMPLE, TEMPLE_R), Object.assign({
      depth: TH, bevelThickness: TB, bevelSize: TB, bevelOffset: -TB,
    }, EXTRUDE)), TH + TB, -TB, 0, (u, v, t) => {
      const k = Math.min(1, Math.max(0, u / 14)), s = 1 - 0.36 * k * k * (3 - 2 * k), back = Math.max(0, u - 8.5);
      return [u, v, T_OUT - (T_OUT - t) * s - 0.011 * back * back];
    });
    templeGeo.rotateY(Math.PI / 2);                      // u → −Z, v → Y, tloušťka → +X
    for (const side of [1, -1]) {
      const hinge = new T.Group();
      hinge.position.set(side * (7.18 - T_OUT), 1.68, Z_BACK - WRAP * 6.6 * 6.6);
      hinge.rotation.y = -side * 0.03;
      hinge.scale.x = side;                              // levá nožička je zrcadlová
      hinge.add(new T.Mesh(templeGeo, frameMat));
      g.add(hinge);
    }

    // Kamera (vlevo při pohledu zepředu) a kontrolka (vpravo) v rozích obruby.
    [[-1, true], [1, false]].forEach(([side, isCamera]) => {
      const u = new T.Group(), x = side * CAM.x;
      const cyl = (r1, r2, h, mat, z) => { const m = new T.Mesh(new T.CylinderGeometry(r1, r2, h, 64), mat); m.rotation.x = Math.PI / 2; m.position.z = z; u.add(m); };
      cyl(CAM.r, CAM.r + 0.015, 0.05, metalMat, 0);
      cyl(CAM.r - 0.045, CAM.r - 0.045, 0.06, glassMat, 0.005);
      const dot = new T.Mesh(new T.CircleGeometry(isCamera ? 0.105 : 0.035, 48), isCamera ? tintMat : ledMat); dot.position.z = 0.04; u.add(dot);
      if (isCamera) { const pupil = new T.Mesh(new T.CircleGeometry(0.045, 32), glassMat); pupil.position.z = 0.042; u.add(pupil); }
      u.position.set(x, CAM.y, Z_FRONT - WRAP * x * x + 0.012);
      u.rotation.y = Math.atan(2 * WRAP * x);
      g.add(u);
    });

    // Vycentrovat na střed obalového kvádru (kolem něj se otáčí kamera).
    const box = new T.Box3().setFromObject(g), c = box.getCenter(new T.Vector3());
    g.position.sub(c);
    const root = new T.Group(); root.add(g);
    root.userData.size = box.getSize(new T.Vector3());
    return root;
  }

  // ---------- studio se softboxy (odlesky na černém acetátu a na skle) ----------

  function studio(renderer, cfg) {
    const s = new T.Scene();
    s.add(new T.Mesh(new T.BoxGeometry(30, 16, 30), new T.MeshBasicMaterial({ color: 0x34383e, side: T.BackSide })));
    const panel = (w, h, color, k, pos) => {
      const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ color: new T.Color(color).multiplyScalar(k), side: T.DoubleSide }));
      m.position.set(pos[0], pos[1], pos[2]); m.lookAt(0, 0, 0); s.add(m);
    };
    panel(16, 4, 0xffffff, 3.2, [0, 7.8, 1]);       // horní softbox
    panel(4, 9, 0xffffff, 2.4, [-14, 1, 4]);         // levý pruh
    panel(4, 9, 0xffffff, 1.6, [14, 1, -3]);         // pravý pruh
    panel(7, 2.5, 0xffffff, 0.7, [0, 5, 14]);        // přední výplň shora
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
    const model = buildGlasses(), size = model.userData.size;
    scene.add(model);
    let shadow = null;
    if (cfg.shadow) { shadow = shadowPlane(size); shadow.position.y = -size.y / 2 - 1.3; scene.add(shadow); }

    const camera = new T.PerspectiveCamera(cfg.fov || 20, 1, 1, 500);
    const pose = Object.assign({ theta: 0, phi: 1.4, r: 60 }, cfg.pose);
    let from = Object.assign({}, pose), to = Object.assign({}, pose), t0 = 0, dur = 0;
    let enterFrom = null, e0 = 0, eDur = 0;
    const baseRot = cfg.modelRotation || [0, 0, 0];

    const v = {
      active: false, still: false,
      setPose(p, ms) {
        from = Object.assign({}, pose); to = Object.assign({}, pose, p); t0 = performance.now(); dur = ms || 0;
        if (!dur) Object.assign(pose, to);
      },
      enter(f, ms) { enterFrom = ms ? f : null; e0 = performance.now(); eDur = ms || 0; },
      resize() {
        const r = el.getBoundingClientRect(), dpr = Math.min(global.devicePixelRatio || 1, 2);
        const w = Math.max(2, Math.round(r.width * dpr)), h = Math.max(2, Math.round(r.height * dpr));
        renderer.setSize(w, h, false);
        camera.aspect = w / h;
        if (cfg.screenX != null) camera.setViewOffset(w, h, Math.round(w * (0.5 - cfg.screenX)), Math.round(h * (0.5 - (cfg.screenY != null ? cfg.screenY : 0.5))), w, h);
        camera.updateProjectionMatrix();
      },
      frame(now) {
        if (dur) {
          const k = Math.min(1, (now - t0) / dur), e = inOut(k);
          pose.theta = from.theta + (to.theta - from.theta) * e;
          pose.phi = from.phi + (to.phi - from.phi) * e;
          pose.r = from.r + (to.r - from.r) * e;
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
        if (shadow) { const s = 1 - 0.1 * Math.sin(t * 0.85); shadow.scale.set(s, s, s); shadow.material.opacity = 0.9 - 0.2 * Math.sin(t * 0.85); }
        const sp = Math.sin(pose.phi);
        camera.position.set(pose.r * sp * Math.sin(pose.theta), pose.r * Math.cos(pose.phi), pose.r * sp * Math.cos(pose.theta));
        camera.lookAt(0, 0, 0);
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
