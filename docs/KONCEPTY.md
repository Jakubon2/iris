# Iris – pět směrů za hranice

**Název: Podání ruky – Iris ověří člověka, ne jen účet**
Prodávající ukáže na telefonu živý kód Iris. Kupující se na něj podívá přes brýle a banka nahlas potvrdí: „Tohle je Petr Novák a účet je jeho.“ Ověření je oboustranné a se souhlasem obou.

**Proč je to za hranicí dnešního bankovnictví**
- BankID dnes funguje jen online, na e-shopu nebo úřadu. Tady ověří identitu na ulici, na bazaru nebo v kuchyni s řemeslníkem.
- Dnešní kontrola příjemce kontroluje jen to, co napíšete. Tady se banka zaručí za konkrétního člověka, který před vámi stojí.
- Nevyplňuje se žádný formulář. Stačí se podívat, ťuknout a říct „ano“.

**UI na jednotlivých zařízeních**
1. **Telefon řemeslníka** (režim „Ukázat kdo jsem“): na grafitové ploše je QR kód obklopený limetkovými kroužky Iris. Kroužky se plní jako ručička hodin a za 30 s se kód vymění. Pod kódem je jediná věta: „Sdílím jméno a účet. Nic dalšího.“ Souhlas dá otiskem prstu.
2. **Brýle kupujícího:** ťuknutí, tón a „Moment.“ Pak druhý, vyšší tón a slova: „Banka potvrzuje: Petr Novák, ověřený přes BankID, účet je jeho. Platil jste mu poprvé. 1 800 korun. Zaplatit?“ Kupující řekne „Ano.“ a následuje otisk prstu.
3. **Telefon kupujícího:** karta „Ověřeno bankou“ s fajfkou, jménem a posledními čtyřmi číslicemi účtu. Pod ní je štítek *simulace banky*.
4. **Zpátky u řemeslníka:** krátké zavibrování a kroužky se spojí do dvou propletených kruhů. Text: „Přišlo 1 800 Kč od ověřeného plátce.“ Jméno plátce uvidí, jen pokud ho plátce sám sdílí.
5. **Projektor:** obrazovka je rozdělená na dvě poloviny, nalevo „Kupující slyší“ a napravo „Prodávající vidí“. Uprostřed se oba kroužky spojí.

**Moment na pódiu (30 s)**
Krab v montérkách ukáže porotě telefon: „Řemeslník, chci zaplaceno.“ JayJay v brýlích se podívá na displej a ťukne. Porota z reproduktoru slyší „Banka potvrzuje: Petr Novák…“, JayJay řekne „Ano“ a přiloží prst. Krabovi zavibruje telefon a na projektoru se spojí kroužky.
Pointa: Krab pak ukáže snímek obrazovky stejného kódu. Iris řekne: „Tenhle kód už neplatí. Banka ho nepotvrdila. Neplaťte.“ Na projektoru se objeví červený pruh. Celé to jde bez internetu, takže je to živě proveditelné.

**Co už máme v repu**
- `core/.../PayeeNameMatcher.kt` (shoda jména) a `Contracts.kt`: `PayeeRegistry`, `VerifiedAccounts` a `VerifiedAccount(iban, name, source)`. Ověřený příjemce je jediná dnešní výjimka z pravidla „nikdy neřekni, komu účet patří“, takže ověření přes BankID je jen další `source`.
- `Guardian.kt`: `RiskAssessment.verified`. `Phrases.kt` už umí říct větu o ověřeném účtu (řádek kolem 113).
- `SpaydParser` a `qr/MlKitPaymentQrReader.kt`: kód může být běžná QR Platba s polem `X-ID`.
- `PaymentFlow.smart()`, `BiometricAuthorizer`, `LocalLedger`, `fake/DemoData.HANDYMAN_IBAN`.
- `ui/IrisMotion.kt` (`RingMotion`, `drawIrisRings`), `ui/DemoScreen.kt` (`ProjectorScreen`, `ResultBar`), `ui/DemoControls.kt`.

