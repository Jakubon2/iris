# Demo na pódiu – Iris

Scénář na 3 minuty podle `BRIEF.md`, příprava techniky a co dělat, když něco selže.
**Pravidlo:** porota brýle neslyší. Telefon zrcadlíme na projektor (titulky + karta platby) a zvuk pouštíme do sálu.

## 1. Scénář pitche

| Čas | Co se děje | Kdo | Na co klepnout / co říct |
|---|---|---|---|
| 0:00–0:20 | **Úvod:** příběh podvodu s QR. Věta „Aplikace vás chrání jen uvnitř aplikace.“ | řečník | nic – na projektoru demo obrazovka „Ťukněte na brýle…“ |
| 0:20–1:00 | **Scéna A:** Marie platí složenku O2 (rekvizity, strana 1). | člen týmu v brýlích | 1× ťuknout na brýle → podívat se na QR → „Ano“ → otisk prstu → „Zaplaceno“ |
| 1:00–1:25 | **Jak to funguje (1 slide):** ťuknutí → fotka → QR → Strážce nad historií → hlas → otisk. Data zůstávají v telefonu. Co je skutečné a co simulované. | řečník | – |
| 1:25–2:35 | **Scéna B s porotcem:** porotce nasadí brýle, podívá se na parkovací automat (nálepka, strana 2) a ťukne. Nemusí nic říkat – brýle ho samy zastaví. **Vrchol.** | porotce | 1× ťuknout → varování „Pozor…“ → červený pruh PLATBA ZASTAVENA |
| 2:35–3:00 | **Závěr:** „Za hranicemi obrazovek a formulářů: banka, která se dívá s vámi.“ Jedna věta o pilotu. Po vrcholu už žádné slidy. | řečník | – |

**Nástup:** po scéně A i B řečník 2 s mlčí a nechá výsledek dopadnout. **Neukazovat:** bankomaty, kurzy, otázky na zůstatek, ranní přehled, nastavení, přihlášení do sandboxu ČS ani jméno testovacího klienta. To vše jen na otázky poroty.

**Kartičky pro porotce** (`print/karticky-porota.pdf`): 3 stejně vypadající karty (1 = O2, 2 = řemeslník, 3 = podvod), porotce si ve scéně B vybere jednu naslepo; tahák s očekávanými větami je na 2. straně.

**Na otázky poroty (jen když se zeptají):** 1× ťuknout a zeptat se „Kolik mám na účtu?“; koncept „Strážce v bankovní aplikaci“ (Nastavení → Koncept) na otázku „jak by to vypadalo v Georgi“.

**Záchranné cesty:** hlas nerozumí → kolega podrží levý horní roh (Ano) / hlasitost nahoru v demo režimu. Brýle nefotí → aplikace vyfotí telefonem. Nic do 10 s → pustit záložní video bez omluvy. Porotce odmítne brýle → scénu B dělá Marie.

## 2. Ovládání brýlí

| Gesto na brýlích | Co udělá |
|---|---|
| 1× ťuknutí | podívat se (QR, faktura, dopis, cenovka) **nebo** se zeptat – aplikace pozná sama |
| 1× ťuknutí během interakce | zastavit |

Brýle Ray-Ban Meta neposílají dvojité ani trojité ťuknutí – **na pódiu používat jen jedno ťuknutí.**

Aplikace musí být **na obrazovce** (nebo zapnutá služba na pozadí), jinak ťuknutí ovládá hudbu.

## 3. Příprava telefonu (večer předem a ráno)

- [ ] **Síť:** vlastní hotspot z druhého telefonu, ne Wi-Fi v sále. Pixel na hotspotu, brýle spárované.
- [ ] **Čeština offline:** Nastavení → Systém → Jazyky → Rozpoznávání řeči → stáhnout češtinu. Český hlas pro převod textu na řeč stažený.
- [ ] **Spotify a jiné přehrávače vypnout** (ukončit z přehledu aplikací) – jinak ťuknutí může spustit hudbu.
- [ ] **Brýle nabité** (pouzdro s sebou), **Developer Mode zapnutý** v Meta AI (po aktualizaci se může vypnout!). Žádné aktualizace Meta AI ani firmwaru od čtvrtka.
- [ ] V aplikaci: Nastavení → zdroj fotky **Skutečné brýle**, žádný červený pruh „UKÁZKOVÝ REŽIM“.
- [ ] Účet Spořitelny připojený (čip „Spořitelna připojena“), pokud chcete ukázat sandbox.
- [ ] Profil: jméno **Marie**, blízká osoba **Lenka**.
- [ ] **Těsně před nástupem: Nastavení → úplně dole malý odkaz „Pro vývojáře“ → „Připravit demo“.** Vynuluje zaplacené platby (jinak O2 může hlásit „Tuto platbu jste už zaplatila“), Přehled a nahlášené účty, nastaví vždy otisk, mikrofon telefonu a zdroj fotky brýle. Pak **jeden zkušební průchod scény A** a znovu „Připravit demo“.
- [ ] **Mikrofon: telefon** (čistý zvuk, žádné přepínání Bluetooth). Marie drží telefon v ruce – stejně je potřeba na otisk.
- [ ] **Platby hlasem bez otisku: vypnuto** (Nastavení → Platby hlasem → Vždy otisk). Věta pitche „hlas je záměr, podpis je otisk“ musí platit.
- [ ] **Platba přes Payments API ČS je vypnutá** – „Připravit demo“ ji vypíná sám (kontrola: Pro vývojáře → „Platit přes API Spořitelny“ vypnuto). V demu platí demo banka.
- [ ] Rekvizity vytištěné (`print/rekvizity.pdf`, 100 %, QR ≥ 8 cm), nálepka na kartonovém automatu.
- [ ] Telefon: jas naplno, nerušit zapnout, obrazovka nezhasíná (aplikace drží displej).

