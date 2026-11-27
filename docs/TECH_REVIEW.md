# Technická revize Iris – pohled porotce

*Pá 27. 11. 2026 v noci, větev `jayjay/iris-ui` @ `bf616ec` (na Pixelu běží v31). Kód jsem jen četl, nic jsem neinstaloval.
Ověřil jsem build a testy (`./gradlew :core:test assembleDebug`: zelené, **178 testů jádra, 0 chyb**) a několik
tvrzení jsem si vyzkoušel přímo na zkompilovaném `:core` (krátký Java test nad `LinkGuard`, `ScamTextModel`,
`BankQuestionParser` a `PayeeNameMatcher`, výsledky jsou níže). Navazuje na `docs/ANALYZA.md`: z ní je hotové
sloučení Poppy, oprava demo režimu v „Připravit demo“ i vypnutí online hlasu na pódiu. Body, které tam už jsou,
tady neopakuju.*

## Stav oprav (pá 27. 11. večer, neověřeno na telefonu)

Opraveno v pracovní kopii `jayjay/iris-ui`: **C1, C2, C3, C4, C5, C6, C7, C10** a testy napojení LLM do toku.
`./gradlew :core:test assembleDebug` zelené, **196 testů jádra** (nové `TechReviewFixesTest`, `EvalTextsTest`).
Evaluace přepočtená v `docs/eval.md` (§1 + nová kategorie, §3 texty za celý řetězec).

| # | Co se změnilo | Soubory |
|---|---|---|
| C1 | ScamText: vibrace i zápis do Aktivity v jedné větvi | `MainViewModel.kt` |
| C2 | Platba přečtená z textu nejdřív přes LinkGuard; podezřelý dopis → `ScamText`, nikdy „Zaplatit?“ | `PaymentFlow.kt` |
| C3 | Offline `OffTopic` (svíčková, počasí, básnička, hokej, léky…), až za všemi bankovními pravidly | `BankQuestions.kt` |
| C4 | `.example` mezi koncovkami domén: rekvizita SMS varuje už podle pravidel (`UNKNOWN_LINK + URGENCY`) | `LinkGuard.kt` |
| C5 | „pin“/„cvv“ jen jako celé slovo; „posta“, „erste“, „george“ v doméně jen jako samostatné slovo | `LinkGuard.kt` |
| C6 | Nesedící jméno zastaví jen účet bez historie; známému účtu varování „Pozor. Jméno … nesedí … Opravdu zaplatit?“, varovný tón, jantarová obrazovka | `Guardian.kt`, `Phrases.kt`, `PaymentFlow.kt`, `DecisionScreen.kt` |
| C7 | `CLOSE_MATCH`, když QR jméno je zkratkou registru, nebo přidává nejvýš 1 slovo k víceslovnému jménu; „O2 Czech Republic Petr Novák“ × „Petr Novák“ = `NO_MATCH` | `PayeeNameMatcher.kt` |
| C10 | „Hlas jen offline“ po „Připravit demo“ se ukládá a platí do konce dne i po restartu | `MainViewModel.kt` |

**Na telefonu ověřit:** scény A, B, FAKE_ENERGY (pořád zastaví), vytištěná SMS (varuje), „Jak se dělá svíčková?“
v letovém režimu (zdvořile odmítne), běžná faktura z textu (nabídne platbu).
**Neopraveno záměrně:** C8 (jen odpověď na otázku), C9 (latence – měřit na HW), C11–C13 (malé riziko), C14
(rozhodnutí týmu), C15 (klíče po hackathonu zneplatnit).
**Kontrakt:** priorita v GAMEPLAN „NAME_MISMATCH > …“ teď platí jen pro příjemce bez historie – ohlásit týmu
(soubory Poppy: `PaymentFlow.kt`, `BankQuestions.kt`, `LinkGuard.kt`, `MainViewModel.kt`; designu: `DecisionScreen.kt`).

## Známky

