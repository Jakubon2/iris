package cz.druheoci.glasses

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.meta.wearable.dat.core.Wearables

/**
 * Jediné místo, které inicializuje Meta Wearables SDK – a pamatuje si to pro celý proces.
 *
 * Proč: ViewModel žije na úrovni aplikace (sdílí ho služba), ale MainActivity se znovu vytváří
 * (změna motivu, velikosti písma, návrat z Meta AI). Příznak v aktivitě by vedl k opakované
 * inicializaci. A volání Wearables.* před initialize (např. „Propojit v Meta AI“ bez oprávnění
 * Bluetooth) by aplikaci shodilo.
 */
object WearablesInit {
  private const val TAG = "DruheOci"

  @Volatile
  var initialized: Boolean = false
    private set

  /** Inicializuje SDK, pokud je uděleno BLUETOOTH_CONNECT. Vrací, jestli je SDK připravené. */
  @Synchronized
  fun ensure(context: Context): Boolean {
    if (initialized) return true
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
      Log.i(TAG, "Wearables: čekám na oprávnění Bluetooth")
      return false
    }
    try {
      Wearables.initialize(context.applicationContext).onFailure { e, _ -> Log.w(TAG, "Wearables.initialize: $e") }
      // I když SDK vrátí chybu (např. už inicializováno), další volání už výjimku nehodí – bereme jako připravené.
      initialized = true
    } catch (e: Exception) {
      Log.w(TAG, "Wearables.initialize selhalo: ${e.javaClass.simpleName}")
    }
    return initialized
  }

  /** MockDeviceKit inicializuje SDK sám (při enable). */
  fun markInitializedByMock() {
    initialized = true
  }
}
