# Iris očima České spořitelny – co je hotové, co by banka chtěla, na co se zeptá

*Pá 27. 11. 2026 večer, větev `jayjay/iris-ui` @ `bf616ec` + rozpracované změny v pracovním stromu. Jen čtení kódu
a dokumentů, nic jsem nebuildil ani nespouštěl. Navazuje na `docs/ANALYZA.md` (co dodělat) a `docs/TECH_REVIEW.md`
(chyby C1–C15), neopakuje je. Regulatorní údaje jsou z obecné znalosti, ne z ověřeného zdroje: kde je „ověřit“,
do slidů nepsat jako fakt, dokud to nepotvrdí mentor ČS.*

## 0. Hlavní závěr

Iris má pro banku tři silné argumenty a jsou v kódu, ne jen ve slajdu: **(1)** zastaví platbu dřív, než vznikne příkaz
(banka dnes vidí podvod až v transakci), **(2)** ověření jména příjemce předvádí to, co EU zavádí jako Verification of
Payee, a to i pro QR a pro lidi, kteří obrazovku nepřečtou, **(3)** přístupnost jako produkt, ne jako dodatek.

Slabší jsou tři věci, na které se porotce z banky zeptá nejdřív: **odkud se vezmou data** (seznam nahlášených účtů
a registr jmen jsou v demu vymyšlené), **jak se to podepíše doopravdy** (otisk v Iris není George Klíč) a **kdo to
zaplatí a jak se změří přínos**. Na nic z toho není potřeba kód, jen připravená věta a jeden slide.

## 1. Co v aplikaci je

Ověřeno čtením kódu. „HW“ = podle `CLAUDE.md`/`PROGRESS.md` vyzkoušeno na Pixelu s brýlemi; co je z dnešního večera,
na hardwaru ověřené být nemusí.

### 1a. Funguje od začátku do konce

| Funkce | Kde | Poznámka pro banku |
|---|---|---|
| QR Platba (SPAYD) → posouzení → „Zaplatit?“ → otisk → demo platba | `PaymentFlow.smart()`, `Guardian` | HW. Bez `authorize() == true` se neplatí, kryto testy. |
| Úrovně rizika: nahlášený, jméno nesedí, dvojí platba, neobvyklá částka (> 3× medián), nový, známý | `Guardian.assess()` | Pravidla, vysvětlitelná jednou větou. Žádný model, který by banka musela validovat. |
| Ověření jména příjemce proti registru | `PayeeNameMatcher`, `FakePayeeRegistry`, `CsasTransparentAccounts` | Registr je **demo** + transparentní účty ČS. Nesedící jméno zastaví jen příjemce bez historie; u známého jen varuje (`Guardian.kt:39–43`). Při neshodě neříká, komu účet patří. |
| Nahlášený účet → varování, platba se nenabídne, nabídka zavolat blízké osobě | `warnAndOfferCall` | HW (scéna B). Seznam je **demo** + účty nahlášené za běhu, jen v paměti. |
| Faktura bez QR (OCR účtu a částky) | `InvoiceTextParser`, ML Kit | Funguje, citlivé na kvalitu fotky. |
| Podvodný text (SMS, dopis): pravidla + ML skóre v telefonu | `LinkGuard`, `ScamTextModel` | Offline. Nikdy neříká „je to bezpečné“. Eval jen syntetický (`docs/eval.md`). |
| Otázky bance hlasem: zůstatek, výdaje za období/kategorii/příjemce, příjmy, poslední a největší platby, co mě čeká, bankomat, kurz | `BankQuestionParser`, `BankAnswers` | Čísla počítá telefon. LLM jen při `Unknown`, dostane jen text otázky, limit 2,5 s. |
| Časté otázky (ztracená karta, podvodná SMS, bezpečný účet…) | `BankFaq` | Pevné odpovědi, offline. Znění by v produkci schvalovala banka. |
| Aktivita: co Iris zaplatila, zastavila, nahlásila + měsíční souhrn „zastaveno / ochráněno Kč“ | `HistoryStore.summary()`, `HistoryScreen` | Základ pro KPI pilotu už existuje, jen lokálně v telefonu. |
| Přístupnost: velké písmo, vysoký kontrast, pomalejší řeč, vibrace, mluvený tutoriál | `Profile`, `Theme.kt`, `Tutorial.kt` | Vlastní přepínače. Průchod s TalkBackem jsem neověřoval. |
| Sandbox ČS: OAuth, zůstatek a transakce, bankomaty, kurzy | `bank/csas/` | Čtení funguje (testovací klient). Data sandboxu jsou stará. |

