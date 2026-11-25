package cz.druheoci.core.fake

import cz.druheoci.core.AccountData
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import java.time.LocalDate

/** Demo účet paní Marie: zůstatek 23 400 Kč, platby z [DemoData.history] a pár nákupů. */
class FakeAccountData(private val today: () -> LocalDate = { LocalDate.now() }) : AccountData {
  override val sourceLabel = "demo data"

  override suspend fun balance() = Balance(2_340_000)

  override suspend fun transactions(from: LocalDate, to: LocalDate): List<AccountTransaction> {
    val t = today()
    val bills =
        DemoData.history(t).map {
          AccountTransaction(it.date, -it.amountMinor, it.name, if (it.name == "O2") "telefon" else "energie")
        }
    val shopping =
        listOf(
            AccountTransaction(t.minusDays(1), -64_250, "Albert", "jídlo"),
            AccountTransaction(t.minusDays(3), -28_900, "Lékárna", "zdraví"),
            AccountTransaction(t.minusDays(6), -113_000, "Albert", "jídlo"),
            AccountTransaction(t.minusDays(9), -18_500, "Pekárna", "jídlo"),
            AccountTransaction(t.minusDays(15), 1_850_000, "Důchod ČSSZ", "příjem"),
            AccountTransaction(t.minusDays(17), -42_000, "Lékárna", "zdraví"),
            AccountTransaction(t.minusDays(33), -97_500, "Albert", "jídlo"),
            AccountTransaction(t.minusDays(45), 1_850_000, "Důchod ČSSZ", "příjem"),
        )
    return (bills + shopping).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedByDescending { it.date }
  }
}
