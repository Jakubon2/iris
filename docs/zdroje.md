# Zdroje čísel pro pitch

*Ověřeno webovým vyhledáním a přečtením stránek 27. 11. 2026. Do pitche smí jen čísla z tabulky „Použít“.
Co tu není, se neříká. Citace jsou doslovně ze zdroje.*

## Použít

### 1. Podvody na klienty bank v ČR – celý rok 2024 (ČBA)

| Údaj | Hodnota |
|---|---|
| napadení klienti bank | **87 407** (o 17 722 víc než 2023) |
| škoda klientů | **1,39 miliardy Kč** |
| banky klientům zachránily | **7,95 miliardy Kč** |
| průměrná škoda na klienta | 15 952 Kč |

- Zdroj: Česká bankovní asociace, převzato ČT24 / ČTK, 29. 1. 2025 –
  [Kyberútoky na klienty bank loni vzrostly o čtvrtinu](https://ct24.ceskatelevize.cz/clanek/domaci/kyberutoky-na-klienty-bank-loni-vzrostly-o-ctvrtinu-357557)
- Citace: „Počet kybernetických útoků na klienty bank vloni stoupl, napadeno jich bylo 87 407.“ ·
  „Škoda nepatrně vzrostla na 1,39 miliardy.“ · „Banky zachránily klientům 7,95 miliardy korun.“
- Ve větě pro pitch vždy říct **„za rok 2024“** (dnes je 2026, „loni“ by bylo nepravdivé).
- Celoroční čísla ČBA za rok 2025 jsme nenašli (cbaonline.cz vrací 404) – nepoužívat.

### 2. Většinou jde o manipulaci – platbu zadá klient sám (ČBA, 1. čtvrtletí 2025)

- Zdroj: ČTK / České noviny, 5. 5. 2025 (statistiky ČBA) –
  [Počet kybernetických útoků na klienty bank v ČR letos stoupl o 11 % na 23.000](https://www.ceskenoviny.cz/zpravy/pocet-kybernetickych-utoku-na-klienty-bank-v-cr-letos-stoupl-o-11-na-23000/2669184)
- Údaje: téměř 23 000 napadených klientů a škoda 365 mil. Kč za 1. čtvrtletí 2025.
- Citace: „Čísla zahrnují jakýkoliv způsob napadení, tedy i manipulaci, kdy klient zadává nebo autorizuje
  platbu sám.“ Podvodníci „nejčastěji zkoušejí podvodné telefonáty, kdy se vydávají například za bankéře nebo policisty“.
- Použití: argument, proč nestačí ochrana uvnitř aplikace – rozhodnutí padá dřív, u člověka.
- Pozor: stránka nese štítek „Komerční prezentace“; samotná čísla jsou ČBA.

### 3. Nevidomí a slabozrací v ČR (SONS, ČSÚ)

- **„více než 87 tisíc nevidomých a slabozrakých“** – Statistický úřad 2007, jak cituje SONS:
  [SONS ČR – Statistické cvičení](https://www.sons.cz/Statisticke-cviceni-P4003491.html) (publikováno 20. 6. 2016).
  Na téže stránce: „Tyfloservis: kolem 100 000 nevidomých a slabozrakých, tedy asi 1% z celkového počtu obyvatel.“
- **„přibližně 65 tisíc lidí s těžkým zrakovým postižením“** – Výběrové šetření zdravotně postižených osob, ČSÚ 2013,
  jak cituje [POSLEPU.cz](https://poslepu.cz/kolik-je-v-ceske-republice-zrakove-postizenych-lidi/) (1. 6. 2018).
- Ve větě pro pitch: **„desítky tisíc lidí – podle SONS přes osmdesát sedm tisíc nevidomých a slabozrakých“**.
  Čísla jsou stará (2007/2013), na slidu vždy s rokem. Aktuální číslo nemáme.

### 4. EU ověření příjemce (Verification of Payee)

- Nařízení (EU) 2024/886 o okamžitých platbách. Podle ECB (tabulka termínů) platí ověření příjemce
  **v eurozóně od 9. 10. 2025, v členských státech mimo eurozónu od 9. 7. 2027**.
  [ECB – Instant Payments Regulation](https://www.ecb.europa.eu/paym/integration/retail/instant_payments/html/instant_payments_regulation.en.html);
  stejné termíny uvádí [Bird & Bird](https://www.twobirds.com/en/insights/2024/global/instant-payments-regulation).
- **Neověřeno:** zda se povinnost v ČR týká i plateb v korunách (stránka ECB to neříká, text nařízení na EUR-Lexu
  se nepodařilo načíst). Proto říkat jen: „EU zavádí ověření příjemce, v Česku od července 2027“ a **nikdy netvrdit,
  že se týká korunových plateb.** Iris jde dál: ověřuje i podle historie a nahlášených účtů, ne jen jméno.

## Nepoužívat (nenašli jsme ověřený zdroj)

- Podíl seniorů mezi oběťmi podvodů – celostátní číslo jsme nenašli (jen kvalitativní výroky krajských policií).
- Počet nebo škoda podvodů přes **QR kódy** (quishing) v ČR – žádné ověřené číslo.
- Celoroční čísla ČBA za rok 2025.
- Čísla ČS o quishingu – jen se souhlasem mentorů ČS a s označením „data ČS“.

## Vlastní čísla týmu (ne externí zdroj)

- Latence na hardwaru (Ray-Ban Meta + Pixel 10, Statistika zkoušek v aplikaci): ťuknutí → první slovo **~0,25 s**,
  ťuknutí → otázka „Zaplatit?“ **~4,3 s**.
- Evaluace Strážce/Iris na **syntetických datech** (`docs/eval.md`): 75 nasimulovaných podvodů – 45 zastaveno,
  30 s varováním, 0 bez varování; falešně zastaveno 10 ze 195 běžných plateb (5 %, OSVČ s obchodním názvem).
  Vždy říkat „syntetická data“.
