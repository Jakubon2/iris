#!/usr/bin/env python3
"""Trénink ML skóre podvodných textů (SMS, dopisy z OCR) pro ScamTextModel v :core.

Model: znakové n-gramy 2–4 v rámci slov (jako sklearn char_wb), sublineární TF × IDF,
L2 normalizace, logistická regrese s L2 regularizací. Bez scikit-learn – jen numpy
(a scipy L-BFGS, pokud je; jinak gradientní sestup).

Výstupy:
  core/src/main/resources/scam_model.json   váhy pro Kotlin (ScamTextModel)
  tools/ml/parity.tsv                       ukázkové texty + pravděpodobnost z Pythonu (test parity)
  stdout                                    metriky na odložené sadě

Spuštění z kořene repa:  python3 tools/ml/train.py

DŮLEŽITÉ: normalize() a ngrams() musí přesně odpovídat ScamTextModel.kt. Při změně upravit obojí
a znovu vygenerovat parity.tsv.
"""
import json
import math
import random
import sys
import unicodedata
from collections import Counter
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "tools/ml/data"
MODEL_OUT = ROOT / "core/src/main/resources/scam_model.json"
PARITY_OUT = ROOT / "tools/ml/parity.tsv"

SEED = 20261126
NGRAM = (2, 4)
MIN_DF = 2
MAX_FEATURES = 4000
L2 = 1e-4            # síla regularizace (λ/2 · ‖w‖² k průměrné log-ztrátě); vybráno 5-fold CV (log-ztráta)
TEST_SIZE = 0.25
MIN_PRECISION = 0.95  # práh volíme tak, aby na OOF predikcích precision ≥ 0.95 a recall byl co nejvyšší
ALLOWED = set(".:/@-_?=&%+")
DIGITS = 6           # zaokrouhlení vah v JSONu (desetinná místa); parita se počítá už se zaokrouhlenými


# ---------- normalizace a rysy (zrcadlo ScamTextModel.kt) ----------

def normalize(text: str) -> str:
    """NFD, bez diakritiky (kategorie Mn), ASCII malá písmena, číslice → '0',
    povolená interpunkce zůstává, vše ostatní → mezera, sloučené mezery."""
    t = unicodedata.normalize("NFD", text)
    out = []
    for c in t:
        if unicodedata.category(c) == "Mn":
            continue
        if "A" <= c <= "Z":
            out.append(chr(ord(c) + 32))
        elif "a" <= c <= "z":
            out.append(c)
        elif "0" <= c <= "9":
            out.append("0")
        elif c in ALLOWED:
            out.append(c)
        else:
            out.append(" ")
    return " ".join("".join(out).split())


def ngrams(norm: str) -> Counter:
    """Znakové n-gramy v rámci slov; slovo je obalené mezerami (' slovo ')."""
    counts = Counter()
    if not norm:
        return counts
    for word in norm.split(" "):
        p = " " + word + " "
        for n in range(NGRAM[0], NGRAM[1] + 1):
            for i in range(len(p) - n + 1):
                counts[p[i:i + n]] += 1
    return counts


def sigmoid(z: float) -> float:
    if z >= 0:
        return 1.0 / (1.0 + math.exp(-z))
    e = math.exp(z)
    return e / (1.0 + e)


def score_one(text: str, features: dict, bias: float) -> float:
    """Referenční inference po jednom textu – přesně to, co dělá Kotlin."""
    counts = ngrams(normalize(text))
    vals = []
    for g, c in counts.items():
        f = features.get(g)
        if f is None:
            continue
        idf, w = f
        vals.append(((1.0 + math.log(c)) * idf, w))
    norm = math.sqrt(sum(v * v for v, _ in vals))
    z = bias
    if norm > 0.0:
        z += sum(v * w for v, w in vals) / norm
    return sigmoid(z)


# ---------- data ----------

def load(name):
    lines = (DATA / name).read_text(encoding="utf-8").splitlines()
    return [l.strip() for l in lines if l.strip() and not l.startswith("#")]


def ocr_noise(text: str, rnd: random.Random) -> str:
    """Syntetický šum OCR / přepisu: bez diakritiky, mezery v adresách, záměny znaků, výpadky."""
    t = text
    if rnd.random() < 0.6:
        t = "".join(c for c in unicodedata.normalize("NFD", t) if unicodedata.category(c) != "Mn")
    if rnd.random() < 0.3:
        t = t.upper()
    out = []
    for c in t:
        r = rnd.random()
        if c == "." and r < 0.35:
            out.append(rnd.choice([" .", ". ", " . "]))
        elif c in "oO" and r < 0.05:
            out.append("0")
        elif c in "lI" and r < 0.05:
            out.append("1")
        elif c == "m" and r < 0.05:
            out.append("rn")
        elif c.isalpha() and r < 0.015:
            continue  # vypadlé písmeno
        elif c == " " and r < 0.03:
            continue  # slepená slova
        else:
            out.append(c)
    return "".join(out)


