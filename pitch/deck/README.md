# Iris – pitch deck

Otevři `index.html` v Chromu (jde i dvojklikem, bez serveru a bez internetu) a zmáčkni **F** pro celou obrazovku.

| Klávesa | Co dělá |
|---|---|
| klik, →, mezerník, PageDown (klikr) | další krok |
| ←, PageUp, pravé tlačítko | zpět |
| 1–8 | skok na slide |
| F | celá obrazovka |
| B | černá obrazovka |

## Slidy a kliky

| # | Slide | Kliky |
|---|---|---|
| 1 | 1 500 000 000 Kč | slide začíná prázdný, **1. klik** rozjede číslo od nuly (1,4 s) |
| 2 | video | klik = přehrát, po konci samo přejde dál |
| 3 | čtyři funkce + 3D brýle | 4 kliky, každý rozsvítí funkci a přiblíží jednu část brýlí (viz níže) |
| 4 | Meta / Google / Česká spořitelna | první řádek naskočí sám, pak 2 kliky |
| 5 | odpočet 1 500 000 000 → obří 0 Kč | spustí se sám, trvá asi 2,3 s |
| 6 | logo + brýle | brýle přiletí ze strany |
| 7 | technika: brýle → chytrý telefon → sandbox ČS a AI | visí během otázek |
| 8 | devět dalších funkcí aplikace (výběr) | visí během otázek |

Slide 3, co se přiblíží:

| Klik | Funkce | Část brýlí | Efekt |
|---|---|---|---|
| 1 | Ověří příjemce | nožička | ťuknutí (limetkové kruhy) |
| 2 | Zkontroluje jméno | kamera v rohu obruby | kruh kolem objektivu |
| 3 | Odhalí falešnou zprávu | reproduktor u ucha | zvukové vlny ven |
| 4 | Odpoví na otázky | mikrofon v mostu | zvukové vlny dovnitř |

## Video

Hotové video ulož jako **`video/iris.mp4`** (1920 × 1080, H.264). Dokud tam není, slide 2 je prázdný a klik ho přeskočí.

## Před pitchem zkontrolovat

- **Slide 1 a 5:** 1,5 mld Kč je **odhad**: škoda klientů bank za leden–září 2026 podle ČBA (přes 2,2 mld Kč,
  zveřejněno 10. 11. 2026) bez podvodných telefonátů falešných bankéřů (zhruba 35 %), které Iris neřeší.
  Neříkat „ročně“ ani „podle ČBA 1,5 miliardy“. Mít po ruce zdroj těch 35 % – ČBA rozpad podle typu podvodu
  nezveřejňuje. Přesně vychází 2,2 × 0,65 = 1,43 mld. Číslo se mění na jednom místě: `BIG` v `index.html`.
- **Slide 7:** „vlastní ML model na podvodné SMS“ = `core/…/ScamTextModel.kt` a `tools/ml/` na větvi `main`.

## Záloha

`NODE_PATH=<node_modules s playwright> node pitch/deck/render.js` vyrobí `deck.pdf` (každý krok = stránka, bez animací)
a kontrolní snímky do `shots/`.

## Soubory

- `index.html` – slidy, styly, ovládání.
- `glasses.js` – 3D model brýlí (vlastní, procedurální; žádná cizí data ani loga).
- `vendor/three-r158.min.js` – three.js (MIT), `fonts/` – Geist (OFL), `assets/` – logo z `docs/design/iris/assets/`.
