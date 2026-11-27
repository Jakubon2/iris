package cz.druheoci.core

import java.time.LocalDate

/**
 * Platba z textu faktury bez QR kódu (text z OCR – ML Kit, česky, řádky mohou být rozházené).
 * Čistý Kotlin, bez sítě a bez LLM.
 *
 * Hledá: IBAN (CZ…), jinak číslo účtu `[předčíslí-]číslo/kód banky` → IBAN; částku u „K úhradě“
 * (přednost), „Částka“, „Celkem“; VS, KS, SS; splatnost; dodavatele. Bez účtu nebo částky vrací null.
 * Výsledek má `source = INVOICE_TEXT` – údaje je nutné přečíst uživateli (konec účtu).
 */
object InvoiceTextParser {
  private val IBAN = Regex("""C\s*Z\s*(\d\s*\d)((?:\s*\d){20})""")
  private val ACCOUNT = Regex("""(?<![\d/-])(?:(\d{1,6})\s*-\s*)?(\d{2,10})\s*/\s*(\d{4})(?!\d)""")

  /** Kódy bank v ČR – aby „11/2026“ (měsíc/rok) nebylo číslo účtu. */
  private val BANK_CODES =
      setOf(
          "0100", "0300", "0600", "0710", "0800", "2010", "2060", "2070", "2100", "2200", "2220", "2250", "2260",
          "2600", "2700", "3030", "3050", "3060", "3500", "4000", "4300", "5500", "5800", "6000", "6100", "6200",
          "6210", "6300", "6363", "6700", "6800", "7910", "7950", "7960", "7970", "7990", "8030", "8040", "8060",
          "8090", "8150", "8190", "8198", "8199", "8200", "8220", "8250", "8255", "8265", "8270", "8280", "8293",
          "8299", "8500")
  private val AMOUNT =
      Regex("""(?<![\d.,])(\d{1,3}(?:[  .]\d{3})+|\d{1,9})(?:,(\d{2}|-{1,2}))?(?:\s*(kc|czk))?(?![\d])""")
  private val DATE = Regex("""(\d{1,2})\s*\.\s*(\d{1,2})\s*\.\s*(\d{4})""")

  /** Klíčová slova pro částku v pořadí priority (bez diakritiky, malá písmena). */
  private val AMOUNT_KEYS = listOf("k uhrade", "castka k uhrade", "doplatek", "castka", "celkem")

  /** Klíče, u kterých nula znamená „nic neplatíte“ – pak se NEsmí sáhnout po „Celkem“ (zaplaceno zálohami). */
  private val ZERO_MEANS_NOTHING = listOf("k uhrade", "castka k uhrade", "doplatek", "zbiva uhradit", "zbyva uhradit")

  private val NOT_A_BILL = listOf("preplatek", "vratime", "vratit vam", "bude vracen", "vypis z uctu", "vypis z bezneho uctu")

  fun parse(text: String): PaymentRequest? {
    if (text.isBlank()) return null
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val norm = lines.map { IntentClassifier.normalize(it) }
    val fixed = lines.map(::fixOcrDigits)

    // Přeplatek, vrácení peněz a výpis z účtu nejsou nic k zaplacení (audit #5).
    val all = norm.joinToString("\n")
    if (NOT_A_BILL.any { all.contains(it) }) return null
    if (all.contains("zustatek") && (all.contains("prijm") || all.contains("vydaj"))) return null

    val iban = findIban(fixed) ?: findAccount(fixed) ?: return null
    val amount = findAmount(norm, fixed) ?: return null

    return PaymentRequest(
        iban = iban,
        amountMinor = amount,
        recipientName = findSupplier(lines, norm),
        variableSymbol = findSymbol(norm, fixed, listOf("variabilni symbol", "var. symbol", "var symbol", "vs")),
        constantSymbol = findSymbol(norm, fixed, listOf("konstantni symbol", "konst. symbol", "ks:")),
        specificSymbol = findSymbol(norm, fixed, listOf("specificky symbol", "spec. symbol", "ss:")),
        dueDate = findDueDate(norm, fixed),
        rawPayload = "",
        source = PaymentSource.INVOICE_TEXT,
    )
  }

  /** OCR plete O/o a 0, l/I a 1 – opravujeme jen uvnitř čísel. */
  internal fun fixOcrDigits(line: String): String {
    val o = Regex("""(?<=\d)[Oo]|[Oo](?=\d)|(?<=\d[ .,])[Oo]|[Oo](?=[ .,]?\d)""")
    val l = Regex("""(?<=\d)[lI](?=[\dOo])|(?<=[\dOo])[lI](?=\d)""")
    var cur = line
    repeat(6) {
      val next = o.replace(l.replace(cur, "1"), "0")
      if (next == cur) return cur
      cur = next
    }
    return cur
  }

  private fun findIban(lines: List<String>): String? {
    for (m in IBAN.findAll(lines.joinToString("\n"))) {
      val candidate = Iban.normalize("CZ" + m.groupValues[1] + m.groupValues[2])
      if (Iban.isValid(candidate)) return candidate
    }
    return null
  }