| | Známka | Proč |
|---|---:|---|
| **Technická stránka** | **8 / 10** | Čisté jádro v Kotlinu podle kontraktu a bezpečnostní pravidla vynucená v kódu i v testech. Rozumné timeouty a záložní cesty u každé externí služby, žádná data účtu do LLM. Body dolů: `MainViewModel` má 1 133 řádků a dělá všechno, vrstva `:app` skoro nemá testy (napojení LLM do toku nemá test vůbec) a v překladu stavů toku na Aktivitu je skutečná chyba (viz C1). Klíče jsou v APK. |
| **Funkčnost** | **7 / 10** | Scény A a B, FAKE_ENERGY, chytré ťuknutí a falešná SMS jdou end-to-end a A i B jsou ověřené na hardwaru. Pitch ale počítá se třemi věcmi, které jsou křehké: „svíčková“ funguje **jen přes síť a Claude** (pravidla ji nepoznají), vytištěná podvodná SMS se pozná **jen díky ML** (doménu `.example` LinkGuard nevidí) a podvodný dopis s číslem účtu a částkou **nabídne platbu**, LinkGuard se u něj vůbec nespustí. K tomu falešné poplachy LinkGuardu na běžných slovech a otázky bance s latencí 3–7 s. |

Na 11/10 chybí hlavně tři opravy v toku (C2, C3, C4), každá do 20 minut. Architektura je hotová.

---

## Silné stránky (co porotě vyzdvihnout)

1. **Bezpečnost je v kódu, ne ve slajdu.** `PaymentFlow.proceedWithPayment` (`core/.../PaymentFlow.kt:505–582`): bez
   `Authorizer.authorize() == true` se neplatí, `REPORTED` i `NAME_MISMATCH` končí ve `warnAndOfferCall` a platba se
   vůbec nenabídne. Totéž platí pro `ScamText`. Pokrývají to testy (`PaymentFlowTest`: „scena B – … nikdy platbu“,
   „bez otisku se neplati“, `NameCheckTest`, `LinkGuardTest:195,219`).
2. **`:core` je čistý Kotlin bez Androidu a sítě** a celý tok se testuje nad fakes včetně latence a souběhu (fotka
   z brýlí × záloha z telefonu, poslech souběžně s focením). Peníze se počítají v `Long` v haléřích.
3. **LLM jen převádí větu na záměr, čísla počítá telefon.** Pravidla jdou první a LLM se volá jen při `Unknown`
   s timeoutem 2,5 s. Router nemá přístup k `AccountData` (`ClaudeQuestionRouter.kt:40–54`), do logu jde jen typ chyby.
   Spojení se předehřívá a pak se udržuje přes bezplatné `countTokens`. To je zralé řešení, ne „chatbot s API klíčem“.
4. **Každá externí služba má záložní cestu:** brýle → kamera telefonu po 6,5 s, ElevenLabs → nahrávka nebo cache →
   místní TTS, ČS sandbox → demo data, zůstatek max. 0,7 s, registr jmen max. 0,7 s (chyba = `UNAVAILABLE`, platbu
   neshodí), LLM → pravidla. Výjimky z ČS API nenesou tělo odpovědi (`CsasException`), z IBAN se loguje jen konec.
5. **Hlas do ElevenLabs jen s demo účtem** (`CloudVoicePolicy`, `MainViewModel.kt:245`). S ostrým účtem se nikdy
   nevolá.
6. **Poctivá evaluace:** `docs/eval.md` je jasně označená jako syntetická, falešné poplachy jsou přiznané (OSVČ 5 %)
   a slabiny taky (bílý kůň). ML model se trénuje v Pythonu a inference běží v čistém Kotlinu s testem shody proti
   Pythonu (`ScamTextModelTest`, `tools/ml/parity.tsv`). Porota z banky tohle ocení víc než „AI 99 %“.
