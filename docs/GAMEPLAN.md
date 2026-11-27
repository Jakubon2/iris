# Iris by Česká spořitelna – technická příloha gameplanu (pro Claude Code)

Lidská verze plánu: `docs/gameplan.html` → `docs/GAMEPLAN.pdf` (`bash tools/render_gameplan.sh`).
Tady jsou jen věci, které potřebuje Claude Code: produkt a vizuál Iris, společný kontrakt, kdo vlastní
které soubory, jak se napojuje a startovací prompt pro každého člena týmu.

Kódování: **pá 27. 11. 15:00 → so 28. 11. 12:00**. Konec nových funkcí **so 01:30**, od 10:30 jen opravy pádů.

## Pravidla pro všechny

- Stavíme na existujícím repu. Scény A (O2) a B (nahlášený parkovací QR) **musí projít na každém checkpointu**.
- `:core` zůstává čistý Kotlin bez Androidu a sítě. Peníze `Long` v haléřích. Init bloky na konec třídy.
- **LLM nikdy nedostane data účtu** (zůstatky, transakce, IBAN). Do LLM jde jen přepis otázky uživatele.
- Tajné údaje jen v `local.properties` (gitignore): `csas.*` a nově `anthropic.apiKey` → `BuildConfig.ANTHROPIC_API_KEY`.
  Nikdy do commitů ani logů.
- Platí vždy demo banka (FakeBank). Payments API ČS v demu vypnuté.
- Po každé změně `./gradlew :core:test assembleDebug`. Commity s prefixem `core:`/`app:`/`ui:`/`voice:`/`glasses:`/`fix:`/`docs:`.
- Každý na vlastní větvi (`jayjay/…`, `poppy/…`, `ui/…`, `krab/…`) nebo ve vlastním git worktree.
  Každou hodinu `git pull --rebase origin main`. Do `main` slučuje JayJay na checkpointech. `git add` jen vlastní soubory.

## Produkt a vizuál Iris

Samostatná aplikace **Iris by Česká spořitelna**: vlastní značka a vzhled, za ní stojí Česká spořitelna (jako u Global
Payments). Jako rozšíření George bychom vizuálně nevynikli. Repo `druhe-oci` a balíček `cz.druheoci` se nepřejmenovávají.

- **Iris není nový George.** Žádné ruční převody, žádný přehled zůstatku ani účtu v aplikaci.
- Aplikace je společník strážce: stav Iris (brýle připojené, připraveno), aktivita (co Iris ověřila, zaplatila, zastavila,
  nahlásila, podvodné SMS), detail události s „Proč“, zastavená platba, nastavení (blízká osoba, brýle, hlas,
  přístupnost, propojený účet v bance).
- Platí se jen tokem Iris (pohled → hlas → otisk) z propojeného účtu ČS. Věta „Najdete to v Georgi.“ zůstává, peníze
  odcházejí z účtu klienta v Georgi. „Kolik mám na účtu“ zůstává jako hlasová otázka, ne jako obrazovka.
- Pro koho: strážce plateb pro každého, kdo platí mimo bankovní aplikaci. Hrdinkou pitche zůstává Marie (66, špatně vidí).

**Vizuál – návrh, finalizuje design v mockupech:**
- Světlý základ jako George. Grafit `#0F1113` na text a hlavní tlačítka, pozadí `#FFFFFF` / `#F5F6F8`, linky `#E6E8EB`.
- Neonová limetka `#C6FF1A` jen jako akcent (5–10 % plochy), jen jako výplň s černým obsahem, nikdy text na bílé.
  Text „ověřeno“ na bílé tmavou limetkou ~`#4D7A00` (≥ 4,5:1). Červená jen u zastavené platby, vždy se slovem.
- „Ostře“ = přesně a jemně zaobleně: radius 12–16 px, tenké linky, přesná mřížka a typografie. Jeden styl tenkých ikon.
- Logo = symbol + wordmark (varianta se vybírá). Písmo: Inter / Geist / Manrope / Atkinson Hyperlegible Next (vybírá se).
  Iris je v UI stavová karta na Domů. Obrázky: žádné, nebo abstraktní gradient duhovky (vybírá se).
