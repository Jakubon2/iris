package cz.druheoci.core.fake

import cz.druheoci.core.Iban
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PayeeRegistry
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.SpaydParser
import java.time.LocalDate

/**
 * Jediný zdroj demo dat. Všichni testují tytéž scénáře.
 * Čísla účtů jsou smyšlená (validní kontrolní součet IBAN), nepatří žádné skutečné firmě.
 */
object DemoData {
  val O2_IBAN = Iban.czech("0800", "", "1234567890")
  val PARKING_SCAM_IBAN = Iban.czech("2010", "", "2900112233")
  val HANDYMAN_IBAN = Iban.czech("0100", "19", "4455667788")
  val ENERGY_IBAN = Iban.czech("0300", "", "7788990011")
  /**
   * FAKE_ENERGY: QR se tváří jako dodavatel energie „Energie Plus“, účet patří někomu jinému. Není nahlášený.
   * Účet 2400184821/2010 (… 4821) = rekvizita docs/design/iris/tiskoviny/faktura-energie-plus.html.
   */
  val FAKE_ENERGY_IBAN = Iban.czech("2010", "", "2400184821")
  /** Splatnost z vytištěné faktury Energie Plus (pevná, aby tištěný QR odpovídal DemoData). */
  val FAKE_ENERGY_DUE: LocalDate = LocalDate.of(2026, 12, 10)

  /**
   * Skutečný transparentní účet z registru ČS (veřejná data, sandbox Transparent accounts API v3):
   * „Nadační fond Evy Matějkové“, CZ80 0800 0000 0000 0618 9422. Jediný demo účet, u kterého banka
   * smí říct, komu patří – je ve veřejném registru.
   */
  val CHARITY_IBAN = "CZ8008000000000006189422"
  const val CHARITY_NAME = "Nadační fond Evy Matějkové"

  enum class Scenario(val title: String, val expected: RiskLevel) {
    O2("Složenka O2 (známý příjemce)", RiskLevel.KNOWN),
    PARKING_SCAM("Parkovací automat s podvrženým QR", RiskLevel.REPORTED),
    HANDYMAN("Faktura řemeslníka (nový příjemce)", RiskLevel.NEW_RECIPIENT),
    ENERGY_UNUSUAL("Elektřina s neobvyklou částkou", RiskLevel.UNUSUAL_AMOUNT),
    /** Nový příjemce, ale ověřený v registru transparentních účtů (RiskAssessment.verified). */
    CHARITY("Sbírka – ověřený transparentní účet", RiskLevel.NEW_RECIPIENT),
    /** Kontrakt v2: QR tvrdí „Energie Plus“, v registru je u účtu jiné jméno. Nenahlášený účet. */
    FAKE_ENERGY("Falešný dodavatel energie (jméno nesedí)", RiskLevel.NAME_MISMATCH),
  }

  fun request(s: Scenario, today: LocalDate = LocalDate.now()): PaymentRequest {
    val req =
        when (s) {
          Scenario.O2 ->
              PaymentRequest(
                  iban = O2_IBAN, amountMinor = 124_900, recipientName = "O2", variableSymbol = "2611",
                  message = "Vyúčtování listopad", dueDate = today.plusDays(5))
          Scenario.PARKING_SCAM ->
              PaymentRequest(
                  iban = PARKING_SCAM_IBAN, amountMinor = 8_000, recipientName = "Parkování Praha",
                  message = "Parkovné")
          Scenario.HANDYMAN ->
              PaymentRequest(
                  iban = HANDYMAN_IBAN, amountMinor = 350_000, recipientName = "Instalatér Novák",
                  variableSymbol = "20261125", message = "Oprava kohoutku")
          Scenario.CHARITY ->
              PaymentRequest(
                  iban = CHARITY_IBAN, amountMinor = 50_000, recipientName = CHARITY_NAME,
                  message = "Dar")
          Scenario.FAKE_ENERGY ->
              PaymentRequest(
                  iban = FAKE_ENERGY_IBAN, amountMinor = 320_000, recipientName = "Energie Plus",
                  variableSymbol = "2611202601", message = "Vyúčtování elektřiny 2026",
                  dueDate = FAKE_ENERGY_DUE)
          Scenario.ENERGY_UNUSUAL ->
              PaymentRequest(
                  iban = ENERGY_IBAN, amountMinor = 1_200_000, recipientName = "Energie Praha",
                  variableSymbol = "880011")
        }
    return req.copy(rawPayload = SpaydParser.build(req))
  }

  /** SPAYD řetězec scénáře – z něj se generují QR kódy k tisku. */
  fun payload(s: Scenario, today: LocalDate = LocalDate.now()): String = request(s, today).rawPayload

  /** Historie plateb: O2 a elektřina 12 měsíců zpětně, k ostatním nic. */
  fun history(today: LocalDate = LocalDate.now()): List<PastPayment> {
    val o2 = (1..12).map { m -> PastPayment(O2_IBAN, 124_900, today.minusMonths(m.toLong()).withDayOfMonth(15), "O2") }
    val energyAmounts = listOf(118_000L, 121_000L, 119_500L, 123_000L, 120_000L, 122_500L)
    val energy =
        (1..12).map { m ->
          PastPayment(ENERGY_IBAN, energyAmounts[m % energyAmounts.size], today.minusMonths(m.toLong()).withDayOfMonth(20), "Energie Praha")
        }
    return o2 + energy
  }

  val reported: Set<String> = setOf(PARKING_SCAM_IBAN)

  /**
   * Registr jmen majitelů účtů pro demo (kontrakt v2). Všechna jména jsou smyšlená.
   * U FAKE_ENERGY je úmyslně jiné jméno, než tvrdí QR.
   */
  val payeeNames: Map<String, String> =
      mapOf(
          O2_IBAN to "O2",
          PARKING_SCAM_IBAN to "Martin Beneš",
          HANDYMAN_IBAN to "Instalatér Novák s.r.o.",
          ENERGY_IBAN to "Energie Praha a.s.",
          CHARITY_IBAN to CHARITY_NAME,
          FAKE_ENERGY_IBAN to "Petr Kolář",
      )
}

/** Registr jmen pro vývoj a demo (kontrakt v2). null = účet v registru není. */
class FakePayeeRegistry(private val names: Map<String, String> = DemoData.payeeNames) : PayeeRegistry {
  override suspend fun holderName(iban: String): String? {
    val n = Iban.normalize(iban)
    return names.entries.firstOrNull { Iban.normalize(it.key) == n }?.value
  }
}

/** Ptá se registrů postupně, první nalezené jméno vyhrává (např. transparentní účty ČS, pak demo). */
class CompositePayeeRegistry(private val sources: List<PayeeRegistry>) : PayeeRegistry {
  override suspend fun holderName(iban: String): String? {
    for (s in sources) {
      val name =
          try {
            s.holderName(iban)
          } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
          } catch (e: Exception) {
            null
          }
      if (!name.isNullOrBlank()) return name
    }
    return null
  }
}
