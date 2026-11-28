# Otázky poroty – karta na pódium (so 28. 11.)

*Max. 2 věty, mluveně. Čísla jen se zdrojem (závorku neříkat nahlas). Eval vždy „syntetická data“.
Nikdy neříkat „0 Kč zaručeně“, „je to bezpečné“ ani komu účet patří. Když nevíme: „To ověří pilot.“*

## Koncept a UX (David Vobecký, interaction designer)

**1. Kde je to „za hranicemi obrazovky“, když varování vidím na telefonu?**
Rozhraní je jedno ťuknutí, hlas a otisk prstu – obrazovka jen zrcadlí, co Iris řekla, kvůli vám a kvůli projektoru. Zkuste si brýle nasadit: celou scénu s automatem projdete bez pohledu na telefon.

**2. Jak člověk pozná, co může říct a co Iris umí?**
Iris vždy končí jednoduchou otázkou typu „Zaplatit?“, stačí ano nebo ne, a nic přesného se učit nemusí – rozumí běžné řeči. Průvodce v aplikaci to naučí v pěti krátkých lekcích s cvičením a na „Co umíš?“ odpoví sama.

**3. Co když Iris nerozumí nebo člověk mlčí?**
Na „cože?“ zopakuje otázku, a když nerozumí, nabídne odpovědět tlačítky Ano a Ne v telefonu. Když neslyší nic, platbu zruší – ticho nikdy neznamená souhlas.

**4. Proč hlas, a ne obrazovka? Senioři mluvení s technikou nemají rádi.**
Pro slabozrakého je obrazovka překážka a hlas s jedním ťuknutím je nejkratší cesta – Iris mluví jen po ťuknutí, nikdy sama od sebe (kromě varování před podvodnou SMS). Kdo chce, má i velké písmo, vysoký kontrast, pomalejší řeč a vibrace.

**5. Proč Iris neřekne, komu účet patří?**
Protože to banka u cizího účtu neví jistě a falešná jistota je přesně to, co podvodník zneužije. Iris říká, co ví: platila jste mu už, je nahlášený, jméno nesedí, částka je neobvyklá – a rozhoduje vždy člověk.

**6. Nejsou varování příliš časté? Neodnaučí to babičku Iris poslouchat?**
Na syntetických datech falešně zastavila 5 % běžných plateb, 10 z 205, všechno řemeslníci (docs/eval.md). U známého příjemce jen potvrdí „platíte každý měsíc“ a u každého varování řekne proč.

**7. Proč „Platba odeslána“, a ne „Zaplaceno“?**
Banka platbu přijala, ale připsání příjemci trvá – Iris neslibuje víc, než ví. U platby přes Spořitelnu dodá „Najdete ji v Georgi“.

## Bezpečnost

**8. Opravdu 0 Kč? Kolik podvodů Iris zastaví?**
Na 75 nasimulovaných podvodech, syntetická data, Iris 45 zastavila a 30 varovala, bez varování neprošel žádný (docs/eval.md). Nula je cíl pro platbu podle podvrženého QR nebo dopisu, skutečné číslo změří pilot.

**9. Falešný bankéř do telefonu diktuje „řekněte ano“. Co pak?**
U nahlášeného účtu nebo nesedícího jména Iris platbu vůbec nenabídne, takže „ano“ nic neudělá, a nabídne zavolat blízké osobě. Hlas je jen záměr – podpis je vždy otisk prstu nad obrazovkou „Podepisujete … pro …“, to je dynamic linking podle PSD2.

**10. Pozná Iris můj hlas? Co když „ano“ řekne někdo jiný?**
Ne, hlas neověřuje – proto „ano“ nikdy nestačí a platbu podepisuje jen váš otisk prstu. Na hlučném místě nebo u cizího hlasu tak nejhorší možnost je, že se zeptá znovu.

**11. Co když se Iris splete a člověk kvůli ní zaplatí podvodníkovi?**
Iris platbu nikdy neschválí za člověka – jen přidá informaci, kterou má jen banka, a rozhodnutí i podpis zůstává klientovi jako dnes v Georgi. Bez Iris by tu informaci neměl vůbec.

**12. EU zavádí ověření příjemce. Co přidáváte?**
Ověření příjemce porovná jen jméno, zasáhne až ve formuláři a v Česku platí od července 2027 (ECB, docs/zdroje.md). Iris zasáhne dřív, u papíru, a přidá historii plateb, účty nahlášené jinými klienty, obvyklou částku a dvojí platbu.

## Data a soukromí

