package cz.druheoci.bank.csas

import android.util.Log
import cz.druheoci.core.Iban
import cz.druheoci.core.VerifiedAccount
import cz.druheoci.core.VerifiedAccounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * Registr transparentních účtů ČS (Public – Transparent accounts API v3, jen `WEB-API-key`).
 * Veřejná data: u těchto účtů banka smí říct, komu patří.
 *
 * Stáhne všechny stránky jednou (`GET /v3/transparentAccounts/?page=N&size=50`) a drží mapu
 * normalizovaný IBAN → název. Sandbox vrací pořád stejnou první stránku (50 účtů) – stránkování
 * proto končí, jakmile stránka nepřinese nový účet. Při chybě vrací null a zkusí to znovu za minutu.
 */
class CsasTransparentAccounts(
    private val apiKey: String,
    private val sandbox: Boolean = true,
    private val timeoutMs: Int = 4_000,
) : VerifiedAccounts, cz.druheoci.core.PayeeRegistry {
  private val mutex = Mutex()
  private var cache: Map<String, String>? = null
  private var failedAt = 0L

  val sourceLabel = "Registr transparentních účtů ČS" + if (sandbox) " (sandbox)" else ""

  override suspend fun lookup(iban: String): VerifiedAccount? {
    val map = load() ?: return null
    val n = Iban.normalize(iban)
    return map[n]?.let { VerifiedAccount(n, it, sourceLabel) }
  }

  /** Kontrakt v2: jméno majitele transparentního účtu (veřejný registr), jinak null. */
  override suspend fun holderName(iban: String): String? = lookup(iban)?.name

  /** Předem načíst (při startu aplikace), ať je lookup při platbě okamžitý. */
  suspend fun warmUp(): Int = load()?.size ?: 0

  private suspend fun load(): Map<String, String>? =
      mutex.withLock {
        cache?.let { return it }
        if (System.currentTimeMillis() - failedAt < RETRY_MS) return null
        try {
          val out = LinkedHashMap<String, String>()
          var page = 0
          while (page < MAX_PAGES) {
            val body = CsasPublicApi.get("${CsasPublicApi.base(sandbox)}/v3/transparentAccounts/?page=$page&size=50", apiKey, timeoutMs)
            val parsed = parsePage(body)
            val before = out.size
            parsed.accounts.forEach { (iban, name) -> out.putIfAbsent(iban, name) }
            page++
            if (out.size == before || parsed.pageCount <= page) break
          }
          Log.i(TAG, "Transparentní účty: ${out.size}")
          cache = out
          out
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Transparentní účty nedostupné: ${e.message}")
          failedAt = System.currentTimeMillis()
          null
        }
      }

  internal data class Page(val pageCount: Int, val accounts: List<Pair<String, String>>)

  companion object {
    private const val TAG = "DruheOci"
    private const val MAX_PAGES = 20
    private const val RETRY_MS = 60_000L

    /** `{"pageCount":8,"accounts":[{"iban":"CZ80 0800 …","name":" Nadační fond …"}]}` */
    internal fun parsePage(body: String): Page {
      val o = JSONObject(body)
      val arr = o.optJSONArray("accounts")
      val list = mutableListOf<Pair<String, String>>()
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val a = arr.getJSONObject(i)
          val iban = Iban.normalize(a.optString("iban"))
          val name = a.optString("name").trim()
          if (iban.isNotEmpty() && name.isNotEmpty()) list += iban to name
        }
      }
      return Page(o.optInt("pageCount", 1), list)
    }
  }
}
