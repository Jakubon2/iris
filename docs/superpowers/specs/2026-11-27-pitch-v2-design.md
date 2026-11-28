# Pitch Iris v2 – návrh (scénář, video, slidy, úkoly)

*27. 11. 2026 · vzniklo z brainstormingu týmu. Jazyk textů se ještě ladí, tady je kostra a fakta.*

## 1. Záměr

Pitch na 3 minuty pro porotu České spořitelny. Má působit jako produkt, ne jako hackathonový prototyp:
silné číslo, příběh paní Marie ve videu, čtyři funkce na jednom slidu, proč to umí jen banka, a návrat
k číslu na konci („0 Kč“). **Živé demo se dělá až po pitchi** (obava z času); v pitchi na něj jen pozveme.

**Úspěch:** porota odchází s větou „tohle chci pro svou mámu“, nikdo nás nenachytá na čísle a po pitchi
si porotci brýle sami vyzkouší.

## 2. Cíle, necíle, anti-cíle

- **Cíle:** jedno ověřené číslo s rámcem začátek–konec (1,9 mld → 0 Kč); video ≤ 32 s; slide se 4 funkcemi
  s otáčejícím se 3D modelem brýlí; důvod „proč Spořitelna“ (exkluzivita, může být první); pozvánka na vyzkoušení po pitchi.
- **Necíle:** živé demo během 3 minut; ukazovat bankomaty, kurzy, nastavení, sandbox ČS (to až na otázky).
- **Anti-cíle (selhání, i kdyby všechno „fungovalo“):**
  - číslo, které neobstojí před bankéři (vymyšlené, špatné období, „Iris by zachránila 1,9 mld“);
  - video, ve kterém Iris dělá něco jinak než skutečná aplikace (porotci to po pitchi zkusí);
  - video vydávané za skutečný záběr;
  - skutečná firma jako odesílatel podvodného e-mailu.

## 3. Omezení

- 3:00 tvrdě. Čísla jen ověřená se zdrojem (`BRIEF.md`, `CLAUDE.md`).
- Strážce **nikdy netvrdí, komu účet patří**; u nahlášeného účtu **platbu nenabídne** (`PaymentFlow.warnAndOfferCall`).
- Logo jen z `docs/design/iris/assets/`, vizuál podle `docs/design/iris/` a `docs/superpowers/specs/2026-11-27-iris-visual-design.md`.
- Vlastnictví (`docs/GAMEPLAN.md`): `pitch/script.md` + `docs/DEMO.md` + `docs/zdroje.md` = Krab,
  `pitch/slides.html` = design, znění vět Iris (`core/Phrases.kt`) schvaluje Poppy.
- Promítání musí jít **offline** (písma i knihovny lokálně).

## 4. Rozhodnutí a zvažované varianty

| Otázka | Zvolili jsme | Zvažováno | Proč |
|---|---|---|---|
| Úvodní číslo | **1,9 mld Kč** na slidu, 30 tisíc jen řečník | 44 % seniorů, 30 335 Kč, dvě čísla | Rozsah problému řečí poroty; 44 % je „setkalo se“, ne „naletělo“, a PR průzkum |
| Konec | **Návrat ke stejnému slidu: 0 Kč** | 60 % volá bance; obojí | Rámec si porota zapamatuje; 60 % jde na záložní slide |
| Živé demo | **Až po pitchi** | porotce v pitchi; člen týmu v pitchi | Obava z času; v pitchi jen pozvánka |
| Co ve videu | **QR kód v e-mailu v telefonu** | dopis, SMS, parkovací automat | QR se SMS neposílají; e-mail je mimo bankovní aplikaci |
| Záběry videa | **Celé v Higgsfieldu**, text/QR/obrazovky se vkládají ve střihu | mix s reálnými brýlemi | Volba týmu (rychlost); AI neumí český text a QR |
| 3D slide | **HTML deck v Chromu** + `<model-viewer>` + lokální GLB; PDF jako záloha se statickými snímky | předrenderované video, Keynote | PDF neotočí; deck už je HTML ve vizuálu Iris *(moje volba)* |
| Místo č. 4 | **„Proč Spořitelna“ – exkluzivita, typografie řádek po řádku** (varianta A) | pilot jako „ask“; tři karty; „uvnitř a venku“ s kruhy | Nejsme u investorů. Porotci jsou ze Spořitelny – má v nich zažehnout „tohle můžeme mít jen my a být napřed“. Pilot až v otázkách |

## 5. Průběh (cíl 2:25, rezerva 35 s)