**13. Kam tečou data? Co jde do AI? Co vidí Meta?**
QR, kontrola příjemce i všechny věty běží v telefonu a fotka z brýlí jde jen do telefonu, jen po ťuknutí, a neukládá se. Do jazykového modelu jde jen text otázky, nikdy data z účtu – model určí záměr a čísla spočítá telefon (40 ze 40 testovacích otázek, docs/eval-otazky.md).

**14. Kamera na obličeji v bance – není to sledování?**
Iris fotí jen po ťuknutí a fotku po přečtení zahodí, nic se nenahrává. Kamera brýlí zůstává po ťuknutí pár minut připravená, aby byla rychlá, ale bez ťuknutí nevznikne žádná fotka.

## Realizovatelnost a byznys

**15. Brýle Meta má pár lidí. Není to gadget?**
Brýle jsou nejlepší okno, ne jediné: bez brýlí stačí ťuknout v aplikaci na „Podívat se“ a kamera telefonu sama vyfotí, jakmile uvidí QR kód. Primárně je to pro slabozraké, kteří potřebují volné ruce – podle SONS přes 87 tisíc lidí (ČSÚ 2007, docs/zdroje.md).

**16. Jak rychlé to je?**
Tón zazní hned po ťuknutí a otázka „Zaplatit?“ přijde zhruba za čtyři sekundy (Ray-Ban Meta + Pixel 10, Statistika zkoušek v aplikaci). Fotka z brýlí trvá podle světla do půl až čtyř sekund.

**17. Je to nový George?**
Ne, samostatná aplikace jen na hlas a ochranu u rozhodnutí – bez přehledu účtu a ručních plateb. Logo Spořitelny je koncept cílového stavu, ne její produkt.

**18. Co potřebujete od Spořitelny, aby to šlo do provozu?**
API historie plateb, sdílený seznam nahlášených účtů a podpis přes George Klíč – technicky už voláme sandbox ČS. Navrhujeme tříměsíční pilot s 30–50 slabozrakými klienty ve spolupráci se SONS.

**19. Kdo za to zaplatí?**
Pro banku je to levnější než náhrady za podvody a ztracená důvěra klientů – Iris je služba, ne produkt k prodeji. Brýle si klient pořizuje sám, a kdo je nemá, má telefon.

**20. Funguje to doopravdy, nebo je to maketa?**
Ťuknutí, fotka, hlas i otisk běží živě na skutečných brýlích, přihlášení do sandboxu ČS funguje a projekt má přes 380 automatických testů. Platí vždy demo banka, skutečné peníze se nikdy neposílají.

## Na co může porota narazit u tiskovin

**21. „V návodu je, že Iris řekne ‚Moment.‘ / ‚do 3 sekund převezme telefon‘ / tmavý režim.“**
Návod jsme tiskli před posledními úpravami – „Moment“ jsme vyměnili za krátký tón, protože slovo rušilo, a záloha telefonem dnes čeká, až QR kód opravdu uvidí. To je přesně ladění, které dělá pilot.

**22. „Návod je pro slabozraké, ale písmo je malé.“**
Pravda, tištěný návod je pro doprovod a pro vás – pro klienta je ten samý návod hlasem v aplikaci (průvodce a lekce), kde se dá zvětšit písmo. V produkci by šel ve zvětšeném a Braillově provedení.

**23. „Proč je u faktury Energie Plus účet z reálné banky?“** *(netvrdit, že je skutečný)*
Jsou to smyšlená demo čísla. Prosíme, neskenujte QR kódy z rekvizit vlastní bankovní aplikací.

## Další těžké otázky (vysoké riziko nahoře)

**24. S kolika skutečnými slabozrakými lidmi jste to testovali?** *(nebluffovat)*
Se slabozrakými klienty zatím ne – běží to na skutečných brýlích, ale zkoušeli jsme to sami. Proto navrhujeme tříměsíční pilot se SONS, který změří planá varování a kolik plateb zvládnou bez cizí pomoci.

**25. Bílý kůň: nový účet, jméno sedí, nikdo ho nenahlásil, babička je zmanipulovaná po telefonu.**
To ověření jména nechytí, říkáme otevřeně: Iris řekne, že tomu účtu nikdy neplatila, a bez otisku se nic nezaplatí – na syntetických datech 30 ze 75 podvodů skončilo jen varováním (docs/eval.md). Díru zavře skóre rizika příjemce od banky (stáří účtu, hlášení), to je první věc do pilotu.

**26. Neučíte babičku, že když Iris mlčí, je to bezpečné?**
Proto Iris nikdy neříká „je to bezpečné“, jen fakta – „tomuto účtu platíte každý měsíc“ nebo „jste mu ještě neplatila“. U SMS bez nálezu dodá „Přesto na odkazy ve zprávách raději neklikejte.“

