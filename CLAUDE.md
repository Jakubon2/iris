# Druhé oči – hlasový bankovní strážce přes Meta brýle

Android aplikace pro hackathon České spořitelny. Uživatel ťukne na brýle a podívá se na QR Platbu
(SPAYD). Aplikace ověří příjemce podle historie plateb (Strážce) a česky to řekne do ucha.
Uživatel řekne „ano“ a podepíše otiskem prstu v telefonu. Podvržený QR kód Strážce zastaví.

Produktový kontext, persona, demo a pitch jsou v `BRIEF.md`. **Při rozhodování o rozsahu platí BRIEF.**

**Je to hackathonový prototyp. Nikdy se neplatí skutečné peníze, banka je vždy falešná.**

## Milníky

| # | Milník | Vlastník | Termín |
|---|--------|----------|--------|
| M0 | Kontrakt `:core` + fakes commitnuté, projekt se builduje | B + D | St dopoledne |
| M1 | Brýle v dev režimu, registrace aplikace, test ťuknutí | A | St |
| M1b | SpeechRecognizer poslouchá mikrofon brýlí (SCO) | C | St |
| M2 | **Fotka z brýlí se zobrazí v aplikaci** (go/no-go) | A | Čt večer |
| M3 | Fotka s QR → SPAYD → Strážce → text v aplikaci | B | Čt |
| M4 | Dialog scény A hlasem přes brýle | C | Čt |
| M5 | Celý tok: ťuknutí → hlas → otisk → „Zaplaceno“; scéna B varuje | D | Čt večer |
| M6 | Demo režim: titulky na projektoru, záložní video | D | Čt večer |
| — | **Feature freeze** | všichni | Pá 12:00 |

Stretch (jen po M5, jen když vše ostatní drží): ČS sandbox „Kolik mám na účtu“, Claude pro faktury bez QR.

**Go/no-go:** pokud M2 nejde do čtvrtka večer, projekt se vrací k plánu Nova.

## Prostředí

- Android 10+ (minSdk 29), compileSdk/targetSdk 35, Kotlin 2.2+, Android Studio Flamingo+.
- Jetpack Compose, Coroutines/Flow. Bez DI frameworku, ruční wiring v `AppContainer`.
- Meta Wearables DAT (Maven Central, `com.meta.wearable`): `mwdat-core`, `mwdat-camera`,
  `mwdat-mockdevice`. **Bez `mwdat-display`.**
- Plugin s dokumentací DAT (pak novou session):
  ```
  claude plugin marketplace add meta/meta-wearables-dat-android
  claude plugin install mwdat-android@mwdat-android-marketplace
  ```
  **Signatury DAT API ber z pluginu, ne z paměti.** Názvy v tomto souboru jsou orientační.
- ML Kit barcode-scanning v **bundled** variantě (`com.google.mlkit:barcode-scanning`), ne
  přes Play Services. Na hackathonu nesmí nic stahovat model.
- Telefon předem: nainstalovaný český TTS hlas, stažený offline model pro rozpoznávání češtiny,
  vypnuté automatické aktualizace (Meta AI, firmware).

### Příprava brýlí (jednou)
1. Meta AI: přihlásit se a spárovat brýle.
2. Firmware: Zařízení → brýle → ⚙ → Obecné → O zařízení → Verze, porovnat se stránkou *Version Dependencies*.
3. Developer Mode: Meta AI → Nastavení → Informace o aplikaci → 5× klepnout na verzi → přepínač (je potřeba internet).

## Architektura

Dva moduly. Hodnotu dělají rozhraní a fakes, ne počet modulů.

```
:core   čistý Kotlin (JVM), bez Androidu: kontrakty, SPAYD parser, Strážce (pravidla),
        fake data, fakes, formátování částek pro řeč. Rychlé JVM testy.
:app    Android: balíčky glasses/ (A), voice/ (C), flow/ + ui/ + bank/ + demo/ (D)
```

Každý pracuje ve svém balíčku. `:core` se mění jen dohodou (viz pravidla kontraktu).

### Tok

```
Trigger.taps ─► VoiceIO.tone(LISTENING) + speak("Poslouchám.")
            ─► PhotoSource.capture() ─► PaymentQrReader.read() ─► PaymentRequest
            ─► tone(GOT_IT) ─► Guardian.assess(request) ─► RiskAssessment
               ├─ REPORTED ─► tone(WARNING) + varování, platba se nenabídne ─► konec
               └─ jinak     ─► speak(dotaz s výsledkem Strážce)
                              ─► VoiceIO.listen() ─► YES / NO / REPEAT / DETAILS / UNCLEAR
                              ─► YES ─► speak("Přiložte prst…") ─► BiometricPrompt (částka + příjemce)
                              ─► OK  ─► Bank.pay() ─► tone(SUCCESS) + "Zaplaceno. Najdete to v Georgi."
```

