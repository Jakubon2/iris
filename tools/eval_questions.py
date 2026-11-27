#!/usr/bin/env python3
"""Evaluace AI asistenta na sadě 40 otázek (core/src/test/resources/eval/otazky.tsv).

Nejdřív: ./gradlew :core:test  (vytvoří core/build/eval/offline.tsv a router.json – stejný prompt
a schéma jako aplikace). Pak: python3 tools/eval_questions.py [--model claude-haiku-5-5]

Do API jde jen text otázky z testovací sady. Klíč z local.properties (anthropic.apiKey), nikdy se nevypisuje.
Výstup: docs/eval-otazky.md
"""
import argparse
import json
import pathlib
import statistics
import time
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
TIMEOUT_S = 2.5  # stejný limit jako v aplikaci


def api_key():
    for line in (ROOT / "local.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith("anthropic.apiKey="):
            return line.split("=", 1)[1].strip()
    raise SystemExit("Chybí anthropic.apiKey v local.properties")


def call(key, model, router, text):
    body = {
        "model": model,
        "max_tokens": 1024,
        "system": router["system"],
        "output_config": {"effort": "low", "format": {"type": "json_schema", "schema": router["schema"]}},
        "messages": [{"role": "user", "content": text}],
    }
    req = urllib.request.Request(
        "https://api.anthropic.com/v1/messages",
        data=json.dumps(body).encode(),
        headers={"x-api-key": key, "anthropic-version": "2023-06-01", "content-type": "application/json"},
    )
    t0 = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            resp = json.load(r)
    except urllib.error.HTTPError as e:
        return None, (time.monotonic() - t0) * 1000, f"HTTP {e.code}"
    ms = (time.monotonic() - t0) * 1000
    if resp.get("stop_reason") != "end_turn":
        return None, ms, resp.get("stop_reason")
    text_out = next((c["text"] for c in resp["content"] if c.get("type") == "text"), None)
    return json.loads(text_out), ms, None


def label(o, faq_ids):
    """Stejná pravidla jako RoutedQuestion.toQuestion v :core."""
    if o is None:
        return "UNKNOWN"
    k = o.get("kind", "UNKNOWN")
    if k == "FAQ":
        return f"FAQ:{o.get('faq_id')}" if o.get("faq_id") in faq_ids else "UNKNOWN"
    if k == "PAYMENTS_TO" and not o.get("counterparty") and not o.get("category"):
        return "SPENDING"
    if k == "EXCHANGE_RATE":
        cur = (o.get("currency") or "").upper()
        return "EXCHANGE_RATE" if len(cur) == 3 and cur.isalpha() and cur != "CZK" else "UNKNOWN"
    return k


def main():
    import sys
    sys.stdout.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default="claude-haiku-5-5")
    args = ap.parse_args()

    ev = ROOT / "core/build/eval"
    router = json.loads((ev / "router.json").read_text(encoding="utf-8"))
    faq_prop = router["schema"]["properties"]["faq_id"]
    faq_ids = {v for alt in faq_prop.get("anyOf", [faq_prop]) for v in alt.get("enum", []) if v}
    rows = [l.split("\t") for l in (ev / "offline.tsv").read_text(encoding="utf-8").splitlines() if l.strip()]
    key = api_key()

    _, _, err = call(key, args.model, router, "Kolik mám na účtu?")  # zahřátí jako v aplikaci (schéma, spojení)
    if err:
        raise SystemExit(f"API odmítlo požadavek ({err}) – oprav prompt/schéma, než budeš hodnotit.")

    out, lat = [], []
    for group, text, expected, offline in rows:
        exp = set(expected.split("|"))
        o, ms, err = call(key, args.model, router, text)
        llm = label(o, faq_ids) if err is None else "UNKNOWN"
        lat.append(ms)
        in_time = ms <= TIMEOUT_S * 1000
        # Aplikace: pravidla první, LLM jen při UNKNOWN a jen když stihne limit.
        final = offline if offline != "UNKNOWN" else (llm if in_time else "UNKNOWN")
        out.append(dict(group=group, text=text, exp=exp, offline=offline, llm=llm, ms=ms, final=final, err=err))
        print(f"{'OK ' if final in exp else 'XX '} {ms:6.0f} ms  {final:22} {text}" + (f"  [chyba {err}]" if err else ""))

    def ok(rs, f):
        return sum(1 for r in rs if r[f] in r["exp"])

    groups = ["banka", "faq", "mimo", "tezke"]
    names = {"banka": "otázky na účet", "faq": "časté otázky (FAQ)", "mimo": "mimo téma", "tezke": "hovorové / nejasné"}
    md = [
        "# Evaluace AI asistenta – 40 otázek",
        "",
        f"Model `{args.model}` (effort low, structured output), limit {TIMEOUT_S:.1f} s jako v aplikaci. "
        f"Spuštěno {time.strftime('%d. %m. %Y %H:%M')}, `python3 tools/eval_questions.py`.",
        "",
        "**Syntetická sada**: otázky jsou vymyšlené, napsané tak, jak je vrací rozpoznávání řeči "
        "(bez diakritiky, hovorově, s překlepy). Nejsou od skutečných klientů. "
        "Sada: `core/src/test/resources/eval/otazky.tsv`.",
        "",
        "Do LLM jde jen text otázky. Pravidla (offline) jdou první, LLM jen když pravidla nevědí.",
        "",
        "| skupina | otázek | jen pravidla | jen LLM | **aplikace (pravidla → LLM)** |",
        "|---|---:|---:|---:|---:|",
    ]
    for g in groups:
        rs = [r for r in out if r["group"] == g]
        md.append(f"| {names[g]} | {len(rs)} | {ok(rs, 'offline')} | {ok(rs, 'llm')} | **{ok(rs, 'final')}** |")
    md.append(f"| **celkem** | {len(out)} | {ok(out, 'offline')} | {ok(out, 'llm')} | **{ok(out, 'final')}** |")
    wrong_offline = sum(1 for r in out if r["offline"] not in ("UNKNOWN",) and r["offline"] not in r["exp"])
    late = sum(1 for r in out if r["ms"] > TIMEOUT_S * 1000)
    errors = sum(1 for r in out if r["err"])
    md += [
        "",
        f"- Pravidla odpověděla špatně: **{wrong_offline}×** (jinak otázku nechají na LLM).",
        f"- Latence LLM: medián {statistics.median(lat):.0f} ms, max {max(lat):.0f} ms; "
        f"přes limit {TIMEOUT_S:.1f} s: {late} z {len(lat)}. Chyby API: {errors}.",
        "",
        "## Všechny otázky",
        "",
        "| skupina | otázka | očekáváno | pravidla | LLM | ms | aplikace |",
        "|---|---|---|---|---|---:|:---:|",
    ]
    for r in out:
        mark = "✅" if r["final"] in r["exp"] else "❌"
        md.append(
            f"| {r['group']} | {r['text']} | {' / '.join(sorted(r['exp']))} | {r['offline']} | {r['llm']} | "
            f"{r['ms']:.0f} | {mark} {r['final']} |"
        )
    (ROOT / "docs/eval-otazky.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    print(f"\naplikace: {ok(out, 'final')}/{len(out)}, jen LLM: {ok(out, 'llm')}/{len(out)}, "
          f"medián {statistics.median(lat):.0f} ms, přes limit {late}, chyby API {errors} → docs/eval-otazky.md")
    if errors:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
