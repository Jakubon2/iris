# Iris, concept for Česká spořitelna – banka vidí, co vidíte vy. A řekne, když něco nesedí.

*Finální brief · hackathon Česká spořitelna · výzva „Za hranicemi bankovní aplikace“*
*Prošlo kritikou 4 mentorů (produkt banky, hlasové UX, Android/hardware, porotce a pitch).*

---

## 1. Teze

Bankovní aplikace chrání klienta jen uvnitř aplikace. Jenže peníze se rozhodují venku – u složenky,
u parkovacího automatu, s papírem v ruce. Tam banka nevidí nic. A přesně tam útočí podvodníci
(podvržené QR kódy, falešné faktury).

**Iris** je bankovní strážce s hlasovým rozhraním pro lidi, kterým obrazovka nestačí.
Banka se podívá s vámi – **dřív, než vyplníte jakýkoli formulář** – ověří příjemce podle vaší
historie a řekne vám to do ucha. Žádná obrazovka, žádný formulář, žádný IBAN.

Brýle Meta jsou první kanál. Stejná služba běží se sluchátky a kamerou telefonu.
**Strážce je služba banky, ne aplikace v brýlích.**

## 2. Proč to vyhraje (a co jsme vyhodili)

| Rozhodnutí | Důvod |
|---|---|
| **Strážce je jádro, ne doplněk** | Platbu přes QR uvidí porota letos několikrát. Zastavený podvod v okamžiku pohledu nebude mít nikdo. Řeší skutečnou bolest banky (quishing, podvody). |
| **Strážce běží u každé platby** | Nejen varuje, ale i potvrzuje: „Tomuto účtu platíte každý měsíc.“ Jméno v QR píše útočník, historie plateb je fakt. |
| **Strážce říká jen fakta, která banka zná** | Ne „tento účet nepatří městu“, ale „tomuto účtu jste nikdy neplatila, jiní klienti ho nahlásili“. Varuje, rozhodnutí nechává klientovi. |
| **Persona: slabozraká klientka** | Brýle Meta tahle komunita už reálně používá (asistenční aplikace pro nevidomé). Pro banku jde o inkluzi, ne o gadget. |
| **Kamera i mikrofon jen po ťuknutí** | Jeden fyzický spouštěč, jasné soukromí, šetří baterii. |
| **Fotka na pokyn místo streamu** | Stream má nízké rozlišení a malý QR v něm nepřečteme. Fotka šetří baterii i teplo. |
| **Data zůstávají v telefonu** | QR, pravidla Strážce i hlasové šablony běží lokálně. Žádné zůstatky ani transakce do LLM. Odpověď na otázku z banky: bankovní tajemství, GDPR, DORA. |
| ❌ „Kolik mi zbývá“ jako scéna | Generický hlasový chatbot, má ho polovina týmů. Necháme si ho na otázky poroty. |
| ❌ Falešný telefonát od „bankéře“ | Android nedovolí aplikaci poslouchat hovor. Bylo by to jen divadlo. Patří na slide „vize“. |
| ❌ Claude vision na faktury v MVP | Data mimo banku, latence 2–5 s, riziko na pódiu. Jen jako stretch po M5. |

## 3. Persona

**Paní Marie, 66 let, slabozraká (makulární degenerace).** Malé písmo nepřečte, opisování IBANu je
pro ni noční můra. Brýle jí koupila dcera Lenka, která se bojí, že maminku někdo okrade.
Marie platí složenky, parkování a faktury za opravy. Telefon má, George používá jen s lupou.

*Otázka poroty „Kdo jí to nastaví?“:* dcera při prvním spuštění, jako u každého asistenčního zařízení.
Druhá cesta: sluchátka a kamera telefonu, bez brýlí.

## 4. Zážitek

### Spouštěč
Ťuknutí na brýle → tón → „Poslouchám.“ → po dobu 8 s je aktivní kamera (fotka) i mikrofon.
Ťuknutí během řeči = stop. Záložně je tlačítko na telefonu.
*(Zachycení ťuknutí přes `MediaSession` je třeba ověřit hned ve středu. Pokud ho zabere Meta AI,
spouští se tlačítkem v telefonu nebo zapnutím sluchátka.)*

### Scéna A – známá platba (vše v pořádku)
```
[ťuk] ♪ „Poslouchám.“
Marie se dívá na složenku.                      ♪ „mám to“ (do 300 ms od nalezení QR)
„Platba tisíc dvě stě čtyřicet devět korun pro O2.
 Tomuto účtu platíte každý měsíc. Zaplatit?“
Marie: „Ano.“
„Přiložte prst k telefonu. Uvidíte tam stejnou částku.“   (telefon vibruje, celoobrazovkový prompt)
♪ úspěch  „Zaplaceno. Najdete to v Georgi.“
```