**Co postavit**
- **S:** `core/IdentityToken` = IBAN, jméno, čas vydání a nonce, podepsané HMAC demo klíčem (simulace podpisu banky). K tomu `FakeIdentityBank.verify()`, který vrací `VerifiedAccount(source="BankID (simulace)")`, nebo zamítne kód kvůli expiraci, přehrání nebo špatnému podpisu. Plus testy.
- **S:** fráze ověřeno / kód neplatí v `Phrases` a jeho větev v `Guardian` (neplatný kód vede na `Warned`, nikdy na platbu).
- **M:** obrazovka `ShowMeScreen` s otáčejícím se kódem a kroužky jako odpočtem, souhlas otiskem a animace „propletení“.
- **M:** zpráva „Přišlo“ na druhý telefon přes Nearby Connections. Záloha: spustit ji ze skrytého ovladače `DemoControls` a říct to otevřeně.
- **S:** rozdělený pohled na projektoru v `DemoScreen`.

**Rizika a pojistky**
- **Bankovní tajemství:** sdílí se jen jméno a účet, a to výslovným gestem majitele. Kód nese jen to, co majitel odsouhlasil, ne zůstatek ani historii. Bez kódu se dál platí pravidlo „nikdy neřekni, komu účet patří“.
- **Zneužití a sledování:** kód platí 30 s, jde použít jen jednou a je vázaný na zařízení. Nedá se z něj nikoho dohledat a fotka kódu na sociálních sítích po chvíli nic neprozradí.
- **Podvodník s pravou identitou:** Strážce dál hlídá nahlášené účty a neobvyklou částku. Věta zní „účet je jeho“, nikdy „je to bezpečné“.
- **Regulace:** jde o opravdovou BankID/eIDAS identitu ČS a o rozšíření dnešní kontroly příjemce (VoP). V demu je všechno označené „simulace banky“ a nikdy se neplatí skutečné peníze. Platba vždy jen po „ano“ a otisku prstu.
- **Soukromí kupujícího:** plátce zůstává anonymní a prodávající vidí jen „ověřený plátce“, pokud plátce sám nesdílí jméno.

---

**Název: Účet u stolu.** Iris se podívá na účtenku v restauraci, vyslechne jednu větu a z telefonu položeného na stole udělá „pokladnu“: každý u stolu si naskenuje svůj díl a jeho banka ho zkontroluje stejně jako všechno ostatní.

**Proč to jde za hranici dnešního bankovnictví**
- Banka je přímo u stolu, ne v aplikaci, kterou člověk otevře až doma. Nikdo nepočítá na kalkulačce a nikdo nepřepisuje čísla účtů.
- Funguje to i mimo klienty ČS. Žádost je obyčejná QR Platba (SPAYD), takže ji přečte aplikace kterékoli české banky.
- Strážce chrání obě strany. Kamarád, který platí, projde stejnou kontrolou příjemce jako u faktury.

**UI napříč zařízeními**
1. **Brýle (bez displeje):** Marie ťukne na brýle a ozve se tón a „Moment.“ Řekne: „Rozděl to na čtyři, já měl guláš a dvě piva.“ Iris odpoví: „Účet 1 240 korun. Vy máte guláš a dvě piva, 337 korun. Ostatní tři po 301 korunách. Připravit žádosti?“ Marie řekne „Ano.“ Pak „Hotovo, položte telefon na stůl.“ Když někdo zaplatí, zazní krátký tón a „Petr zaplatil.“ Nakonec „Všichni zaplatili, účet je vyrovnaný.“
2. **Telefon, obrazovka „Rozdělení“:** světlá plocha a grafitová účtenka, u každé položky čip se jménem. Marii patří limetkové čipy, ostatní jsou šedé. Platí, že co Iris řekla, to se ukáže.
3. **Telefon, obrazovka „Stolní režim“:** po „ano“ se obrazovka otočí ke stolu. Uprostřed je velké QR a kolem něj kruhy Iris rozdělené na čtyři výseče. Přejetím se přepíná na další díl („Host 2 · 301 Kč“). Když díl dorazí, výseč se vyplní limetkou a telefon krátce zavibruje. Nejsou tu formuláře ani výběr kontaktů.
4. **Telefon kamaráda:** jeho Iris nebo jakákoli bankovní aplikace načte QR. Iris řekne: „Žádost o 301 korun, zpráva: Účet u stolu. Tomuto účtu jste ještě neplatil. Zaplatit?“ Platba projde až po „ano“ a otisku.
5. **Projektor (`DemoScreen`):** účtenka, čtyři výseče a banner **ÚČET VYROVNÁN**.

