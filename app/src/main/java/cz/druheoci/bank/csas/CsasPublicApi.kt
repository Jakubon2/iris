package cz.druheoci.bank.csas

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Veřejná API ČS (Places, Transparent accounts, Exchange rates) – stačí hlavička `WEB-API-key`,
 * žádný OAuth token. Sandbox i produkce mají stejné cesty.
 */
internal object CsasPublicApi {
  const val SANDBOX = "https://webapi.developers.erstegroup.com/api/csas/public/sandbox"
  const val PRODUCTION = "https://www.csas.cz/webapi/api"
  private const val TAG = "DruheOci"

  fun base(sandbox: Boolean) = if (sandbox) SANDBOX else PRODUCTION

  /** GET → tělo odpovědi. Loguje jen cestu a status, ne obsah. */
  suspend fun get(url: String, apiKey: String, timeoutMs: Int): String =
      withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
          c.connectTimeout = timeoutMs
          c.readTimeout = timeoutMs
          c.setRequestProperty("WEB-API-key", apiKey)
          c.setRequestProperty("Accept", "application/json")
          val status = c.responseCode
          Log.i(TAG, "ČS ${URL(url).path}: HTTP $status")
          if (status !in 200..299) throw CsasException(status, null)
          c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
          c.disconnect()
        }
      }
}
