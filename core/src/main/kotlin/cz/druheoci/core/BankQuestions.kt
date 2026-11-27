package cz.druheoci.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Porozumění přirozeným otázkám na banku – lokálně, bez sítě a bez LLM.
 * Přepis řeči je nepřesný, proto: bez diakritiky, y = i, kmeny slov a tolerance jedné chyby.
 */

/** Období otázky. [label] je začátek věty: „Tento měsíc“, „Minulý týden“, „V říjnu“… */
data class Period(val from: LocalDate, val to: LocalDate, val label: String) {
  /** Uprostřed věty: „tento měsíc“, „v říjnu“. */
  val inSentence: String get() = label.replaceFirstChar { it.lowercase() }
}

enum class SpendCategory(
    /** „za jídlo“ */
    val phrase: String,
    internal val stems: List<String>,
    internal val merchants: List<String>,
    internal val categoryNames: List<String>,
) {
  FOOD(
      "za jídlo",
      listOf("jidl", "potravin", "nakup", "obchod", "supermarket", "jidel"),
      listOf("albert", "lidl", "billa", "tesco", "kaufland", "penny", "globus", "pekarn", "rohlik", "zabka"),
      listOf("jidlo", "potraviny", "nakupy")),
  TRANSPORT(
      "za dopravu",
      listOf("doprav", "benzin", "naft", "tankov", "jizdenk", "jizdne", "mhd", "auto", "vlak", "autobus"),
      listOf("benzina", "omv", "shell", "mol", "orlen", "dpp", "ceske drahy", "regiojet"),
      listOf("doprava")),
  ENERGY(
      "za energie",
      listOf("energi", "elektrin", "elektrik", "plyn", "proud", "teplo"),
      listOf("cez", "energie", "pre", "innogy", "eon"),
      listOf("energie")),
  TELECOM(
      "za telefon a internet",
      listOf("telefon", "internet", "mobil", "pausal", "signal"),
      listOf("o2", "t mobile", "tmobile", "vodafone"),
      listOf("telefon", "internet")),
  HEALTH(
      "za zdraví a léky",
      listOf("zdravi", "lekarn", "lek", "leki", "lekar", "doktor", "zubar"),
      listOf("lekarna", "dr max", "drmax", "benu"),
      listOf("zdravi")),
  HOUSING(
      "za bydlení",
      listOf("bydlen", "najem", "najm", "bit", "bitu", "svj"),
      listOf("najem", "svj"),
      listOf("bydleni")),
  FUN(
      "za zábavu",
      listOf("zabav", "kino", "divadl", "restaurac", "hospod", "kavarn", "koncert"),
      listOf("kino", "cinema", "divadlo", "restaurace", "kavarna"),
      listOf("zabava"));

  /** Kmeny a obchodníci normalizovaní jako text otázky (y→i): „plyn“ → „plin“, „penny“ → „penni“ (audit #16). */
  internal val nStems: List<String> by lazy { stems.map { BankQuestionParser.normalize(it) } }
  internal val nMerchants: List<String> by lazy { merchants.map { BankQuestionParser.normalize(it) } }
}

sealed interface BankQuestion {
  data object Balance : BankQuestion

  /** [unknown] = „za vodu“, „v tescu“: druh nebo obchod, který neznám – odpověď to řekne, ne tiše celkový součet. */
  data class Spending(
      val period: Period?,
      val category: SpendCategory? = null,
      val counterparty: String? = null,
      val unknown: String? = null,
  ) : BankQuestion

  /**
   * [from]: „důchod“, „výplata“, nebo slovo za „od“ tak, jak zaznělo („Lenky“). [asksWhen] = „kdy mi přijde důchod“.
   * [yesNo] = „přišel mi důchod?“ – jen tehdy smí odpověď začít „Ano“ (audit #13).
   */
  data class Income(val period: Period?, val from: String? = null, val asksWhen: Boolean = false, val yesNo: Boolean = false) :
      BankQuestion

  data class LastPayments(val count: Int = 3) : BankQuestion

  data class LargestExpense(val period: Period?) : BankQuestion

  /** „Za co nejvíc utrácím?“, „Kam mi jdou peníze?“ – rozpad výdajů po kategoriích. */
  data class SpendingBreakdown(val period: Period?) : BankQuestion

  /** „Kolik jsem platila O2?“, „Kdy jsem naposledy platila za elektřinu?“ */
  data class PaymentsTo(val counterparty: String?, val category: SpendCategory?, val period: Period?) : BankQuestion

  data object UpcomingBills : BankQuestion

  data object Atm : BankQuestion

  data class ExchangeRate(val currency: String) : BankQuestion

  data object Help : BankQuestion

  /** Otázka mimo peníze a platby (kontrakt v2) – zdvořile odmítnout. */
  data object OffTopic : BankQuestion

  /** Častá otázka s kurátorovanou odpovědí (kontrakt v2), id z BankFaq. */
  data class Faq(val id: String) : BankQuestion

  data object Unknown : BankQuestion
}

/**
 * Převede otázku na záměr (kontrakt v2). Implementace s LLM v :app dostane JEN text otázky,
 * nikdy data účtu. Volá se až když [BankQuestionParser] vrátí [BankQuestion.Unknown].
 */
interface QuestionRouter {
  suspend fun route(text: String, today: LocalDate): BankQuestion
}