**Moment na pódiu (30 s)**
- Marie (s brýlemi) sedí u stolku a před ní leží vytištěná účtenka. Ťukne na brýle a řekne větu o rozdělení. Porota slyší Iris a na projektoru vidí, jak se položky obarví.
- Marie řekne „Ano“ a podá telefon Krabovi. Krab ho naskenuje svým telefonem s Iris, řekne „ano“ a přiloží prst. Na projektoru se vyplní první výseč a v brýlích zazní „Krab zaplatil.“
- Ostatní dva díly se v demu (jako simulace) „zaplatí“ samy, banner ukáže **ÚČET VYROVNÁN**. Titulek na projektoru: **DEMO BANKA – žádné skutečné peníze.**
- Porota nikdy neskenuje svým skutečným bankovnictvím.

**Co už máme v repu**
- Celá strana kamaráda už existuje: `PaymentFlow.smart()` → `SpaydParser` → `Guardian` → `BiometricAuthorizer` → `FakeBank`. Potřebuje jen zprávu, že platí díl účtu.
- OCR přes `MlKitPaymentQrReader`/`TextReader`. Jak najít částky v textu ukazuje `TerminalAmount` (stejně psaný a regexy na částky).
- Pro mluvení `Czech.amount`/`Czech.number` a `Phrases`.
- Na obrazovku `DecisionScreen.irisRings`, `IrisMotion.drawIrisRings`, `IrisPrimary`, `SpokenCard` a bannery v `DemoScreen`.
- Na odečtení zaplaceného `LocalLedger`. Generátor QR v Pythonu je `tools/make_qr.py`, rekvizity se tisknou přes `tools/render_print.js`.

**Co postavit**
- `ReceiptParser` (core: položky, množství, celkem), velikost **M**.
- `SplitParser` (core): „na N“, „já měl X a dvě Y“ s volnou shodou položek, česká čísla, haléřový zbytek připadne plátci. Velikost **S–M**, s testy.
- `SpaydWriter` v Kotlinu, **S**.
- `FlowState.Split` a `FlowState.SplitTable`, **S**. Jde o změnu kontraktu, podle GAMEPLAN nejdřív domluvit.
- `SplitScreen` a `TableScreen` v Compose, **M**.
- Příchozí platba simulovaná ve `FakeBank`, **S**. Banner v `DemoScreen`, **S**. Vytištěná účtenka jako rekvizita, **S**.

**Rizika a pojistky**
- **Bankovní tajemství:** QR nese jen IBAN Marie, částku a zprávu „Účet u stolu“, tedy údaje, které Marie sama ukazuje. O kamarádech Iris nic nezjišťuje a nikomu nic neposílá.
- **LLM a data:** účtenku i větu zpracují pravidla přímo v telefonu. Do LLM nejde účtenka ani žádná data účtu.
- **Souhlas:** žádost není platba. Kamarád platí jen vlastním „ano“ a otiskem, takže silné ověření (SCA podle PSD2) zůstává na jeho straně.
- **Zneužití jako podvodná žádost o peníze:** žádost se u kamaráda chová jako každé jiné QR. Strážce řekne „tomuto účtu jste ještě neplatil“ a nikdy netvrdí, komu účet patří. Nahlášený účet zastaví.
- **Chyba ve výpočtu:** Iris před „Připravit?“ přečte každý díl nahlas. Opravit jde hlasem, „ne, Petr měl i dezert“, nebo ťuknutím na čip.
- **Poctivost na pódiu:** dva díly jsou simulované a projektor to výslovně říká.

---

**Název: Iris zavírá díry** – řeknete „zruš to“ a Iris podle historie plateb najde, co vám pravidelně odchází. Výpověď napíše a odešle sama, další stržení z karty zablokuje a vy jen řeknete „ano“ a přiložíte prst.

**Proč za hranicí**
- Dnešní banka *odpovídá*: ukáže výpis a zbytek je na vás (formulář u obchodníka, heslo, hledání smlouvy). Tahle Iris *jedná*. Klient zadá úkol, ne formulář.
- Pravidlo, které jde vysvětlit jednou větou: **Iris za vás smí jen zavírat, nikdy otvírat.** Ruší a blokuje, ale nikdy neposílá peníze a neuzavírá smlouvy. Tím je agent bezpečný i pro paní Marii.
- Banka vystupuje mimo vlastní aplikaci: vůči obchodníkovi jedná za klienta.

