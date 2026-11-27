package cz.druheoci

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import cz.druheoci.flow.MainViewModel
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.ui.AppCallbacks
import cz.druheoci.ui.MainScreen
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * FragmentActivity kvůli BiometricPrompt. Stav aplikace drží ViewModel na úrovni Application (AppGraph),
 * sdílený se službou na pozadí – ťuknutí na brýle funguje i se zhasnutým telefonem.
 */
class MainActivity : FragmentActivity() {
  private val vm: MainViewModel by lazy { cz.druheoci.service.AppGraph.vm(this) }

  /** Udělená systémová oprávnění (pro průvodce). */
  private val grantedPermissions = MutableStateFlow<Set<String>>(emptySet())

  private val androidPermissions =
      registerForActivityResult(RequestMultiplePermissions()) { result ->
        Log.i(TAG, "oprávnění: $result")
        grantedPermissions.value = grantedNow()
        if (result[Manifest.permission.BLUETOOTH_CONNECT] != false) initWearables()
      }

  // Oprávnění brýlí (kamera) se povoluje v aplikaci Meta AI.
  private var wearablesContinuation: CancellableContinuation<PermissionStatus>? = null
  private val wearablesMutex = Mutex()
  private val wearablesPermission =
      registerForActivityResult(Wearables.RequestPermissionContract()) { result ->
        wearablesContinuation?.resume(result.getOrDefault(PermissionStatus.Denied))
        wearablesContinuation = null
      }

  private suspend fun requestWearablesPermission(p: Permission): PermissionStatus =
      wearablesMutex.withLock {
        suspendCancellableCoroutine { cont ->
          wearablesContinuation = cont
          cont.invokeOnCancellation { wearablesContinuation = null }
          wearablesPermission.launch(p)
        }
      }

  /** Příznak je globální (WearablesInit) – aktivita se znovu vytváří, SDK se inicializuje jen jednou za proces. */
  private val wearablesInitialized: Boolean
    get() = cz.druheoci.glasses.WearablesInit.initialized

  private fun initWearables() {
    val wasReady = wearablesInitialized
    if (!cz.druheoci.glasses.WearablesInit.ensure(this)) return
    vm.glasses.observe()
    if (!wasReady) vm.glasses.handleIntent(this, intent)
  }

  private fun neededPermissions(): Array<String> =
      buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            // Poppy: varování před podvodnou SMS (sms/SmsScamReceiver).
            add(Manifest.permission.RECEIVE_SMS)
            // „Zavolat Lence“ po varování – skutečný hovor (bank/AppActions).
            add(Manifest.permission.CALL_PHONE)
          }
          .toTypedArray()

  private fun grantedNow(): Set<String> =
      neededPermissions().filter { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }.toSet()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Světlé systémové lišty i v tmavém režimu telefonu (Iris je vždy světlá) – jinak bílé ikony na bílé.
    enableEdgeToEdge(
        statusBarStyle = androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        navigationBarStyle = androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
    )
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    vm.attach(this)
    showOverLockScreenIfAuth(intent)
    grantedPermissions.value = grantedNow()
    // Při prvním spuštění žádá o oprávnění průvodce (s vysvětlením); později už jen tiše doplníme.
    if (vm.profile.value.onboardingDone && grantedNow().size < neededPermissions().size) {
      androidPermissions.launch(neededPermissions())
    }
    initWearables()
    val callbacks =
        AppCallbacks(
            requestPermissions = { androidPermissions.launch(neededPermissions()) },
            grantedPermissions = grantedPermissions,
            allPermissions = neededPermissions().toList(),
            registerGlasses = {
              initWearables()
              vm.registerGlasses(this)
            },
            connectGlasses = {
              initWearables()
              vm.connectGlasses(::requestWearablesPermission)
            },
            fixGlasses = { issue -> fixGlasses(issue) },
            openActivity = { i -> runCatching { startActivity(i) } },
            setBackgroundService = { on -> vm.setBackgroundService(on) },
        )
    setContent { MainScreen(vm = vm, callbacks = callbacks) }
  }

  private fun fixGlasses(issue: GlassesIssue) {
    initWearables()
    when (issue) {
      GlassesIssue.NO_PERMISSION -> vm.connectGlasses(::requestWearablesPermission)
      GlassesIssue.NOT_CONNECTED -> vm.glasses.reconnect()
      GlassesIssue.THERMAL, GlassesIssue.BATTERY_LOW -> Unit
      else -> vm.glasses.openFix(this, issue)
    }
  }

  override fun onResume() {
    super.onResume()
    vm.onActivityResumed()
    grantedPermissions.value = grantedNow()
    if (wearablesInitialized) vm.glasses.onAppResumed()
    // Po průvodci držet aplikaci připravenou i na pozadí (služba typu microphone jde spustit jen z popředí).
    if (vm.profile.value.onboardingDone && !vm.serviceRunning.value && grantedNow().contains(Manifest.permission.BLUETOOTH_CONNECT)) {
      vm.setBackgroundService(true)
    }
  }

  override fun onPause() {
    vm.onActivityPaused()
    super.onPause()
  }

  /** Demo režim: tlačítka hlasitosti = skrytý ovladač Ano/Ne. */
  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (cz.druheoci.ui.DemoKeys.handle(keyCode, vm)) return true
    return super.onKeyDown(keyCode, event)
  }

  /** Otevření z oznámení „Potvrďte platbu“ – ukázat se i přes zamčenou obrazovku a rozsvítit ji. */
  private fun showOverLockScreenIfAuth(i: Intent?) {
    if (i?.getBooleanExtra(cz.druheoci.service.AuthNotifier.EXTRA_AUTH, false) != true) return
    if (Build.VERSION.SDK_INT >= 27) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    showOverLockScreenIfAuth(intent)
    if (wearablesInitialized) vm.glasses.handleIntent(this, intent)
  }

  override fun onDestroy() {
    // Jen pokud je připojená právě tahle instance – nová aktivita (návrat z oznámení, změna motivu)
    // se mohla připojit dřív, než se stará zničila.
    vm.detach(this)
    super.onDestroy()
  }

  companion object {
    private const val TAG = "Iris"
  }
}
