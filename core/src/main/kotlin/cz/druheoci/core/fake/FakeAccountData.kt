package cz.druheoci.core.fake

import cz.druheoci.core.AccountData
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import java.time.LocalDate

/**
 * Demo účet paní Marie na tři měsíce zpět: důchod, nájem, O2 a energie (z [DemoData.history]),
 * nákupy jídla, lékárna, benzín a kino – aby odpovědi „Zeptat se banky“ dávaly smysl.
 */
class FakeAccountData(private val today: () -> LocalDate = { LocalDate.now() }) : AccountData {
  override val sourceLabel = "demo data"

  override suspend fun balance() = Balance(2_340_000)

  override suspend fun transactions(from: LocalDate, to: LocalDate): List<AccountTransaction> {
    val t = today()
    val bills =
        DemoData.history(t).map {
          AccountTransaction(it.date, -it.amountMinor, it.name, if (it.name == "O2") "telefon" else "energie")
        }
    val monthly = mutableListOf<AccountTransaction>()
    for (m in 0L..2L) {
      val month = t.minusMonths(m)
      fun on(day: Int, amount: Long, who: String, cat: String) {
        val d = month.withDayOfMonth(day.coerceAtMost(month.lengthOfMonth()))
        if (!d.isAfter(t) && d != t.minusDays(1) && d != t.minusDays(3)) monthly += AccountTransaction(d, amount, who, cat)
      }
      on(10, 1_850_000, "Důchod ČSSZ", "příjem")
      on(5, -980_000, "Nájem", "bydlení")
      on(2, -86_400 - m * 3_100, "Albert", "jídlo")
      on(9, -112_900 + m * 4_000, "Albert", "jídlo")
      on(16, -74_350, "Albert", "jídlo")
      on(23, -95_800 - m * 2_000, "Albert", "jídlo")
      on(6, -53_200, "Lidl", "jídlo")
      on(19, -41_700, "Lidl", "jídlo")
      on(12, -18_500, "Pekárna U Lípy", "jídlo")
      on(8, -42_000, "Dr.Max lékárna", "zdraví")
      on(22, -28_900 - m * 1_000, "Benu lékárna", "zdraví")
      on(4, -125_000, "Benzina", "doprava")
      on(18, -118_000, "Benzina", "doprava")
      on(14, -36_000, "Kino Světozor", "zábava")
    }
    // Pevné nedávné nákupy pro „co jsem naposledy platila“ (včera, předevčírem…).
    val recent =
        listOf(
            AccountTransaction(t.minusDays(1), -64_250, "Albert", "jídlo"),
            AccountTransaction(t.minusDays(3), -28_900, "Lékárna", "zdraví"),
        )
    return (bills + monthly + recent).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedByDescending { it.date }
  }
}
