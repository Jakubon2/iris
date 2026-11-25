package cz.druheoci.bank.csas

import android.content.Context
import android.net.Uri
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Přihlášení ke Spořitelně (OAuth2 code grant) a obnova tokenů.
 *
 * - [authUrl] se otevře v WebView v aplikaci (ui/CsasLoginScreen). Po Confirm sandbox přesměruje na
 *   registrovanou adresu https://localhost/callback?code=… – WebView ji zachytí a předá kód do [exchangeCode].
 * - Access token platí 300 s, refresh token 180 dní. Refresh token se ukládá do SharedPreferences
 *   (prototyp, jen sandbox; produkce = EncryptedFile/Keystore a výměna kódu na backendu, ne client_secret v aplikaci).
 * - Do logu jde jen stav, nikdy tokeny.
 */
class CsasSession(
    context: Context,
    val apiKey: String,
    private val clientId: String,
    private val clientSecret: String,
    val sandbox: Boolean = true,
) {
  private val prefs = context.getSharedPreferences("csas", Context.MODE_PRIVATE)
  private val mutex = Mutex()
  private var accessToken: String? = null
  private var accessExpiresAt = 0L

  private val _loggedIn = MutableStateFlow(prefs.getString(KEY_REFRESH, null) != null)
  /** true = máme refresh token (klient se přihlásil a dal Confirm). */
  val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

  val isConfigured: Boolean get() = apiKey.isNotBlank() && clientId.isNotBlank() && clientSecret.isNotBlank()

  val authUrl: String
    get() =
        "$IDP/auth?client_id=${enc(clientId)}&redirect_uri=${enc(REDIRECT_URI)}" +
            "&response_type=code&access_type=offline&state=druheoci"

  /** Je to návrat z přihlášení? Vrátí kód, jinak null. */
  fun codeFrom(url: String): String? {
    if (!url.startsWith(REDIRECT_URI)) return null
    return Uri.parse(url).getQueryParameter("code")
  }

  suspend fun exchangeCode(code: String): Boolean =
      mutex.withLock {
        val json =
            postToken(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to REDIRECT_URI,
            ) ?: return false
        store(json)
        true
      }

  /** Platný access token; když vypršel, obnoví ho z refresh tokenu. null = nepřihlášeno / chyba. */
  suspend fun accessToken(): String? =
      mutex.withLock {
        val now = System.currentTimeMillis()
        accessToken?.let { if (now < accessExpiresAt - 20_000) return it }
        val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
        val json = postToken("grant_type" to "refresh_token", "refresh_token" to refresh) ?: return null
        store(json)
        accessToken
      }

  fun logout() {
    prefs.edit().remove(KEY_REFRESH).apply()
    accessToken = null
    _loggedIn.value = false
  }

  private fun store(json: JSONObject) {
    accessToken = json.optString("access_token").ifBlank { null }
    accessExpiresAt = System.currentTimeMillis() + json.optLong("expires_in", 300) * 1000
    json.optString("refresh_token").ifBlank { null }?.let { prefs.edit().putString(KEY_REFRESH, it).apply() }
    _loggedIn.value = prefs.getString(KEY_REFRESH, null) != null
    Log.i(TAG, "ČS přihlášení: token obnoven, platnost ${json.optLong("expires_in")} s")
  }

  private suspend fun postToken(vararg params: Pair<String, String>): JSONObject? =
      withContext(Dispatchers.IO) {
        val body =
            (params.toList() + listOf("client_id" to clientId, "client_secret" to clientSecret)).joinToString("&") {
              "${it.first}=${enc(it.second)}"
            }
        val conn = URL("$IDP/token").openConnection() as HttpURLConnection
        try {
          conn.requestMethod = "POST"
          conn.doOutput = true
          conn.connectTimeout = 8_000
          conn.readTimeout = 8_000
          conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
          conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
          val status = conn.responseCode
          val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
          if (status !in 200..299) {
            // Pozor: sandbox v chybě vrací zpět i odeslaná data – nelogovat tělo.
            Log.w(TAG, "ČS /token → HTTP $status")
            return@withContext null
          }
          JSONObject(text).takeIf { it.has("access_token") }
        } catch (e: Exception) {
          Log.w(TAG, "ČS /token selhal: ${e.javaClass.simpleName}")
          null
        } finally {
          conn.disconnect()
        }
      }

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

  companion object {
    private const val TAG = "DruheOci"
    private const val KEY_REFRESH = "refresh_token"
    const val REDIRECT_URI = "https://localhost/callback"
    const val IDP = "https://webapi.developers.erstegroup.com/api/csas/sandbox/v1/sandbox-idp"
  }
}
