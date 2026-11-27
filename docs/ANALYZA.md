# Analýza: co dodělat, aby Iris vyhrála

*Nezávislý pohled, pá 27. 11. 2026 17:00 (2 h po startu, 8,5 h do konce nových funkcí). Jen čtení kódu a dokumentů
na `jayjay/iris-ui` (`dad5593`) a `github/poppy/ai-asistent` (`73ac549`). Nic se nebuildilo ani neinstalovalo,
testy jsem nespouštěl.*

## Shrnutí stavu

- **Produkt je silný a hotový víc, než je vidět.** Scény A a B, FAKE_ENERGY (jméno nesedí), vzhled Iris, projektor,
  tutoriál, hlas Jany (156 nahrávek, pokrývají všechny věty scén A, B a FAKE_ENERGY) a evaluace na syntetických
  datech jsou na `jayjay/iris-ui`. Bezpečnostní pravidla toku (nikdy platba bez otisku, `Warned`/`NAME_MISMATCH`
  nikdy k platbě, registr jmen nesmí shodit platbu) v kódu sedí.
- **Polovina slibu „nejen QR“ leží mimo hlavní větev.** LinkGuard, `FlowState.ScamText` v chytrém ťuknutí, BankFaq,
  AI asistent (Claude Haiku, 40/40 v evaluaci, medián 1,5 s) a SMS receiver jsou jen na `poppy/ai-asistent`.
  Na `jayjay/iris-ui` se `ScamText` z toku nevyvolá. `main` je dva dny stará (`2ce48d9`), nic z hackathonu v ní není.
- **Nic z dnešního odpoledne není ověřené na hardwaru** (hlas Jany, cache, tutoriál, merge). Na Pixelu je v25.
- **Pitch je pozadu za produktem.** `pitch/script.md` i oba decky (`pitch/slides.html`, `docs/design/iris/slidy/`)
  pořád říkají „Strážce“, „žádné LLM“, „není to nová aplikace“ a mají 4× `[DOPLNIT]`. `docs/zdroje.md` neexistuje.
  Návrh oprav je hotový v `pitch/navrh-jayjay.md`, ale není zapracovaný.

**Sloučení Poppy nanečisto** (`git merge-tree`): 7 konfliktů, 6 z nich je jen „Iris“ × „iris“ (Poppy změnila
název v textech na malé i) a verze v gradle. Jediný věcný konflikt je `MainViewModel.buildFlow()` (tutoriál
`practice` × `questionRouter`) a `prewarm` (2 bloky). Odhad 30–45 min včetně buildu.

---

## Před 01:30 (konec nových funkcí), seřazeno podle dopad / práce

### 1. Sloučit `poppy/ai-asistent` do `jayjay/iris-ui` a pak do `main`, do 19:00
- **Co:** merge, konflikty: v textech **„Iris“** (logo je „iris“ malým, ale ve větách vlastní jméno s velkým I; domluvit
  s Poppy a designem jednou větou). V `MainViewModel` nechat obě větve: `buildFlow(s, practice)` a `questionRouter`
  (v cvičení router klidně null). `SmsScamReceiver` má `TAG = "DruheOci"` → přepsat na `"Iris"`, jinak varování
  SMS nebude v `logcat -s Iris`. Pak `./gradlew :core:test assembleDebug`, `tools/release.sh`, scény A+B na brýlích,
  merge do `main`, ať design a Krab vidí skutečný stav.
- **Proč:** bez toho porota neuvidí falešný odkaz ani asistenta „jen na peníze“ – dvě ze čtyř hackathonových funkcí
  a obsah věty „a nejen QR kódy“. Checkpoint 19:00 navíc vyžaduje, aby každý ukázal svou část.
- **Čas:** 45 min + 20 min test na telefonu. **Kdo:** JayJay (release), Poppy u ruky na konflikty.
- **Soubory:** `MainViewModel.kt`, `PaymentFlow.kt`, `IrisService.kt`, `DatGlasses.kt`, `CLAUDE.md`,
  `app/build.gradle.kts`, `gradle/libs.versions.toml`, `sms/SmsScamReceiver.kt`.

