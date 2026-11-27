package cz.druheoci.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Odstupňované potvrzení: malá platba ZNÁMÉMU příjemci smí projít jen hlasem („ano“), jako bezkontaktní
 * platba kartou do limitu. Všechno ostatní (nový, neobvyklý, dvojí, nahlášený) vždy otisk prstu.
 * voiceOnlyLimitMinor = 0 → vypnuto (vždy otisk).
 */
data class ConfirmPolicy(val voiceOnlyLimitMinor: Long = 0) {
  fun voiceOnly(request: PaymentRequest, risk: RiskAssessment): Boolean {
    val amount = request.amountMinor ?: return false
    return voiceOnlyLimitMinor > 0 &&
        risk.level == RiskLevel.KNOWN &&
        risk.lastPaid != null &&
        request.source == PaymentSource.QR &&
        // Limit je v korunách: cizí měna vždy otisk. Jméno z QR musí sedět (nesedí / registr nedostupný = otisk).
        request.currency == "CZK" &&
        (risk.nameCheck == null || risk.nameCheck.result == NameMatch.MATCH || risk.nameCheck.result == NameMatch.CLOSE_MATCH) &&
        amount <= voiceOnlyLimitMinor
  }
}

/** České řadové číslovky ve 2. pádě pro data: „patnáctého prosince“. */
object CzechDates {
  private val ORD =
      listOf(
          "", "prvního", "druhého", "třetího", "čtvrtého", "pátého", "šestého", "sedmého", "osmého", "devátého",
          "desátého", "jedenáctého", "dvanáctého", "třináctého", "čtrnáctého", "patnáctého", "šestnáctého",
          "sedmnáctého", "osmnáctého", "devatenáctého", "dvacátého")

  fun dayGenitive(day: Int): String =
      when {
        day in 1..20 -> ORD[day]
        day in 21..29 -> "dvacátého " + ORD[day - 20]
        day == 30 -> "třicátého"
        day == 31 -> "třicátého prvního"
        else -> day.toString()
      }

  /** „patnáctého prosince“ (+ rok, když není letošní). */
  fun spoken(date: LocalDate, today: LocalDate): String {
    val base = "${dayGenitive(date.dayOfMonth)} ${Czech.monthGenitive(date)}"
    return if (date.year == today.year) base else "$base ${date.year}"
  }
}

/** Shrnutí dopisu / dokumentu z OCR textu. Bez LLM – klíčová slova a InvoiceTextParser. */
object LetterSummarizer {
  data class Letter(
      val sender: String?,
      val kind: String?,
      val amountMinor: Long?,
      val dueDate: LocalDate?,
      val variableSymbol: String?,
      /** Platba připravená k zaplacení (účet + částka), jinak null. */
      val payment: PaymentRequest?,
      /** Účtenka z obchodu – už zaplaceno, nic neplatit (audit #25). */
      val receipt: Boolean = false,
      /** „platba kartou“ / „hotově“ na účtence. */
      val paidBy: String? = null,
      /** Text o platbě mluví (splatnost, účet, VS) – jen pak „zaplaťte v Georgi“. */
      val asksPayment: Boolean = true,
      /** Přeplatek: peníze vám vrátí, nic neplatíte (audit #5). */
      val refund: Boolean = false,
  )

  /** Známý odesílatel: jak ho poznat v textu a jak ho říct po „od“ (2. pád). */
  private class Sender(val name: String, val genitive: String, val pattern: Regex)

  /** Zkratka jen jako celé slovo a velkými písmeny – „PRE“ nesmí najít „preventivní“. */
  private fun acronym(name: String, genitive: String) =
      Sender(name, genitive, Regex("""(?<![\p{L}\d])${Regex.escape(name)}(?![\p{L}\d])"""))

  /** Delší název bez ohledu na velikost písmen, ale taky jen od začátku slova. */
  private fun named(name: String, genitive: String) =
      Sender(name, genitive, Regex("""(?<![\p{L}\d])${Regex.escape(name)}""", RegexOption.IGNORE_CASE))

