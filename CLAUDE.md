# Druhé oči – hlasový bankovní strážce přes Meta brýle

Android aplikace pro hackathon České spořitelny. Uživatel ťukne na brýle a podívá se na QR Platbu
(SPAYD). Aplikace ověří příjemce podle historie plateb (Strážce) a česky to řekne do ucha.
Uživatel řekne „ano“ a podepíše otiskem prstu v telefonu. Podvržený QR kód Strážce zastaví.

Produktový kontext, persona, demo a pitch jsou v `BRIEF.md`. **Při rozhodování o rozsahu platí BRIEF.**
Jak projekt spustit je v `README.md`.

**Je to hackathonový prototyp. Nikdy se neplatí skutečné peníze, banka je vždy falešná.**

## Milníky

| # | Milník | Vlastník | Termín | Stav |
|---|--------|----------|--------|------|
| M0 | Kontrakt `:core` + fakes commitnuté, projekt se builduje | B + D | St dopoledne | ✅ `:core` hotový, 32 JVM testů |
| M1 | Brýle v dev režimu, registrace aplikace, test ťuknutí | A | St | ✅ registrace a připojení na Pixelu 10 (St 25. 11.); ťuknutí neověřeno |
| M1b | SpeechRecognizer poslouchá mikrofon brýlí (SCO) | C | St | kód hotový (`AndroidVoiceIO`), ověřit |
| M2 | **Fotka z brýlí se zobrazí v aplikaci** (go/no-go) | A | Čt večer | ✅ St 25. 11.: fotka z brýlí → QR O2 → hlas → otisk → „Zaplaceno“ (FakeBank) – **GO** |
| M3 | Fotka s QR → SPAYD → Strážce → text v aplikaci | B | Čt | ✅ v režimu Vzorový obrázek |
| M4 | Dialog scény A hlasem přes brýle | C | Čt | |
| M5 | Celý tok: ťuknutí → hlas → otisk → „Zaplaceno“; scéna B varuje | D | Čt večer | ✅ logika v `PaymentFlow` (testy), ověřit na telefonu |
| M6 | Demo režim: titulky na projektoru, záložní video | D | Čt večer | |
| — | **Feature freeze** | všichni | Pá 12:00 | |

Stretch (jen po M5, jen když vše ostatní drží): ČS sandbox „Kolik mám na účtu“, Claude pro faktury bez QR.

**Go/no-go:** pokud M2 nejde do čtvrtka večer, projekt se vrací k plánu Nova.

**Dnes:** někdo z týmu založí organizaci ve **Wearables Developer Center** (wearables.developer.meta.com)
a požádá o capability **Inputs** a **Voice Invocations** (viz Zjištění z dokumentace DAT).
Bez toho fungují jen věci dostupné v Developer Mode.

## Prostředí

- Android 10+ (`minSdk 29`), `compileSdk`/`targetSdk 36`, Kotlin 2.2.21, AGP 8.11.1, JDK 17+
  (verze podle oficiálního vzoru `samples/CameraAccess`), Gradle wrapper 8.14.3.
- Jetpack Compose (BOM 2026.05.01), Coroutines/Flow. Bez DI frameworku, ruční wiring v `MainViewModel`.
- Meta Wearables DAT **1.1.0** (Maven Central, `com.meta.wearable`): `mwdat-core`, `mwdat-camera`,
  `mwdat-mockdevice`. **Bez `mwdat-display`.** Experimentální `mwdat-inputs`, `mwdat-speech` zatím nepřidáváme.
- Dokumentace DAT: oficiální repo `github.com/facebook/meta-wearables-dat-android` (README, CHANGELOG,
  `samples/CameraAccess`, skills v `plugins/mwdat-android/skills/*/SKILL.md`). Plugin pro Claude Code:
  ```
  claude plugin marketplace add meta/meta-wearables-dat-android
  claude plugin install mwdat-android@mwdat-android-marketplace
  ```
  **Signatury DAT API ber z pluginu nebo ukázky, ne z paměti.**