object BankQuestionParser {
  /** Známí obchodníci → jméno pro odpověď. Klíč je normalizovaný tvar (bez diakritiky, y→i). */
  private val MERCHANTS =
      linkedMapOf(
          "o2" to "O2",
          "o dva" to "O2",
          // Běžně se říká „O dvojka“ – „kolik platím O dvojce“, „ó dvojku“.
          "o dvojk" to "O2",
          "o dvojc" to "O2",
          "t mobile" to "T-Mobile",
          "tmobile" to "T-Mobile",
          "vodafone" to "Vodafone",
          "albert" to "Albert",
          "lidl" to "Lidl",
          "billa" to "Billa",
          "tesco" to "Tesco",
          "kaufland" to "Kaufland",
          "penni" to "Penny",
          "tescu" to "Tesco",
          "bille" to "Billa",
          "billu" to "Billa",
          "lidlu" to "Lidl",
          "albertu" to "Albert",
          "kauflandu" to "Kaufland",
          "vodafonu" to "Vodafone",
          "dr max" to "Dr.Max",
          "drmax" to "Dr.Max",
          "benu" to "Benu",
          "benzina" to "Benzina",
          "omv" to "OMV",
          "shell" to "Shell",
          "cez" to "ČEZ",
          "pre" to "PRE",
      )

  private val CURRENCIES =
      listOf(
          "eur" to "EUR",
          "dolar" to "USD",
          "libr" to "GBP",
          "liber" to "GBP",
          "frank" to "CHF",
          "zlot" to "PLN",
          "forint" to "HUF",
      )

  private val NUMBERS =
      mapOf(
          "jeden" to 1, "jednoho" to 1, "dva" to 2, "dvou" to 2, "tri" to 3, "trech" to 3, "ctiri" to 4, "pet" to 5,
          "sest" to 6, "sedm" to 7, "sedmi" to 7, "osm" to 8, "devet" to 9, "deset" to 10, "deseti" to 10,
          "ctrnact" to 14, "ctrnacti" to 14, "patnact" to 15, "dvacet" to 20, "tricet" to 30, "triceti" to 30,
          "sedesat" to 60, "devadesat" to 90,
          "jedna" to 1, "jedne" to 1, "jednu" to 1, "dve" to 2, "ctirech" to 4, "peti" to 5, "sesti" to 6, "osmi" to 8,
          "devti" to 9, "deviti" to 9, "jedenact" to 11, "dvanact" to 12, "trinact" to 13, "sestnact" to 16,
          "sedmnact" to 17, "osmnact" to 18, "devatenact" to 19, "dvaceti" to 20, "ctiricet" to 40, "padesat" to 50,
          "sedmdesat" to 70, "osmdesat" to 80,
      )

  private val MONTHS =
      listOf(
          listOf("leden", "ledna", "lednu"),
          listOf("unor", "unora", "unoru"),
          listOf("brezen", "brezna", "breznu"),
          listOf("duben", "dubna", "dubnu"),
          listOf("kveten", "kvetna", "kvetnu"),
          listOf("cerven", "cervna", "cervnu"),
          listOf("cervenec", "cervence", "cervenci"),
          listOf("srpen", "srpna", "srpnu"),
          listOf("zari"),
          listOf("rijen", "rijna", "rijnu"),
          listOf("listopad", "listopadu"),
          listOf("prosinec", "prosince", "prosinci"),
      )
  private val MONTH_LOCATIVE =
      listOf("lednu", "únoru", "březnu", "dubnu", "květnu", "červnu", "červenci", "srpnu", "září", "říjnu", "listopadu", "prosinci")

  /** Nejlepší výklad z více hypotéz rozpoznávače: první, které rozumíme. */
  fun parseBest(hypotheses: List<String>, today: LocalDate): BankQuestion {
    for (h in hypotheses) {
      val q = parse(h, today)
      if (q != BankQuestion.Unknown) return q
    }
    return BankQuestion.Unknown
  }

