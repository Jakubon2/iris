# Iris, concept for Česká spořitelna

Hlasový bankovní strážce pro Meta Ray-Ban brýle. Ťukneš na brýle a podíváš se na QR Platbu nebo fakturu
(nebo se zeptáš banky). Aplikace ověří příjemce podle historie plateb a česky to řekne do ucha.
Platba se potvrdí „ano“ a otiskem prstu. Podvržený QR kód Strážce zastaví.

Produkt a pitch: [BRIEF.md](BRIEF.md) · pódium: [docs/DEMO.md](docs/DEMO.md) · slidy a text řečníka:
[pitch/](pitch/README.md) · technika pro Claude Code: [CLAUDE.md](CLAUDE.md) · průběh: [docs/PROGRESS.md](docs/PROGRESS.md)

**Prototyp: nikdy se neplatí skutečné peníze.**

## Rychlý start (člen týmu)

1. **Telefon:** Android 10+, aspoň **2 GB volného místa**, v Možnostech pro vývojáře zapnuté **Ladění USB**.
   Kabel, který přenáší data.
2. **Instalace APK** (nejnovější `iris-vNN.apk` z chatu, do v23 se jmenovala `druhe-oci-vNN.apk`):
   ```bash
   adb devices -l
   ```
   ```bash
   adb -s <SERIAL> install -r ~/Downloads/iris-vNN.apk
   ```
   `<SERIAL>` je první sloupec u telefonu (ne `emulator-…`). Nebo z Android Studia: `./gradlew installDebug`.
3. **První spuštění = průvodce:** vítání, soukromí, oprávnění (povolit vše), brýle, test hlasu
   („Řekněte ano“), jméno a blízká osoba, účet Spořitelny. Každý krok jde přeskočit.
4. **Brýle (jednou):** aplikace Meta AI → spárovat brýle → Nastavení → Informace o aplikaci → 5× klepnout
   na verzi → **Developer Mode** (potřebuje internet). Pak v Iris **Propojit v Meta AI** → povolit
   → **Připojit brýle** → povolit kameru. Čip nahoře ukáže „Brýle připojené“.
5. **Spořitelna (sandbox, volitelné):** čip **Připojit Spořitelnu** → Confirm. Testovací klient je
   Jiří Spokojený. V demu se nepoužívá.
6. **Ovládání:** **1× ťuknout na brýle** (nebo velké tlačítko) → „Moment.“ → podívat se na QR kód,
   fakturu či dopis, nebo se rovnou zeptat („Kolik mám na účtu?“). Ťuknutí během interakce = stop.
   Dvojité/trojité ťuknutí brýle neposílají.

## Před zkouškou a před pitchem

- **Nastavení → Pro vývojáře (malý odkaz úplně dole) → „Připravit demo“**: vynuluje zaplacené platby, Přehled a nahlášené účty,
  nastaví vždy otisk, mikrofon telefonu a zdroj fotky brýle. Bez toho může O2 hlásit „už zaplaceno“.
- „Platit přes API Spořitelny (sandbox)“ vypne „Připravit demo“ samo – v demu platí demo banka (pro jistotu zkontrolovat v Pro vývojáře).
- Spotify a jiné přehrávače ukončit. Brýle nabité, žádné aktualizace Meta AI ani firmwaru.
- Kompletní checklist, scénář, zrcadlení přes scrcpy a záchranné cesty: [docs/DEMO.md](docs/DEMO.md).

## Materiály

| Co | Kde |
|---|---|
| Rekvizity (složenka O2, nálepka na automat, faktura, energie) | `print/rekvizity.pdf` – tisk 100 %, QR ≥ 8 cm |
| 3 kartičky pro porotce (vybírá naslepo; 1 = O2, 2 = řemeslník, 3 = podvod) | `print/karticky-porota.pdf` |
| Slidy (5 hlavních + 8 záložních) | `pitch/slides.pdf` – doplnit čísla, pak `node pitch/render.js` |
| Text řečníka a odpovědi na otázky poroty | `pitch/script.md` |
| Statistika zkoušek (úspěšnost, latence, „Sdílet souhrn“ do pitche) | aplikace → Nastavení → Pro vývojáře → Statistika zkoušek |
| Koncept „Strážce v bankovní aplikaci“ (jen na otázky poroty) | aplikace → Nastavení → Koncept |

## Režimy bez brýlí (Pro vývojáře → Zdroj fotky)

- **Kamera telefonu** – focení telefonem (i záloha, když brýle nevyfotí do 3 s).
- **Vzorový obrázek** – čte uložený QR scénáře; na domovské obrazovce svítí červený pruh UKÁZKOVÝ REŽIM.
- **Simulované brýle** – MockDeviceKit (DAT bez hardwaru).

## Řešení problémů (z dosavadních zkoušek)

| Příznak | Řešení |
|---|---|
| `adb: device unauthorized` | Odemknout telefon, potvrdit „Povolit ladění USB?“. Když dialog nevyskočí: Pro vývojáře → Zrušit autorizace ladění USB, vypnout/zapnout Ladění USB, znovu kabel, `adb kill-server && adb devices`. |
| `adb: more than one device/emulator` | Vždy `adb -s <SERIAL> …` (sériové číslo z `adb devices -l`). |
| „Aplikaci nelze nainstalovat“ / `INSTALL_FAILED_INSUFFICIENT_STORAGE` | Málo místa – uvolnit aspoň 2 GB (`adb -s <SERIAL> shell df -h /data`). |
| `failed to stat …apk` | Soubor se stáhl pod jiným jménem – `mdfind -name .apk \| grep -e iris -e druhe-oci`. |
| Aplikace po otevření spadne | `adb -s <SERIAL> logcat -d -b crash \| tail -40` a poslat výstup. |
| „Your glasses need an update…“ / karta „Brýle potřebují aktualizovat aplikaci pro připojení“ | Tlačítko **Aktualizovat** (otevře Meta AI → připojení aplikací). Firmware je jiná věc. Typicky po přeinstalaci aplikace. |
| Stav brýlí „připojuji…“ | Developer Mode v Meta AI (po aktualizaci se může vypnout), Propojit v Meta AI, Připojit brýle. |
| Hned „nic jsem neslyšela“, v logu `chyba 12 LANGUAGE_NOT_SUPPORTED` | Nastavení telefonu → Systém → Jazyky → Rozpoznávání řeči → stáhnout češtinu; potřeba internet. |
| Ťuknutí na brýle pustí Spotify | Iris musí být otevřená nebo musí běžet služba na pozadí; Spotify ukončit. |
| Divný zvuk a tišší hlas při startu | To je přepnutí Bluetooth na mikrofon brýlí – na pódiu mikrofon telefonu (Pro vývojáře, nebo „Připravit demo“). |
| Brýle čtou „jiný“ QR kód | Zdroj fotky je „Vzorový obrázek“ – přepnout na brýle (červený pruh na domovské obrazovce). |

Logy: `adb -s <SERIAL> logcat -s Iris` (řádky `LATENCE …`, `rozpoznávání …`, `zvuk: …`, `ťuknutí …`).

## Vývoj

```bash
./gradlew :core:test        # JVM testy (Strážce, SPAYD, otázky na banku, tok interakce…)
./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```

Sandbox ČS: klíče jen v `local.properties` (`csas.apiKey`, `csas.clientId`, `csas.clientSecret`) –
nikdy do gitu. Návod: `tools/csas/README.md`.
