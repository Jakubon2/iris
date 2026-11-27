package cz.druheoci.core

/**
 * Časté otázky s kurátorovanými odpověďmi (kontrakt v2: [BankQuestion.Faq]).
 *
 * Pravidla znění: krátce, vykání bez rodu, vždy cesta ven. ŽÁDNÁ telefonní čísla, adresy ani lhůty,
 * které nejde ověřit – odkazujeme na číslo na zadní straně karty a na aplikaci banky.
 * Nikdy neříkat, že je něco „bezpečné“.
 */
object BankFaq {
  class Entry(
      val id: String,
      /** Krátký popis pro LLM router (co otázka pokrývá). */
      val about: String,
      val answer: String,
      /** Offline rozpoznání: fráze (normalizují se stejně jako text – bez diakritiky, y→i), stačí jedna. */
      phrases: List<String>,
      /** Offline rozpoznání: všechny skupiny kmenů musí sedět (každá skupina = aspoň jeden kmen). */
      stems: List<List<String>> = emptyList(),
      /** Další sady skupin kmenů (stačí, když sedí celá jedna sada) – víc způsobů, jak to říct. */
      moreStems: List<List<List<String>>> = emptyList(),
      /** Podvody: kontroluje se před ostatními pravidly („přišla mi podvodná SMS“ není příjem). */
      internal val safety: Boolean = false,
      /**
       * Fráze, které shodu podle KMENŮ ruší (audit #11/#19): „volala jsem do banky“, „chci volat“, „chtěla bych změnit PIN“
       * je uživatel sám, ne podvodník. Pevné [phrases] platí dál.
       */
      unless: List<String> = emptyList(),
  ) {
    internal val phrases: Array<String> = phrases.map(BankQuestionParser::normalize).toTypedArray()
    internal val unless: Array<String> = unless.map(BankQuestionParser::normalize).toTypedArray()
    internal val stemSets: List<List<Array<String>>> =
        (listOf(stems) + moreStems).filter { it.isNotEmpty() }
            .map { set -> set.map { g -> g.map(BankQuestionParser::normalize).toTypedArray() } }
  }