### Stavový automat (`app/flow/PaymentFlowViewModel`)

`Idle → Listening → Capturing → Recognized(req) → Assessed(req, risk)
→ AskingVoice → AwaitingBiometric → Paying → Done | Warned | Failed(reason)`

- Start **jen** ťuknutím nebo tlačítkem (`Trigger`), nikdy průběžné skenování. Okno je 8 s.
- Ťuknutí během řeči = stop a návrat do `Idle`.
- `UNCLEAR` → jednou „Řekněte prosím jen ano, nebo ne.“; podruhé tlačítka Ano/Ne na displeji.
- `Warned` (nahlášený účet) nikdy nevede k platbě.
- **Platba nikdy neproběhne bez úspěšného BiometricPrompt.**
- Každý `Failed` má hlášku s příčinou a dalším krokem (viz texty níže).

## Kontrakt (`:core`, balíček `cz.druheoci.core`)

```kotlin
// ---------- spouštěč a brýle (A) ----------
interface Trigger { val taps: Flow<Unit> }              // ťuknutí na brýle (MediaSession) + tlačítko v telefonu

enum class GlassesState { NOT_REGISTERED, REGISTERING, NO_PERMISSION, CONNECTING, READY, ERROR }

/** Obrázek bez závislosti na Androidu: JPEG/PNG bajty. :app převede na Bitmap/InputImage. */
class Photo(val bytes: ByteArray, val timestampMs: Long, val rotationDegrees: Int = 0)

interface PhotoSource {
    val state: StateFlow<GlassesState>
    suspend fun capture(): Photo?                         // fotka na pokyn; null = selhalo
}

// ---------- QR (B) ----------
data class PaymentRequest(
    val iban: String, val bic: String?,
    val amountMinor: Long?,            // haléře; null = částka chybí
    val currency: String,              // výchozí "CZK"
    val recipientName: String?,        // RN – píše ho autor QR, NENÍ ověřený
    val message: String?, val variableSymbol: String?, val constantSymbol: String?,
    val specificSymbol: String?, val dueDate: LocalDate?, val rawPayload: String,
)
sealed interface QrResult {
    data class Found(val request: PaymentRequest) : QrResult
    data object NoQr : QrResult
    data class NotPayment(val raw: String) : QrResult
    data class Invalid(val raw: String, val reason: String) : QrResult
}
object SpaydParser { fun parse(raw: String): QrResult }   // čistý Kotlin, v :core
interface PaymentQrReader { suspend fun read(photo: Photo): QrResult }   // ML Kit implementace v :app

// ---------- Strážce (B) ----------
data class PastPayment(val iban: String, val amountMinor: Long, val date: LocalDate, val name: String?)
interface PaymentHistory { suspend fun paymentsTo(iban: String): List<PastPayment> }
interface ReportedAccounts { suspend fun isReported(iban: String): Boolean }

enum class RiskLevel { KNOWN, NEW_RECIPIENT, UNUSUAL_AMOUNT, REPORTED }
data class RiskAssessment(
    val level: RiskLevel,
    val lastPaid: PastPayment?,        // pro „Tomuto účtu platíte každý měsíc / platila jste v říjnu“
    val typicalAmountMinor: Long?,     // medián minulých plateb
    val paidMonthly: Boolean,
)
class Guardian(history: PaymentHistory, reported: ReportedAccounts) {
    suspend fun assess(req: PaymentRequest): RiskAssessment
    // REPORTED > UNUSUAL_AMOUNT (> 3× medián) > NEW_RECIPIENT (žádná historie) > KNOWN
}

// ---------- hlas (C) ----------
enum class Tone { LISTENING, GOT_IT, WARNING, SUCCESS, ERROR }
enum class Intent { YES, NO, REPEAT, DETAILS, CANCEL, UNCLEAR, TIMEOUT }
interface VoiceIO {
    suspend fun tone(t: Tone)
    suspend fun speak(text: String, slow: Boolean = false)   // vrátí se po dořečení; slow = varování
    suspend fun listen(timeoutMs: Long = 6_000): Intent
    fun stop()                                               // přerušení ťuknutím
}

// ---------- banka (D) ----------
sealed interface PaymentResult {
    data class Paid(val transactionId: String) : PaymentResult
    data class Rejected(val reason: String) : PaymentResult
}
interface Bank { suspend fun pay(request: PaymentRequest): PaymentResult }

// ---------- texty (D, sdílené) ----------
fun amountForSpeech(amountMinor: Long, currency: String): String  // 124900 → "tisíc dvě stě čtyřicet devět korun"
                                                                   // správně skloňovat koruna/koruny/korun
```