| Čas | Slide | Kdo | Obsah |
|---|---|---|---|
| 0:00–0:12 | 1 · 1,9 miliardy | Krab | číslo, ticho, jedna věta |
| 0:12–0:44 | 2 · video | video (VO Krab nahrané) | Marie, e-mail s QR, ťuknutí, varování, „Ne“, zastaveno |
| 0:44–1:44 | 3 · 4 funkce + 3D brýle | Krab | 4 kliky, každý ~15 s |
| 1:44–2:04 | 4 · Proč Spořitelna | Krab | 3 kliky, řádek po řádku |
| 2:04–2:14 | 5 · 0 Kč | Krab | na „Díky Iris“ klik |
| 2:14–2:25 | 6 · logo + brýle | Krab | pozvánka k vyzkoušení. **Konec.** |
| Q&A | 7 · technika (+ záloha) | – | nekomentuje se, jen visí během otázek |

### Text řečníka (návrh, jazyk se doladí)

**Slide 1** *(2 s ticho)* „Jedna celá devět miliardy. Tolik za sedm měsíců letošního roku vzali podvodníci klientům
bank v Česku. Skoro tolik jako za celý loňský rok. V průměru třicet tisíc na každého, kdo naletěl.
Podvodníci už nehackují banku. Přesvědčí člověka.“ *(klik → video)*

**Slide 3** „Iris je strážce plateb od Spořitelny. Bydlí v brýlích a stačí na ni jedno ťuknutí.“
1. *(klik)* **Ověří příjemce.** „Podívá se s vámi na QR kód nebo fakturu a porovná účet s vaší historií plateb.
   ‚Tomuto účtu platíte každý měsíc.‘ Nebo: ‚Tomuhle jste nikdy neplatila a jiní ho nahlásili.‘“
2. *(klik)* **Pozná, že jméno nesedí.** „Jméno na faktuře napíše kdokoli. Iris ho porovná se jménem majitele účtu –
   a zastaví i podvodný účet, který ještě nikdo nenahlásil.“
3. *(klik)* **Odhalí falešnou zprávu.** „Přečte vám SMS nebo dopis a pozná podvodný odkaz. Nikdy neřekne
   ‚je to bezpečné‘ – řekne jen, co našla.“
4. *(klik)* **Odpoví na otázky o penězích.** „‚Kolik jsem minulý měsíc utratila za jídlo?‘ Odpověď spočítá telefon
   z vašich dat. Umělá inteligence jen pochopí otázku, vaše čísla nikdy neuvidí. A na svíčkovou vám neporadí.“
   „Každou platbu podepíšete otiskem prstu.“

**Slide 4** *(přechod = řádek 1)* „Meta má brýle. *(klik → řádek 2)* Google má telefon. *(klik → řádek 3)* Ale komu
paní Marie platí každý měsíc, které účty nahlásili jiní klienti a jestli jméno sedí s účtem – to ví jen Spořitelna.
*(pauza)* Tohle Meta ani Google nezkopírují. Všechny banky dnes chrání klienta v aplikaci. Otázka je, která ho
jako první ochrání i venku.“

Nikdy neříkat „jsme první na světě / v Česku“ (neověřeno; banky už zkoušely aplikace pro chytré brýle).
„Nezkopírují“ jen Meta a Google – jiná banka by to nad svými klienty postavit mohla, proto „kdo bude první“.

**Slide 5** „Nula korun. Tolik dnes ztratila paní Marie. Díky Iris.“ *(na „Díky Iris“ klik)*

**Slide 6** „Iris, concept for Česká spořitelna. Brýle máme tady – po pitchi si to vyzkoušejte sami.“

## 6. Video pro Higgsfield (cíl 34 s, 16:9, 1920 × 1080, 24 fps)

**Scénář sekundu po sekundě s prompty pro každý klip: `docs/pitch-v2/video-higgsfield.md`** (platí přednostně před tabulkou níže).

### Postava a prostředí (jednou, pak držet konzistenci)

Postavu Marie založit jako **Soul ID** (nebo konzistentní postavu v **Popcorn** storyboardu) z 3–5 obrázků
stejné ženy, pak ji používat ve všech záběrech. Prompty anglicky (modely jim rozumí nejlépe).

- **Marie:** `66-year-old Czech woman, short silver-grey hair, soft wrinkles, warm beige knitted cardigan over a light
  blouse, small pearl earrings, kind but tired eyes, low vision – holds her phone very close to her face`
- **Prostředí:** `small tidy kitchen in a Prague apartment, soft morning window light, ceramic mug of tea, plants on the
  windowsill, muted warm palette, realistic, 35mm film look, shallow depth of field, natural skin texture`
