package cz.druheoci.stats

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Typ pokusu podle toho, kam interakce došla. */
enum class AttemptKind(val label: String) {
  PAYMENT("Platba"),
  WARNING("Varování"),
  BANK("Otázka na banku"),
  OTHER("Jiné"),
}

enum class AttemptOutcome(val label: String) {
  SUCCESS("Úspěch"),
  FAIL("Neúspěch"),
  ABORTED("Přerušeno"),
}

/** Jeden zkušební průchod. Latence v ms, null = fáze neproběhla. */
data class Attempt(
    val atMs: Long,
    val kind: AttemptKind,
    val outcome: AttemptOutcome,
    /** true = odpověď tlačítkem Ano/Ne místo hlasem (zásah). */
    val intervened: Boolean,
    val unclearCount: Int,
    val firstWordMs: Long?,
    val questionMs: Long?,
    val photoMs: Long?,
    val userAnswerMs: Long?,
    val detail: String,
) {
  /** Nejdelší ticho: od první věty do otázky/odpovědi. */
  val silenceMs: Long?
    get() = if (questionMs != null && firstWordMs != null) (questionMs - firstWordMs).coerceAtLeast(0) else null

  /** Úspěch bez zásahu (hlasem, bez „nerozuměla jsem“). */
  val clean: Boolean
    get() = outcome == AttemptOutcome.SUCCESS && !intervened && unclearCount == 0
}

/** Statistika zkoušek: přežije restart (SharedPreferences, JSON). „Připravit demo“ ji nemaže. */
class RehearsalStats(context: Context) {
  private val prefs = context.getSharedPreferences("rehearsal_stats", Context.MODE_PRIVATE)
  private val _attempts = MutableStateFlow(load())
  val attempts: StateFlow<List<Attempt>> = _attempts.asStateFlow()

  @Synchronized
  fun add(a: Attempt) {
    val list = (_attempts.value + a).takeLast(MAX)
    _attempts.value = list
    save(list)
  }

  @Synchronized
  fun clear() {
    _attempts.value = emptyList()
    prefs.edit().remove(KEY).apply()
  }

  private fun save(list: List<Attempt>) {
    val arr = JSONArray()
    list.forEach { a ->
      arr.put(
          JSONObject()
              .put("at", a.atMs)
              .put("kind", a.kind.name)
              .put("outcome", a.outcome.name)
              .put("intervened", a.intervened)
              .put("unclear", a.unclearCount)
              .put("first", a.firstWordMs ?: -1)
              .put("question", a.questionMs ?: -1)
              .put("photo", a.photoMs ?: -1)
              .put("answer", a.userAnswerMs ?: -1)
              .put("detail", a.detail))
    }
    prefs.edit().putString(KEY, arr.toString()).apply()
  }

  private fun load(): List<Attempt> =
      runCatching {
            val arr = JSONArray(prefs.getString(KEY, "[]"))
            // Po položkách: starý/poškozený záznam (např. přejmenovaný enum) se přeskočí, ne celá statistika.
            (0 until arr.length()).mapNotNull { i -> runCatching {
              val o = arr.getJSONObject(i)
              fun ms(k: String) = o.optLong(k, -1).takeIf { it >= 0 }
              Attempt(
                  atMs = o.getLong("at"),
                  kind = AttemptKind.valueOf(o.getString("kind")),
                  outcome = AttemptOutcome.valueOf(o.getString("outcome")),
                  intervened = o.optBoolean("intervened"),
                  unclearCount = o.optInt("unclear"),
                  firstWordMs = ms("first"),
                  questionMs = ms("question"),
                  photoMs = ms("photo"),
                  userAnswerMs = ms("answer"),
                  detail = o.optString("detail"),
              )
            }.getOrNull() }
          }
          .getOrDefault(emptyList())

  companion object {
    private const val KEY = "attempts"
    private const val MAX = 500
  }
}

/** Souhrnná čísla pro obrazovku a do pitche. */
data class StatsSummary(
    val total: Int,
    val success: Int,
    val clean: Int,
    val questionMedian: Long?,
    val questionP90: Long?,
    val photoMedian: Long?,
    val photoP90: Long?,
    val worstSilence: Long?,
    val byKind: Map<AttemptKind, Pair<Int, Int>>,
) {
  val successPct: Int get() = if (total == 0) 0 else (success * 100 + total / 2) / total

  /** Česká věta do pitche, např. „19 z 20 pokusů, medián 3,4 s od ťuknutí k otázce“. */
  fun pitchText(): String = buildString {
    append("$success z $total pokusů úspěšně ($successPct %)")
    append(", $clean bez zásahu")
    questionMedian?.let { append(", medián ${secs(it)} s od ťuknutí k otázce") }
    questionP90?.let { append(" (90 % do ${secs(it)} s)") }
    photoMedian?.let { append(", fotka z brýlí medián ${secs(it)} s") }
    append(".")
  }

  companion object {
    fun of(all: List<Attempt>): StatsSummary {
      val counted = all.filter { it.outcome != AttemptOutcome.ABORTED }
      val q = counted.mapNotNull { it.questionMs }
      val p = counted.mapNotNull { it.photoMs }
      return StatsSummary(
          total = counted.size,
          success = counted.count { it.outcome == AttemptOutcome.SUCCESS },
          clean = counted.count { it.clean },
          questionMedian = percentile(q, 50),
          questionP90 = percentile(q, 90),
          photoMedian = percentile(p, 50),
          photoP90 = percentile(p, 90),
          worstSilence = counted.mapNotNull { it.silenceMs }.maxOrNull(),
          byKind =
              AttemptKind.entries.associateWith { k ->
                val ks = counted.filter { it.kind == k }
                ks.count { it.outcome == AttemptOutcome.SUCCESS } to ks.size
              },
      )
    }

    /** Percentil nejbližšího pořadí (nearest-rank). */
    fun percentile(values: List<Long>, pct: Int): Long? {
      if (values.isEmpty()) return null
      val s = values.sorted()
      val rank = Math.ceil(pct / 100.0 * s.size).toInt().coerceIn(1, s.size)
      return s[rank - 1]
    }

    fun secs(ms: Long): String = String.format(java.util.Locale.forLanguageTag("cs-CZ"), "%.1f", ms / 1000.0)
  }
}
