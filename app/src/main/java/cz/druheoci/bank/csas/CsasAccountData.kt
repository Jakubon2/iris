package cz.druheoci.bank.csas

import android.util.Log
import cz.druheoci.core.AccountData
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Chyba volání API (HTTP status + kód chyby z těla, pokud je). Tělo se neloguje (osobní údaje). */
class CsasException(val status: Int, val errorCode: String?) :
    IOException("ČS API: HTTP $status${errorCode?.let { " ($it)" } ?: ""}")

/**
 * ČS Premium Accounts API v3 – data účtu pro „Kolik mám na účtu?“ a „Kolik jsem utratila?“.
 *
 * - Hlavičky: `WEB-API-key` (klíč z developers.erstegroup.com) a `Authorization: Bearer <access_token>`
 *   (token získaný jednou přes tools/csas/get_token.sh).
 * - Sandbox vrací jen statická data. Produkce funguje pro osobní účet fyzické osoby bez licence.
 * - Používá se první účet v CZK (nebo [accountId], když je zadané).
 * - Odpovědi se cachují 60 s (demo bez zbytečných volání, rychlá odpověď do ucha).
 * - Žádná data se neposílají dál (žádné LLM). Loguje se jen URL cesta a HTTP status.
 */
class CsasAccountData(
    private val apiKey: String,
    /** Platný access token (CsasSession ho obnovuje z refresh tokenu); null = nepřihlášeno. */
    private val accessToken: suspend () -> String?,
    private val sandbox: Boolean = true,
    private val accountId: String? = null,
) : AccountData {
  override val sourceLabel: String =
      if (sandbox) "API České spořitelny (sandbox)" else "API České spořitelny"

  private val baseUrl = if (sandbox) SANDBOX_URL else PRODUCTION_URL
  private val cache = ConcurrentHashMap<String, Pair<Long, String>>()
  private val accountMutex = Mutex()
  private var resolvedAccount: CsasAccount? = null

  /** Všechny účty klienta (první stránka stačí pro demo). */
  suspend fun accounts(): List<CsasAccount> = CsasJson.accounts(get("/my/accounts?size=50")).items

  override suspend fun balance(): Balance {
    val id = account().id
    return CsasJson.balance(get("/my/accounts/${enc(id)}/balance"))
        ?: throw CsasException(200, "NO_BALANCE")
  }

  override suspend fun transactions(from: LocalDate, to: LocalDate): List<AccountTransaction> {
    val id = account().id
    val out = mutableListOf<AccountTransaction>()
    var page: Int? = 0
    var pages = 0
    while (page != null && pages < MAX_PAGES) {
      val json =
          get("/my/accounts/${enc(id)}/transactions?fromDate=$from&toDate=$to&size=$PAGE_SIZE&page=$page")
      val p = CsasJson.transactions(json)
      out += p.items
      page = p.nextPage?.takeIf { it > page!! }
      pages++
    }
    return out.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
  }

  private suspend fun account(): CsasAccount =
      accountMutex.withLock {
        resolvedAccount?.let { return it }
        val all = accounts()
        val pick =
            (accountId?.let { id -> all.firstOrNull { it.id == id } }
                ?: all.firstOrNull { it.currency == "CZK" }
                ?: all.firstOrNull())
                ?: throw CsasException(200, "NO_ACCOUNT")
        resolvedAccount = pick
        pick
      }

  private suspend fun get(path: String): String {
    val token = accessToken() ?: throw CsasException(401, "NOT_LOGGED_IN")
    return withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache[path]?.let { (at, body) -> if (now - at < CACHE_MS) return@withContext body }
        val conn = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
          conn.requestMethod = "GET"
          conn.connectTimeout = TIMEOUT_MS
          conn.readTimeout = TIMEOUT_MS
          conn.setRequestProperty("Accept", "application/json")
          conn.setRequestProperty("WEB-API-key", apiKey)
          conn.setRequestProperty("Authorization", "Bearer $token")
          val status = conn.responseCode
          val stream = if (status in 200..299) conn.inputStream else conn.errorStream
          val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
          Log.i(TAG, "ČS API ${path.substringBefore('?')} → HTTP $status")
          if (status !in 200..299) throw CsasException(status, errorCode(body))
          cache[path] = now to body
          body
        } finally {
          conn.disconnect()
        }
      }
  }

  /** {"status":412,"errors":[{"error":"KEY_MISSING"}]} → "KEY_MISSING". */
  private fun errorCode(body: String): String? =
      runCatching {
            org.json.JSONObject(body).optJSONArray("errors")?.optJSONObject(0)?.optString("error")?.ifBlank { null }
          }
          .getOrNull()

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

  companion object {
    private const val TAG = "DruheOci"
    const val SANDBOX_URL = "https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v3/accounts"
    const val PRODUCTION_URL = "https://www.csas.cz/webapi/api/v3/accounts"
    private const val CACHE_MS = 60_000L
    private const val TIMEOUT_MS = 10_000
    private const val PAGE_SIZE = 200
    private const val MAX_PAGES = 5

    /** Má smysl ji používat? (klíč i token vyplněné v local.properties) */
    fun isConfigured(apiKey: String, accessToken: String) = apiKey.isNotBlank() && accessToken.isNotBlank()
  }
}