### 1b. Je v kódu, ale je to jen náznak (neříkat „umíme“)

| Funkce | Skutečný stav | Jak o tom mluvit |
|---|---|---|
| **Rodinný dohled** | `FamilyAlerts.notifyContact` je **lokální oznámení na Mariině telefonu**, ne zpráva Lence. SMS se jen předvyplní a odeslat ji musí uživatel na obrazovce. Blízká osoba nic nenastavuje ani neschvaluje. | „Iris nabídne zavolat Lence. Upozornění do telefonu blízké osoby je v prototypu naznačené.“ |
| **Zavolat Lence** | `ACTION_DIAL` jen otevře vytáčení, nic nevytočí (`AppActions.kt:47`). Bez vyplněného čísla jen 3 s stav „Volám…“. | „Nabídne zavolat.“ Ne „zavolá“. |
| **Nahlásit podvod bance** | Jen tlačítko na obrazovce (ne hlasem), účet se přidá do seznamu **v paměti telefonu**. Do banky nic neodchází. | „V produkci jde hlášení do banky a chrání ostatní klienty.“ |
| **Platba přes API ČS** | `CsasBank` napsaný, neověřený. Výchozí hodnota `payViaCsas = true`, vypíná ji až „Připravit demo“. | V demu vždy demo banka. Zkontrolovat přepínač před nástupem. |
| **Platba hlasem bez otisku do limitu** | `ConfirmPolicy` funguje, v demu 0 Kč. | Neukazovat. Z pohledu SCA je to nejspornější funkce (viz otázka 4). |
| **Varování u příchozí SMS** | Receiver existuje, na Androidu 13+ potřebuje ručně povolit omezené nastavení, na Pixelu neověřeno. | Na pódiu vytištěná SMS. Do produkce touto cestou nepůjde (viz 2, řádek „SMS“). |
| **Ranní přehled, cenovka v cizí měně, shrnutí dopisu** | Funkční, ale mimo hlavní příběh. Ranní přehled jen tlačítkem v aplikaci. | Jen na otázky. |
| **Dvojité / trojité ťuknutí** | Dokumenty si odporují, brýle ho spolehlivě neposílají. | Na pódiu jen jedno ťuknutí. |
| **Koncept „Iris v bankovní aplikaci“** | Obrazovka se štítkem KONCEPT (`ui/concept/`), bez identity banky. | Hodí se na otázku „jak by to vypadalo v Georgi“. |

### 1c. Rozpracováno v pracovním stromu (necommitnuto, jiná session)

Opravy z `TECH_REVIEW.md`: podvodný text v Aktivitě (C1), LinkGuard i u dopisu s účtem a částkou (C2), „svíčková“
bez sítě (C3), doména `.example` na rekvizitě (C4), falešné poplachy na „pin“ a „posta“ (C5). **C2 je z pohledu banky
nejdůležitější:** dopis „převeďte úspory na bezpečný účet“ před opravou skončil otázkou „Zaplatit?“. Než se o tom bude
mluvit v pitchi, musí to být commitnuté, s testem a vyzkoušené na telefonu.

## 2. Co by Spořitelna ještě chtěla

Náročnost: S = do 1 h, M = půl dne, L = týdny a víc nebo vyžaduje banku. „Dnes“ = jde jako malá ukázka do so 01:30
bez zásahu do scén A a B.

### Podvody