**UI napříč zařízeními**
1. **Brýle (hlas, tóny):** Marie ťukne, podívá se na dopis „Vaše předplatné Vitalita+ bylo prodlouženo“ a řekne „zruš mi to“. Ozve se tón a „Moment.“ Pak: „Vitalitě Plus vám od srpna každý měsíc odchází 399 korun. Mám jim napsat výpověď a další platby zastavit?“ Marie řekne „ano“.
2. **Telefon, obrazovka Pověření:** světlá karta s grafitovým nadpisem „Iris jedná za vás“ a jednou větou pověření. Pod ní 3 kroky s ikonami (výpověď obchodníkovi, blokace karty pro obchodníka, zpráva Lence). Limetkový kruh s otiskem prstu je jediný ovládací prvek. Telefon krátce zavibruje.
3. **Brýle během práce:** tichý pulzující tón, na telefonu se otáčejí kruhy. Pak: „Hotovo. Výpověď odešla, další platbu banka nepustí. Lence jsem dala vědět.“
4. **Telefon, Účtenka úkolu:** kroky se odškrtnou limetkovou barvou, ukáže se ušetřená částka „4 788 Kč ročně“ a tlačítko „Vrátit zpět“ s platností 24 hodin.
5. **Druhé zařízení:** obchodníkovi přijde e-mail „Výpověď smlouvy, odesláno z pověření klientky (ID pověření)“. Lenka dostane oznámení.
6. **Projektor:** časová osa „hlas → pověření → 3 kroky“ s titulky. Panel s e-mailem obchodníka má štítek SIMULACE.

**Moment na pódiu (30 s)**
Marie (moderátor v brýlích) ukáže porotě dopis, ťukne a řekne „zruš mi to“. Porota slyší Iris z reproduktoru a na projektoru vidí kartu Pověření. Marie řekne „ano“ a přiloží prst. Na projektoru se odškrtnou 3 kroky. Telefon „Lenky“ (podá se porotci ČS) zavibruje a ukáže: „Mamince jsem zrušila Vitalitu+, ušetří 399 Kč měsíčně.“ Moderátor: „Žádný formulář. Žádné heslo u obchodníka. Banka to udělala za ni.“

**Co už máme v repu**
- `core/BankQuestions.kt`: `BankQuestionParser` a `BankQuestion` (přidat záměr zrušení), `UpcomingBills` / `BankAnswers` pro hledání opakovaných plateb.
- `core/fake/FakeAccountData.kt`: přidat řádek Vitalita+.
- `SmartFeatures.kt`: `LetterSummarizer` pro dopis a `ConfirmPolicy`.
- `Contracts.kt`: `Authorizer` (`app/bank/BiometricAuthorizer.kt`) a `Actions.callTrustedContact` (`app/bank/AppActions.kt`).
- `PaymentFlow.kt`: stavy `AwaitingBiometric`, `Done`, `Spoken` a titulky.
- `Phrases.kt`: šablona výpovědi.
- UI: `ui/DecisionScreen.kt` (`irisRings`), `ui/IrisMotion.kt`, `ui/NewCards.kt` `SpokenCard`, `ui/DemoScreen.kt`, `ui/DemoControls.kt`.

**Co postavit**
- `RecurringDetector` nad `AccountData` (stejný obchodník, ±3 dny, ±10 %), včetně JVM testů. Náročnost S.
- `BankQuestion.CancelRecurring` a parser („zruš/odhlas/předplatné/strhávají“). Náročnost S.
- `Mandate` (rozsah, kroky, vrácení do 24 h) a `FlowState.Acting(steps)` v `PaymentFlow`, podpis přes stávající `Authorizer`. Náročnost M.
- `FakeMerchantGateway` (výpověď ze šablony, blokace obchodníka na kartě) se štítkem SIMULACE. Náročnost S.
- Obrazovky Pověření a Účtenka úkolu a panel na projektoru. Náročnost M.
- Oznámení pro Lenku: druhý telefon s aplikací v režimu „rodina“ nebo jednoduchá webhook stránka. Náročnost S až M.

Celkem zhruba M až L. Podle GAMEPLAN to musí být hotové do so 01:30 a jen ve vlastních souborech.

