package cz.druheoci.bank.csas

import cz.druheoci.core.ExchangeRates
import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONArray

/** Kurzy z ČS Exchange rates API v2 (jen WEB-API-key). Střední kurz (currMid) za 1 jednotku, cache 1 h. */
class CsasExchangeRates(private val apiKey: String, private val sandbox: Boolean, private val fallback: ExchangeRates) :
    ExchangeRates {
  @Volatile private var cache: Pair<Long, Map<String, Long>>? = null

  override suspend fun czkFor(currency: String): Long? {
    val code = currency.uppercase()
    return runCatching { rates()[code] }.getOrNull() ?: fallback.czkFor(code)
  }

  private suspend fun rates(): Map<String, Long> {
    cache?.let { (at, m) -> if (System.currentTimeMillis() - at < 3_600_000) return m }
    val body = CsasPublicApi.get(CsasPublicApi.base(sandbox) + "/v2/rates/exchangerates", apiKey, 5_000)
    val arr = JSONArray(body)
    val map = HashMap<String, Long>()
    for (i in 0 until arr.length()) {
      val o = arr.getJSONObject(i)
      val mid = o.optDouble("currMid", o.optDouble("valMid", Double.NaN))
      val amount = o.optInt("amount", 1).coerceAtLeast(1)
      if (mid.isNaN() || mid <= 0) continue
      map[o.optString("shortName")] =
          BigDecimal(mid.toString()).multiply(BigDecimal(100)).divide(BigDecimal(amount), 0, RoundingMode.HALF_UP).toLong()
    }
    cache = System.currentTimeMillis() to map
    return map
  }
}
