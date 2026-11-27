package cz.druheoci.core

import java.time.LocalDate

/**
 * Všechny věty, které aplikace říká. Krátké, částky slovy.
 * Pravidlo: Strážce nikdy netvrdí, komu účet patří. Jen fakta z historie a ze seznamu nahlášených.
 */
class Phrases(private val user: UserProfile, private val today: () -> LocalDate = { LocalDate.now() }) {
  /** Komu nabídnout zavolat po varování (3. pád), null = nenabízet. */
  val trustedContactDative: String? get() = user.trustedContactDative

  /** Profil uživatele (rod pro „platila/platil“) – pro odpovědi banky. */
  val profile: UserProfile get() = user

  private val platila get() = if (user.feminine) "platila" else "platil"

  val listening = "Poslouchám."
  /** Prázdné = po ťuknutí jen tón (slovo „Moment“ působilo rušivě). */
  val moment = ""
  val nothingFound = "Nic jsem nenašla. Podívejte se na QR kód, nebo se zeptejte."
  val voiceConfirmed = "Malá platba známému příjemci, potvrzeno hlasem."
  val biometric = "Přiložte prst k telefonu."
  // Banka říká „odesláno“, ne „zaplaceno“ (připsání u příjemce nezaručujeme).
  // V demu platí FakeBank – v Georgi nic není, tak o Georgi mluví jen platba, kterou poslala Spořitelna (ID „ČS-…“).
  val paid = "Platba odeslána."
  val paidInGeorge = "Platba odeslána. Najdete ji v Georgi."

  fun paid(transactionId: String) = if (transactionId.startsWith("ČS-")) paidInGeorge else paid
  val cancelled = "Platba zrušena."
  val notConfirmed = "Platba nebyla potvrzena. Nic se nezaplatilo."
  val onlyYesNo = "Řekněte prosím jen ano, nebo ne."
  val useButtons = "Nerozuměla jsem. Odpovězte prosím tlačítkem v telefonu."
  /** Otázka „Zaplatit?“ bez odpovědi (ticho, nejasné odpovědi): Iris to vzdá a řekne, že se nic nestalo. */
  val noAnswerCancelled = "Neslyšela jsem odpověď. Platbu jsem zrušila, nic se nezaplatilo."
  val notUnderstoodCancelled = "Nerozuměla jsem. Platbu jsem zrušila, nic se nezaplatilo."
  /** „Počkej“ během „Zaplatit?“: Iris počká a zeptá se znovu. */
  val consentWait: String
    get() = "Dobře, počkám. Až budete ${if (user.feminine) "připravená" else "připravený"}, řekněte ano, nebo ne."

  /** „Kolik to je?“ / „Komu?“ během „Zaplatit?“: částka a konec účtu, nikdy komu účet patří. */
  fun consentInfo(req: PaymentRequest) = "Je to ${amount(req)}, účet ${ending(req)}. Zaplatit?"
  val noQr = "QR kód nevidím. Podržte papír blíž, asi na délku dlaně."
  val notPayment = "Tohle není platební QR kód."
  val invalid = "Tento QR kód je poškozený. Zaplaťte prosím v Georgi."
  val noAmount = "QR kód neobsahuje částku. Zaplaťte prosím v Georgi."
  val noPhoto = "Brýle nepořídily fotku. Ťukněte a zkuste to znovu."
  val disconnected = "Brýle nejsou připojené, fotím telefonem."
  val glassesNotConnected = "Brýle nejsou připojené. Připojte je v aplikaci, nebo použijte kameru telefonu."
  val insufficientFunds = "Na účtu nemáte na tuto platbu dost peněz. Nic jsem nezaplatila."
  val confirmInGeorge = "Potvrďte prosím platbu v Georgi."
  val working = "Dívám se."
  val noPaymentMade = "Dobře. Nic jsem nezaplatila."
  val fraudReported = "Děkuji, účet jsem nahlásila bance."
  val invoiceFromText = "Faktura nemá QR kód, údaje jsem přečetla z textu."
  /** Krátká výzva po dvojitém ťuknutí; příklady zazní jen na „Co umíš?“ nebo když Iris nerozumí. */
  val askBankPrompt = "Ptejte se."
  val bankUnavailable = "Přehled účtu teď není k dispozici."
  val askBankRetry: String
    get() {
      val utratila = if (user.feminine) "utratila" else "utratil"
      return "Nerozuměla jsem. Můžete se zeptat třeba: kolik mám na účtu, kolik jsem minulý měsíc $utratila za jídlo, " +
          "nebo co jsem naposledy ${if (user.feminine) "platila" else "platil"}."
    }
  val bankNotUnderstood: String
    get() = "Tomu nerozumím. Zeptejte se, kolik máte na účtu, kolik jste tento měsíc ${if (user.feminine) "utratila" else "utratil"}, nebo kde je bankomat."

