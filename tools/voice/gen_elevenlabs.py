#!/usr/bin/env python3
"""Nahrávky vět Iris z ElevenLabs → app/src/main/assets/voice/<sha1>.mp3 + index.json.

Klíč a hlas z local.properties (elevenlabs.apiKey, elevenlabs.voiceId, volitelně elevenlabs.model),
nikdy z příkazové řádky ani do commitu. Věty z tools/voice/phrases.txt (+ phrases-dated.txt).
Už stažené věty se přeskočí. Klíč souboru = SHA-1 normalizovaného textu (stejně jako VoiceText.key v :core).

  ./gradlew :core:exportVoicePhrases      # nejdřív aktuální seznam vět
  python3 tools/voice/gen_elevenlabs.py   # pak nahrávky (--force = přegenerovat i existující)
"""
import hashlib
import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "app/src/main/assets/voice"
SPACES = re.compile(r"[\s  ]+")
# Varování (scéna B, neověřené jméno): stabilněji – vážně, ale bez paniky a ne pomalu.
WARNING = re.compile(r"Pozor|Doporučuji neplatit|podvodn|nikdy neplatila|ještě neplatila|neověřuje|zavolat|Volám", re.I)
NORMAL_SETTINGS = {"stability": 0.65, "similarity_boost": 0.8, "style": 0, "use_speaker_boost": True, "speed": 0.95}
WARNING_SETTINGS = {"stability": 0.8, "similarity_boost": 0.8, "style": 0, "use_speaker_boost": True, "speed": 1.0}


def normalize(t: str) -> str:
    return SPACES.sub(" ", t).strip()


def spoken(t: str) -> str:
    """Výslovnost jako VoiceText.spoken: George anglicky (Džordž, v Džordži). Klíč souboru zůstává z původního textu."""
    t = re.sub(r"\bGeorge\b", "Džordž", t)
    return re.sub(r"\bGeorg(?=\w*\b)", "Džordž", t)


def props() -> dict:
    p = {}
    for line in (ROOT / "local.properties").read_text(encoding="utf-8").splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.split("=", 1)
            p[k.strip()] = v.strip()
    return p


def main() -> int:
    p = props()
    key, voice = p.get("elevenlabs.apiKey", ""), p.get("elevenlabs.voiceId", "")
    model = p.get("elevenlabs.model", "eleven_multilingual_v2")
    if not key or not voice:
        print("Chybí elevenlabs.apiKey / elevenlabs.voiceId v local.properties.", file=sys.stderr)
        return 1
    phrases = []
    for name in ("phrases.txt", "phrases-dated.txt", "phrases-tutorial.txt"):
        f = Path(__file__).parent / name
        if f.exists():
            phrases += [normalize(l) for l in f.read_text(encoding="utf-8").splitlines() if normalize(l)]
    phrases = sorted(set(phrases))
    OUT.mkdir(parents=True, exist_ok=True)
    index_file = OUT / "index.json"
    index = json.loads(index_file.read_text(encoding="utf-8")) if index_file.exists() else {}
    done = failed = 0
    for text in phrases:
        name = hashlib.sha1(text.encode("utf-8")).hexdigest() + ".mp3"
        target = OUT / name
        if target.exists() and target.stat().st_size > 0 and "--force" not in sys.argv:
            index[text] = name
            continue
        body = json.dumps({
            "text": spoken(text), "model_id": model, "language_code": "cs",
            "voice_settings": WARNING_SETTINGS if WARNING.search(text) else NORMAL_SETTINGS,
        }).encode("utf-8")
        req = urllib.request.Request(
            f"https://api.elevenlabs.io/v1/text-to-speech/{voice}?output_format=mp3_44100_128",
            data=body, method="POST",
            headers={"xi-api-key": key, "Content-Type": "application/json", "Accept": "audio/mpeg"},
        )
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                target.write_bytes(r.read())
            index[text] = name
            done += 1
            print(f"✓ {text}")
        except Exception as e:  # tělo chyby se nevypisuje (může obsahovat odeslaná data)
            failed += 1
            print(f"✗ {text} ({type(e).__name__} {getattr(e, 'code', '')})", file=sys.stderr)
    index_file.write_text(json.dumps(dict(sorted(index.items())), ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Nově {done}, chyb {failed}, celkem v indexu {len(index)}. Pak ./gradlew assembleDebug.")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