| Funkce | Proč ji banka chce | Náročnost | Dnes? |
|---|---|---|---|
| **Sdílený seznam nahlášených účtů z banky** (ne v telefonu) | Jádro hodnoty. Banka účty zná z vlastního fraud monitoringu a z mezibankovní výměny (existenci a podobu sdílení v ČR **ověřit u mentorů ČS**). Seznam v telefonu je navíc sám citlivý. | L | Slide. Říct: „v telefonu je jen dotaz ano/ne na jeden účet“. |
| **Verification of Payee od banky** | Nařízení EU o okamžitých platbách ukládá ověření jména příjemce u převodů v eurech. Termíny pro státy mimo eurozónu a to, zda a kdy se týká plateb v korunách: **ověřit**. Iris ukazuje, jak výsledek sdělit hlasem a u QR. | L (banka), S (věta) | Ukázka už je (FAKE_ENERGY). Na slide jako „jsme připraveni na VoP“. |
| **Hlášení podvodu do banky hlasem** | Slabozraká klientka tlačítko „Nahlásit bance“ nenajde. Pro banku je každé hlášení vstup do fraud systému. | M | Ne (druhá otázka by prodloužila scénu B). Roadmapa. |
| **Zpětná vazba „bylo to v pořádku / byl to podvod“** u zastavené platby | Bez ní nejde změřit falešné poplachy, tedy hlavní KPI pilotu. | S | **Ano**: tlačítka v detailu události v Aktivitě, jedno pole v `HistoryEvent`. Tok se nemění. |
| **Přemluvený klient** (investiční podvod, „bezpečný účet“ po telefonu) | Největší ztráty dnes vznikají u plateb, které klient sám autorizuje (**tvrzení ověřit u mentorů**, čísla nevymýšlet). Iris tu pomáhá jen částečně: nový příjemce, neobvyklá částka, fráze v dopisu. | L | Slide. Poctivě: „hovor neslyšíme, platbu a dopis ano“. |
| **Odklad a druhý souhlas** u rizikové platby (počkat, zavolat blízké, potvrdit znovu) | Banky u rizikových plateb zavádějí odklad a dotazy. Hlasem je to přirozenější než vyskakovací okno. | M | Ne. Roadmapa. |
| **SMS a e-maily** | Čtení SMS aplikací banky je v obchodě Google Play omezené a pro klienty citlivé. Realistická cesta: klient zprávu **sám ukáže** (fotka, sdílení do Iris). | S (sdílení textu), L (automaticky) | Ne. Vyfocená SMS stačí. |
| **Bílý kůň, účet mimo registr, QR bez jména** | Známé díry (eval je přiznává). Zavře je jen bankovní skóre příjemce (stáří účtu, počet hlášení). | L | Jen odpověď (viz otázka 6). |

### Inkluze a přístupnost

| Funkce | Proč | Náročnost | Dnes? |
|---|---|---|---|
| **EAA** jako rámec | Evropský akt o přístupnosti se vztahuje i na spotřebitelské bankovní služby (účinnost a český prováděcí zákon **ověřit**). Banka musí přístupnost prokazovat, Iris je viditelný důkaz. Pozor: Iris nenahrazuje povinnost mít přístupný George. | S (věta) | Slide. |
| **Průchod se čtečkou obrazovky (TalkBack)** hlavními obrazovkami | Porotce z přístupnosti si ho zapne. Otisk a obrazovka rozhodnutí musí jít ovládat poslepu. | S–M | **Ano jako kontrola**, ne funkce: 15 min s TalkBackem na Domů, rozhodnutí, otisk. Opravovat jen popisky. |
| **Bez brýlí**: sluchátka + kamera telefonu | Brýle za tisíce korun nejsou inkluze. Záložní cesta přes telefon v kódu je. | hotovo | Mít připravené na otázku (10 s ukázka). |
| **Testování se SONS / skutečnými uživateli** | Bez toho je persona jen předpoklad. | L | Slide pilot. |
| **Zadání bez registrace u Mety, další zařízení** | Závislost na jednom výrobci a jeho vývojářském režimu. | L | Odpověď: „brýle jsou kanál, služba je banky“. |

### George, George Klíč, SCA

