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

  fun parse(text: String?): Letter? {
    if (text.isNullOrBlank() || text.length < 20) return null
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val low = text.lowercase()
    val kind = KINDS.entries.firstOrNull { (_, keys) -> keys.any { low.contains(it) } }?.key
    val sender = senderOf(lines)
    val payment = InvoiceTextParser.parse(text)
    val amount = payment?.amountMinor ?: amountOf(text)
    val due = payment?.dueDate ?: dueOf(text)
    val vs = payment?.variableSymbol
    // Dopis musí aspoň něco říct: odesílatel + typ, nebo částka.
    if (kind == null && amount == null) return null
    if (sender == null && kind == null) return null
    // Oznámení / cedule bez odesílatele i bez částky: „Dopis: oznámení.“ nic neříká – ať ho přečte ReadAloud.
    if (sender == null && amount == null) return null
    return Letter(sender, kind, amount, due, vs, payment)
  }

  /** „Dopis od ČEZ: vyúčtování, doplatek tisíc dvě stě korun, splatnost patnáctého prosince.“ */
  fun summarize(text: String?, today: LocalDate = LocalDate.now()): String? = parse(text)?.let { describe(it, today) }

  fun describe(l: Letter, today: LocalDate): String = buildString {
    append(if (l.sender != null) "Dopis ${fromWho(l.sender)}" else "Dopis")
    val parts = mutableListOf<String>()
    l.kind?.let { parts += it }
    l.amountMinor?.let {
      val word = if (l.kind == "vyúčtování") "doplatek" else "k úhradě"
      parts += "$word ${Czech.amount(it)}"
    }
    l.dueDate?.let { parts += "splatnost ${CzechDates.spoken(it, today)}" }
    if (parts.isNotEmpty()) append(": ").append(parts.joinToString(", "))
    append(".")
    if (l.amountMinor != null && l.payment == null) append(" Číslo účtu jsem nenašla, zaplaťte prosím v Georgi.")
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

  private fun amountOf(text: String): Long? {
    val m = AMOUNT_NEAR.find(text) ?: return null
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

  private val SYMBOL_BEFORE = Regex("""([€$£])\s?(\d{1,6}(?:[.,]\d{1,2})?)""")
  private val SYMBOL_AFTER = Regex("""(\d{1,6}(?:[.,]\d{1,2})?)\s?(€|EUR|eur|USD|usd|\$|£|GBP)""")

  fun find(text: String?): Price? {
    if (text.isNullOrBlank()) return null
    SYMBOL_BEFORE.find(text)?.let { m -> return Price(code(m.groupValues[1]), minor(m.groupValues[2]) ?: return@let) }
    SYMBOL_AFTER.find(text)?.let { m -> return Price(code(m.groupValues[2]), minor(m.groupValues[1]) ?: return@let) }
    return null
  }

  private fun code(s: String) =
      when (s.uppercase()) {
        "€", "EUR" -> "EUR"
        "$", "USD" -> "USD"
        "£", "GBP" -> "GBP"
        else -> s.uppercase()
      }

  private fun minor(s: String): Long? {
    val norm = s.replace(',', '.')
    return runCatching { BigDecimal(norm).multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong() }.getOrNull()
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

  fun sentence(price: Price, czkPerUnitMinor: Long?): String {
    if (czkPerUnitMinor == null || czkPerUnitMinor <= 0) return "Vidím cenu v cizí měně, ale kurz teď nemám k dispozici."
    return "To je asi ${Czech.amount(czkMinor(price, czkPerUnitMinor))}."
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
      val upcoming = runCatching { BankAnswers(user) { today }.answer(BankQuestion.UpcomingBills, data) }.getOrNull()
      if (upcoming != null && upcoming.startsWith("Podle minulých měsíců")) {
        val first = upcoming.substringAfter(": ").split(" Obvykle ").first().trim()
        parts += if (first.endsWith(".")) first else "$first."
      }
      runCatching { data.balance() }.getOrNull()?.let { parts += "Na účtu máte ${Czech.amount(it.availableMinor, it.currency)}." }
    }
    if (stoppedThisWeek > 0) {
      val plateb = Czech.form(stoppedThisWeek.toLong(), "podezřelou platbu", "podezřelé platby", "podezřelých plateb")
      val count = if (stoppedThisWeek == 1) "jednu" else Czech.number(stoppedThisWeek.toLong(), Czech.Gender.FEMININE)
      parts += "Iris tento týden zastavila $count $plateb."
    }
    return parts.joinToString(" ")
  }
}