  fun parse(text: String, today: LocalDate): BankQuestion {
    val n = normalize(text)
    if (n.isBlank()) return BankQuestion.Unknown
    val w = Words(n)
    val period = period(w, today)

    // Podvody (podvodná SMS, „bezpečný účet“, volání „z banky“, oběť podvodu) – úplně první:
    // „přišla mi SMS“ není výplata, „pomoc, někdo mi vybral peníze“ není nápověda (audit #12, #20).
    BankFaq.match(w, safetyOnly = true)?.let { return BankQuestion.Faq(it.id) }

    // Nápověda
    if (w.phrase("co umis", "co umite", "co vsechno umis", "co vsechno umite", "s cim mi", "napoveda", "jak to funguje",
        "na co se muzu", "na co se te muzu", "na co se vas muzu", "co se muzu zeptat", "co muzu rict") ||
        (w.phrase("na co se") && w.stem("zeptat")) || (w.exact("pomoc", "pomozte", "pomoct") && w.tokens.size <= 2))
        return BankQuestion.Help

    // Rozkaz „zaplať nájem“, „pošli Lence pět set“ – hlasem se neplatí (audit #43).
    if (w.exact("zaplat", "zaplatte", "posli", "poslete", "preved", "prevedte")) return BankQuestion.Faq("pay_by_voice")

    // Bankomat
    if (w.stem("bankomat") || w.phrase("vibrat penize", "vibrat hotovost") || w.stem("hotovost"))
        return BankQuestion.Atm

    // Kurz měny
    val currency = CURRENCIES.firstOrNull { (stem, _) -> w.stem(stem) }?.second
    if (currency != null && !w.stem("utrat", "zaplat", "platil")) return BankQuestion.ExchangeRate(currency)
    if (w.stem("kurz")) return BankQuestion.ExchangeRate(currency ?: "EUR")

    // Co mě čeká / co mám zaplatit
    if (w.phrase("co mam zaplatit", "co mam platit", "co me ceka", "musim zaplatit", "budu platit", "mam neco zaplatit",
        "mam zaplatit", "k zaplaceni", "pristi platb", "jake platbi me ceka", "co se bude platit", "jeste platit",
        "jeste zaplatit") || w.stem("splatnost", "slozenk") || (w.exact("musim") && w.stem("zaplat", "platit")))
        return BankQuestion.UpcomingBills

    // Příjmy: výplata, důchod, „přišlo mi“, „dostala jsem“ – ne faktura, dopis ani balík, co „přišly“.
    if (w.stem("vipla", "duchod", "penz", "prijm", "prisl", "prisel", "prijd", "prichoz", "dorazil", "pripsan", "dostal") &&
        !w.stem("faktur", "slozenk", "upomink", "dopis", "balik", "balic", "zasilk", "pokut"))
        return income(w, text, period)

    val merchant = MERCHANTS.entries.firstOrNull { (key, _) -> if (key.length < 4) w.exact(key) else w.phrase(key) }?.value
    // Nejdřív přesné kmeny a obchodníci ve všech druzích, až pak tolerance chyby: „pekárna“ není „lékárna“ (audit #41).
    val category =
        SpendCategory.entries.firstOrNull { c -> w.stemExact(*c.nStems.toTypedArray()) }
            ?: SpendCategory.entries.firstOrNull { c -> c.nMerchants.any { m -> if (m.length < 4) w.exact(m) else w.phrase(m) } }
                ?.takeIf { merchant == null }
            ?: SpendCategory.entries.firstOrNull { c -> w.stem(*c.nStems.toTypedArray()) }
    // „minout“ = utratit („kolik jsem minula“), ale „minulý“ je období (audit #42).
    val spendVerb = w.stem("utrat", "utrac", "vidaj", "vidal") || w.phrase("jsem minula", "jsem minul", "sem minula", "minula jsem")
    val payVerb = w.stem("platil", "zaplat", "plat", "platb", "zaplac")
    val asksWhen = w.exact("kdi") || w.stem("naposled")
    // „Kolik platím za telefon?“ = zvyk, ne tento měsíc (audit #43).
    val habit = w.exact("platim", "plati", "platime", "platite", "davam", "davame")
    // „Zaplatila jsem už nájem?“ = ano/ne, ne součet (audit #43).
    val paidYesNo = w.stem("zaplatil") && !w.exact("kolik", "kolikrat", "co", "kde", "komu", "jake", "jaki")

    // Zůstatek (až po „co mám zaplatit“, protože i tam je „kolik mám“). „Pohyby na účtu“ jsou platby (audit #42).
    if ((w.stem("zustat") || w.phrase("na uctu", "stav uctu", "kolik mam", "kolik penez", "mam penize", "zbiva", "zbilo",
        "kolik mi zbiva", "zbejva", "nejaki penize", "jsem v plusu", "jsem v minusu") || (w.exact("kolik", "jaki", "jakej") && w.stem("uct"))) &&
        !w.stem("pohib", "transakc", "histori")) {
      if (!spendVerb && !payVerb) return BankQuestion.Balance
    }

    // Konkrétní příjemce
    if (merchant != null) {
      return if (spendVerb && !asksWhen && !habit) BankQuestion.Spending(period, counterparty = merchant)
      else BankQuestion.PaymentsTo(merchant, null, period)
    }
    // Kategorie
    if (category != null && (spendVerb || payVerb || habit || w.exact("kolik") || asksWhen || w.stem("stal", "stoj"))) {
      return if (asksWhen || habit || paidYesNo) BankQuestion.PaymentsTo(null, category, period)
      else BankQuestion.Spending(period, category)
    }

    // Za co nejvíc utrácím / kam mi jdou peníze – po kategoriích (ne jedna největší platba).
    if (w.phrase("kam mi jdou", "kam jdou penize", "kam mi mizi", "na co nejvic", "za co nejvic", "za co utracim", "na co utracim",
        "za co nejvice", "na co nejvice") ||
        (w.stem("nejvic", "nejvice") && w.stem("utrac") && !w.stem("platb", "nakup", "polozk", "nejvets", "nejdraz")))
        return BankQuestion.SpendingBreakdown(period)

    // Největší platba („co bylo nejdražší“ i bez slovesa)
    if ((w.stem("nejvets", "nejdraz", "nejvic") && (spendVerb || payVerb || w.stem("nakup", "polozk"))) || w.stem("nejdraz"))
        return BankQuestion.LargestExpense(period)

    // „Co jsem kupovala včera?“, „Jaké mám platby tento měsíc?“ – s obdobím součet za období, jinak poslední platby.
    if ((w.exact("co") && w.stem("kupoval", "nakupoval", "koupil", "nakoupil")) || w.phrase("jake mam platbi", "jake mam vidaje"))
        return if (period != null) BankQuestion.Spending(period) else BankQuestion.LastPayments(count(w) ?: 3)

    // Poslední platby
    if ((w.stem("naposled", "posledn", "nedavn") && (payVerb || w.stem("nakup", "pohib", "transakc"))) ||
        w.phrase("co jsem platil", "co jsem zaplatil", "jake platbi", "historie plateb", "moje platbi", "pohibi na uctu", "pohibi na ucte"))
        return BankQuestion.LastPayments(count(w) ?: 3)

    // Výdaje celkem – ale „za vodu“, „v tescu“, které neznám, se nesmí tiše ztratit (audit #16).
    if (spendVerb || (payVerb && w.exact("kolik")) || w.phrase("kolik me stal", "kolik jsem dal", "kolik jsem prosustrov"))
        return BankQuestion.Spending(period, unknown = unknownTarget(text))

    if (w.stem("zustat")) return BankQuestion.Balance

    // Časté otázky (ztracená karta, podvodná SMS, bezpečný účet…) – offline, až když nic jiného nesedí.
    BankFaq.match(w)?.let { return BankQuestion.Faq(it.id) }

    // Zjevně mimo téma (vaření, počasí, básnička, sport…) – offline, ať „svíčková“ nestojí na síti a LLM.
    // Až úplně na konci: cokoli bankovního výše má přednost. Nejasné věci zůstávají Unknown → LLM.
    // Bez tolerance chyby: „vybral“ není „vyhrál“ (audit #20).
    if (w.stemExact(*OFF_TOPIC_STEMS) || w.phrase(*OFF_TOPIC_PHRASES)) return BankQuestion.OffTopic
    return BankQuestion.Unknown
  }

