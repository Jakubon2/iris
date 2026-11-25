package cz.druheoci.glasses

import android.content.Context
import android.net.Uri
import android.util.Log
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import com.meta.wearable.dat.mockdevice.api.GlassesModel
import com.meta.wearable.dat.mockdevice.api.MockDeviceKitConfig
import com.meta.wearable.dat.mockdevice.api.MockGlasses as DatMockGlasses
import cz.druheoci.core.fake.DemoData
import java.io.File

/**
 * Simulované brýle (MockDeviceKit). Fotka z „brýlí“ je PNG zvoleného demo scénáře,
 * takže celý tok včetně DAT session a ML Kit jde vyzkoušet bez hardwaru.
 */
class MockGlasses(private val context: Context) {
  private val kit = MockDeviceKit.getInstance(context)
  private var device: DatMockGlasses? = null

  val isEnabled: Boolean get() = kit.isEnabled

  suspend fun enable(scenario: DemoData.Scenario) {
    if (!kit.isEnabled) kit.enable(MockDeviceKitConfig(initiallyRegistered = true))
    val d =
        device
            ?: kit.pairGlasses(GlassesModel.RAYBAN_META)
                .fold(onSuccess = { it }, onFailure = { e, _ -> Log.e(TAG, "pair: $e"); null })
            ?: return
    device = d
    d.powerOn()
    d.unfold()
    d.don()
    setScenario(scenario)
  }

  suspend fun setScenario(scenario: DemoData.Scenario) {
    val d = device ?: return
    d.services.camera.setCapturedImage(sampleUri(scenario))
  }

  fun disable() {
    if (kit.isEnabled) kit.disable()
    device = null
  }

  /** Zkopíruje PNG z assets do cache a vrátí file:// Uri (MockDeviceKit bere Uri). */
  private fun sampleUri(scenario: DemoData.Scenario): Uri {
    val file = File(context.cacheDir, "mock_${scenario.name}.png")
    if (!file.exists()) {
      context.assets.open("samples/${scenario.name}.png").use { input -> file.outputStream().use { input.copyTo(it) } }
    }
    return Uri.fromFile(file)
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