  private val KNOWN_SENDERS =
      listOf(
          acronym("ČEZ", "ČEZu"),
          acronym("PRE", "PRE"),
          named("innogy", "innogy"),
          acronym("E.ON", "E.ON"),
          named("Pražská plynárenská", "Pražské plynárenské"),
          named("Pražské vodovody", "Pražských vodovodů"),
          acronym("O2", "O2"),
          named("T-Mobile", "T-Mobilu"),
          named("Vodafone", "Vodafonu"),
          acronym("ČSSZ", "České správy sociálního zabezpečení"),
          named("Česká správa sociálního zabezpečení", "České správy sociálního zabezpečení"),
          named("Finanční úřad", "finančního úřadu"),
          acronym("VZP", "VZP"),
          named("Všeobecná zdravotní pojišťovna", "Všeobecné zdravotní pojišťovny"),
          named("Česká spořitelna", "České spořitelny"),
          named("Česká pošta", "České pošty"),
          named("Úřad práce", "úřadu práce"),
          named("Magistrát", "magistrátu"),
          named("Městský úřad", "městského úřadu"),
          named("Exekutorský úřad", "exekutorského úřadu"),
      )

  private fun known(text: String): Sender? = KNOWN_SENDERS.firstOrNull { it.pattern.containsMatchIn(text) }

  /** „Dopis od ČEZu“ u známého odesílatele, jinak „Dopis od odesílatele X“ – jméno se neskloňuje. */
  fun fromWho(sender: String): String =
      KNOWN_SENDERS.firstOrNull { it.name.equals(sender, ignoreCase = true) }?.let { "od ${it.genitive}" }
          ?: "od odesílatele ${sender.trimEnd('.', ',', ':', ' ')}"

  private val KINDS =
      linkedMapOf(
          "upomínka" to listOf("upominka", "upomínka", "výzva k úhradě", "vyzva k uhrade", "po splatnosti"),
          "vyúčtování" to listOf("vyúčtování", "vyuctovani", "vyúčtovaní"),
          "výpis" to listOf("výpis z účtu", "vypis z uctu", "výpis", "vypis"),
          "faktura" to listOf("faktura", "daňový doklad", "danovy doklad"),
          "rozhodnutí" to listOf("rozhodnutí", "rozhodnuti"),
          "oznámení" to listOf("oznámení", "oznameni", "informujeme", "sdělujeme", "sdelujeme"),
      )

  /** Znaky účtenky (už zaplaceno). */
  private val RECEIPT_STRONG =
      listOf("platba kartou", "placeno kartou", "zaplaceno kartou", "uctenka", "dekujeme za nakup", "dekujeme za navstevu",
          "eet", "fik", "bkp")
  private val RECEIPT_WEAK = listOf("dph", "danovy doklad", "zjednoduseny", "ks", "kartou", "hotove", "hotovost", "vraceno")
  private val NOT_LETTER_PAYMENT = listOf("prepl", "vratime", "vratit vam", "bude vracen", "vypis z uctu")

