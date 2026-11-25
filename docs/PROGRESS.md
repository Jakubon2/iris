# Průběh práce (autonomní režim)

Záznam toho, co se dělalo, zatímco byl tým pryč. Nejnovější nahoře.

## Čt 26. 11. – noc

- **Podklady k pitchi** v `pitch/`: `slides.pdf` (5 slidů hlavního pitche + 8 záložních na Q&A, vlastní značka, Atkinson Hyperlegible), `script.md` (text řečníka slovo od slova na 3:00 + 10 odpovědí na otázky poroty), `README.md` (jak přepínat slidy a zrcadlení telefonu). **Doplnit:** ověřené číslo o podvodech (slide 1 a 10) a čísla ze Statistiky zkoušek (slide 3 a 11), pak `node pitch/render.js`.

- **APK v16** (`druhe-oci-v16.apk`, sha256 začíná `2b5eeab5d58e6edf`): statistika zkoušek + pojistka fotky + vše předchozí.
- **Statistika zkoušek** (Nastavení → Pro vývojáře → Statistika zkoušek): úspěšnost X/Y, bez zásahu, medián a 90 % latence ťuknutí → otázka, fotka, nejhorší ticho, posledních 20 pokusů, „Sdílet souhrn“ → věta do pitche. „Připravit demo“ ji nemaže.
- Běží: podklady k pitchi (slidy + scénář řečníka), screenshot testy UI bez telefonu (vizuální kontrola), hledání chyb, které by mohly shodit demo.

- **QR kódy k tisku mají stejnou hustotu mřížky** (všechny verze 6, 41 modulů) – kartičky pro porotce se tak neliší ničím kromě malého čísla. Kartičky i rekvizity přegenerované, QR v PDF ověřené.
- **Kartičky pro porotce** `print/karticky-porota.pdf` – 3 stejné karty (O2 / řemeslník / podvod), porotce si vybere naslepo.
- **Pojistka fotky:** když brýle nevyfotí do 3 s, fotí telefon (+2 testy, celkem 124 testů jádra).
