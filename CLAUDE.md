# Iris, concept for Česká spořitelna – hlasový bankovní strážce přes Meta brýle

*(Produkt se jmenuje **Iris, concept for Česká spořitelna**, je to samostatná aplikace. Všude v textech, třídách
(`IrisApp`, `IrisService`, `IrisTheme`) a logu (tag `Iris`) je Iris. Repo `druhe-oci`, balíček a applicationId
`cz.druheoci`, schéma `druheoci://` a ID kanálů oznámení zůstávají ze starého pracovního názvu a **nepřejmenovávají se**:
jinak by se aplikace na telefonu instalovala jako nová a brýle by se musely znovu registrovat v Meta AI.)*

Android aplikace pro hackathon České spořitelny. Uživatel ťukne na brýle a podívá se na QR Platbu,
fakturu nebo dopis – nebo se zeptá banky. Aplikace ověří příjemce podle historie plateb (Strážce)
a česky to řekne do ucha. Platbu potvrdí „ano“ a otiskem prstu v telefonu. Podvržený QR kód Strážce zastaví.

- Produkt, persona, pitch: `BRIEF.md`. **Při rozhodování o rozsahu platí BRIEF.**
- Jak spustit a připojit: `README.md`. Pódium: `docs/DEMO.md`. Pitch: `pitch/`. Průběh: `docs/PROGRESS.md`.
- **Hackathon: `docs/GAMEPLAN.md`** (kontrakt v2, kdo vlastní které soubory, úkoly a startovací prompty).
  Lidská verze `docs/GAMEPLAN.pdf`. Při rozhodování o hackathonové práci platí GAMEPLAN.
- **Vizuál Iris: `docs/design/iris/index.html`** (značka, design systém, všechny obrazovky, projektor, slidy, tisk)
  a spec `docs/superpowers/specs/2026-11-27-iris-visual-design.md` (tokeny pro `Theme.kt`, komponenty, pravidla).
  **Platí pro aplikaci, pitch i tiskoviny.** Nová obrazovka se kreslí podle těchto návrhů; logo a ikona jen
  z `docs/design/iris/assets/`. Export PNG: `node docs/design/iris/render.js`.

**Hackathonový prototyp. Nikdy se neplatí skutečné peníze. V demu platí vždy demo banka (FakeBank).**

## Stav (čt 26. 11. 2026, před hackathonem)

| # | Milník | Stav |
|---|--------|------|
| M0 | Kontrakt `:core` + fakes, build | ✅ 124 JVM testů |
| M1 | Brýle v dev režimu, registrace, ťuknutí | ✅ Pixel 10 + Ray-Ban Meta; ťuknutí chodí jako pauza DAT session |
| M2 | **Fotka z brýlí v aplikaci** (go/no-go) | ✅ **GO** (st 25. 11.) |
| M3 | Fotka → QR → Strážce → hlas | ✅ na hardwaru |
| M4 | Dialog hlasem přes brýle | ✅ (rozpoznávání online, viz Zjištění) |
| M5 | Ťuknutí → hlas → otisk → „Zaplaceno“; scéna B varuje | ✅ na hardwaru |
| M6 | Demo režim s titulky, záložní video | titulky ✅, video – tým |
| H | **Hackathon** pá 27. 11. 15:00 → so 28. 11. 12:00 | nové funkce podle `docs/GAMEPLAN.md`, **konec nových funkcí so 01:30** |

Latence na hardwaru: ťuknutí → první slovo ~1,3 s, ťuknutí → otázka 3,3–7,2 s, fotka 0,7–4,5 s
(kamera brýlí zůstává po ťuknutí 3 min teplá). Přesná čísla: aplikace → Pro vývojáře → Statistika zkoušek.

## Hackathon (pá 15:00 → so 12:00)

Tým: JayJay (data, ML, release), Poppy (AI asistent, falešné odkazy, hlas), design (Iris UI, značka, slidy,
rekvizity), Krab (pitch). Stavíme na tomto repu:

1. **Ověření jména příjemce** (`PayeeRegistry`, `PayeeNameMatcher`, `RiskLevel.NAME_MISMATCH`, scénář FAKE_ENERGY).
   Při neshodě Strážce neříká, komu účet patří.
2. **Falešný odkaz v SMS/dopisu** (`LinkGuard`, `ScamTextScorer`, `FlowState.ScamText`). Nikdy neříká „je to bezpečné“.
3. **Asistent jen na peníze** (`QuestionRouter` → `BankQuestion`, `OffTopic`, `Faq`). LLM jen převede otázku na záměr,
   čísla počítá telefon. Pravidla (`BankQuestionParser`) první, LLM jen při `Unknown`, timeout 2,5 s.