- Pocit: jako Revolut, ale světlý, korporátní a seriózní. Jako skutečná aplikace od seniorního UI designéra.

## Kontrakt v2 (JayJay commitne do 15:30, pak se mění jen po domluvě)

```kotlin
// core/Contracts.kt – ověření jména příjemce
enum class NameMatch { MATCH, CLOSE_MATCH, NO_MATCH, UNAVAILABLE }
data class NameCheck(val result: NameMatch, val registeredName: String? = null) // registeredName jen u CLOSE_MATCH
interface PayeeRegistry { suspend fun holderName(iban: String): String? }        // null = jméno nezjištěno
// RiskLevel += NAME_MISMATCH
// priorita: REPORTED > NAME_MISMATCH > DUPLICATE > UNUSUAL_AMOUNT > NEW_RECIPIENT > KNOWN
// RiskAssessment += val nameCheck: NameCheck? = null

// core/Contracts.kt – falešný odkaz
enum class ScamReason { LOOKALIKE_DOMAIN, SHORT_LINK, UNKNOWN_LINK, URGENCY, ASKS_LOGIN, SAFE_ACCOUNT, ML_SCORE }
data class TextVerdict(val suspicious: Boolean, val reasons: List<ScamReason>, val domain: String?, val score: Double)
fun interface ScamTextScorer { fun score(text: String): Double }   // 0.0–1.0; výchozí implementace vrací 0.0

// core/PaymentFlow.kt
// FlowState += data class ScamText(val verdict: TextVerdict, val summary: String)

// core/BankQuestions.kt – AI agent
interface QuestionRouter { suspend fun route(text: String, today: LocalDate): BankQuestion }
// BankQuestion += data object OffTopic, data class Faq(val id: String)
```

**Napojení do toku** (`core/PaymentFlow.kt`):
- `understand()`: nejdřív `BankQuestionParser.parseBest()` (offline, rychlé). Při `Unknown` a neprázdném textu
  zavolat `QuestionRouter` s timeoutem 2,5 s. Při chybě nebo timeoutu zůstane `Unknown`. Latenci zapsat přes `record("LLM otázka", …)`.
- `smartInternal()`, krok 3 (text z OCR): nejdřív `LinkGuard.check(text)`. Když je verdikt podezřelý, nastavit `FlowState.ScamText`,
  varovný tón a pomalou řeč s nabídkou zavolat blízké osobě, `LetterSummarizer` se pak nespustí.
  Na nepodezřelý text nikdy neříkat „je to bezpečné“, nanejvýš „nenašla jsem nic podezřelého“.
- `Guardian.assess()`: po kontrole `REPORTED` zavolat `PayeeRegistry` + `PayeeNameMatcher`. `NO_MATCH` → `NAME_MISMATCH`.
  **Při neshodě nikdy neříkat, komu účet patří.** `CLOSE_MATCH` smí říct jméno z registru. `MATCH` u nového příjemce
  přidá větu „jméno odpovídá účtu“. Výsledek z registru nesmí shodit platbu (chyba = `UNAVAILABLE`).
- `NAME_MISMATCH` se v demu chová jako `REPORTED`: platbu nenabídne, nabídne zavolat Lence.

## Kdo vlastní které soubory

| Kdo | Soubory |
|---|---|
| JayJay | `core/Contracts.kt`, `core/Guardian.kt`, nové `core/PayeeNameMatcher.kt`, `core/ScamTextModel.kt`, `core/fake/DemoData.kt`, `core/src/main/resources/scam_model.json`, `tools/ml/`, `tools/release.sh`, `docs/eval.md` |
| Poppy | `core/PaymentFlow.kt`, `core/BankQuestions.kt`, nové `core/LinkGuard.kt`, `core/BankFaq.kt`, `app/.../ai/`, `app/.../sms/`, `flow/MainViewModel.kt`, `service/AppGraph.kt`, `app/build.gradle.kts` (závislost SDK, klíč) |
| Já (design) | `app/.../ui/**`, `ui/theme/`, `app/src/main/res/` (ikona, název), `pitch/slides.html`, `print/*.html`, `tools/make_print_qr.py` |
| Krab | `pitch/script.md`, `docs/DEMO.md`, `docs/zdroje.md` |
| sdílené | `core/Phrases.kt`: každý přidává do vlastního bloku s komentářem `// --- JayJay ---` apod., znění schvaluje Poppy |