def build_dataset():
    scam, legit = load("scam.txt"), load("legit.txt")
    rnd = random.Random(SEED)
    rows = []  # (text, label, group)
    for label, lines in ((1, scam), (0, legit)):
        for i, line in enumerate(lines):
            g = f"{label}-{i}"
            rows.append((line, label, g))
            rows.append((ocr_noise(line, rnd), label, g))  # varianta zůstává ve stejné skupině
    return scam, legit, rows


def group_split(rows, test_size, seed):
    """Stratifikovaný split po skupinách (originál + jeho OCR varianta jdou vždy spolu)."""
    rnd = random.Random(seed)
    test_groups = set()
    for label in (0, 1):
        groups = sorted({g for _, y, g in rows if y == label})
        rnd.shuffle(groups)
        test_groups.update(groups[: round(len(groups) * test_size)])
    train = [r for r in rows if r[2] not in test_groups]
    test = [r for r in rows if r[2] in test_groups]
    return train, test


def group_folds(rows, k, seed):
    rnd = random.Random(seed)
    folds = [set() for _ in range(k)]
    for label in (0, 1):
        groups = sorted({g for _, y, g in rows if y == label})
        rnd.shuffle(groups)
        for i, g in enumerate(groups):
            folds[i % k].add(g)
    return folds


# ---------- model ----------

def fit_vocab(texts):
    df = Counter()
    for t in texts:
        df.update(ngrams(normalize(t)).keys())
    cand = [(g, d) for g, d in df.items() if d >= MIN_DF]
    cand.sort(key=lambda x: (-x[1], x[0]))
    cand = cand[:MAX_FEATURES]
    n = len(texts)
    vocab = {g: i for i, (g, _) in enumerate(cand)}
    idf = np.array([math.log((1 + n) / (1 + d)) + 1.0 for _, d in cand])
    return vocab, idf


def vectorize(texts, vocab, idf):
    X = np.zeros((len(texts), len(vocab)))
    for r, t in enumerate(texts):
        for g, c in ngrams(normalize(t)).items():
            j = vocab.get(g)
            if j is not None:
                X[r, j] = (1.0 + math.log(c)) * idf[j]
        nrm = np.linalg.norm(X[r])
        if nrm > 0:
            X[r] /= nrm
    return X


def fit_lr(X, y):
    n, d = X.shape

    def loss_grad(theta):
        w, b = theta[:-1], theta[-1]
        z = X @ w + b
        p = 1.0 / (1.0 + np.exp(-z))
        # stabilní log-ztráta
        loss = np.mean(np.logaddexp(0, z) - y * z) + 0.5 * L2 * w @ w
        err = (p - y) / n
        g = np.empty(d + 1)
        g[:-1] = X.T @ err + L2 * w
        g[-1] = err.sum()
        return loss, g

    theta = np.zeros(d + 1)
    try:
        from scipy.optimize import minimize
        res = minimize(loss_grad, theta, jac=True, method="L-BFGS-B", options={"maxiter": 2000})
        theta = res.x
    except ImportError:
        lr = 5.0
        for _ in range(5000):
            _, g = loss_grad(theta)
            theta -= lr * g
    return theta[:-1], float(theta[-1])


def train(rows):
    texts = [t for t, _, _ in rows]
    y = np.array([lab for _, lab, _ in rows], dtype=float)
    vocab, idf = fit_vocab(texts)
    X = vectorize(texts, vocab, idf)
    w, b = fit_lr(X, y)
    return vocab, idf, w, b


def predict(model, texts):
    vocab, idf, w, b = model
    X = vectorize(texts, vocab, idf)
    return 1.0 / (1.0 + np.exp(-(X @ w + b)))


def metrics(y, p, thr):
    pred = (p >= thr).astype(int)
    tp = int(((pred == 1) & (y == 1)).sum())
    fp = int(((pred == 1) & (y == 0)).sum())
    fn = int(((pred == 0) & (y == 1)).sum())
    tn = int(((pred == 0) & (y == 0)).sum())
    prec = tp / (tp + fp) if tp + fp else 0.0
    rec = tp / (tp + fn) if tp + fn else 0.0
    f1 = 2 * prec * rec / (prec + rec) if prec + rec else 0.0
    return dict(precision=prec, recall=rec, f1=f1, tp=tp, fp=fp, fn=fn, tn=tn)


def choose_threshold(y, p):
    best = None
    for thr in np.arange(0.20, 0.81, 0.05):
        m = metrics(y, p, thr)
        key = (m["precision"] >= MIN_PRECISION, m["recall"], m["f1"], -abs(thr - 0.5))
        if best is None or key > best[0]:
            best = (key, round(float(thr), 2))
    return best[1]


def report(title, m):
    print(f"{title}: precision {m['precision']:.3f}  recall {m['recall']:.3f}  F1 {m['f1']:.3f}")
    print(f"  matice záměn (řádky skutečnost, sloupce predikce):")
    print(f"               legit  podvod")
    print(f"    legit     {m['tn']:5d}  {m['fp']:6d}")
    print(f"    podvod    {m['fn']:5d}  {m['tp']:6d}")