### 2. „Připravit demo“ vypíná demo režim – opravit (5 min)
- **Co:** `prepareDemo()` nastavuje `demoMode = false` (`MainViewModel.kt:761`). Tím zmizí projektorová obrazovka
  a **přestane fungovat záchrana tlačítky hlasitosti** (`DemoControls.kt:53` je jen v demo režimu). Checklist přitom
  říká „Připravit demo → zkušební průchod → znovu Připravit demo“, takže druhé stisknutí vypne projektor těsně
  před nástupem. Buď `demoMode` neměnit, nebo ho nastavit na `true`.
- **Proč:** jediné kliknutí, které na pódiu shodí titulky i záchranu hlasu. Porota brýle neslyší.
- **Kdo:** JayJay (soubor patří Poppy, jeden řádek ohlásit). **Soubory:** `flow/MainViewModel.kt`.

### 3. Hlas na pódiu: po předehřátí vypnout online ElevenLabs (15 min)
- **Co:** věta bez nahrávky a bez cache čeká na ElevenLabs až **1,5 s** (`RecordedVoice.ONLINE_TIMEOUT_MS`), teprve
  pak mluví místní TTS, **celá odpověď jiným hlasem**. Na hotspotu v sále se to stane u každé nové věty (odpovědi
  na otázky, věty Poppy po sloučení). Návrh: „Připravit demo“ po dokončení `prefetch` vypne online
  (`cloudVoice = false`), na pódiu pak hraje jen nahrávka/cache, nebo okamžitě místní hlas.
  Pozor na data ve větách: cache s „dnes/tento týden“ z pátku v sobotu neplatí, **předehřát v sobotu ráno**.
- **Proč:** 1,5 s ticha navíc a přeskočení na robotický hlas uprostřed dema působí jako chyba.
- **Kdo:** Poppy (hlas) nebo JayJay. **Soubory:** `MainViewModel.kt` (`prepareDemo`, `prewarmVoice`), `RecordedVoice.kt`.

### 4. Nahrát nové věty Poppy hlasem Jany (20 min)
- **Co:** po sloučení přidat do `tools/voice/phrases.txt` věty `Phrases.scamText` (všechny důvody), `incomingSms`,
  `textNothingSuspicious`, `offTopic` a odpovědi `BankFaq`, spustit `python3 tools/voice/gen_elevenlabs.py`, rebuild.
- **Proč:** scéna „falešná SMS + svíčková“ je v pitchi, bez nahrávek promluví jiný hlas než v scéně A.
- **Kdo:** Poppy. **Soubory:** `tools/voice/`, `app/src/main/assets/voice/`.

### 5. Wow moment za 10 minut: Lence opravdu zazvoní telefon v sále
- **Co:** po varování ve scéně B Iris nabídne „Chcete zavolat Lence?“. Nastavit telefon blízké osoby na telefon
  člena týmu v první řadě (Krab nebo design). Porotce řekne „ano“ (nebo stiskne tlačítko) a v sále **zazvoní
  telefon s nápisem Marie**. Řečník: „Marie nezůstala sama.“ Ověřit, co `callTrustedContact()` dělá (vytočí, nebo jen
  otevře vytáčení) a jak se po hovoru vrátí zvuk do brýlí; hovor hned zavěsit.
- **Proč:** emoční vrchol pitche dostane fyzickou pointu, kterou si porota zapamatuje. Ukazuje „cestu ven“ z UX
  principů a roli dcery z persony. Práce skoro žádná.
- **Riziko:** po hovoru zůstane zvuk v telefonním profilu → nacvičit, hovor až jako poslední akce scény.
- **Kdo:** Krab (scénář), JayJay (nastavení profilu). **Soubory:** jen nastavení profilu, případně `DEMO.md`.

