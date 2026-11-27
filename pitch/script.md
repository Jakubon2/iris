# Pitch Iris v2 – text řečníka a scénář videa

*Podle Davidova zadání (`docs/pitch-v2/puvodni-zadani.md`) a návrhu týmu (`docs/superpowers/specs/2026-11-27-pitch-v2-design.md`).
Video sekundu po sekundě pro Higgsfield: `docs/pitch-v2/video-higgsfield.md`.*

**Cíl 2:25 na pódiu, 35 s rezerva.** Živé demo až po pitchi. Mluví jeden řečník, technik kliká a pouští video.
Repliky řečníka jsou v uvozovkách, pokyny kurzívou.
Promítá se z HTML v Chromu (video + 3D brýle), záloha PDF + video v QuickTime.

| Čas | Slide | Co |
|---|---|---|
| 0:00–0:13 | 1 · 2,2 miliardy | číslo, jedna myšlenka |
| 0:13–0:47 | 2 · video | Marie, e-mail s QR, ťuknutí, Iris zastaví (řečník mlčí) |
| 0:47–1:47 | 3 · 3D brýle + 4 funkce | 4 kliky, ~15 s každý |
| 1:47–2:07 | 4 · Proč Spořitelna | 3 kliky, řádek po řádku |
| 2:07–2:15 | 5 · 0 Kč | na „Díky Iris“ klik |
| 2:15–2:25 | 6 · logo + brýle | pozvánka. **Konec.** |
| otázky | 7 · technika, 8 · zdroje | jen visí, nekomentuje se |

---

## Slide 1 · 0:00–0:13 · Číslo

*(Na slidu: **2,2 miliardy Kč** · „Tolik vzali podvodníci klientům českých bank za prvních devět měsíců roku 2026.“ · drobně „Česká bankovní asociace (2026), citováno v Budín (2026)“)*

*(2 s ticho, pak klidně)*
„Dvě celé dvě miliardy korun. Tolik letos za devět měsíců vzali podvodníci klientům českých bank.
V průměru skoro třicet tisíc na každého, kdo naletěl.
Podvodníci už nehackují banku. Přesvědčí člověka.“ *(klik → video)*

**Na čem nás nesmí nachytat** (zdroje v `docs/zdroje.md`):
- Je to **leden–září 2026**, ne „ročně“. (Starší 1,9 mld bylo za leden–červenec – nepoužívat.)
- **2,2 mld není číslo toho, co Iris řeší.** Je to součet všech podvodů. Podle dat ČBA za 1. čtvrtletí 2026
  připadá 48 % hodnoty na investiční a kryptopodvody a 39 % na vishing (falešný bankéř po telefonu) (ČTK, 2026).
  Na podvržené faktury, QR a falešné odkazy tak zbývá menší část, kterou nikdo zvlášť nezveřejňuje.
  Proto číslo nezmenšujeme a netvrdíme, že Iris zachrání 2,2 mld. Je to velikost problému. Na dotaz viz otázka 1.
- Netvrdit, že nejvíc škod mají senioři – podle ČBA jsou nejvíc zasažení lidé 18–34 let.
  Marie je naše persona, ne statistika.

## Slide 2 · 0:13–0:47 · Video (34 s)

Řečník mlčí, video běží samo. **Bez vypravěče:** mluví jen Iris (hlas ze skutečné aplikace, AI hlas),
příběh nesou titulky. V rohu štítek „Ilustrační video“. Prompty pro Higgsfield: `docs/pitch-v2/video-higgsfield.md`
(VO z něj vypustit, nahradit titulky níže).

| Čas | Obraz | Zvuk / titulek |
|---|---|---|
| 0:00 | Marie (66) u kuchyňského stolu, telefon těsně u obličeje, mžourá | *Titulek:* Paní Marie, 66 let. Špatně vidí. |
| 0:05 | detail telefonu: e-mail „Energie Praha – nedoplatek za elektřinu“ s QR | *Titulek:* Přišel jí e-mail s QR kódem. Není si jistá. |
| 0:09 | nasadí brýle, prst ťukne na nožičku | *Titulek:* Iris. Stačí jedno ťuknutí. · tón Iris |
| 0:12 | **pohled z očí:** QR v telefonu, rozmazaný střed (slabý zrak) | tón „mám to“, varovný tón · **Iris (pomalu):** „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit. Chcete zavolat Lence?“ |
| 0:26 | Marie zavrtí hlavou, sklopí telefon | Marie: „Ne.“ · **Iris:** „Dobře. Nic jsem nezaplatila.“ |
| 0:30 | obrazovka aplikace „Platbu jsem zastavila“ → Aktivita „Zastaveno · nahlášený účet“ | – |
| 0:32 | Marie odloží telefon, napije se čaje, lehký úsměv → prolnutí do grafitové | – |