Do cizího souboru se sahá jen po domluvě. Malé napojení (jeden řádek v `AppGraph`) stačí ohlásit v chatu týmu.

## Startovací prompty

Každý zkopíruje svůj blok jako první zprávu do Claude Code.

### JayJay

```text
Jsem JayJay, v týmu Iris dělám data, ML a automatizaci a jsem release captain.
Přečti CLAUDE.md a docs/GAMEPLAN.md (hlavně Kontrakt v2 a vlastnictví souborů).

Úkoly v tomto pořadí:
1. (do 15:30) Kontrakt v2 z GAMEPLAN.md do core: nové typy a rozhraní, RiskLevel.NAME_MISMATCH,
   RiskAssessment.nameCheck, FlowState.ScamText, BankQuestion.OffTopic/Faq, výchozí ScamTextScorer vracející 0.0.
   Jen typy a prázdné výchozí implementace, ať se build nerozbije. Commit "core: kontrakt v2".
2. tools/release.sh: ./gradlew :core:test assembleDebug → kopie APK jako druhe-oci-vNN.apk + sha256 →
   adb install -r na všechna připojená zařízení → řádek do docs/PROGRESS.md.
3. PayeeNameMatcher v :core: normalizace (bez diakritiky, malá písmena, bez právních forem s.r.o./a.s./z.s./spol.,
   bez titulů Ing./Mgr., bez interpunkce, seřazené tokeny), podobnost Jaro-Winkler, prahy MATCH/CLOSE_MATCH.
   Testovací sada ~60 párů jmen (varianty firem, překlepy, různí lidé, vydávání se za firmu), prahy naladit na ní.
4. FakePayeeRegistry v DemoData (jména k IBANům všech scénářů) a CsasTransparentAccounts jako druhý zdroj.
   Napojení do Guardian podle GAMEPLAN.md. Nový scénář FAKE_ENERGY: QR tvrdí dodavatele energie,
   účet NENÍ nahlášený, jméno v registru je jiné. Testy v :core.
5. ML skóre podvodných textů: v tools/ml/ dataset (veřejná varování bank a policie, syntetické varianty,
   běžné bankovní SMS), char n-gram TF-IDF + logistická regrese, export vah do
   core/src/main/resources/scam_model.json, inference v čistém Kotlinu (ScamTextModel : ScamTextScorer).
   Přesnost a záchyt na odložené sadě zapsat.
6. Evaluace: syntetická sada plateb a zpráv přes Guardian + LinkGuard, výstup docs/eval.md
   („zachytil X z Y podvodů, falešný poplach u Z z W běžných“, jasně označit jako syntetická data).

Hotovo, když: :core testy zelené, scénář FAKE_ENERGY na brýlích řekne větu o nesedícím jméně
a docs/eval.md je hotové do 01:00.
Nesahej na soubory ostatních (viz tabulka). Peníze Long v haléřích. :core bez Androidu a sítě.
```

### Poppy