**27. Senioři mají opotřebované otisky. Co když otisk nejde?**
Pak se platba prostě neprovede a dialog má tlačítko „Nezaplatit“ – náhradu PINem jsme v prototypu nestavěli. V provozu by podpis šel přes George Klíč, který náhradní cestu má.

**28. Kdo spravuje seznam nahlášených účtů? Co když někdo z pomsty nahlásí poctivého řemeslníka?**
V demu je seznam vymyšlený a nahlášení z aplikace zůstává v telefonu. V produkci o zastavení rozhoduje fraud monitoring banky, ne holé hlášení klienta, a telefon se banky jen zeptá na jeden účet – ano, nebo ne.

**29. Klientka varování uslyší a stejně zaplatí. Neodmítne jí pak banka náhradu?**
Iris pravidla náhrad nemění, jen klientovi dodá informaci, kterou banka má. Jak s tím naložit při reklamaci, musí stanovit compliance banky v pilotu – to si nevymýšlíme.

**30. Stavíte na Metě. Co když změní SDK nebo vás nepustí? A iPhone?**
Brýle jsou jeden kanál – stejný tok jede s kamerou telefonu. Jádro (QR, Strážce, věty) je čistý Kotlin bez Androidu, takže iPhone je práce na pilot, ne přestavba.

**31. Co bez signálu, třeba v podchodu u automatu?**
Přečtení QR, pravidla Strážce a všechny věty běží v telefonu, varování před nahlášeným účtem přijde i bez sítě. Online je jen rozpoznávání řeči (když není stažená čeština) a model pro nejasné otázky – a platbu stejně musí přijmout banka.

**32. Nevymyslí si jazykový model zůstatek? Co prompt injection v dopisu?**
Model nikdy neodpovídá klientovi: dostane jen vyslovenou otázku a vrátí jeden záměr z pevného seznamu, čísla spočítá telefon. Text z dopisu do modelu vůbec nejde a věta „je to bezpečné“ v Iris neexistuje.

**33. Říkáte, data zůstávají v telefonu – ale rozpoznávání řeči jde ke Googlu?**
Ano, bez stažené češtiny běží rozpoznávání řeči online u Googlu. Data z účtu nikam neodcházejí a v produkci by řeč běžela v telefonu nebo u banky.

**34. Proč banka? Be My Eyes nebo Seeing AI QR kód přečtou taky.**
Přečtou, co je na papíře – a to píše podvodník. Iris přidá, co ví jen banka: platila jste mu už, nahlásili ho jiní, je částka obvyklá – a platbu rovnou podepíše otiskem.

**35. Kdo babičce nastaví brýle, Meta AI a oprávnění?**
První spuštění udělá blízká osoba, jako u každé pomůcky – aplikace ji provede průvodcem. Registrace v Meta AI je mimo nás, proto v pilotu počítáme s pomocí SONS nebo Tyfloservisu, a bez brýlí stačí telefon.

**36. Rodinný dohled – neberete seniorce autonomii?**
Blízká osoba se dozví jen o zastavené podezřelé platbě a zavolat jí nabízí Iris – rozhoduje klientka. V provozu by se o dohledu rozhodovalo společně při nastavení a dá se vypnout.

**37. Spadá to pod AI Act? Kdo schvaluje model?**
O zastavení platby nerozhoduje model, ale pár pravidel vysvětlitelných jednou větou (nahlášený účet, nesedící jméno, neobvyklá částka, dvojí platba). Jazykový model jen zařadí otázku; právní zařazení necháváme na compliance banky v pilotu.

**38. Jak v pilotu poznáte planý poplach od podvodu?**
Dnes měříme zastavené platby a latenci; zpětnou vazbu „bylo to v pořádku / byl to podvod“ přidáme v pilotu a porovnáme s fraud daty banky. Čísla pak budou ze skutečného provozu, ne ze syntetické sady.

**39. Jde to s TalkBackem?**
Popisky a živé oblasti pro TalkBack v kódu jsou, celý průchod jsme ale neověřili – to je první kontrola. Hlavní ovládání je stejně hlas.

**40. Aplikace čte všechny SMS – projde to Google Play?**
Kontrola běží offline v telefonu, text neodchází ani do logu a u běžných zpráv Iris mlčí. Pro obchod je to otevřený bod – náhradou je podezřelou zprávu vyfotit nebo nasdílet do Iris.

---
**Před pitchem u stolu:** odebrat z hromádky interní taháky (rekvizity s. 5, kartičky s. 2, ukázka s. 5)
a na faktuře Energie Plus přeložit spodní šedý pruh, který prozrazuje pointu.
