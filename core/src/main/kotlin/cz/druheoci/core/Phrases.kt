package cz.druheoci.core

import java.time.LocalDate

/**
 * Všechny věty, které aplikace říká. Krátké, částky slovy.
 * Pravidlo: Strážce nikdy netvrdí, komu účet patří. Jen fakta z historie a ze seznamu nahlášených.
 */
class Phrases(private val user: UserProfile, private val today: () -> LocalDate = { LocalDate.now() }) {
  private val platila get() = if (user.feminine) "platila" else "platil"

  val listening = "Poslouchám."
  val biometric = "Přiložte prst k telefonu. Uvidíte tam stejnou částku."
  val paid = "Zaplaceno. Najdete to v Georgi."
  val cancelled = "Platba zrušena."
  val notConfirmed = "Platba nebyla potvrzena. Nic se nezaplatilo."
  val onlyYesNo = "Řekněte prosím jen ano, nebo ne."
  val useButtons = "Nerozuměla jsem. Odpovězte prosím tlačítkem v telefonu."
  val noQr = "QR kód nevidím. Podržte papír blíž, asi na délku dlaně."
  val notPayment = "Tohle není platební QR kód."
  val invalid = "Tento QR kód je poškozený. Zaplaťte prosím v Georgi."
  val noAmount = "QR kód neobsahuje částku. Zaplaťte prosím v Georgi."
  val noPhoto = "Brýle nepořídily fotku. Ťukněte a zkuste to znovu."
  val disconnected = "Brýle se odpojily, pokračuji v telefonu."
  val working = "Moment, dívám se."

  fun rejected(reason: String) = "Banka platbu odmítla. $reason."

  private fun amount(req: PaymentRequest) = Czech.amount(req.amountMinor ?: 0, req.currency)

  private fun ending(req: PaymentRequest) = "končí ${Czech.digits(Iban.last4(req.iban))}"

  /** Hlavní otázka podle výsledku Strážce. Pro REPORTED vrací varování (platba se nenabízí). */
  fun question(req: PaymentRequest, risk: RiskAssessment): String =
      when (risk.level) {
        RiskLevel.KNOWN -> {
          val who = req.recipientName?.let { "pro $it" } ?: "na účet, který ${ending(req)}"
          val history =
              when {
                risk.paidMonthly -> "Tomuto účtu platíte každý měsíc."
                risk.lastPaid != null -> "Tomuto účtu jste naposledy $platila ${Czech.inMonth(risk.lastPaid.date, today())}."
                else -> ""
              }
          "Platba ${amount(req)} $who. $history Zaplatit?".replace("  ", " ")
        }
        RiskLevel.NEW_RECIPIENT ->
            "Platba ${amount(req)} na účet, kterému jste ještě ne$platila. Účet ${ending(req)}. Zaplatit?"
        RiskLevel.UNUSUAL_AMOUNT -> {
          val typical = Czech.amount(risk.typicalAmountMinor ?: 0, req.currency)
          "Pozor. Tomuto účtu obvykle platíte kolem $typical. Tohle je ${amount(req)}. Opravdu zaplatit?"
        }
        RiskLevel.DUPLICATE -> "Pozor. Tuto platbu jste už zaplatila. Opravdu zaplatit znovu?" // TODO core agent
        RiskLevel.REPORTED -> warning()
      }

  fun warning(): String {
    val call = user.trustedContactDative?.let { " Chcete zavolat $it?" } ?: ""
    return "Pozor. Tomuto účtu jste nikdy ne$platila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit.$call"
  }

  fun details(req: PaymentRequest): String = buildString {
    append("Účet ${ending(req)}.")
    req.recipientName?.let { append(" Na QR kódu je uvedeno jméno $it, banka ho ale neověřuje.") }
    req.variableSymbol?.let { append(" Variabilní symbol ${Czech.digits(it)}.") }
    req.message?.let { append(" Zpráva: $it.") }
    req.dueDate?.let { append(" Splatnost ${it.dayOfMonth}. ${it.monthValue}.") }
  }

  fun beforeBiometric(req: PaymentRequest) = "Platba ${amount(req)}. $biometric"
}
