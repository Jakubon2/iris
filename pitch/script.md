# Pitch – text řečníka (3:00)

Role: **Řečník** (mluví), **Marie** (člen týmu v brýlích, drží telefon), **Technik** (Mac, scrcpy na projektoru, slidy, záložní video, skrytý ovladač).
Před nástupem: v aplikaci *Nastavení → Pro vývojáře → Připravit demo*, demo režim zapnutý, scrcpy běží, slidy na slidu 1.

| Čas | Slide | Kdo | Co se děje |
|---|---|---|---|
| 0:00 | 1 | Řečník | úvod |
| 0:20 | 2 | Marie | scéna A živě |
| 1:00 | 3 | Řečník | jak to funguje |
| 1:20 | 4 | porotce + Marie | scéna B živě |
| 2:30 | 5 | Řečník | pilot a závěr |

## 0:00–0:20 · Úvod (slide 1)
**Řečník:**
„Paní Marie je šedesát šest a špatně vidí. Stojí u parkovacího automatu a na něm je QR kód. Neví, že přes ten pravý někdo nalepil svůj.
[DOPLNIT ověřené číslo + zdroj ČNB/ČBA/Policie ČR – jinak tuto větu vynechat.]
Bankovní aplikace ji chrání skvěle – ale jen uvnitř aplikace. Peníze se rozhodují venku. My jsme banku vzali s sebou.“

## 0:20–1:00 · Scéna A živě (slide 2, projektor přepnout na telefon)
**Technik:** přepne projektor na zrcadlení telefonu (scrcpy, demo režim s titulky).
**Marie:** ťukne na brýle, podívá se na složenku (rekvizity, strana 1).
Brýle (porota čte titulky a slyší zvuk): „Platba tisíc dvě stě čtyřicet devět korun pro O2. Tomuto účtu platíte každý měsíc. Zaplatit?“
**Marie:** „Ano.“ → přiloží prst k telefonu → zelený pruh **ZAPLACENO**.
**Řečník:** „Žádný formulář. Žádný IBAN. Žádná obrazovka.“

## 1:00–1:20 · Jak to funguje (slide 3)
**Řečník:**
„Jedno ťuknutí. Brýle vyfotí, co vidíte, telefon přečte QR kód – a Strážce ho porovná s vaší historií plateb a se seznamem účtů, které nahlásili jiní klienti. Hlas je jen záměr, podpis je otisk prstu s částkou na displeji. Všechno běží v telefonu. Banka je v demu falešná – brýle i Strážce jsou skutečné. Od ťuknutí k otázce: [DOPLNIT ze Statistiky zkoušek].“

## 1:20–2:30 · Scéna B s porotcem (slide 4, projektor na telefon)
**Řečník** (podává brýle porotci): „Zkuste to sami. Nasaďte si brýle, podívejte se na tenhle parkovací automat a ťukněte sem na stranu. Nemusíte nic říkat.“
(Alternativa: porotce si vybere jednu ze tří kartiček – `print/karticky-porota.pdf`.)
Porotce ťukne. Varovný tón. Brýle pomalu: „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit.“ Červený pruh **PLATBA ZASTAVENA**.
**Řečník:** *(2 sekundy ticho – nechat dopadnout.)* „Tohle aplikace nikdy neuvidí. Brýle ano.“

## 2:30–3:00 · Pilot a závěr (slide 5)
**Řečník:**
„Navrhujeme pilot: tři měsíce, třicet až padesát slabozrakých klientů, se Sjednocenou organizací nevidomých a slabozrakých. Měříme zastavené rizikové platby, falešné poplachy a platby bez pomoci druhé osoby. Do provozu s vámi: data z banky – rizikové účty, ověření jména příjemce a historie plateb –, podpis přes George Klíč, upozornění do telefonu blízké osoby a provoz podle pravidel banky.
Za hranicemi obrazovek a formulářů: banka, která se dívá s vámi.“
*(Konec. Po vrcholu už žádné další slidy.)*

## Záchranné věty
- **Hlas nerozumí „ano“:** Technik podrží levý horní roh / hlasitost nahoru. Řečník: „V hluku sálu se rozhodne tlačítko – stejně jako u vás doma.“
- **Brýle nevyfotí:** aplikace po 3 s vyfotí telefonem. Řečník: „Když brýle nejsou po ruce, stačí kamera telefonu – Strážce je stejný.“
- **Nic se nestane do 10 s:** Technik pustí záložní video. Řečník bez omluvy: „Takhle to vypadalo dnes ráno.“
- **Porotce brýle odmítne:** scénu B udělá Marie.
- **Bluetooth / síť padne:** vše podstatné běží offline; jinak video.

## 10 nejpravděpodobnějších otázek poroty
1. **Kdo má brýle Meta?** – Strážce je služba banky; stejný tok běží se sluchátky a kamerou telefonu.
2. **Kam tečou data?** – Nikam: QR, Strážce i hlas běží v telefonu, Meta dostane jen fotku papíru na pokyn.
3. **Co když „ano“ řekne někdo jiný?** – Hlas je záměr, podpis je otisk s částkou na displeji; v produkci George Klíč.
4. **Odkud víte, že je účet podvodný?** – Z historie klienta a seznamu účtů nahlášených jinými klienty, který banka má.
5. **Falešné poplachy?** – Strážce neblokuje, říká fakta; nenabídne platbu jen u nahlášeného účtu a rozhoduje klient.
6. **Proč by to banka chtěla?** – Méně podvodů a reklamací, splněný European Accessibility Act, banka u rozhodnutí.
7. **Bude to nová aplikace?** – Ne, je to funkce bankovní aplikace, která se zapne s připojenými brýlemi nebo sluchátky.
8. **Jak rychlé to je?** – [DOPLNIT ze Statistiky zkoušek] od ťuknutí k otázce, měřeno na skutečném hardwaru.
9. **Co když nejde internet?** – QR, Strážce, čeština i otisk fungují offline; síť je potřeba jen pro skutečnou platbu.
10. **Proč by to Meta/Google nedělali sami?** – Nemají historii plateb ani seznam nahlášených účtů – to má jen banka.