**Rizika a pojistky**
- **Zneužití (podvodník donutí klienta):** agent nikdy neposílá peníze, nepřidává příjemce a neuzavírá smlouvy. Nejhorší možný výsledek je zrušené předplatné, které jde do 24 h vrátit.
- **Bankovní tajemství a LLM:** záměr rozpoznávají pravidla v telefonu a výpověď vzniká ze šablony. Žádná data účtu do LLM. Obchodník dostane jen to, co o smlouvě už ví: jméno klientky a číslo smlouvy z dopisu, nikdy zůstatek ani historii.
- **Regulace:** blokace opakované platby kartou odpovídá právu klienta odvolat souhlas podle PSD2. Pověření je jednorázové, má pevný rozsah, je podepsané biometrií a uložené v auditní stopě. Iris neprohlašuje, že je smlouva zrušená právně, jen že „výpověď odešla“.
- **Poctivost dema:** e-mail obchodníkovi i blokace jsou simulace a na projektoru jsou tak označené.
- **Další krok (slide Vize):** levnější elektřina. Iris jen porovná nabídky. Novou smlouvu podepisuje klient, protože by šlo o otevírání, ne zavírání.

---

**Název: Iris pamatuje – kapesní paměť peněz**
Iris si na požádání zapamatuje, co Marie viděla, podepsala a komu půjčila. Hlídá to za ni a sama se ozve ve chvíli, kdy na tom záleží: „Pračce končí záruka za měsíc, účtenku mám.“

**Proč za hranicí**
- Banka dnes vidí jen pohyby na účtu. Hotovost, dluhy mezi lidmi, záruky a fixace jsou pro ni neviditelné. Iris je zaznamená ve chvíli, kdy vzniknou: pohledem a větou, ne formulářem.
- Aplikace jen čeká, až ji člověk otevře. Iris ozve se sama ve správnou chvíli (ráno v Briefingu, u reklamace, při setkání s Petrem).
- Účtenka, kterou Marie nepřečte, se stane mluvenou vzpomínkou. Není to další složka v aplikaci.

**UI napříč zařízeními**
1. **Brýle, zapamatování:** Marie ťukne, podívá se na účtenku za pračku a řekne „Zapamatuj si to.“ Ozve se krátký dvojtón (jiný než u platby) a Iris řekne: „Pračka Bosch, 12 490 korun, záruka do 3. prosince 2027. Mám to.“ U hotovosti Marie řekne: „Půjčila jsem Petrovi pět stovek.“ Iris odpoví: „Petr, 500 korun, dnes. Připomenu za měsíc?“ Marie řekne „Ano.“ Iris se nikdy neptá na číslo účtu ani na nic, co by se vyplňovalo.
2. **Brýle, vybavení:** Marie se zeptá: „Kde mám záruku na pračku?“ Iris odpoví: „Do prosince příštího roku, účtenku mám. Poslat ji do telefonu?“ Proaktivně v Briefingu zazní: „Pračce končí záruka za měsíc.“
3. **Telefon, obrazovka „Paměť“:** Je to časová osa, ne seznam. Grafitové karty, nahoře limetkový prsten „ozve se brzy“. Každá karta má velký text, ikonu typu (záruka / dluh / fixace) a jedno akční tlačítko („Reklamovat“, „Petr vrátil“). Fotka účtenky se otevře v plné velikosti a dá se zvětšit pro slabozraké.
4. **Telefon Petra (druhá strana):** Volitelný a nikdy automatický. Marie řekne „Pošli Petrovi připomínku“. Iris přečte celé znění a Marie ho potvrdí (CLAUDE.md: zpráva jen po souhlasu). Petrovi přijde SMS „Marie ti půjčila 500 Kč 27. 11.“ s odkazem na QR Platbu, kterou vygeneroval telefon Marie. Když Petr zaplatí, Iris párování pozná podle jména v příchozí platbě a řekne: „Petr vrátil pět stovek. Odškrtla jsem to.“
5. **Projektor (DemoScreen):** Prsteny „zapisují“ a karta vzpomínky vjede do časové osy. Titulky ukazují obě strany dialogu.

**Moment na pódiu (30 s)**
- Marie (herec) ťukne a podívá se na velkou rekvizitu účtenky „Pračka Bosch“. Řekne: „Zapamatuj si to.“ Porota slyší větu se zárukou a na projektoru vjede karta.
- Krab: „O rok později.“ Na DemoControls se přepne simulované datum (štítek SIMULACE DATA). Ťuknutí spustí Briefing a zazní: „Dobré ráno, Marie… Pračce končí záruka za měsíc, účtenku mám.“
- Marie: „Půjčila jsem Petrovi pět stovek.“ Iris: „Připomenu za měsíc?“ Marie: „Ano.“
- Krab: „Tohle žádná banka dnes neví.“