```text
Jsem Poppy, v týmu Iris dělám AI asistenta, varování před falešnými odkazy a hlasové UX.
Přečti CLAUDE.md a docs/GAMEPLAN.md (hlavně Kontrakt v2, Napojení do toku a vlastnictví souborů).

Úkoly v tomto pořadí:
1. (prvních 30 minut) Ověř, že oficiální Anthropic Java SDK (com.anthropic:anthropic-java) jde přidat
   do Android buildu (minSdk 29) a jedno volání projde. Před psaním kódu načti skill claude-api (Java).
   Klíč z local.properties "anthropic.apiKey" → BuildConfig.ANTHROPIC_API_KEY, nikdy do gitu ani logu.
   Když SDK na Androidu nepůjde, zastav se a řekni mi to.
2. ClaudeQuestionRouter (app/.../ai/) implementuje QuestionRouter: model claude-opus-5-5, nízké effort,
   structured output (JSON schéma: druh otázky podle BankQuestion, období, kategorie, protistrana, měna, faq_id).
   Systémový prompt česky a jen na bankovnictví a platby, vše ostatní → OffTopic.
   Router NESMÍ mít přístup k AccountData, do LLM jde jen text otázky. Timeout 2,5 s, latenci logovat.
   Napojit do PaymentFlow.understand() podle GAMEPLAN.md (pravidla první, LLM jen při Unknown).
3. BankFaq v :core: 8–12 kurátorovaných odpovědí (ztracená karta, co je IBAN, jak poznat podvodnou SMS, …).
   Žádná vymyšlená telefonní čísla ani adresy – co nejde ověřit, vynechat. Věta pro OffTopic
   („S tím vám neporadím, jsem tu na peníze a platby.“). Testovací sada 40 českých otázek
   (hovorové tvary, překlepy, mimo téma: svíčková, počasí, básnička) s tabulkou úspěšnosti.
4. LinkGuard v :core: vytáhne URL/domény i z poškozeného OCR (mezery, chybějící https), porovná se seznamem
   oficiálních domén banky (seznam ověří Krab u mentorů), pozná podvržené domény se jménem banky, zkracovače,
   nátlak („do 24 hodin“, „zablokován“, „bezpečný účet“, „ověřte“), žádost o přihlášení/PIN.
   Přičte ScamTextScorer od JayJaye. Napojit do smartInternal() krok 3 → FlowState.ScamText. Testy v :core.
5. Stretch (go/no-go ve 23:00): RECEIVE_SMS receiver v app/.../sms/ → LinkGuard → hlas přes běžící službu.
   Nejdřív ověř, že Android 16 na Pixelu oprávnění aplikaci nainstalované přes adb povolí.
6. Projdi znění všech nových vět v Phrases.kt: krátké, peníze slovy, vždy cesta ven. Ověř, jak TTS cs-CZ
   vysloví „Iris“; když špatně, v hlasových větách použij fonetický zápis (na obrazovce zůstane „Iris“).

Hotovo, když: brýle u vytištěné falešné SMS do 10 s varují, na běžnou bankovní SMS nevarují
a na „Jak se dělá svíčková?“ zdvořile odmítnou. Bez sítě funguje vše kromě LLM.
```

### Já (design)

```text
V týmu Iris dělám vzhled aplikace, značku, slidy a rekvizity.
Přečti CLAUDE.md a docs/GAMEPLAN.md (Produkt a vizuál Iris, Kontrakt v2 – nové stavy, které budu kreslit –
a vlastnictví souborů).

Úkoly v tomto pořadí:
1. (do 19:00) Přejmenování na „Iris“ ve všech zobrazovaných textech (název aplikace, onboarding, oznámení,
   titulky na projektoru „Iris: …“). Dnes UI říká „Druhé oči“, soubory: grep -rl "Druhé oči" app core print pitch
   (res/values/strings.xml, ui/* včetně DemoScreen a DemoControls, print/*.html, pitch/slides.html).
   Texty v cizích souborech (core/PaymentFlow.kt, glasses/DatGlasses.kt, service/DruheOciService.kt – oznámení)
   jen po ohlášení v chatu týmu. Balíček cz.druheoci se NEMĚNÍ. Nová adaptivní ikona a paleta v ui/theme
   (logo dodám jako SVG/PNG).
2. Design systém Iris podle mockupů (paleta, písmo, logo; viz Produkt a vizuál Iris) a obrazovky:
   Domů (stavová karta Iris + poslední aktivita), Aktivita (vyjdi z ui/HistoryScreen.kt, HistoryEvent a MonthSummary
   v history/History.kt), detail události s „Proč“, zastavená platba, Nastavení (blízká osoba, brýle, hlas,
   přístupnost, propojený účet v bance). ŽÁDNÝ přehled zůstatku ani účtu, ŽÁDNÉ ruční platby. Štítek KONCEPT zůstává.
   Režim velkého písma a vysokého kontrastu. DemoScreen (projektor) a DemoControls nesmí přestat fungovat.
3. Nové stavy: karta pro FlowState.ScamText, varování NAME_MISMATCH v Asking/Warned, projektorové pruhy
   PODVODNÁ ZPRÁVA a JMÉNO NESEDÍ. Stav ber z kontraktu v2, do napojení stačí fake data.
   Kontroluj snímky: ./gradlew :app:recordRoborazziDebug (docs/screenshots/).
4. Slidy v2 v pitch/slides.html podle pitch/script.md, render node pitch/render.js (bez přetečení).
5. Rekvizity: QR pro scénář FAKE_ENERGY (tools/make_print_qr.py – všechny QR stejné verze), falešná SMS
   a faktura k tisku, kartičky pro porotce (node tools/render_print.js, node tools/render_karticky.js).

Hotovo, když: aplikace vypadá jako Iris podle design specu, projektor ukazuje všechna nová varování
a slidy jsou vyrenderované.
```