7. **Měří se na hardwaru:** `LATENCE …` v logu, Statistika zkoušek (medián a 90. percentil, úspěšnost) a zjištění
   o brýlích (ťuknutí = pauza DAT session, SCO pozastaví kameru, falešné pauzy po přepnutí zvuku se ignorují 2,5 s).

---

## Nalezené chyby (seřazené podle závažnosti)

| # | Kde | Co | Dopad |
|---|---|---|---|
| **C1** | `app/.../flow/MainViewModel.kt:1032` a `:1051` | V `when (st)` v `onFlowState` je `is FlowState.ScamText` **dvakrát**. První větev jen zavibruje, druhá (zápis `SCAM_TEXT` do Aktivity) **se nikdy nespustí**. | Podvodné SMS a dopisy se v Aktivitě nikdy neobjeví, přestože je GAMEPLAN v Aktivitě chce („podvodné SMS“). Oprava za 2 minuty: vibrace a zápis spojit do jedné větve. |
| **C2** | `core/.../PaymentFlow.kt:440–446` (+ `MlKitPaymentQrReader.kt:59–66`) | Když OCR najde účet a částku (`InvoiceTextParser`), chytré ťuknutí jde rovnou do platby a **LinkGuard se nespustí**. Podvodný dopis typu „Převeďte úspory na bezpečný účet 123456789/0800, Částka: 50 000 Kč“ tak skončí jako `NEW_RECIPIENT` s otázkou „Zaplatit?“. | Bezpečnostní díra v příběhu „nejen QR“. Porotce se může zeptat: „A co dopis s číslem účtu?“ |
| **C3** | `core/.../BankQuestions.kt` (parser), `PaymentFlow.kt:326` | Ověřeno: `BankQuestionParser.parse("Jak se dělá svíčková?")`, „počasí“ i „básnička“ dávají `Unknown`. `OffTopic` vrací **jen LLM**. Když na hotspotu Claude nestihne 2,5 s, chytré ťuknutí řekne „Nic jsem nenašla…“. | „Svíčková“ je ve scénáři pitche (GAMEPLAN, checkpoint 23:00). Bez sítě nebo při pomalé síti selže. |
| **C4** | `core/.../LinkGuard.kt:40–42` × `docs/design/iris/tiskoviny/podvodna-sms.html:64` | Vytištěná SMS má odkaz `zasilka-doplatek.example`, ale `.example` není v `TLDS`. Ověřeno: verdikt `suspicious=true, reasons=[URGENCY, ML_SCORE], domain=null`, takže **varuje jen ML (0,98)**. Stejný text s `.cz` dá i `UNKNOWN_LINK` a doménu. | Na pódiu to teď projde, ale stojí jen na ML naučeném na podobných textech. Po chybě OCR nebo jiném znění zbude jen URGENCY a varování nepřijde. Projektor neukáže doménu. |
| **C5** | `core/.../LinkGuard.kt:29,151` a `:59,96` | Falešné poplachy (ověřeno): značka „posta“ se hledá jako podřetězec, takže `kompostarna.cz` i `postavme-dum.cz` jsou `LOOKALIKE_DOMAIN` a varování přijde **samo o sobě**. Slovo „pin“ nemá hranici zprava, takže „Pinzeta … www.opravy-novak.cz“ = `ASKS_LOGIN` + `UNKNOWN_LINK` → podvod. | Řemeslníkova faktura nebo leták s odkazem → „podvodná zpráva“. Na otázku „falešné poplachy?“ to oslabí odpověď. |
| **C6** | `core/.../Guardian.kt:39–43` | `NAME_MISMATCH` má přednost před historií. Příjemce, kterému klient platí 2 roky každý měsíc, se **zastaví**, jakmile jméno v QR nesedí s registrem (ověřeno: „Vodárna Praha“ × „Pražské vodovody a kanalizace a.s.“ = `NO_MATCH`). Totéž se týká OSVČ (eval 10/195). | Zastavená platba známému odběrateli je pro banku nejdražší falešný poplach a podkopává tezi „historie je fakt“. |
| **C7** | `core/.../PayeeNameMatcher.kt:48–49` | `CLOSE_MATCH` platí oběma směry. QR jméno „O2 Czech Republic Petr Novák“ na účtu „Petr Novák“ = `CLOSE_MATCH` (ověřeno), takže se nezastaví. Útočník tak obejde `NAME_MISMATCH` tím, že do QR napíše firmu i jméno majitele. | Stejná třída útoku jako bílý kůň (eval to přiznává), ale tady stačí jedna úprava QR. |
| **C8** | `core/.../Guardian.kt:63` | Bez jména v QR se jméno neověřuje vůbec (`nameCheck = null`). Útočník jméno prostě vynechá a z falešné firmy je jen „nový příjemce“. | Hlavně Q&A: „Co když podvodník jméno nenapíše?“ Odpověď: „Upozorníme na nového příjemce. V produkci banka řekne jméno majitele (VoP).“ |
| **C9** | `core/.../PaymentFlow.kt:453–465` | Otázka bance čeká na `photoJob.await()`, čtení QR včetně výřezů (≤ 600 ms), OCR a `textJob`. Odpověď proto přijde až po fotce, i když je otázka jasná. Na HW 3,3–7,2 s, se zálohou z telefonu i víc. | Nejpomalejší část dema. Porota pozná váhání. |
| C10 | `app/.../flow/MainViewModel.kt:184` | `stageVoiceOffline` (po „Připravit demo“ se na ElevenLabs nečeká) je jen v paměti. Po pádu nebo restartu procesu se online hlas vrátí a každá věta bez nahrávky čeká až 1,5 s. | Nízká pravděpodobnost, ale zrovna po pádu na pódiu. |
| C11 | `core/.../PaymentFlow.kt:653` | Po dvou nejasných odpovědích `Heard(buttonAnswers.receive())` čeká na tlačítko **bez timeoutu**, stav `Asking` visí, dokud někdo neťukne nebo nestiskne. | Na pódiu je záchrana (hlasitost, rohy). Mimo pódium interakce nikdy neskončí sama. |
| C12 | `app/.../voice/RecordedVoice.kt:202–205` | Chyba `MediaPlayer` během přehrávání vrátí „přehráno“, věta se tiše přeskočí a místní TTS ji neřekne. | Ticho místo věty, vzácné. |
| C13 | `app/.../flow/MainViewModel.kt:1009–1016`, `:1112` | Aktivita a statistika čtou `lastRisk`/`lastRequest` ze `StateFlow` (ten slučuje rychlé změny). Když se `Assessed → Warned` změní bez skutečného uspání (`tone()` nic nepřehraje), `Assessed` se přeskočí a `NAME_MISMATCH` se zapíše jako „Nahlášený účet“. | Kosmetické, jen Aktivita. Čistší je dát úroveň rizika přímo do `Warned`. |
| C14 | `app/.../bank/AppActions.kt:47` | „Zavolat Lence“ jen otevře vytáčení (`ACTION_DIAL`), nic se samo nevytočí. | Wow moment z ANALYZA bod 5 („v sále zazvoní telefon“) **bez úpravy nefunguje**. Buď `ACTION_CALL` + `CALL_PHONE`, nebo slib vypustit. |
| C15 | `app/build.gradle.kts:34–44` | `CSAS_CLIENT_SECRET`, `ANTHROPIC_API_KEY` a `ELEVENLABS_API_KEY` jsou v `BuildConfig`, takže v APK. | Známé a pro hackathon v pořádku. APK nikomu nedávat a po akci klíče zneplatnit. Porotě říct: „V produkci přes backend banky.“ |