### 6. Rozhodnout, kterou scénu dělá porotce (15 min diskuse, před 19:00)
- **Co:** BRIEF chce u porotce scénu B (nahlášený parkovací QR), GAMEPLAN pro Kraba „porotce sám (nenahlášený účet,
  jméno nesedí)“ = FAKE_ENERGY, kartičky pro porotce mají 3 karty bez FAKE_ENERGY. Doporučuji: **porotce dělá B**
  (nejrobustnější, nevyžaduje řeč), FAKE_ENERGY dělá Marie jako druhou, rychlou ukázku po scéně A (15 s), nebo
  jen na otázky. Pak srovnat `DEMO.md`, `script.md`, kartičky.
- **Proč:** tři dokumenty si teď odporují; na pódiu nesmí nikdo improvizovat.
- **Kdo:** Krab rozhodne s JayJayem.

### 7. Ověřit SMS receiver na Pixelu, go/no-go ve 23:00
- **Co:** Android 13+ u aplikace z `adb install` blokuje `RECEIVE_SMS` jako „omezené nastavení“. Musí se ručně
  povolit (Informace o aplikaci → ⋮ → Povolit omezená nastavení), pak udělit oprávnění. Potřebuje SIM v Pixelu.
  Když projde: na otázky poroty „pošlete mi SMS“ → varování do brýlí do pár sekund. Když ne: zůstává **vytištěná
  falešná SMS** (`docs/design/iris/tiskoviny/podvodna-sms.html`) a OCR přes ťuknutí, to stačí.
- **Kdo:** Poppy. **Soubory:** `sms/SmsScamReceiver.kt`, `AndroidManifest.xml`.

### 8. OSVČ falešně zastavené: varovat místo zastavit (45 min, jen když zbude čas)
- **Co:** evaluace sama ukazuje jediný falešný poplach typu „zastaveno“: řemeslník s obchodním názvem v QR
  (10/195 = 5 %). Když registr vrátí jméno fyzické osoby a QR obsahuje obchodní název, dát `NEW_RECIPIENT` +
  věta „jméno neodpovídá přesně, ověřte si to“ místo zastavení. Přepočítat `docs/eval.md`.
- **Proč:** porotce z banky se zeptá na falešné poplachy. „Opravili jsme to dnes v noci a falešná zastavení
  klesla na 0“ je lepší odpověď než „5 % řemeslníků zastavíme“. Scénář HANDYMAN v demu se nesmí rozbít.
- **Kdo:** JayJay. **Soubory:** `core/Guardian.kt`, `core/PayeeNameMatcher.kt`, testy, `docs/eval.md`.

### 9. Evaluace textů za celý řetězec LinkGuard + ML (30 min)
- **Co:** po sloučení doplnit do `docs/eval.md` oddíl 3: „zachytil X z Y podvodných zpráv, falešný poplach u Z z W
  běžných“ za LinkGuard + `ScamTextModel` dohromady. Zdůraznit „syntetická data“.
- **Proč:** jedna věta s čísly v pitchi (slide 5) dělá z „AI“ ověřitelné tvrzení. Porota oceňuje poctivost.
- **Kdo:** JayJay. **Soubory:** `core/src/test/...Eval*`, `docs/eval.md`.

### Co nedělat
- Žádné další funkce do toku (ranní přehled, bankomaty, kurzy) – BRIEF a DEMO je na pódium nepouští.
- Dvojité ťuknutí na pódiu nepoužívat. `DEMO.md` a CLAUDE.md říkají, že brýle ho neposílají, HANDOFF říká, že
  chodí přes DAT Inputs. Chytré jedno ťuknutí otázku pozná samo, takže dvojí ťuknutí není potřeba. Dokumenty
  sjednotit na „jen jedno ťuknutí“.
- Neslučovat nic, co se na telefonu nevyzkoušelo, po 23:00 (checkpoint vyžaduje APK z `main`).

---

## Jen opravy / pitch (paralelně, hlavně Krab a design)

