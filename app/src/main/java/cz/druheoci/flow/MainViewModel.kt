package cz.druheoci.flow

import android.app.Application
import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import cz.druheoci.BuildConfig
import cz.druheoci.bank.AppActions
import cz.druheoci.bank.BiometricAuthorizer
import cz.druheoci.bank.RuntimeReportedAccounts
import cz.druheoci.bank.csas.CsasAccountData
import cz.druheoci.bank.csas.CsasBank
import cz.druheoci.bank.csas.CsasSession
import cz.druheoci.bank.csas.CsasAtmFinder
import cz.druheoci.bank.csas.CsasTransparentAccounts
import cz.druheoci.bank.csas.DeviceLocation
import cz.druheoci.core.AtmFinder
import cz.druheoci.core.VerifiedAccounts
import cz.druheoci.core.fake.FakeAtmFinder
import cz.druheoci.core.fake.FakeVerifiedAccounts
import cz.druheoci.camera.PhoneCameraPhotoSource
import cz.druheoci.core.AccountData
import cz.druheoci.core.Authorizer
import cz.druheoci.core.FlowState
import cz.druheoci.core.Guardian
import cz.druheoci.core.PaymentFlow
import cz.druheoci.core.PaymentQrReader
import cz.druheoci.core.Phrases
import cz.druheoci.core.PhotoSource
import cz.druheoci.core.Timing
import cz.druheoci.core.UserProfile
import cz.druheoci.core.VoiceIO
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.ButtonTrigger
import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.glasses.DatGlasses
import cz.druheoci.glasses.MockGlasses
import cz.druheoci.qr.MlKitPaymentQrReader
import cz.druheoci.voice.AndroidVoiceIO
import cz.druheoci.voice.ListenState
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import cz.druheoci.history.HistoryStore
import cz.druheoci.profile.FamilyAlerts
import cz.druheoci.profile.Profile
import cz.druheoci.profile.ProfileStore
import cz.druheoci.core.Czech
import cz.druheoci.core.Heard
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.Tone
import android.content.Intent
import java.time.LocalDateTime
import java.lang.ref.WeakReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CameraMode(val label: String) {
  PHONE_SAMPLE("Vzorový obrázek"),
  PHONE_CAMERA("Kamera telefonu"),
  MOCK_GLASSES("Simulované brýle"),
  GLASSES("Skutečné brýle"),
}

data class Settings(
    /** Experimentální mikrofon brýlí (SCO). Výchozí: mikrofon telefonu, zvuk do brýlí v plné kvalitě. */
    val glassesMic: Boolean = false,
    val camera: CameraMode = CameraMode.GLASSES,
    val scenario: DemoData.Scenario = DemoData.Scenario.O2,
    /** false = čtečka QR se nepoužije a vrátí rovnou zvolený scénář. */
    val realQrReader: Boolean = true,
    /** Když na fotce není QR, zkusit přečíst text faktury (OCR, offline). */
    val readInvoices: Boolean = true,
    val voice: Boolean = true,
    val biometric: Boolean = true,
    val demoMode: Boolean = false,
    /** Telefon blízké osoby. Prázdné = v demu se nevolá, jen se ukáže „Volám Lence…“. */
    val contactPhone: String = "",
    /** Platba přes ČS Payments API (sandbox) – jen když je účet Spořitelny připojený; jinak falešná banka. */
    val payViaCsas: Boolean = true,
    /** Malé platby známým příjemcům jen hlasem do tohoto limitu (Kč). 0 = vždy otisk. */
    val voiceOnlyLimitKc: Int = 0,
    /** Ranní přehled při prvním připojení brýlí za den. */
    val morningBriefing: Boolean = true,
    /** Hlas ElevenLabs online pro věty bez nahrávky. Jen s demo účtem (CloudVoicePolicy), jinak místní hlas. */
    val cloudVoice: Boolean = true,
)

