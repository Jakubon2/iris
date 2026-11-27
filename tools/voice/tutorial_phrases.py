#!/usr/bin/env python3
"""Věty výuky „Co Iris umí“ (app/.../ui/Tutorial.kt) → tools/voice/phrases-tutorial.txt.

Bere výchozí profil demo: blízká osoba „Lence“, ženský rod. Věty dělí stejně jako VoiceText.sentences v :core.
Jiný profil doplní za běhu předehřátí v „Připravit demo“.
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = (ROOT / "app/src/main/java/cz/druheoci/ui/Tutorial.kt").read_text(encoding="utf-8")
SPACES = re.compile(r"[\s  ]+")


def sentences(text: str) -> list[str]:
    t = SPACES.sub(" ", text).strip()
    out, start, i = [], 0, 0
    while i < len(t):
        if t[i] in ".?!…" and i + 2 < len(t) and t[i + 1] == " " and t[i + 2].isupper():
            out.append(t[start:i + 1].strip())
            start = i + 2
            i = start
            continue
        i += 1
    if start < len(t):
        out.append(t[start:].strip())
    return [s for s in out if s]


body = SRC[SRC.index("internal fun tutorialLessons"):SRC.index("private fun talkBackOn")]
spoken = []
for m in re.finditer(r'Lesson\(\s*"([^"]+)",\s*listOf\((.*?)\),\s*listOf\(', body, re.S):
    title, block = m.group(1), m.group(2)
    texts = re.findall(r'"((?:[^"\\]|\\.)*)"', block)
    full = " ".join([title + "."] + texts).replace("$whom", "Lence").replace("$paid", "platila")
    spoken += sentences(full)
out = Path(__file__).parent / "phrases-tutorial.txt"
out.write_text("\n".join(sorted(set(spoken))) + "\n", encoding="utf-8")
print(f"{len(set(spoken))} vět → {out.relative_to(ROOT)}")