- **Brýle:** `classic black wayfarer-style smart glasses with a tiny camera lens in the top front corner, no logos`
- **Telefon:** `modern black smartphone, screen solid chroma-key green, held still`
- **Vždy připsat:** `no text, no logos, no watermarks` (český text, QR a obrazovky vkládáme až ve střihu).

### Záběry

| # | Čas | Záběr (prompt) | Zvuk | Ve střihu |
|---|---|---|---|---|
| 1 | 0:00–0:06 | Medium close-up: Marie at the kitchen table squints at her phone held 15 cm from her face, slight frown, slow push-in | VO: „Tohle je paní Marie. Právě jí přišel QR kód na platbu, se kterou si není jistá.“ | na zelenou obrazovku e-mail „Nedoplatek za elektřinu“ + QR (rozmazaně) |
| 2 | 0:06–0:09 | Close-up: she picks up the black smart glasses from the table and puts them on, calm | VO: „Tohle je Iris.“ | – |
| 3 | 0:09–0:11 | Macro side shot: her index finger taps the right temple of the glasses once | VO: „Stačí jedno ťuknutí.“ → tón Iris (aplikace po ťuknutí nic neříká, jen tón) | – |
| 4 | 0:11–0:22 | **POV first-person through the glasses**: looking down at the phone held in both hands at chest height, screen green, tiny natural head sway, then still | varovný tón; Iris pomalu: „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit. Chcete zavolat Lence?“ | e-mail s QR na obrazovku + **efekt slabého zraku** (rozmazaný střed, vinětace) – porota vidí, co vidí Marie |
| 5 | 0:22–0:25 | POV pokračuje, telefon se trochu sklopí | Marie (mimo obraz): „Ne.“ · Iris: „Dobře. Nic jsem nezaplatila.“ | – |
| 6 | 0:25–0:29 | **Bez AI:** celá obrazovka telefonu s Iris | jemný tón | `docs/design/iris/png/02-tok-platby/13-b2-platbu-jsem-zastavila.png` → `png/05-aktivita/04-zastaveno-nahlaseny-ucet.png` (nebo snímky z hotové aplikace přes `adb exec-out screencap`, pokud už vypadá stejně) |
| 7 | 0:29–0:32 | Wide: Marie puts the phone down, takes a sip of tea, relaxed half-smile | – | prolnutí do grafitové → slide 3 |

### Zvuk a titulky

- **Hlas Iris a tóny nahrát ze skutečné aplikace** (Poppy): scénář nahlášeného účtu (stejná věta jako PARKING_SCAM),
  profil Marie / Lenka, `scrcpy --record iris.mp4 --audio-source=output`. Porota pak po pitchi slyší stejný hlas.
- VO namluví Krab (klidně, pomalu). „Ne.“ namluví Poppy (je mimo obraz, není potřeba lipsync).
- **Titulky natvrdo** ve stylu projektoru („Iris: …“, Geist 500, bílá na grafitovém pruhu) – zvuk v sále bývá špatný.
- Do rohu malý štítek **„Ilustrační video“** – porotci se po pitchi ptají; nechceme, aby to vypadalo jako vydávání za reálný záběr.

### Rekvizita do střihu (design)

- Obrazovka e-mailu: odesílatel **„Energie Praha“** (fiktivní, je to Mariin běžný dodavatel z `DemoData`), předmět
  „Nedoplatek za elektřinu – uhraďte do zítřka“, velký QR kód. Žádná skutečná firma ani doména. Text se stejně
  rozmaže efektem slabého zraku.
- Příběh tím sedí: e-mail vypadá jako od jejího dodavatele, ale účet je jiný a nahlášený.

### Pojistka

Gameplan: tvrdý strop **01:00**. Když video do té doby není, slide 2 = tři statické obrázky z Higgsfieldu
a Krab příběh odvypráví živě (stejné věty).

## 7. Slidy

Zdroj `pitch/slides.html` ve vizuálu Iris (z `docs/design/iris/slidy/slides.html`), 1920 × 1080.
**Promítá se z HTML v Chromu na celou obrazovku**, ne z PDF. Deck dostane jednoduchý ovladač: šipka/klik =
další krok (u slidu 3 jsou kroky uvnitř slidu, u slidu 2 se spustí video). `node pitch/render.js` dál dělá PDF
jako zálohu (slide 3 jako 5 statických stránek, slide 2 jako jeden snímek videa).

