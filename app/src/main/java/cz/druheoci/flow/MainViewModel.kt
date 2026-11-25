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
import java.lang.ref.WeakReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val camera: CameraMode = CameraMode.PHONE_SAMPLE,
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
    /** „Kde je bankomat?“ z pevné demo polohy (Brandejsovo nám., Praha 6), ne z GPS. */
    val demoLocation: Boolean = true,
    /** Platba přes ČS Payments API (sandbox) – jen když je účet Spořitelny připojený; jinak falešná banka. */
    val payViaCsas: Boolean = true,
)

/** Demo poloha: asi 250 m od bankomatu ČS pro nevidomé na Brandejsově náměstí (Praha 6 – Suchdol). */
val DEMO_LOCATION = 50.1358 to 14.3765

/**
 * Ruční wiring (AppContainer) + držení toku platby. Při změně nastavení se tok sestaví znovu,
 * ale historie plateb a nahlášené účty jsou sdílené (dvojí platba funguje napříč interakcemi).
 * Banka: falešná, nebo po připojení účtu ČS Payments API (sandbox) s pádem na falešnou.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
  private val _settings = MutableStateFlow(Settings())
  val settings: StateFlow<Settings> = _settings.asStateFlow()

  private var activityRef: WeakReference<FragmentActivity>? = null

  val glasses = DatGlasses(viewModelScope)
  private val mock = MockGlasses(app)
  private val phoneCamera = PhoneCameraPhotoSource(app) { activityRef?.get() }
  val button = ButtonTrigger()
  private val androidVoice by lazy { AndroidVoiceIO(app) }
  val voiceStatus: StateFlow<String> get() = androidVoice.status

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
  private val guardian = Guardian(history, reported, today, verified)
  private val phrases = Phrases(UserProfile(), today)
  private val actions = AppActions(app, reported) { _settings.value.contactPhone }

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
  val accountData: AccountData =
      object : AccountData {
        private fun live() = csasAccounts?.takeIf { csas?.loggedIn?.value == true }

        override val sourceLabel: String
          get() = live()?.sourceLabel ?: fakeAccounts.sourceLabel

        override suspend fun balance() =
            live()?.let { runCatching { it.balance() }.getOrNull() } ?: fakeAccounts.balance()

        override suspend fun transactions(from: java.time.LocalDate, to: java.time.LocalDate) =
            live()?.let { runCatching { it.transactions(from, to) }.getOrNull() } ?: fakeAccounts.transactions(from, to)
      }

  /** Návrat z přihlášení ke Spořitelně (WebView zachytil https://localhost/callback?code=…). */
  fun onCsasCode(code: String) {
    val s = csas ?: return
    viewModelScope.launch { s.exchangeCode(code) }
  }

  private var job: Job? = null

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

  init {
    viewModelScope.launch { merge(button.taps, glasses.taps).collect { onTap() } }
    viewModelScope.launch {
      var logged = 0
      timings.collect { list ->
        if (list.size < logged) logged = 0
        list.drop(logged).forEach { Log.i(TAG, "LATENCE ${it.phase}: ${it.ms} ms") }
        logged = list.size
      }
    }
    Log.i(TAG, "Data účtu: ${accountData.sourceLabel}")
    // Předem načíst veřejná data ČS, ať jsou odpovědi do ucha okamžité.
    viewModelScope.launch { transparent?.warmUp() }
    viewModelScope.launch { csasAtms?.warmUp() }
  }

  fun attach(activity: FragmentActivity?) {
    activityRef = activity?.let { WeakReference(it) }
  }

  fun update(change: (Settings) -> Settings) {
    val old = _settings.value
    val new = change(old)
    if (new == old) return
    val rebuild = new.copy(demoMode = old.demoMode, contactPhone = old.contactPhone) != old
    _settings.value = new
    if (!rebuild) return
    stop()
    viewModelScope.launch {
      if (new.camera == CameraMode.MOCK_GLASSES) {
        mock.enable(new.scenario)
        glasses.observe()
      } else if (old.camera == CameraMode.MOCK_GLASSES) {
        glasses.disconnect()
        mock.disable()
      }
      if (new.scenario != old.scenario) mock.setScenario(new.scenario)
    }
    _flow.value = buildFlow(new)
  }

  private fun buildFlow(s: Settings): PaymentFlow {
    val photos: PhotoSource =
        when (s.camera) {
          CameraMode.PHONE_SAMPLE -> FakePhotoSource { sampleBytes(_settings.value.scenario) }
          CameraMode.PHONE_CAMERA -> phoneCamera
          CameraMode.MOCK_GLASSES, CameraMode.GLASSES -> glasses
        }
    val reader: PaymentQrReader =
        if (s.realQrReader) MlKitPaymentQrReader(readInvoiceText = s.readInvoices)
        else FakePaymentQrReader(s.scenario, today)
    val voice: VoiceIO = if (s.voice) androidVoice else ConsoleVoiceIO(listenDelayMs = 60_000)
    val authorizer: Authorizer =
        if (s.biometric) BiometricAuthorizer { activityRef?.get() } else FakeAuthorizer(true)
    return PaymentFlow(
        photos = photos,
        reader = reader,
        guardian = guardian,
        voice = voice,
        authorizer = authorizer,
        bank = csasBank ?: bank,
        phrases = phrases,
        fundsCheck = csasBank,
        // Brýle nepřipojené nebo bez fotky → pokračovat kamerou telefonu.
        fallbackPhotos = if (s.camera == CameraMode.GLASSES) phoneCamera else null,
        actions = actions,
        accountData = accountData,
        history = history,
        location = { if (_settings.value.demoLocation) DEMO_LOCATION else deviceLocation.current() },
        atmFinder = atmFinder,
    )
  }

  private fun sampleBytes(s: DemoData.Scenario): ByteArray =
      getApplication<Application>().assets.open("samples/${s.name}.png").use { it.readBytes() }

  /** Ťuknutí na brýle nebo velké tlačítko: spustí interakci, nebo ji zastaví. */
  fun onTap() {
    if (job?.isActive == true) {
      stop()
      return
    }
    launchInteraction { it.run() }
  }

  /** „Zeptat se banky“: zůstatek a výdaje (ČS sandbox nebo demo data), odpověď hlasem. */
  fun askBank() {
    if (job?.isActive == true) stop()
    launchInteraction { it.askBank() }
  }

  private fun launchInteraction(block: suspend (PaymentFlow) -> Unit) {
    val f = _flow.value
    val useVoice = _settings.value.voice
    job =
        viewModelScope.launch {
          _running.value = true
          if (useVoice) androidVoice.beginInteraction()
          try {
            block(f)
          } finally {
            if (useVoice) androidVoice.endInteraction()
            _running.value = false
          }
        }
  }

  fun stop() {
    job?.cancel()
    job = null
    _flow.value.stop()
    _running.value = false
  }

  fun answer(intent: VoiceIntent) = _flow.value.answer(intent)

  /** Tlačítko „Zavolat Lence“ po varování. Běží-li ještě dotaz, odpoví „ano“; jinak zavolá rovnou. */
  fun callContact() {
    if (job?.isActive == true) {
      answer(VoiceIntent.YES)
      return
    }
    viewModelScope.launch {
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
    viewModelScope.launch { _flow.value.reportFraud() }
  }

  fun registerGlasses(activity: FragmentActivity) {
    glasses.observe()
    glasses.register(activity)
  }

  fun connectGlasses(requestPermission: suspend (Permission) -> PermissionStatus) {
    viewModelScope.launch { glasses.connect(requestPermission) }
  }

  val isIdle: Boolean get() = _flow.value.state.value is FlowState.Idle

  override fun onCleared() {
    stop()
    glasses.disconnect()
    androidVoice.shutdown()
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
