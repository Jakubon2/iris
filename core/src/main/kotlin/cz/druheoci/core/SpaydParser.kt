package cz.druheoci.core

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Parser QR Platby (Short Payment Descriptor, SPAYD), např.
 * `SPD*1.0*ACC:CZ6508000000192000145399+GIBACZPX*AM:1249.00*CC:CZK*RN:O2*X-VS:2611*DT:20261130`
 *
 * Klíče KEY:VALUE oddělené `*`, pořadí libovolné, hodnoty mohou být procentově kódované
 * (`%2A` = `*`). Neznámé klíče se ignorují.
 */
object SpaydParser {
  private val DATE = DateTimeFormatter.BASIC_ISO_DATE
  private val AMOUNT = Regex("""^\d{1,7}(\.\d{1,2})?$""")
  private val SYMBOL = Regex("""^\d{1,10}$""")

  fun parse(raw: String): QrResult {
    val text = raw.trim()
    val parts = text.split('*')
    if (parts.size < 2 || !parts[0].equals("SPD", ignoreCase = true)) return QrResult.NotPayment(raw)
    if (!Regex("""^\d+\.\d+$""").matches(parts[1])) return QrResult.Invalid(raw, "chybí verze formátu")

    val fields = mutableMapOf<String, String>()
    for (part in parts.drop(2)) {
      if (part.isEmpty()) continue
      val colon = part.indexOf(':')
      if (colon <= 0) return QrResult.Invalid(raw, "poškozené pole „$part“")
      val key = part.substring(0, colon).uppercase()
      val value =
          try {
            percentDecode(part.substring(colon + 1))
          } catch (e: IllegalArgumentException) {
            return QrResult.Invalid(raw, "poškozené kódování v poli $key")
          }
      fields.putIfAbsent(key, value)
    }

    val acc = fields["ACC"] ?: return QrResult.Invalid(raw, "chybí číslo účtu")
    val iban = Iban.normalize(acc.substringBefore('+'))
    val bic = acc.substringAfter('+', "").ifBlank { null }
    if (!Iban.isValid(iban)) return QrResult.Invalid(raw, "neplatný IBAN")

    val amountMinor =
        fields["AM"]?.let { am ->
          if (!AMOUNT.matches(am)) return QrResult.Invalid(raw, "neplatná částka")
          toMinor(am)
        }
    val currency = fields["CC"]?.uppercase() ?: "CZK"
    if (!Regex("^[A-Z]{3}$").matches(currency)) return QrResult.Invalid(raw, "neplatná měna")

    for (key in listOf("X-VS", "X-SS", "X-KS")) {
      val v = fields[key] ?: continue
      if (!SYMBOL.matches(v)) return QrResult.Invalid(raw, "neplatný symbol $key")
    }

    val dueDate =
        fields["DT"]?.let {
          try {
            LocalDate.parse(it, DATE)
          } catch (e: DateTimeParseException) {
            return QrResult.Invalid(raw, "neplatné datum splatnosti")
          }
        }

    return QrResult.Found(
        PaymentRequest(
            iban = iban,
            bic = bic,
            amountMinor = amountMinor,
            currency = currency,
            recipientName = fields["RN"]?.ifBlank { null },
            message = fields["MSG"]?.ifBlank { null },
            variableSymbol = fields["X-VS"],
            constantSymbol = fields["X-KS"],
            specificSymbol = fields["X-SS"],
            dueDate = dueDate,
            rawPayload = raw,
        ),
    )
  }

  /** Sestaví SPAYD řetězec (pro demo data a tisk QR kódů). */
  fun build(req: PaymentRequest): String = buildString {
    append("SPD*1.0*ACC:").append(req.iban)
    req.bic?.let { append('+').append(it) }
    req.amountMinor?.let { append("*AM:").append(fromMinor(it)) }
    append("*CC:").append(req.currency)
    req.recipientName?.let { append("*RN:").append(encode(it)) }
    req.message?.let { append("*MSG:").append(encode(it)) }
    req.variableSymbol?.let { append("*X-VS:").append(it) }
    req.constantSymbol?.let { append("*X-KS:").append(it) }
    req.specificSymbol?.let { append("*X-SS:").append(it) }
    req.dueDate?.let { append("*DT:").append(it.format(DATE)) }
  }

  /** "1249.5" → 124950 bez Double. */
  internal fun toMinor(am: String): Long {
    val whole = am.substringBefore('.')
    val frac = am.substringAfter('.', "").padEnd(2, '0')
    return whole.toLong() * 100 + frac.toLong()
  }

  internal fun fromMinor(minor: Long): String = "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"

  private fun encode(s: String): String = s.replace("%", "%25").replace("*", "%2A")

  private fun percentDecode(s: String): String {
    if ('%' !in s) return s
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < s.length) {
      val c = s[i]
      if (c == '%') {
        val hex = s.substring(i + 1, minOf(i + 3, s.length))
        require(hex.length == 2 && hex.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }) { "bad" }
        out.write(hex.toInt(16))
        i += 3
      } else {
        out.write(c.toString().toByteArray(Charsets.UTF_8))
        i++
      }
    }
    return out.toString(Charsets.UTF_8)
  }
}
