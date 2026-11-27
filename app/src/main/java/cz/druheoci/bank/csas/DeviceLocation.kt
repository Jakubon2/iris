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
 * Pro „Kde je bankomat?“ – vždy skutečná poloha (žádná demo poloha). Bez oprávnění, s vypnutou polohou
 * nebo po vypršení času vrací null; volá se z korutiny a nikdy neblokuje hlavní vlákno.
 */
class DeviceLocation(private val context: Context) {
  private val lm = context.getSystemService(LocationManager::class.java)

  fun hasPermission(): Boolean =
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

  /** [timeoutMs] je celkový rozpočet na čerstvou polohu (všechny zdroje dohromady), pak poslední známá. */
  @SuppressLint("MissingPermission")
  suspend fun current(timeoutMs: Long = 5_000): Pair<Double, Double>? {
    if (!hasPermission() || lm == null) return null
    val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val fresh = withTimeoutOrNull(timeoutMs) {
        var found: Location? = null
        for (p in providers) {
          found = runCatching { currentFrom(p) }.getOrNull()
          if (found != null) break
        }
        found
      }
      if (fresh != null) return fresh.latitude to fresh.longitude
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