**K rozhodnutí:** má Marie říct „Ne.“ nahlas? Aplikace potřebuje odpověď hlasem. Když má mluvit opravdu jen Iris,
Marie jen zavrtí hlavou a titulek „Marie: Ne.“ zůstane bez zvuku.

**Proč jiné věty Iris než v Davidově zadání:** porotci si po pitchi brýle zkusí, takže video říká **přesně to,
co řekne aplikace**. Iris se u nahlášeného účtu nikdy neptá „Chcete platbu odeslat?“ – platbu vůbec nenabídne
a nabídne zavolat blízké osobě. „Platba byla zamítnuta“ je v aplikaci „Nic jsem nezaplatila“ + obrazovka „Platbu jsem zastavila“.

**Pojistka:** video není do 01:00 → slide 2 = tři statické obrázky a řečník to odvypráví živě.

## Slide 3 · 0:47–1:47 · Co Iris umí (3D brýle + 4 funkce)

*(Vlevo 3D brýle, vpravo 4 řádky, vše šedé. Každý klik pootočí brýle a zabarví další řádek.)*

„Tohle byla Iris. Strážce plateb od Spořitelny. Bydlí v brýlích a stačí na ni jedno ťuknutí.“

1. *(klik)* **Ověří příjemce.**
   „Podívá se s vámi na QR kód nebo fakturu a porovná účet s vaší historií plateb. Buď řekne: ‚Tomuto účtu
   platíte každý měsíc.‘ Nebo: ‚Tomuhle jste nikdy neplatila a jiní ho nahlásili.‘“
2. *(klik)* **Pozná, že jméno nesedí.**
   „Jméno na faktuře napíše kdokoli. Iris ho porovná se jménem majitele účtu, které zná banka.
   A zastaví i podvodný účet, který ještě nikdo nenahlásil.“
3. *(klik)* **Odhalí falešnou zprávu.**
   „Přečte vám SMS nebo dopis a pozná podvodný odkaz: ‚Tohle není adresa Spořitelny. Na odkaz neklikejte.‘
   A nikdy neřekne ‚je to bezpečné‘. Řekne jen, co našla.“
4. *(klik)* **Odpoví na otázky o penězích.**
   „‚Kolik jsem minulý měsíc utratila za jídlo?‘ Odpověď spočítá telefon z vašich dat. Umělá inteligence jen
   pochopí otázku, vaše čísla nikdy neuvidí. A na svíčkovou vám neporadí.“ *(chvilka na smích)*
   „A každou platbu podepíšete otiskem prstu.“

**Pravidlo:** řádek zůstane jen tehdy, když funkce na checkpointu 01:30 projde na brýlích. Co neprojde, ze slidu
i z textu vypadne (3 kliky místo 4). Nic neslibovat „v pilotu“.

## Slide 4 · 1:47–2:07 · Proč Spořitelna

*(Každý řádek naskočí na klik, předchozí zešedne.)*

„Meta má brýle.“ *(klik)*
„Google má telefon.“ *(klik)*
„Ale komu paní Marie platí každý měsíc, které účty nahlásili jiní klienti a jestli jméno sedí s účtem –
to ví jen Spořitelna.“ *(pauza 1 s)*
„Tohle Meta ani Google nezkopírují. Všechny banky dnes chrání klienta v aplikaci.
Otázka je, která ho jako první ochrání i venku.“

**Nikdy neříkat** „jsme první na světě / v Česku“ (neověřené) ani že kontrola jména je náš vynález (zavádí ji EU).

## Slide 5 · 2:07–2:15 · 0 Kč

*(Stejná tmavá šablona jako slide 1: **0 Kč**.)*

*(pomalu)* „Nula korun. Tolik dnes ztratila paní Marie.“ *(nádech)* „Díky Iris.“ *(na „Díky Iris“ klik)*