  /** „Kolik ukazuje terminál?“ – částka slovy; za ní krátká rada, co dál. */
  fun terminalAmount(amountMinor: Long) = "Terminál ukazuje ${Czech.amount(amountMinor)}."
  val terminalTapCard = "Když částka souhlasí, přiložte kartu."
  val terminalEnterPin = "Když částka souhlasí, zadejte PIN."
  /** Terminál už ukazuje výsledek – žádná rada „přiložte kartu“. */
  val terminalApproved = "Platba je schválená."
  val terminalDeclined = "Platba byla zamítnuta."

  fun calling(contactDative: String) = "Volám $contactDative."

  fun callRetry(contactDative: String) = "Mám zavolat $contactDative? Řekněte ano, nebo ne."

  /** „Zavolej bance“ po varování: Iris bance nevolá (číslo z hovoru nebo zprávy může být podvodné). */
  val callBankYourself = "Zavolejte bance sami, na číslo ze zadní strany karty."

  val noLocation = "Nevím, kde jste. Zapněte prosím v telefonu polohu a povolte ji pro Iris."
  val noAtm = "V okolí jsem žádný bankomat nenašla."

  /** „Nejbližší bankomat pro nevidomé je asi dvě stě metrů, Brandejsovo náměstí 496/8, Praha 6. Otevřeno nonstop.“ */
  fun atm(a: Atm): String {
    val kind = if (a.forBlind) "Nejbližší bankomat pro nevidomé" else "Nejbližší bankomat"
    val hours =
        when {
          a.hoursText == null -> ""
          a.hoursText == "nonstop" -> " Otevřeno nonstop."
          else -> " Otevřeno ${a.hoursText}."
        }
    val closed = if (a.openNow == false) " Teď je zavřeno." else ""
    return "$kind je ${Czech.distance(a.distanceM)}, ${a.address}, ${a.city}.$hours$closed"
  }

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
    val q = withKnownNameMismatch(withNameCheck(baseQuestion(req, risk), risk), risk)
    // Údaje z OCR faktury: vždy přečíst konec účtu, ať ho uživatel může porovnat s papírem.
    if (req.source == PaymentSource.INVOICE_TEXT && risk.level != RiskLevel.REPORTED && "končí" !in q) {
      val i = q.lastIndexOf(". ")
      if (i >= 0) return q.substring(0, i + 2) + "Účet ${ending(req)}. " + q.substring(i + 2)
    }
    return q
  }

  private fun baseQuestion(req: PaymentRequest, risk: RiskAssessment): String {
    // Transparentní účet z veřejného registru: tady banka smí říct, komu účet patří.
    val v = risk.verified
    if (v != null && (risk.level == RiskLevel.NEW_RECIPIENT || risk.level == RiskLevel.KNOWN)) {
      return "Platba ${amount(req)} na transparentní účet ${v.name}. Majitele účtu ověřila banka. Zaplatit?"
    }
    return when (risk.level) {
        RiskLevel.KNOWN -> {
          // Jméno z QR, které nesedí s majitelem účtu, se nikdy neřekne jako příjemce (audit #7).
          val who =
              req.recipientName?.takeIf { risk.nameCheck?.result != NameMatch.NO_MATCH }?.let { "pro $it" }
                  ?: "na účet, který ${ending(req)}"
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
        RiskLevel.NAME_MISMATCH -> nameMismatchWarning(req)
        RiskLevel.REPORTED -> warning()
      }
  }

  fun warning(): String {
    val call = user.trustedContactDative?.let { " Chcete zavolat $it?" } ?: ""
    return "Pozor. Tomuto účtu jste nikdy ne$platila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit.$call"
  }

  /**
   * Podvodný hovor („Volá mi banka, je to pravda?“): varování a cesta ven. Nikdy neříká, že hovor je nebo není
   * od banky – jen co banka nikdy nechce. S blízkou osobou nabídne zavolat, bez ní končí radou zavolat bance.
   */
  fun scamCall(): String {
    val end = user.trustedContactDative?.let { " Chcete zavolat $it?" } ?: ""
    return "Pozor. Banka ani policie po vás nikdy nechce převést peníze, říct PIN ani kód z SMS. Zavěste. " +
        "Pak zavolejte bance sami, na číslo ze zadní strany karty.$end"
  }

  /** Po varování před podvodným hovorem uživatel nechce volat blízké osobě. */
  val scamCallDeclined = "Dobře. Hlavně nikomu nic neposílejte a nic neříkejte."

  // --- JayJay ---
  /**
   * Jméno z QR nesedí s majitelem účtu (NAME_MISMATCH). Nikdy neříká, komu účet skutečně patří.
   * Znění schvaluje Poppy.
   */
  fun nameMismatchWarning(req: PaymentRequest): String {
    // Poppy: „patří někomu jinému“ → „jméno nesedí“ (registr se může mýlit, netvrdit víc, než víme).
    val who = req.recipientName?.let { "Na QR kódu je uvedeno $it, ale jméno majitele účtu nesedí." }
        ?: "Jméno majitele účtu nesedí."
    val call = user.trustedContactDative?.let { " Chcete zavolat $it?" } ?: ""
    return "Pozor. $who Doporučuji neplatit.$call"
  }

  /** Jméno nesedí, ale účtu už klient platil (platba se nabídne, jen s varováním). */
  val knownNameMismatch = "Pozor. Jméno na QR kódu nesedí s majitelem účtu, kterému jste už $platila."

  /** True = jméno nesedí u účtu s historií – varování místo zastavení. */
  fun isKnownNameMismatch(risk: RiskAssessment) =
      risk.nameCheck?.result == NameMatch.NO_MATCH && risk.level != RiskLevel.NAME_MISMATCH && risk.level != RiskLevel.REPORTED

  private fun withKnownNameMismatch(q: String, risk: RiskAssessment): String {
    if (!isKnownNameMismatch(risk)) return q
    val body = q.removePrefix("Pozor. ")
    val i = body.lastIndexOf("Zaplatit?")
    val asked = if (i < 0) body else body.substring(0, i) + "Opravdu zaplatit?"
    return "$knownNameMismatch $asked"
  }

  /** Nový příjemce, jehož jméno sedí s registrem: doplněk k otázce. */
  val nameMatches = "Jméno odpovídá účtu."

  /** Doplní větu o jménu u nového příjemce (MATCH / CLOSE_MATCH). Jinde otázku nemění. */
  private fun withNameCheck(q: String, risk: RiskAssessment): String {
    if (risk.level != RiskLevel.NEW_RECIPIENT || risk.verified != null) return q
    val nc = risk.nameCheck ?: return q
    val extra =
        when (nc.result) {
          NameMatch.MATCH -> nameMatches
          NameMatch.CLOSE_MATCH -> nc.registeredName?.let { "Účet je vedený na jméno ${it.trimEnd('.', ' ')}." } ?: return q
          else -> return q
        }
    val i = q.lastIndexOf("Zaplatit?")
    return if (i < 0) q else q.substring(0, i) + extra + " " + q.substring(i)
  }
  // --- konec JayJay ---

  // --- Poppy ---
  /** Otázka mimo peníze (AI asistent, BankQuestion.OffTopic): zdvořile odmítnout a nabídnout, s čím pomůže. */
  val offTopic = "S tím vám neporadím, jsem tu na peníze a platby. Zeptejte se třeba, kolik máte na účtu."

  /**
   * Podezřelá zpráva (LinkGuard): co je špatně jednou větou, co dělat, cesta ven. Nikdy nečte adresu
   * (TTS ji zkomolí) a nikdy neříká, kdo zprávu poslal.
   */
  fun scamText(v: TextVerdict): String {
    // Důvod i rada podle toho, jestli zpráva vůbec má odkaz (audit #22): bez odkazu nemluvit o odkazu.
    val link = v.domain != null
    val why =
        when {
          ScamReason.SAFE_ACCOUNT in v.reasons -> "Banka po vás nikdy nechce převádět peníze na bezpečný účet."
          ScamReason.LOOKALIKE_DOMAIN in v.reasons -> "Odkaz se tváří jako banka nebo úřad, ale vede na cizí stránku."
          ScamReason.ASKS_LOGIN in v.reasons && link -> "Nikdo by po vás neměl chtít heslo, PIN ani údaje z karty přes odkaz ve zprávě."
          ScamReason.ASKS_LOGIN in v.reasons -> "Nikdo by po vás neměl chtít heslo, PIN ani údaje z karty přes zprávu."
          ScamReason.SHORT_LINK in v.reasons -> "Odkaz je zkrácený, nejde poznat, kam vede."
          ScamReason.URGENCY in v.reasons && link -> "Tlačí na vás spěchem a posílá odkaz na neznámou stránku."
          ScamReason.URGENCY in v.reasons -> "Tlačí na vás spěchem."
          else -> "Je napsaná stejně jako podvodné zprávy."
        }
    val advice = if (link) "Na odkaz neklikejte a nic nevyplňujte." else "Nikomu nic neposílejte a na číslo ze zprávy nevolejte. Ověřte si to sami."
    val sure = if (user.feminine) "jistá" else "jistý"
    val way =
        user.trustedContactDative?.let { " Chcete zavolat $it?" }
            ?: " Když si nejste $sure, zavolejte do banky na číslo z karty."
    return "Pozor, tahle zpráva vypadá jako podvod. $why $advice$way"
  }

  /** Úvod k varování u příchozí SMS (bez ťuknutí – uživatel neví, o čem je řeč). */
  val incomingSms = "Právě vám přišla zpráva."
  /** Po varování před SMS a odpovědi „ne“ (při tichu bez „Dobře.“). */
  val scamTextDeclined = "Dobře. Na zprávu neodpovídejte, nic v ní neotvírejte a smažte ji."

  /** Text s odkazem, na kterém LinkGuard nic nenašel. Nikdy „je to bezpečné“. */
  val textNothingSuspicious = "Nenašla jsem v tom nic podezřelého. Přesto na odkazy ve zprávách raději neklikejte."
  // --- konec Poppy ---

  /** „Přečti mi to“ (ReadAloud): úvod před přečteným textem a konec, když je textu víc. */
  val readAloudIntro = "Je tam napsáno:"
  val readAloudMore = "Dál je toho víc, ukažte mi to blíž."

  fun readAloud(text: String, truncated: Boolean): String =
      "$readAloudIntro $text" + if (truncated) " $readAloudMore" else ""

  /**
   * „Podrobnosti“: věta o jménu podle ověření (audit #8) – nesmí odporovat „Jméno odpovídá účtu“ z otázky.
   * risk = null → jméno neověřené (dřívější věta).
   */
  fun details(req: PaymentRequest, risk: RiskAssessment? = null): String = buildString {
    append("Účet ${ending(req)}.")
    val v = risk?.verified
    val nc = risk?.nameCheck
    when {
      v != null -> append(" Účet je vedený na jméno ${v.name.trimEnd('.', ' ')}, ověřila to banka.")
      req.recipientName == null -> {}
      nc?.result == NameMatch.MATCH -> append(" Na QR kódu je uvedeno jméno ${req.recipientName}. Jméno odpovídá majiteli účtu.")
      nc?.result == NameMatch.CLOSE_MATCH && nc.registeredName != null ->
          append(" Účet je vedený na jméno ${nc.registeredName.trimEnd('.', ' ')}.")
      nc?.result == NameMatch.NO_MATCH -> append(" Jméno na QR kódu nesedí s majitelem účtu.")
      else -> append(" Na QR kódu je uvedeno jméno ${req.recipientName}, banka ho ale neověřuje.")
    }
    req.variableSymbol?.let { append(" Variabilní symbol ${Czech.digits(it)}.") }
    req.message?.let { append(" Zpráva: $it.") }
    req.dueDate?.let { append(" Splatnost ${CzechDates.spoken(it, today())}.") }
  }

  /** Těsně před otiskem znovu nahlas komu a kolik (Marie displej nepřečte; podpis = to, co slyšela). */
  fun beforeBiometric(req: PaymentRequest, risk: RiskAssessment? = null) = "${signing(req, risk)} $biometric"

  fun pullOutPhone(req: PaymentRequest, risk: RiskAssessment? = null) = "${signing(req, risk)} Vytáhněte telefon a přiložte prst."

  /**
   * Jméno, které smí zaznít jako příjemce (audit #7): ověřený transparentní účet, nebo jméno z QR, které
   * registr potvrdil (MATCH / CLOSE_MATCH). Jinak null – neověřené jméno z QR se jako fakt neříká.
   */
  fun confirmedName(req: PaymentRequest, risk: RiskAssessment?): String? =
      risk?.verified?.name
          ?: req.recipientName?.takeIf {
            risk?.nameCheck?.result == NameMatch.MATCH || risk?.nameCheck?.result == NameMatch.CLOSE_MATCH
          }

  private fun signing(req: PaymentRequest, risk: RiskAssessment?) =
      "Podepisujete ${amount(req)}" +
          (confirmedName(req, risk)?.let { " pro ${it.trimEnd('.', ' ')}." } ?: " na účet, který ${ending(req)}.")

  // --- skupina 4 (audit: špatně pochopené otázky) ---
  /** „Za vodu“ – druh, který neumím (audit #16). */
  val knownKinds = "Rozliším jídlo, dopravu, energie, telefon, zdraví, bydlení a zábavu."

  /** Bankomat (audit #27): poplatek, nabídka částek, obrazovka s nabídkou. */
  fun atmFee(amountMinor: Long, asksContinue: Boolean) =
      "Bankomat chce poplatek ${Czech.amount(amountMinor)}." + if (asksContinue) " Ptá se, jestli pokračovat." else ""

  fun atmAmounts(amountsMinor: List<Long>, other: Boolean) =
      "Bankomat nabízí: ${amountsMinor.joinToString(", ") { Czech.amount(it) }}" + (if (other) ", nebo jinou částku." else ".")

  fun atmMenu(items: List<String>) = "Na bankomatu je: ${items.joinToString(", ") { it.trimEnd('.', ':') }}."
  // --- konec skupiny 4 ---
}