**Testy – co chybí:** `PaymentFlow` s `questionRouter` (timeout, výjimka, `OffTopic`, `Faq`) nemá žádný test. Podvodný
text s účtem a částkou (C2) taky ne. `MainViewModel` (stavy → Aktivita, `prepareDemo`, ťuknutí během interakce)
netestuje nic. Vrstva `:app` má jen snímky obrazovek a 3 malé jednotkové testy.

---

## Co udělat pro 11/10

Seřazeno podle poměru dopad / práce. Odhady jsou včetně testu v `:core` a `./gradlew :core:test assembleDebug`.

### Do 01:30 (konec nových funkcí)

1. **C1 – Aktivita nevidí podvodné zprávy** · 2 min · `MainViewModel.kt:1032,1051` (vlastní Poppy, stačí ohlásit).
   Vibrace a zápis spojit do jedné větve. Bez toho po scéně se SMS chybí v Aktivitě „Iris zastavila podvodnou zprávu“.
2. **C3 – „Svíčková“ bez sítě** · 15–20 min · `core/BankQuestions.kt` (Poppy) + test. Do parseru přidat offline
   `OffTopic`: otázka bez peněžního slova (účet, platba, karta, Kč, utratila, zůstatek, banka, …) s jasným slovem
   mimo téma (vařit, recept, počasí, básnička, vtip, fotbal, …) → `OffTopic`. LLM zůstane na zbytek. Pitch pak
   nestojí na hotspotu.
