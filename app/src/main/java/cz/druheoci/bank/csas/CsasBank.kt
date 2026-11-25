package cz.druheoci.bank.csas

import android.util.Log
import cz.druheoci.core.Bank
import cz.druheoci.core.FundsCheck
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.PaymentResult
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Platba přes ČS Premium Payments API v1 (sandbox) + kontrola dostatku peněz.
 *
 * Tok: POST /my/payments → signInfo.signId (+ hash) → GET /my/payments/federate/sign/{signId}/hash/{hash}
 * → URL federované autorizace (obrazovka „Potvrďte v Georgi“, [signUrl]) → poll GET /my/payments/sign/poll/{pollId}
 * každé 2 s, max 90 s → Paid / Rejected.
 *
 * Tvar požadavků je podle Českého standardu pro open banking (ČBA), který Payments API ČS používá;
 * oficiální spec se z vývojového kontejneru stáhnout nepodařilo (viz tools/csas/payments-v1-notes.md),
 * proto je parsování odpovědí tolerantní (hledá klíče kdekoli v JSON). OVĚŘIT NA TELEFONU.
 *
 * Bezpečnost dema: dokud klient nepodepsal, každá chyba API → [fallback] (FakeBank), aby demo nespadlo.
 * Po zobrazení podpisu se už nefallbackuje (hrozila by dvojí platba) – vrací se Rejected.
 * Do logu jde jen cesta a HTTP status, nikdy tokeny ani tělo odpovědi.
 */