**Co už máme v repu**
- `LetterSummarizer.parse` (odesílatel, částka, datum) a `InvoiceTextParser` použijeme pro účtenky.
- `CzechDates.spoken` a `Czech.amount` na čtení dat a částek nahlas.
- `Briefing.build` v `core/.../SmartFeatures.kt` je místo pro proaktivní připomínku.
- Na hlasové zadání `IntentClassifier`, `BankQuestionParser.normalize` a `QuestionRouter`/`RoutedQuestion`.
- `TextReader` (ML Kit OCR), `FlowState.Spoken`, `SpokenCard` v `ui/NewCards.kt`, `IrisMotion.ringMotionOf`.
- `LocalLedger` jako vzor pro lokální úložiště, `FamilyAlerts.smsIntent` pro zprávu Petrovi a `SpaydParser` pro QR, které Petr zaplatí.

**Co postavit**
- `core/Memory.kt` (S): `MemoryItem(kind, who?, amountMinor: Long?, until: LocalDate?, photoRef)`, parser vět „zapamatuj / půjčila jsem / vrátil“ a 6–8 JVM testů.
- `WarrantyParser` (S): datum nákupu z účtenky plus 24 měsíců podle výchozí zákonné lhůty.
- Napojení na `PaymentFlow.smart()` (M): záměr REMEMBER, nový `FlowState.Remembered` a dvojtón.
- Paměť v Briefingu a v odpovědích na otázky (S).
- `MemoryScreen` s časovou osou a karta pro DemoScreen (M).
- Simulace data v DemoControls (S).
- Rekvizita účtenky v `print/` (S).
- Volitelně SMS Petrovi s QR (M).

**Rizika a pojistky**
- **Soukromí:** Paměť zůstává jen v telefonu a nejde do LLM ani do banky. Kamera se spouští jen ťuknutím a nic se neukládá bez věty „zapamatuj“. Každou kartu jde smazat.
- **Bankovní tajemství:** O Petrovi Iris ví jen to, co řekla Marie. Neodhaluje majitele účtů a k vlastníkovi účtu Petra se nevyjadřuje.
- **Regulace:** Dluh mezi lidmi je jen poznámka, ne úvěr ani vymáhání. Připomínka druhé straně odchází jen po potvrzení. Záruku Iris uvádí jako „obvykle 24 měsíců“, nejde o právní radu.
- **Zneužití (vymáhání, nátlak):** Petrovi Iris nikdy nepíše sama, maximálně jednou za připomínku, a tón zprávy je pevně daný.
- **Upřímnost na pódiu:** Posun data a zpráva Petrovi mají štítek SIMULACE, platby běží přes FakeBank.

Soubory: /Users/jakubjanondracek/druhe-oci/core/src/main/kotlin/cz/druheoci/core/SmartFeatures.kt, /Users/jakubjanondracek/druhe-oci/app/src/main/java/cz/druheoci/ui/NewCards.kt, /Users/jakubjanondracek/druhe-oci/app/src/main/java/cz/druheoci/bank/LocalLedger.kt, /Users/jakubjanondracek/druhe-oci/app/src/main/java/cz/druheoci/profile/FamilyAlerts.kt

---

**Název: Dohoda se sebou**
Dokud je člověk v pořádku, domluví se s Iris: „Kdybych začala zapomínat, řekni to nejdřív mně a pak Lence.“ Iris potom tiše sleduje *návyky*, ne zdraví. Když se několik signálů změní najednou, řekne to včas, laskavě a pořád ve stejném pořadí: nejdřív uživatelce, potom podle dohody rodině.

**Proč za hranicí**
- Dnešní bankovnictví čeká, až klient sám otevře obrazovku. Iris to řekne do ucha ve chvíli, kdy se to děje, například u druhé platby stejné faktury.
- Banka dnes podvod pozná až po něm. Dohoda chrání ještě před ním: oslabený úsudek je první, čeho podvodník využije.
- Souhlas tu nevzniká v krizi. Člověk ho dává sám sobě dopředu, jako „dopis budoucímu já“.

