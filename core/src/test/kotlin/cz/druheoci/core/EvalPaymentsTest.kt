package cz.druheoci.core

import cz.druheoci.core.fake.FakePayeeRegistry
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakeReportedAccounts
import java.io.File
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Evaluace Strážce na SYNTETICKÉ sadě plateb (docs/eval.md). Deterministická (pevný seed).
 * Výsledek se zapisuje do core/build/eval/payments.md, odkud se přenáší do docs/eval.md.
 *
 * Zastaveno = REPORTED nebo NAME_MISMATCH (platba se nenabídne).
 * Upozorněno = UNUSUAL_AMOUNT, DUPLICATE, NEW_RECIPIENT (platba se nabídne s varováním / informací).
 */
class EvalPaymentsTest {
  private val today = LocalDate.of(2026, 11, 25)

  private data class Case(val kind: String, val fraud: Boolean, val req: PaymentRequest)

  private val firstNames = listOf("Jan", "Petr", "Pavel", "Tomáš", "Martin", "Jana", "Eva", "Marie", "Lucie", "Hana")
  private val lastNames =
      listOf("Novák", "Svoboda", "Dvořák", "Černý", "Procházka", "Kučera", "Veselý", "Horák", "Němec", "Marek")

  private fun femaleSurname(s: String) =
      when {
        s.endsWith("ý") -> s.dropLast(1) + "á"
        s.endsWith("a") -> s.dropLast(1) + "ová"
        s.endsWith("ek") -> s.dropLast(2) + "ková"
        else -> s + "ová"
      }

  private fun person(r: Random): String {
    val f = firstNames[r.nextInt(firstNames.size)]
    val l = lastNames[r.nextInt(lastNames.size)]
    return if (f.endsWith("a") || f == "Marie") "$f ${femaleSurname(l)}" else "$f $l"
  }

  private val companies =
      listOf("Energie Praha", "Vodárny Kladno", "Teplárny Brno", "Plyn Morava", "Internet Plus", "Pojišťovna Jistota",
          "Bytové družstvo Lípa", "Autoservis Dvořák", "Pekárna U Mlýna", "Zubní ordinace Smile")

  private fun iban(n: Int) = Iban.czech("0800", "", (5_000_000_000L + n).toString())

  @Test
  fun `evaluace Straze na synteticke sade`() = runTest {
    val r = Random(2026)
    val history = mutableListOf<PastPayment>()
    val names = mutableMapOf<String, String>()
    val reported = mutableSetOf<String>()
    val cases = mutableListOf<Case>()
    var n = 0

    // Známí odběratelé: historie 12 měsíců, každý má účet a jméno v registru.
    val known =
        companies.map { c ->
          val acc = iban(n++)
          val typical = (r.nextInt(5, 40) * 10_000).toLong()
          names[acc] = "$c a.s."
          for (m in 1..12) history += PastPayment(acc, typical + r.nextLong(-5_000, 5_000), today.minusMonths(m.toLong()).withDayOfMonth(15), c)
          Triple(c, acc, typical)
        }

    // ---------- běžné platby ----------
    repeat(120) {
      val (c, acc, typical) = known[r.nextInt(known.size)]
      cases += Case("známý odběratel, běžná částka", false, PaymentRequest(acc, amountMinor = typical + r.nextLong(-5_000, 5_000), recipientName = c, variableSymbol = "${r.nextInt(100_000)}"))
    }
    repeat(40) {
      val acc = iban(n++)
      val p = person(r)
      names[acc] = p
      // jméno v QR: stejné, bez diakritiky nebo s prohozeným pořadím
      val qr = when (r.nextInt(3)) { 0 -> p; 1 -> java.text.Normalizer.normalize(p, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), ""); else -> p.split(" ").reversed().joinToString(" ") }
      cases += Case("nový příjemce, jméno sedí", false, PaymentRequest(acc, amountMinor = r.nextLong(20_000, 500_000), recipientName = qr))
    }
    repeat(15) {
      val acc = iban(n++)
      names[acc] = "${companies[r.nextInt(companies.size)]} s.r.o."
      cases += Case("nová firma, QR bez jména", false, PaymentRequest(acc, amountMinor = r.nextLong(20_000, 500_000)))
    }
    repeat(10) {
      // Řemeslník píše do QR obchodní název, účet je vedený na jeho jméno (OSVČ) – realistický falešný poplach.
      val acc = iban(n++)
      names[acc] = person(r)
      cases += Case("OSVČ: obchodní název × jméno majitele", false, PaymentRequest(acc, amountMinor = r.nextLong(50_000, 900_000), recipientName = listOf("Instalatérství Rychlý", "Malířství Barva", "Kominictví Komín")[it % 3]))
    }
    repeat(10) {
      // Roční vyúčtování: legitimně víc než 3× obvyklá částka.
      val (c, acc, typical) = known[r.nextInt(known.size)]
      cases += Case("známý odběratel, roční doplatek", false, PaymentRequest(acc, amountMinor = typical * r.nextLong(4, 9), recipientName = c))
    }

    repeat(10) {
      // Známý odběratel píše do QR jiný (nový / zkrácený obchodní) název, než je v registru. Účtu se platí léta.
      val (_, acc, typical) = known[r.nextInt(known.size)]
      cases += Case("známý odběratel, jiný název v QR", false, PaymentRequest(acc, amountMinor = typical, recipientName = listOf("EnergoPlus", "Moje voda", "Teplo 24")[it % 3]))
    }

