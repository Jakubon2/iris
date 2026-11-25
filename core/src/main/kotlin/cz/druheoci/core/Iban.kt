package cz.druheoci.core

import java.math.BigInteger

object Iban {
  /** Odstraní mezery a převede na velká písmena. */
  fun normalize(iban: String): String = iban.filterNot { it.isWhitespace() }.uppercase()

  /** Kontrola délky, tvaru a kontrolního součtu mod 97 (ISO 13616). */
  fun isValid(iban: String): Boolean {
    val s = normalize(iban)
    if (s.length !in 15..34) return false
    if (!s.substring(0, 2).all { it in 'A'..'Z' }) return false
    if (!s.substring(2, 4).all { it.isDigit() }) return false
    if (!s.all { it.isLetterOrDigit() && it.code < 128 }) return false
    if (s.startsWith("CZ") && s.length != 24) return false
    return mod97(s.substring(4) + s.substring(0, 4)) == 1
  }

  /** Poslední 4 číslice – jediná část IBANu, kterou smíme logovat a říkat nahlas. */
  fun last4(iban: String): String = normalize(iban).takeLast(4)

  /**
   * Sestaví český IBAN z čísla účtu (předčíslí-číslo/kód banky). Slouží pro demo data a testy.
   * Kontrolu čísla účtu podle vah ČNB neřeší.
   */
  fun czech(bankCode: String, prefix: String, number: String): String {
    require(bankCode.length == 4 && bankCode.all { it.isDigit() })
    val bban = bankCode + prefix.padStart(6, '0') + number.padStart(10, '0')
    require(bban.length == 20 && bban.all { it.isDigit() })
    val check = 98 - mod97(bban + "CZ00")
    return "CZ" + check.toString().padStart(2, '0') + bban
  }

  private fun mod97(s: String): Int {
    val digits = buildString {
      for (c in s) {
        if (c.isDigit()) append(c) else append(c - 'A' + 10)
      }
    }
    return BigInteger(digits).mod(BigInteger.valueOf(97)).toInt()
  }
}