class CsasBank(
    private val session: CsasSession,
    private val accounts: CsasAccountData?,
    private val fallback: Bank,
    /** Přepínač v Pro vývojáře „Platit přes API Spořitelny (sandbox)“. */
    private val enabled: () -> Boolean,
) : Bank, FundsCheck {
  private val baseUrl = if (session.sandbox) SANDBOX_URL else PRODUCTION_URL

  private val _signUrl = MutableStateFlow<String?>(null)
  /** URL podpisu v Georgi; UI ji ukáže ve WebView, dokud platba nedoběhne. */
  val signUrl: StateFlow<String?> = _signUrl.asStateFlow()

  @Volatile private var signClosedByUser = false

  /** Uživatel zavřel obrazovku podpisu (Zrušit). */
  fun onSignScreenClosed() {
    signClosedByUser = true
    _signUrl.value = null
  }

  private fun active() = enabled() && session.loggedIn.value

  override suspend fun pay(request: PaymentRequest): PaymentResult = pay(request) {}

  override suspend fun pay(request: PaymentRequest, onBankSignature: suspend () -> Unit): PaymentResult {
    if (!active()) return fallback.pay(request)
    var signatureShown = false
    try {
      val debtor = debtorIban() ?: return fallbackAfter("chybí účet v CZK", request)
      val created = call("POST", "/my/payments", paymentBody(request, debtor))
      val signId = findString(created, "signId") ?: return fallbackAfter("odpověď bez signId", request)
      val hash = findString(created, "hash", "signHash") ?: ""
      val federate = call("GET", "/my/payments/federate/sign/${enc(signId)}/hash/${enc(hash)}")
      val url = findString(federate, "signingUrl", "url", "authorizationUrl", "federatedUrl", "href", "redirectUrl")
      val pollId = findString(federate, "pollId") ?: signId

      if (url != null) {
        signClosedByUser = false
        _signUrl.value = url
        signatureShown = true
        onBankSignature()
      }
      return poll(pollId, signId)
    } catch (e: CsasException) {
      Log.w(TAG, "ČS platba: HTTP ${e.status} ${e.errorCode ?: ""}")
      return if (signatureShown) PaymentResult.Rejected("Banka platbu nepotvrdila") else fallbackAfter("HTTP ${e.status}", request)
    } catch (e: Exception) {
      Log.w(TAG, "ČS platba: ${e.javaClass.simpleName}")
      return if (signatureShown) PaymentResult.Rejected("Spojení s bankou selhalo") else fallbackAfter(e.javaClass.simpleName, request)
    } finally {
      _signUrl.value = null
    }
  }

  private suspend fun poll(pollId: String, signId: String): PaymentResult {
    val deadline = System.currentTimeMillis() + POLL_TIMEOUT_MS
    while (System.currentTimeMillis() < deadline) {
      val json = call("GET", "/my/payments/sign/poll/${enc(pollId)}")
      val state = findString(json, "pollState", "state", "status", "signState", "authorizationState")?.uppercase()
      Log.i(TAG, "ČS platba: stav podpisu ${state ?: "?"}")
      when {
        state == null -> Unit
        DONE.any { it in state } -> return confirmStatus(signId)
        FAILED.any { it in state } -> return PaymentResult.Rejected("Platba nebyla v Georgi potvrzena")
      }
      if (signClosedByUser) return PaymentResult.Rejected("Platba nebyla v Georgi potvrzena")
      delay(POLL_INTERVAL_MS)
    }
    return PaymentResult.Rejected("Platba nebyla včas potvrzena")
  }

  /** Po podpisu ještě stav platby; když ho sandbox nevrátí, bereme podpis jako dokončení. */
  private suspend fun confirmStatus(signId: String): PaymentResult {
    val state =
        runCatching { findString(call("GET", "/my/payments/${enc(signId)}/status"), "status", "state", "transactionStatus") }
            .getOrNull()
            ?.uppercase()
    if (state != null && FAILED.any { it in state }) return PaymentResult.Rejected("Banka platbu odmítla")
    return PaymentResult.Paid("ČS-" + signId.takeLast(8))
  }

  private suspend fun fallbackAfter(reason: String, request: PaymentRequest): PaymentResult {
    Log.w(TAG, "ČS platba selhala ($reason) → FakeBank")
    return fallback.pay(request)
  }

  // ---------- kontrola dostatku peněz ----------

  /** POST /my/payments/balanceCheck: APPR → true, DECL → false, jinak/chyba → null (pokračuje se). */
  override suspend fun hasFunds(request: PaymentRequest): Boolean? {
    if (!active()) return null
    val amount = request.amountMinor ?: return null
    return try {
      val debtor = debtorIban() ?: return null
      val body =
          JSONObject()
              .put("exchangeIdentification", UUID.randomUUID().toString().replace("-", "").take(35))
              .put("debtorAccount", JSONObject().put("identification", JSONObject().put("iban", debtor)).put("currency", "CZK"))
              .put("transactionDetails", JSONObject().put("instructedAmount", money(amount, request.currency)))
      val json = call("POST", "/my/payments/balanceCheck", body)
      val answer = findString(json, "response", "fundsAvailable", "result")?.uppercase()
      Log.i(TAG, "ČS kontrola zůstatku: ${answer ?: "?"}")
      when {
        answer == null -> findBoolean(json, "fundsAvailable")
        answer.startsWith("APPR") || answer == "TRUE" -> true
        answer.startsWith("DECL") || answer == "FALSE" -> false
        else -> null
      }
    } catch (e: Exception) {
      Log.w(TAG, "ČS kontrola zůstatku selhala: ${e.javaClass.simpleName}")
      null
    }
  }

  // ---------- požadavky ----------

  private var cachedDebtor: String? = null

  /** IBAN prvního účtu klienta v CZK (Accounts API). */
  private suspend fun debtorIban(): String? {
    cachedDebtor?.let { return it }
    val acc = accounts?.accounts()?.firstOrNull { it.currency == "CZK" && it.iban != null } ?: return null
    return Iban.normalize(acc.iban!!).also { cachedDebtor = it }
  }

  /** Domácí platba podle ČBA standardu (paymentIdentification, amount.instructedAmount, debtor/creditorAccount). */
  internal fun paymentBody(request: PaymentRequest, debtorIban: String): JSONObject {
    val refs = JSONArray()
    request.variableSymbol?.let { refs.put("VS:$it") }
    request.specificSymbol?.let { refs.put("SS:$it") }
    request.constantSymbol?.let { refs.put("KS:$it") }
    val remittance = JSONObject()
    request.message?.let { remittance.put("unstructured", it.take(140)) }
    if (refs.length() > 0) {
      remittance.put("structured", JSONObject().put("creditorReferenceInformation", JSONObject().put("reference", refs)))
    }
    val id = UUID.randomUUID().toString().replace("-", "").take(35)
    return JSONObject()
        .put(
            "paymentIdentification",
            JSONObject().put("instructionIdentification", id).put("endToEndIdentification", request.variableSymbol ?: id.take(10)))
        .put("paymentTypeInformation", JSONObject().put("instructionPriority", "NORM"))
        .put("amount", JSONObject().put("instructedAmount", money(request.amountMinor ?: 0, request.currency)))
        .put("requestedExecutionDate", LocalDate.now().toString())
        .put("debtorAccount", JSONObject().put("identification", JSONObject().put("iban", debtorIban)).put("currency", "CZK"))
        .put("creditorAccount", JSONObject().put("identification", JSONObject().put("iban", Iban.normalize(request.iban))))
        .apply {
          request.recipientName?.let { put("creditor", JSONObject().put("name", it.take(70))) }
          if (remittance.length() > 0) put("remittanceInformation", remittance)
        }
  }

  private fun money(amountMinor: Long, currency: String) =
      JSONObject().put("value", BigDecimal.valueOf(amountMinor, 2)).put("currency", currency)

  private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
    val token = session.accessToken() ?: throw CsasException(401, "NOT_LOGGED_IN")
    return withContext(Dispatchers.IO) {
      val conn = URL(baseUrl + path).openConnection() as HttpURLConnection
      try {
        conn.requestMethod = method
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("WEB-API-key", session.apiKey)
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
          conn.doOutput = true
          conn.setRequestProperty("Content-Type", "application/json")
          conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val status = conn.responseCode
        val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        // Cesta bez identifikátorů (signId/hash/pollId), tělo ani tokeny se nelogují.
        Log.i(TAG, "ČS Payments $method ${path.split('/').take(4).joinToString("/")} → HTTP $status")
        if (status !in 200..299) {
          val code = runCatching { JSONObject(text).optJSONArray("errors")?.optJSONObject(0)?.optString("error") }.getOrNull()
          throw CsasException(status, code)
        }
        if (text.isBlank()) JSONObject() else JSONObject(text)
      } finally {
        conn.disconnect()
      }
    }
  }

  companion object {
    private const val TAG = "DruheOci"
    const val SANDBOX_URL = "https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v1/payments"
    const val PRODUCTION_URL = "https://www.csas.cz/webapi/api/v1/payments"
    private const val TIMEOUT_MS = 10_000
    private const val POLL_INTERVAL_MS = 2_000L
    private const val POLL_TIMEOUT_MS = 90_000L
    private val DONE = listOf("DONE", "COMPLETED", "SIGNED", "FINISHED", "SUCCESS", "ACSC", "ACCP", "ACSP")
    private val FAILED = listOf("REJECT", "CANCEL", "FAIL", "RJCT", "EXPIRED", "DECLINED")

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** První neprázdný řetězec pod některým z klíčů, kdekoli v JSON (do hloubky). */
    internal fun findString(json: Any?, vararg keys: String): String? {
      when (json) {
        is JSONObject -> {
          for (k in keys) {
            val v = json.opt(k)
            if (v is String && v.isNotBlank()) return v
            if (v is Number) return v.toString()
          }
          for (name in json.keys()) findString(json.opt(name), *keys)?.let { return it }
        }
        is JSONArray -> for (i in 0 until json.length()) findString(json.opt(i), *keys)?.let { return it }
      }
      return null
    }

    internal fun findBoolean(json: Any?, key: String): Boolean? {
      when (json) {
        is JSONObject -> {
          (json.opt(key) as? Boolean)?.let { return it }
          for (name in json.keys()) findBoolean(json.opt(name), key)?.let { return it }
        }
        is JSONArray -> for (i in 0 until json.length()) findBoolean(json.opt(i), key)?.let { return it }
      }
      return null
    }
  }
}