| # | Šablona | Obsah |
|---|---|---|
| 1 | tmavá, jen číslo | **1,9 miliardy Kč**, pod tím „Tolik vzali podvodníci klientům bank v Česku za sedm měsíců letošního roku.“, drobně „ČBA, leden–červenec 2026“. Limetková linka pod číslem. Nic dalšího. |
| 2 | video přes celou plochu | `<video>` lokálně, spustí se klikem, po konci samo na slide 3 nebo klik |
| 3 | obrázek + text | vlevo `<model-viewer>` s GLB brýlí, vpravo 4 řádky (ikona + název + jedna věta). Výchozí: vše šedé, model ve 3/4 pohledu. Klik = model se plynule otočí do dalšího úhlu (`camera-orbit`, interpolace) a další řádek se zabarví (aktivní: grafit + limetková značka; hotové: grafit; budoucí: šedé). Pod sloupcem drobně „Každou platbu podepíšete otiskem prstu.“ |
| 4 | typografie, řádek po řádku | „Meta má brýle.“ → „Google má telefon.“ → „Jen **Spořitelna** ví, komu paní Marie platí.“ (Spořitelna na limetkovém pruhu, 124 px). Přechod na slide = řádek 1, každý klik = další řádek; předchozí řádky zešednou. Kruhy jemně z pravého horního rohu. Náhled: `docs/pitch-v2/shots-slide4/a.png` |
| 5 | tmavá, jen číslo (stejná jako 1) | **0 Kč** · „Tolik dnes ztratila paní Marie.“ |
| 6 | titulní | logo `iris-logo-cs*.svg` + fotka brýlí + „Brýle máme tady. Po pitchi si to vyzkoušejte.“ |
| 7 | technika (záloha) | jen ověřené věci: Ray-Ban Meta + Pixel, Meta Wearables DAT 1.1.0; QR a text offline (ML Kit); čeština (TTS + rozpoznávání); otisk BIOMETRIC_STRONG; sandbox API ČS: přihlášení OAuth, účty, bankomaty, transparentní účty, kurzy; AI jen na pochopení otázky (do AI jde jen text otázky); počet testů a latence z aplikace (Pro vývojáře → Statistika zkoušek) v den pitche. **Nepsat** platby přes API ČS (neověřené). |
| 8+ | záloha Q&A | stávající slidy 6–13 (soukromí, kdo má brýle, PSD2, falešné poplachy, hodnota pro banku **+ 60 % seniorů by nejdřív volalo bance**, roadmapa) |

**Pravidlo pro slide 3:** řádek zůstane, jen když funkce na checkpointu 01:30 projde na brýlích. Co neprojde,
ze slidu vypadne (3 kroky místo 4, časy se přepočítají), nedává se tam „v pilotu“. *(moje volba – anti-cíl §2)*
Ve záložních slidech opravit „žádné LLM“ na „AI dostane jen text otázky, nikdy data účtu“.

**Promítání:** vlastní Mac přes HDMI, zvuk do sálu z Macu, technik JayJay (`docs/DEMO.md`). Chrome nenačte lokální GLB
ani video ze `file://`, proto se deck pouští z lokálního serveru: `cd pitch && python3 -m http.server 8000` →
`http://localhost:8000/slides.html`, celá obrazovka. Záloha: PDF + video otevřené v QuickTime. *(moje volba)*

**3D model:** obecné brýle wayfarer bez log ve formátu GLB s licencí CC0, nebo je design vymodeluje (Blender/Spline → GLB).
Ne model Ray-Ban/Meta. `model-viewer` přibalit lokálně (pevná verze), žádné CDN. Úhly pro 4 kroky si určí builder
(nápad: kamera zepředu → bok se stranou ťuknutí → nožička u ucha → hrdinský 3/4 pohled).

## 8. Po pitchi (živé demo během otázek, „jako Shark Tank“)

Po pitchi jsou otázky a počítá se, že si porota u toho produkt vyzkouší. Na slidu 7 se proto nečeká:
**technik přepne projektor na zrcadlení telefonu** (scrcpy, demo režim s titulky), aby sál viděl a slyšel,
co Iris porotci řekne. Před nástupem „Připravit demo“ (`docs/DEMO.md`). Brýle + telefon + rekvizity na stole. Porotci si vyzkouší všechny kartičky (O2, řemeslník, nahlášený QR)
a nově i **QR kód v e-mailu na telefonu** (jako ve videu) a fakturu FAKE_ENERGY, až bude.

## 9. Ověřená čísla (zdroj pro `docs/zdroje.md`)

