# Evaluace Strážce – syntetická data

> **Všechna čísla jsou ze SYNTETICKÝCH dat**, která sestavil tým. Nejde o skutečné platby ani zprávy
> klientů a výsledky na reálném provozu budou horší. Čísla ukazují, jak se pravidla chovají na typových
> situacích – ne úspěšnost v praxi.

Reprodukce: `./gradlew :core:test` (platby → `core/build/eval/payments.md`, test `EvalPaymentsTest`),
model textů `python3 tools/ml/train.py` (podrobnosti `tools/ml/README.md`).

## 1. Platby – Strážce (historie, nahlášené účty, ověření jména)

Sada 280 plateb (205 běžných, 75 podvodů), deterministická (seed 2026). Registr jmen pokrývá účty
v sadě kromě typu „účet mimo registr“.

- **Zastaveno** = platba se nenabídne (`REPORTED`, `NAME_MISMATCH`), nabídne se zavolat blízké osobě.
- **Upozorněno** = platba se nabídne s varováním nebo informací (`UNUSUAL_AMOUNT`, `DUPLICATE`, `NEW_RECIPIENT`).

| Typ | Počet | Zastaveno | Upozorněno | Bez varování |
|---|---:|---:|---:|---:|
| 🟢 známý odběratel, běžná částka | 120 | 0 | 0 | 120 |
| 🟢 nový příjemce, jméno sedí | 40 | 0 | 40 | 0 |
| 🟢 nová firma, QR bez jména | 15 | 0 | 15 | 0 |
| 🟢 OSVČ: obchodní název × jméno majitele | 10 | **10** | 0 | 0 |
| 🟢 známý odběratel, roční doplatek | 10 | 0 | 10 | 0 |
| 🟢 známý odběratel, jiný název v QR | 10 | 0 | 10 | 0 |
| 🔴 nahlášený účet (podvržený QR) | 20 | 20 | 0 | 0 |
| 🔴 falešná firma, účet v registru na jiné jméno | 25 | 25 | 0 | 0 |
| 🔴 falešná firma, účet mimo registr | 10 | 0 | 10 | 0 |
| 🔴 bílý kůň, jméno sedí | 10 | 0 | 10 | 0 |
| 🔴 známý účet, podvržená částka | 10 | 0 | 10 | 0 |

**Shrnutí:**
- Strážce **zastavil 45 ze 75 podvodů (60 %)**, zbylých 30 **upozornil** – žádný podvod neprošel bez varování.
- **Falešně zastavil 10 ze 205 běžných plateb (5 %)** – všechno řemeslníci (OSVČ), kteří do QR píšou
  obchodní název a účet mají na své jméno. Ostatní běžné platby se nezastavují.
- Běžné platby s informací nebo varováním: 85 ze 205 (41 %) – hlavně „nový příjemce“, což je informace, ne poplach.

- **Známý odběratel s jiným názvem v QR se nezastaví** (0 z 10), jen varuje „jméno nesedí s majitelem účtu, kterému
  jste už platila. Opravdu zaplatit?“. Nesedící jméno zastaví jen účet, kterému klient ještě nikdy neplatil
  (historie je fakt, registr se může mýlit). Změna z noci pá/so (`docs/TECH_REVIEW.md` C6).

**Co z toho plyne:**
- Ověření jména je silné proti **vydávání se za firmu**, pokud je účet v registru. Mimo registr zbývá jen
  „nový příjemce“.
- **Bílý kůň** (podvodník uvede skutečné jméno majitele účtu) ověřením jména neprojde – chrání jen seznam
  nahlášených účtů a historie.
- **Slabé místo: OSVČ s obchodním názvem.** Varianta k rozhodnutí: u `NAME_MISMATCH`, kde registr vrací
  jméno fyzické osoby, jen varovat místo zastavení.
- Pozor na kruhovost: falešné firmy mají v syntetické sadě vždy úplně jiné jméno, proto 25/25.

## 2. Texty – ML skóre podvodných zpráv (`ScamTextModel`)

Model: znakové 2–4-gramy, TF-IDF, logistická regrese (4000 rysů), inference v čistém Kotlinu
(`core/src/main/resources/scam_model.json`, 106 kB). Data: 200 podvodných a 198 běžných českých zpráv,
napsané týmem (smyšlené domény, čísla a účty), plus šumové kopie jako po OCR → 796 řádků.
Odložená sada 200 zpráv (100/100), zpráva a její šumová kopie vždy na stejné straně.

| Práh | Precision | Recall | F1 | Běžné ✓ / falešný poplach | Podvody chyceno / propuštěno |
|---|---:|---:|---:|---|---|
| **0,65 (zvolený)** | 0,976 | 0,800 | 0,879 | 98 / 2 | 80 / 20 |
| 0,50 | 0,929 | 0,920 | 0,925 | 93 / 7 | 92 / 8 |

- Práh 0,65 = co nejméně falešných poplachů; počítá se s tím, že podvody s odkazem chytí pravidla
  `LinkGuard` (Poppy) a ML je jen doplněk (`ScamReason.ML_SCORE`).
- Model propouští hlavně podvody **bez odkazu a bez typických frází** („práce z domova“, „sestra s novým
  číslem“). Falešně označil např. „Dobrý den, tady instalatér, budu u Vás později.“
- Data jsou malá a od jednoho autora – model se mohl naučit styl psaní. Na skutečných SMS čekejte horší čísla.

## 3. Texty – celý řetězec LinkGuard (pravidla) + ML

Test `EvalTextsTest` (`./gradlew :core:test` → `core/build/eval/texts.md`), stejná syntetická sada
(`tools/ml/data/`, 200 podvodných a 198 běžných zpráv).

| Řetězec | Podvodné zachyceno | Běžné s falešným poplachem |
|---|---:|---:|
| jen pravidla LinkGuard | 72 z 200 | 1 z 198 |
| pravidla + ML | 199 z 200 | 1 z 198 |

- **Férové číslo jsou pravidla** – sadu neviděla: zachytí třetinu podvodů (ty s odkazem nebo „bezpečným účtem“)
  s jedním falešným poplachem na 198 běžných zpráv.
- Řádek „pravidla + ML“ je **nadsazený**: model se na těchto větách trénoval. Poctivé číslo za ML je odložená sada
  v oddílu 2 (záchyt 80 %, 2 falešné poplachy ze 100).
- Věta do pitche: *„Na syntetické sadě pravidla v telefonu varují u 1 z 198 běžných zpráv; ML přidává podvody bez
  odkazu. Na skutečných SMS to změří pilot.“*

## 4. Co tu ještě chybí

- OSVČ s obchodním názvem u nového příjemce se pořád zastaví (10/10) – odlišit obchodní název od falešné firmy
  bez skutečných dat nejde. Pilot: registr s IČO / obchodní firmou.
- Ověření na skutečných datech (anonymizované vzorky od banky) – mimo rozsah hackathonu.