### P1. Zapracovat `pitch/navrh-jayjay.md` do `script.md` a decku (Krab + design, 1–1,5 h, do 23:00)
Nejvyšší dopad na porotu ze všeho. Konkrétně:
- Všude **Iris místo Strážce** (script 6×, `pitch/slides.html` 8×, `docs/design/iris/slidy/slides.html` 12×,
  `print/rekvizity.html` 5×, kartičky 1×, `DEMO.md` 3×).
- Odstranit rozpory: slide „žádné LLM“ (deck `slidy/slides.html:334`) a „V produkci to není nová aplikace“
  (`:469`), odpověď č. 7 ve scriptu. Iris je samostatná aplikace Spořitelny (GAMEPLAN).
- Věta „a nejen QR kódy“ a předvídání (body 3 a 4 návrhu), čísla z evaluace (bod 5), latence z hardwaru (bod 6).
- Rozhodnout, který deck se promítá: deck ve vzhledu Iris (`docs/design/iris/slidy/`) a `pitch/slides.pdf`
  nahradit až po přepisu textu. Projektor, aplikace i slidy pak vypadají jako jeden produkt.

### P2. „Data zůstávají v telefonu“ říkat přesně (Krab, 15 min)
Po hackathonu odchází ven dvojí, a porota se na to zeptá:
- **Claude (Haiku):** jen text otázky, a to jen když ji nepochopí pravidla v telefonu (pravidla zvládnou 28/40).
  Žádný zůstatek, transakce ani IBAN – router k `AccountData` nemá přístup. Ověřeno v kódu.
- **ElevenLabs:** v demu hraje z nahrávek v aplikaci; online syntéza jen s demo účtem nebo sandboxem ČS
  (`CloudVoicePolicy`), s ostrým účtem nikdy. Věty ale obsahují částky (i zůstatky), proto u produkce říct:
  „v produkci hlas jen v telefonu nebo u banky“.
- Navrhovaná odpověď: *„QR, Strážce, čísla i otisk běží v telefonu. Do jazykového modelu jde jen text otázky,
  kterou pravidla nepochopí – nikdy data účtu. Hlas v demu je nahraný předem.“*
- Fotku zpracovává telefon, ale fotka z brýlí jde přes aplikaci Meta AI. Na „kam teče fotka“ odpovídat
  „zpracováváme ji lokálně v telefonu“, ne „Meta nic nedostane“.

### P3. Čísla a zdroje (Krab, 30–60 min)
- `docs/zdroje.md` neexistuje, ale slide 1 a 10 čekají na ověřené číslo. Bez ověřeného zdroje větu vynechat
  (úvod Marie u automatu funguje i bez čísla).
- **Bankovní realismus, který porota ze Spořitelny ocení:** EU nařízení o okamžitých platbách zavádí ověření
  příjemce (Verification of Payee). Iris ho přináší i do plateb přes QR a pro lidi, kteří obrazovku nepřečtou.
  *Přesné termíny pro platby v korunách ověřit u mentorů ČS, nevymýšlet.*
- Latence a úspěšnost ze Statistiky zkoušek po posledním průchodu (sobota ráno), ne čísla z úterý.

### P4. Záložní video natočit znovu (tým, 20 min, so ráno)
Video musí ukazovat vzhled Iris a hlas Jany. Případné staré video (Druhé oči, robotický hlas) by v nouzi
působilo jako jiný produkt. Natočit po finálním APK (`scrcpy --record`, viz `DEMO.md` §7).

### P5. Opravy v dokumentech pro pódium (Krab, 15 min)
- Pořadí v checklistu: **„Připravit demo“ → zkušební průchod → „Připravit demo“ → zapnout Demo režim → scrcpy**
  (dokud není opravený bod 2).
- Parkování: rozhodnout 80 Kč × 7 200 Kč (HANDOFF, otevřené). Doporučuji 80 Kč, je to uvěřitelné a varování
  u malé částky ukazuje, že Iris nekouká jen na výši.
- Ověřit, že „Energie Plus s.r.o.“ není skutečná firma (spec §13).