4. **Vzhled Iris** (světlý, grafit + limetkový akcent, design spec od designu). Aplikace není nový George:
   bez přehledu účtu a ručních plateb. `DemoScreen` (projektor) musí dál fungovat.

Kontrakt v2 a tabulka vlastnictví souborů jsou v `docs/GAMEPLAN.md`. Scény A a B musí projít na každém checkpointu
(19:00, 23:00, 01:30, 08:00).

## Prostředí

- Android 10+ (`minSdk 29`), `compileSdk`/`targetSdk 36`, Kotlin 2.2.21, AGP 8.11.1, JDK 17+, Gradle 8.14.3.
- Compose (BOM 2026.05.01), Coroutines/Flow, bez DI frameworku.
- Meta Wearables DAT **1.1.0**: `mwdat-core`, `mwdat-camera`, `mwdat-mockdevice`. Bez `mwdat-display`.
  Dokumentace: repo `github.com/facebook/meta-wearables-dat-android` (samples/CameraAccess,
  `plugins/mwdat-android/skills/*/SKILL.md`). **Signatury DAT ber z dokumentace, ne z paměti.**
- ML Kit barcode-scanning 17.3.0 a text-recognition 16.0.1 (bundled, offline), CameraX 1.4.2, androidx.biometric.
- APK jen ARM (`arm64-v8a`, `armeabi-v7a`). Build typ `demo` (R8) existuje, na zařízení neověřen – používej `debug`.
- Tajné údaje ČS sandboxu **jen v `local.properties`** (gitignore) → `BuildConfig.CSAS_*`. Nikdy do commitů ani logů.

## Architektura

```
:core   čistý Kotlin (JVM), cz.druheoci.core – testovaný, bez Androidu a sítě
  Contracts.kt        kontrakt (viz níže)
  PaymentFlow.kt      tok interakce: smart() (chytré ťuknutí), run() (platba), askBank(), briefing(),
                      reportFraud(); FlowState, CaptionLine (titulky), timings (latence)
  Guardian.kt         Strážce: REPORTED > NAME_MISMATCH (jen bez historie) > DUPLICATE > UNUSUAL_AMOUNT (>3× medián)
                      > NEW_RECIPIENT > KNOWN; známý účet s nesedícím jménem = varování, ne zastavení
  BankQuestions.kt    BankQuestionParser (přirozené české otázky: zůstatek, výdaje za období/kategorii/
                      příjemce, příjmy, poslední/největší platby, co mě čeká, bankomat, kurz, nápověda)
                      + BankAnswers (odpovědi česky z AccountData)
  SmartFeatures.kt    ConfirmPolicy (hlas bez otisku do limitu, výchozí 0), LetterSummarizer (dopisy),
                      PriceTag (cenovka v cizí měně), Briefing (ranní přehled), CzechDates
  SpaydParser / InvoiceTextParser (faktura z OCR) / Phrases (všechny věty) / Czech (číslovky, pády)
  IntentClassifier / Iban
  fake/               DemoData (scénáře O2, PARKING_SCAM, HANDYMAN, ENERGY_UNUSUAL, CHARITY), Fakes
                      (FakeBank, FakeAccountData 3 měsíce, FakePaymentHistory.reset(), FakeExchangeRates…)

:app    Android, cz.druheoci
  service/AppGraph, IrisService   ViewModel žije na úrovni Application (IrisApp je
                      ViewModelStoreOwner), sdílí ho aktivita i foreground služba → ťuknutí funguje
                      i se zhasnutou obrazovkou; otisk na pozadí přes full-screen oznámení
  flow/MainViewModel  wiring, Settings (ukládané), onTap()/onDoubleTap()/onTripleTap(), askBank(),
                      briefingNow(), prepareDemo(), serviceRunning
  glasses/            DatGlasses (registrace, session, fotka ze streamu, ťuknutí = pauza session,
                      GlassesIssue + openFix, reconnect s backoffem, prewarm), MediaButtonClaim
                      (MediaSession v popředí – mediální tlačítko brýlí nejde do Spotify), MockGlasses
  camera/             PhoneCameraPhotoSource (CameraX) – záloha, když brýle nevyfotí do 3 s
  qr/                 MlKitPaymentQrReader (QR, pak OCR faktury) + TextReader (dopisy, cenovky)
  voice/              AndroidVoiceIO (TTS cs-CZ, SpeechRecognizer, plán rozpoznávačů, SCO volitelně),
                      AudioOutput (trvalý kanál s tichem – BT neusíná, PCM tóny, focus jednou na interakci)
  bank/               BiometricAuthorizer, AppActions, LocalLedger (platby z aplikace se odečítají
                      ze zůstatku), csas/ (CsasSession OAuth code + refresh, CsasAccountData, CsasBank
                      Payments API – v demu VYPNOUT, CsasPublicApi, CsasTransparentAccounts,
                      CsasAtmFinder, CsasExchangeRates)
  history/, profile/, stats/RehearsalStats   Přehled, profil a rodinný dohled, statistika zkoušek
  ui/                 Compose: průvodce, Domů/Přehled/Nastavení, DemoScreen (projektor), DemoControls
                      (skrytý ovladač), StatsScreen, concept/ (koncept „Strážce v bankovní aplikaci“
                      se štítkem KONCEPT, bez identity banky)
tools/  make_qr.py, make_print_qr.py (všechny QR stejné verze), render/verify skripty, csas/ (token, spec)
print/  rekvizity.pdf, karticky-porota.pdf     pitch/  slides.pdf, script.md
```

