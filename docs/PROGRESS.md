# Průběh práce (autonomní režim)

Záznam toho, co se dělalo, zatímco byl tým pryč. Nejnovější nahoře.

## Pá 27. 11. – noc

- **APK v42** (`iris-v42.apk`, sha256 začíná `cc657f9b268020ab`, commit `134c929`) – průvodce po přihlášení do Spořitelny pokračuje, nezačíná znovu Nainstalováno: Pixel 10.

- **APK v41** (`iris-v41.apk`, sha256 začíná `907919dcca4772e3`, commit `6b96766`) – kamera telefonu čeká na QR kód (tlačítko Vyfotit, vibrace, bez falešného Mám to), tlačítko Podívat se bez brýlí rovnou kamera Nainstalováno: Pixel 10.

- **APK v40** (`iris-v40.apk`, sha256 začíná `d3e29bccea1cb299`, commit `2290b70`) – doklad DEMO-, tlačítka varování nahoře, po zamítnutém otisku Zrušeno

- **APK v39** (`iris-v39.apk`, sha256 začíná `a9a50cbf0d4c186c`, commit `a4e7198`) – brýle: když neodpovídají (SERVICE_NOT_FOUND), nabídne restart a Aktualizovat v Meta AI

- **APK v38** (`iris-v38.apk`, sha256 začíná `435d7992f7357bf9`, commit `8413be3`) – skutečná poloha, Aktivita se šipkou a přejížděním, rozkliknutelná poslední aktivita, Nastavení s hláškami a zelenými brýlemi, Hlas+vývojář schované, kamera telefonu s náhledem Nainstalováno: Pixel 10.

- **APK v37** (`iris-v37.apk`, sha256 začíná `24ab73a763254718`, commit `58aa0d4`) – rychlejší varování, George anglicky, bez konceptu, výuka čeká na ťuknutí na brýle, okraje Nainstalováno: Pixel 10.

- **APK v36** (`iris-v36.apk`, sha256 začíná `243a770b2119bfff`, commit `3aea1f4`) – opravy z auditu: bezpečnost, konverzace, čeština, otázky Nainstalováno: sdk_gphone64_arm64, Pixel 10 (56101FDCR00156).

- **APK v35** (`iris-v35.apk`, sha256 začíná `0eb4d531e4c1b318`, commit `2a606a3`) – výdaje: součet za obchod, za co nejvíc utrácím Nainstalováno: Pixel 10.

- **APK v34** (`iris-v34.apk`, sha256 začíná `c83315b5d5e80ec6`, commit `c5a5af4`) – Přečti mi to, částka na terminálu, Volá mi banka – varování a hovor Lence Nainstalováno: Pixel 10.

- **APK v33** (`iris-v33.apk`, sha256 začíná `cd075d6addecf155`, commit `6b28976`) – hovor Lence hlasem, hlas Jana i po Připravit demo, QR až 3 fotky Nainstalováno: Pixel 10.

- **APK v32** (`iris-v32.apk`, sha256 začíná `9015cb2a06d1cdf6`, commit `3efbd37`) – main 3efbd37: technická revize (LinkGuard, mimo téma offline, jméno u známého účtu varuje), skutečný hovor Lence, pitch v2 Nainstalováno: Pixel 10.

- **APK v31** (`iris-v31.apk`, sha256 začíná `1e502e20d4cbeb9e`, commit `19ec33a`) – jayjay/iris-ui 19ec33a: animace kruhů podle stavu (David) + v30 rozhodnutí + Domů (banner brýle nepřipojené, zdroj fotky v kartě, souhrn dne)

- **APK v30** (`iris-v30.apk`, sha256 začíná `66fd8251477e4104`, commit `d2cd537` +neuložené změny) – ui: rozhodnutí komu → kolik → proč (příjemce velký, verdikt v hlavičce, Neplaťte, Platba odeslána, tlačítka 64 dp, vibrace), projektor s časovou osou bez odkazů, hlas: Podepisujete … pro …

