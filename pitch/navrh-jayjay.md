# Návrh změn pitche pro Kraba (od JayJaye)

*Jen návrh. `pitch/script.md` a slidy jsou Krabovy, nic jsem v nich neměnil. Věty jsou připravené k vyslovení,
u každé je uvedený slide a čas. Celek musí vyjít na 3:00, škrty jsou vždy uvedené u přídavku.*

## 1. Kde jsme proti zadání poroty

| Zadání / kritérium | Kde to máme | Mezera → návrh |
|---|---|---|
| **D1 Problem framing** | slide 1, Marie u automatu | chybí ověřené číslo (bod 7), „předvídání potřeb“ zaznívá jen nepřímo → bod 4 |
| **D2 Concept** | slide 3 „Jak to funguje“ | koncept zní jako „Strážce“, ne Iris; chybí nové funkce → body 2 a 3 |
| **D3 Experience design** | scény A a B živě | žádný storyboard ani tok na slidu, porota dostane jen demo → bod 8 |
| **D4 Prototype** | živě na brýlích a Pixelu, ČS sandbox | chybí čísla, že to opravdu funguje → body 5 a 6 |
| K1 Hodnota a porozumění problému | persona Marie, podvržený QR | + jedno číslo se zdrojem, + „nejen QR“ (SMS, falešná firma) |
| K2 Originalita a vize | banka mimo obrazovku, brýle | dobré; roadmapa (slide 13) jen v Q&A, nepřidávat |
| K3 Kvalita UX | scény, otisk, „nemusíte nic říkat“ | UX principy nejsou vidět → storyboard s cestou ven (bod 8) |
| K4 Proveditelnost a relevance | slidy 8–11 (jen Q&A) | do hlavního pitche jedna věta s latencí a evaluací |
| K5 Prezentace | porotce v brýlích, ticho po varování | dobré; hlídat 3:00 a nemíchat jména Iris/Strážce |

Oblasti organizátorů, které trefujeme: správné rozhodnutí ve správný okamžik (scéna B), pomoc v nejistotě
(varování a „zavolat Lence“), předvídání (bod 4), méně kognitivní zátěže (žádný IBAN), banka mimo obrazovky (brýle).

## 2. „Strážce“ → „Iris“ a rozpory se samostatnou aplikací

**Pravidlo:** v mluveném textu jen „Iris“ (ona: „Iris zastavila platbu“). Slovo Strážce úplně vypustit,
porota si nemá pamatovat dvě jména. Týká se script.md (1:00–1:20, záchranná věta „Strážce je stejný“,
odpovědi 1, 4, 5) a slidů 3, 6, 7, 8, 9, 13.

Podle spec §13 slidy odporují tomu, že Iris je samostatná aplikace:

- **Slide 7, bod 03** („Strážce patří do bankovní aplikace“) → **„Banka nestaví na Metě. Iris je aplikace Spořitelny,
  brýle jsou jen jeden kanál.“**
- **Slide 12** („V produkci to není nová aplikace“) → nadpis **„Samostatná aplikace od Spořitelny“**, text
  **„Iris je samostatná aplikace České spořitelny, napojená na váš účet. Funguje s brýlemi, se sluchátky i jen s telefonem.“**
  Odpověď č. 7 v script.md podle GAMEPLAN: **„Ano, samostatná aplikace Iris od Spořitelny, napojená na váš účet.“**

Další rozpory, které jsem našel:

- **Slide 8:** „Jméno příjemce z QR banka neověřuje – a Strážce to tak i říká.“ Teď už ho ověřujeme. Návrh:
  **„Jméno z QR Iris porovná s údaji banky. Když nesedí, platbu nenabídne. Komu účet patří, nikdy neřekne.“**
- **Slide 6:** „žádné LLM“ už neplatí (asistent). Návrh: **„Do jazykového modelu jde jen text otázky, nikdy data účtu.
  Čísla počítá telefon.“** Stejně upravit odpověď č. 2 „Kam tečou data?“.

## 3. Nové funkce v jedné větě (slide 3, 1:00–1:20)

> **„A nejen QR kódy. Když faktura tvrdí Energie Plus, ale účet patří někomu jinému, Iris platbu zastaví – a nikdy
> neřekne, komu účet patří. Pozná podvodný odkaz v SMS nebo dopisu. A zeptat se jí můžete jen na peníze.“**

(~10 s.) **Škrt:** z 1:00–1:20 vypustit „Hlas je jen záměr, podpis je otisk prstu s částkou na displeji. Všechno běží
v telefonu. Banka je v demu falešná…“. Podpis i soukromí zůstávají na slidech 6 a 8 pro Q&A.
*(Ověřit, že „Energie Plus s.r.o.“ není skutečná firma – spec §13.)*

## 4. Předvídání potřeb (slide 3, hned za bod 3)

> **„Iris se ozve i sama, než se zeptáte: ráno řekne, co vás dnes čeká, upozorní na neobvykle vysokou částku
> a na fakturu, kterou už jste zaplatila.“**

(~7 s.) **Škrt:** ve větě o tom, jak to funguje, nechat jen „Jedno ťuknutí. Brýle vyfotí, co vidíte, a Iris to porovná
s vaší historií plateb a s účty, které nahlásili jiní klienti.“ Zbytek vypustit.

## 5. Čísla z evaluace – poctivě jako syntetická data (slide 5, 2:30)