- ML Kit barcode-scanning v **bundled** variantě (`com.google.mlkit:barcode-scanning:17.3.0`), offline.
- Telefon předem: nainstalovaný český TTS hlas, stažený offline model pro rozpoznávání češtiny,
  vypnuté automatické aktualizace (Meta AI, firmware).

### Příprava brýlí (jednou)
1. Meta AI: přihlásit se a spárovat brýle.
2. Firmware: Zařízení → brýle → ⚙ → Obecné → O zařízení → Verze, porovnat se stránkou *Version Dependencies*.
3. Developer Mode: Meta AI → Nastavení → Informace o aplikaci → 5× klepnout na verzi → přepínač (je potřeba internet).

## Architektura

Dva moduly. Hodnotu dělají rozhraní a fakes, ne počet modulů.

```
:core   čistý Kotlin (JVM), bez Androidu – balíček cz.druheoci.core
        Contracts.kt        kontrakt (rozhraní + datové třídy)
        PaymentFlow.kt      celý tok platby, FlowState, CaptionLine (titulky)
        SpaydParser.kt      QR Platba → PaymentRequest (+ build() pro generování QR)
        Guardian.kt         Strážce (pravidla nad historií)
        Phrases.kt          všechny české věty
        Czech.kt            číslovky slovy, skloňování, „v říjnu“, částka pro displej
        IntentClassifier.kt přepis řeči → VoiceIntent (klíčová slova, bez sítě)
        Iban.kt             validace mod 97, last4, sestavení CZ IBAN
        fake/DemoData.kt    4 demo scénáře, historie, nahlášené účty
        fake/Fakes.kt       ButtonTrigger, FakePhotoSource, FakePaymentQrReader, FakePaymentHistory,
                            FakeReportedAccounts, ConsoleVoiceIO, FakeAuthorizer, FakeBank
:app    Android – balíček cz.druheoci
        glasses/  DatGlasses (DAT session, fotka, ťuknutí), MockGlasses (MockDeviceKit)   (A)
        qr/       MlKitPaymentQrReader                                                     (B)
        voice/    AndroidVoiceIO (TTS, SpeechRecognizer, Bluetooth SCO, tóny)              (C)
        bank/     BiometricAuthorizer                                                      (D)
        flow/     MainViewModel (wiring, CameraMode, Settings)                             (D)
        ui/       Compose obrazovka, nastavení, demo režim                                 (D)
        MainActivity (FragmentActivity kvůli biometrii), DruheOciApp
tools/make_qr.py   QR PNG demo scénářů → app/src/main/assets/samples/
```

`:core` se mění jen dohodou (viz pravidla kontraktu).

### Tok (`PaymentFlow.run()`)

```
Trigger.taps ─► VoiceIO.tone(LISTENING) + speak("Poslouchám.")
            ─► PhotoSource.capture() (timeout 8 s) ─► PaymentQrReader.read() ─► PaymentRequest
            ─► tone(GOT_IT) ─► (bez částky → Failed) ─► Guardian.assess(request) ─► RiskAssessment
               ├─ REPORTED ─► tone(WARNING) + varování pomalu ─► Warned (platba se nenabídne)
               └─ jinak     ─► speak(Phrases.question) ─► listen() || tlačítko (vyhraje dřív)
                              ─► YES ─► speak("Platba … Přiložte prst…") ─► Authorizer.authorize()
                              ─► OK  ─► Bank.pay() ─► tone(SUCCESS) + "Zaplaceno. Najdete to v Georgi."
```

### Stavy (`FlowState` v `:core`)

`Idle → Listening → Capturing → Assessed(req, risk) → Asking(req, risk, buttonsOnly)
→ AwaitingBiometric → Paying → Done | Warned | Cancelled | Failed(message)`

- Start **jen** ťuknutím nebo tlačítkem (`Trigger`), nikdy průběžné skenování.
- Ťuknutí během interakce = stop (`MainViewModel.onTap` → `PaymentFlow.stop()` → `Idle`).
- `REPEAT` zopakuje otázku, `DETAILS` přidá podrobnosti, `UNCLEAR/TIMEOUT` → jednou
  „Řekněte prosím jen ano, nebo ne.“, podruhé `Asking(buttonsOnly = true)` a rozhodují tlačítka.
