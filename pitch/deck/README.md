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
| 1 | 1 340 000 000 Kč | slide začíná prázdný, **1. klik** rozjede číslo od nuly (1,4 s) |
| 2 | video | klik = přehrát, po konci samo přejde dál |
| 3 | čtyři funkce + 3D brýle | 4 kliky, každý rozsvítí funkci a přiblíží jednu část brýlí (viz níže) |
| 4 | Meta / Google / Česká spořitelna | první řádek naskočí sám, pak 2 kliky |
| 5 | odpočet 1 340 000 000 → obří 0 Kč | spustí se sám, trvá asi 2,3 s |
| 6 | logo + brýle | brýle přiletí ze strany |
| 7 | technika: brýle → chytrý telefon → sandbox ČS a AI | visí během otázek |
| 8 | devět dalších funkcí aplikace (výběr) | visí během otázek |

Slide 3, co se přiblíží:

| Klik | Funkce | Část brýlí | Efekt |
|---|---|---|---|
| 1 | Ověří příjemce | nožička | ťuknutí (limetkové kruhy) |
| 2 | Zkontroluje jméno | kamera v rohu obruby | kruh kolem objektivu |
| 3 | Odhalí falešnou zprávu | reproduktor u ucha | limetkové zvukové vlny ven |
| 4 | Odpoví na otázky | mikrofon v mostu | limetkové zvukové vlny dovnitř |

## Video

**`video/iris.mp4`** – hotový spot (28,5 s, 1280 × 720, H.264 + AAC). Ve 22,0–24,5 s je na telefonu místo green
screenu obrazovka aplikace „Neplaťte“ (scénář FAKE_ENERGY: Energie Plus, 3 200 Kč, účet … 4821) s animací clony
z `IrisMotion.kt` a od 22,15 s hlas „platba zamítnuta“. Novou verzi ulož pod stejným jménem; když soubor chybí,
slide 2 je prázdný a klik ho přeskočí.

Video běží přes celé okno (na plátně, které není 16:9, se trochu ořízne po stranách – žádné pruhy) a dole ukazuje
tenká limetková linka, kolik z něj uběhlo. Zatemnění **B** taky kryje celé okno.

## Před pitchem zkontrolovat

- **Slide 1 a 5:** 1,34 mld Kč je **vlastní výpočet týmu**, ne číslo ČBA. Zpráva ČBA „E-šmejdi útočili na
  11,8 mld. korun“ (10. 11. 2026, leden–září 2026) uvádí pokusy o odčerpání 11,8 mld Kč a škodu klientů přes
  2,2 mld Kč; 1,34 mld je škoda bez podvodných telefonátů falešných bankéřů, které Iris neřeší. Na slidu je proto
  „Vlastní výpočet podle: ČBA, … (cit. Budín, 2026)“. Neříkat „ročně“ ani „podle ČBA 1,34 miliardy“ a mít po ruce,
  jaký podíl falešných bankéřů jste odečetli a odkud je. Číslo se mění na jednom místě: `BIG` v `index.html`.
- **Slide 7:** „vlastní ML model na rozpoznání podvodu“ = `core/…/ScamTextModel.kt` a `tools/ml/` na větvi `main`.

## Záloha

`NODE_PATH=<node_modules s playwright> node pitch/deck/render.js` vyrobí `deck.pdf` (každý krok = stránka, bez animací)
a kontrolní snímky do `shots/`.

## Soubory

- `index.html` – slidy, styly, ovládání.
- `glasses.js` – 3D model brýlí podle Ray-Ban Meta Wayfarer (vlastní, procedurální; žádná cizí data ani loga).
- `vendor/three-r158.min.js` – three.js (MIT), `fonts/` – Geist (OFL), `assets/` – logo z `docs/design/iris/assets/`.