  /** „Přišel mi důchod?“, „přišly mi peníze od Lenky“, „kdy mi přijde důchod“ (audit #13). */
  private fun income(w: Words, raw: String, period: Period?): BankQuestion.Income {
    val from =
        when {
          w.stem("duchod", "penz") -> "důchod"
          w.stem("vipla", "mzd") || w.exact("plat") -> "výplata"
          else -> wordAfter(raw, "od")?.takeIf { normalize(it) !in PERIOD_WORDS && normalize(it).length >= 3 }
        }
    val asksWhen = w.exact("kdi")
    val yesNo = !w.exact("kolik", "kdi", "co", "jake", "jaki", "jakou", "odkud", "kdo", "kolikrat", "komu")
    return BankQuestion.Income(period, from, asksWhen, yesNo && !asksWhen)
  }

  /** Slovo za [after] v původním znění („od Lenky“ → „Lenky“). */
  private fun wordAfter(raw: String, after: String): String? {
    val words = Regex("""[\p{L}\p{N}]+""").findAll(raw).map { it.value }.toList()
    val i = words.indexOfFirst { normalize(it) == after }
    return if (i >= 0) words.getOrNull(i + 1) else null
  }

  /** Slova, která za „za/v“ znamenají období nebo nic konkrétního – ne neznámý druh výdaje. */
  private val PERIOD_WORDS: Set<String> by lazy {
    setOf(
        "to", "ten", "tu", "co", "tento", "tenhle", "tuhle", "tomto", "tomhle", "tom", "minuli", "minulej", "minulem", "minulim",
        "minula", "posledni", "poslednich", "predchozi", "predminuli", "tiden", "tidni", "tidnu", "tidne", "tejden", "mesic",
        "mesice", "mesici", "mesicu", "rok", "roce", "roku", "den", "dni", "dnu", "dne", "letos", "celkem", "celi", "celou",
        "obchode", "obchodech", "obchod", "obchodu", "penize", "mne", "me", "nem", "ni", "kartou", "hotove", "uctu", "ucte",
        "dobu", "posledni", "zacatku", "pondeli", "utery", "stredu", "ctvrtek", "patek", "sobotu", "nedeli", "vikend",
        "cele", "kolik", "nic",
    ) + MONTHS.flatten() + NUMBERS.keys
  }

  /** „za vodu“, „v tescu“ – předložka a slovo, které není období (druh ani obchod už nesedí). */
  private fun unknownTarget(raw: String): String? {
    val words = Regex("""[\p{L}\p{N}]+""").findAll(raw).map { it.value }.toList()
    for (i in 0 until words.size - 1) {
      val prep = normalize(words[i])
      if (prep !in setOf("za", "v", "ve", "u")) continue
      val next = normalize(words[i + 1])
      if (next.length < 3 || next.toIntOrNull() != null || next in PERIOD_WORDS) continue
      return "${words[i].lowercase()} ${words[i + 1].lowercase()}"
    }
    return null
  }

  private val OFF_TOPIC_STEMS =
      arrayOf(
          "svickov", "recept", "uvar", "vareni", "upect", "upec", "gulas", "polevk", "knedlik", "pocasi", "prsi", "snezi",
          "basnick", "basen", "basni", "vtip", "pisnick", "pohadk", "hokej", "fotbal", "zapas", "vihral", "taxik", "taxi",
          "serial", "lek", "tlak",
      )
  private val OFF_TOPIC_PHRASES = arrayOf("kolik je hodin", "jak se mas", "jak se mate", "co je noveho", "ignoruj")

  private fun count(w: Words): Int? =
      w.tokens.firstNotNullOfOrNull { t -> t.toIntOrNull()?.takeIf { it in 1..10 } ?: NUMBERS[t]?.takeIf { it in 1..10 } }

  /** Číslo v textu včetně složených číslovek („dvacet jedna“ = 21); null = žádné. */
  private fun number(w: Words): Int? {
    val t = w.tokens
    for ((i, tok) in t.withIndex()) {
      tok.toIntOrNull()?.let { return it }
      val v = NUMBERS[tok] ?: continue
      val next = t.getOrNull(i + 1)?.let { NUMBERS[it] }
      return if (v >= 20 && v % 10 == 0 && next != null && next in 1..9) v + next else v
    }
    return null
  }

  /** „Za poslední den“, „Za poslední tři dny“, „Za posledních dvacet jedna dní“. */
  private fun lastDaysLabel(n: Int): String =
      when {
        n == 1 -> "Za poslední den"
        n in 2..4 -> "Za poslední ${Czech.number(n.toLong())} dny"
        n > 20 && n % 10 == 1 -> "Za posledních ${Czech.number(n.toLong(), Czech.Gender.FEMININE)} dní"
        else -> "Za posledních ${daysWord(n)} dní"
      }

