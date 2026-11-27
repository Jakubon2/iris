package cz.druheoci.ui.activity

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import cz.druheoci.R
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Texty a mapování pro Aktivitu – jen vzhled, data zůstávají v `HistoryEvent`. UI nikdy neříká „Strážce“. */
internal object ActivityText {
  private val MONTH_NOM =
      listOf("Leden", "Únor", "Březen", "Duben", "Květen", "Červen", "Červenec", "Srpen", "Září", "Říjen", "Listopad", "Prosinec")
  private val MONTH_GEN =
      listOf("ledna", "února", "března", "dubna", "května", "června", "července", "srpna", "září", "října", "listopadu", "prosince")
  private val DAYS = listOf("Pondělí", "Úterý", "Středa", "Čtvrtek", "Pátek", "Sobota", "Neděle")
  private val TIME = DateTimeFormatter.ofPattern("H:mm")

  fun monthName(d: LocalDate) = MONTH_NOM[d.monthValue - 1]

  fun time(at: LocalDateTime): String = at.format(TIME)

  /** Nadpis skupiny: Dnes, Včera, „Pondělí 24. listopadu“ (u jiného roku i rok). */
  fun dayHeader(d: LocalDate, today: LocalDate): String =
      when (d) {
        today -> "Dnes"
        today.minusDays(1) -> "Včera"
        else -> "${DAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}. ${MONTH_GEN[d.monthValue - 1]}" + if (d.year != today.year) " ${d.year}" else ""
      }

  /** „Dnes 8:47“, „Včera 17:30“, „24. listopadu 9:15“. */
  fun whenShort(at: LocalDateTime, today: LocalDate): String {
    val d = at.toLocalDate()
    val day =
        when (d) {
          today -> "Dnes"
          today.minusDays(1) -> "Včera"
          else -> "${d.dayOfMonth}. ${MONTH_GEN[d.monthValue - 1]}" + if (d.year != today.year) " ${d.year}" else ""
        }
    return "$day ${time(at)}"
  }

