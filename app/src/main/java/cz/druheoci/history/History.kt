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
  STOPPED("Strážce zastavil platbu"),
  REPORTED("Podvod nahlášen bance"),
  DUPLICATE("Odhalena dvojí platba"),
  UNUSUAL("Upozornění na neobvyklou částku"),
  CANCELLED("Platba zrušena"),
  BANK_QUESTION("Dotaz na banku"),
}

/** Jedna událost v Přehledu. Bez fotek a bez celého čísla účtu (jen poslední 4 číslice). */
data class HistoryEvent(
    val type: EventType,
    val at: LocalDateTime,
    val amountMinor: Long? = null,
    val label: String? = null,
    val accountLast4: String? = null,
    val detail: String? = null,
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
    val arr = JSONArray()
    list.forEach { e ->
      arr.put(
          JSONObject()
              .put("type", e.type.name)
              .put("at", e.at.toString())
              .put("amount", e.amountMinor ?: JSONObject.NULL)
              .put("label", e.label ?: JSONObject.NULL)
              .put("last4", e.accountLast4 ?: JSONObject.NULL)
              .put("detail", e.detail ?: JSONObject.NULL))
    }
    prefs.edit().putString(KEY, arr.toString()).apply()
  }

  private fun load(): List<HistoryEvent> =
      runCatching {
            val arr = JSONArray(prefs.getString(KEY, "[]"))
            // Jedna poškozená položka nesmí smazat celý Přehled → mapNotNull + runCatching po položkách.
            (0 until arr.length()).mapNotNull { i -> runCatching {
              val o = arr.getJSONObject(i)
              val type = runCatching { EventType.valueOf(o.getString("type")) }.getOrNull() ?: return@runCatching null
              HistoryEvent(
                  type = type,
                  at = LocalDateTime.parse(o.getString("at")),
                  amountMinor = if (o.isNull("amount")) null else o.getLong("amount"),
                  label = o.optString("label").takeUnless { o.isNull("label") },
                  accountLast4 = o.optString("last4").takeUnless { o.isNull("last4") },
                  detail = o.optString("detail").takeUnless { o.isNull("detail") },
              )
            }.getOrNull() }
          }
          .getOrDefault(emptyList())

  companion object {
    private const val KEY = "events"
    private const val MAX = 200
  }
}