- Tlačítka Ano/Ne (`PaymentFlow.answer`) fungují vždy, i během poslechu.
- `Warned` (nahlášený účet) nikdy nevede k platbě.
- **Platba nikdy neproběhne bez `Authorizer.authorize() == true`.**
- Každá hláška se zapisuje do `captions` (titulky pro demo režim).

## Kontrakt (`:core/Contracts.kt`, balíček `cz.druheoci.core`)

```kotlin
// ---------- spouštěč a brýle (A) ----------
interface Trigger { val taps: Flow<Unit> }
enum class GlassesState { NOT_REGISTERED, REGISTERING, NO_PERMISSION, CONNECTING, READY, ERROR }
class Photo(val bytes: ByteArray, val timestampMs: Long, val rotationDegrees: Int = 0)  // JPEG/PNG/HEIC bajty
interface PhotoSource {
    val state: StateFlow<GlassesState>
    suspend fun capture(): Photo?                       // fotka na pokyn; null = selhalo
}

// ---------- QR Platba (B) ----------
data class PaymentRequest(
    val iban: String, val bic: String? = null,
    val amountMinor: Long?,                             // haléře; null = částka chybí
    val currency: String = "CZK",
    val recipientName: String? = null,                  // RN – píše ho autor QR, NENÍ ověřený
    val message: String? = null, val variableSymbol: String? = null, val constantSymbol: String? = null,
    val specificSymbol: String? = null, val dueDate: LocalDate? = null, val rawPayload: String = "",
)
sealed interface QrResult { Found(request) | NoQr | NotPayment(raw) | Invalid(raw, reason) }
interface PaymentQrReader { suspend fun read(photo: Photo): QrResult }

// ---------- Strážce (B) ----------
data class PastPayment(val iban: String, val amountMinor: Long, val date: LocalDate, val name: String? = null)
interface PaymentHistory { suspend fun paymentsTo(iban: String): List<PastPayment> }
interface ReportedAccounts { suspend fun isReported(iban: String): Boolean }
enum class RiskLevel { KNOWN, NEW_RECIPIENT, UNUSUAL_AMOUNT, REPORTED }
data class RiskAssessment(val level: RiskLevel, val lastPaid: PastPayment?, val typicalAmountMinor: Long?, val paidMonthly: Boolean)
// Guardian(history, reported, today): REPORTED > UNUSUAL_AMOUNT (> 3× medián) > NEW_RECIPIENT > KNOWN
// paidMonthly = aspoň 3 různé měsíce a poslední platba ne starší než 45 dní

// ---------- hlas (C) ----------
enum class Tone { LISTENING, GOT_IT, WARNING, SUCCESS, ERROR }
enum class VoiceIntent { YES, NO, REPEAT, DETAILS, CANCEL, UNCLEAR, TIMEOUT }   // ne „Intent“ (koliduje s Androidem)
data class Heard(val intent: VoiceIntent, val text: String? = null)            // text = pro titulky
interface VoiceIO {
    suspend fun tone(tone: Tone)
    suspend fun speak(text: String, slow: Boolean = false)    // vrátí se po dořečení
    suspend fun listen(timeoutMs: Long = 6_000): Heard
    fun stop()
}

// ---------- autorizace a banka (D) ----------
interface Authorizer { suspend fun authorize(request: PaymentRequest): Boolean }   // otisk prstu
sealed interface PaymentResult { Paid(transactionId) | Rejected(reason) }
interface Bank { suspend fun pay(request: PaymentRequest): PaymentResult }

// ---------- uživatel ----------
data class UserProfile(val name: String = "Marie", val feminine: Boolean = true, val trustedContactDative: String? = "Lence")
```

### Demo data (`fake/DemoData.kt`) – všichni testují totéž

Čísla účtů jsou smyšlená (validní mod 97), nepatří žádné firmě.