### Krab

```text
V týmu Iris jsem řečník a starám se o pitch, příběh a zkoušky.
Přečti BRIEF.md, docs/DEMO.md, pitch/script.md a docs/GAMEPLAN.md.

Pomoz mi s tím:
1. Seznam otázek pro organizátory (délka a formát pitche, porota, projektor/HDMI/zvuk, smí si porotce brýle
   nasadit, tiskárna, smíme použít „by Česká spořitelna“ – text, případně logo ČS) a pro mentory ČS
   (ověření jména příjemce u plateb v korunách, seznam oficiálních domén banky, data o podvodech).
2. docs/zdroje.md: 1–2 ověřená čísla o podvodech na seniory nebo přes falešné SMS/QR, každé s přesným zdrojem
   (Policie ČR, ČBA, ČNB). Číslo bez zdroje nepoužívat. Nic nevymýšlet.
3. pitch/script.md v2 na přesně 3:00 podle gameplanu: spot z pohledu Marie, scéna A, „a nejen QR“
   (falešná SMS + svíčková), jak to funguje, porotce sám (nenahlášený účet, jméno nesedí), závěr.
   Plus odpovědi na otázky poroty: LLM a bankovní tajemství, odkud banka zná jméno k účtu, falešné poplachy,
   co když řekne „ano“ někdo jiný, proč brýle Meta. Odpověď č. 7 „Bude to nová aplikace?“ změnit na
   „Ano, samostatná aplikace Iris od Spořitelny, napojená na váš účet.“
4. Scénář a storyboard 20–30s spotu natočeného brýlemi Ray-Ban Meta (z pohledu Marie, hlas aplikace jako zvuk).
5. docs/DEMO.md: role na pódiu (Krab řečník, Poppy Marie, JayJay technik, já navádím porotce),
   rozestavení, instrukce pro porotce na jednu větu, checklist před nástupem.
```

## Checklist kickoffu (pá 15:00–15:45)

- [ ] **Už večer předem:** na každém notebooku JDK 17+ (`java -version`). Bez Javy Gradle nespustí ani testy.
- [ ] Všichni: `git pull`, `./gradlew :core:test assembleDebug` zelené.
- [ ] Klíče do `local.properties` (sdílet bezpečně, ne přes git): `csas.*`, `anthropic.apiKey`.
- [ ] APK na Pixel, brýle spárované, **scéna A i B projdou** (výchozí stav).
- [ ] JayJay: kontrakt v2 v `main` do 15:30, všichni si ho stáhnou.
- [ ] Poppy: test výslovnosti „Iris“ v TTS.
- [ ] Krab: za organizátory (pitch, porota, tisk, smíme použít „by Česká spořitelna“).

## Checkpointy

| Kdy | Co musí projít |
|---|---|
| 19:00 | každý ukáže svou část na zařízení nebo v testech; scény A + B na brýlích |
| 23:00 | APK v1 z `main`: A + falešná SMS + svíčková + FAKE_ENERGY + B na brýlích; go/no-go SMS receiveru |
| 01:30 | APK v2, jeden celý průchod pitche, **konec nových funkcí** |
| so 08:00 | finální APK, „Připravit demo“, záložní video, test na 3 lidech |