- **APK v29** (`iris-v29.apk`, sha256 začíná `1c88ac648a88e2c8`, commit `f06f8f9` +neuložené změny) – fix: obrazovka rozhodnutí pozná nesedící jméno i podle nového znění (FAKE_ENERGY neukáže důvody nahlášeného účtu)

- **APK v28** (`iris-v28.apk`, sha256 začíná `700550fadf69c0a3`, commit `08a9a81` +neuložené změny) – ui: vždy světlý vzhled (systémový tmavý režim se nepřebírá), světlé systémové lišty

- **APK v27** (`iris-v27.apk`, sha256 začíná `88f66575c1edf268`, commit `4052185` +neuložené změny) – fix: pád při startu (questionRouter deklarovaný až za prvním buildFlow)

- **APK v26** (`iris-v26.apk`, sha256 začíná `fc683a2ef77ba5c1`, commit `18be64d`) – main = jayjay/iris-ui + Poppy (LinkGuard, podvodná zpráva, časté otázky, AI asistent, SMS), hlas Jany 204 vět, Připravit demo nechá demo režim a na pódiu hraje hlas jen z nahrávek

- **APK v25** (`iris-v25.apk`, sha256 začíná `5df1f4013f01b7b0`, commit `b551877`) – Iris vzhled (celá aplikace), obrazovka rozhodnutí, projektor, Aktivita, demo data Energie Plus, dvojí ťuknutí přes DAT Inputs

- **Přejmenování na Iris** – název aplikace, onboarding, oznámení, hlas a titulky („Iris: …“), README, BRIEF, DEMO, pitch a rekvizity; třídy `IrisApp`, `IrisService`, `IrisTheme`, log tag `Iris` (`logcat -s Iris`, ne `DruheOci`). Balíček a applicationId `cz.druheoci`, schéma `druheoci://` a ID kanálů oznámení beze změny: aplikace se nainstaluje přes starou a brýle se neregistrují znovu. Nové APK se mají jmenovat `iris-vNN.apk`.

## Čt 26. 11. – noc

- **APK v23** (`druhe-oci-v23.apk`, sha256 začíná `6e770bc8133fa0a9`) – dvojí ťuknutí: brýle pošlou nejdřív pauzu (= 1× ťuknutí), pak NEXT; NEXT do 2 s po startu přepne interakci na dotaz na banku. Zůstatek ze sandboxu ČS už funguje (ověřeno na hardwaru).

- **APK v22** (`druhe-oci-v22.apk`, sha256 začíná `b75e4f1c5dfaa054`) – na hardwaru ověřeno: **celý tok jen s brýlemi včetně skutečné platby přes Payments API sandboxu ČS** (balanceCheck APPR → „ano“ mikrofonem brýlí → otisk → POST /my/payments → podpis DONE). Opravy: „Přehled účtu není k dispozici“ při připojeném sandboxu (testovací účet má přes 10 mil. Kč, převod na slova to neuměl – teď do bilionu a záporné částky), po ťuknutí jen tón místo „Moment.“, „Dívám se.“ při delší fotce, brýlím 6,5 s na fotku (studená kamera ~4 s) než zkusí telefon, chyby v toku se logují.

- **APK v21** (`druhe-oci-v21.apk`, sha256 začíná `1e87593b88622ff5`) – **mikrofon brýlí a kamera brýlí spolu:** přepnutí Bluetooth do telefonního profilu (SCO) pozastaví session i kameru brýlí a pošle falešnou pauzu = „ťuknutí“. Teď: první věta a fotka v kvalitním zvuku, na mikrofon brýlí se přepne až při poslechu (po fotce); pauzy z brýlí do 2,5 s po přepnutí zvuku se ignorují; fotka se při selhání jednou zopakuje. **Dvojí ťuknutí brýle posílají** (KEYCODE_MEDIA_NEXT) → zeptat se banky; ověřeno, odpověď ze sandboxu ČS (HTTP 200).

- **APK v20** (`druhe-oci-v20.apk`, sha256 začíná `68d29f44f887cd1f`) – **oprava regrese:** při přepnutí Bluetooth na mikrofon brýlí (SCO) brýle samy pošlou mediální PAUSE, aplikace ho brala jako ťuknutí a interakci hned přerušila (nefungovaly QR ani otázky). Mediální povely se během interakce ignorují; výchozí mikrofon = telefon.

