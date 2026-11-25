package cz.druheoci.core

import java.time.LocalDate

/**
 * Všechny věty, které aplikace říká. Krátké, částky slovy.
 * Pravidlo: Strážce nikdy netvrdí, komu účet patří. Jen fakta z historie a ze seznamu nahlášených.
 */
class Phrases(private val user: UserProfile, private val today: () -> LocalDate = { LocalDate.now() }) {
  /** Komu nabídnout zavolat po varování (3. pád), null = nenabízet. */
  val trustedContactDative: String? get() = user.trustedContactDative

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
  val disconnected = "Brýle nejsou připojené, fotím telefonem."
  val glassesNotConnected = "Brýle nejsou připojené. Připojte je v aplikaci, nebo použijte kameru telefonu."
  val working = "Moment, dívám se."
  val noPaymentMade = "Dobře. Nic jsem nezaplatila."
  val fraudReported = "Děkuji, účet jsem nahlásila bance."
  val invoiceFromText = "Faktura nemá QR kód, údaje jsem přečetla z textu."
  val askBankPrompt = "Na co se chcete zeptat? Například kolik mám na účtu."
  val bankUnavailable = "Přehled účtu teď není k dispozici."
  val bankNotUnderstood: String
    get() = "Tomu nerozumím. Zeptejte se, kolik máte na účtu, nebo kolik jste tento měsíc ${if (user.feminine) "utratila" else "utratil"}."

  fun calling(contactDative: String) = "Volám $contactDative."

  fun balance(b: Balance) = "Na účtu máte ${Czech.amount(b.availableMinor, b.currency)}."

  /** totalMinor a biggest jsou kladné částky odchozích plateb. */
  fun spending(totalMinor: Long, biggest: AccountTransaction?): String {
    val zaplatila = if (user.feminine) "zaplatila" else "zaplatil"
    if (totalMinor == 0L) return "Tento měsíc jste zatím nic ne$zaplatila."
    val top =
        biggest?.let {
          val who = it.counterparty?.let { c -> " – $c" } ?: ""
          " Nejvíc ${Czech.amount(-it.amountMinor)}$who."
        } ?: ""
    return "Tento měsíc jste $zaplatila ${Czech.amount(totalMinor)}.$top"
  }

  fun rejected(reason: String) = "Banka platbu odmítla. $reason."

  private fun amount(req: PaymentRequest) = Czech.amount(req.amountMinor ?: 0, req.currency)

  private fun ending(req: PaymentRequest) = "končí ${Czech.digits(Iban.last4(req.iban))}"

  /** Hlavní otázka podle výsledku Strážce. Pro REPORTED vrací varování (platba se nenabízí). */
  fun question(req: PaymentRequest, risk: RiskAssessment): String {
    val q = baseQuestion(req, risk)
    // Údaje z OCR faktury: vždy přečíst konec účtu, ať ho uživatel může porovnat s papírem.
    if (req.source == PaymentSource.INVOICE_TEXT && risk.level != RiskLevel.REPORTED && "končí" !in q) {
      val i = q.lastIndexOf(". ")
      if (i >= 0) return q.substring(0, i + 2) + "Účet ${ending(req)}. " + q.substring(i + 2)
    }
    return q
  }

  private fun baseQuestion(req: PaymentRequest, risk: RiskAssessment): String =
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
        RiskLevel.DUPLICATE -> {
          val zaplatila = if (user.feminine) "zaplatila" else "zaplatil"
          val whenPaid = risk.duplicateOf?.let { " " + Czech.whenPaid(it.date, it.time, today()) } ?: ""
          "Pozor. Tuto platbu ${amount(req)} jste už $zaplatila$whenPaid. Opravdu zaplatit znovu?"
        }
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