| Funkce | Proč | Náročnost | Dnes? |
|---|---|---|---|
| **Podpis přes George Klíč** místo otisku v Iris | Otisk v Iris je jen místní biometrie. Silné ověření a svázání podpisu s částkou a příjemcem musí udělat banka. Zda George Klíč umí převzít platbu z jiné aplikace: **ověřit u mentorů**. | L | Slide. V kódu je na to stav `AwaitingBankSignature`. |
| **Předání platby do George** (Iris připraví, George podepíše) | Nejlevnější cesta do pilotu: žádné nové platební jádro, Iris je jen „oči a hlas“. | M–L | Slide. Koncept obrazovky existuje. |
| **Přístupný podpis** | Slabozraký klient musí vědět, co podepisuje. Iris před otiskem čte „Podepisujete … pro …“. To je pro banku zajímavé samo o sobě. | hotovo | Zmínit jednou větou. |
| **Limity plateb přes Iris** (denní, na platbu, noví příjemci) | Řízení rizika nového kanálu. | S | Ne, stačí říct, že platí limity účtu. |

### Rodina a senioři

| Funkce | Proč | Náročnost | Dnes? |
|---|---|---|---|
| **Skutečné upozornění blízké osobě** (push/SMS z banky) | Seniorní segment a jejich děti jsou pro banku dva klienti najednou. | M–L | Ne. |
| **Souhlas a rozsah**: co blízká osoba vidí, klient to kdykoli vypne | Bez toho je to problém s bankovním tajemstvím (viz compliance). | M | Slide. |
| **„Druhý pár očí“**: nad limit potvrzuje blízká osoba | Ochrana proti manipulaci. Právně jde o zmocnění / dispoziční právo: **ověřit**. | L | Slide. |
| **Nastavení pobočkou nebo dcerou** za 10 minut | Marie si to sama nenastaví. Bankéř na pobočce je distribuční kanál. | M | Slide, průvodce a tutoriál už jsou. |

### Compliance a provoz

| Téma | Co banka bude chtít | Stav v prototypu |
|---|---|---|
| **GDPR** | Právní titul pro kameru a hlas, minimalizace, posouzení vlivu (DPIA), lidé v záběru. | Fotka jen na ťuknutí, zpracování v telefonu, fotky se neukládají, v Aktivitě jen poslední 4 číslice účtu. Fotka z brýlí ale jde přes aplikaci Meta AI: říkat „zpracováváme v telefonu“, ne „Meta nic nedostane“. |
| **Bankovní tajemství** | Žádná data účtu třetím stranám. | LLM dostane jen text otázky (ověřeno v `TECH_REVIEW`). Rozpoznávání řeči ale běží online u Googlu a klient do něj může říct cokoli. Hlas ElevenLabs jen s demo účtem. V produkci: řeč i hlas v telefonu nebo u banky. |
| **DORA** | Registr a smlouvy s dodavateli ICT, exit plán, testování odolnosti. | Dodavatelé: Meta (brýle), Google (řeč, ML Kit), Anthropic (LLM), ElevenLabs (hlas). Odpověď: jádro (QR, pravidla, věty) běží bez nich, každý má záložní cestu v kódu. |
| **Akt o AI** | Zařazení systému, transparentnost vůči klientovi. | Rozhodují pravidla, ne model. ML jen přidává důvod k varování, LLM jen třídí otázky. Klasifikaci **ověřit**. |
| **Odpovědnost** | Kdo nese škodu, když Iris řekne „platíte každý měsíc“ a je to podvod. | Iris říká jen fakta z historie, nikdy „je to bezpečné“, rozhoduje klient, podpis je zvlášť. Právní posouzení je na bance. |
| **Audit** | Záznam, co klient slyšel a co odpověděl, pro reklamace. | Aktivita s důvodem je základ. V produkci záznam u banky. |
| **Provozní náklady** | Cena na klienta. | Skoro vše běží v telefonu. Proměnné náklady: LLM jen u otázek, které pravidla nepoznají (v syntetické sadě 12 ze 40), hlas (v produkci místní). Hlavní náklad je integrace a podpora, ne provoz. Čísla nevymýšlet. |

### Měření dopadu: KPI pro pilot

