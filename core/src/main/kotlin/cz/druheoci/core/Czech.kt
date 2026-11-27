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

  enum class Gender { MASCULINE, FEMININE, NEUTER }

  /**
   * 0..999 999 999 999 slovy. Rod ovlivňuje jen poslední jednotku:
   * samostatně „jedna/jedno, dvě“ (jedna koruna, dvě koruny, jedno euro), ve složené číslovce
   * typu dvacet dva se pojí s 2. pádem a zní „jedna, dva“ pro ženský i střední rod
   * (dvacet jedna korun, dvacet dva korun, dvacet dva eur); mužský rod „dvacet jeden, dvacet dva“.
   */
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
      parts += if (billions == 1L) "miliarda" else "${below1000(billions, Gender.FEMININE)} ${form(billions, "miliarda", "miliardy", "miliard")}"
    }
    if (millions > 0) {
      parts += if (millions == 1L) "milion" else "${below1000(millions, Gender.MASCULINE)} ${form(millions, "milion", "miliony", "milionů")}"
    }
    if (thousands > 0) {
      parts += if (thousands == 1L) "tisíc" else "${below1000(thousands, Gender.MASCULINE)} ${form(thousands, "tisíc", "tisíce", "tisíc")}"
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
      t < 10 -> out += unit(t, gender, compound = false)
      t < 20 -> out += TEENS[t - 10]
      else -> {
        out += TENS[t / 10]
        if (t % 10 != 0) out += unit(t % 10, gender, compound = true)
      }
    }
    return out.joinToString(" ")
  }

  private fun unit(d: Int, gender: Gender, compound: Boolean): String =
      when {
        gender == Gender.MASCULINE -> ONES_M[d]
        // „dvacet jedna korun“, „dvacet dva korun / eur“ – s 2. pádem množného čísla.
        compound && d == 1 -> "jedna"
        compound -> ONES_M[d]
        d == 1 -> if (gender == Gender.FEMININE) "jedna" else "jedno"
        d == 2 -> "dvě"
        else -> ONES_M[d]
      }

  /**
   * Tvar podstatného jména podle čísla (podle posledních dvou číslic):
   * 1, 101, 1 001 → one (koruna); 2–4, 102–104 → few (koruny);
   * 0, 5–20, 25–99 a složené 21–24, 121… (dvacet dva korun) → many (korun).
   */
  fun form(n: Long, one: String, few: String, many: String): String {
    val a = if (n < 0) -n else n
    val t = a % 100
    return when {
      t == 1L -> one
      t in 2L..4L -> few
      else -> many
    }
  }

  private class Currency(
      val gender: Gender,
      val one: String,
      val few: String,
      val many: String,
      val minorGender: Gender,
      val minorOne: String,
      val minorFew: String,
      val minorMany: String,
  )

  private val CURRENCIES =
      mapOf(
          "CZK" to Currency(Gender.FEMININE, "koruna", "koruny", "korun", Gender.MASCULINE, "haléř", "haléře", "haléřů"),
          "EUR" to Currency(Gender.NEUTER, "euro", "eura", "eur", Gender.MASCULINE, "cent", "centy", "centů"),
          "USD" to Currency(Gender.MASCULINE, "dolar", "dolary", "dolarů", Gender.MASCULINE, "cent", "centy", "centů"),
          "GBP" to Currency(Gender.FEMININE, "libra", "libry", "liber", Gender.FEMININE, "pence", "pence", "pencí"),
          "CHF" to Currency(Gender.MASCULINE, "frank", "franky", "franků", Gender.MASCULINE, "centim", "centimy", "centimů"),
          "PLN" to Currency(Gender.MASCULINE, "zlotý", "zloté", "zlotých", Gender.MASCULINE, "groš", "groše", "grošů"),
          "HUF" to Currency(Gender.MASCULINE, "forint", "forinty", "forintů", Gender.MASCULINE, "fillér", "filléry", "fillérů"),
      )

  /** Číslo + podstatné jméno ve správném tvaru: (22, FEMININE, koruna…) → „dvacet dva korun“. */
  private fun counted(n: Long, gender: Gender, one: String, few: String, many: String): String =
      "${number(n, gender)} ${form(n, one, few, many)}"

  /**
   * 124900 → „tisíc dvě stě čtyřicet devět korun“; 4550 → „čtyřicet pět korun padesát haléřů“;
   * 2200 → „dvacet dva korun“; EUR 100 → „jedno euro“, 250 → „dvě eura padesát centů“.
   */
  fun amount(amountMinor: Long, currency: String = "CZK"): String {
    if (amountMinor < 0) return "minus " + amount(-amountMinor, currency)
    val whole = amountMinor / 100
    val cents = amountMinor % 100
    val c = CURRENCIES[currency.uppercase()]
    if (c == null) {
      // Neznámá měna: kód se nehláskuje („U S D“), řekne se jako slovo – jen u měn bez tabulky.
      val num = number(whole)
      return if (cents == 0L) "$num $currency" else "$num $currency ${counted(cents, Gender.FEMININE, "setina", "setiny", "setin")}"
    }
    val main = counted(whole, c.gender, c.one, c.few, c.many)
    if (cents == 0L) return main
    val minor = counted(cents, c.minorGender, c.minorOne, c.minorFew, c.minorMany)
    return if (whole == 0L) minor else "$main $minor"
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