| Scénář | IBAN | Částka | Historie | Úroveň |
|---|---|---|---|---|
| `O2` (složenka) | `CZ0708000000001234567890` | 1 249,00 Kč, VS 2611 | měsíčně 12 měsíců | `KNOWN` |
| `PARKING_SCAM` | `CZ7920100000002900112233` | 80,00 Kč, RN „Parkování Praha“ | žádná, **nahlášený** | `REPORTED` |
| `HANDYMAN` | `CZ3601000000194455667788` | 3 500,00 Kč | žádná | `NEW_RECIPIENT` |
| `ENERGY_UNUSUAL` | `CZ9603000000007788990011` | 12 000,00 Kč | kolem 1 200 Kč měsíčně | `UNUSUAL_AMOUNT` |

QR PNG jsou v `app/src/main/assets/samples/<SCÉNÁŘ>.png` (generuje `tools/make_qr.py`).
`FakeBank` platí do 50 000 Kč, nad limit vrací `Rejected("Překročen denní limit")`.

**Pravidla kontraktu:** změnu v `:core` ohlásit v týmovém chatu, udělat samostatným commitem
a hned opravit fakes a testy. `:core` nesmí záviset na Androidu, DAT, ML Kit ani ničem síťovém.

## Režimy aplikace (`flow/MainViewModel`)

`Settings(camera, scenario, realQrReader, voice, biometric, demoMode)`, mění se v UI.

| `CameraMode` | Zdroj fotky | K čemu |
|---|---|---|
| `PHONE_SAMPLE` | PNG zvoleného scénáře z assets (`FakePhotoSource`) | vývoj bez brýlí, ML Kit čte skutečný QR |
| `MOCK_GLASSES` | `DatGlasses` nad MockDeviceKit, fotka = PNG scénáře | ověření celé DAT cesty bez hardwaru |
| `GLASSES` | `DatGlasses` se skutečnými brýlemi | demo |

`realQrReader = false` → `FakePaymentQrReader` vrací rovnou scénář (když ML Kit zlobí).
`voice = false` → `ConsoleVoiceIO` (ticho, odpovídá se tlačítky). `biometric = false` → `FakeAuthorizer`.
Banka je vždy `FakeBank`.

## Skutečné DAT 1.1.0 API (ověřeno proti oficiální ukázce, build prochází)

```kotlin
// inicializace – v MainActivity po udělení BLUETOOTH_CONNECT (jako CameraAccess)
Wearables.initialize(context)
Wearables.startRegistration(activity)              // otevře Meta AI, návrat přes druheoci://
Wearables.registrationState                         // RegistrationState.REGISTERED / REGISTERING / …
Wearables.checkPermissionStatus(Permission.CAMERA)  // suspend, DatResult<PermissionStatus>
registerForActivityResult(Wearables.RequestPermissionContract())   // povolení kamery přes Meta AI

Wearables.createSession(AutoDeviceSelector()).fold(onSuccess = { session -> … }, onFailure = { e, _ -> … })
session.state      // DeviceSessionState: IDLE, STARTING, STARTED, PAUSED, STOPPING, STOPPED (terminální)
session.errors
session.start()    // fire-and-forget; capability přidávat AŽ při STARTED (jinak SESSION_IDLE)
session.resume() / pause() / stop()

session.addCamera(StreamConfiguration(videoQuality = VideoQuality.MEDIUM, frameRate = 15))
camera.stream.start(); camera.stream.state  // StreamState: STOPPED, STARTING, STARTED, STREAMING, PAUSED, STOPPING, CLOSED
camera.stream.capturePhoto()                 // jen při aktivním streamu; PhotoData.Bitmap | PhotoData.HEIC
camera.stop(); session.removeCamera()        // Camera/Stream po stop() nejde restartovat

// MockDeviceKit
MockDeviceKit.getInstance(ctx).enable(MockDeviceKitConfig(initiallyRegistered = true))
kit.pairGlasses(GlassesModel.RAYBAN_META) → device.powerOn(); unfold(); don()
device.services.camera.setCapturedImage(uri)   // obrázek vrácený při capturePhoto()
```