### Chytré ťuknutí (`PaymentFlow.smart()`)

```
ťuknutí ─► tón + „Moment.“ ─► SOUČASNĚ fotka (brýle; po 3 s bez fotky → telefon) a poslech ~4 s
   ├─ QR / faktura ─► Strážce + kontrola zůstatku (souběžně, banka max 0,7 s) ─► otázka „Zaplatit?“
   │     ├─ REPORTED ─► varování pomalu, „Chcete zavolat Lence?“ ─► nikdy platba
   │     └─ „ano“ ─► otisk (ConfirmPolicy: v demu vždy) ─► Bank.pay ─► „Zaplaceno.“ + LocalLedger
   ├─ otázka ─► BankQuestionParser ─► odpověď (FlowState.BankAnswer)
   ├─ dopis ─► LetterSummarizer (FlowState.Spoken), případně nabídne platbu
   ├─ cenovka v cizí měně ─► PriceTag (FlowState.Spoken)
   └─ nic ─► „Nic jsem nenašla…“  (když nikdo nemluví a fotka ještě není: „Moment, dívám se.“)
```

- Ťuknutí během interakce = stop. **Platba nikdy bez `Authorizer.authorize() == true`** (pokud není
  ConfirmPolicy > 0 a KNOWN – v demu 0). `Warned` nikdy nevede k platbě.
- Strážce **nikdy netvrdí, komu účet patří** – výjimka: ověřený transparentní účet (veřejný registr).

## Kontrakt (`core/Contracts.kt`, zkráceně)

```kotlin
interface Trigger { val taps: Flow<Unit> }
interface PhotoSource { val state: StateFlow<GlassesState>; suspend fun capture(): Photo? }
data class PaymentRequest(iban, bic?, amountMinor: Long?, currency = "CZK", recipientName?, message?,
    variableSymbol?, constantSymbol?, specificSymbol?, dueDate?, rawPayload, source = QR | INVOICE_TEXT)
sealed interface QrResult { Found | NoQr | NotPayment | Invalid }
interface PaymentQrReader { suspend fun read(photo: Photo): QrResult }
interface TextReader { suspend fun text(photo: Photo): String? }
interface PaymentHistory { paymentsTo(iban); record(payment) }   interface ReportedAccounts { isReported(iban) }
enum class RiskLevel { KNOWN, NEW_RECIPIENT, UNUSUAL_AMOUNT, DUPLICATE, REPORTED }
data class RiskAssessment(level, lastPaid?, typicalAmountMinor?, paidMonthly, duplicateOf?, verified?)
interface VerifiedAccounts { lookup(iban): VerifiedAccount? }
enum class VoiceIntent { YES, NO, REPEAT, DETAILS, CANCEL, UNCLEAR, TIMEOUT, BALANCE, SPENDING, ATM }
data class Heard(intent, text?, alternatives)
interface VoiceIO { tone(); speak(text, slow); listen(timeoutMs): Heard; stop() }
interface Authorizer { authorize(request): Boolean }        interface FundsCheck { hasFunds(request): Boolean? }
interface Bank { pay(request); pay(request, onBankSignature) }   sealed PaymentResult { Paid | Rejected }
interface Actions { callTrustedContact(); reportFraud(request) }
interface AccountData { sourceLabel; balance(); transactions(from, to) }
interface AtmFinder { nearest(lat, lng, forBlind): Atm? }   interface ExchangeRates { czkFor(currency): Long? }
data class Timing(phase, ms)   data class UserProfile(name, feminine, trustedContactDative?)
```
Stavy `FlowState`: Idle, Listening, Capturing, Assessed, Asking, AwaitingBiometric, Paying,
AwaitingBankSignature, Done, Warned, CallingContact, Reported, BankAnswer, Spoken, Cancelled, Failed.
Peníze vždy `Long` v haléřích. `:core` nesmí záviset na Androidu ani síti.

