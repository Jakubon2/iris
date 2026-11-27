package cz.druheoci.history

import android.content.Context
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class EventType(val title: String) {
  PAID("Zaplaceno"),
  STOPPED("Iris zastavila platbu"),
  REPORTED("Podvod nahlášen bance"),
  DUPLICATE("Odhalena dvojí platba"),
  UNUSUAL("Upozornění na neobvyklou částku"),
  CANCELLED("Platba zrušena"),
  BANK_QUESTION("Dotaz na banku"),
  SCAM_TEXT("Podezřelá zpráva"),
}

/** Jedna událost v Přehledu. Bez fotek a bez celého čísla účtu (jen poslední 4 číslice). */
data class HistoryEvent(
    val type: EventType,
    val at: LocalDateTime,
    val amountMinor: Long? = null,
    val label: String? = null,
    val accountLast4: String? = null,
    val detail: String? = null,
    /** Odkud platba je: název [cz.druheoci.core.PaymentSource] (QR / INVOICE_TEXT). */
    val source: String? = null,
    val variableSymbol: String? = null,
    /** Zpráva pro příjemce z QR / faktury. */
    val message: String? = null,
    /** Název [cz.druheoci.core.RiskLevel] z posouzení. */
    val riskLevel: String? = null,
    /** Na tento účet se nikdy neplatilo (null = nevíme, např. staré záznamy). */
    val neverPaidBefore: Boolean? = null,
    /** U BANK_QUESTION: otázka vlastními slovy uživatele (jen lokálně). */
    val question: String? = null,
    /** U SCAM_TEXT: doména podezřelého odkazu. */
    val domain: String? = null,
    /** U SCAM_TEXT: názvy [cz.druheoci.core.ScamReason]. */
    val reasons: List<String> = emptyList(),
)

data class MonthSummary(val stopped: Int, val protectedMinor: Long, val paid: Int, val paidMinor: Long)

/** Perzistentní časová osa (SharedPreferences, JSON), nejnovější první, max. 200 položek. */
class HistoryStore(context: Context) {
  private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)
  private val _events = MutableStateFlow(load())
  val events: StateFlow<List<HistoryEvent>> = _events.asStateFlow()

  fun add(e: HistoryEvent) {
    val list = (listOf(e) + _events.value).take(MAX)
    _events.value = list
    save(list)
  }

  fun clear() {
    _events.value = emptyList()
    prefs.edit().remove(KEY).apply()
  }

  fun summary(month: YearMonth = YearMonth.now()): MonthSummary {
    val m = _events.value.filter { YearMonth.from(it.at) == month }
    val stopped = m.filter { it.type == EventType.STOPPED || it.type == EventType.REPORTED || it.type == EventType.DUPLICATE }
    // Nahlášení následuje po zastavení – stejnou platbu nepočítat dvakrát.
    val stoppedCount = m.count { it.type == EventType.STOPPED || it.type == EventType.DUPLICATE }
    val paid = m.filter { it.type == EventType.PAID }
    return MonthSummary(
        stopped = stoppedCount,
        protectedMinor = stopped.filter { it.type != EventType.REPORTED }.sumOf { it.amountMinor ?: 0 },
        paid = paid.size,
        paidMinor = paid.sumOf { it.amountMinor ?: 0 },
    )
  }

  private fun save(list: List<HistoryEvent>) {
    prefs.edit().putString(KEY, HistoryJson.encode(list)).apply()
  }

  private fun load(): List<HistoryEvent> = HistoryJson.decode(prefs.getString(KEY, "[]"))

  companion object {
    private const val KEY = "events"
    private const val MAX = 200
  }
}

