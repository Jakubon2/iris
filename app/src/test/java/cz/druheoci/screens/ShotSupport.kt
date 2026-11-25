package cz.druheoci.screens

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import cz.druheoci.flow.MainViewModel
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.ui.AppCallbacks
import cz.druheoci.ui.theme.DruheOciTheme
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.shadows.ShadowLooper

/** Výstup snímků: docs/screenshots (relativně k modulu app). */
const val SHOT_DIR = "../docs/screenshots"

fun newVm(): MainViewModel {
  val app = ApplicationProvider.getApplicationContext<Application>()
  // ML Kit se v aplikaci inicializuje přes ContentProvider; v Robolectricu ručně.
  com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(app)
  return MainViewModel(app)
}

fun fakeCallbacks(): AppCallbacks =
    AppCallbacks(
        requestPermissions = {},
        grantedPermissions = MutableStateFlow(emptySet()),
        allPermissions = listOf("android.permission.BLUETOOTH_CONNECT", "android.permission.RECORD_AUDIO", "android.permission.CAMERA"),
        registerGlasses = {},
        connectGlasses = {},
        fixGlasses = { _: GlassesIssue -> },
        openActivity = {},
    )

@Composable
fun Themed(fontScale: Float = 1f, dark: Boolean? = null, content: @Composable () -> Unit) {
  val d = LocalDensity.current
  CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
    if (dark == null) DruheOciTheme { content() } else DruheOciTheme(dark = dark) { content() }
  }
}

fun idle(ms: Long = 0) {
  if (ms > 0) ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS) else ShadowLooper.idleMainLooper()
}

fun ComposeContentTestRule.shot(name: String) {
  waitForIdle()
  onRoot().captureRoboImage("$SHOT_DIR/$name.png")
}