  private fun findAccount(lines: List<String>): String? {
    for (line in lines) {
      for (m in ACCOUNT.findAll(line)) {
        val (prefix, number, bank) = m.destructured
        if (bank !in BANK_CODES) continue
        if (number.trimStart('0').length < 2) continue
        return Iban.czech(bank, prefix, number)
      }
    }
    return null
  }

  private fun findAmount(norm: List<String>, fixed: List<String>): Long? {
    // „K úhradě: 0,00 Kč“ = zaplaceno (zálohami) – žádný pád na „Celkem“.
    for ((i, n) in norm.withIndex()) {
      for (key in ZERO_MEANS_NOTHING) {
        val at = n.indexOf(key)
        if (at < 0) continue
        val rest = n.substring(at + key.length)
        val next = norm.getOrNull(i + 1).orEmpty()
        val zero = Regex("""^[\s:.]*0(?:[,.]0{1,2}|,-)?(?:\s*(kc|czk))?\s*$""")
        if (zero.containsMatchIn(rest) || (rest.isBlank() && zero.containsMatchIn(next))) return null
      }
    }
    for (key in AMOUNT_KEYS) {
      for ((i, n) in norm.withIndex()) {
        val at = n.indexOf(key)
        if (at < 0) continue
        // Stejný řádek za klíčovým slovem, pak až 2 další řádky (OCR rozdělí tabulku).
        val sameLine = fixed[i].substring(minOf(fixed[i].length, at + key.length))
        amountIn(sameLine, requireMarker = false)?.let { return it }
        for (j in i + 1..minOf(i + 2, fixed.lastIndex)) amountIn(fixed[j], requireMarker = true)?.let { return it }
      }
    }
    return null
  }

  /** requireMarker: číslo musí mít haléře, „,-“ nebo „Kč“, nebo být na řádku samo (ne datum, ne kusy). */
  private fun amountIn(segment: String, requireMarker: Boolean): Long? {
    val s = IntentClassifier.normalize(segment)
    for (m in AMOUNT.findAll(s)) {
      val whole = m.groupValues[1].replace(Regex("[  .]"), "")
      val dec = m.groupValues[2]
      val currency = m.groupValues[3]
      val hasMarker = dec.isNotEmpty() || currency.isNotEmpty()
      val alone = s.trim() == m.value.trim()
      if (!hasMarker && (requireMarker && !alone)) continue
      if (!hasMarker && !alone && DATE.containsMatchIn(s)) continue
      val cents = if (dec.length == 2 && dec.all { it.isDigit() }) dec.toLong() else 0L
      val value = whole.toLongOrNull() ?: continue
      if (value == 0L && cents == 0L) continue
      return value * 100 + cents
    }
    return null
  }

  private fun findSymbol(norm: List<String>, fixed: List<String>, keys: List<String>): String? {
    for ((i, n) in norm.withIndex()) {
      for (key in keys) {
        val end = keyEnd(n, key) ?: continue
        val rest = fixed[i].substring(minOf(fixed[i].length, end))
        Regex("""^[\s:.]*(\d{1,10})(?!\d)""").find(rest)?.let { return it.groupValues[1] }
        if (rest.isBlank() && i + 1 <= fixed.lastIndex) {
          Regex("""^\s*(\d{1,10})\s*$""").find(fixed[i + 1])?.let { return it.groupValues[1] }
        }
      }
    }
    return null
  }

  /**
   * Konec klíčového slova v řádku. Krátké klíče („vs“) jen jako samostatné slovo;
   * klíče s dvojtečkou („ks:“, „ss:“) jen s dvojtečkou – „1 ks“ jsou kusy, ne konstantní symbol.
   */
  private fun keyEnd(line: String, key: String): Int? {
    if (key.length > 3) return line.indexOf(key).takeIf { it >= 0 }?.let { it + key.length }
    val k = Regex.escape(key.trimEnd(':'))
    val pattern = if (key.endsWith(":")) """(?<![a-z])$k\s*:""" else """(?<![a-z])$k(?![a-z])"""
    return Regex(pattern).find(line)?.range?.last?.plus(1)
  }

  private fun findDueDate(norm: List<String>, fixed: List<String>): LocalDate? {
    for ((i, n) in norm.withIndex()) {
      val at = n.indexOf("splatnost")
      if (at < 0) continue
      for (j in i..minOf(i + 1, fixed.lastIndex)) {
        val src = if (j == i) fixed[j].substring(at) else fixed[j]
        DATE.find(src)?.let { m ->
          val (d, mo, y) = m.destructured
          return runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()) }.getOrNull()
        }
      }
    }
    return null
  }

  private fun findSupplier(lines: List<String>, norm: List<String>): String? {
    val i = norm.indexOfFirst { it.startsWith("dodavatel") }
    if (i < 0) return null
    val rest = lines[i].substring("dodavatel".length).trim().trimStart(':').trim()
    val name = if (rest.isEmpty() || rest.startsWith("(")) lines.getOrNull(i + 1) else rest
    return name?.takeIf { it.isNotBlank() && it.length <= 60 }
  }
}