## 4. Zrcadlení na projektor (Mac + scrcpy)

```bash
brew install scrcpy
```

```bash
adb devices -l
```

```bash
scrcpy -s 56101FDCR00156 --stay-awake --turn-screen-off=false --window-title "Iris" --audio-source=output
```

- `--audio-source=output` pošle zvuk telefonu (hlas Iris) do Macu → reproduktory v sále. Když zvuk nechcete z Macu, vynechte.
- Okno scrcpy dejte na projektor přes celou obrazovku. V aplikaci zapněte **Demo režim** (Nastavení → Demo režim): tmavé pozadí, velké titulky, karta platby, pruhy ZAPLACENO / PLATBA ZASTAVENA.

## 5. Skrytý ovladač (pojistka, když selže hlas)

Funguje v demo režimu i na domovské obrazovce. Porota ho nevidí.

| Akce | Výsledek |
|---|---|
| dlouhý stisk **levého horního rohu** obrazovky | **Ano** |
| dlouhý stisk **pravého horního rohu** | **Ne** |
| dvojklik na nápis **„Iris“** | spustit (jako ťuknutí) |
| tlačítko **hlasitost nahoru** (demo režim) | **Ano** |
| tlačítko **hlasitost dolů** (demo režim) | **Ne** |

Kolega s telefonem v ruce tak může diskrétně „odpovědět“ za řečníka, když rozpoznávání řeči v hluku sálu nezabere.

## 6. Když něco selže

| Problém | Co udělat hned (do 5 s) |
|---|---|
| **Hlas nerozumí** | skrytý ovladač (hlasitost nahoru = Ano). Po dvou nejasných odpovědích aplikace sama přepne na tlačítka. |
| **Brýle nefotí / odpojené** | aplikace sama vyfotí telefonem („Brýle nejsou připojené, fotím telefonem“) – namiřte telefon na QR. |
| **Brýle hlásí aktualizaci** | nemá se stát (žádné aktualizace od čtvrtka). Jinak: přepnout na kameru telefonu v Nastavení. |
| **Síť nejde** | vše podstatné je offline (QR, Strážce, věty, demo data). Odpojte účet Spořitelny → demo banka. |
| **Aplikace spadne** | znovu otevřít (stav brýlí se obnoví sám), mezitím pustit záložní video. |
| **Nic nejde** | **záložní video** – spustit do 5 s, bez omlouvání. |

## 7. Záložní video (natočit ve čtvrtek večer)

```bash
scrcpy -s 56101FDCR00156 --record demo.mp4 --audio-source=output
```

Natočte celý průchod scény A i B, včetně zvuku. Video mějte otevřené v přehrávači na Macu, pozastavené na prvním snímku.


## 8. Zkoušky ve čtvrtek (hotovo, když…)

- [ ] **20 průchodů scén A + B** na skutečném hardwaru s puštěným hlukem (video ruchu z kavárny). Cíl: 18/20 bez zásahu; každé „nerozuměla jsem“ vyřešit skrytým ovladačem do 3 s. Zapsat úspěšnost a čísla `LATENCE ťuknutí → otázka`.
- [ ] **Ticho:** v 10 pokusech za sebou nikdy víc než 3 s ticha po ťuknutí.
- [ ] **Scéna B na 3 lidech, kteří brýle nikdy neměli:** nasadit, ťuknout, dívat se. 3/3 dostanou varování do 10 s bez rad. Vzdálenost 30–50 cm vyznačit páskou na stole, nálepka přes celou cedulku automatu.
- [ ] **Úvod s jedním ověřeným číslem** o podvodech (ČNB / ČBA / Policie ČR) s uvedeným zdrojem – jinak úvod bez čísla.
- [ ] **Záložní video** A + B do 90 s s titulky, na Macu pozastavené, spustitelné do 5 s.