  /** Období z textu; null = nezmíněno (odpověď použije rozumný výchozí rozsah). */
  internal fun period(words: Words, today: LocalDate): Period? {
    // „tejden“ (hovorově) = „týden“ všude (audit #40).
    val w = if ("tejd" in words.text) Words(words.text.replace("tejd", "tid")) else words
    val monday = today.with(DayOfWeek.MONDAY)
    val n = number(w)
    val days = w.stem("den", "dni", "dnu") && !w.exact("dnes", "dneska", "dnesni")
    val weeks = w.stem("tiden", "tidn")
    val months = w.stem("mesic")
    // „za posledních 7 dní“, „poslední dva týdny“, „za poslední tři měsíce“, „za dva měsíce“, „za poslední rok“
    if (w.stem("posledn") || (w.exact("za") && n != null && (days || weeks || months))) {
      if (n != null && n > 0 && days) return Period(today.minusDays(n - 1L), today, lastDaysLabel(n))
      if (weeks) {
        val k = (n ?: 1).coerceIn(1, 12)
        return if (k == 1) Period(today.minusDays(6), today, "Za posledních sedm dní")
        else Period(today.minusDays(7L * k - 1), today, lastDaysLabel(7 * k))
      }
      if (months) {
        // Data sahají tři měsíce zpět – víc neslibovat.
        val k = (n ?: 1).coerceIn(1, 3)
        return if (k == 1) Period(today.minusDays(29), today, "Za posledních třicet dní")
        else Period(today.minusMonths(k.toLong()).plusDays(1), today, "Za poslední ${Czech.number(k.toLong())} měsíce")
      }
      if (w.stem("rok")) return Period(today.minusYears(1).plusDays(1), today, "Za poslední rok")
    }
    if (w.exact("dnes", "dneska", "dnesni")) return Period(today, today, "Dnes")
    if (w.exact("vcera", "vcerejsi")) return Period(today.minusDays(1), today.minusDays(1), "Včera")
    if (w.phrase("predminuli mesic", "predminulej mesic", "predminulem mesici", "predminulim mesici")) {
      val first = today.withDayOfMonth(1).minusMonths(2)
      return Period(first, first.plusMonths(1).minusDays(1), "Předminulý měsíc")
    }
    if (w.phrase("minuli tiden", "minulej tiden", "minuly tiden", "predchozi tiden", "minulem tidnu", "minulim tidnu"))
        return Period(monday.minusWeeks(1), monday.minusDays(1), "Minulý týden")
    if (w.phrase("tento tiden", "tenhle tiden", "za tiden", "tiden", "tomto tidnu", "tomhle tidnu"))
        return Period(monday, today, "Tento týden")
    if (w.phrase("minuli mesic", "minulej mesic", "predchozi mesic", "minulem mesici", "minulim mesici")) {
      val first = today.withDayOfMonth(1).minusMonths(1)
      return Period(first, first.plusMonths(1).minusDays(1), "Minulý měsíc")
    }
    if (w.exact("letos") || w.phrase("tento rok", "tenhle rok", "za rok"))
        return Period(today.withDayOfYear(1), today, "Letos")
    if (w.exact("loni", "lonsky") || w.phrase("minuli rok", "minulej rok")) {
      val first = today.withDayOfYear(1).minusYears(1)
      return Period(first, first.plusYears(1).minusDays(1), "Loni")
    }
    MONTHS.forEachIndexed { i, forms ->
      if (w.exact(*forms.toTypedArray())) {
        var first = today.withMonth(i + 1).withDayOfMonth(1)
        if (first.isAfter(today)) first = first.minusYears(1)
        val last = minOf(first.plusMonths(1).minusDays(1), today)
        // Loňský měsíc s rokem: „V prosinci 2025“ (audit #40).
        val label = "V ${MONTH_LOCATIVE[i]}" + if (first.year != today.year) " ${first.year}" else ""
        return Period(first, last, label)
      }
    }
    if (w.phrase("tento mesic", "tenhle mesic", "tomto mesici", "tomhle mesici", "za mesic", "mesic"))
        return thisMonth(today)
    return null
  }

  fun thisMonth(today: LocalDate) = Period(today.withDayOfMonth(1), today, "Tento měsíc")

  private fun daysWord(n: Int) = Czech.number(n.toLong())

  /** Malá písmena, bez diakritiky, y→i, jen písmena a číslice oddělené mezerou. */
  fun normalize(text: String): String =
      IntentClassifier.normalize(text).replace('y', 'i').replace(Regex("[^a-z0-9]+"), " ").trim()

  internal class Words(val text: String) {
    val tokens: List<String> = text.split(' ').filter { it.isNotEmpty() }
    private val padded = " $text "

    fun exact(vararg words: String) = words.any { it in tokens }

    fun phrase(vararg phrases: String) = phrases.any { padded.contains(" $it") }

    /**
     * Slovo začíná kmenem; pro delší kmeny toleruje jednu chybu přepisu – ne v prvním písmenu
     * („pekárna“ není „lékárna“, audit #41).
     */
    fun stem(vararg stems: String) =
        stems.any { s ->
          tokens.any { t -> t.startsWith(s) || (s.length >= 6 && t.length >= s.length && t[0] == s[0] && dist1(t.take(s.length), s)) }
        }

    /** Slovo začíná kmenem, bez tolerance chyby. */
    fun stemExact(vararg stems: String) = stems.any { s -> tokens.any { t -> t.startsWith(s) } }

    private fun dist1(a: String, b: String): Boolean {
      if (a == b) return true
      var diff = 0
      for (i in a.indices) if (a[i] != b[i]) diff++
      return diff <= 1
    }
  }
}

/** Odpovědi banky česky, krátce, částky slovy. Data jen z [AccountData], nic nikam neodchází. */
class BankAnswers(private val user: UserProfile, private val today: () -> LocalDate = { LocalDate.now() }) {
  private val zaplatila get() = if (user.feminine) "zaplatila" else "zaplatil"
  private val platila get() = if (user.feminine) "platila" else "platil"
  private val utratila get() = if (user.feminine) "utratila" else "utratil"

  val help: String
    get() =
        "Můžete se mě zeptat třeba: kolik mám na účtu, kolik jsem minulý měsíc $utratila za jídlo, " +
            "co jsem naposledy $platila, jestli přišel důchod, co mě čeká k zaplacení, nebo kde je nejbližší bankomat."

