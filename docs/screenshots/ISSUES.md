# Stav oprav (ověřeno novými snímky)

| # | Problém | Stav |
|---|---|---|
| 1 | Tlačítka Ano/Ne a Zavolat/Nahlásit pod ohybem | ✅ ukotvená dole nad navigací, vidět i při písmu 1,6× (`bigfont_02`, `light_03`, `dark_03`) |
| 2 | Projektor: titulky přes lištu, nejnovější věta uříznutá | ✅ lišta ve vlastním prostoru, titulky posledních 2 vět, automaticky na konec (`demo_02..04`) |
| 3 | Ukázkový režim zabírá třetinu výšky | ✅ kompaktní pruh, během interakce jen štítek |
| 4 | Tmavý motiv: Zastavit růžové s tmavým textem | ✅ tmavě červené s bílým textem ve všech motivech |
| 5 | „zastavil jeden podezřelou platbu“ | ✅ „jednu / dvě / pět podezřelých plateb“ (`light_08`) |
| 6 | „platíte Nájem“ | ✅ obecná jména kategorií malým písmenem (`BankQuestions.commonNounLower`) |
| 7 | Stavové čipy uříznuté | ✅ zalamování (FlowRow) |
| 8 | „účet …“ / „2233“ na dvou řádcích | ✅ nezlomitelná mezera + word joiner (`light_08`) |
| 9 | Projektor: duplicitní nadpis „Platba zastavena“ | ✅ s velkým pruhem se nadpis karty i logo skryjí |
| 10 | Koncept: nestejné dlaždice | ✅ stejná výška, text na střed |
| 11 | „Jméno pochází z dokladu…“ dominantní při velkém písmu | ✅ menší řez (labelSmall) |
| 12 | Průvodce krok 1 – prázdná plocha | zůstává (kosmetické, bez opravy) |

Další změny: během interakce je výsledek nahoře a tlačítko Zastavit kompaktní pod ním; na projektoru na šířku se tlačítka Ano/Ne nezobrazují (odpověď hlasem, záloha skrytý ovladač).

---

# Vizuální problémy ze snímků (seřazeno podle závažnosti)

Prohlédnuto: 55 snímků v `docs/screenshots/` (telefon světlý, tmavý, velké písmo a projektor 1920×1080).
Kód v `app/src/main/**` jsem neupravoval, každý bod má místo opravy.

## Kritické (demo, pódium)

1. **Tlačítka Ano/Ne a Zavolat/Nahlásit jsou pod ohybem obrazovky.** Ve stavu „Zaplatit?“ jsou tlačítka Ano/Ne uříznutá spodní lištou (`light_02_otazka_O2.png`). Při velkém písmu nejsou vidět vůbec (`bigfont_02_otazka_O2.png`). Ve stavu Varování nejsou vidět tlačítka „Zavolat Lence“ ani „Nahlásit podvod“ (`light_03`, `dark_03`). Uživatel, který neodpoví hlasem, musí scrollovat.
   Oprava: `ui/MainScreen.kt:170` – během interakce (`running`) zmenšit `MainActionButton` (minHeight 132 dp → ~64 dp) a kartu stavu i odpovědi dát nad něj, případně tlačítka odpovědí ukotvit dole nad navigací (`Scaffold` `bottomBar` / sticky). `ui/MainScreen.kt:241` (`defaultMinSize(minHeight = 132.dp)`).
2. **Projektor: titulky přetékají přes spodní ovládací lištu a nejnovější věta je uříznutá.** V `demo_04_zaplaceno.png` se „…přiložte prst.“ překrývá s „Koncept v bance“ a poslední titulek „Zaplaceno. Najdete…“ je pod okrajem. Porota tak nevidí poslední, nejdůležitější větu.
   Oprava: `ui/DemoScreen.kt:96` (`Captions`) – zobrazit jen poslední 2–3 řádky titulků, nebo automaticky scrollovat na konec. `ui/DemoScreen.kt:113` – lišta s „Koncept v bance / Ukončit demo / Spustit“ potřebuje vlastní prostor (spodní padding obsahu ≥ 96 dp, případně neprůhledné pozadí).
3. **Ukázkový režim zabírá na domovské obrazovce třetinu výšky.** Červený pruh a velké tlačítko vytlačí výsledek dolů (`light_01..05`). V pořádku jako pojistka, ale na pódiu je potřeba ukázkový režim vypnout („Připravit demo“ to dělá).
   Oprava (volitelná): `ui/MainScreen.kt:168` – během interakce pruh sbalit na jednořádkový štítek.