### Fake data a fakes (`cz.druheoci.core.fake`)
- `DemoData`: přesně tyto scénáře, ať všichni testují totéž:
  - **O2 (složenka):** IBAN `CZ…` (B vygeneruje validní), 1 249,00 Kč, VS 2611, placeno měsíčně posledních 12 měsíců → `KNOWN`.
  - **Parkování (podvržený):** jiný validní IBAN, 80,00 Kč, RN „Parkování Praha“, je na seznamu nahlášených → `REPORTED`.
  - **Řemeslník:** nový IBAN, 3 500,00 Kč → `NEW_RECIPIENT`.
  - **Elektřina, neobvyklá částka:** historie kolem 1 200 Kč, QR na 12 000 Kč → `UNUSUAL_AMOUNT`.
- `FakePhotoSource` (vrací PNG z `app/src/main/assets/samples/`), `FakePaymentQrReader`,
  `FakePaymentHistory`, `FakeReportedAccounts`, `ConsoleVoiceIO` (`listen` vrátí `YES` po 1 s),
  `FakeBank` (800 ms → `Paid("FAKE-…")`, nad 10 000 Kč → `Rejected("Překročen limit")`), `ButtonTrigger`.

**Pravidla kontraktu:** změnu v `:core` ohlásit v týmovém chatu, udělat samostatným commitem
a hned opravit fakes. `:core` nesmí záviset na Androidu, DAT, ML Kit ani ničem síťovém.

## Práce podle lidí

### A – brýle a spouštěč (`app/.../glasses/`)
- Manifest: `BLUETOOTH`, `BLUETOOTH_CONNECT`, `INTERNET`, `CAMERA` (mock), application ID placeholdery
  `"0"` (dev režim), intent filter `VIEW` + `DEFAULT` + `BROWSABLE` se schématem `druheoci://`
  pro návrat z Meta AI.
- `DatPhotoSource`:
  1. `Wearables.initialize(context)` v `Application.onCreate`.
  2. `startRegistration(activity)` a sledovat `registrationState` a `devices`.
  3. Oprávnění kamery přes `checkPermissionStatus` / `RequestPermissionContract` (přes Meta AI).
  4. `createSession(AutoDeviceSelector())`, kameru až po `STARTED`.
  5. **Fotka na pokyn** (capture photo). Stream jen pro debug náhled.
- `MediaSessionTrigger`: zachytit ťuknutí na brýle (play/pause). **Ověřit ve středu**, jestli ho
  nezachytí Meta AI. Pokud ano, `ButtonTrigger` a velké tlačítko na obrazovce.
- `MockPhotoSource` přes `mwdat-mockdevice` (kamera telefonu) pro ostatní a pro odpověď
  „funguje i bez brýlí“.
- Změřit a zapsat sem: rozlišení fotky, latenci fotky, max. vzdálenost pro QR velikosti 8 cm.

### B – SPAYD, Strážce, data, rekvizity (`:core`)
- `SpaydParser`: `SPD*1.0*ACC:CZ…+BIC*AM:1249.00*CC:CZK*RN:O2*MSG:…*X-VS:2611*DT:20261130`.
  Klíče `KEY:VALUE` oddělené `*`, libovolné pořadí, `%2A` = `*`, povinné `SPD`, verze a `ACC`,
  IBAN ověřit mod 97, `AM` → haléře bez `Double`, neznámé klíče ignorovat. ≥ 10 testů včetně chyb.
- `Guardian` + testy pro všechny čtyři úrovně a hraniční případy.
- `DemoData` + vygenerované QR PNG do `assets/samples/` + **tisk** (QR ≥ 8 cm), nálepka na kartonový
  „parkovací automat“, vytištěná složenka O2 (fiktivní layout, bez loga O2).

### C – hlas a dialog (`app/.../voice/`)
- **Nejdřív (středa):** brýle spárované jako BT headset, `AudioManager.setCommunicationDevice(SCO)`
  (API 31+) / `startBluetoothSco()`, pak ověřit, že `SpeechRecognizer` slyší mikrofon brýlí.
  Manifest: `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`. Výsledek zapsat sem.
- SCO navázat **jednou při ťuknutí na celou relaci**, ne pro každou větu (přepnutí trvá 0,5–1,5 s
  a usekne začátek řeči). Před každou větou 300 ms ticha.
- `AndroidVoiceIO`: TTS `cs-CZ`, rychlost 0,85, varování 0,75. `speak` čeká na `onDone`.
  STT `cs-CZ`, `EXTRA_PREFER_OFFLINE`.
- Intenty lokálně z klíčových slov (normalizovat diakritiku a velikost písmen):
  YES „ano, jo, zaplatit, potvrzuji“ · NO „ne, nechci, nezaplatit“ · CANCEL „zrušit, stop“ ·
  REPEAT „zopakuj, znovu, cože“ · DETAILS „podrobnosti, kdo to je, víc“. NO a CANCEL mají přednost před YES.
