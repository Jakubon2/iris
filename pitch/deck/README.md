# Iris – pitch deck

Otevři `index.html` v Chromu (jde i dvojklikem, bez serveru a bez internetu) a zmáčkni **F** pro celou obrazovku.

| Klávesa | Co dělá |
|---|---|
| klik, →, mezerník, PageDown (klikr) | další krok |
| ←, PageUp, pravé tlačítko | zpět |
| 1–7 | skok na slide |
| F | celá obrazovka |
| B | černá obrazovka |

## Slidy a kliky

| # | Slide | Kliky |
|---|---|---|
| 1 | 2 200 000 000 Kč | slide začíná prázdný, **1. klik** rozjede číslo od nuly |
| 2 | video | klik = přehrát, po konci samo přejde dál |
| 3 | čtyři funkce + 3D brýle | 4 kliky, každý otočí brýle a rozsvítí další funkci |
| 4 | Meta / Google / Česká spořitelna | první řádek naskočí sám, pak 2 kliky |
| 5 | 0 Kč | – |
| 6 | logo + brýle | – |
| 7 | technika | visí během otázek |

## Video

Hotové video ulož jako **`video/iris.mp4`** (1920 × 1080, H.264). Dokud tam není, slide 2 je prázdný a klik ho přeskočí.

## Před pitchem zkontrolovat

- **Slide 1:** 2,2 mld Kč je škoda klientů bank za **leden–září 2026** (ČBA, zveřejněno 10. 11. 2026). Neříkat „ročně“.
- **Slide 7:** čísla 220+ testů a 1,3 s jsou ze stavu repa a měření na Pixelu; v den pitche přepsat podle
  aplikace (Pro vývojáře → Statistika zkoušek). Jsou v `index.html` v atributech `data-to`.

## Záloha

`NODE_PATH=<node_modules s playwright> node pitch/deck/render.js` vyrobí `deck.pdf` (každý krok = stránka, bez animací)
a kontrolní snímky do `shots/`.

## Soubory

- `index.html` – slidy, styly, ovládání.
- `glasses.js` – 3D model brýlí (vlastní, procedurální; žádná cizí data ani loga).
- `vendor/three-r158.min.js` – three.js (MIT), `fonts/` – Geist (OFL), `assets/` – logo z `docs/design/iris/assets/`.
