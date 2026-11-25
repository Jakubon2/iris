package cz.druheoci.bank.csas

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Poloha telefonu bez Google Play services: LocationManager (aktuální poloha, jinak poslední známá).
 * Pro „Kde je bankomat?“. Demo poloha se volí v MainViewModel (Settings.demoLocation).
 */
class DeviceLocation(private val context: Context) {
  private val lm = context.getSystemService(LocationManager::class.java)

  fun hasPermission(): Boolean =
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

  @SuppressLint("MissingPermission")
  suspend fun current(timeoutMs: Long = 5_000): Pair<Double, Double>? {
    if (!hasPermission()) return null
    val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      for (p in providers) {
        val loc = withTimeoutOrNull(timeoutMs) { currentFrom(p) }
        if (loc != null) return loc.latitude to loc.longitude
      }
    }
    val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    return last?.let { it.latitude to it.longitude }
  }

  @SuppressLint("MissingPermission")
  private suspend fun currentFrom(provider: String): Location? = suspendCancellableCoroutine { cont ->
    val signal = CancellationSignal()
    cont.invokeOnCancellation { signal.cancel() }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc -> if (cont.isActive) cont.resume(loc) }
    } else if (cont.isActive) cont.resume(null)
  }
}