### Scéna B – podvržený QR (Strážce)
```
Nálepka s QR přes „pravý“ QR na kartonovém parkovacím automatu.
[ťuk] ♪ „Poslouchám.“                            ♪ „mám to“
♪♪ varovný tón, pomalejší řeč:
„Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný.
 Doporučuji neplatit. Chcete zavolat Lence?“
```

### Úrovně Strážce
| Úroveň | Kdy | Co řekne | Akce |
|---|---|---|---|
| ✅ Známý | platila už dříve, částka je obvyklá | „Tomuto účtu platíte každý měsíc.“ | normální tok |
| ⚠️ Nový příjemce | žádná historie | „…na účet, kterému jste ještě neplatila, končí 5399.“ | normální tok + otisk |
| ⚠️ Neobvyklá částka | více než 3× obvyklá částka | „Obvykle platíte kolem 1 200 korun, tohle je 12 000.“ | dotaz ještě jednou |
| ⛔ Nahlášený | IBAN je na seznamu nahlášených | varování výše | platba se nenabídne |

### UX principy (1 slide)
1. **Mluví, jen když ťuknete, nebo když hrozí škoda.**
2. **Kamera a mikrofon jen po ťuknutí.** Nic se neukládá, data zůstávají v telefonu.
3. **Peníze vždy slovy, pomalu, dvakrát:** v dotazu a před otiskem.
4. **Hlas vyjadřuje záměr, otisk je podpis.** Částka a příjemce jsou i na obrazovce otisku (dynamic linking podle PSD2).
5. **Vždy je cesta ven:** ťuknutí = stop, „zopakuj“, „podrobnosti“. Při druhé nejasné odpovědi přejde rozhodnutí na tlačítka v telefonu.
6. **Každá chyba má příčinu a další krok:** „QR nevidím. Podržte papír blíž, asi na délku dlaně.“

## 5. Pitch: 3 minuty

**Zásada:** porota brýle neslyší. Na projektor proto zrcadlíme telefon s **živými titulky**
(„Iris: … / Marie: …“) a zvuk hlasu jde zároveň do reproduktoru v sále.

| Čas | Co | Kdo |
|---|---|---|
| 0:00–0:20 | **Cold open:** konkrétní příběh podvodu s QR. Pouze ověřená čísla ČNB/ČBA/ČS *(doplnit ve čtvrtek, nevymýšlet)*. Věta: „Aplikace vás chrání jen uvnitř aplikace.“ | řečník |
| 0:20–1:00 | **Scéna A živě:** Marie platí složenku. „Žádný formulář, žádný IBAN.“ | člen týmu v roli Marie |
| 1:00–1:25 | **Jak to funguje (1 slide):** ťuknutí → fotka → QR → Strážce nad historií → hlas → otisk. Data zůstávají v telefonu. Co je skutečné a co simulované. | řečník |
| 1:25–2:35 | **Scéna B živě s porotcem:** porotci nasadíme brýle, ať se podívá na parkovací automat a ťukne. Nic nemusí říkat, brýle ho samy zastaví. **Emoční vrchol.** | porotce |
| 2:35–3:00 | **Závěr:** „Za hranicemi obrazovek a formulářů: banka, která se dívá s vámi.“ Jedna věta o pilotu. Žádné slidy po vrcholu. | řečník |

**Záloha:** video celého průchodu, natočené ve čtvrtek večer, spustitelné do 5 s bez omlouvání.
Dvoje předem spárované brýle, vlastní hotspot, tlačítka Ano/Ne.

**Připravené odpovědi na otázky poroty:**
- *„Kolik lidí má brýle?“* → Stejná služba běží na sluchátkách s kamerou telefonu (ukázat 10 s v režimu mock).
- *„Proč by banka stavěla na Metě?“* → Nestaví. Strážce je služba Spořitelny a brýle jsou jeden kanál.
- *„Kam tečou data?“* → Nikam. QR, pravidla i šablony běží v telefonu. Meta dostane jen fotku na pokyn, kterou zpracováváme lokálně.
- *„Co když řekne ‚ano‘ někdo jiný?“* → Hlas je jen záměr, podpis je otisk. V produkci by šel přes George Klíč.
- *„Odkud víte, že je účet podvodný?“* → Z historie klienta a ze sdíleného seznamu nahlášených účtů. To je to, co potřebujeme od banky. Navazuje to na ověřování příjemce platby, které zavádí EU *(rozsah pro CZK ověřit)*.
- *„Kolik mám na účtu?“* → Živě, pokud běží sandbox ČS (stretch).

## 6. Business case a pilot (záložní slide pro otázky)
- **Hodnota pro ČS:** méně ztrát a reklamací z podvodů, přístupnost jako regulatorní téma
  (European Accessibility Act) i značka, banka přítomná při rozhodování, ne jen při transakci.
