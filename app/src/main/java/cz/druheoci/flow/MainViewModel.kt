package cz.druheoci.flow

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import cz.druheoci.bank.BiometricAuthorizer
import cz.druheoci.core.Authorizer
import cz.druheoci.core.FlowState
import cz.druheoci.core.Guardian
import cz.druheoci.core.PaymentFlow
import cz.druheoci.core.PaymentQrReader
import cz.druheoci.core.Phrases
import cz.druheoci.core.PhotoSource
import cz.druheoci.core.UserProfile
import cz.druheoci.core.VoiceIO
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.ButtonTrigger
import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import cz.druheoci.glasses.DatGlasses
import cz.druheoci.glasses.MockGlasses
import cz.druheoci.qr.MlKitPaymentQrReader
import cz.druheoci.voice.AndroidVoiceIO
import java.lang.ref.WeakReference
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CameraMode(val label: String) {
  PHONE_SAMPLE("Vzorový obrázek"),
  MOCK_GLASSES("Simulované brýle"),
  GLASSES("Skutečné brýle"),
}

data class Settings(
    val camera: CameraMode = CameraMode.PHONE_SAMPLE,
    val scenario: DemoData.Scenario = DemoData.Scenario.O2,
    /** false = čtečka QR se nepoužije a vrátí rovnou zvolený scénář. */
    val realQrReader: Boolean = true,
    val voice: Boolean = true,
    val biometric: Boolean = true,
    val demoMode: Boolean = false,
)

/**
 * Ruční wiring (AppContainer) + držení toku platby. Při změně nastavení se tok sestaví znovu.
 * Banka je VŽDY falešná.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {
  private val _settings = MutableStateFlow(Settings())
  val settings: StateFlow<Settings> = _settings.asStateFlow()

  val glasses = DatGlasses(viewModelScope)
  private val mock = MockGlasses(app)
  val button = ButtonTrigger()
  private val androidVoice by lazy { AndroidVoiceIO(app) }
  val voiceStatus: StateFlow<String> get() = androidVoice.status

  private val bank = FakeBank()
  private val today = { java.time.LocalDate.now() }
  private val guardian = Guardian(FakePaymentHistory(today()), FakeReportedAccounts(), today)
  private val phrases = Phrases(UserProfile(), today)
  private val mlKit by lazy { MlKitPaymentQrReader() }

  private var activityRef: WeakReference<FragmentActivity>? = null
  private var job: Job? = null

  private val _flow = MutableStateFlow(buildFlow(_settings.value))
  val flow: StateFlow<PaymentFlow> = _flow.asStateFlow()

  private val _running = MutableStateFlow(false)
  val running: StateFlow<Boolean> = _running.asStateFlow()

  init {
    viewModelScope.launch { merge(button.taps, glasses.taps).collect { onTap() } }
  }

  fun attach(activity: FragmentActivity?) {
    activityRef = activity?.let { WeakReference(it) }
  }

  fun update(change: (Settings) -> Settings) {
    val old = _settings.value
    val new = change(old)
    if (new == old) return
    stop()
    _settings.value = new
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
          CameraMode.MOCK_GLASSES, CameraMode.GLASSES -> glasses
        }
    val reader: PaymentQrReader =
        if (s.realQrReader) mlKit else FakePaymentQrReader(s.scenario, today)
    val voice: VoiceIO = if (s.voice) androidVoice else ConsoleVoiceIO(listenDelayMs = 60_000)
    val authorizer: Authorizer =
        if (s.biometric) BiometricAuthorizer { activityRef?.get() } else FakeAuthorizer(true)
    return PaymentFlow(photos, reader, guardian, voice, authorizer, bank, phrases)
  }

  private fun sampleBytes(s: DemoData.Scenario): ByteArray =
      getApplication<Application>().assets.open("samples/${s.name}.png").use { it.readBytes() }

  /** Ťuknutí na brýle nebo velké tlačítko: spustí interakci, nebo ji zastaví. */
  fun onTap() {
    if (job?.isActive == true) {
      stop()
      return
    }
    val f = _flow.value
    val useVoice = _settings.value.voice
    job =
        viewModelScope.launch {
          _running.value = true
          if (useVoice) androidVoice.beginInteraction()
          try {
            f.run()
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
}