  fun parse(text: String?): Letter? {
    if (text.isNullOrBlank() || text.length < 20) return null
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val low = text.lowercase()
    val plain = IntentClassifier.normalize(text)
    val sender = senderOf(lines)
    // Účtenka z obchodu: zaplaceno, nic neplatit (audit #25). Faktura s účtem a splatností účtenka není.
    fun has(word: String) = Regex("""(?<![a-z])${Regex.escape(word)}(?![a-z])""").containsMatchIn(plain)
    val strong = RECEIPT_STRONG.count(::has)
    val weak = RECEIPT_WEAK.count(::has)
    val itemLines = lines.count { Regex("""\d+[.,]\d{2}\s*(?:k[čc]|czk|[a-d])?\s*$""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
    val invoiceHints = plain.contains("splatnost") || plain.contains("variabilni") || plain.contains("cislo uctu") || plain.contains("iban")
    if (!invoiceHints && (strong >= 1 || (weak >= 1 && itemLines >= 3))) {
      val amount = amountOf(text)
      val paidBy = if (plain.contains("kartou") || plain.contains("karta")) "kartou" else if (plain.contains("hotove") || plain.contains("hotovost")) "hotově" else null
      if (amount != null || sender != null) return Letter(sender, "účtenka", amount, null, null, null, receipt = true, paidBy = paidBy, asksPayment = false)
    }
    var kind = KINDS.entries.firstOrNull { (_, keys) -> keys.any { low.contains(it) } }?.key
    val refund = plain.contains("prepl") || plain.contains("vratime") || plain.contains("vratit vam") || plain.contains("bude vracen")
    if (refund && kind == null) kind = "vyúčtování"
    // Přeplatek nebo výpis z účtu se nikdy nenabízí k platbě (audit #5).
    val payment = if (NOT_LETTER_PAYMENT.any { plain.contains(it) } || kind == "výpis") null else InvoiceTextParser.parse(text)
    val amount = if (kind == "výpis") null else payment?.amountMinor ?: (if (refund) refundOf(text) else amountOf(text))
    val due = payment?.dueDate ?: dueOf(text)
    val vs = payment?.variableSymbol
    // Dopis musí aspoň něco říct: odesílatel + typ, nebo částka.
    if (kind == null && amount == null) return null
    if (sender == null && kind == null) return null
    // Oznámení / cedule bez odesílatele i bez částky: „Dopis: oznámení.“ nic neříká – ať ho přečte ReadAloud.
    if (sender == null && amount == null) return null
    val asksPayment = !refund && (due != null || vs != null || invoiceHints || plain.contains("k uhrade") || plain.contains("doplatek") || kind == "faktura" || kind == "upomínka")
    return Letter(sender, kind, amount, due, vs, payment, asksPayment = asksPayment, refund = refund)
  }

  /** „Dopis od ČEZ: vyúčtování, doplatek tisíc dvě stě korun, splatnost patnáctého prosince.“ */
  fun summarize(text: String?, today: LocalDate = LocalDate.now()): String? = parse(text)?.let { describe(it, today) }

  fun describe(l: Letter, today: LocalDate): String = buildString {
    if (l.receipt) {
      // „Účtenka: Lidl, celkem tři sta čtyřicet devět korun, zaplaceno kartou.“
      append("Účtenka")
      l.sender?.let { append(": ").append(it) }
      l.amountMinor?.let { append(", celkem ").append(Czech.amount(it)) }
      append(if (l.paidBy != null) ", zaplaceno ${l.paidBy}." else ", už zaplaceno.")
      return@buildString
    }
    append(if (l.sender != null) "Dopis ${fromWho(l.sender)}" else "Dopis")
    val parts = mutableListOf<String>()
    l.kind?.let { parts += it }
    l.amountMinor?.let {
      val word =
          when {
            l.refund -> "přeplatek"
            l.kind == "vyúčtování" -> "doplatek"
            l.asksPayment -> "k úhradě"
            else -> "částka"
          }
      parts += "$word ${Czech.amount(it)}"
    }
    l.dueDate?.takeIf { !l.refund }?.let { parts += "splatnost ${CzechDates.spoken(it, today)}" }
    if (parts.isNotEmpty()) append(": ").append(parts.joinToString(", "))
    append(".")
    if (l.refund && l.amountMinor != null) append(" Peníze vám mají vrátit, nic neplaťte.")
    else if (l.amountMinor != null && l.payment == null && l.asksPayment) append(" Číslo účtu jsem nenašla, zaplaťte prosím v Georgi.")
  }

  private fun senderOf(lines: List<String>): String? {
    val head = lines.take(8).joinToString("\n")
    known(head)?.let { return it.name }
    for ((i, l) in lines.withIndex()) {
      val low = l.lowercase()
      if (low.startsWith("odesílatel") || low.startsWith("odesilatel") || low.startsWith("dodavatel")) {
        val rest = l.substringAfter(':', "").trim()
        if (rest.length >= 2) return rest.take(40)
        lines.getOrNull(i + 1)?.let { return it.take(40) }
      }
    }
    known(lines.joinToString(" "))?.let { return it.name }
    // První řádek, který vypadá jako název (písmena, ne adresa ani datum) – nadpis „Oznámení“ / „Faktura“ to není.
    return lines.take(3).firstOrNull { l ->
      l.count { it.isLetter() } >= 3 && l.none { it.isDigit() } && l.length <= 40 && !isKindHeading(l) && !isSentence(l)
    }
  }

  /** „Děkujeme za pochopení.“ je věta, ne odesílatel; „Teplárna Jih a.s.“ odesílatel být může. */
  private fun isSentence(line: String): Boolean {
    val t = line.trim()
    if (t.endsWith("!") || t.endsWith("?")) return true
    return t.endsWith(".") && !Regex("""(?i)(a\.\s?s|s\.\s?r\.\s?o|spol|v\.\s?o\.\s?s|k\.\s?s)\.$""").containsMatchIn(t)
  }

  /** Řádek je jen druh dokumentu („Oznámení“, „FAKTURA – daňový doklad“), ne jméno odesílatele. */
  private fun isKindHeading(line: String): Boolean {
    val low = line.lowercase().trim().trimEnd('.', ':', '!')
    if (KINDS.keys.any { low.startsWith(it) || low.startsWith(IntentClassifier.normalize(it)) }) return true
    return KINDS.values.flatten().any { low == it } || low in HEADINGS
  }

  private val HEADINGS = setOf("upozornění", "upozorneni", "informace", "důležité", "dulezite", "vážení zákazníci", "vazeni zakaznici")

  private val AMOUNT_NEAR =
      Regex("""(?i)(k\s*úhradě|k\s*uhrade|doplatek|částka|castka|celkem)[^0-9]{0,30}(\d{1,3}(?:[ . ]\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)\s*(kč|czk|,-)?""")

  private val REFUND_NEAR =
      Regex("""(?i)(přeplatek|preplatek|vrátíme|vratime)[^0-9]{0,30}(\d{1,3}(?:[ . ]\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)\s*(kč|czk|,-)?""")

  private fun refundOf(text: String): Long? = amountFrom(REFUND_NEAR.find(text))

  private fun amountOf(text: String): Long? = amountFrom(AMOUNT_NEAR.find(text))

  private fun amountFrom(found: MatchResult?): Long? {
    val m = found ?: return null
    val raw = m.groupValues[2].replace(" ", "").replace(".", "").replace(" ", "")
    val whole = raw.substringBefore(',').toLongOrNull() ?: return null
    val frac = raw.substringAfter(',', "").padEnd(2, '0').take(2).toLongOrNull() ?: 0
    return whole * 100 + frac
  }

  private val DUE = Regex("""(?i)splatnost\w*[^0-9]{0,20}(\d{1,2})\.\s?(\d{1,2})\.\s?(\d{4})""")

  private fun dueOf(text: String): LocalDate? {
    val m = DUE.find(text) ?: return null
    return runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
  }
}

/** Cena v cizí měně na cenovce / jídelním lístku → orientační cena v korunách. */
object PriceTag {
  data class Price(val currency: String, val amountMinor: Long)

  /** Položka s cenou („Pizza Margherita“, 9,50 €); [item] = text před cenou na řádku, null když tam nic není. */
  data class Item(val item: String?, val price: Price)

  // Tisíce s mezerou („1 299 €“, audit #29), desetinná čárka/tečka.
  private const val NUM = """(\d{1,3}(?:[  ]\d{3})+|\d{1,6})(?:[.,](\d{1,2}))?"""
  private const val CODES = """€|EUR|USD|\$|£|GBP|CHF|PLN|zł|HUF|Ft"""
  private val BEFORE = Regex("""(?<![\p{L}\d])(€|\$|£|EUR|USD|GBP|CHF|PLN|HUF)\s?$NUM(?![\d])""")
  private val AFTER = Regex("""(?<![\d.,])$NUM\s?($CODES)(?![\p{L}])""", RegexOption.IGNORE_CASE)

  /** Delší text (leták, dopis), kde je cena jen zmíněná, se čte, ne převádí. */
  private const val MAX_LINES = 5

  fun find(text: String?): Price? = findAll(text).firstOrNull()?.price

  /** Až tři položky s cenou v cizí měně, jen z krátkého textu (cenovka, jídelní lístek). */
  fun findAll(text: String?): List<Item> {
    if (text.isNullOrBlank()) return emptyList()
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size > MAX_LINES) return emptyList()
    val out = mutableListOf<Item>()
    for ((i, line) in lines.withIndex()) {
      val hit =
          BEFORE.find(line)?.let { m -> Triple(m, code(m.groupValues[1]), minor(m.groupValues[2], m.groupValues[3])) }
              ?: AFTER.find(line)?.let { m -> Triple(m, code(m.groupValues[3]), minor(m.groupValues[1], m.groupValues[2])) }
              ?: continue
      val (m, cur, amount) = hit
      amount ?: continue
      val label =
          line.substring(0, m.range.first).trim().trimEnd(':', '-', '–', '.', ' ').takeIf { it.count(Char::isLetter) >= 2 }
              ?: lines.getOrNull(i - 1)?.takeIf { prev -> prev.none { it.isDigit() } && prev.count(Char::isLetter) >= 2 && prev.length <= 40 }
      out += Item(label, Price(cur, amount))
      if (out.size == 3) break
    }
    return out
  }

  private fun code(s: String) =
      when (s.uppercase()) {
        "€", "EUR" -> "EUR"
        "$", "USD" -> "USD"
        "£", "GBP" -> "GBP"
        "ZŁ", "PLN" -> "PLN"
        "FT", "HUF" -> "HUF"
        else -> s.uppercase()
      }

  private fun minor(whole: String, frac: String): Long? {
    val w = whole.filter { it.isDigit() }.toLongOrNull() ?: return null
    val f = if (frac.isEmpty()) 0L else frac.padEnd(2, '0').toLong()
    return w * 100 + f
  }

  /** haléře za cizí měnu → přibližně korun, zaokrouhleno pro řeč. */
  fun czkMinor(price: Price, czkPerUnitMinor: Long): Long {
    val exact = price.amountMinor * czkPerUnitMinor / 100 // haléře
    val kc = exact / 100
    val rounded =
        when {
          kc < 100 -> kc
          kc < 1000 -> (kc + 5) / 10 * 10
          else -> (kc + 50) / 100 * 100
        }
    return rounded * 100
  }

  /** „dvacet pět eur“, „devět eur padesát“, „dvanáct dolarů“ – cena tak, jak je na cenovce (audit #51). */
  fun spoken(price: Price): String {
    val whole = price.amountMinor / 100
    val cents = price.amountMinor % 100
    val (gender, forms) =
        when (price.currency) {
          "EUR" -> Czech.Gender.MASCULINE to Triple("euro", "eura", "eur")
          "USD" -> Czech.Gender.MASCULINE to Triple("dolar", "dolary", "dolarů")
          "GBP" -> Czech.Gender.FEMININE to Triple("libra", "libry", "liber")
          "CHF" -> Czech.Gender.MASCULINE to Triple("frank", "franky", "franků")
          "PLN" -> Czech.Gender.MASCULINE to Triple("zlotý", "zloté", "zlotých")
          "HUF" -> Czech.Gender.MASCULINE to Triple("forint", "forinty", "forintů")
          else -> Czech.Gender.MASCULINE to Triple(price.currency, price.currency, price.currency)
        }
    val number =
        when {
          price.currency == "EUR" && whole == 1L -> "jedno"
          price.currency == "EUR" && whole == 2L -> "dvě"
          else -> Czech.number(whole, gender)
        }
    val main = "$number ${Czech.form(whole, forms.first, forms.second, forms.third)}"
    return if (cents > 0) "$main ${Czech.number(cents)}" else main
  }

  /** „Cena dvacet pět eur, to je asi šest set deset korun.“ Bez kurzu aspoň cena v cizí měně. */
  fun sentence(price: Price, czkPerUnitMinor: Long?): String = sentence(listOf(Item(null, price)), czkPerUnitMinor)

  /** Jedna cena, nebo až tři položky jídelního lístku: „Pizza Margherita devět eur padesát, asi dvě stě třicet korun; …“. */
  fun sentence(items: List<Item>, czkPerUnitMinor: Long?): String {
    val rate = czkPerUnitMinor?.takeIf { it > 0 }
    if (items.size == 1) {
      val p = items[0].price
      val name = items[0].item?.let { "$it: " } ?: ""
      if (rate == null) return "${name}cena ${spoken(p)}, kurz teď nemám k dispozici.".replaceFirstChar { it.uppercase() }
      return "${name}cena ${spoken(p)}, to je asi ${Czech.amount(czkMinor(p, rate))}.".replaceFirstChar { it.uppercase() }
    }
    val parts =
        items.joinToString("; ") { i ->
          val head = listOfNotNull(i.item, spoken(i.price)).joinToString(" ")
          if (rate == null) head else "$head, asi ${Czech.amount(czkMinor(i.price, rate))}"
        }
    return "$parts." + if (rate == null) " Kurz teď nemám k dispozici." else ""
  }
}

/** Ranní přehled: pozdrav, co přišlo, co čeká k zaplacení, co Strážce zastavil. */
object Briefing {
  suspend fun build(
      user: UserProfile,
      now: LocalDateTime,
      data: AccountData?,
      stoppedThisWeek: Int,
  ): String {
    val hour = now.hour
    val greeting = if (hour < 10) "Dobré ráno" else if (hour < 18) "Dobrý den" else "Dobrý večer"
    val parts = mutableListOf("$greeting, ${user.name}.")
    val today = now.toLocalDate()
    if (data != null) {
      val incoming =
          runCatching { data.transactions(today.minusDays(1), today) }.getOrDefault(emptyList()).filter { it.amountMinor > 0 }
      incoming.maxByOrNull { it.amountMinor }?.let { tx ->
        val n = BankQuestionParser.normalize(tx.counterparty.orEmpty() + " " + tx.category.orEmpty())
        val what =
            when {
              "duchod" in n || "cssz" in n -> "důchod"
              "mzda" in n || "vyplata" in n || "plat" in n.split(' ') -> "výplata"
              else -> "platba" + (tx.counterparty?.let { " od $it" } ?: "")
            }
        val day = if (tx.date == today) "Dnes" else "Včera"
        val verb = if (what == "důchod") "přišel" else "přišla"
        parts += "$day vám $verb $what, ${Czech.amount(tx.amountMinor)}."
      }
      val answers = BankAnswers(user) { today }
      runCatching { answers.bills(data, today) }.getOrNull()?.firstOrNull()?.let { b ->
        parts += "Čeká vás: ${answers.billText(b, today)}."
      }
      runCatching { data.balance() }.getOrNull()?.let { parts += "Na účtu máte ${Czech.amount(it.availableMinor, it.currency)}." }
    }
    if (stoppedThisWeek > 0) {
      val plateb = Czech.form(stoppedThisWeek.toLong(), "podezřelou platbu", "podezřelé platby", "podezřelých plateb")
      val count = if (stoppedThisWeek == 1) "jednu" else Czech.number(stoppedThisWeek.toLong(), Czech.Gender.FEMININE)
      parts += "Tento týden jsem zastavila $count $plateb."
    }
    return parts.joinToString(" ")
  }
}