## Zjištění z hardwaru (Pixel 10, Android 16, Ray-Ban Meta, DAT 1.1.0)

- **Ťuknutí** na dotykovou plochu = pauza DAT session (`STARTED → PAUSED`) → spouštěč, hned `resume()`.
  Zároveň jde do telefonu mediální povel – bez `MediaButtonClaim` ho dostane Spotify.
  **Dvojité ani trojité ťuknutí brýle neposílají** – na pódiu jen jedno ťuknutí.
- **„Your glasses need an update“** = `DeviceSessionError.DAT_APP_ON_THE_GLASSES_UPDATE_REQUIRED` (aplikace
  v brýlích, ne firmware) → `Wearables.openDATGlassesAppUpdate(activity)` (tlačítko Aktualizovat).
  Typicky po přeinstalaci aplikace a nové registraci.
- **Rozpoznávání řeči:** na Pixelu bez Google aplikace chyba 12 `LANGUAGE_NOT_SUPPORTED` u offline/on-device
  služby → plán rozpoznávačů: Google aplikace (pokud je), výchozí služba online, ostatní, offline.
  Doporučení: v telefonu stáhnout češtinu pro rozpoznávání řeči. `NO_MATCH` → použít průběžný přepis.
- **Mikrofon brýlí = Bluetooth SCO (telefonní profil):** při přepnutí krátký zvuk a horší kvalita.
  **Na pódiu mikrofon telefonu** (čistý zvuk do brýlí přes A2DP); „Připravit demo“ ho nastaví.
- **Bluetooth usíná** mezi větami (tichý/useknutý začátek) → AudioOutput drží kanál tichem, náběh 0,4 s.
- **Pád při startu (opraveno):** `checkSelfPermission` v inicializátoru aktivity (kontext ještě null) a
  init blok ViewModelu před deklaracemi (`collect` na Main.immediate běží synchronně). **Init bloky patří
  na konec třídy.**
- Výchozí zdroj fotky = brýle a ukládá se; „Vzorový obrázek“ ukazuje červený pruh UKÁZKOVÝ REŽIM.
- ČS sandbox: OAuth funguje (testovací klient Jiří Spokojený, access token 300 s, refresh 180 dní);
  veřejná API (bankomaty s `FOR_BLIND_ATM`, transparentní účty, kurzy – data z 2022) jen s klíčem;
  Payments API napsané, **neověřené – v demu vypnout**. Sandbox ignoruje filtry/stránkování.

## Pravidla pro Claude Code

- **Hackathonový režim (do so 01:30):** nové funkce podle `docs/GAMEPLAN.md`, a to jen ve vlastních souborech
  člena týmu (tabulka v GAMEPLAN). Do cizích souborů jen po domluvě. Kontrakt v2 se mění jen po domluvě.
- **Od so 01:30 konec nových funkcí:** jen opravy chyb ze zkoušek. Od so 10:30 jen opravy pádů, každá se přezkouší.
- **Před pitchem: Nastavení → Pro vývojáře → „Připravit demo“** (vynuluje platby, Přehled, nahlášené účty;
  vždy otisk, mikrofon telefonu, zdroj brýle), pak jeden zkušební průchod a znovu „Připravit demo“.
- Signatury DAT z dokumentace/ukázky. Peníze `Long` v haléřích. Žádné skutečné platby.
- Žádné tajné údaje v kódu, commitech ani logu (sandbox v chybě vrací odeslaná data – nelogovat těla).
  Logovat jen poslední 4 číslice IBAN. Žádná data účtu do LLM ani jiné externí služby. Do LLM (`QuestionRouter`)
  jde jen text otázky. Klíč `anthropic.apiKey` jen v `local.properties` → `BuildConfig.ANTHROPIC_API_KEY`.
- Coroutines přes `viewModelScope`; I/O mimo main; každé síťové volání s timeoutem a pádem na demo data.
- Po každé změně `./gradlew :core:test assembleDebug`. Commity s prefixem `core:`/`app:`/`ui:`/`voice:`/
  `glasses:`/`fix:`/`docs:`; při souběžné práci `git add` jen vlastní soubory.

## Příkazy

```bash
./gradlew :core:test                    # JVM testy
./gradlew assembleDebug                 # APK: app/build/outputs/apk/debug/app-debug.apk
adb -s <serial> install -r app-debug.apk
adb -s <serial> logcat -s Iris          # logy (LATENCE …, rozpoznávání …, zvuk: …, ťuknutí …)
adb -s <serial> logcat -d -b crash | tail -40
python3 tools/make_print_qr.py && node tools/render_karticky.js && node tools/render_print.js
node pitch/render.js                    # slidy → pitch/slides.pdf
```