/**
 * Ruční wiring (AppContainer) + držení toku platby. Při změně nastavení se tok sestaví znovu,
 * ale historie plateb a nahlášené účty jsou sdílené (dvojí platba funguje napříč interakcemi).
 * Banka: falešná, nebo po připojení účtu ČS Payments API (sandbox) s pádem na falešnou.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
  private val settingsPrefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
  private val _settings =
      MutableStateFlow(
          Settings(
              camera = runCatching { CameraMode.valueOf(settingsPrefs.getString("camera", null)!!) }.getOrDefault(CameraMode.GLASSES),
              scenario =
                  runCatching { DemoData.Scenario.valueOf(settingsPrefs.getString("scenario", null)!!) }
                      .getOrDefault(DemoData.Scenario.O2),
              glassesMic = settingsPrefs.getBoolean("glassesMic", false),
              voiceOnlyLimitKc = settingsPrefs.getInt("voiceOnlyLimitKc", 0),
              morningBriefing = settingsPrefs.getBoolean("morningBriefing", true),
              cloudVoice = settingsPrefs.getBoolean("cloudVoice", true),
              // „Připravit demo“ musí přežít restart procesu (audit #2): bez uložení se po pádu nebo uvolnění
              // paměti vrátí neověřené Payments API ČS a zmizí titulky na projektoru.
              demoMode = settingsPrefs.getBoolean("demoMode", false),
              payViaCsas = settingsPrefs.getBoolean("payViaCsas", true),
          ))
  val settings: StateFlow<Settings> = _settings.asStateFlow()

  /**
   * Pojistka proti pádu: nezachycená výjimka v kterékoli korutině (síť, SDK brýlí, rozpoznávání)
   * se jen zaloguje a aplikace běží dál. Stejný Job jako viewModelScope (zrušení funguje stejně).
   */
  private val safeScope =
      kotlinx.coroutines.CoroutineScope(
          viewModelScope.coroutineContext +
              kotlinx.coroutines.CoroutineExceptionHandler { _, e -> Log.e(TAG, "nezachycená chyba v korutině", e) })

  private var activityRef: WeakReference<FragmentActivity>? = null

  /** Aktivita je na obrazovce (onResume…onPause). Mimo ni = telefon v kapse / zamčený. */
  private val _foreground = MutableStateFlow(false)
  val foreground: StateFlow<Boolean> = _foreground.asStateFlow()

  private val _serviceRunning = MutableStateFlow(false)
  /** Běží služba na pozadí (ťuknutí funguje i se zhasnutým telefonem). */
  val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

  val glasses = DatGlasses(safeScope)

  /** Gesta dotykové plochy brýlí přes AVRCP: 1× / 2× / 3× ťuknutí (ne Spotify). */
  private val mediaClaim by lazy {
    cz.druheoci.glasses.MediaButtonClaim(
        app,
        // Během interakce mediální povely IGNOROVAT: při přepnutí Bluetooth na mikrofon brýlí (SCO)
        // pošlou brýle samy PAUSE a interakce by se sama přerušila (viděno na Pixelu 10 + Ray-Ban Meta).
        // Zastavení ťuknutím dál funguje přes pauzu DAT session.
        onTap = { if (job?.isActive == true) Log.i(TAG, "mediální povel během interakce ignorován") else glasses.externalTap() },
        // Dvojí ťuknutí: brýle nejdřív pošlou pauzu session (= 1× ťuknutí → smart) a až pak NEXT.
        // NEXT krátce po startu interakce = uživatel chtěl dvojí ťuknutí → přepnout na dotaz na banku.
        onDoubleTap = { glassesDoubleTap("NEXT") },
        onTripleTap = { onTripleTap() },
    )
  }
  private val mock = MockGlasses(app)
  /**
   * Kamera telefonu: zapne se opravdu (náhled `PhoneCameraOverlay` nad aplikací), jen s aktivitou na
   * obrazovce. Když fotit nejde (pozadí, oprávnění), řekne to česky – až po poslechu, ať to rozpoznávač neslyší.
   */
  val phoneCamera: PhoneCameraPhotoSource =
      PhoneCameraPhotoSource(app, lifecycleOwner = { activityRef?.get() }, onUnavailable = { reason -> sayCameraUnavailable(reason) })

  private fun sayCameraUnavailable(reason: cz.druheoci.camera.PhoneCameraPolicy.Unavailable) {
    if (!_settings.value.voice) return
    // V režimu brýlí je telefon záloha – když je v kapse, nemluvit o kameře telefonu (mate to).
    if (_settings.value.camera != CameraMode.PHONE_CAMERA) return
    viewModelScope.launch {
      runCatching {
        // Poslech chytrého ťuknutí běží souběžně s fotkou: počkat, až začne a skončí, pak mluvit.
        kotlinx.coroutines.withTimeoutOrNull(1_500) { androidVoice.listenState.first { it != ListenState.IDLE } }
        kotlinx.coroutines.withTimeoutOrNull(8_000) { androidVoice.listenState.first { it == ListenState.IDLE } }
        androidVoice.speak(cz.druheoci.camera.PhoneCameraPolicy.sentence(reason), profile.value.slowSpeech)
      }
    }
  }

  val button = ButtonTrigger()
  private val recordedVoice by lazy {
    cz.druheoci.voice.RecordedVoice(app, BuildConfig.ELEVENLABS_API_KEY, BuildConfig.ELEVENLABS_VOICE_ID, BuildConfig.ELEVENLABS_MODEL)
        .apply {
          cloudAllowed = { cloudVoiceAllowed() }
        }
  }

  private val androidVoice by lazy { AndroidVoiceIO(app).also { it.recorded = recordedVoice } }

  private val _voicePrewarm = MutableStateFlow<String?>(null)
  /** Stav předehřátí hlasu pro Pro vývojáře (null = neběželo). */
  val voicePrewarm: StateFlow<String?> = _voicePrewarm.asStateFlow()

  /**
   * Předehřátí hlasu Jany do cache: texty výuky a odpovědi na typické otázky bance – pro stav teď
   * i po zaplacení složenky O2 (scéna A), protože to se na pódiu změní. Jen když smí online hlas.
   */
  fun prewarmVoice() {
    if (!cloudVoiceAllowed()) {
      _voicePrewarm.value = "Hlas Jany: online vypnutý nebo chybí klíč – předehřátí přeskočeno."
      return
    }
    _voicePrewarm.value = "Hlas Jany: předehřívám…"
    safeScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      val texts = linkedSetOf<String>()
      val p = profile.value
      cz.druheoci.ui.tutorialLessons(p.contactDative, p.feminine).forEach { texts += it.spoken }
      val answers = cz.druheoci.core.BankAnswers(p.toUserProfile()) { today() }
      texts += answers.help
      val now = today()
      val o2 = DemoData.request(DemoData.Scenario.O2, now)
      val afterO2 =
          object : AccountData {
            override val sourceLabel: String get() = accountData.sourceLabel

            override suspend fun balance() =
                accountData.balance().let { b -> b.copy(availableMinor = b.availableMinor - (o2.amountMinor ?: 0)) }

            override suspend fun transactions(from: java.time.LocalDate, to: java.time.LocalDate) =
                (accountData.transactions(from, to) +
                        listOf(cz.druheoci.core.AccountTransaction(now, -(o2.amountMinor ?: 0), o2.recipientName ?: "O2", null))
                            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) })
                    .sortedByDescending { it.date }
          }
      for (data in listOf(accountData, afterO2)) {
        for (q in PREWARM_QUESTIONS) {
          val question = cz.druheoci.core.BankQuestionParser.parse(q, now)
          if (question == cz.druheoci.core.BankQuestion.Unknown ||
              question == cz.druheoci.core.BankQuestion.Atm ||
              question == cz.druheoci.core.BankQuestion.Help ||
              question is cz.druheoci.core.BankQuestion.ExchangeRate)
              continue
          runCatching { answers.answer(question, data) }.getOrNull()?.let { texts += it }
        }
      }
      val (ok, failed) = runCatching { recordedVoice.prefetch(texts) }.getOrDefault(0 to texts.size)
      _voicePrewarm.value =
          if (failed == 0) "Hlas Jany: připraveno (${texts.size} textů, nově staženo $ok vět)."
          else "Hlas Jany: $failed vět se nepodařilo stáhnout – zkuste znovu se sítí."
    }
  }

  /**
   * ElevenLabs smí s demo účtem nebo se sandboxem ČS (testovací klient, žádná skutečná data), s přepínačem a klíčem.
   * Ostrý účet Spořitelny (csas.sandbox=false) nikdy – věty obsahují zůstatky a platby.
   */
  private fun cloudVoiceAllowed(): Boolean =
      cz.druheoci.core.CloudVoicePolicy.allowed(
          settingOn = _settings.value.cloudVoice,
          accountIsDemo = csas?.loggedIn?.value != true || BuildConfig.CSAS_SANDBOX,
          apiKey = BuildConfig.ELEVENLABS_API_KEY,
          voiceId = BuildConfig.ELEVENLABS_VOICE_ID,
      )

  /** Pro Nastavení: je klíč ElevenLabs v sestavení. */
  val cloudVoiceConfigured: Boolean get() = BuildConfig.ELEVENLABS_API_KEY.isNotBlank() && BuildConfig.ELEVENLABS_VOICE_ID.isNotBlank()
  val voiceStatus: StateFlow<String> get() = androidVoice.status
  /** Stav poslechu pro indikátor „Mluvte teď“. */
  val listenState: StateFlow<ListenState> get() = androidVoice.listenState
  val partialText: StateFlow<String?> get() = androidVoice.partialText
  val voiceError: StateFlow<String?> get() = androidVoice.lastErrorText
  /** Proč brýle nejdou použít (aktualizace, oprávnění…), null = v pořádku. */
  val glassesIssue: StateFlow<GlassesIssue?> get() = glasses.issue

  private val bank = FakeBank()
  private val today = { java.time.LocalDate.now() }
  private val history = FakePaymentHistory(today())
  private val reported = RuntimeReportedAccounts()
  /** Veřejná API ČS (transparentní účty, bankomaty) potřebují jen API klíč, žádný token. */
  private val csasKey = BuildConfig.CSAS_API_KEY
  private val transparent: CsasTransparentAccounts? =
      if (csasKey.isNotBlank()) CsasTransparentAccounts(csasKey, BuildConfig.CSAS_SANDBOX) else null
  private val verified: VerifiedAccounts = transparent ?: FakeVerifiedAccounts()
  private val csasAtms: CsasAtmFinder? = if (csasKey.isNotBlank()) CsasAtmFinder(csasKey, BuildConfig.CSAS_SANDBOX) else null
  private val atmFinder: AtmFinder = csasAtms ?: FakeAtmFinder()
  private val deviceLocation = DeviceLocation(app)
  /** Kontrakt v2 (JayJay): jména majitelů účtů – transparentní účty ČS, pak demo registr. */
  private val payees =
      cz.druheoci.core.fake.CompositePayeeRegistry(listOfNotNull(transparent, cz.druheoci.core.fake.FakePayeeRegistry()))
  private val guardian = Guardian(history, reported, today, verified, payees)
  /** Profil (jméno, blízká osoba, přístupnost, onboarding) – uložený jen v telefonu. */
  val profileStore = ProfileStore(app)
  val profile: StateFlow<Profile> = profileStore.profile
  /** Přehled: časová osa zaplacených a zastavených plateb. */
  val historyStore = HistoryStore(app)

  /** Statistika zkoušek (úspěšnost, latence) – čísla do pitche. „Připravit demo“ ji nemaže. */
  val rehearsalStats = cz.druheoci.stats.RehearsalStats(app)
  @Volatile private var answeredByButton = false
  @Volatile private var attemptKind: cz.druheoci.stats.AttemptKind? = null
  private val family = FamilyAlerts(app)
  private fun phrases() = Phrases(profile.value.toUserProfile(), today)
  private val actions = AppActions(app, reported) { profile.value.contactPhone.ifBlank { _settings.value.contactPhone } }

  /** Přihlášení ke Spořitelně (OAuth v aplikaci, refresh token 180 dní). */
  val csas: CsasSession? =
      CsasSession(app, BuildConfig.CSAS_API_KEY, BuildConfig.CSAS_CLIENT_ID, BuildConfig.CSAS_CLIENT_SECRET, BuildConfig.CSAS_SANDBOX)
          .takeIf { it.isConfigured }
          .also { Log.i(TAG, "ČS přihlášení: ${if (it != null) "nastaveno" else "chybí údaje v BuildConfig"}") }
  private val csasAccounts: CsasAccountData? =
      csas?.let { s -> CsasAccountData(s.apiKey, { s.accessToken() }, s.sandbox) }
  private val fakeAccounts = FakeAccountData()

  /** Platba a kontrola zůstatku přes ČS Payments API; při chybě před podpisem padá na FakeBank. */
  private val csasBank: CsasBank? =
      csas?.let { s -> CsasBank(s, csasAccounts, bank) { _settings.value.payViaCsas } }
  /** URL podpisu platby v Georgi (sandbox), null = nic k podpisu. */
  val csasSignUrl: StateFlow<String?> = csasBank?.signUrl ?: MutableStateFlow(null)

  fun onCsasSignClosed() {
    csasBank?.onSignScreenClosed()
  }

  /**
   * Data účtu: po přihlášení ke Spořitelně ze sandboxu, jinak (a při jakékoli chybě API) demo data,
   * aby demo nikdy nespadlo.
   */
  val ledger = cz.druheoci.bank.LocalLedger(app)

  private val baseAccountData: AccountData =
      object : AccountData {
        private fun live() = csasAccounts?.takeIf { csas?.loggedIn?.value == true }

        override val sourceLabel: String
          get() = live()?.sourceLabel ?: fakeAccounts.sourceLabel

        override suspend fun balance() =
            live()?.let { runCatching { it.balance() }.getOrNull() } ?: fakeAccounts.balance()

        override suspend fun transactions(from: java.time.LocalDate, to: java.time.LocalDate) =
            live()?.let { runCatching { it.transactions(from, to) }.getOrNull() } ?: fakeAccounts.transactions(from, to)
      }

  /** Zůstatek a výdaje včetně plateb provedených v aplikaci (sandbox i demo data jsou statická). */
  val accountData: AccountData = ledger.overlay { baseAccountData }

  private val rates: cz.druheoci.core.ExchangeRates =
      if (BuildConfig.CSAS_API_KEY.isNotBlank())
          cz.druheoci.bank.csas.CsasExchangeRates(BuildConfig.CSAS_API_KEY, BuildConfig.CSAS_SANDBOX, cz.druheoci.core.fake.FakeExchangeRates())
      else cz.druheoci.core.fake.FakeExchangeRates()

  /** Návrat z přihlášení ke Spořitelně (WebView zachytil https://localhost/callback?code=…). */
  fun onCsasCode(code: String) {
    val s = csas ?: return
    safeScope.launch { s.exchangeCode(code) }
  }

  private val biometricAuthorizer = BiometricAuthorizer { activityRef?.get() }

  /**
   * Otisk prstu: když je aplikace na pozadí (telefon v kapse / zamčený), ukáže full-screen oznámení,
   * počká až 45 s na otevření aktivity a pak spustí BiometricPrompt.
   */
  private val backgroundAwareAuthorizer =
      object : Authorizer {
        override suspend fun authorize(request: PaymentRequest): Boolean {
          if (!_foreground.value) {
            val ctx = getApplication<Application>()
            cz.druheoci.service.AuthNotifier.show(ctx, request)
            val opened = kotlinx.coroutines.withTimeoutOrNull(45_000) { _foreground.first { it } } != null
            cz.druheoci.service.AuthNotifier.cancel(ctx)
            if (!opened) return false
            kotlinx.coroutines.delay(400) // aktivita musí být plně RESUMED pro BiometricPrompt
          }
          return biometricAuthorizer.authorize(request)
        }
      }

  private var job: Job? = null

  /**
   * AI asistent: jen s klíčem v local.properties (anthropic.apiKey); bez něj jen pravidla. Jedna instance (OkHttp).
   * Musí být deklarovaný PŘED [_flow] – konstruktor hned volá buildFlow() a lazy delegát by byl ještě null (pád při startu).
   */
  private val questionRouter: cz.druheoci.ai.ClaudeQuestionRouter? by lazy {
    BuildConfig.ANTHROPIC_API_KEY.takeIf { it.isNotBlank() }?.let { cz.druheoci.ai.ClaudeQuestionRouter(it, cz.druheoci.core.BankFaq.descriptions) }
  }

  private val _flow = MutableStateFlow(buildFlow(_settings.value))
  val flow: StateFlow<PaymentFlow> = _flow.asStateFlow()

  private val _running = MutableStateFlow(false)
  val running: StateFlow<Boolean> = _running.asStateFlow()

  /** Změřené fáze poslední interakce (panel Latence v sekci Pro vývojáře). */
  val timings: StateFlow<List<Timing>> =
      _flow.flatMapLatest { it.timings }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  /** Simulovaný hovor blízké osobě, když tok už skončil (tlačítko po varování). */
  private val _calling = MutableStateFlow(false)
  val calling: StateFlow<Boolean> = _calling.asStateFlow()



  fun attach(activity: FragmentActivity?) {
    activityRef = activity?.let { WeakReference(it) }
  }

  /** Odpojit aktivitu jen tehdy, když je to ta připojená (viz MainActivity.onDestroy). */
  fun detach(activity: FragmentActivity) {
    if (activityRef?.get() === activity) activityRef = null
  }

  fun update(change: (Settings) -> Settings) {
    val old = _settings.value
    val new = change(old)
    if (new == old) return
    val rebuild =
        new.copy(demoMode = old.demoMode, contactPhone = old.contactPhone, glassesMic = old.glassesMic, morningBriefing = old.morningBriefing,
            cloudVoice = old.cloudVoice) !=
            old
    _settings.value = new
    androidVoice.useGlassesMic = new.glassesMic
    settingsPrefs.edit()
        .putString("camera", new.camera.name)
        .putString("scenario", new.scenario.name)
        .putBoolean("glassesMic", new.glassesMic)
        .putInt("voiceOnlyLimitKc", new.voiceOnlyLimitKc)
        .putBoolean("morningBriefing", new.morningBriefing)
        .putBoolean("cloudVoice", new.cloudVoice)
        .putBoolean("demoMode", new.demoMode)
        .putBoolean("payViaCsas", new.payViaCsas)
        .apply()
    Log.i(TAG, "Zdroj fotky: ${new.camera.label}")
    if (!rebuild) return
    stop()
    safeScope.launch {
      if (new.camera == CameraMode.MOCK_GLASSES) {
        mock.enable(new.scenario)
        cz.druheoci.glasses.WearablesInit.markInitializedByMock()
        glasses.observe()
      } else if (old.camera == CameraMode.MOCK_GLASSES) {
        glasses.disconnect()
        mock.disable()
      }
      if (new.scenario != old.scenario) mock.setScenario(new.scenario)
    }
    _practiceOn.value = false
    _flow.value = buildFlow(new)
  }

  private fun buildFlow(s: Settings, practice: Boolean = false): PaymentFlow {
    // Cvičení (Co Iris umí): vždy jen vzorový obrázek, demo banka a demo data, oddělená historie.
    if (practice) return buildPracticeFlow(s)
    val photos: PhotoSource =
        when (s.camera) {
          CameraMode.PHONE_SAMPLE -> FakePhotoSource { sampleBytes(_settings.value.scenario) }
          CameraMode.PHONE_CAMERA -> phoneCamera
          CameraMode.MOCK_GLASSES, CameraMode.GLASSES -> glasses
        }
    // Režim Kamera telefonu: čekat, až náhled uvidí QR kód; jako záloha za brýle jen krátce.
    phoneCamera.scanMs = cz.druheoci.camera.PhoneCameraPolicy.scanMs(s.camera == CameraMode.PHONE_CAMERA)
    if (s.camera == CameraMode.PHONE_CAMERA || s.camera == CameraMode.GLASSES) phoneCamera.prewarm()
    val reader: PaymentQrReader =
        if (s.realQrReader) MlKitPaymentQrReader(readInvoiceText = s.readInvoices)
        else FakePaymentQrReader(s.scenario, today)
    val voice: VoiceIO =
        if (s.voice) SlowableVoice(androidVoice) { profile.value.slowSpeech } else ConsoleVoiceIO(listenDelayMs = 60_000)
    val authorizer: Authorizer = if (s.biometric) backgroundAwareAuthorizer else FakeAuthorizer(true)
    return PaymentFlow(
        photos = photos,
        reader = reader,
        guardian = guardian,
        voice = voice,
        authorizer = authorizer,
        bank = csasBank ?: bank,
        phrases = phrases(),
        // Nejdřív banka (ČS balanceCheck), když neví, tak zůstatek včetně plateb z aplikace.
        fundsCheck =
            object : cz.druheoci.core.FundsCheck {
              override suspend fun hasFunds(request: PaymentRequest): Boolean? {
                val amount = request.amountMinor ?: return null
                // Nejdřív zůstatek včetně plateb z aplikace: sandbox ČS je statický a balanceCheck vždy
                // vrátí APPR, takže by zůstatek po testech šel do mínusu.
                val local = runCatching { accountData.balance().availableMinor >= amount }.getOrNull()
                if (local == false) return false
                csasBank?.let { b -> kotlinx.coroutines.withTimeoutOrNull(700) { runCatching { b.hasFunds(request) }.getOrNull() }?.let { return it } }
                return local
              }
            },
        rates = rates,
        // Brýle nepřipojené nebo bez fotky → pokračovat kamerou telefonu.
        fallbackPhotos = if (s.camera == CameraMode.GLASSES) phoneCamera else null,
        // Kamera telefonu čeká na člověka (QR kód / Vyfotit / Zrušit) – tok ji nesmí po 10 s utnout.
        cameraWaitTimeoutMs = cz.druheoci.camera.PhoneCameraPolicy.PHONE_CAPTURE_TIMEOUT_MS,
        actions = actions,
        accountData = accountData,
        history = history,
        // Vždy skutečná poloha telefonu (i v demu). Bez oprávnění / s vypnutou polohou / po timeoutu
        // vrátí null a Iris řekne Phrases.noLocation.
        location = {
          kotlinx.coroutines.withTimeoutOrNull(8_000) { runCatching { deviceLocation.current() }.getOrNull() }
              .also { if (it == null) Log.i(TAG, "poloha nedostupná (oprávnění=${deviceLocation.hasPermission()})") }
        },
        atmFinder = atmFinder,
        textReader = reader as? cz.druheoci.core.TextReader,
        confirmPolicy = cz.druheoci.core.ConfirmPolicy(s.voiceOnlyLimitKc.coerceAtLeast(0) * 100L),
        phoneAway = { !_foreground.value },
        questionRouter = questionRouter,
        // ML skóre podvodných textů (JayJay) jako doplněk pravidel LinkGuard; offline v telefonu.
        scamScorer = cz.druheoci.core.ScamTextModel.loadDefault(),
        onError = { where, e -> Log.w(TAG, "chyba ($where): ${e.javaClass.simpleName}: ${e.message}") },
    )
  }


  /**
   * Tok pro cvičení v „Co Iris umí“. Záměrně bez [csasBank] a bez účtu Spořitelny: platí jen [FakeBank],
   * zůstatek a výdaje jsou demo data, historie plateb a nahlášené účty jsou vlastní (cvičná platba O2
   * se tak nepočítá jako dvojí platba), hovor blízké osobě se jen předvede (nic se nevytáčí).
   */
  private fun buildPracticeFlow(s: Settings): PaymentFlow {
    val practiceHistory = FakePaymentHistory(today())
    val practiceGuardian =
        Guardian(
            practiceHistory,
            cz.druheoci.core.fake.FakeReportedAccounts(),
            today,
            FakeVerifiedAccounts(),
            cz.druheoci.core.fake.FakePayeeRegistry(),
        )
    val voice: VoiceIO = SlowableVoice(androidVoice) { profile.value.slowSpeech }
    val authorizer: Authorizer = if (s.biometric) backgroundAwareAuthorizer else FakeAuthorizer(true)
    val practiceActions =
        object : cz.druheoci.core.Actions {
          override suspend fun callTrustedContact() = kotlinx.coroutines.delay(3_000)

          override suspend fun reportFraud(request: PaymentRequest) = Unit
        }
    val reader: PaymentQrReader =
        if (s.realQrReader) MlKitPaymentQrReader(readInvoiceText = s.readInvoices) else FakePaymentQrReader(s.scenario, today)
    return PaymentFlow(
        photos = FakePhotoSource { sampleBytes(s.scenario) },
        reader = reader,
        guardian = practiceGuardian,
        voice = voice,
        authorizer = authorizer,
        bank = bank, // vždy FakeBank, nikdy ČS Payments API
        phrases = phrases(),
        fundsCheck =
            object : cz.druheoci.core.FundsCheck {
              override suspend fun hasFunds(request: PaymentRequest): Boolean? =
                  request.amountMinor?.let { a -> runCatching { fakeAccounts.balance().availableMinor >= a }.getOrNull() }
            },
        rates = cz.druheoci.core.fake.FakeExchangeRates(),
        fallbackPhotos = null,
        actions = practiceActions,
        accountData = fakeAccounts,
        history = practiceHistory,
        location = { kotlinx.coroutines.withTimeoutOrNull(8_000) { runCatching { deviceLocation.current() }.getOrNull() } },
        atmFinder = FakeAtmFinder(),
        textReader = reader as? cz.druheoci.core.TextReader,
        confirmPolicy = cz.druheoci.core.ConfirmPolicy(0), // v cvičení vždy otisk
        phoneAway = { !_foreground.value },
        onError = { where, e -> Log.w(TAG, "cvičení – chyba ($where): ${e.javaClass.simpleName}: ${e.message}") },
    )
  }

  // ---------- Co Iris umí (výuka a cvičení) ----------

  private val _practiceOn = MutableStateFlow(false)
  /** Běží cvičení (vzorový obrázek + demo banka). Uložené nastavení se nemění, po konci se obnoví původní tok. */
  val practiceActive: StateFlow<Boolean> = _practiceOn.asStateFlow()

  private val inPractice: Boolean get() = _practiceOn.value

  /**
   * Cvičení k lekci: [scenario] = vzorová platba (O2, PARKING_SCAM), null = dotaz na banku.
   * Tok se dočasně sestaví nad vzorovým obrázkem a demo bankou; uložený zdroj fotky a scénář zůstávají.
   */
  fun startPractice(scenario: DemoData.Scenario?) {
    stop()
    stopSpeaking()
    _practiceOn.value = true
    _flow.value =
        buildFlow(_settings.value.copy(camera = CameraMode.PHONE_SAMPLE, scenario = scenario ?: DemoData.Scenario.O2), practice = true)
    _practiceDoubleTap.value = scenario == null
    Log.i(TAG, "cvičení: ${scenario?.name ?: "dotaz na banku"}, čekám na ťuknutí")
    // Nic se nespustí samo: uživatel si gesto vyzkouší – ťuknutí na brýle (platba, podvod),
    // dvojí ťuknutí (otázka). Tlačítko na obrazovce je záloha bez brýlí.
    speakTutorial(if (scenario == null) PRACTICE_DOUBLE_TAP else PRACTICE_TAP)
  }

  private val _practiceDoubleTap = MutableStateFlow(false)

  /** Cvičení otázky: čeká se na dvojí ťuknutí (jinak na jedno). */
  val practiceDoubleTap: StateFlow<Boolean> = _practiceDoubleTap.asStateFlow()

  /** Ve cvičení otázky jedno ťuknutí počká, jestli nepřijde druhé; když ne, Iris poradí dvojí ťuknutí. */
  private var practiceSingleTap: Job? = null

  /** Konec cvičení: zastaví tok a sestaví tok znovu podle uloženého nastavení (brýle, banka). */
  fun endPractice() {
    if (!_practiceOn.value) return
    practiceSingleTap?.cancel()
    stopSpeaking()
    stop()
    _practiceOn.value = false
    _flow.value = buildFlow(_settings.value)
    Log.i(TAG, "cvičení skončilo, tok obnoven (${_settings.value.camera.label})")
  }

  private var speakJob: Job? = null

  /** Iris přečte text lekce nahlas (stejný hlas jako v toku). Během interakce nic. */
  fun speakTutorial(text: String) {
    if (job?.isActive == true) return
    stopSpeaking()
    speakJob =
        safeScope.launch {
          androidVoice.beginInteraction()
          try {
            androidVoice.speak(text, profile.value.slowSpeech)
          } finally {
            androidVoice.endInteraction()
          }
        }
  }

  fun stopSpeaking() {
    val j = speakJob ?: return
    speakJob = null
    j.cancel()
    androidVoice.stop()
  }

  private fun sampleBytes(s: DemoData.Scenario): ByteArray =
      getApplication<Application>().assets.open("samples/${s.name}.png").use { it.readBytes() }

  /**
   * Ťuknutí na brýle nebo velké tlačítko: chytrá interakce (fotka + poslech souběžně → platba, otázka,
   * dopis, cenovka). Během interakce ťuknutí = stop.
   */
  fun onTap() {
    if (job?.isActive == true) {
      // Přepnutí Bluetooth (mikrofon brýlí) pošle z brýlí pauzu session i mediální PAUSE – není to ťuknutí.
      val sinceRoute = System.currentTimeMillis() - androidVoice.lastRouteChangeMs
      if (sinceRoute < ROUTE_SETTLE_MS) {
        Log.i(TAG, "pauza z brýlí ${sinceRoute} ms po přepnutí zvuku – ignoruji (není to ťuknutí)")
        return
      }
      stop()
      return
    }
    if (inPractice && _practiceDoubleTap.value) {
      practiceSingleTap?.cancel()
      practiceSingleTap =
          safeScope.launch {
            kotlinx.coroutines.delay(DOUBLE_TAP_WINDOW_MS)
            if (job?.isActive != true) speakTutorial(PRACTICE_DOUBLE_TAP_AGAIN)
          }
      return
    }
    stopSpeaking()
    val cam = _settings.value.camera
    if (!inPractice && (cam == CameraMode.GLASSES || cam == CameraMode.MOCK_GLASSES)) glasses.prewarm()
    questionRouter?.let { r -> safeScope.launch { r.keepWarm() } }
    // Fotí-li telefon (režim Kamera telefonu, nebo brýle odpojené → záloha), tlačítko = rovnou kamera:
    // bez „Poslouchám“ a „Moment.“, kamera čeká na QR kód / Vyfotit / Zrušit (člověk chce fotit).
    val phoneShoots =
        cam == CameraMode.PHONE_CAMERA || (cam == CameraMode.GLASSES && glasses.state.value != cz.druheoci.core.GlassesState.READY)
    val listen = inPractice || !phoneShoots
    phoneCamera.scanMs = cz.druheoci.camera.PhoneCameraPolicy.scanMs(phoneCameraMode = !listen)
    if (!listen) phoneCamera.prewarm()
    launchInteraction { it.smart(listen) }
  }

  /**
   * Příchozí SMS (sms/SmsScamReceiver): LinkGuard offline v telefonu, varovat jen u podezřelé zprávy.
   * Probíhající platbu ani otázku nepřerušit – počkat, až doběhne (nejvýš minutu). Obsah SMS se neloguje.
   */
  fun onIncomingSms(text: String) {
    val verdict = runCatching { _flow.value.checkText(text) }.getOrNull() ?: return
    Log.i(TAG, "SMS: ${if (verdict.suspicious) "podezřelá ${verdict.reasons}" else "bez varování"}")
    if (!verdict.suspicious) return
    safeScope.launch {
      kotlinx.coroutines.withTimeoutOrNull(60_000) { while (job?.isActive == true) kotlinx.coroutines.delay(500) }
      if (job?.isActive == true) return@launch
      launchInteraction { it.warnIncomingText(verdict) }
    }
  }

  /** Dvojí ťuknutí: během otázky „Zaplatit?“ = zopakuj, mimo interakci = zeptat se banky (jen poslech). */
  fun onDoubleTap() {
    Log.i(TAG, "dvojí ťuknutí")
    practiceSingleTap?.cancel()
    if (job?.isActive == true) {
      if (_flow.value.state.value is FlowState.Asking) answer(VoiceIntent.REPEAT)
      return
    }
    askBank()
  }

  private var lastGlassesDoubleTapMs = 0L

  /**
   * Dvojí ťuknutí z brýlí (AVRCP NEXT nebo DAT Inputs Select – oba můžou přijít pro jedno gesto).
   * Brýle nejdřív pošlou pauzu session (= 1× ťuknutí → smart), takže dvojí ťuknutí krátce po startu
   * interakce = uživatel chtěl dotaz na banku.
   */
  private fun glassesDoubleTap(source: String) {
    val now = System.currentTimeMillis()
    if (now - lastGlassesDoubleTapMs < 1_500) {
      Log.i(TAG, "dvojí ťuknutí ($source) – duplicita ignorována")
      return
    }
    lastGlassesDoubleTapMs = now
    practiceSingleTap?.cancel()
    if (inPractice && !_practiceDoubleTap.value && job?.isActive == true) {
      // Cvičení platby / podvodu: dvojí ťuknutí nepřepne na otázku, ať cvičení dojde do konce.
      Log.i(TAG, "dvojí ťuknutí ($source) ve cvičení platby – ignorováno")
      return
    }
    val since = now - interactionStartedAt
    when {
      job?.isActive != true -> onDoubleTap()
      since < DOUBLE_TAP_WINDOW_MS -> {
        Log.i(TAG, "dvojí ťuknutí ($source) ${since} ms po startu → dotaz na banku")
        stop()
        askBank()
      }
      _flow.value.state.value is FlowState.Asking -> answer(VoiceIntent.REPEAT)
      else -> Log.i(TAG, "dvojí ťuknutí ($source) během interakce ignorováno")
    }
  }

  /** Trojí ťuknutí: zrušit běžící interakci. */
  fun onTripleTap() {
    Log.i(TAG, "trojí ťuknutí")
    if (job?.isActive == true) stop()
  }

  /** Ranní přehled hned (z nastavení / z UI). */
  fun briefingNow() {
    if (job?.isActive == true) stop()
    briefingPrefs.edit().putLong("day", java.time.LocalDate.now().toEpochDay()).apply()
    val stopped = stoppedThisWeek()
    launchInteraction { it.briefing(stopped) }
  }

  private val briefingPrefs = app.getSharedPreferences("briefing", android.content.Context.MODE_PRIVATE)

  private fun stoppedThisWeek(): Int {
    val since = LocalDateTime.now().minusDays(7)
    return historyStore.events.value.count { it.type == EventType.STOPPED && it.at.isAfter(since) }
  }

  /** Při prvním připojení brýlí za den (a je-li zapnuto) přečte ranní přehled. */
  private fun maybeMorningBriefing() {
    if (!_settings.value.morningBriefing || job?.isActive == true) return
    if (!profile.value.onboardingDone) return
    val today = java.time.LocalDate.now().toEpochDay()
    if (briefingPrefs.getLong("day", -1) == today) return
    briefingNow()
  }

  // ---------- popředí, služba na pozadí ----------

  fun onActivityResumed() {
    _foreground.value = true
    mediaClaim.claim()
  }

  fun onActivityPaused() {
    _foreground.value = false
    if (!_serviceRunning.value) mediaClaim.release()
  }

  fun onServiceStarted() {
    _serviceRunning.value = true
    mediaClaim.claim()
    Log.i(TAG, "služba na pozadí běží")
  }

  fun onServiceStopped() {
    if (!_serviceRunning.value) return
    _serviceRunning.value = false
    if (!_foreground.value) mediaClaim.release()
    Log.i(TAG, "služba na pozadí zastavena")
  }

  /** Zapnout/vypnout službu na pozadí (UI: čip Brýle, průvodce, nastavení). Spouštět jen z popředí. */
  fun setBackgroundService(on: Boolean) {
    val ctx = getApplication<Application>()
    if (!on) return cz.druheoci.service.IrisService.stop(ctx)
    // Služba typu connectedDevice vyžaduje udělené BLUETOOTH_CONNECT; bez něj by startForeground selhal
    // a služba spuštěná přes startForegroundService bez startForeground = pád aplikace.
    val bt =
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!bt) {
      Log.i(TAG, "služba na pozadí: chybí oprávnění Bluetooth, nespouštím")
      return
    }
    cz.druheoci.service.IrisService.start(ctx)
  }

  /** „Zeptat se banky“: zůstatek a výdaje (ČS sandbox nebo demo data), odpověď hlasem. */
  fun askBank() {
    if (job?.isActive == true) stop()
    launchInteraction { it.askBank() }
  }

  @Volatile private var interactionStartedAt = 0L

  private fun launchInteraction(block: suspend (PaymentFlow) -> Unit) {
    stopSpeaking()
    val f = _flow.value
    val practice = inPractice
    val useVoice = _settings.value.voice || practice
    interactionStartedAt = System.currentTimeMillis()
    job =
        safeScope.launch {
          _running.value = true
          answeredByButton = false
          attemptKind = null
          if (useVoice) androidVoice.beginInteraction()
          try {
            block(f)
          } finally {
            if (useVoice) androidVoice.endInteraction()
            _running.value = false
            if (!practice) runCatching { recordAttempt(f) }.onFailure { Log.w(TAG, "statistika: ${it.javaClass.simpleName}") }
          }
        }
  }

  /**
   * „Připravit demo“ (před pitchem): vynuluje zaplacené platby, Přehled a nahlášené účty, nastaví
   * vždy otisk, mikrofon telefonu (čistý zvuk), zdroj fotky brýle a vypne ranní přehled.
   */
  fun prepareDemo() {
    stop()
    endPractice()
    ledger.clear()
    historyStore.clear()
    history.reset(today())
    reported.reset()
    update {
      it.copy(
          camera = CameraMode.GLASSES,
          voiceOnlyLimitKc = 0,
          glassesMic = false,
          morningBriefing = false,
          // Demo režim (projektor + záchrana tlačítky hlasitosti) se tu nemění: „Připravit demo“ se mačká
          // těsně před nástupem a nesmí vypnout titulky na projektoru.
          // Neověřené Payments API ČS na pódiu ne – platí demo banka.
          payViaCsas = false,
      )
    }
    androidVoice.useGlassesMic = false
    Log.i(TAG, "Demo připraveno: platby, Přehled a nahlášené účty vynulovány")
    prewarmVoice()
  }

  fun stop() {
    job?.cancel()
    job = null
    _flow.value.stop()
    _running.value = false
  }

  fun answer(intent: VoiceIntent) {
    if (_running.value) answeredByButton = true
    _flow.value.answer(intent)
  }

  /** Zapíše jeden zkušební průchod do statistiky (podle konečného stavu, titulků a latencí). */
  private fun recordAttempt(f: PaymentFlow) {
    val st = f.state.value
    val captions = f.captions.value
    val unclear =
        captions.count {
          it.speaker == cz.druheoci.core.Speaker.APP &&
              (it.text.startsWith("Řekněte prosím jen ano") || it.text.startsWith("Nerozuměla"))
        }
    val kind =
        attemptKind
            ?: when (st) {
              is FlowState.Done, is FlowState.AwaitingBiometric, is FlowState.Paying -> cz.druheoci.stats.AttemptKind.PAYMENT
              is FlowState.Warned, is FlowState.ScamText, is FlowState.ScamCall, is FlowState.Reported, is FlowState.CallingContact -> cz.druheoci.stats.AttemptKind.WARNING
              is FlowState.BankAnswer -> cz.druheoci.stats.AttemptKind.BANK
              else -> cz.druheoci.stats.AttemptKind.OTHER
            }
    val outcome =
        when (st) {
          is FlowState.Done, is FlowState.Warned, is FlowState.ScamText, is FlowState.ScamCall, is FlowState.Reported, is FlowState.CallingContact,
          is FlowState.BankAnswer ->
              cz.druheoci.stats.AttemptOutcome.SUCCESS
          is FlowState.Spoken -> if (st.title == "Nic nenalezeno") cz.druheoci.stats.AttemptOutcome.FAIL else cz.druheoci.stats.AttemptOutcome.SUCCESS
          // Zrušeno: když kvůli nepochopení, je to neúspěch; „ne“ od uživatele je v pořádku.
          FlowState.Cancelled -> if (unclear >= 2) cz.druheoci.stats.AttemptOutcome.FAIL else cz.druheoci.stats.AttemptOutcome.SUCCESS
          is FlowState.Failed -> cz.druheoci.stats.AttemptOutcome.FAIL
          else -> cz.druheoci.stats.AttemptOutcome.ABORTED
        }
    val t = f.timings.value.associate { it.phase to it.ms }
    val detail =
        when (st) {
          is FlowState.Failed -> st.message
          is FlowState.Spoken -> st.title
          else -> st::class.simpleName.orEmpty()
        }
    rehearsalStats.add(
        cz.druheoci.stats.Attempt(
            atMs = System.currentTimeMillis(),
            kind = kind,
            outcome = outcome,
            intervened = answeredByButton,
            unclearCount = unclear,
            firstWordMs = t["ťuknutí → první slovo"],
            questionMs = t["ťuknutí → otázka"] ?: t["ťuknutí → odpověď"],
            photoMs = t["fotka"],
            userAnswerMs = t["odpověď uživatele"],
            detail = detail,
        ))
    Log.i(TAG, "statistika: ${kind.label} – ${outcome.label}${if (answeredByButton) " (tlačítko)" else ""}")
  }

  /** Tlačítko „Zavolat Lence“ po varování. Běží-li ještě dotaz, odpoví „ano“; jinak zavolá rovnou. */
  fun callContact() {
    if (job?.isActive == true) {
      answer(VoiceIntent.YES)
      return
    }
    if (inPractice) {
      // Cvičení: hovor se jen předvede, nic se nevytáčí.
      safeScope.launch {
        _calling.value = true
        try {
          kotlinx.coroutines.delay(3_000)
        } finally {
          _calling.value = false
        }
      }
      return
    }
    safeScope.launch {
      _calling.value = true
      try {
        actions.callTrustedContact()
      } finally {
        _calling.value = false
      }
    }
  }

  /** Tlačítko „Nahlásit podvod“ po varování. */
  fun reportFraud() {
    safeScope.launch { _flow.value.reportFraud() }
  }

  fun registerGlasses(activity: FragmentActivity) {
    // register() sám ověří inicializaci SDK (bez oprávnění Bluetooth by Wearables.* aplikaci shodilo).
    glasses.register(activity)
  }

  fun connectGlasses(requestPermission: suspend (Permission) -> PermissionStatus) {
    safeScope.launch { glasses.connect(requestPermission) }
  }

  val isIdle: Boolean get() = _flow.value.state.value is FlowState.Idle

  // ---------- profil a onboarding ----------

  fun updateProfile(change: (Profile) -> Profile) {
    val old = profile.value
    profileStore.update(change)
    // Jméno, rod nebo blízká osoba jsou ve větách → sestavit tok znovu.
    if (old.toUserProfile() != profile.value.toUserProfile()) {
      stop()
      _flow.value = buildFlow(_settings.value, practice = inPractice)
    }
  }

  fun completeOnboarding() = updateProfile { it.copy(onboardingDone = true) }

  fun restartOnboarding() = updateProfile { it.copy(onboardingDone = false) }

  // ---------- test hlasu (onboarding) ----------

  private val _voiceTest = MutableStateFlow<String?>(null)
  /** Výsledek testu „Řekněte ano“: text pro uživatele, null = zatím nic. */
  val voiceTest: StateFlow<String?> = _voiceTest.asStateFlow()

  fun testVoice() {
    if (job?.isActive == true) stop()
    _voiceTest.value = null
    job =
        safeScope.launch {
          _running.value = true
          androidVoice.beginInteraction()
          try {
            androidVoice.speak("Vyzkoušíme hlas. Po tónu řekněte ano.", profile.value.slowSpeech)
            val heard: Heard = androidVoice.listen(6_000)
            _voiceTest.value =
                when (heard.intent) {
                  cz.druheoci.core.VoiceIntent.YES -> "Slyšela jsem „${heard.text ?: "ano"}“. Hlas funguje."
                  cz.druheoci.core.VoiceIntent.TIMEOUT, cz.druheoci.core.VoiceIntent.UNCLEAR ->
                      heard.text?.let { "Slyšela jsem „$it“, ale ne „ano“. Zkuste to znovu." }
                          ?: "Nic jsem neslyšela. Zkuste to znovu, nebo použijte tlačítka."
                  else -> "Slyšela jsem „${heard.text ?: heard.intent.name.lowercase()}“. Rozpoznávání funguje."
                }
            if (heard.intent == cz.druheoci.core.VoiceIntent.YES) androidVoice.tone(Tone.SUCCESS)
          } finally {
            androidVoice.endInteraction()
            _running.value = false
          }
        }
  }

  // ---------- Přehled, rodinný dohled, haptika ----------

  private var lastRequest: PaymentRequest? = null
  private var lastRisk: RiskLevel? = null
  private val _lastAlert = MutableStateFlow<String?>(null)
  /** Text posledního upozornění pro blízkou osobu (pro tlačítko „Poslat SMS“). */
  val lastAlert: StateFlow<String?> = _lastAlert.asStateFlow()

  /** Posouzení posledního QR / faktury – pro „Proč“ v Aktivitě (zdroj, nikdy neplaceno, úroveň rizika). */
  private var lastAssessment: cz.druheoci.core.RiskAssessment? = null

  private fun event(type: EventType, req: PaymentRequest?, detail: String? = null) {
    // Posouzení jen ke stejné platbě (stejný účet), jinak by se do záznamu dostalo cizí riziko.
    val risk = lastAssessment?.takeIf { req != null && lastRequest?.iban == req.iban }
    historyStore.add(
        HistoryEvent(
            type = type,
            at = LocalDateTime.now(),
            amountMinor = req?.amountMinor,
            label = req?.recipientName,
            accountLast4 = req?.iban?.let { Iban.last4(it) },
            detail = detail ?: if (type == EventType.PAID) paidHistoryNote(risk) else null,
            source = req?.source?.name,
            variableSymbol = req?.variableSymbol?.takeIf { it.isNotBlank() },
            message = req?.message?.takeIf { it.isNotBlank() },
            riskLevel = risk?.level?.name,
            neverPaidBefore = risk?.let { it.lastPaid == null },
        ))
  }

  /** „Tomuto účtu platíte každý měsíc, naposledy 15. října.“ – jen z historie plateb v telefonu. */
  private fun paidHistoryNote(risk: cz.druheoci.core.RiskAssessment?): String? {
    val last = risk?.lastPaid ?: return null
    val date = last.date.format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM", java.util.Locale.forLanguageTag("cs")))
    val a = if (profile.value.feminine) "a" else ""
    return if (risk.paidMonthly) "Tomuto účtu platíte každý měsíc, naposledy $date."
    else "Tomuto účtu jste už platil$a, naposledy $date."
  }

  /** Poslední věta uživatele v této interakci (otázka na banku). Jen lokálně, nikam se neposílá. */
  private fun lastUserWords(): String? =
      _flow.value.captions.value.lastOrNull { it.speaker == cz.druheoci.core.Speaker.USER }?.text?.trim()?.takeIf { it.isNotEmpty() }

  /** Poslední posouzená platba pro Aktivitu (důvod u PAID, zrušení u Cancelled). */
  private fun rememberAssessment(request: PaymentRequest, risk: cz.druheoci.core.RiskAssessment) {
    lastRequest = request
    lastRisk = risk.level
    lastAssessment = risk
    attemptKind =
        if (risk.level == RiskLevel.REPORTED || risk.level == RiskLevel.NAME_MISMATCH) cz.druheoci.stats.AttemptKind.WARNING
        else cz.druheoci.stats.AttemptKind.PAYMENT
  }

  private fun onFlowState(st: FlowState) {
    // Cvičení nic nezapisuje: zůstatek, Aktivita ani upozornění blízké osobě.
    if (inPractice) return
    val p = profile.value
    when (st) {
      // Assessed je krátký a sběrač ho může přeskočit (StateFlow slučuje hodnoty) – Asking nese totéž (audit #35).
      is FlowState.Assessed -> rememberAssessment(st.request, st.risk)
      is FlowState.Asking -> rememberAssessment(st.request, st.risk)
      is FlowState.Done -> {
        ledger.record(st.request)
        event(EventType.PAID, st.request)
        family.vibrate(p, FamilyAlerts.Haptic.SUCCESS)
        lastRisk = null
      }
      is FlowState.Warned -> {
        val nameMismatch = lastRisk == RiskLevel.NAME_MISMATCH
        event(EventType.STOPPED, st.request, if (nameMismatch) "Jméno nesedí s účtem" else "Nahlášený účet")
        family.vibrate(p, FamilyAlerts.Haptic.WARNING)
        val text = alertText(st.request, nameMismatch)
        _lastAlert.value = text
        family.notifyContact(p, text)
        lastRisk = null
      }
      is FlowState.Reported -> {
        event(EventType.REPORTED, st.request)
        // Rod podle profilu; bez jména mluví Iris za sebe (ne „Uživatel nahlásila“).
        val who = p.userName.trim().ifBlank { null }?.let { "$it nahlásil${if (p.feminine) "a" else ""}" } ?: "Iris nahlásila"
        family.notifyContact(p, "$who bance podezřelý účet končící ${Iban.last4(st.request.iban)}.")
      }
      FlowState.Cancelled -> {
        val req = lastRequest
        when (lastRisk) {
          RiskLevel.DUPLICATE -> event(EventType.DUPLICATE, req, "Platba nebyla zaplacena podruhé")
          RiskLevel.UNUSUAL_AMOUNT -> event(EventType.UNUSUAL, req, "Neobvyklá částka – nezaplaceno")
          null -> Unit
          else -> event(EventType.CANCELLED, req)
        }
        lastRisk = null
      }
      is FlowState.BankAnswer ->
          historyStore.add(HistoryEvent(EventType.BANK_QUESTION, LocalDateTime.now(), detail = st.text, question = lastUserWords()))
      is FlowState.Spoken ->
          historyStore.add(HistoryEvent(EventType.BANK_QUESTION, LocalDateTime.now(), label = st.title, detail = st.text))
      is FlowState.ScamText ->
          if (st.verdict.suspicious) {
            // Jedna větev: vibrace i zápis do Aktivity (dřív byla větev dvakrát a zápis se nikdy nespustil).
            family.vibrate(p, FamilyAlerts.Haptic.WARNING)
            historyStore.add(
                HistoryEvent(
                    EventType.SCAM_TEXT,
                    LocalDateTime.now(),
                    detail = st.summary.takeIf { it.isNotBlank() },
                    domain = st.verdict.domain,
                    reasons = st.verdict.reasons.distinct().map { it.name },
                ))
          }
      is FlowState.ScamCall -> {
        // Podvodný hovor: stejná stopa v Aktivitě jako podezřelá zpráva (bez odkazu), štítek říká, že šlo o hovor.
        family.vibrate(p, FamilyAlerts.Haptic.WARNING)
        historyStore.add(HistoryEvent(EventType.SCAM_TEXT, LocalDateTime.now(), label = "Podezřelý hovor", detail = st.text))
      }
      else -> Unit
    }
  }

  private fun alertText(req: PaymentRequest, nameMismatch: Boolean = false): String {
    val amount = Czech.amountForDisplay(req.amountMinor ?: 0, req.currency)
    val who = req.recipientName?.let { " („$it“)" } ?: ""
    val p = profile.value
    val account = if (nameMismatch) "účet s nesedícím jménem" else "nahlášený účet"
    // Rod podle profilu („Petr nic nezaplatil“); bez jména neutrálně.
    val nothing = p.userName.trim().ifBlank { null }?.let { "$it nic nezaplatil${if (p.feminine) "a" else ""}." } ?: "Nic se nezaplatilo."
    return "Iris zastavila platbu $amount na $account končící ${Iban.last4(req.iban)}$who. $nothing"
  }

  /** Připravená SMS blízké osobě s posledním upozorněním (null = chybí číslo). */
  fun smsToContact(): Intent? = _lastAlert.value?.let { family.smsIntent(profile.value, it) }

  override fun onCleared() {
    stop()
    glasses.disconnect()
    mediaClaim.destroy()
    androidVoice.shutdown()
  }

  companion object {
    /** Typické otázky bance pro předehřátí hlasu (stejné jako export vět v :core). */
    private val PREWARM_QUESTIONS =
        listOf(
            "Kolik mám na účtu?", "kolik jsem tento měsíc utratila", "Kolik jsem minulý měsíc utratila za jídlo?",
            "kolik jsem tento měsíc utratila za jídlo", "za co nejvíc utrácím", "kolik jsem utratila v Albertu",
            "kolik jsem utratila v lékárně", "kolik jsem zaplatila O2", "přišel mi důchod?", "co jsem naposledy platila",
            "jaká byla největší platba tento měsíc", "co mě čeká k zaplacení", "kolik jsem letos utratila",
            "kolik jsem utratila za benzín", "kolik jsem utratila tento týden", "kolik jsem dnes utratila",
        )
    private const val TAG = "Iris"
    private const val ROUTE_SETTLE_MS = 2_500L
    private const val DOUBLE_TAP_WINDOW_MS = 2_000L
    const val PRACTICE_TAP = "Teď ťukněte na brýle."
    const val PRACTICE_DOUBLE_TAP = "Teď ťukněte na brýle dvakrát rychle za sebou."
    const val PRACTICE_DOUBLE_TAP_AGAIN = "To bylo jedno ťuknutí. Pro otázku ťukněte dvakrát rychle za sebou."
  }

  // Init až na konci: všechny vlastnosti výše už jsou inicializované (collect na Main.immediate běží hned).
  init {
    androidVoice.useGlassesMic = _settings.value.glassesMic
    safeScope.launch { merge(button.taps, glasses.taps).collect { onTap() } }
    safeScope.launch { glasses.doubleTaps.collect { glassesDoubleTap("inputs") } }
    safeScope.launch {
      var logged = 0
      timings.collect { list ->
        if (list.size < logged) logged = 0
        list.drop(logged).forEach { Log.i(TAG, "LATENCE ${it.phase}: ${it.ms} ms") }
        logged = list.size
      }
    }
    Log.i(TAG, "Data účtu: ${accountData.sourceLabel}")
    safeScope.launch { _flow.flatMapLatest { it.state }.collect { onFlowState(it) } }
    // Předem načíst veřejná data ČS, ať jsou odpovědi do ucha okamžité.
    safeScope.launch { transparent?.warmUp() }
    safeScope.launch { csasAtms?.warmUp() }
    // AI asistent: zkompilovat schéma na serveru a otevřít spojení, ať první otázka stihne 2,5 s.
    safeScope.launch { questionRouter?.warmUp() }
    // Ranní přehled: první připojení brýlí za den.
    safeScope.launch {
      glasses.state.collect {
        if (it == cz.druheoci.core.GlassesState.READY && _settings.value.camera == CameraMode.GLASSES) {
          kotlinx.coroutines.delay(1_500)
          maybeMorningBriefing()
        }
      }
    }
  }
}

/** Pomalá řeč z nastavení přístupnosti: všechny věty se čtou pomaleji (jako varování). */
private class SlowableVoice(private val inner: VoiceIO, private val slow: () -> Boolean) : VoiceIO by inner {
  override suspend fun speak(text: String, slow: Boolean) = inner.speak(text, slow || this.slow())

  override suspend fun speakPrivate(text: String, slow: Boolean) = inner.speakPrivate(text, slow || this.slow())
}