| KPI | Jak měřit | Co už je |
|---|---|---|
| Zastavené rizikové platby (počet, Kč) | události `STOPPED`, `DUPLICATE` | `HistoryStore.summary()` |
| Míra falešných poplachů | zpětná vazba klienta u zastavené platby + ověření bankou | **chybí** (S, viz doporučení) |
| Platby dokončené bez pomoci druhé osoby | dotazník + podíl `PAID` bez přechodu na tlačítka | zčásti (Statistika zkoušek) |
| Úspěšnost a latence toku | ťuknutí → otázka, podíl „nerozuměla jsem“ | `RehearsalStats` |
| Hlášené účty od klientů | `REPORTED` | lokálně |
| Spokojenost (NPS, pocit bezpečí) | rozhovory se SONS | – |
| Volání na linku kvůli platbám | data banky, skupina s Iris × bez | – |

## 3. Na co se porota z ČS zeptá

| # | Otázka / výtka | Krátká odpověď |
|---|---|---|
| 1 | **Odkud máte seznam podvodných účtů a jména majitelů?** | „V demu jsou vymyšlené. Přesně tohle potřebujeme od vás: dotaz na jeden účet, odpověď ano/ne a shoda jména. Telefon seznam nikdy nedrží.“ |
| 2 | **Tohle přece řeší Verification of Payee.** | „Ano, a Iris je způsob, jak výsledek doručit tomu, kdo obrazovku nepřečte, a u QR ještě před vyplněním příkazu. Nestavíme registr, stavíme poslední metr.“ (Termíny neříkat.) |
| 3 | **Proč samostatná aplikace, a ne George?** | „Strážce je služba banky. Na hackathonu má vlastní značku, aby byl vidět. V pilotu může být funkcí George, podpis zůstává na George Klíči.“ Pozor: `pitch/script.md` (odpověď 7) a GAMEPLAN si odporují, sjednotit. |
| 4 | **Otisk prstu není silné ověření banky. A platba hlasem bez otisku?** | „Souhlasíme. Hlas je záměr. V demu podepisuje otisk s částkou a příjemcem na displeji, v produkci George Klíč. Hlas bez otisku je v demu vypnutý a bez banky by nešel.“ |
| 5 | **Kolik běžných plateb zastavíte omylem?** | „Zastavujeme jen nahlášený účet a nesedící jméno u nového příjemce. V syntetické sadě … (číslo až po přepočtu `eval.md`). Skutečné číslo dá až pilot, proto měříme zpětnou vazbu.“ |
| 6 | **Co bílý kůň nebo QR bez jména?** | „Ověření jména to nechytí, říkáme to otevřeně. Klient uslyší, že účtu nikdy neplatil. Zbytek je bankovní skóre účtu, které do Iris stačí poslat jako jednu úroveň rizika.“ |
| 7 | **Většina ztrát jsou podvody po telefonu, ne QR.** | „Hovor neslyšíme a netvrdíme to. Vidíme ale to, co po hovoru následuje: platbu novému příjemci, neobvyklou částku, dopis s ‚bezpečným účtem‘. A Marie má jedním ťuknutím koho se zeptat.“ |
| 8 | **Kam jdou data? Meta, Google, LLM?** | „Fotku a pravidla zpracuje telefon. Do jazykového modelu jde jen text otázky, nikdy data účtu. Rozpoznávání řeči a hlas jsou v prototypu služby třetích stran, v produkci v telefonu nebo u banky.“ |
| 9 | **Kdo ponese odpovědnost, když Iris poradí špatně?** | „Iris neradí, říká fakta, která banka zná, a nikdy neřekne ‚je to bezpečné‘. Rozhodnutí a podpis jsou klientovy, stejně jako dnes v Georgi.“ |
| 10 | **Kolik slabozrakých má brýle za několik tisíc?** | „Málo. Proto stejný tok běží se sluchátky a kamerou telefonu. Brýle jsou nejpohodlnější kanál, ne podmínka.“ (Počty jen se zdrojem SONS, jinak bez čísla.) |
| 11 | **Rodinný dohled: není to porušení tajemství?** | „Jen se souhlasem klientky, která si blízkou osobu sama nastaví a může ji vypnout. Blízká osoba vidí jen ‚platba zastavena‘, ne účet.“ V prototypu naznačeno. |
| 12 | **Kolik to stojí a co za to?** | „Provoz je skoro celý v telefonu. Od banky tři rozhraní: historie plateb, dotaz na rizikový účet a jméno, podpis. Přínos změří pilot: zastavené Kč, falešné poplachy, platby bez cizí pomoci.“ |
| 13 | **Je to evaluované na skutečných datech?** | „Ne, jen na syntetických a píšeme to u každého čísla. Proto pilot.“ |
| 14 | **Co když je klientka pod nátlakem a řekne ano?** | „U nahlášeného účtu a nesedícího jména se platba vůbec nenabídne. U ostatních rizik je roadmapa: odklad a potvrzení blízkou osobou.“ |

