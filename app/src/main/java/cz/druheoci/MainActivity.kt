package cz.druheoci

import android.Manifest
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.MainScreen
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** FragmentActivity kvůli BiometricPrompt. Obrazovka zůstává rozsvícená (demo, žádná služba na popředí). */
class MainActivity : FragmentActivity() {
  private val vm: MainViewModel by viewModels()

  private val androidPermissions =
      registerForActivityResult(RequestMultiplePermissions()) { result ->
        Log.i(TAG, "oprávnění: $result")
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

  private fun initWearables() {
    if (wearablesInitialized) return
    Wearables.initialize(applicationContext)
    wearablesInitialized = true
    vm.glasses.observe()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    vm.attach(this)
    androidPermissions.launch(
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ))
    setContent {
      MainScreen(
          vm = vm,
          onRegisterGlasses = {
            initWearables()
            vm.registerGlasses(this)
          },
          onConnectGlasses = {
            initWearables()
            vm.connectGlasses(::requestWearablesPermission)
          },
      )
    }
  }

  override fun onDestroy() {
    vm.attach(null)
    super.onDestroy()
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
