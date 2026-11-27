package cz.druheoci.ai

import android.util.Log
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCountTokensParams
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import cz.druheoci.core.BankQuestion
import cz.druheoci.core.QuestionRouter
import cz.druheoci.core.RoutedQuestion
import cz.druheoci.core.RouterPrompt
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject

/**
 * Asistent jen na peníze: LLM převede přepis otázky na záměr (structured output), čísla počítá telefon.
 *
 * Do LLM jde VÝHRADNĚ text otázky – žádný zůstatek, transakce ani IBAN. Router nemá přístup k AccountData.
 * Jakákoli chyba, odmítnutí nebo nesmyslná odpověď → [BankQuestion.Unknown] (PaymentFlow pak řekne,
 * že nerozuměla). Timeout hlídá i volající (2,5 s).
 *
 * @param faqIds id kurátorovaných odpovědí (BankFaq) → krátký popis pro model.
 */
class ClaudeQuestionRouter(
    apiKey: String,
    private val faqIds: Map<String, String> = emptyMap(),
    timeout: Duration = Duration.ofMillis(2500),
) : QuestionRouter {

  private val client: AnthropicClient =
      AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(timeout).maxRetries(0).build()

  override suspend fun route(text: String, today: LocalDate): BankQuestion {
    val question = text.trim().take(MAX_CHARS)
    if (question.isEmpty()) return BankQuestion.Unknown
    val t0 = System.nanoTime()
    return try {
      val routed = runInterruptible(Dispatchers.IO) { call(question) }
      val q = routed?.toQuestion(today, faqIds.keys) ?: BankQuestion.Unknown
      Log.i(TAG, "LATENCE LLM otázka ${ms(t0)} ms → ${q::class.simpleName}")
      q
    } catch (e: Exception) {
      // Jen typ chyby – zpráva může obsahovat tělo požadavku.
      Log.w(TAG, "LLM otázka selhala po ${ms(t0)} ms: ${e.javaClass.simpleName}")
      BankQuestion.Unknown
    }
  }

  /**
   * Při startu aplikace: jedno skutečné volání s pevnou otázkou (žádná data uživatele). Server si zkompiluje
   * JSON schéma (první volání s novým schématem je o ~1 s pomalejší) a otevře se TLS spojení.
   */
  suspend fun warmUp() {
    val t0 = System.nanoTime()
    try {
      runInterruptible(Dispatchers.IO) { call("Kolik mám na účtu?") }
      lastWarmMs = System.currentTimeMillis()
      Log.i(TAG, "LLM zahřátí ${ms(t0)} ms")
    } catch (e: Exception) {
      Log.w(TAG, "LLM zahřátí selhalo po ${ms(t0)} ms: ${e.javaClass.simpleName}")
    }
  }

  /**
   * Při ťuknutí (souběžně s poslechem ~4 s): bezplatné počítání tokenů jen otevře/udrží spojení, ať otázka
   * nečeká na TLS. Nejvýš jednou za [KEEP_WARM_MS]. Neposílá nic od uživatele.
   */
  suspend fun keepWarm() {
    val now = System.currentTimeMillis()
    if (now - lastWarmMs < KEEP_WARM_MS) return
    lastWarmMs = now
    try {
      runInterruptible(Dispatchers.IO) {
        client.messages().countTokens(MessageCountTokensParams.builder().model(MODEL).addUserMessage("ahoj").build())
      }
    } catch (e: Exception) {
      Log.w(TAG, "LLM keepWarm selhal: ${e.javaClass.simpleName}")
    }
  }

  @Volatile private var lastWarmMs = 0L

  private fun call(question: String): RoutedQuestion? {
    val params =
        MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(1024L)
            .system(systemPrompt)
            .outputConfig(
                OutputConfig.builder()
                    .effort(OutputConfig.Effort.LOW)
                    .format(JsonOutputFormat.builder().schema(schema).build())
                    .build())
            .addUserMessage(question)
            .build()
    val response = client.messages().create(params)
    if (response.stopReason().orElse(null) != StopReason.END_TURN) return null
    val json = response.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
    return parse(json)
  }

  private val systemPrompt: String by lazy { RouterPrompt.system(faqIds) }

  private val schema: JsonOutputFormat.Schema by lazy {
    val b = JsonOutputFormat.Schema.builder()
    RouterPrompt.schema(faqIds).forEach { (k, v) -> b.putAdditionalProperty(k, JsonValue.from(v)) }
    b.build()
  }

  private fun parse(json: String): RoutedQuestion? =
      try {
        val o = JSONObject(json)
        fun str(k: String) = if (o.isNull(k)) null else o.optString(k).takeIf { it.isNotBlank() }
        fun int(k: String) = if (o.isNull(k)) null else o.optInt(k, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
        RoutedQuestion(
            kind = o.getString("kind"),
            period = str("period"),
            month = int("month"),
            days = int("days"),
            category = str("category"),
            counterparty = str("counterparty"),
            currency = str("currency"),
            count = int("count"),
            faqId = str("faq_id"),
        )
      } catch (e: Exception) {
        null
      }

  private fun ms(t0: Long) = (System.nanoTime() - t0) / 1_000_000

  companion object {
    private const val TAG = "DruheOci"
    // Haiku: na sadě 40 otázek stejná přesnost jako Opus (40/40), medián 1,5 s místo 2,05 s, 0 × přes 2,5 s (Opus 4×).
    const val MODEL = "claude-haiku-5-5"
    private const val MAX_CHARS = 300
    private const val KEEP_WARM_MS = 60_000L
  }
}