| `VideoQuality` | Rozlišení streamu |
|---|---|
| `HIGH` | 720 × 1280 |
| `MEDIUM` | 504 × 896 |
| `LOW` | 360 × 640 |

Frame rate: 2, 7, 15, 24, 30 fps. Nižší rozlišení a fps = lepší kvalita snímku přes Bluetooth.

Manifest: `APPLICATION_ID` a `CLIENT_TOKEN` přes placeholdery `"0"` (Developer Mode), `ANALYTICS_OPT_OUT = true`
(soukromí – argument pro porotu), intent filter `VIEW` + `DEFAULT` + `BROWSABLE` se schématem `druheoci`.

## Zjištění z dokumentace DAT

- **Ťuknutí:** jedno ťuknutí na dotykovou plochu brýlí **pozastaví session/stream** (`PAUSED`).
  `DatGlasses` to bere jako spouštěč: přechod `STARTED → PAUSED` (nebo `STREAMING → PAUSED`) = ťuknutí,
  hned volá `session.resume()`, debounce 1 s. **EXPERIMENT – ověřit na skutečných brýlích (M1).**
  Záloha: velké tlačítko v telefonu (`ButtonTrigger`).
- **Inputs** (experimentální, `mwdat-inputs`): `session.addInputs(InputsConfiguration())` → `InputEvent.Capture`
  (tlačítko spouště), `Select`, `Nav`, `Button`… Spolehlivý spouštěč, ale **musí být povolen pro aplikaci
  ve Wearables Developer Center** (`InputsError.PERMISSION_DENIED` jinak). Zatím nepoužito.
- **Speech** (experimentální, `mwdat-speech`): rozpoznávání řeči přímo na brýlích, `Permission.MICROPHONE`,
  povolení v Developer Center. **Čeština neověřena.** Alternativa k SCO + SpeechRecognizer, pokud M1b selže.
- **Voice Invocations** (experimentální): „Hey Meta, start Druhé oči“ spustí aplikaci
  (`Wearables.startVoiceInvocationsStream`, `isVoiceInvocationsIntent`). Vyžaduje registraci aplikace,
  schválení a nastavení vysloveného názvu v Developer Center.
- **Stream chyby:** `StreamError.THERMAL_HOT`, `BATTERY_LOW`, `HINGE_CLOSED` (složené/sundané brýle),
  `PEAK_POWER_LIMIT` → přehřátí a baterie jsou reálné, proto stream jen na pokyn a po 20 s nečinnosti stop.
- **Standalone fotka** `camera.photo` (experimentální): vyšší kvalita (`PhotoResolution.FULL`), vlastní
  životní cyklus, soupeří se streamem o kameru. Použít, pokud fotka ze streamu nepřečte QR.
- Experimentální funkce lze používat ve vývoji a betě, ne v produkčním release kanálu.
- `createSession` vrací `DeviceSessionError.NOT_REGISTERED`, když aplikace není zaregistrovaná – nejdřív
  počkat na `RegistrationState.REGISTERED`.

## Práce podle lidí

### A – brýle a spouštěč (`app/.../glasses/`)
- `DatGlasses : PhotoSource, Trigger` – registrace, oprávnění, session, fotka na pokyn
  (stream se spustí při `capture()`, zastaví po 20 s nečinnosti), ťuknutí z pauzy. Hotovo, **ověřit na brýlích**.
- `MockGlasses` – MockDeviceKit, fotka = PNG scénáře.
- Úkoly: M1 a M2 na skutečných brýlích; zjistit, jestli ťuknutí opravdu chodí jako `PAUSED`;
  změřit a zapsat sem rozlišení fotky, latenci fotky a max. vzdálenost pro QR 8 cm.
  Pokud fotka ze streamu nestačí, přepnout na `camera.photo`. Založit organizaci v Developer Center (Inputs).

