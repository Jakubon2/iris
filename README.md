# Druhé oči

Hlasový bankovní strážce přes brýle Meta. Uživatel ťukne na brýle a podívá se na QR Platbu.
Aplikace ověří příjemce podle historie plateb a česky to řekne do ucha. Platba se potvrdí hlasem
a otiskem prstu. Podvržený QR kód Strážce zastaví.

Prototyp na hackathon České spořitelny. **Nikdy neplatí skutečné peníze, banka je falešná.**
Produkt, persona a pitch: [`BRIEF.md`](BRIEF.md). Pravidla pro vývoj a kontrakt: [`CLAUDE.md`](CLAUDE.md).

## Požadavky

- Android Studio (aktuální) nebo JDK 17+ a Android SDK 36
- Telefon s Androidem 10+ a otiskem prstu, zapnuté **ladění USB**
- Aplikace **Meta AI** a brýle Ray-Ban Meta (bez brýlí jde použít režim Vzorový obrázek nebo Simulované brýle)

## Spuštění

```bash
git clone <repo> && cd druhe-oci
```

Android Studio: Open → složka projektu → připojit telefon kabelem → Run.

Nebo z příkazové řádky:

```bash
./gradlew installDebug
```

Při prvním spuštění povol Bluetooth, mikrofon a kameru.

## Příprava brýlí (jednou)

1. V Meta AI se přihlas a spáruj brýle.
2. Firmware: Zařízení → brýle → ⚙ → Obecné → O zařízení → Verze. Porovnej se stránkou *Version Dependencies* v dokumentaci DAT.
3. Developer Mode: Meta AI → Nastavení → Informace o aplikaci → 5× klepni na číslo verze → zapni přepínač. Potřebuje internet.
4. Spáruj brýle s telefonem i jako Bluetooth sluchátka (kvůli mikrofonu a zvuku).

## První spojení s brýlemi

1. V aplikaci přepni režim na **Skutečné brýle**.
2. **Zaregistrovat v Meta AI** – otevře se Meta AI, aplikaci povol. Vrátí tě zpět do Druhých očí.
3. **Připojit brýle** – Meta AI se zeptá na povolení kamery, povol.
4. Stav brýlí ukáže „připraveno“.
5. Ťukni na brýle (nebo velké tlačítko **Spustit** v telefonu) a podívej se na vytištěný QR kód.

Ťuknutí na brýle jako spouštěč je experiment. Pokud nefunguje, použij tlačítko v telefonu.

## Režimy bez brýlí

| Režim | Co dělá |
|---|---|
| **Vzorový obrázek** | Fotka je PNG zvoleného scénáře z aplikace. ML Kit čte skutečný QR kód. |
| **Simulované brýle** | Celá cesta přes Meta DAT (MockDeviceKit), fotka z „brýlí“ je PNG scénáře. |

Scénáře: složenka O2 (známý příjemce), parkovací automat (podvržený QR), řemeslník (nový příjemce),
elektřina (neobvyklá částka). V nastavení jde vypnout hlas (odpovídá se tlačítky) a otisk prstu.

## Demo režim

Scénář pitche, příprava telefonu, zrcadlení přes scrcpy a skrytý ovladač: **[docs/DEMO.md](docs/DEMO.md)**.


Velké titulky („Druhé oči: …“ / „Marie: …“) pro zrcadlení telefonu na projektor. Porota brýle neslyší,
proto titulky a zvuk i do sálu.

## Testy a nástroje

```bash
./gradlew :core:test        # SPAYD, Strážce, české věty, záměry, celý tok platby
./gradlew assembleDebug     # build aplikace
python3 tools/make_qr.py    # QR PNG scénářů do app/src/main/assets/samples (pip install qrcode pillow)
```

Rekvizity k tisku: `print/rekvizity.pdf` (QR kódy ≥ 8 cm, složenka, nálepka na parkovací automat).

## Řešení problémů

- **Mlčí to / chybí český hlas:** Nastavení → Převod textu na řeč → nainstaluj český hlas (Google).
- **Rozpoznávání řeči nefunguje bez internetu:** v Google aplikaci stáhni offline model češtiny.
- **Poslouchá telefon místo brýlí:** brýle musí být spárované jako Bluetooth sluchátka. Stav mikrofonu ukazuje aplikace. Záloha: tlačítka Ano/Ne.
- **Registrace v Meta AI selže:** Developer Mode potřebuje internet a musí být zapnutý.
- **Brýle se odpojují nebo stream končí:** přehřátí nebo slabá baterie (THERMAL_HOT, BATTERY_LOW). Nech je vychladnout, nabij.
- Logy: `adb logcat -s DruheOci`