- **APK v19** (`druhe-oci-v19.apk`, sha256 začíná `88f7371611b1e25e`) – rychlejší chytré ťuknutí: fotka z brýlí startuje hned po ťuknutí souběžně s „Moment.“ (dřív až po dořečení, cca −1 s do otázky). Ověřit na hardwaru v Statistice zkoušek.

- **APK v18** (`druhe-oci-v18.apk`, sha256 začíná `a9338626b68ab097`) – opravené UI podle snímků: Ano/Ne a Zavolat/Nahlásit ukotvené dole (vidět i při velkém písmu), projektor ukazuje vždy poslední titulky, kontrastní Zastavit v tmavém motivu, skloňování „jednu/dvě/pět podezřelých plateb“, čipy se zalamují. Ověřeno na nových snímcích v `docs/screenshots/`.

- **Snímky obrazovek bez telefonu** (Robolectric + Roborazzi): 55 snímků v `docs/screenshots/` – telefon světlý/tmavý/velké písmo + projektor. Spuštění `./gradlew :app:recordRoborazziDebug`. Nalezené problémy v `docs/screenshots/ISSUES.md` (nejvážnější: tlačítka Ano/Ne pod ohybem obrazovky, na projektoru se usekne poslední titulek). Opravy právě běží.

- **APK v17** (`druhe-oci-v17.apk`, sha256 začíná `e3b8ca584721ccbb`): opravy pádů z revize kódu (níže).
- **Opravy, které by mohly shodit demo:** DAT inicializace jednou za proces (dřív pád při volání bez oprávnění / nové aktivitě), výjimky z korutin už neshodí aplikaci (globální handler), otisk/kamera s mrtvou aktivitou, SpeechRecognizer jen na hlavním vlákně, služba na pozadí bez oprávnění Bluetooth se nespustí (dřív pád), poškozená uložená data nesmažou Přehled ani neshodí start. „Připravit demo“ teď vypíná i platbu přes Payments API ČS.
- **CLAUDE.md a README** přepsané podle skutečného stavu (architektura, zjištění z hardwaru, rychlý start, řešení problémů).

- **Podklady k pitchi** v `pitch/`: `slides.pdf` (5 slidů hlavního pitche + 8 záložních na Q&A, vlastní značka, Atkinson Hyperlegible), `script.md` (text řečníka slovo od slova na 3:00 + 10 odpovědí na otázky poroty), `README.md` (jak přepínat slidy a zrcadlení telefonu). **Doplnit:** ověřené číslo o podvodech (slide 1 a 10) a čísla ze Statistiky zkoušek (slide 3 a 11), pak `node pitch/render.js`.

- **APK v16** (`druhe-oci-v16.apk`, sha256 začíná `2b5eeab5d58e6edf`): statistika zkoušek + pojistka fotky + vše předchozí.
- **Statistika zkoušek** (Nastavení → Pro vývojáře → Statistika zkoušek): úspěšnost X/Y, bez zásahu, medián a 90 % latence ťuknutí → otázka, fotka, nejhorší ticho, posledních 20 pokusů, „Sdílet souhrn“ → věta do pitche. „Připravit demo“ ji nemaže.
- Běží: podklady k pitchi (slidy + scénář řečníka), screenshot testy UI bez telefonu (vizuální kontrola), hledání chyb, které by mohly shodit demo.

- **QR kódy k tisku mají stejnou hustotu mřížky** (všechny verze 6, 41 modulů) – kartičky pro porotce se tak neliší ničím kromě malého čísla. Kartičky i rekvizity přegenerované, QR v PDF ověřené.
- **Kartičky pro porotce** `print/karticky-porota.pdf` – 3 stejné karty (O2 / řemeslník / podvod), porotce si vybere naslepo.
- **Pojistka fotky:** když brýle nevyfotí do 3 s, fotí telefon (+2 testy, celkem 124 testů jádra).
