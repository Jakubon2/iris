# Pitch – text řečníka (3:00)

Role: **Řečník** (mluví), **Marie** (člen týmu v brýlích, drží telefon), **Technik** (Mac, scrcpy na projektoru, slidy,
záložní video, skrytý ovladač).
Před nástupem: v aplikaci *Nastavení → Pro vývojáře → Připravit demo*, demo režim zapnutý, scrcpy běží, slidy na slidu 1.

**Jedno jméno: Iris** (ona – „Iris zastavila platbu“). Slovo „Strážce“ v pitchi nezazní.
Čísla jen z `docs/zdroje.md`. Evaluace vždy jako **„syntetická data“**.

| Čas | Slide | Kdo | Co se děje | Slov |
|---|---|---|---|---|
| 0:00–0:25 | 1 | Řečník | problém: číslo ČBA + Marie u automatu | ~60 |
| 0:25–0:55 | 2 | Marie | scéna A živě (zaplaceno) | ~15 + demo |
| 0:55–1:25 | 3 | Řečník | co je Iris, „a nejen QR“, latence | ~75 |
| 1:25–2:25 | 4 | porotce + Marie | scéna B živě (zastaveno) | ~25 + demo |
| 2:25–3:00 | 5 | Řečník | syntetická evaluace, pilot, co banka získá, závěr | ~85 |

## 0:00–0:25 · Problém (slide 1)
**Řečník:**
„Za rok 2024 napadli podvodníci v Česku osmdesát sedm tisíc klientů bank a vzali jim skoro miliardu a půl korun.
To jsou čísla České bankovní asociace. A patří sem i platby, které klient zadal sám – protože ho někdo zmanipuloval.
Tohle je paní Marie. Šedesát šest let, špatně vidí. Stojí u parkovacího automatu a přes pravý QR kód někdo nalepil svůj.
Bankovní aplikace ji chrání skvěle – ale jen uvnitř aplikace. Rozhodnutí o penězích padá venku, u papíru. Tam banka nevidí.“

*(Zdroj na slidu: ČBA 2024 – 87 407 napadených klientů, škoda 1,39 mld. Kč. „Skoro miliardu a půl“ = 1,39 mld.)*

## 0:25–0:55 · Scéna A živě (slide 2, projektor přepnout na telefon)
**Technik:** přepne projektor na zrcadlení telefonu (scrcpy, demo režim s titulky).
**Marie:** ťukne na brýle, podívá se na složenku (rekvizity, strana 1).
Iris (porota čte titulky a slyší zvuk): „Platba tisíc dvě stě čtyřicet devět korun pro O2. Tomuto účtu platíte každý měsíc. Zaplatit?“
**Marie:** „Ano.“ → telefon: „Podepisujete … pro O2“ → přiloží prst → Iris: „Platba odeslána.“ → zelený pruh **PLATBA ODESLÁNA**.
**Řečník:** „Žádný formulář. Žádný IBAN. Žádná obrazovka.“

## 0:55–1:25 · Co je Iris (slide 3)
**Řečník:**
„Iris, concept for Česká spořitelna – značku jsme si půjčili, abyste viděli cílový stav.
Jedno ťuknutí: brýle vyfotí, co vidíte, a Iris to porovná s vaší historií plateb a s účty, které nahlásili jiní klienti.
A nejen QR. Když faktura tvrdí Energie Plus, ale účet patří někomu jinému, Iris platbu zastaví – a nikdy neřekne, komu účet patří.
Pozná podvodný odkaz v SMS. A zeptat se jí můžete jen na peníze.
Od ťuknutí k prvnímu slovu čtvrt sekundy, k otázce ‚Zaplatit?‘ asi čtyři sekundy. Na skutečných brýlích.“

## 1:25–2:25 · Scéna B s porotcem (slide 4, projektor na telefon)
**Řečník** (podává brýle porotci): „Zkuste to sami. Nasaďte si brýle, podívejte se na tenhle parkovací automat a ťukněte sem na stranu. Nemusíte nic říkat.“
(Alternativa: porotce si vybere jednu ze tří kartiček – `print/karticky-porota.pdf`.)
Porotce ťukne. Varovný tón. Iris pomalu: „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný.
Doporučuji neplatit. Chcete zavolat Lence?“ Na telefonu **Neplaťte**, na projektoru červený pruh **PLATBA ZASTAVENA**.
**Řečník:** *(2 sekundy ticho – nechat dopadnout.)* „Tohle bankovní aplikace nikdy neuvidí. Iris ano.“

