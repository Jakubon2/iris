package cz.druheoci

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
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

/** FragmentActivity kvůli BiometricPrompt. Obrazovka zůstává rozsvícená (demo, žádná služba na popředí). */
class MainActivity : FragmentActivity() {
  private val vm: MainViewModel by viewModels()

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

  private var wearablesInitialized = false
  private val mediaClaim by lazy { cz.druheoci.glasses.MediaButtonClaim(this) { vm.glasses.externalTap() } }

  private fun initWearables() {
    if (wearablesInitialized) return
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
    Wearables.initialize(applicationContext)
    wearablesInitialized = true
    vm.glasses.observe()
    vm.glasses.handleIntent(this, intent)
  }

  private fun neededPermissions(): Array<String> =
      buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
          }
          .toTypedArray()

  private fun grantedNow(): Set<String> =
      neededPermissions().filter { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }.toSet()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    vm.attach(this)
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
    mediaClaim.claim()
    grantedPermissions.value = grantedNow()
    if (wearablesInitialized) vm.glasses.onAppResumed()
  }

  override fun onPause() {
    mediaClaim.release()
    super.onPause()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (wearablesInitialized) vm.glasses.handleIntent(this, intent)
  }

  override fun onDestroy() {
    mediaClaim.destroy()
    vm.attach(null)
    super.onDestroy()
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
