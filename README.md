<p align="center">
  <img src="docs/readme/hero.jpg" alt="Iris – concept for Česká spořitelna" width="100%">
</p>

<h1 align="center">Iris by Česká spořitelna</h1>

<p align="center">
  <b>Ťuknete. Podíváte se. Iris vám to řekne.</b><br>
  Hlasový strážce plateb pro chytré brýle – pro lidi, kterým čtení čísel účtů dělá potíže.
</p>

<p align="center">
  <a href="https://github.com/Jakubon2/druhe-oci/releases/download/iris-v42/iris-v42.apk"><b>⬇ Stáhnout aplikaci (APK, Android 10+)</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Jakubon2/druhe-oci/releases/tag/iris-v42">Release v42</a>
  &nbsp;·&nbsp;
  <a href="docs/otazky-poroty.md">Otázky a odpovědi</a>
</p>

> **Hackathonový prototyp.** Nikdy se neplatí skutečné peníze – vždy platí demo banka s ukázkovými daty.

---

## Problém

<img src="docs/readme/persona.jpg" alt="Marie u kuchyňského stolu" width="100%">

Podle České bankovní asociace podvodníci od ledna do září 2026 útočili na 11,8 miliardy korun a klienti
přišli o víc než 2,2 miliardy. Na podvody, které Iris řeší – podvržený QR kód, falešnou fakturu, podvodnou
zprávu nebo „bezpečný účet“ – podle našeho výpočtu připadá **1,34 miliardy korun** (bez telefonátů falešných bankéřů). Na papíře podvod nepoznáte: jméno na faktuře může být pravé
a číslo účtu podvržené. Pro slabozraké a starší lidi je navíc každé opisování čísla účtu z dopisu do telefonu
dřina a riziko.

## Řešení

Uživatelka ťukne na nožičku brýlí a podívá se na složenku, fakturu nebo dopis – nebo se rovnou zeptá
„Kolik mám na účtu?“. Iris přečte platbu, ověří příjemce podle **historie plateb v bance** a česky to řekne do ucha.
Zaplatí se jen po „ano“ a **otisku prstu**. Podvržený QR kód Strážce zastaví dřív, než se cokoli zaplatí.

<p align="center">
  <img src="docs/readme/funkce.jpg" alt="Ověří příjemce, zkontroluje jméno, odhalí falešnou zprávu, odpoví na otázky" width="100%">
</p>

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/readme/telefon-zaplatit.jpg" width="240" alt="Známý příjemce – Zaplatit?"><br><sub><b>Scéna A</b> – známý příjemce: „Zaplatit?“</sub></td>
    <td align="center" width="33%"><img src="docs/readme/telefon-zastavila.jpg" width="240" alt="Platbu jsem zastavila"><br><sub><b>Scéna B</b> – podvržený QR na automatu: zastaveno</sub></td>
    <td align="center" width="33%"><img src="docs/readme/telefon-zaplaceno.jpg" width="240" alt="Platba odeslána"><br><sub>Po „ano“ a otisku prstu: odesláno</sub></td>
  </tr>
</table>

## Proč banka

<img src="docs/readme/data.jpg" alt="Meta má brýle. Google má telefon. Ale Česká spořitelna má data." width="100%">

Čtečky textu přečtou, co je na papíře – a to píše podvodník. Iris přidává, co ví **jen banka**:
platila jste tomuto účtu už někdy, nahlásili ho jiní klienti, je částka obvyklá, není to dvojí platba.

<img src="docs/readme/umi.jpg" alt="Co Iris umí" width="100%">

## Vyzkoušejte si to (i bez brýlí)

1. Stáhněte **[iris-v42.apk](https://github.com/Jakubon2/druhe-oci/releases/download/iris-v42/iris-v42.apk)**
   do telefonu s Androidem 10+ a nainstalujte (povolit instalaci z tohoto zdroje).
2. Projděte krátkého průvodce – každý krok jde přeskočit.
3. Na úvodní obrazovce klepněte na **Podívat se** a namiřte telefon na QR kód z našich rekvizit
   (`print/rekvizity.pdf`) – kamera vyfotí sama, jakmile kód uvidí.
4. Odpovězte „ano“ a přiložte prst. U podvrženého QR kódu Iris platbu zastaví a nabídne zavolat blízké osobě.

APK pro porotu sestavuje automaticky GitHub Actions ([`.github/workflows/porota-apk.yml`](.github/workflows/porota-apk.yml))
**bez přístupových klíčů**: platí demo banka a otázky na peníze se vyhodnocují pravidly přímo v telefonu.

## Jak to funguje

<img src="docs/readme/architektura.jpg" alt="Meta brýle → chytrý telefon → sandbox API ČS a AI; data z účtu nikdy do AI" width="100%">

| Část | Technologie |
|---|---|
| Brýle (fotka, ťuknutí) | Meta Ray-Ban, Meta Wearables Device Access Toolkit 1.1 |
| QR Platba a čtení faktur | Google ML Kit – offline v telefonu |
| Strážce (kontrola příjemce) | vlastní pravidla v Kotlinu: nahlášený účet, nesedící jméno, dvojí platba, neobvyklá částka, nový příjemce |
| Podvodné SMS a dopisy | LinkGuard (podvržené domény, zkracovače, nátlak, „bezpečný účet“) + **vlastní ML model** (logistická regrese nad znakovými n-gramy, 106 kB, offline) |
| Otázky na peníze | pravidla v telefonu; jen nejasné otázky převede jazykový model na záměr – **data z účtu do AI nikdy nejdou** |
| Hlas | Android rozpoznávání řeči a český hlas, potvrzení otiskem prstu (BiometricPrompt) |
| Banka | sandbox API České spořitelny (přihlášení, bankomaty, transparentní účty, kurzy) |
| Aplikace | Kotlin, Jetpack Compose, coroutines; čisté jádro `:core` bez Androidu s více než 380 automatickými testy |

### Tři věci, které platí vždy

- **Bez otisku prstu se nic nezaplatí.** Ticho ani samotné „ano“ nestačí.
- **Iris nikdy netvrdí, komu účet patří** a nikdy neřekne „je to bezpečné“ – jen to, co banka ví.
- **Kamera jen po ťuknutí.** Fotky se neukládají, údaje o účtu zůstávají v telefonu.

---

# Pro tým

Produkt a pitch: [BRIEF.md](BRIEF.md) · pódium: [docs/DEMO.md](docs/DEMO.md) · otázky poroty:
[docs/otazky-poroty.md](docs/otazky-poroty.md) · technika: [CLAUDE.md](CLAUDE.md) · průběh: [docs/PROGRESS.md](docs/PROGRESS.md)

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
6. **Ovládání:** **1× ťuknout na brýle** (nebo velké tlačítko) → krátký tón → podívat se na QR kód,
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

- **Kamera telefonu** – focení telefonem (i záloha, když brýle nevyfotí); tlačítko **Podívat se** bez brýlí otevře rovnou kameru, ta čeká na QR kód.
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