> **„Na sedmdesáti pěti podvodech, které jsme si sami nasimulovali, Iris čtyřicet pět zastavila a u zbytku varovala.
> Žádný neprošel bez varování. Falešně zastavila pět procent běžných plateb, všechno řemeslníky s obchodním názvem.
> Přesně to chceme změřit v pilotu na skutečných datech.“**

(~12 s.) **Škrt:** na slidu 5 nečíst seznam „Měříme…“ (zůstává na slidu), říct jen „Navrhujeme pilot: tři měsíce,
třicet až padesát slabozrakých klientů se SONS. Od Spořitelny potřebujeme API historie plateb, sdílený seznam
nahlášených účtů a podpis přes George Klíč.“
Na Q&A: „Bílého koně, který uvede skutečné jméno majitele, ověření jména nechytí – tam pomáhá jen seznam nahlášených účtů.“
Vždy říkat **„syntetická data“**, nikdy „úspěšnost 60 %“ bez kontextu.

## 6. Latence (slide 3 a 11, místo `[DOPLNIT ze Statistiky zkoušek]`)

> **„Od ťuknutí k prvnímu slovu uběhne asi jedna a čtvrt sekundy, k otázce ‚Zaplatit?‘ tři až sedm sekund. Měřeno
> na skutečných brýlích.“**

Na slide 3: **„Ťuknutí → první slovo ~1,3 s · → otázka 3,3–7,2 s (Ray-Ban Meta + Pixel 10)“**. Na slidu 11 stejná čísla
a úspěšnost ze *Statistiky zkoušek* po posledním průchodu (vyčte technik v aplikaci, Pro vývojáře). Mluvenou větu
vkládat jen tehdy, když zbude čas – jinak stačí slide.

## 7. Zástupné texty `[DOPLNIT …]`

**Žádné číslo jsem nevymýšlel. Každé musí Krab ověřit a zapsat do `docs/zdroje.md` s odkazem, jinak větu vynechat.**

| Kde | Co tam patří | Kde hledat (OVĚŘIT) |
|---|---|---|
| slide 1, script 0:00 | počet nebo škoda podvodů s QR / falešnou SMS, ideálně u seniorů | **Policie ČR**: roční *Zpráva o situaci v oblasti vnitřní bezpečnosti a veřejného pořádku* (kybernetická kriminalita, podvody); **ČBA**: tiskové zprávy a kampaně o podvodech na klienty bank (roční škody); **ČNB**: statistiky podvodných platebních transakcí (hlášení podle PSD2) |
| slide 10 | ztráty bank a klientů z podvodů a sociálního inženýrství | **ČNB** (statistika podvodů v platebním styku), **ČBA** (souhrn škod za rok), EU: společná zpráva **EBA a ECB** o podvodech v platebním styku |
| slide 3, script 1:00 | latence | hotovo, bod 6 (vlastní měření) |
| slide 11 | úspěšnost a latence | bod 6 + Statistika zkoušek v aplikaci |
| BRIEF §6 (Q&A) | počet slabozrakých v ČR | **SONS** (Sjednocená organizace nevidomých a slabozrakých), ČSÚ |

Mentorů ČS se zeptat na vlastní čísla o quishingu. Použít je jen se souhlasem a s uvedením „data ČS“.

## 8. Experience design – storyboard scény B (jeden slide, nebo slide 4 místo šipek)

Nadpis: **„Rozhodnutí ve chvíli pohledu“**. Pět políček zleva doprava, pod každým jeden řádek:

1. **Situace** – Marie u parkovacího automatu. Přes pravý QR je nalepený cizí. *Nic nepozná, malé písmo nepřečte.*
2. **Ťuknutí** – ťukne na brýle, telefon zůstane v kapse. Tón a „Moment.“ *Brýle vyfotí, co vidí.*
3. **Iris se dívá** – telefon přečte QR, porovná ho s historií plateb a se seznamem nahlášených účtů. *Během několika sekund, přímo v telefonu.*
4. **Varování** – varovný tón, pomalu: „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako
   podvodný. Doporučuji neplatit.“ Na displeji červeně **PLATBA ZASTAVENA**. *Platba se vůbec nenabídne.*
5. **Cesta ven** – „Chcete zavolat Lence?“ Marie řekne „ano“, Iris vytočí dceru. *Rozhoduje Marie, nezůstane sama.*

Spodní řádek (jednoduchý service blueprint): **Marie vidí:** ťuknutí → hlas → volání · **Iris v telefonu:** fotka → QR →
historie + nahlášené účty → věta · **Banka:** historie plateb, seznam nahlášených účtů, registr jmen.
Mluvit k tomu nic navíc nemusí – slide visí za porotcem během scény B (1:25–2:30).

## Výsledný časový plán (3:00)

| Čas | Slide | Změna |
|---|---|---|
| 0:00–0:20 | 1 | beze změny; číslo jen ověřené, jinak větu vynechat |
| 0:20–0:55 | 2 | scéna A, přechod o 5 s rychlejší |
| 0:55–1:25 | 3 | krátké „jak to funguje“ + bod 3 + bod 4 (Iris místo Strážce) |
| 1:25–2:30 | 4 / storyboard | scéna B, ticho 2 s zůstává |
| 2:30–3:00 | 5 | bod 5 + zkrácený pilot + závěrečná věta beze změny |