- ČBA, leden–červenec 2026: škody 1,9 mld Kč, +79 % r/r; 62 705 incidentů; průměr 30 335 Kč na klienta; banky zachránily
  8,1 mld z pokusů za > 10 mld. ČTK 10. 9. 2026: https://www.ceskenoviny.cz/zpravy/skoda-klientu-bank-z-kyberpodvodu-stoupla-o-79-na-19-miliardy/2872651
- ČBA, celý rok 2025: 2,13 mld Kč (+53 %), ~91 000 útoků, průměr 23 462 Kč.
  HN: https://domaci.hn.cz/c1-67843500-e-smejdi-se-cini-pocet-kybernetickych-utoku-na-klienty-bank-loni-stoupl-na-91-tisic-skoda-presahla-dve-miliardy
- Ipsos pro Neviditelní + Creditea, únor 2026, n = 525 (65–99 let): ≥ 44 % se setkalo s online podvodem, ~4 % naletěla,
  60 % by nejdřív kontaktovalo banku. https://www.feedit.cz/2026/03/20/seniori-online-aktivni-a-zranitelni-s-podvodem-se-setkala-temer-polovina-lidi-nad-65-let/
- **ČBA nezveřejňuje rozpad škod podle typu útoku.** Číslo se proto nezmenšuje „úměrně“ – podává se jako velikost
  problému, ne jako to, co Iris zachrání. Data ČBA zahrnují i platby, které klient sám zadal pod tlakem.
- Nepoužívat (neověřeno): „75 % škod jsou manipulativní podvody“.

## 10. Nové odpovědi na otázky poroty

- **„Kolik z 1,9 miliardy byste zachytili?“** – „Rozpad podle typu podvodu ČBA nezveřejňuje. Přesně to změří pilot:
  zastavené rizikové platby a falešné poplachy.“
- **„Bylo to video skutečné?“** – „Je ilustrační. Hlas a obrazovka jsou ze skutečné aplikace. Brýle máme tady, zkuste to.“
- **„Proč e-mail – to přece vidí banka?“** – „Nevidí. E-mail, papír, parkovací automat: všechno je mimo bankovní aplikaci.“

- **„Ověření jména příjemce přece zavádí EU – co je na tom nového?“** – „Právě proto to není sci-fi. Pro eura je povinné
  od 9. 7. 2027 a některé banky ho zapínají i pro koruny. Iris tu kontrolu přinese tam, kde se o platbě rozhoduje:
  k papíru a e-mailu, ještě než klient cokoli vyplní.“ Na slidu 3 (řádek 2) a slidu 4 proto netvrdit, že kontrola jména
  je náš vynález. Zdroje: https://aedu.cz/okamzite-platby/ ,
  https://penize.cz/osobni-ucty/479304-prvni-banka-v-cesku-umi-overit-komu-posilate-penize

- **„Co dál? Jak byste začali?“** – „Malým pilotem: tři měsíce, padesát slabozrakých klientů. Navrhujeme ho se Sjednocenou
  organizací nevidomých a slabozrakých. Od Spořitelny potřebujeme historii plateb, seznam nahlášených účtů a ověření jména.“

## 11. Úkoly

| Kdo | Co | Do kdy |
|---|---|---|
| Krab | `pitch/script.md` v2 podle §5 (doladit jazyk), `docs/zdroje.md` z §9, VO pro video (poslat Poppy do 21:00), stopky na 2:25 | text 23:00 |
| Poppy | video: Higgsfield podle §6 (kreditů dost → klidně 3–4 pokusy na záběr), střih, titulky, štítek | hrubý střih 22:30, strop 01:00 |
| Design | `pitch/slides.html` v2 (§7), ovladač kroků, 3D slide, PDF záloha; e-mail s QR a koncové obrazovky do střihu; fotka brýlí na slide 6 | 01:30 |
| Poppy | schválit věty Iris ve videu (= `Phrases.warning()`, `noPaymentMade`); nahrát hlas a tóny z aplikace | 21:00 |
| JayJay | ověřit na brýlích, že Iris přečte QR **z obrazovky telefonu** (video to slibuje, porotci to zkusí); čísla na slide 7 | 23:00 |

**Riziko:** Poppy zároveň staví LinkGuard a asistenta (řádky 3 a 4 slidu 3). Když video ujíždí, platí strop 01:00
a záloha se statickými obrázky (§6) – funkce na brýlích mají přednost před videem.

## 12. Nechávám na builderovi

Přesné úhly a rychlost otáčení modelu, ikony funkcí (jeden styl tenkých ikon z design systému), střih a hudba
ve videu (jen tichý podkres, žádná známá skladba), přesné rozvržení e-mailu ve střihu.
