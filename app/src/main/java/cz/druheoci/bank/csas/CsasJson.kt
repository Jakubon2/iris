package cz.druheoci.bank.csas

import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Účet z GET /my/accounts. */
data class CsasAccount(val id: String, val iban: String?, val currency: String, val name: String?)

/** Jedna stránka odpovědi; nextPage = null → poslední stránka. */
data class CsasPage<T>(val items: List<T>, val nextPage: Int?)

/**
 * Čisté parsování odpovědí ČS Premium Accounts API v3 (schéma: tools/csas/accounts-v3-openapi.yaml,
 * ukázky: tools/csas/samples/). Bez sítě, bez Androidu kromě org.json (na JVM je API shodné s org.json:json).
 *
 * - Částky jsou v API absolutní hodnoty (number), znaménko určuje creditDebitIndicator (DBIT = odchozí / záporný).
 * - Zůstatek: preferujeme CLAV (disponibilní), jinak CLBD (účetní).
 */
object CsasJson {
  fun accounts(json: String): CsasPage<CsasAccount> {
    val root = JSONObject(json)
    val arr = root.optJSONArray("accounts") ?: JSONArray()
    val items =
        (0 until arr.length()).mapNotNull { i ->
          val a = arr.optJSONObject(i) ?: return@mapNotNull null
          val id = a.optString("id").ifBlank { return@mapNotNull null }
          CsasAccount(
              id = id,
              iban = a.optJSONObject("identification")?.optString("iban")?.ifBlank { null },
              currency = a.optString("currency", "CZK").ifBlank { "CZK" },
              name = a.optString("nameI18N").ifBlank { null } ?: a.optString("productI18N").ifBlank { null },
          )
        }
    return CsasPage(items, nextPage(root))
  }

  fun balance(json: String): Balance? {
    val arr = JSONObject(json).optJSONArray("balances") ?: return null
    val all = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    fun code(b: JSONObject) = b.optJSONObject("type")?.optJSONObject("codeOrProprietary")?.optString("code")
    val pick = all.firstOrNull { code(it) == "CLAV" } ?: all.firstOrNull { code(it) == "CLBD" } ?: all.firstOrNull() ?: return null
    val amount = pick.optJSONObject("amount") ?: return null
    val minor = toMinor(amount.opt("value")) ?: return null
    val signed = if (pick.optString("creditDebitIndicator") == "DBIT") -minor else minor
    return Balance(signed, amount.optString("currency", "CZK").ifBlank { "CZK" })
  }

  fun transactions(json: String): CsasPage<AccountTransaction> {
    val root = JSONObject(json)
    val arr = root.optJSONArray("transactions") ?: JSONArray()
    val items = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::transaction) }
    return CsasPage(items, nextPage(root))
  }

  private fun transaction(t: JSONObject): AccountTransaction? {
    val amount = t.optJSONObject("amount") ?: return null
    val minor = toMinor(amount.opt("value")) ?: return null
    val outgoing = t.optString("creditDebitIndicator") == "DBIT"
    val date =
        dateOf(t.optJSONObject("bookingDate")) ?: dateOf(t.optJSONObject("valueDate")) ?: return null
    val details = t.optJSONObject("entryDetails")?.optJSONObject("transactionDetails")
    val parties = details?.optJSONObject("relatedParties")
    // U odchozí platby je protistrana věřitel (creditor), u příchozí dlužník (debtor).
    val counterparty =
        listOfNotNull(
                parties?.optJSONObject(if (outgoing) "creditor" else "debtor")?.optString("name"),
                parties?.optJSONObject("proprietary")?.optJSONObject("party")?.optString("name"),
                details?.optJSONObject("remittanceInformation")?.optString("unstructured"),
                details?.optString("additionalRemittanceInformation"),
            )
            .firstOrNull { it.isNotBlank() }
    val category = details?.optString("additionalTransactionInformation")?.ifBlank { null }
    return AccountTransaction(date, if (outgoing) -minor else minor, counterparty, category)
  }

  private fun dateOf(o: JSONObject?): LocalDate? {
    val s = o?.optString("date")?.ifBlank { null } ?: o?.optString("dateTime")?.ifBlank { null } ?: return null
    return runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
  }

  private fun nextPage(root: JSONObject): Int? =
      if (root.has("nextPage") && !root.isNull("nextPage")) root.optInt("nextPage") else null

  /** 4520.15 → 452015 přes BigDecimal (bez chyb plovoucí čárky). */
  internal fun toMinor(value: Any?): Long? {
    if (value == null || value == JSONObject.NULL) return null
    return runCatching { BigDecimal(value.toString()).abs().setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact() }
        .getOrNull()
  }
}