/** JSON Přehledu. Nová pole jsou volitelná – staré záznamy (bez nich) se načtou s výchozími hodnotami. */
internal object HistoryJson {
  fun encode(list: List<HistoryEvent>): String {
    val arr = JSONArray()
    list.forEach { e ->
      val o =
          JSONObject()
              .put("type", e.type.name)
              .put("at", e.at.toString())
              .put("amount", e.amountMinor ?: JSONObject.NULL)
              .put("label", e.label ?: JSONObject.NULL)
              .put("last4", e.accountLast4 ?: JSONObject.NULL)
              .put("detail", e.detail ?: JSONObject.NULL)
      // Volitelná pole jen když jsou – starší verze aplikace je ignoruje.
      e.source?.let { o.put("source", it) }
      e.variableSymbol?.let { o.put("vs", it) }
      e.message?.let { o.put("message", it) }
      e.riskLevel?.let { o.put("risk", it) }
      e.neverPaidBefore?.let { o.put("neverPaid", it) }
      e.question?.let { o.put("question", it) }
      e.domain?.let { o.put("domain", it) }
      if (e.reasons.isNotEmpty()) o.put("reasons", JSONArray(e.reasons))
      arr.put(o)
    }
    return arr.toString()
  }

  fun decode(json: String?): List<HistoryEvent> =
      runCatching {
            val arr = JSONArray(json ?: "[]")
            // Jedna poškozená položka nesmí smazat celý Přehled → mapNotNull + runCatching po položkách.
            (0 until arr.length()).mapNotNull { i -> runCatching {
              val o = arr.getJSONObject(i)
              val type = runCatching { EventType.valueOf(o.getString("type")) }.getOrNull() ?: return@runCatching null
              HistoryEvent(
                  type = type,
                  at = LocalDateTime.parse(o.getString("at")),
                  amountMinor = if (o.isNull("amount")) null else o.getLong("amount"),
                  label = o.str("label"),
                  accountLast4 = o.str("last4"),
                  detail = o.str("detail"),
                  source = o.str("source"),
                  variableSymbol = o.str("vs"),
                  message = o.str("message"),
                  riskLevel = o.str("risk"),
                  neverPaidBefore = if (o.has("neverPaid") && !o.isNull("neverPaid")) o.optBoolean("neverPaid") else null,
                  question = o.str("question"),
                  domain = o.str("domain"),
                  reasons = o.optJSONArray("reasons")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
              )
            }.getOrNull() }
          }
          .getOrDefault(emptyList())

  private fun JSONObject.str(k: String): String? = if (!has(k) || isNull(k)) null else optString(k)
}

/** Souhrn dne jednou větou pro Domů – jen počty z Přehledu, bez zůstatku účtu (Iris není George). */
object DaySummary {
  /** Každá posouzená platba končí právě jednou z těchto událostí (REPORTED následuje po STOPPED). */
  private val CHECKED = setOf(EventType.PAID, EventType.STOPPED, EventType.DUPLICATE, EventType.UNUSUAL, EventType.CANCELLED)
  private val STOPPED = setOf(EventType.STOPPED, EventType.DUPLICATE)

  fun sentence(events: List<HistoryEvent>, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    val day = events.filter { it.at.toLocalDate() == today }
    val checked = day.count { it.type in CHECKED }.toLong()
    val stopped = day.count { it.type in STOPPED }.toLong()
    val scam = day.count { it.type == EventType.SCAM_TEXT }.toLong()
    if (checked == 0L && scam == 0L) return "Dnes zatím nic."
    val parts = mutableListOf<String>()
    if (checked > 0) {
      var p = "ověřila $checked ${cz.druheoci.core.Czech.form(checked, "platbu", "platby", "plateb")}"
      if (stopped > 0) p += " a $stopped zastavila"
      parts += p
    }
    if (scam > 0) {
      parts += "upozornila na $scam ${cz.druheoci.core.Czech.form(scam, "podezřelou zprávu", "podezřelé zprávy", "podezřelých zpráv")}"
    }
    // „ověřila 2 platby a 1 zastavila, upozornila na…“ – dvě „a“ za sebou by se špatně poslouchaly.
    return "Dnes Iris " + parts.joinToString(if (stopped > 0) ", " else " a ") + "."
  }
}