PARITY_EXTRA = [
    "Ahoj, v kolik přijdeš na oběd?",
    "Váš účet byl zablokován. Ověřte se ihned na georqe-cs.net/overeni",
    "Na účet Vám přišla platba 1 200 Kč. Zůstatek 15 300 Kč. Česká spořitelna",
    "Zásilka čeká na doplatek 35 Kč: posta-cz-doplatek.com",
    "Váš ověřovací kód je 118 402. Nikomu jej nesdělujte.",
    "Babi, mám nové číslo, pošli mi prosím rychle peníze, vysvětlím později.",
    "Vyúčtování plynu najdete v zákaznickém portálu, přeplatek vrátíme na účet.",
    "VAS UCET BUDE ZRUSEN, OVERTE SE NA CS-OVERENI . COM",
    "Tady policie, převeďte úspory na bezpečný účet, nikomu to neříkejte.",
    "Faktura za internet 450 Kč, splatnost 10. 12., inkaso proběhne automaticky.",
    "",
    "   ",
    "😀 👍",
    "Platba kartou 89 Kč, Rohlik.cz.",
    "Investujte do kryptoměn, výnos 25 % měsíčně garantován!",
]


def main():
    scam, legit, rows = build_dataset()
    print(f"dataset: {len(scam)} podvodných + {len(legit)} běžných vět (ručně psané), "
          f"s OCR variantami {len(rows)} řádků")
    train_rows, test_rows = group_split(rows, TEST_SIZE, SEED)
    print(f"trénink {len(train_rows)} řádků, odložená sada {len(test_rows)} řádků "
          f"({sum(r[1] for r in test_rows)} podvodných)")

    # práh: 5-fold CV po skupinách jen na tréninkové části
    folds = group_folds(train_rows, 5, SEED)
    oof_y, oof_p = [], []
    for fg in folds:
        tr = [r for r in train_rows if r[2] not in fg]
        va = [r for r in train_rows if r[2] in fg]
        m = train(tr)
        oof_p.extend(predict(m, [t for t, _, _ in va]))
        oof_y.extend(r[1] for r in va)
    oof_y, oof_p = np.array(oof_y), np.array(oof_p)
    thr = choose_threshold(oof_y, oof_p)
    print(f"práh z 5-fold CV (precision ≥ {MIN_PRECISION}, max recall): {thr}")
    report("CV (OOF) při prahu", metrics(oof_y, oof_p, thr))

    model = train(train_rows)
    ty = np.array([r[1] for r in test_rows])
    tp = predict(model, [r[0] for r in test_rows])
    report(f"ODLOŽENÁ SADA, práh {thr}", metrics(ty, tp, thr))
    report("ODLOŽENÁ SADA, práh 0.5", metrics(ty, tp, 0.5))
    wrong = [(r[0], r[1], p) for r, p in zip(test_rows, tp) if (p >= thr) != (r[1] == 1)]
    for t, lab, p in wrong:
        print(f"  CHYBA {'podvod' if lab else 'legit '} p={p:.3f}  {t[:90]}")

    # finální model na všech datech, stejné hyperparametry a práh
    vocab, idf, w, b = train(rows)
    feats = {}
    for g, j in vocab.items():
        feats[g] = [round(float(idf[j]), DIGITS), round(float(w[j]), DIGITS)]
    bias = round(b, DIGITS)
    out = {
        "version": 1,
        "ngram": list(NGRAM),
        "threshold": thr,
        "bias": bias,
        "trained_on": f"{len(rows)} syntetických řádků ({len(scam)}+{len(legit)} vět + OCR varianty)",
        "features": feats,
    }
    MODEL_OUT.parent.mkdir(parents=True, exist_ok=True)
    MODEL_OUT.write_text(json.dumps(out, ensure_ascii=True, separators=(",", ":")), encoding="utf-8")
    print(f"model: {MODEL_OUT.relative_to(ROOT)} ({MODEL_OUT.stat().st_size} B, {len(feats)} rysů)")

    # parita: ruční ukázky + pár řádků z dat, skóre referenční inferencí se zaokrouhlenými vahami
    rnd = random.Random(SEED + 1)
    samples = PARITY_EXTRA + rnd.sample([r[0] for r in rows], 10)
    lines = ["# pravděpodobnost\ttext   (generuje tools/ml/train.py, nečíst ručně)"]
    for t in samples:
        assert "\t" not in t and "\n" not in t
        lines.append(f"{score_one(t, feats, bias)!r}\t{t}")
    PARITY_OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"parita: {PARITY_OUT.relative_to(ROOT)} ({len(samples)} textů)")
    for t in PARITY_EXTRA[:10]:
        print(f"  {score_one(t, feats, bias):.3f}  {t}")


if __name__ == "__main__":
    sys.exit(main())
