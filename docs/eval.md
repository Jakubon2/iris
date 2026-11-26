# Evaluace Strážce – syntetická data

> **Všechna čísla jsou ze SYNTETICKÝCH dat**, která sestavil tým. Nejde o skutečné platby ani zprávy
> klientů a výsledky na reálném provozu budou horší. Čísla ukazují, jak se pravidla chovají na typových
> situacích – ne úspěšnost v praxi.

Reprodukce: `./gradlew :core:test` (platby → `core/build/eval/payments.md`, test `EvalPaymentsTest`),
model textů `python3 tools/ml/train.py` (podrobnosti `tools/ml/README.md`).

## 1. Platby – Strážce (historie, nahlášené účty, ověření jména)

Sada 270 plateb (195 běžných, 75 podvodů), deterministická (seed 2026). Registr jmen pokrývá účty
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
| 🔴 nahlášený účet (podvržený QR) | 20 | 20 | 0 | 0 |
| 🔴 falešná firma, účet v registru na jiné jméno | 25 | 25 | 0 | 0 |
| 🔴 falešná firma, účet mimo registr | 10 | 0 | 10 | 0 |
| 🔴 bílý kůň, jméno sedí | 10 | 0 | 10 | 0 |
| 🔴 známý účet, podvržená částka | 10 | 0 | 10 | 0 |

**Shrnutí:**
- Strážce **zastavil 45 ze 75 podvodů (60 %)**, zbylých 30 **upozornil** – žádný podvod neprošel bez varování.
- **Falešně zastavil 10 ze 195 běžných plateb (5 %)** – všechno řemeslníci (OSVČ), kteří do QR píšou
  obchodní název a účet mají na své jméno. Ostatní běžné platby se nezastavují.
- Běžné platby s informací nebo varováním: 75 ze 195 (38 %) – hlavně „nový příjemce“, což je informace, ne poplach.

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

## 3. Co tu ještě chybí

- **`LinkGuard` (Poppy)** – pravidla pro odkazy a nátlak. Po napojení doplnit evaluaci textů za celý
  řetězec LinkGuard + ML (věta pro pitch: „zachytil X z Y podvodných zpráv, falešný poplach u Z z W běžných“).
- Ověření na skutečných datech (anonymizované vzorky od banky) – mimo rozsah hackathonu.