## Slide 6 · 2:15–2:25 · Logo + brýle

„Iris by Česká spořitelna. Brýle máme tady – po pitchi si to vyzkoušejte sami.“ *(Konec. Dál neklikat.)*

## Slide 7 · technika (během otázek)

Jen visí, nekomentuje se. Technik přepne projektor na zrcadlení telefonu (scrcpy, demo režim s titulky),
porotce si nasadí brýle a sál vidí i slyší, co mu Iris řekne. Před nástupem „Připravit demo“ (`docs/DEMO.md`).
Na stole: kartičky (O2, řemeslník, nahlášený QR), e-mail s QR na telefonu (jako ve videu), faktura FAKE_ENERGY, falešná SMS.

---

## Záchranné věty

- **Video se nespustí do 5 s:** „Ukážu vám to rovnou.“ → statické obrázky, řečník odvypráví slide 2 živě.
- **3D model se netočí:** klikat dál, řádky se zabarvují i bez modelu. Nic nekomentovat.
- **Jsme přes čas:** zkrátit slide 3 (bod 4 bez svíčkové), slide 4 bez věty „Tohle Meta ani Google nezkopírují“.
- **Porotce brýle po pitchi odmítne:** ukáže Poppy jako Marie.
- **Hlas v sále nerozumí „ano“/„ne“:** technik odpoví skrytým ovladačem (hlasitost nahoru/dolů v demo režimu).

## Otázky poroty – odpovědi

1. **Kolik z 2,2 miliardy byste zachytili?** – „Rozpad podle typu podvodu ČBA nezveřejňuje. Přesně to změří pilot:
   kolik rizikových plateb Iris zastavila a kolik bylo falešných poplachů.“
2. **LLM a bankovní tajemství?** – „Do jazykového modelu jde jen text otázky, nikdy zůstatek, pohyby ani číslo účtu.
   Model jen pozná, na co se ptáte, čísla spočítá telefon. QR, kontrola účtu i podvodné odkazy běží v telefonu bez AI.“
3. **Odkud banka zná jméno k účtu?** – „Majitele účtu banka zná. EU zavádí ověření jména příjemce, pro eura je
   povinné od 9. 7. 2027 a některé české banky ho zapínají i pro koruny. Iris tu kontrolu přinese k papíru a e-mailu,
   dřív než klient cokoli vyplní. Při neshodě nikdy neřekne, komu účet patří.“ *(Rozsah pro koruny ověřit u mentorů ČS.)*
4. **Falešné poplachy?** – „Na sadě, kterou jsme si sami nasimulovali, Iris zastavila 45 ze 75 podvodů, u zbytku
   varovala, žádný neprošel bez varování. Falešně zastavila 5 % běžných plateb, všechno řemeslníky s obchodním názvem.
   Jsou to syntetická data, skutečná čísla změří pilot.“ *(Vždy říct „syntetická data“.)*
5. **Co když „ano“ řekne někdo jiný?** – „Hlas je jen záměr. Podpis je otisk prstu s částkou na displeji telefonu.
   V produkci by to šlo přes George Klíč.“
6. **Proč brýle Meta?** – „Banka nestaví na Metě. Iris je služba Spořitelny, brýle jsou jeden kanál. Funguje i se
   sluchátky a kamerou telefonu. Brýle Meta už dnes používají nevidomí a slabozrací.“
7. **Bude to nová aplikace?** – „Ano, samostatná aplikace Iris od Spořitelny, napojená na váš účet.“
8. **Bylo to video skutečné?** – „Je ilustrační. Hlas a obrazovka jsou ze skutečné aplikace. Brýle máme tady, zkuste to.“
9. **Proč e-mail – to přece banka vidí?** – „Nevidí. E-mail, papír, parkovací automat – všechno je mimo bankovní aplikaci.“
10. **Jak rychlé to je?** – „Od ťuknutí k prvnímu slovu asi 1,3 sekundy, k otázce ‚Zaplatit?‘ tři až sedm sekund,
    měřeno na skutečných brýlích.“
11. **Co dál?** – „Pilot: tři měsíce, padesát slabozrakých klientů se Sjednocenou organizací nevidomých a slabozrakých.
    Od Spořitelny potřebujeme historii plateb, seznam nahlášených účtů a ověření jména.“
