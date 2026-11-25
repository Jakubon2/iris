# Demo na pódiu – Druhé oči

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

Na otázky poroty (volitelně živě): 2× ťuknout → „Kolik mám na účtu?“, „Kde je bankomat?“, Ranní přehled.

## 2. Ovládání brýlí

| Gesto na brýlích | Co udělá |
|---|---|
| 1× ťuknutí | podívat se (QR, faktura, dopis, cenovka) **nebo** se zeptat – aplikace pozná sama |
| 2× ťuknutí | zopakovat / zeptat se banky |
| 3× ťuknutí | zrušit |

Aplikace musí být **na obrazovce** (nebo zapnutá služba na pozadí), jinak ťuknutí ovládá hudbu.

## 3. Příprava telefonu (večer předem a ráno)

- [ ] **Síť:** vlastní hotspot z druhého telefonu, ne Wi-Fi v sále. Pixel na hotspotu, brýle spárované.
- [ ] **Čeština offline:** Nastavení → Systém → Jazyky → Rozpoznávání řeči → stáhnout češtinu. Český hlas pro převod textu na řeč stažený.
- [ ] **Spotify a jiné přehrávače vypnout** (ukončit z přehledu aplikací) – jinak ťuknutí může spustit hudbu.
- [ ] **Brýle nabité** (pouzdro s sebou), **Developer Mode zapnutý** v Meta AI (po aktualizaci se může vypnout!). Žádné aktualizace Meta AI ani firmwaru od čtvrtka.
- [ ] V aplikaci: Nastavení → zdroj fotky **Skutečné brýle**, žádný červený pruh „UKÁZKOVÝ REŽIM“.
- [ ] Účet Spořitelny připojený (čip „Spořitelna připojena“), pokud chcete ukázat sandbox.
- [ ] Profil: jméno **Marie**, blízká osoba **Lenka**.
- [ ] **Přehled smazat** (Nastavení → Pro vývojáře → Smazat přehled), ať porota vidí čistou historii.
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
scrcpy -s 56101FDCR00156 --stay-awake --turn-screen-off=false --window-title "Druhé oči" --audio-source=output
```

- `--audio-source=output` pošle zvuk telefonu (hlas Druhých očí) do Macu → reproduktory v sále. Když zvuk nechcete z Macu, vynechte.
- Okno scrcpy dejte na projektor přes celou obrazovku. V aplikaci zapněte **Demo režim** (Nastavení → Demo režim): tmavé pozadí, velké titulky, karta platby, pruhy ZAPLACENO / PLATBA ZASTAVENA.

## 5. Skrytý ovladač (pojistka, když selže hlas)

Funguje v demo režimu i na domovské obrazovce. Porota ho nevidí.

| Akce | Výsledek |
|---|---|
| dlouhý stisk **levého horního rohu** obrazovky | **Ano** |
| dlouhý stisk **pravého horního rohu** | **Ne** |
| dvojklik na nápis **„Druhé oči“** | spustit (jako ťuknutí) |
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