- Tóny: krátké, odlišitelné, WARNING výrazně jiný. Zdroj zvuků jen vlastní nebo CC0.
- Měřit latenci od ťuknutí k první větě. Cíl: tón „mám to“ do 300 ms od nalezení QR.

### D – aplikace, biometrie, demo, pitch (`app/.../flow`, `ui`, `bank`, `demo`)
- `AppContainer` s přepínači Fake / Mock / Real pro každé rozhraní (debug menu).
- `PaymentFlowViewModel` podle stavového automatu + testy nad fakes.
- `BiometricPrompt` `BIOMETRIC_STRONG`, titulek „Zaplatit 1 249,00 Kč“, popis „O2 · účet končící 5399“.
  Když aplikace není v popředí, celoobrazovková notifikace s vibrací.
- Aplikace běží v popředí s `FLAG_KEEP_SCREEN_ON`. **Bez foreground service.**
- `DemoMode`: velká obrazovka s živými titulky („Druhé oči: …“ / „Marie: …“) pro zrcadlení
  na projektor, TTS volitelně i do reproduktoru telefonu nebo sálu.
- Ve čtvrtek večer **natočit záložní video** celého průchodu A + B.
- Stretch: `CsasAccountData` (ČS sandbox, viz níže).

### Texty (`strings.xml`, česky, krátké věty, číslovky slovy)
- Start: „Poslouchám.“
- KNOWN: „Platba {částka} pro {RN}. Tomuto účtu platíte každý měsíc. Zaplatit?“ (nebo „…platila jste {měsíc}.“)
- NEW_RECIPIENT: „Platba {částka} na účet, kterému jste ještě neplatila, končí {4 číslice}. Zaplatit?“
- UNUSUAL_AMOUNT: „Pozor, obvykle platíte kolem {typická}, tohle je {částka}. Opravdu zaplatit?“
- REPORTED (pomalu, po varovném tónu): „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit.“
- Biometrie: „Přiložte prst k telefonu. Uvidíte tam stejnou částku.“
- Hotovo: „Zaplaceno. Najdete to v Georgi.“ · Zrušeno: „Platba zrušena.“
- Chyby: „QR kód nevidím. Podržte papír blíž, asi na délku dlaně.“ · „Tohle není platební QR kód.“ ·
  „QR kód neobsahuje částku. Zaplaťte prosím v Georgi.“ · „Brýle se odpojily, pokračuji v telefonu.“ ·
  „Banka platbu odmítla: {důvod}.“
- **Strážce nikdy netvrdí, komu účet patří.** Říká jen fakta z historie a ze seznamu nahlášených účtů.

## ČS sandbox (stretch, D)

- Accounts API v3 sandbox: `https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v3/accounts`
  (`/my/accounts`, `/my/accounts/{id}/balance`, `/my/accounts/{id}/transactions`).
- Sandbox IDP (OAuth2): `https://webapi.developers.erstegroup.com/api/csas/sandbox/v1/sandbox-idp` (`/auth`, `/token`).
- Hlavička s klíčem: `WEB-API-key` (ověřeno). Sandbox vrací jen statická data.
- Token získat **jednou** přes curl, OAuth redirect v aplikaci nedělat. Klíč a token jen
  v `local.properties` → `BuildConfig`. `local.properties` je v `.gitignore`.

## Pravidla pro Claude Code

- Pracuj jen v balíčku nebo modulu svého vlastníka. `:core` měň jen na výslovný pokyn.
- Před psaním DAT kódu načti dokumentaci z pluginu `mwdat-android`. Nevymýšlej signatury.
- Peníze vždy `Long` v haléřích, nikdy `Double`/`Float`.
- Žádné skutečné platby, žádné ukládání fotek ani platebních údajů. Logovat jen poslední 4 číslice IBAN.
- Žádná data o účtu ani transakcích do LLM nebo jiné externí služby.
- Coroutines přes `viewModelScope` / `lifecycleScope`, žádné `GlobalScope`. Obraz zpracovávat na `Dispatchers.Default`.
- Po každé změně musí projít `./gradlew :core:test` a `./gradlew assembleDebug`.
- Commity malé, s prefixem: `core: …`, `glasses: …`, `voice: …`, `app: …`, `demo: …`.
- Po feature freeze (pátek 12:00) jen opravy chyb nalezených při zkouškách dema.

## Příkazy

```bash
./gradlew :core:test            # rychlé JVM testy (SPAYD, Strážce, texty)
./gradlew assembleDebug
./gradlew installDebug          # do telefonu přes USB
adb logcat -s DruheOci DAT      # logy (tag aplikace = "DruheOci")
```