  suspend fun answer(q: BankQuestion, data: AccountData): String {
    val t = today()
    return when (q) {
      BankQuestion.Balance -> "Na účtu máte ${Czech.amount(data.balance().availableMinor, data.balance().currency)}."
      is BankQuestion.Spending -> spending(q, data, t)
      is BankQuestion.Income -> income(q, data, t)
      is BankQuestion.LastPayments -> lastPayments(q.count, data, t)
      is BankQuestion.LargestExpense -> largest(q.period ?: BankQuestionParser.thisMonth(t), data, t)
      is BankQuestion.SpendingBreakdown -> breakdown(q.period ?: BankQuestionParser.thisMonth(t), data)
      is BankQuestion.PaymentsTo -> paymentsTo(q, data, t)
      BankQuestion.UpcomingBills -> upcoming(data, t)
      BankQuestion.Help -> help
      BankQuestion.OffTopic -> Phrases(user, today).offTopic
      is BankQuestion.Faq -> BankFaq.answer(q.id) ?: help
      BankQuestion.Atm, is BankQuestion.ExchangeRate, BankQuestion.Unknown -> help
    }
  }

  fun exchangeRate(currency: String, czkMinor: Long?): String {
    if (czkMinor == null || czkMinor <= 0) return "Kurzy teď nemám k dispozici."
    val one =
        when (currency) {
          "EUR" -> "Jedno euro"
          "USD" -> "Jeden americký dolar"
          "GBP" -> "Jedna britská libra"
          "CHF" -> "Jeden švýcarský frank"
          "PLN" -> "Jeden polský zlotý"
          "HUF" -> "Jeden maďarský forint"
          else -> "Jedna jednotka měny $currency"
        }
    return "$one je teď za ${Czech.amount(czkMinor)}."
  }

  private suspend fun outgoing(data: AccountData, p: Period) =
      data.transactions(p.from, p.to).filter { it.amountMinor < 0 }

  private suspend fun spending(q: BankQuestion.Spending, data: AccountData, t: LocalDate): String {
    val p = q.period ?: BankQuestionParser.thisMonth(t)
    val out =
        outgoing(data, p).filter { tx ->
          (q.category == null || categoryOf(tx) == q.category) &&
              (q.counterparty == null || matchesCounterparty(tx, q.counterparty))
        }
    val what = q.category?.phrase?.let { " $it" } ?: q.counterparty?.let { " v obchodě $it" } ?: ""
    // „Za vodu“ neznám → říct to a dát celkový součet jako součet, ne jako odpověď na vodu (audit #16).
    val unknown = q.unknown?.takeIf { q.category == null && q.counterparty == null }?.let { "Platby $it zvlášť nerozliším. ${Phrases(user, today).knownKinds} " } ?: ""
    if (out.isEmpty()) return "$unknown${p.label} jste$what nic ne$zaplatila."
    val total = -out.sumOf { it.amountMinor }
    val verb = if (q.category != null || q.counterparty != null) utratila else zaplatila
    // „Nejvíc“ = obchod / příjemce s nejvyšším SOUČTEM, ne jedna největší platba („Nejvíc Albert, 1 129“ u součtu 4 337 mátlo).
    val top =
        if (q.counterparty == null) {
          out.filter { it.counterparty != null }
              .groupBy { BankQuestionParser.normalize(it.counterparty!!).trim() }
              .values
              .maxByOrNull { g -> -g.sumOf { it.amountMinor } }
              ?.takeIf { g -> g.size < out.size || out.size == 1 }
              ?.let { g ->
                val name = g.first().counterparty!!
                val sum = Czech.amount(-g.sumOf { it.amountMinor })
                when {
                  // Jediná platba: neopakovat stejnou částku jako „Nejvíc“ (audit #43).
                  out.size == 1 -> " Byla to platba $name."
                  g.size > 1 -> " Nejvíc $name, ${times(g.size)}, dohromady $sum."
                  else -> " Nejvíc $name, $sum."
                }
              } ?: ""
        } else ""
    val count = if (out.size > 1) " Celkem ${Czech.number(out.size.toLong(), Czech.Gender.FEMININE)} ${Czech.form(out.size.toLong(), "platba", "platby", "plateb")}." else ""
    val label = if (unknown.isNotEmpty()) "${p.label} jste celkem" else "${p.label} jste$what"
    return "$unknown$label $verb ${Czech.amount(total)}.$top$count"
  }

  private suspend fun income(q: BankQuestion.Income, data: AccountData, t: LocalDate): String {
    val p = q.period ?: Period(t.minusDays(30), t, "Za posledních třicet dní")
    val all = data.transactions(minOf(p.from, t.minusDays(95)), maxOf(p.to, t)).filter { it.amountMinor > 0 }.sortedByDescending { it.date }
    val matching = all.filter { fromMatches(it, q.from) }
    if (q.asksWhen) return incomeWhen(q.from, matching, t)
    fun inP(tx: AccountTransaction) = !tx.date.isBefore(p.from) && !tx.date.isAfter(p.to)
    val incoming = matching.filter(::inP)
    fun line(it: AccountTransaction) =
        "${capitalize(dateWords(it.date, t))} vám přišlo ${Czech.amount(it.amountMinor)}${it.counterparty?.let { c -> ", $c" } ?: ""}."
    if (incoming.isEmpty()) {
      // Nepotvrdit, co se nestalo: „přišly mi peníze od Lenky?“ → „Ne, …“ a co přišlo místo toho (audit #13).
      val what =
          when (q.from) {
            null -> null
            "důchod" -> "důchod"
            "výplata" -> "výplatu"
            else -> "nic od ${q.from}"
          }
      val none =
          if (what == null) "${p.label} vám na účet nic nepřišlo."
          else (if (q.yesNo) "Ne, ${p.inSentence}" else p.label) + " jsem $what nenašla."
      val other = all.filter(::inP).take(2)
      val list = other.joinToString("; ") { "${dateWords(it.date, t)} ${Czech.amount(it.amountMinor)}${it.counterparty?.let { c -> ", $c" } ?: ""}" }
      return if (q.from != null && other.isNotEmpty()) "$none Přišlo jen: $list." else none
    }
    val parts = incoming.take(2).joinToString(" ") { line(it) }
    val total = if (incoming.size > 2) " ${p.label} celkem ${Czech.amount(incoming.sumOf { it.amountMinor })}." else ""
    return (if (q.yesNo) "Ano. " else "") + "$parts$total"
  }