3. **C2 – LinkGuard i u faktury z textu** · 15 min · `core/PaymentFlow.kt` (Poppy) + test. V `smartInternal` při
   `qr.request.source == INVOICE_TEXT` nejdřív `LinkGuard.check(ocrText)`. Když je podezřelý, `warnScamText` a konec.
   OCR text už je v cache readeru, takže to nic nestojí. Z díry se stane věta do pitche: „Iris nezaplatí ani dopis,
   který vás tlačí na bezpečný účet.“
4. **C4 – Doména rekvizity** · 2 min · `core/LinkGuard.kt:41` přidat `example` do `TLDS` (rezervovaná TLD, nikdy
   není skutečná) + test s přesným textem z `podvodna-sms.html`. Pak varování říká důvody `UNKNOWN_LINK + URGENCY`
   a projektor ukáže doménu. Druhá možnost: rekvizitu přepsat na `.info`.
5. **C5 – Falešné poplachy LinkGuardu** · 10–15 min · `core/LinkGuard.kt` (Poppy) + 3 negativní testy. „pin“ jen
   jako celé slovo (`(?<![a-z])pin(?![a-z])`), „posta“ přesunout mezi krátké značky (jen jako samostatné slovo).
   Projít i „erste“ a „george“. Pak přepočítat oddíl 3 v `eval.md`, ať je číslo falešných poplachů textů poctivé.
6. **C6 – Známý příjemce s jiným jménem jen varovat** · 30–45 min · `core/Guardian.kt`, `Phrases.kt`, `NameCheckTest`,
   `EvalPaymentsTest`, `docs/eval.md`. `NO_MATCH` zastaví jen u příjemce **bez historie**. S historií (aspoň jedna
   platba) se stane `UNUSUAL`-podobné varování „Jméno v kódu nesedí s účtem, kterému jste platila. Opravdu
   zaplatit?“. Volitelně stejně u jména fyzické osoby × obchodního názvu (OSVČ). FAKE_ENERGY (nový příjemce) se
   nezmění. Eval: falešná zastavení 10 → 0, do pitche „opravili jsme to v noci“.
7. **C7 – `CLOSE_MATCH` jen ve směru zkratky** · 10 min · `core/PayeeNameMatcher.kt:49` + test. `CLOSE_MATCH`, jen
   když je QR jméno kratší než jméno v registru („O2“ × „O2 Czech Republic“). Když QR jméno registr *obsahuje
   a přidává další slova*, vrátit `NO_MATCH`. Přepočítat eval.
8. **Test napojení LLM do toku** · 20 min · `core/src/test/.../PaymentFlowTest.kt`. Router, který visí 5 s →
   `Unknown` do 2,5 s, router s výjimkou → `Unknown`, `OffTopic` → věta `offTopic`. Porotě pak lze říct: „Výpadek
   LLM máme otestovaný.“