### B – SPAYD, Strážce, data, rekvizity (`:core`, `qr/`, `tools/`)
- `SpaydParser`, `Guardian`, `DemoData` + testy hotové. `MlKitPaymentQrReader` hotový.
- Úkoly: QR z fotek z brýlí (přidat fotky do `assets/samples/` a testovat), tisk rekvizit
  (QR ≥ 8 cm, nálepka na kartonový parkovací automat, fiktivní složenka O2 bez loga).

### C – hlas a dialog (`app/.../voice/`)
- `AndroidVoiceIO` hotový: TTS `cs-CZ` (0,85, varování 0,75, 300 ms ticha před větou), SpeechRecognizer
  `cs-CZ` s `EXTRA_PREFER_OFFLINE`, 5 hypotéz → `IntentClassifier`, tóny přes `ToneGenerator`.
  `beginInteraction()` přepne komunikační zařízení na Bluetooth SCO (API 31+: `setCommunicationDevice`),
  `endInteraction()` ho vrátí – volá `MainViewModel.onTap`.
- Úkoly: **M1b ověřit dnes** (stav ukazuje `voiceStatus`), doladit tóny, měřit latenci,
  ladit věty v `Phrases` s 1–3 seniory.

### D – aplikace, biometrie, demo, pitch (`flow/`, `ui/`, `bank/`)
- `MainViewModel` (wiring, režimy), `BiometricAuthorizer` (titulek „Zaplatit 1 249,00 Kč“, podtitul
  „O2 · účet končící 7890“, upozornění, že jméno z QR banka neověřuje).
- Úkoly: UI a demo režim s titulky (`PaymentFlow.captions`), M5 na telefonu, záložní video ve čtvrtek večer.
- Stretch: `CsasAccountData` (ČS sandbox, viz níže).

### Texty
Všechny věty jsou v `core/Phrases.kt` (testované). Částky slovy přes `Czech.amount`, čísla účtů po číslicích.
**Strážce nikdy netvrdí, komu účet patří.** Říká jen fakta z historie a ze seznamu nahlášených účtů
(test `varovani nikdy netvrdi komu ucet patri`).

## ČS sandbox (stretch, D)

- Accounts API v3 sandbox: `https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v3/accounts`
  (`/my/accounts`, `/my/accounts/{id}/balance`, `/my/accounts/{id}/transactions`).
- Sandbox IDP (OAuth2): `https://webapi.developers.erstegroup.com/api/csas/sandbox/v1/sandbox-idp` (`/auth`, `/token`).
- Hlavička s klíčem: `WEB-API-key` (ověřeno). Sandbox vrací jen statická data.
- Token získat **jednou** přes curl, OAuth redirect v aplikaci nedělat. Klíč a token jen
  v `local.properties` → `BuildConfig`. `local.properties` je v `.gitignore`.

## Pravidla pro Claude Code

- Pracuj jen v balíčku nebo modulu svého vlastníka. `:core` měň jen na výslovný pokyn.
- Před psaním DAT kódu načti dokumentaci z pluginu `mwdat-android` nebo ukázky. Nevymýšlej signatury.
- Peníze vždy `Long` v haléřích, nikdy `Double`/`Float`.
- Žádné skutečné platby, žádné ukládání fotek ani platebních údajů. Logovat jen poslední 4 číslice IBAN.
- Žádná data o účtu ani transakcích do LLM nebo jiné externí služby.
- Coroutines přes `viewModelScope` / `lifecycleScope`, žádné `GlobalScope`. Obraz zpracovávat na `Dispatchers.Default`.
- Po každé změně musí projít `./gradlew :core:test` a `./gradlew assembleDebug`.
- Commity malé, s prefixem: `core: …`, `glasses: …`, `voice: …`, `app: …`, `demo: …`.
- Po feature freeze (pátek 12:00) jen opravy chyb nalezených při zkouškách dema.

## Příkazy

```bash
./gradlew :core:test            # rychlé JVM testy (SPAYD, Strážce, věty, záměry, tok platby)
./gradlew assembleDebug
./gradlew installDebug          # do telefonu přes USB
python3 tools/make_qr.py        # QR PNG demo scénářů (po :core:test, který zapíše core/build/payloads.txt)
adb logcat -s DruheOci          # logy aplikace
```