**UI napříč zařízeními**
1. **Brýle, při platbě:** Iris přečte QR a Strážce vrátí DUPLICATE. Zazní měkký dvojtón (ne varovný) a Iris řekne: „Tohle jste zaplatila už v úterý. To se stává každému. Nezaplatím to podruhé.“ Pak chvíli mlčí. „Za poslední měsíc je to potřetí, co se něco opakuje. Pamatujete, na čem jsme se v létě domluvily?“ Uživatelka odpoví „ano“ nebo „ne“, žádné menu.
2. **Telefon, obrazovka Zrcadlo:** jeden velký prstenec Iris, který se jen zpomalí, žádné skóre ani červená. Pod ním věty, žádné grafy: „Dvakrát zaplacená faktura (2×)“, „Na zůstatek jste se ptala 4× za den“, „Nájem tento měsíc o 9 dní později“. Dole dvě velká tlačítka: **„Řekni to Lence“** a **„Je to v pořádku“**. Druhá obrazovka **Dohoda** vznikne jednou v průvodci hlasem. Uživatelka vybere, komu, co smí říct a co ne, a potvrdí to otiskem.
3. **Telefon Lenky:** přijde jediná karta bez částek a bez transakcí: „Máma by ocenila, kdybyste se tento týden zastavila. Iris si všimla změn v jejích zvycích.“ Pod ní tlačítka „Zavolat“ a „Domluvit návštěvu“.
4. **Projektor:** časová osa tří měsíců. Body se pomalu přibližují k sobě a teprve shluk tří signálů rozsvítí limetkový prstenec. Porota uvidí, že jedna chyba nic nespustí.

**Moment na pódiu (30 s)**
- Prezentující (role babičky) se podívá na QR O2, které už jednou zaplatila, a ťukne.
- Z brýlí zazní „Tohle jste zaplatila už v úterý…“ a věta o dohodě. Projektor ukáže tři signály ve shluku.
- Odpoví „ano“ a přiloží otisk.
- Krab zvedne druhý telefon („Lenka“), který zavibruje kartou „Zastavte se za mámou“. Projektor ji zvětší.
- Krab: „Banka nic nediagnostikovala. Jen dodržela slib, který si klientka dala sama.“

**Co už máme v repu**
- `core/Guardian.kt` umí `RiskLevel.DUPLICATE` (okno 45 / 7 dní).
- `core/BankQuestions.kt` rozpozná otázky, takže jde počítat opakované dotazy.
- `fake/FakeAccountData.kt` + `DemoData` dají tři měsíce historie.
- `profile/FamilyAlerts.kt` má `notifyContact`, `smsIntent` a haptiku `vibrate`. `Profile.familyAlerts` a `trustedContactDative` („Lence“) už existují.
- `PaymentFlow` s `FlowState.Spoken` a `Phrases.kt` pro nové věty.
- `ui/IrisMotion.kt` (`ringMotionOf`, `rememberRingAnim`) pro prstenec, `ui/DemoScreen.kt` pro projektor, `ui/Onboarding.kt` pro Dohodu.

**Co postavit**
- `core/HabitDrift.kt`: čistý Kotlin s testy. Signály: duplicity, opakované dotazy, zpoždění pravidelných plateb proti mediánu, platby v neobvyklou hodinu. Spustí se až při ≥3 signálech za 30 dní. **M**
- Scénář `DRIFT` ve FakeAccountData plus „Připravit demo“. **S**
- Věty v `Phrases` a navázání po DUPLICATE v `PaymentFlow`. **S**
- Obrazovky Zrcadlo a Dohoda v Compose. **M**
- Karta pro Lenku. Na pódiu jde o druhý telefon s aplikací v režimu „blízká osoba“, kartu spustí skrytý ovladač `DemoControls`. Na kartě bude štítek „SIMULACE – v produkci push“. **S**
- Panel časové osy v `DemoScreen`. **S–M**

**Rizika a pojistky**
- **Zdravotní údaje (GDPR čl. 9):** Iris nikdy neřekne „demence“ ani nic nediagnostikuje, mluví jen o „změně návyků“. Počítá se na zařízení v `:core`, nic nejde do LLM ani do banky.
- **Bankovní tajemství:** Lenka nedostane žádné částky ani příjemce, jen pobídku. Jde to jen na základě předchozí Dohody potvrzené otiskem, kterou lze jedním „zruš dohodu“ zrušit.
- **Zneužití rodinou:** blízká osoba nevidí účet, nemůže měnit limity ani platit. Uživatelka se vždy dozví první a může to vetovat („Je to v pořádku“ = 30 dní klid).
- **Falešné poplachy:** jeden signál nikdy nestačí, tón je laskavý a nikdy nezablokuje účet.
- **Regulace:** jde o asistenci, ne o automatické rozhodnutí o klientovi. O penězích dál rozhoduje jen klient, souhlasem a otiskem.