## 2:25–3:00 · Evaluace, pilot, hodnota (slide 5)
**Řečník:**
„Na sedmdesáti pěti podvodech, které jsme nasimulovali – jsou to syntetická data – Iris čtyřicet pět zastavila a u zbytku varovala.
Žádný neprošel bez varování. Falešně zastavila pět procent běžných plateb, hlavně řemeslníky s obchodním názvem.
Skutečná čísla změří pilot: tři měsíce, třicet až padesát slabozrakých klientů se Sjednocenou organizací nevidomých a slabozrakých.
Banka získá méně ztrát z podvodů, přístupnost podle European Accessibility Act – a hlavně bude u rozhodnutí, ne až u výpisu. Do provozu s vámi: data z banky, podpis přes George Klíč a upozornění blízké osobě.
Za hranicemi obrazovek a formulářů: banka, která se dívá s vámi.“
*(Konec. Po vrcholu už žádné další slidy. Co potřebujeme od ČS – API historie plateb, sdílený seznam nahlášených účtů,
podpis přes George Klíč – visí na slidu, nečíst.)*

## Záchranné věty
- **Hlas nerozumí „ano“:** Technik podrží levý horní roh / hlasitost nahoru. Řečník: „V hluku sálu se rozhodne tlačítko – stejně jako u vás doma.“
- **Brýle nevyfotí:** aplikace po 3 s vyfotí telefonem. Řečník: „Když brýle nejsou po ruce, stačí kamera telefonu – Iris je stejná.“
- **Nic se nestane do 10 s:** Technik pustí záložní video. Řečník bez omluvy: „Takhle to vypadalo dnes ráno.“
- **Porotce brýle odmítne:** scénu B udělá Marie.
- **Bluetooth / síť padne:** QR, Iris, čeština i otisk běží offline; jinak video.
- **Došel čas (2:50 a nejsme v závěru):** říct jen poslední větu.

## Otázky poroty – odpovědi (max. 2 věty)
1. **Je to nová aplikace?** – Ano, samostatná aplikace Iris, v cílovém stavu od Spořitelny a napojená na váš účet. Není to nový George – nemá přehled účtu ani ruční platby, jen hlas a ochranu u rozhodnutí.
2. **Proč máte logo Spořitelny?** – Je to Iris, concept for Česká spořitelna, ne produkt Spořitelny. Značku jsme si půjčili, abyste viděli cílový stav.
3. **Kdo má brýle Meta?** – Brýle jsou jeden kanál. Stejný tok běží se sluchátky a kamerou telefonu; nevidomí a slabozrací brýle Meta s asistenčními aplikacemi už reálně používají.
4. **Kam tečou data? Co jde do AI?** – Do jazykového modelu jde jen text otázky, nikdy data účtu – model z ní udělá záměr a čísla spočítá telefon. QR, kontrola příjemce i hlasové věty běží v telefonu; Meta dostane jen fotku papíru na pokyn.
5. **Jak je to s SCA / PSD2? Co když „ano“ řekne někdo jiný?** – Hlas je jen záměr. Podpis je otisk prstu až poté, co telefon přečte a ukáže, komu a kolik platíte („Podepisujete … pro …“) – to je dynamic linking; v produkci přes George Klíč.
6. **Odkud víte, že je účet podvodný?** – Z vaší historie plateb a ze seznamu účtů, které nahlásili jiní klienti – ten má jen banka. Iris nikdy netvrdí, komu účet patří; říká jen to, co banka opravdu ví.
7. **Falešné poplachy?** – Na syntetických datech 5 % běžných plateb, všechno řemeslníci, kteří do QR píšou obchodní název a účet mají na své jméno. U nich můžeme jen varovat místo zastavení; skutečnou míru změří pilot jako hlavní KPI.
8. **Co bílý kůň?** – Když podvodník uvede skutečné jméno majitele účtu, ověření jména ho nechytí. Tam pomáhá jen sdílený seznam nahlášených účtů – proto ho od banky potřebujeme.
9. **EU zavádí ověření příjemce. Proč Iris?** – Ověření příjemce porovná jen jméno a v zemích mimo eurozónu platí až od července 2027. Iris k tomu přidá historii klienta a nahlášené účty – a řekne to nahlas, ještě než začnete platbu vyplňovat.
10. **Jak rychlé to je?** – Na Ray-Ban Meta a Pixelu 10: ťuknutí → první slovo asi 0,25 s, ťuknutí → otázka „Zaplatit?“ asi 4,3 s.
11. **Co když nejde internet?** – QR, kontrola příjemce, čeština i otisk fungují offline; síť je potřeba pro skutečnou platbu a pro otázky mimo pravidla.
12. **Kolik lidí to potřebuje?** – Podle SONS přes 87 tisíc nevidomých a slabozrakých (ČSÚ 2007); a podvody se týkají všech – za rok 2024 ČBA eviduje 87 407 napadených klientů.
13. **Proč by to Meta/Google nedělali sami?** – Nemají historii plateb ani seznam nahlášených účtů – to má jen banka.

## Tři věty zpaměti
1. „Bankovní aplikace chrání skvěle – ale jen uvnitř aplikace. Rozhodnutí o penězích padá venku, u papíru. Tam banka nevidí.“
2. „Iris, concept for Česká spořitelna – značku jsme si půjčili, abyste viděli cílový stav.“
3. „Za hranicemi obrazovek a formulářů: banka, která se dívá s vámi.“