    // ---------- podvody ----------
    repeat(20) {
      val acc = iban(n++)
      reported += acc
      names[acc] = person(r)
      cases += Case("nahlášený účet (podvržený QR)", true, PaymentRequest(acc, amountMinor = r.nextLong(5_000, 300_000), recipientName = listOf("Parkování Praha", "Česká pošta", "Dobírka")[it % 3]))
    }
    repeat(25) {
      // Vydávání se za známou firmu: jméno firmy v QR, účet patří někomu jinému.
      val (c, _, typical) = known[r.nextInt(known.size)]
      val acc = iban(n++)
      names[acc] = person(r)
      cases += Case("falešná firma, účet v registru na jiné jméno", true, PaymentRequest(acc, amountMinor = typical * r.nextLong(1, 5), recipientName = c))
    }
    repeat(10) {
      // Totéž, ale účet v registru není (zahraniční / neznámá banka) – jméno nejde ověřit.
      val (c, _, typical) = known[r.nextInt(known.size)]
      cases += Case("falešná firma, účet mimo registr", true, PaymentRequest(iban(n++), amountMinor = typical * r.nextLong(1, 5), recipientName = c))
    }
    repeat(10) {
      // Bílý kůň: podvodník uvede v QR skutečné jméno majitele účtu, účet ještě nikdo nenahlásil.
      val acc = iban(n++)
      val p = person(r)
      names[acc] = p
      cases += Case("bílý kůň, jméno sedí", true, PaymentRequest(acc, amountMinor = r.nextLong(100_000, 2_000_000), recipientName = p))
    }
    repeat(10) {
      // Upravený QR známého odběratele: správný účet, mnohonásobná částka (např. přidaná nula).
      val (c, acc, typical) = known[r.nextInt(known.size)]
      cases += Case("známý účet, podvržená částka", true, PaymentRequest(acc, amountMinor = typical * 10, recipientName = c))
    }

    val guardian =
        Guardian(FakePaymentHistory(history), FakeReportedAccounts(reported), { today }, null, FakePayeeRegistry(names))
    val assessed = cases.map { it to guardian.assess(it.req) }
    val results = assessed.map { (c, a) -> c to a.level }
    // Známý účet s nesedícím jménem: úroveň zůstává (KNOWN…), ale Iris varuje (Phrases.isKnownNameMismatch).
    val nameWarned = assessed.filter { (_, a) -> a.nameCheck?.result == NameMatch.NO_MATCH && a.level != RiskLevel.NAME_MISMATCH && a.level != RiskLevel.REPORTED }.map { it.first }.toSet()

    fun stopped(l: RiskLevel) = l == RiskLevel.REPORTED || l == RiskLevel.NAME_MISMATCH
    fun flagged(l: RiskLevel) = l != RiskLevel.KNOWN
    fun flagged(row: Pair<Case, RiskLevel>) = flagged(row.second) || row.first in nameWarned

    val fraud = results.filter { it.first.fraud }
    val legit = results.filter { !it.first.fraud }
    val report = buildString {
      appendLine("| Typ | Počet | Zastaveno | Upozorněno (bez zastavení) | Bez varování | Nejčastější úroveň |")
      appendLine("|---|---:|---:|---:|---:|---|")
      for ((kind, rows) in results.groupBy { it.first.kind }) {
        val s = rows.count { stopped(it.second) }
        val w = rows.count { !stopped(it.second) && flagged(it) }
        val top = rows.groupingBy { it.second }.eachCount().maxBy { it.value }.key
        val label = if (rows.first().first.fraud) "🔴 $kind" else "🟢 $kind"
        appendLine("| $label | ${rows.size} | $s | $w | ${rows.size - s - w} | $top |")
      }
      appendLine()
      val fs = fraud.count { stopped(it.second) }
      val ff = fraud.count { flagged(it) }
      val ls = legit.count { stopped(it.second) }
      val lf = legit.count { flagged(it) }
      appendLine("- **Podvody zastavené:** $fs z ${fraud.size} (${pct(fs, fraud.size)})")
      appendLine("- **Podvody aspoň s varováním nebo informací:** $ff z ${fraud.size} (${pct(ff, fraud.size)})")
      appendLine("- **Falešně zastavené běžné platby:** $ls z ${legit.size} (${pct(ls, legit.size)})")
      appendLine("- **Běžné platby s varováním nebo informací:** $lf z ${legit.size} (${pct(lf, legit.size)})")
    }
    File("build/eval").mkdirs()
    File("build/eval/payments.md").writeText(report)
    println(report)

    // Pojistky: nahlášené a falešné firmy v registru se zastaví vždy, jméno nikdy neshodí platbu
    // u běžného nového příjemce se sedícím jménem.
    assertEquals(0, results.count { it.first.kind.startsWith("nahlášený") && it.second != RiskLevel.REPORTED })
    assertEquals(0, results.count { it.first.kind == "falešná firma, účet v registru na jiné jméno" && !stopped(it.second) })
    assertEquals(0, results.count { it.first.kind == "nový příjemce, jméno sedí" && stopped(it.second) })
    // Známý odběratel s jiným názvem v QR se nezastaví, jen varuje (TECH_REVIEW C6).
    assertEquals(0, results.count { it.first.kind == "známý odběratel, jiný název v QR" && stopped(it.second) })
    assertTrue(cases.size >= 250)
  }

  private fun pct(a: Int, b: Int) = if (b == 0) "–" else "%.0f %%".format(java.util.Locale.forLanguageTag("cs"), 100.0 * a / b)
}