  /** „1 249 Kč“, „1 249,50 Kč“ s pevnými mezerami; záporné s pravým minus „−“. */
  fun kc(minor: Long, negative: Boolean = false): String {
    val abs = kotlin.math.abs(minor)
    val whole = (abs / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
    val cents = abs % 100
    val num = if (cents == 0L) whole else "$whole,${cents.toString().padStart(2, '0')}"
    return (if (negative || minor < 0) "−" else "") + num + " Kč"
  }

  /** Účet jen posledními 4 číslicemi: „… 4821“. */
  fun account(last4: String) = "… $last4"

  enum class Kind { OK, DANGER, WARN, NEUTRAL }

  /** Slovo stavu (barva jen ve slově, viz tabulka v 05-aktivita.html). */
  fun status(t: EventType): Pair<String, Kind> =
      when (t) {
        EventType.PAID -> "Zaplaceno" to Kind.OK
        EventType.STOPPED -> "Zastaveno" to Kind.DANGER
        EventType.REPORTED -> "Nahlášeno" to Kind.NEUTRAL
        EventType.DUPLICATE -> "Dvojí platba" to Kind.WARN
        EventType.UNUSUAL -> "Neobvyklá částka" to Kind.WARN
        EventType.CANCELLED -> "Zrušeno" to Kind.NEUTRAL
        EventType.BANK_QUESTION -> "Dotaz" to Kind.NEUTRAL
        EventType.SCAM_TEXT -> "Podezřelá zpráva" to Kind.WARN
      }

  /** Název řádku: jméno z platby, u dotazu otázka v uvozovkách, jinak popis události. */
  fun title(e: HistoryEvent): String =
      when (e.type) {
        EventType.BANK_QUESTION ->
            e.question?.takeIf { it.isNotBlank() }?.let { "„${it.trim().upperFirst()}“" }
                ?: e.label?.takeIf { it.isNotBlank() }
                ?: "Dotaz na banku"
        EventType.SCAM_TEXT -> e.domain?.takeIf { it.isNotBlank() }?.let { "Zpráva s odkazem $it" } ?: "Podezřelá zpráva"
        else ->
            e.label?.takeIf { it.isNotBlank() }
                ?: when (e.type) {
                  EventType.PAID -> "Platba"
                  EventType.STOPPED -> "Zastavená platba"
                  EventType.REPORTED -> "Podvod nahlášen bance"
                  EventType.DUPLICATE -> "Dvojí platba"
                  EventType.UNUSUAL -> "Neobvyklá částka"
                  EventType.CANCELLED -> "Zrušená platba"
                  EventType.BANK_QUESTION -> "Dotaz na banku"
                  EventType.SCAM_TEXT -> "Podezřelá zpráva"
                }
      }

  /** Důvod do podtitulku (malým písmenem). */
  fun reason(e: HistoryEvent): String? =
      when (e.type) {
        EventType.BANK_QUESTION -> if (e.question == null && e.label != null) null else "dotaz na banku"
        EventType.SCAM_TEXT -> scamReasons(e).firstOrNull()?.short ?: "podezřelá zpráva"
        EventType.REPORTED -> e.accountLast4?.let { "účet ${account(it)}" } ?: "nahlášeno bance"
        EventType.PAID -> e.detail?.lowerFirst() ?: e.accountLast4?.let { "účet ${account(it)}" }
        else -> e.detail?.lowerFirst() ?: e.accountLast4?.let { "účet ${account(it)}" }
      }

  /** Částka v řádku: u zaplacených s minusem, u dotazu a nahlášení žádná. */
  fun rowAmount(e: HistoryEvent): String? =
      when (e.type) {
        EventType.BANK_QUESTION, EventType.REPORTED, EventType.SCAM_TEXT -> null
        EventType.PAID -> e.amountMinor?.let { kc(it, negative = true) }
        else -> e.amountMinor?.let { kc(it) }
      }

  /** Ikona vlevo = kategorie příjemce (odhad podle jména), jinak znak události. */
  fun categoryGlyph(e: HistoryEvent): Glyph {
    if (e.type == EventType.BANK_QUESTION) return Glyph.Res(R.drawable.ic_act_forum)
    if (e.type == EventType.REPORTED) return Glyph.Res(R.drawable.ic_act_flag)
    if (e.type == EventType.SCAM_TEXT) return Glyph.Res(R.drawable.ic_act_sms)
    val l = e.label.orEmpty().lowercase()
    return when {
      listOf("o2", "t-mobile", "vodafone", "telefon", "mobil").any { l.contains(it) } -> Glyph.Res(R.drawable.ic_act_smartphone)
      listOf("energ", "elektř", "elektr", "čez", "plyn", "pre ").any { l.contains(it) } -> Glyph.Res(R.drawable.ic_act_bolt)
      l.contains("parkov") -> Glyph.Res(R.drawable.ic_act_parking)
      listOf("instalat", "řemesl", "oprav", "servis").any { l.contains(it) } -> Glyph.Vector(Icons.Outlined.Build)
      listOf("fond", "sbírk", "nadac", "nadač", "charit").any { l.contains(it) } -> Glyph.Vector(Icons.Outlined.FavoriteBorder)
      else -> stateGlyph(e.type)
    }
  }

  /** Znak stavu (spec §4.5). */
  fun stateGlyph(t: EventType): Glyph =
      when (t) {
        EventType.PAID -> Glyph.Vector(Icons.Outlined.Check)
        EventType.STOPPED -> Glyph.Res(R.drawable.ic_act_hand)
        EventType.REPORTED -> Glyph.Res(R.drawable.ic_act_flag)
        EventType.DUPLICATE -> Glyph.Res(R.drawable.ic_act_copy)
        EventType.UNUSUAL -> Glyph.Res(R.drawable.ic_act_trending_up)
        EventType.CANCELLED -> Glyph.Vector(Icons.Outlined.Close)
        EventType.BANK_QUESTION -> Glyph.Res(R.drawable.ic_act_forum)
        EventType.SCAM_TEXT -> Glyph.Res(R.drawable.ic_act_sms)
      }

  /** Odkud platba je: „QR kód“ / „Faktura“ (null u starých záznamů a událostí bez platby). */
  fun source(e: HistoryEvent): String? =
      when (e.source) {
        "QR" -> "QR kód"
        "INVOICE_TEXT" -> "Faktura"
        else -> null
      }

  /** Na čem jméno a údaje byly: „na QR kódu“ / „na faktuře“ / „v platbě“. */
  fun sourceLocative(e: HistoryEvent): String =
      when (e.source) {
        "QR" -> "na QR kódu"
        "INVOICE_TEXT" -> "na faktuře"
        else -> "v platbě"
      }

  /** Nadpis karty s údaji: „Údaje z QR kódu“ / „Údaje z faktury“ / „Údaje platby“. */
  fun detailsHeader(e: HistoryEvent): String =
      when (e.source) {
        "QR" -> "Údaje z QR kódu"
        "INVOICE_TEXT" -> "Údaje z faktury"
        else -> "Údaje platby"
      }

  /** Jméno nesedí s registrem – podle uložené úrovně rizika, u starých záznamů podle textu. Nikdy neříká, komu účet patří. */
  fun nameMismatch(e: HistoryEvent): Boolean =
      e.riskLevel == "NAME_MISMATCH" || (e.riskLevel == null && e.detail?.trim()?.startsWith("Jméno", ignoreCase = true) == true)

  fun reportedAccount(e: HistoryEvent): Boolean =
      e.riskLevel == "REPORTED" || (e.riskLevel == null && e.detail?.trim()?.startsWith("Nahlášen", ignoreCase = true) == true)

  /** Důvod podezřelé zprávy: krátce do řádku, celou větou do detailu. Nikdy „je to bezpečné“. */
  data class ScamWhy(val short: String, val text: String, val glyph: Glyph)

  fun scamReasons(e: HistoryEvent): List<ScamWhy> =
      e.reasons.distinct().mapNotNull { r ->
        when (r) {
          "SHORT_LINK" -> ScamWhy("zkrácený odkaz", "Zkrácený odkaz. Není vidět, kam vede.", Glyph.Res(R.drawable.ic_act_link))
          "LOOKALIKE_DOMAIN" -> ScamWhy("napodobená adresa", "Odkaz napodobuje známou adresu.", Glyph.Res(R.drawable.ic_act_link))
          "UNKNOWN_LINK" -> ScamWhy("neznámý odkaz", "Neznámý odkaz.", Glyph.Res(R.drawable.ic_act_link))
          "URGENCY" -> ScamWhy("tlačí na čas", "Zpráva tlačí na čas.", Glyph.Res(R.drawable.ic_act_error))
          "ASKS_LOGIN" -> ScamWhy("chce přihlašovací údaje", "Chce přihlašovací údaje nebo kód.", Glyph.Vector(Icons.Outlined.Lock))
          "SAFE_ACCOUNT" -> ScamWhy("„bezpečný účet“", "Chce převod na „bezpečný účet“.", Glyph.Res(R.drawable.ic_act_bank))
          "ML_SCORE" -> ScamWhy("podobá se podvodům", "Podobá se podvodným zprávám, které znám.", Glyph.Res(R.drawable.ic_act_sms))
          else -> null
        }
      }

  private fun String.upperFirst() = if (isEmpty()) this else substring(0, 1).uppercase() + substring(1)

  private fun String.lowerFirst() = if (isEmpty()) this else substring(0, 1).lowercase() + substring(1)
}