9. **C9 – Rychlejší odpověď na otázku** · 30–45 min, **jen když je čas a dá se to změřit na HW** ·
   `core/PaymentFlow.kt` (Poppy). Když poslech skončí s otázkou, kterou poznala **pravidla** (ne LLM), a fotka ještě
   není, počkat na ni nejvýš ~1 s a pak odpovědět (QR zůstává přednostní, pokud už je). Ve Statistice změřit
   „ťuknutí → odpověď“ před a po. Když přidá riziko do scén A a B, nedělat.
10. **C14 – rozhodnout o hovoru Lence** · 5 min rozhodnutí, případně 15 min kód · `AppActions.kt`, manifest.
    Buď `ACTION_CALL` + oprávnění `CALL_PHONE` na telefon člena týmu (ověřit, že se pak zvuk vrátí do brýlí), nebo
    v pitchi říkat jen „Iris nabídne zavolat Lence“.

### Jen opravy do pitche (od 01:30, od 10:30 jen pády)

1. **C10 – Uložit režim „hlas jen offline“** · 5 min · `MainViewModel.kt:184`. Uložit do `settingsPrefs`, aby přežil
   restart (oprava chyby, ne nová funkce). Jinak po pádu znovu stisknout „Připravit demo“ (dát do `DEMO.md` §6
   „Aplikace spadne“).
2. **Ráno přehrát `docs/eval.md`** (`./gradlew :core:test`) po změnách C5–C7 a čísla dát do slidu. Žádné číslo, které
   neprošlo testem.
3. **Zkouška bez sítě:** jednou projít A, B, SMS a svíčkovou v letovém režimu (kromě Bluetooth). Co selže, má
   záchranu v `DEMO.md`. Po C3 má projít všechno.
4. **Zkouška falešného poplachu:** vyfotit běžnou fakturu (rekvizita `faktura-energie-plus.html`) a jednu běžnou
   SMS od banky. Nesmí přijít varování o podvodné zprávě.
5. **C11, C12, C13 neopravovat.** Riziko je malé a pódium má záchranu tlačítky. Po hackathonu.
6. **Klíče (C15):** po pitchi zneplatnit Anthropic, ElevenLabs a ČS klíče. APK nedávat z ruky.
7. **Před nástupem:** `main` je o 9 commitů za `jayjay/iris-ui` (v30 × v31). Finální APK otagovat a do
   `PROGRESS.md` zapsat sha, ať je jasné, co běží na pódiu.

### Na otázky poroty (technické, krátce)

| Otázka | Odpověď |
|---|---|
| Co když LLM nejede? | Pravidla v telefonu poznají 28 ze 40 otázek a všechny ve scénáři. LLM má 2,5 s, pak „nerozuměla jsem“. Platby a varování LLM vůbec nepoužívají. |
| Co když podvodník do QR jméno nenapíše? | Iris řekne, že účtu jste nikdy neplatila. V produkci banka dodá jméno majitele (Verification of Payee) a Iris ho přečte. |
| Bílý kůň? | Ověření jména ho nechytí. Chrání ho seznam nahlášených účtů a historie plateb. Přiznáváme to v evaluaci. |
| Kde jsou klíče? | V hackathonovém APK. V produkci jde všechno přes backend banky, telefon klíče nemá. |
| Proč ne Claude na fotky? | Data by odešla z telefonu a latence 2–5 s. QR, OCR i model podvodných textů běží v telefonu offline. |

---

**Shrnutí:** technicky je to nadprůměrně čistý hackathonový projekt s promyšlenou bezpečností a měřením. Pitch ale
teď stojí na třech místech, která v kódu nejsou tak pevná, jak bude znít: „svíčková“ (síť), podvodná SMS (jen ML)
a „nejen QR“ (dopis s účtem nabídne platbu). Body 1–5 z „Do 01:30“ zaberou dohromady asi hodinu a všechna tři místa
zpevní.