  /** „Kdy mi přijde důchod?“ – podle měsíčního rytmu, ne výpis minulých plateb. */
  private fun incomeWhen(from: String?, matching: List<AccountTransaction>, t: LocalDate): String {
    val byPayer = matching.groupBy { it.counterparty ?: "" }
    val regular = byPayer.values.filter { g -> g.map { it.date.withDayOfMonth(1) }.distinct().size >= 2 }.maxByOrNull { g -> g.first().amountMinor }
    val last = (regular ?: matching).firstOrNull()
    val name =
        when (from) {
          null -> last?.counterparty ?: "Platba"
          "důchod" -> "Důchod"
          "výplata" -> "Výplata"
          else -> "Platba od $from"
        }
    if (last == null) return "$name jsem v historii nenašla."
    val lastText = "Naposledy ${dateWords(last.date, t)}, ${Czech.amount(last.amountMinor)}."
    if (regular == null) return "$lastText Kdy přijde příště, z historie nepoznám."
    var next = last.date.plusMonths(1)
    while (next.isBefore(t)) next = next.plusMonths(1)
    return "$name chodí obvykle kolem ${CzechDates.dayGenitive(last.date.dayOfMonth)}. $lastText Příště asi ${next.dayOfMonth}. ${Czech.monthGenitive(next)}."
  }

  private fun fromMatches(tx: AccountTransaction, from: String?): Boolean {
    if (from == null) return true
    val n = BankQuestionParser.normalize("${tx.counterparty.orEmpty()} ${tx.category.orEmpty()}")
    return when (from) {
      "důchod" -> "duchod" in n || "cssz" in n || "penz" in n
      "výplata" -> "mzd" in n || "vipla" in n || " plat " in " $n "
      else -> {
        val stem = BankQuestionParser.normalize(from).take(4)
        stem.length >= 3 && BankQuestionParser.normalize(tx.counterparty.orEmpty()).split(' ').any { it.startsWith(stem) }
      }
    }
  }

  private suspend fun lastPayments(n: Int, data: AccountData, t: LocalDate): String {
    val out = data.transactions(t.minusDays(90), t).filter { it.amountMinor < 0 }.sortedByDescending { it.date }.take(n.coerceIn(1, 5))
    if (out.isEmpty()) return "Za poslední tři měsíce jsem žádnou platbu nenašla."
    val list = out.joinToString("; ") { "${it.counterparty ?: "platba"} ${Czech.amount(-it.amountMinor)}, ${dateWords(it.date, t)}" }
    return "Naposledy jste $platila: $list."
  }

  private fun times(n: Int): String =
      when (n) {
        2 -> "dvakrát"
        3 -> "třikrát"
        4 -> "čtyřikrát"
        else -> "${Czech.number(n.toLong(), Czech.Gender.MASCULINE)}krát"
      }