### P6. Připravené odpovědi na nové otázky poroty (Krab, 20 min)
| Otázka | Odpověď |
|---|---|
| Co když to zastaví mého řemeslníka? | Iris neblokuje, říká fakta. Nesedící jméno teď zastaví, v syntetické sadě 5 % běžných plateb, všechno řemeslníci. Pilot to změří na skutečných datech (a bod 8, pokud se stihne). |
| Proč LLM, když říkáte „data v telefonu“? | LLM jen převede větu na záměr, čísla počítá telefon. 28 ze 40 otázek pravidla zvládnou bez sítě. |
| Bílý kůň? | Ověření jména ho nechytí, chrání seznam nahlášených účtů a historie. Říct otevřeně. |
| Jak se o tom Marie dozví? | Dcera nastaví při prvním spuštění, pak tutoriál „Co Iris umí“ mluví a nechá si to vyzkoušet. |
| Kolik to stojí banku? | Telefon dělá vše; od banky API historie, seznam nahlášených účtů, registr jmen, SCA přes George Klíč. |

---

## Rizika na pódiu, která zůstávají (pro JayJaye jako technika)

| Riziko | Kde | Co s tím |
|---|---|---|
| Demo režim vypnutý „Připravit demo“ | `MainViewModel.kt:761` | bod 2 |
| 1,5 s ticha + jiný hlas u věty bez cache | `RecordedVoice.clipsFor` | bod 3, předehřát v so ráno |
| Scéna A hlásí „už jste zaplatila“ po zkoušce | `history` | „Připravit demo“ až po poslední zkoušce (už v checklistu) |
| Tutoriál otevřený při nástupu → ťuknutí jde do cvičení (vzorový obrázek) | `startPractice` | před nástupem zavřít tutoriál; „Připravit demo“ cvičení ukončí (`endPractice`), takže stačí ho stisknout |
| Po sloučení Poppy čeká chytré ťuknutí s otázkou i na OCR fotky (kvůli SMS) | `PaymentFlow.smartInternal` (Poppy) | změřit „ťuknutí → odpověď“ ve Statistice; když přibude víc než ~1 s, kontrolovat LinkGuard jen když pravidla otázku nepoznají |
| LLM na hotspotu přes 2,5 s → „nerozuměla jsem“ | `routerTimeoutMs` | na pódiu otázky jen ty, které zvládnou pravidla („Kolik mám na účtu?“); „svíčková“ je OffTopic → ověřit, že ji pozná už pravidlo, ne jen LLM |
| Klíče Anthropic, ElevenLabs a ČS jsou v APK (`BuildConfig`) | `app/build.gradle.kts` | APK nikomu nedávat, `releases/` je v `.gitignore` (správně). Po hackathonu klíče zneplatnit |
| Hovor Lence přepne zvuk do telefonního profilu | `callTrustedContact` | hovor jen jako poslední akce scény (bod 5) |
| Nic z dneška není na hardwaru | celé APK | release v26 do 19:00, pak každý checkpoint 20 průchodů A+B |

---

## Pořadí na dnešní večer (návrh)

| Do | Co | Kdo |
|---|---|---|
| 18:00 | bod 2 (demo režim), merge Poppy (bod 1), build | JayJay + Poppy |
| 19:00 | APK v26 na Pixel, A + B + FAKE_ENERGY + tutoriál + hlas Jany na brýlích, merge do `main` | JayJay |
| 19:00 | rozhodnutí o scéně porotce (bod 6), Lenčin telefon (bod 5) | Krab, JayJay |
| 21:00 | nahrávky Poppy (bod 4), online hlas vypínat po předehřátí (bod 3) | Poppy |
| 23:00 | script + deck v2 (P1, P2), SMS go/no-go (bod 7), APK z `main` | Krab, design, Poppy |
| 01:00 | eval textů (bod 9), případně OSVČ (bod 8) | JayJay |
| 01:30 | konec nových funkcí, jeden celý průchod pitche s časomírou | všichni |
| so 08:00 | „Připravit demo“ (předehřátí hlasu), nové video (P4), čísla do slidů (P3) | JayJay, tým |