- **Čísla:** podvody s QR a sociálním inženýrstvím (ČNB/ČBA) a počet slabozrakých v ČR (SONS).
  *Doplnit z veřejných zdrojů, jinak vynechat.*
- **Pilot:** 3 měsíce, 30–50 slabozrakých klientů ve spolupráci se SONS. Strážce jako pravidla
  nad historií v Georgi, brýle nebo sluchátka volitelně. **KPI:** zastavené rizikové platby,
  míra falešných poplachů, NPS, počet plateb bez pomoci druhé osoby.
- **Co potřebujeme od ČS:** API historie plateb, sdílený seznam nahlášených účtů, SCA přes George Klíč.

## 7. Stack

| Vrstva | Volba | Poznámka |
|---|---|---|
| Hardware | Ray-Ban Meta + Android 10+ | Dvoje brýle, druhé předem spárované a vyzkoušené |
| Aplikace | Kotlin 2.2, Compose, Coroutines | Dva moduly: `:core` (čistý Kotlin) + `:app` |
| Brýle | Meta Wearables DAT: `mwdat-core`, `mwdat-camera`, `mwdat-mockdevice` | **Fotka na pokyn**, stream jen v debug režimu |
| Spouštěč | `MediaSession` (ťuknutí) + tlačítko v telefonu | Ověřit ve středu |
| QR | ML Kit barcode-scanning, **bundled** varianta | Funguje offline |
| SPAYD + Strážce | Čistý Kotlin v `:core`, JVM testy | Deterministické a vysvětlitelné |
| Hlas | Android TTS cs-CZ (rychlost 0,85), SpeechRecognizer cs-CZ, lokální klíčová slova | Český hlas a offline model stáhnout předem |
| Audio | BT SCO navázat jednou na celou relaci, ne pro každou větu | `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` |
| Autorizace | `BiometricPrompt` `BIOMETRIC_STRONG`, celoobrazovková notifikace | Částka a příjemce v promptu |
| Platby | `FakeBank` | Nikdy skutečné peníze |
| Data banky | Fake historie (O2 měsíčně, nahlášený IBAN) | ČS sandbox Accounts API v3 jen jako stretch, token jednou přes curl |
| LLM | Žádné v MVP | Claude jen jako stretch po M5 (faktury bez QR) |
| Demo | Zrcadlení na projektor s titulky v aplikaci, TTS i do sálu | Režim `DemoMode` |
| Provoz | Aplikace v popředí, `FLAG_KEEP_SCREEN_ON`, bez foreground service | Jednodušší a spolehlivější |

## 8. Tým a plán

| | Vlastní | St 25. 11. (dnes) | Čt 26. 11. | Pá 27. 11. |
|---|---|---|---|---|
| **A** | brýle, fotka, spouštěč | DAT registrace, **jedna fotka**, test ťuknutí přes `MediaSession` | fotka → ML Kit na tisku, změřit vzdálenost; **M2 go/no-go večer** | stabilita, druhé brýle |
| **B** | `:core`: SPAYD, Strážce, fake data, rekvizity | kontrakt + fakes (**první commit**), SPAYD parser + testy | Strážce + testy, tisk QR (≥ 8 cm), kartonový automat | podpora dema |
| **C** | hlas a dialog | **SCO + SpeechRecognizer na mikrofonu brýlí** (stačí spárovat jako BT headset) | dialogy, tóny, intenty, měření latence | ladění textů s 1–3 seniory |
| **D** | app, stavový automat, biometrie, demo, pitch | kostra `:app`, registrace na ČS portálu | M5 celý tok na fakes, titulky a demo režim; **večer natočit záložní video** | 12:00 feature freeze, zkoušky pitche |

**Go/no-go (čtvrtek večer):** fotka z brýlí v aplikaci, jinak plán Nova.
**Feature freeze: pátek 12:00.** Odpoledne se pitch zkouší minimálně 5×.

## 9. Rizika a mitigace

| Riziko | Pravděpodobnost | Mitigace |
|---|---|---|
| SpeechRecognizer neposlouchá mikrofon brýlí | vysoká | ověřit dnes; tlačítka Ano/Ne, mikrofon telefonu |
| Ťuknutí zachytí Meta AI | střední | tlačítko v telefonu |
| Malý QR se nepřečte | střední | fotka místo streamu, velký tisk, ověřená vzdálenost |
| Latence 8–12 s celého toku | vysoká | tón „mám to“, SCO předem, krátké věty, „Moment, dívám se.“ |
| BT a Wi-Fi v sále | vysoká | vlastní hotspot, vše offline, video |
| Přehřátí a baterie | střední | fotka na pokyn, nabíjecí pouzdro, druhé brýle |
| Porota neslyší brýle | jistá | titulky na projektoru, TTS do sálu |
| Aktualizace Meta AI nebo firmwaru před demem | nízká | zakázat aktualizace, nic neměnit od čtvrtka |