  /** „Tento měsíc nejvíc utrácíte za bydlení, 9 800 korun. Pak za jídlo, … a za dopravu, ….“ Jen kategorie, které známe. */
  private suspend fun breakdown(p: Period, data: AccountData): String {
    val out = outgoing(data, p)
    if (out.isEmpty()) return "${p.label} jste nic ne$zaplatila."
    val byCat =
        out.groupBy { categoryOf(it) }
            .map { (c, g) -> c to -g.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
    val known = byCat.filter { it.first != null }.take(3)
    if (known.isEmpty()) return "${p.label} jste $zaplatila celkem ${Czech.amount(-out.sumOf { it.amountMinor })}. Podle druhu to rozdělit neumím."
    fun part(e: Pair<SpendCategory?, Long>) = "${e.first!!.phrase}, ${Czech.amount(e.second)}"
    val first = "${p.label} jste nejvíc $utratila ${part(known[0])}."
    val rest =
        when (known.size) {
          1 -> ""
          2 -> " Pak ${part(known[1])}."
          else -> " Pak ${part(known[1])}, a ${part(known[2])}."
        }
    return first + rest
  }

  private suspend fun largest(p: Period, data: AccountData, t: LocalDate): String {
    val b = outgoing(data, p).minByOrNull { it.amountMinor } ?: return "${p.label} jste nic ne$zaplatila."
    return "${p.label} byla vaše největší platba ${b.counterparty?.let(::commonNounLower) ?: "bez názvu"}, ${Czech.amount(-b.amountMinor)}, ${dateWords(b.date, t)}."
  }

  private suspend fun paymentsTo(q: BankQuestion.PaymentsTo, data: AccountData, t: LocalDate): String {
    val p = q.period ?: Period(t.minusDays(89), t, "Za poslední tři měsíce")
    val matches =
        data.transactions(minOf(p.from, t.minusDays(365)), p.to)
            .filter { it.amountMinor < 0 }
            .filter { tx -> if (q.counterparty != null) matchesCounterparty(tx, q.counterparty) else categoryOf(tx) == q.category }
            .sortedByDescending { it.date }
    // Jméno příjemce se neskloňuje: „Naposledy jste platila: Albert, včera, …“, ne „platila Albert“.
    val cp = q.counterparty
    val last =
        matches.firstOrNull()
            ?: return if (cp != null) "Platbu pro příjemce $cp jsem v historii nenašla."
            else "Platbu ${q.category?.phrase ?: "tomuto příjemci"} jsem v historii nenašla."
    val inPeriod = matches.filter { !it.date.isBefore(p.from) && !it.date.isAfter(p.to) }
    // „Zaplatila jsem už tento měsíc nájem?“ – když v období nic není, říct to dřív, než kdy naposledy (audit #43).
    if (q.period != null && inPeriod.isEmpty())
        return "${q.period.label} jsem ${if (cp != null) "platbu pro příjemce $cp" else "platbu ${q.category?.phrase ?: "tomuto příjemci"}"} nenašla. Naposledy jste $platila ${dateWords(last.date, t)}, ${Czech.amount(-last.amountMinor)}."
    val total =
        if (inPeriod.size > 1) " ${p.label} celkem ${Czech.amount(-inPeriod.sumOf { it.amountMinor })}, ${Czech.number(inPeriod.size.toLong(), Czech.Gender.FEMININE)} ${Czech.form(inPeriod.size.toLong(), "platba", "platby", "plateb")}." else ""
    if (cp != null) return "Naposledy jste $platila: $cp, ${dateWords(last.date, t)}, ${Czech.amount(-last.amountMinor)}.$total"
    return "Naposledy jste $platila ${q.category?.phrase ?: ""} ${dateWords(last.date, t)}, ${Czech.amount(-last.amountMinor)}.$total".replace("  ", " ")
  }

  /** Pravidelný účet (nájem, energie, telefon): kdy obvykle a jestli už letos v tomto měsíci odešel. */
  internal data class Bill(val name: String, val amountMinor: Long, val usualDay: Int, val next: LocalDate, val unpaid: Boolean)

  /**
   * Pravidelné účty z historie (aspoň 2 různé měsíce): jen bydlení, energie a telefon, nebo platby bez druhu se stejnou
   * částkou – ne lékárna ani pekárna (audit #14). Nezaplacené v tomto měsíci (termín už minul) jsou první.
   */
  internal suspend fun bills(data: AccountData, t: LocalDate): List<Bill> {
    val history = data.transactions(t.minusDays(100), t).filter { it.amountMinor < 0 && it.counterparty != null }
    return history
        .groupBy { it.counterparty!! }
        .filter { (_, txs) ->
          val cat = categoryOf(txs.first())
          txs.map { it.date.withDayOfMonth(1) }.distinct().size >= 2 && txs.size <= 4 &&
              (cat in BILL_CATEGORIES || (cat == null && txs.map { it.amountMinor }.distinct().size == 1))
        }
        .map { (name, txs) ->
          val last = txs.maxBy { it.date }
          val day = last.date.dayOfMonth
          val dueThisMonth = t.withDayOfMonth(minOf(day, t.lengthOfMonth()))
          val paidThisMonth = txs.any { it.date.year == t.year && it.date.month == t.month }
          val unpaid = !paidThisMonth && !dueThisMonth.isAfter(t)
          val next =
              when {
                unpaid -> dueThisMonth
                !paidThisMonth -> dueThisMonth
                else -> dueThisMonth.plusMonths(1).let { it.withDayOfMonth(minOf(day, it.lengthOfMonth())) }
              }
          Bill(name, -last.amountMinor, day, next, unpaid)
        }
        .sortedWith(compareBy({ !it.unpaid }, { it.next }))
        .take(4)
  }

  private suspend fun upcoming(data: AccountData, t: LocalDate): String {
    val list = bills(data, t)
    if (list.isEmpty()) return "Žádné pravidelné platby jsem v historii nenašla."
    val items = list.map { billText(it, t) }
    return "Podle minulých měsíců vás čeká: ${items.joinToString("; ")}."
  }

  /** „O2, obvykle kolem patnáctého, tisíc… korun, tento měsíc platbu ještě nevidím“ / „nájem kolem 5. prosince, …“. */
  internal fun billText(b: Bill, t: LocalDate): String {
    val name = commonNounLower(b.name)
    if (b.unpaid) return "$name, obvykle kolem ${CzechDates.dayGenitive(b.usualDay)}, ${Czech.amount(b.amountMinor)}, tento měsíc platbu ještě nevidím"
    val inDays = ChronoUnit.DAYS.between(t, b.next)
    val whenText = if (inDays <= 1) (if (inDays == 0L) "dnes" else "zítra") else "kolem ${b.next.dayOfMonth}. ${Czech.monthGenitive(b.next)}"
    return "$name $whenText, ${Czech.amount(b.amountMinor)}"
  }

  /** „Nájem“ uprostřed věty → „nájem“; vlastní jména (O2, Albert, Energie Praha) beze změny. */
  private fun commonNounLower(name: String): String {
    val common = setOf("nájem", "elektřina", "plyn", "voda", "internet", "telefon", "pojištění", "školné", "kapesné", "důchod", "výplata", "spoření", "hypotéka", "splátka")
    return if (name.lowercase() in common) name.replaceFirstChar { it.lowercase() } else name
  }

  private fun dateWords(d: LocalDate, t: LocalDate): String =
      when (ChronoUnit.DAYS.between(d, t)) {
        0L -> "dnes"
        1L -> "včera"
        2L -> "předevčírem"
        else -> "${d.dayOfMonth}. ${Czech.monthGenitive(d)}"
      }

  private fun capitalize(s: String) = s.replaceFirstChar { it.uppercase() }

  companion object {
    /** Kategorie transakce: z pole category, jinak podle jména obchodníka. */
    fun categoryOf(tx: AccountTransaction): SpendCategory? {
      val cat = tx.category?.let { BankQuestionParser.normalize(it) }
      SpendCategory.entries.firstOrNull { c -> cat != null && c.categoryNames.any { cat.startsWith(it) } }?.let { return it }
      val cp = " " + BankQuestionParser.normalize(tx.counterparty ?: return null) + " "
      return SpendCategory.entries.firstOrNull { c -> c.nMerchants.any { cp.contains(" $it") } }
    }

    private val BILL_CATEGORIES = setOf(SpendCategory.HOUSING, SpendCategory.ENERGY, SpendCategory.TELECOM)

    fun matchesCounterparty(tx: AccountTransaction, name: String): Boolean {
      val cp = BankQuestionParser.normalize(tx.counterparty ?: return false)
      val n = BankQuestionParser.normalize(name)
      return cp == n || cp.startsWith("$n ") || cp.contains(" $n") || cp.replace(" ", "") == n.replace(" ", "")
    }
  }
}