## 4. Doporučení

### Dnes do 01:30 (max. 3, žádná nesahá do scén A a B)

| # | Co | Proč pro banku | Práce | Kdo / soubory |
|---|---|---|---|---|
| 1 | **Dotáhnout rozpracovanou opravu „dopis s bezpečným účtem“** (C2, s ní C1, C4, C5): commit, test v `:core`, jeden průchod s vytištěným dopisem a běžnou fakturou na telefonu. | „Bezpečný účet“ je scénář, který banka zná nejlíp. Iris ho teď v kódu zastaví, ale není to ověřené. Bez ověření o něm v pitchi nemluvit. | 30–45 min | Poppy / JayJay, už rozdělané |
| 2 | **Zpětná vazba u zastavené platby**: v detailu události v Aktivitě dvě tlačítka „Bylo to v pořádku“ / „Byl to podvod“, uložit do `HistoryEvent`, v měsíčním souhrnu řádek „z toho planých poplachů“. | Z „měříme falešné poplachy“ se stane věc, kterou jde ukázat. Je to jediné chybějící KPI pilotu. | 30–45 min | design + JayJay: `history/History.kt`, `ui/HistoryScreen.kt` |
| 3 | **Sjednotit, co říkáme bance** (bez kódu): `pitch/script.md` má pořád „Strážce“, „data nikam“, „není to nová aplikace“ a 2× `[DOPLNIT]`. Přepsat odpovědi 2, 3, 4, 7 podle oddílu 3, doplnit větu o VoP a George Klíči, rodinný dohled a hovor Lence formulovat jako „nabídne“. K tomu 15 min TalkBack na Domů, rozhodnutí a otisk. | Porotce z banky odpustí chybějící funkci, ne rozpor mezi slajdem a tím, co vidí. | 45 min | Krab, JayJay |

Když zbude čas, nic dalšího do toku nepřidávat. Hlášení podvodu hlasem a skutečný hovor Lence zní lákavě, ale obojí
mění scénu B.

### Na slide „pilot / roadmapa“ (5)

1. **Data z banky místo demo dat:** dotaz na rizikový účet a shodu jména (Verification of Payee) přes rozhraní banky,
   historie plateb z účtu. Telefon se jen ptá.
2. **Podpis přes George Klíč** a předání platby do George. Iris zůstává „oči a hlas“, platební jádro je bankovní.
3. **Blízká osoba doopravdy:** souhlas klienta, upozornění do jejího telefonu, u vyšších částek druhé potvrzení.
4. **Pilot se SONS, 3 měsíce, 30–50 klientů**, také jen se sluchátky a telefonem. KPI: zastavené Kč, míra falešných
   poplachů, platby bez cizí pomoci, spokojenost.
5. **Provoz podle pravidel banky:** řeč a hlas v telefonu nebo u banky, posouzení GDPR (DPIA), dodavatelé podle DORA,
   audit toho, co klient slyšel. Přístupnost podle EAA jako měřitelný závazek.

## 5. Ověřit u mentorů ČS (než to půjde do slidů)

- Verification of Payee: týká se plateb v korunách? Jaké termíny platí pro českou banku?
- Existuje mezibankovní sdílení podvodných účtů a smí se výsledek ukázat klientovi před platbou?
- Umí George Klíč podepsat platbu připravenou jinou aplikací? Co na to SCA a svázání s částkou a příjemcem?
- EAA: co přesně musí banka u mobilní aplikace plnit a od kdy?
- Blízká osoba: jaký právní titul (souhlas, zmocnění) a co smí vidět?
- Jediné ověřené číslo o podvodech do úvodu (zdroj ČNB / ČBA / Policie ČR). `docs/zdroje.md` zatím neexistuje.