  val entries: List<Entry> =
      listOf(
          Entry(
              "lost_card",
              "ztracená nebo ukradená platební karta, jak ji zablokovat",
              "Kartu hned zablokujte v aplikaci banky, v nastavení karty. Nebo zavolejte na linku banky, " +
                  "číslo je na zadní straně karty a na webu banky.",
              listOf("ztratil jsem kart", "ztratila jsem kart", "ukradli mi kart", "zablokovat kart", "zablokuj kart",
                  "nemuzu najit kart", "ztracena karta", "ukradena karta"),
              listOf(listOf("ztrat", "ukradl", "ukradn", "zablok"), listOf("kart"))),
          Entry(
              "scam_sms",
              "jak poznat podvodnou SMS nebo e-mail s odkazem",
              "Podvodná zpráva obvykle spěchá, straší zablokováním účtu a obsahuje odkaz nebo žádá přihlášení. " +
                  "Na odkaz neklikejte. Když si nejste jistí, ukažte mi zprávu, nebo zavolejte bance sami.",
              listOf("podvodna sms", "podvodnou sms", "podvodni sms", "podvodni email", "podvodnou zpravu", "falesna sms",
                  "falesnou sms", "phishing", "fising", "je to podvod", "neni to podvod", "neni to podvod"),
              listOf(listOf("podvod", "falesn", "divn", "podivn", "podezrel"), listOf("sms", "esemes", "zprav", "email", "mail", "odkaz")),
              moreStems = listOf(
                  // „přišla mi SMS od banky“, „dostala jsem e-mail“ – není to příjem peněz (audit #12)
                  listOf(listOf("sms", "esemes", "zprav", "email", "mail", "odkaz"), listOf("prisl", "prisel", "dostal", "napsal", "psal", "pisou", "pise"))),
              safety = true),
          Entry(
              "bank_never_asks",
              "ptá se banka někdy na PIN, heslo nebo kód z SMS",
              "Banka se vás nikdy nezeptá na PIN, heslo ani na kód z SMS. Kdo to chce, je podvodník. " +
                  "Nikomu je neříkejte a zavěste.",
              listOf("chce muj pin", "chteli pin", "chtel pin", "rict pin", "kod z sms", "chteji heslo", "chtel heslo"),
              listOf(listOf("pin", "heslo", "kod"), listOf("chce", "chtel", "chtej", "ptal", "ptaj", "rict", "nadikt")),
              moreStems = listOf(
                  // „chtějí po mně číslo karty“, „ptali se na údaje z karty“
                  listOf(listOf("chce", "chtel", "chtej", "ptal", "ptaj", "rict", "nadikt", "diktov"),
                      listOf("cisl", "udaj", "cvv", "cvc"), listOf("kart"))),
              safety = true,
              // Uživatel sám („chtěla bych změnit PIN“) nebo stroj („bankomat chce PIN“) – žádný podvodník (audit #11/#19).
              unless = listOf("chtel bich", "chtela bich", "chteli bichom", "chci", "chtela jsem", "chtel jsem", "bankomat",
                  "terminal", "zmenit", "zmena", "zapomnel", "zapomnela", "nevim", "nepamatuju", "kde najdu", "jak zjistim")),
          Entry(
              "bank_call",
              "volá mi někdo, že je z banky nebo z policie",
              "Když volá někdo z banky nebo z policie a chce peníze nebo údaje, zavěste. " +
                  "Pak zavolejte bance sami, na číslo ze zadní strany karty.",
              listOf("vola mi banka", "volal mi nekdo z banki", "volali z banki", "volal z banki", "volali z polici",
                  "volal policista", "volala mi banka", "mam na telefonu banker", "mam na lince banker",
                  // audit #20: „pan z banky chce…“, „mám teď na telefonu někoho z banky“
                  "pan z banki", "pani z banki", "pan ze sporitelni", "pani ze sporitelni", "pan z polici", "pani z polici",
                  "na telefonu nekoho z", "na telefonu nekdo z", "na lince nekoho z", "na lince nekdo z"),
              listOf(listOf("volal", "vola"), listOf("banki", "banka", "polic", "sporitel", "banker")),
              moreStems = listOf(
                  // „někdo ze spořitelny chce, abych převedla peníze“
                  listOf(listOf("nekdo", "nekoho", "clovek"), listOf("banki", "sporitel", "polic"),
                      listOf("chce", "chtej", "preved", "prevest", "posl", "telefon", "linc", "vola", "rika", "pis", "psal")),
                  // „bankéř mi říká, ať převedu peníze“, „mám na telefonu bankéře“
                  listOf(listOf("banker", "policist"),
                      listOf("preved", "prevest", "prevod", "posl", "telefon", "vola", "linc", "rika", "chce", "chtej")),
                  // vzdálený přístup: „chtějí, abych si nainstaloval aplikaci“
                  listOf(listOf("nainstal", "instal", "stahl", "stahn"),
                      listOf("aplikac", "program", "anidesk", "anydesk", "teamviewer", "quicksupport"),
                      listOf("chce", "chtel", "chtej", "rika", "rekl", "radil", "nutil", "vola", "abich"))),
              safety = true,
              // Uživatel volá sám („potřebuju volat do banky“, „volala jsem do spořitelny“) – žádné „Zavěste“ (audit #11/#19).
              unless = listOf("volat", "zavolat", "volal jsem", "volala jsem", "jsem volal", "jsem volala", "sem volal",
                  "do banki", "do sporitelni", "do polici", "na banku", "na policii", "telefon do", "telefon na", "cislo do",
                  "cislo na", "nainstalovat si george", "nainstalovat george")),
          Entry(
              "family_call",
              "volá nebo píše vnuk, syn či známý, že nutně potřebuje peníze",
              "Pozor, takhle začíná častý podvod. Nic neposílejte. Zavolejte tomu člověku sami, na číslo, které znáte.",
              listOf("vnuk potrebuje penize", "vnucka potrebuje penize"),
              listOf(listOf("vnuk", "vnuck", "vnouc", "sin", "sinovec", "dcer", "neter", "pribuzn", "kamarad", "znam"),
                  listOf("penize", "pujc", "potrebuj", "posl", "korun", "tisic"),
                  listOf("vola", "volal", "pis", "psal", "napsal", "sms", "zprav", "telefon", "chce", "chtel", "potrebuj")),
              safety = true,
              unless = listOf("kolik mi", "poslal mi", "poslala mi", "prisl", "dostal")),
          Entry(
              "victim",
              "už jsem klikla na odkaz, zadala PIN nebo kartu, někdo mi vybral peníze z účtu",
              "Hned zablokujte kartu v aplikaci banky a zavolejte bance na číslo ze zadní strany karty. Čím dřív, tím líp. " +
                  "Pak to oznamte policii.",
              listOf("nekdo mi vibral", "nekdo mi ukradl penize", "nekdo mi vzal penize", "zmizeli mi penize",
                  "dala jsem nekomu", "dal jsem nekomu", "dala jsem mu cislo", "dala jsem jim cislo", "dal jsem mu cislo",
                  "dal jsem jim cislo"),
              listOf(listOf("klikl", "rozklikl", "otevrel"), listOf("odkaz", "link")),
              moreStems = listOf(
                  listOf(listOf("zadal", "vyplnil", "nadiktoval", "rekl", "prozradil", "sdelil"),
                      listOf("pin", "kart", "heslo", "udaj")),
                  listOf(listOf("zadal", "vyplnil", "nadiktoval", "rekl", "prozradil", "sdelil"), listOf("kod"),
                      listOf("odkaz", "strank", "nekomu", "telefon", "jim", "mu")),
                  listOf(listOf("nekdo"), listOf("vibral", "ukradl", "stahl", "odcerpal", "prevedl", "vzal"),
                      listOf("penize", "uct"))),
              safety = true,
              unless = listOf("penezenk", "nove kart", "novou kart", "jak zadat", "kam zadat", "mam zadat", "zadat pin", "spatne", "spatni")),
          Entry(
              "safe_account",
              "převést peníze na bezpečný nebo chráněný účet",
              "Bezpečný účet neexistuje. Kdo vás žádá, ať peníze převedete na bezpečný účet, je podvodník. " +
                  "Nic neposílejte a zavolejte bance sami.",
              listOf("bezpecni ucet", "bezpecny ucet", "bezpecnej ucet", "chraneni ucet", "chraneny ucet"),
              listOf(listOf("bezpecn", "chranen"), listOf("uct")),
              safety = true,
              unless = listOf("bezpecnost")),
          Entry(
              "sent_by_mistake",
              "poslal(a) jsem platbu omylem nebo podvodníkovi, jde vrátit",
              "Odeslanou platbu většinou sami zrušit nejde. Zavolejte hned bance, čím dřív, tím líp. " +
                  "Když šlo o podvod, oznamte to i policii.",
              listOf("poslal jsem omylem", "poslala jsem omylem", "omylem jsem poslal", "omylem jsem poslala",
                  "vratit platbu", "zrusit platbu", "stornovat platbu", "poslal jsem podvodnik", "poslala jsem podvodnik"),
              listOf(listOf("omyl", "vratit", "zrusit", "storn"), listOf("platb", "poslal", "penize"))),
          Entry(
              "what_is_iban",
              "co je IBAN nebo číslo účtu",
              "IBAN je číslo účtu v mezinárodním tvaru. U nás začíná písmeny CZ. Najdete ho v aplikaci banky u svého účtu.",
              listOf("co je iban", "co znamena iban", "jaki je muj iban", "co je cislo uctu"),
              listOf(listOf("iban"))),
          Entry(
              "variable_symbol",
              "co je variabilní symbol a proč ho zadat",
              "Variabilní symbol je číslo, podle kterého příjemce pozná, kdo a za co platí. Bývá na faktuře. " +
                  "Když ho nezadáte, platbu nemusí spárovat.",
              listOf("variabilni symbol", "co je vs", "variabilnim symbol"),
              listOf(listOf("variabil"))),
          Entry(
              "qr_payment",
              "co je QR platba a jak funguje placení přes QR kód",
              "QR platba je čtvereček na faktuře, ve kterém je číslo účtu, částka a symboly. " +
                  "Podívejte se na něj a ťukněte na brýle. Přečtu vám částku, ověřím příjemce podle vašich plateb a zeptám se, jestli zaplatit.",
              listOf("qr platb", "qr kod", "kju er", "kjuer", "jak zaplatit fakturu"),
              listOf(listOf("qr", "kjuer"))),
          Entry(
              "instant_payment",
              "kdy dorazí platba, co je okamžitá platba",
              "Okamžitá platba mezi bankami u nás dorazí obvykle do pár sekund. Běžná platba může trvat déle, " +
                  "hlavně o víkendu a ve svátek. Jestli peníze přišly, se můžete zeptat mě.",
              listOf("okamzita platba", "okamzitou platbu", "kdi dorazi platba", "kdi prijde platba", "jak dlouho trva platba"),
              listOf(listOf("okamzit"), listOf("platb"))),
          Entry(
              "pin_change",
              "jak si změnit nebo zjistit PIN karty",
              "PIN karty si změníte v aplikaci banky, v nastavení karty. Když ho zapomenete, zavolejte na číslo ze zadní strany karty. " +
                  "PIN nikomu neříkejte.",
              listOf("zmenit pin", "zmena pinu", "zapomnela jsem pin", "zapomnel jsem pin", "novi pin", "zjistit pin"),
              listOf(listOf("pin"), listOf("zmen", "zapomn", "zjist", "nevim", "nepamat"))),
          Entry(
              "call_bank",
              "jak zavolat do banky, telefonní číslo na banku",
              "Do banky zavolejte na číslo ze zadní strany karty nebo z webu banky. Číslo ze SMS nebo z e-mailu nepoužívejte.",
              listOf("volat do banki", "zavolat do banki", "telefon do banki", "cislo do banki", "cislo na banku",
                  "volat do sporitelni", "zavolat do sporitelni", "volala jsem do", "volal jsem do", "kontakt na banku"),
              listOf(listOf("volat", "zavolat", "telefon", "cislo", "kontakt", "linka", "linku"), listOf("banki", "banku", "sporitel"))),
          Entry(
              "pay_by_voice",
              "zaplať nebo pošli peníze hlasem",
              "Hlasem platby neposílám. Zaplatit umím jen z QR kódu nebo z faktury: podívejte se na ni a ťukněte na brýle.",
              // Rozpoznání v BankQuestionParser (jen rozkazovací tvary jako celé slovo – „zaplatit“ není „zaplať“).
              emptyList()),
      )

  private val byId = entries.associateBy { it.id }

  val ids: Set<String> = byId.keys

  /** id → popis pro LLM router. */
  val descriptions: Map<String, String> = entries.associate { it.id to it.about }

  fun answer(id: String): String? = byId[id]?.answer

  /** Podvodný hovor („volá mi banka“, PIN, bezpečný účet): Iris místo odpovědi varuje a nabídne zavolat blízké osobě. */
  val scamCallIds: Set<String> = setOf("bank_call", "bank_never_asks", "safe_account")

  /** Offline rozpoznání časté otázky z textu; null = není FAQ. [safetyOnly] = jen podvody (kontrola předem). */
  internal fun match(w: BankQuestionParser.Words, safetyOnly: Boolean = false): Entry? =
      entries.firstOrNull { e ->
        (!safetyOnly || e.safety) &&
            (w.phrase(*e.phrases) ||
                (!w.phrase(*e.unless) && e.stemSets.any { set -> set.all { group -> w.stem(*group) } }))
      }
}