## Vysoká

4. **Tmavý motiv: tlačítko „Zastavit“ je světle růžové s tmavě zeleným textem** (`dark_02`, `dark_03`). Barva textu neodpovídá výstražnému tlačítku a působí jako chyba.
   Oprava: `ui/MainScreen.kt:247` – u `running` nastavit i `contentColor` (např. `s.onDanger` nebo bílou) a v tmavém motivu tmavší `danger`.
5. **Čeština: „Strážce zastavil jeden podezřelou platbu“** (`light_08_prehled.png`). Má být „jednu podezřelou platbu“ (4. pád, ženský rod).
   Oprava: `ui/HistoryScreen.kt:86` – pro 1 použít „jednu“, pro 2 „dvě“ (ženský rod, např. `Czech.number(n, Czech.Gender.FEMININE)` s výjimkou 1 → „jednu“). Stejnou kontrolu udělat v `ui/concept/BankConcept.kt:234` (`pluralPayments`).
6. **Čeština: velké písmeno uprostřed věty, „Obvykle kolem 5. prosince platíte Nájem…“** (`light_05_ranni_prehled.png`). Jméno protistrany z demo dat je s velkým písmenem.
   Oprava: `core/.../BankQuestions.kt:418` – u obecných kategorií (nájem, elektřina…) první písmeno zmenšit, nebo v `FakeAccountData` pojmenovat protistranu „nájem“. Vlastní jména (O2, Albert) nechat.
7. **Stavové čipy: třetí čip (Spořitelna) je mimo obrazovku** a druhý je uříznutý („Hlas př…“ při velkém písmu, `bigfont_01`). Uživatel neví, že existuje čip pro připojení banky.
   Oprava: `ui/MainScreen.kt:295` – místo `horizontalScroll` použít `FlowRow` (zalomení na další řádek), případně kratší popisky („Brýle ✓“, „Hlas ✓“, „Banka“).

## Střední

8. **Přehled: „účet …“ a čtyři číslice se rozdělí na dva řádky** (`light_08`: „účet …“ / „2233“).
   Oprava: `ui/HistoryScreen.kt:142` – nezlomitelná mezera (`"účet …$it"`) nebo čísla účtu dát na samostatný řádek.
9. **Projektor: nadpis karty „Platba zastavena“ se zalomí na dva řádky** a opakuje text horního pruhu (`demo_02`). Zbytečně zabírá místo, takže „Účet končící 2233“ je na spodní hraně.
   Oprava: `ui/DemoScreen.kt` (karta na projektoru) – při velkém červeném pruhu v kartě nadpis vynechat nebo zmenšit.
10. **Koncept: dlaždice „Brýle a sluchátka“ je vyšší než ostatní** (text na dva řádky, `light_10_koncept_prehled.png`) a řada působí nedotaženě.
    Oprava: `ui/concept/BankConcept.kt:246` – stejná výška dlaždic (`Modifier.height(IntrinsicSize.Max)` na `Row` a `fillMaxHeight()` na dlaždicích) nebo kratší popisek „Brýle“.

## Nízká

11. **„Jméno pochází z dokladu, banka ho neověřuje.“ je při velkém písmu** dominantní a odsouvá důležité údaje (`bigfont_02`). Zvážit menší řez nebo ikonu (i) s popiskem pro TalkBack (`ui/Components.kt:336`, `PaymentInfo`).
12. **Průvodce, krok 1:** velká prázdná plocha mezi seznamem a tlačítkem „Pokračovat“ (`light_06_pruvodce_1`). V pořádku, jen ilustrace by mohla být větší. Bez opravy.

## Funguje dobře

- Kontrast a čitelnost v obou motivech. Karty Zaplatit?, Platba zastavena a Zaplaceno mají jasnou barvu, ikonu i částku.
- Projektor: obří pruhy ZAPLACENO / PLATBA ZASTAVENA jsou čitelné z dálky.
- Koncept integrace: štítek „KONCEPT – není aplikace České spořitelny“ je vždy nahoře, bez loga banky.
- Velké písmo (1,6×) nikde neuřízne text uvnitř karet, jen celkově roste výška (viz bod 1).
