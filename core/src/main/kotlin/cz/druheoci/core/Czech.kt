package cz.druheoci.core

import java.time.LocalDate

/** Čeština pro hlasový výstup: číslovky slovy a skloňování. */
object Czech {
  private val ONES_M = listOf("nula", "jeden", "dva", "tři", "čtyři", "pět", "šest", "sedm", "osm", "devět")
  private val TEENS =
      listOf("deset", "jedenáct", "dvanáct", "třináct", "čtrnáct", "patnáct", "šestnáct", "sedmnáct", "osmnáct", "devatenáct")
  private val TENS = listOf("", "", "dvacet", "třicet", "čtyřicet", "padesát", "šedesát", "sedmdesát", "osmdesát", "devadesát")
  private val HUNDREDS =
      listOf("", "sto", "dvě stě", "tři sta", "čtyři sta", "pět set", "šest set", "sedm set", "osm set", "devět set")

  enum class Gender { MASCULINE, FEMININE }

  /** 0..999 999 999 slovy. Rod ovlivňuje jen poslední 1 a 2 (jedna/dvě koruny, jeden/dva haléře). */
  fun number(n: Long, gender: Gender = Gender.MASCULINE): String {
    // Sandbox ČS má testovací účty s desítkami milionů – rozsah do bilionu, záporná čísla „minus …“.
    if (n < 0) return "minus " + number(-n, gender)
    require(n <= 999_999_999_999) { "mimo rozsah: $n" }
    if (n == 0L) return "nula"
    val parts = mutableListOf<String>()
    val billions = n / 1_000_000_000
    val millions = (n / 1_000_000) % 1000
    val thousands = (n / 1000) % 1000
    val rest = n % 1000
    if (billions > 0) {
      parts += if (billions == 1L) "miliarda" else "${below1000(billions, Gender.FEMININE)} ${plural(billions, "miliardy", "miliard")}"
    }
    if (millions > 0) {
      parts += if (millions == 1L) "milion" else "${below1000(millions, Gender.MASCULINE)} ${plural(millions, "miliony", "milionů")}"
    }
    if (thousands > 0) {
      parts += if (thousands == 1L) "tisíc" else "${below1000(thousands, Gender.MASCULINE)} ${plural(thousands, "tisíce", "tisíc")}"
    }
    if (rest > 0) parts += below1000(rest, gender)
    return parts.joinToString(" ")
  }

  private fun below1000(n: Long, gender: Gender): String {
    val h = (n / 100).toInt()
    val t = (n % 100).toInt()
    val out = mutableListOf<String>()
    if (h > 0) out += HUNDREDS[h]
    when {
      t == 0 -> {}
      t < 10 -> out += unit(t, gender)
      t < 20 -> out += TEENS[t - 10]
      else -> {
        out += TENS[t / 10]
        if (t % 10 != 0) out += unit(t % 10, gender)
      }
    }
    return out.joinToString(" ")
  }

  private fun unit(d: Int, gender: Gender): String =
      when {
        gender == Gender.FEMININE && d == 1 -> "jedna"
        gender == Gender.FEMININE && d == 2 -> "dvě"
        else -> ONES_M[d]
      }

  /** 2–4 → few, jinak many (stačí pro tisíce a miliony nad 1). */
  private fun plural(n: Long, few: String, many: String): String = if (n % 100 in 2..4) few else many

  /** Tvar podle čísla: 1 koruna, 2–4 koruny, 0 a 5+ korun. */
  fun form(n: Long, one: String, few: String, many: String): String =
      when (n) {
        1L -> one
        in 2L..4L -> few
        else -> many
      }

  /** 124900 → „tisíc dvě stě čtyřicet devět korun“; 4550 → „čtyřicet pět korun padesát haléřů“. */
  fun amount(amountMinor: Long, currency: String = "CZK"): String {
    if (amountMinor < 0) return "minus " + amount(-amountMinor, currency)
    val whole = amountMinor / 100
    val cents = amountMinor % 100
    if (currency != "CZK") {
      val num = number(whole)
      val c = if (currency == "EUR") "eur" else currency.toList().joinToString(" ")
      return if (cents == 0L) "$num $c" else "$num $c ${number(cents)} centů"
    }
    val k = "${number(whole, Gender.FEMININE)} ${form(whole, "koruna", "koruny", "korun")}"
    if (cents == 0L) return k
    return "$k ${number(cents)} ${form(cents, "haléř", "haléře", "haléřů")}"
  }

  /** „5399“ → „pět tři devět devět“ – čísla účtu se čtou po číslicích. */
  fun digits(s: String): String = s.filter { it.isDigit() }.map { ONES_M[it - '0'] }.joinToString(" ")

  private val MONTH_LOCATIVE =
      listOf("lednu", "únoru", "březnu", "dubnu", "květnu", "červnu", "červenci", "srpnu", "září", "říjnu", "listopadu", "prosinci")

  /** „v říjnu“, u jiného roku „v říjnu 2025“. */
  fun inMonth(date: LocalDate, today: LocalDate): String {
    val m = "v ${MONTH_LOCATIVE[date.monthValue - 1]}"
    return if (date.year == today.year) m else "$m ${date.year}"
  }

  private val MONTH_GENITIVE =
      listOf("ledna", "února", "března", "dubna", "května", "června", "července", "srpna", "září", "října", "listopadu", "prosince")

  /** „dnes v 13:05“, „včera“, „12. listopadu“. */
  fun whenPaid(date: LocalDate, time: java.time.LocalTime?, today: LocalDate): String =
      when (date) {
        today -> "dnes" + (time?.let { " v ${it.hour}:${it.minute.toString().padStart(2, '0')}" } ?: "")
        today.minusDays(1) -> "včera"
        else -> "${date.dayOfMonth}. ${MONTH_GENITIVE[date.monthValue - 1]}"
      }

  /** Částka pro displej: 124900 → „1 249,00 Kč“. */
  fun amountForDisplay(amountMinor: Long, currency: String = "CZK"): String {
    val whole = (amountMinor / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
    val cents = (amountMinor % 100).toString().padStart(2, '0')
    val c = if (currency == "CZK") "Kč" else currency
    return "$whole,$cents $c"
  }

  /** Vzdálenost pro řeč: 5 → „hned vedle“, 240 → „asi dvě stě padesát metrů“, 1800 → „asi dva kilometry“. */
  fun distance(meters: Int): String {
    if (meters < 30) return "hned vedle"
    if (meters < 1000) {
      val m = ((meters + 25) / 50 * 50).coerceAtLeast(50).toLong()
      return "asi ${number(m)} ${form(m, "metr", "metry", "metrů")}"
    }
    val km = ((meters + 500) / 1000).toLong()
    if (km == 1L) return "asi kilometr"
    return "asi ${number(km)} ${form(km, "kilometr", "kilometry", "kilometrů")}"
  }

  /** „listopadu“ – pro „15. listopadu“. */
  fun monthGenitive(date: LocalDate): String = MONTH_GENITIVE[date.monthValue - 1]
}