---

# Verdikt porotce

**Hodnocení (a = UI mimo obrazovku, b = za hranicí dnešního bankovnictví, c = efekt na pódiu, d = věrohodnost a bezpečnost, e = co jde postavit na repu)**

| Koncept | a | b | c | d | e | Σ |
|---|---|---|---|---|---|---|
| Podání ruky | 9 | 9 | 9 | 8 | 7 | **42** |
| Iris zavírá díry | 7 | 9 | 8 | 9 | 6 | **39** |
| Dohoda se sebou | 8 | 9 | 7 | 6 | 7 | 37 |
| Účet u stolu | 7 | 6 | 7 | 8 | 5 | 33 |
| Iris pamatuje | 6 | 7 | 6 | 7 | 6 | 32 |

Proč takhle:
- **Podání ruky** má jako jediný UI na čtyřech zařízeních, které spolu „mluví“ (kroužky odpočtu, propletení, rozdělený projektor). Jde to bez internetu. Navazuje na dnešní výjimku `VerifiedAccount` a nebourá pravidla.
- **Zavírá díry**: věta „smí jen zavírat, nikdy otvírat“ je nejsilnější bezpečnostní argument, jaký porota uslyší. Agent zákazníka je to, kam bankovnictví míří.
- **Dohoda** je odvážná, ale téma zdraví podle GDPR čl. 9 snadno vyvolá na pódiu nepohodlnou otázku.
- **Účtenka**: OCR skutečné účtenky je živě riskantní.
- **Paměť** je hezká, ale málo „bankovní“.

**Vítěz: Podání ruky. Druhý: Iris zavírá díry.**

Rada kouče k rozsahu: Nearby vynechat a příjem u řemeslníka spustit z `DemoControls`. Pro agenta žádný nový stav kontraktu: použít `Spoken` a `AwaitingBiometric` a `FakeMerchantGateway` označit SIMULACE. `IdentityToken` s HMAC a testy udělat jako první, je to malé a věrohodné.

**Jeden 3minutový příběh: „Den paní Marie“**

1. **Ráno, scéna A (O2):** Marie ťukne, Iris pozná známého příjemce, Marie řekne „ano“ a přiloží otisk, Iris řekne „Zaplaceno.“ Na projektoru jsou titulky. Ukazuje to, že Iris je klidná, když je všechno v pořádku.
2. **Poledne, scéna B (falešný parkovací QR):** Strážce platbu zastaví a zeptá se: „Chcete zavolat Lence?“ Červený pruh. Ukazuje to, že chrání.
3. **Odpoledne přijde řemeslník (Krab v montérkách):** ukáže živý kód. Marie ťukne a Iris řekne: „Banka potvrzuje: Petr Novák, účet je jeho. 1 800 korun. Zaplatit?“ Následuje „ano“ a otisk. Krabovi zavibruje telefon a na rozděleném projektoru se kroužky propletou.
4. **Pointa:** Krab ukáže snímek obrazovky stejného kódu. Iris řekne: „Tenhle kód už neplatí. Neplaťte.“ Tím se uzavře oblouk se scénou B: podvodník nemůže okopírovat člověka.
5. **Večer přijde dopis „Vitalita+ prodlouženo“:** Marie řekne „zruš mi to“. Iris odpoví: „Odchází vám 399 korun měsíčně. Mám napsat výpověď a další platby zastavit?“ Marie řekne „ano“ a přiloží otisk. Na projektoru se odškrtnou tři kroky (SIMULACE).
6. **Telefon „Lenky“ v ruce porotce ČS** zavibruje: „Mamince jsem zrušila Vitalitu+, ušetří 4 788 Kč ročně.“
7. **Závěr (Krab):** „Brýle bez displeje, žádný formulář. Banka ověří, komu platíte, a za vás smí jen zavírat, nikdy otvírat.“

Časování: A 25 s, B 25 s, řemeslník a pointa 60 s, Vitalita a Lenka 50 s, závěr 20 s.

**Věta, kterou si porota má zapamatovat:**
„Iris ověří člověka, ne jen účet, a za vás smí jen zavírat, nikdy otvírat.“