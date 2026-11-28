# Iris – vizuální design (spec)

Datum: pá 27. 11. 2026, před hackathonem. Vlastník: design (soubory `app/.../ui/**`, `ui/theme/`, `app/src/main/res/`,
`pitch/slides.html`, `print/*.html`). Mockupy: `docs/design/iris/index.html` (otevřít v prohlížeči).

## 1. Proč a co

Projekt se z rozšíření George mění na samostatnou aplikaci **Iris, concept for Česká spořitelna**. Jako rozšíření George
nešel vizuálně vytáhnout. Iris má vypadat jako produkt od seniorního designéra: korporátní, seriózní, „Revolut, ale
světlý“, ostrý. Musí přitom zůstat čitelný pro Marii (starší klientka, slabší zrak).

**Cíle**
- Jedna značka (logo Roh, motiv soustředných kruhů) v aplikaci, na projektoru, ve slidech i v tiskovinách.
- Scény A (O2, zaplaceno) a B (parkování, zastaveno) jsou na pódiu na první pohled srozumitelné, i ze zadní řady.
- Přístupnost na úrovni dnešní aplikace nebo lepší: velké písmo, vysoký kontrast, tmavý režim, TalkBack.

**Nejsou cíle**
- Nový George: žádný přehled účtu, zůstatek na obrazovce ani ruční platby. Hlasová otázka „kolik mám na účtu“ zůstává
  (je to funkce hlasu, ne obrazovka).
- Měnit tok, kontrakt v2 nebo texty `Phrases` (patří Poppy/JayJay). Design mění jen vzhled.

**Anti-cíle** (i kdyby to fungovalo, byl by to neúspěch)
- Limetka jako text na bílé nebo jako jediný nositel informace (kontrast 1,2:1).
- Červená bez slova. Iris tvrdí, komu účet patří, nebo říká „je to bezpečné“.
- „Dětský“ nebo „pixelový“ dojem (první neonové návrhy A/B/C byly zamítnuté), přeplněné obrazovky, velké zaoblení.
- Rozbitý `DemoScreen` nebo scény A/B na kterémkoli checkpointu.

## 2. Zvažované přístupy

| Přístup | Výhody | Nevýhody | Výsledek |
|---|---|---|---|
| Styl George (modrá ČS) | známé, „bankovní“ | nejde vizuálně vytáhnout, splývá s Georgem | zamítnuto týmem |
| Neonový tmavý (A/B/C) | výrazný na projektoru | působil pixelově a dětsky | zamítnuto, z A zůstala limetka |
| **Světlý grafit + limetkový akcent** | seriózní, čitelný, limetka dává charakter | limetka nesmí být text na světlé | **vybráno** |

Logo: kola v3–v5 (clona, duhovka, tvary mimo kruh), vybraný **Roh**. Písmo: ze čtyř (Inter, Geist, Manrope, Atkinson
Hyperlegible Next) vybrán **Geist**, ale lehčí (nadpisy 500).

## 3. Rozhodnutí (od uživatele)

- Světlý základ, grafit `#0F1113`, limetka `#C6FF1A` jen jako akcent (5–10 % plochy).
- Písmo Geist, nadpisy 500.
- Zaoblení: karty 12, tlačítka 8.
- Úvodní obrazovka s kruhy z rohu. **Motiv kruhů všude:** aplikace, pitch, značka.
- Logo Roh: ostrý zaoblený čtverec, z pravého horního rohu soustředné čtvrtkruhové řezy, limetkový roh.

## 4. Tokeny

Zdroj pravdy pro mockupy je `docs/design/iris/iris.css`. V kódu `ui/theme/Theme.kt` (stejné API
`IrisTheme(largeText, highContrast, dark)`, obrazovky nemusí měnit volání).

### 4.1 Barvy → Material 3 `ColorScheme`

| Role M3 | Světlý | Tmavý | Vysoký kontrast | Iris token |
|---|---|---|---|---|
| primary / onPrimary | `#0F1113` / `#FFFFFF` | `#F2F3F5` / `#0B0C0E` | `#0F1113` / `#FFFFFF` | ink (primární tlačítko) |
| primaryContainer / onPrimaryContainer | `#C6FF1A` / `#0F1113` | `#C6FF1A` / `#0F1113` | `#C6FF1A` / `#0F1113` | lime (výplň, aktivní záložka) |
| secondary / onSecondary | `#5C6370` / `#FFFFFF` | `#A3A9B2` / `#0B0C0E` | `#2E333A` / `#FFFFFF` | mut |
| secondaryContainer / onSecondaryContainer | `#F1F2F4` / `#0F1113` | `#22252A` / `#F2F3F5` | `#F1F2F4` / `#0F1113` | fill |
| tertiary | `#4D7A00` | `#C6FF1A` | `#355500` | lime-text |
| background / onBackground | `#F5F6F8` / `#0F1113` | `#0B0C0E` / `#F2F3F5` | `#F5F6F8` / `#0F1113` | bg |
| surface / onSurface | `#FFFFFF` / `#0F1113` | `#17191C` / `#F2F3F5` | `#FFFFFF` / `#0F1113` | surface |
| surfaceVariant / onSurfaceVariant | `#F1F2F4` / `#5C6370` | `#22252A` / `#A3A9B2` | `#F1F2F4` / `#2E333A` | fill / mut |
| surfaceContainer, …High | `#FFFFFF`, `#F1F2F4` | `#17191C`, `#22252A` | `#FFFFFF`, `#F1F2F4` | karty |
| outline | `#D5D9DE` | `#3A3E44` | `#0F1113` | stroke (obrys sek. tlačítka) |
| outlineVariant | `#E6E8EB` | `#26292E` | `#8C939C` | line (oddělovače) |
| error / errorContainer | `#C8241A` / `#FBE9E7` | `#FF6B5E` / `#3A1714` | `#A3160D` / `#FBE9E7` | red |
| inverseSurface / inverseOnSurface | `#0F1113` / `#FFFFFF` | `#17191C` / `#FFFFFF` | `#0F1113` / `#FFFFFF` | dark (karta Iris, hero) |

### 4.2 `Semantic` (`LocalSemantic`)

Stávající pole zůstávají, mění se hodnoty. Přibývají pole pro tmavé plochy a akcent.

| Pole | Světlý | Tmavý | Vysoký kontrast | Pozn. |
|---|---|---|---|---|
| ok | `#4D7A00` | `#C6FF1A` | `#355500` | text „Ověřeno“, ikona ✓ na světlé |
| okContainer | `#0F1113` | `#22252A` | `#0F1113` | štítek Ověřeno = grafit + limetka |
| warn / warnContainer | `#B54708` / `#FEF0E1` | `#FFB067` / `#3A2510` | `#8A3405` / `#FEF0E1` | upozornění |
| danger / dangerContainer | `#C8241A` / `#FBE9E7` | `#FF6B5E` / `#3A1714` | `#A3160D` / `#FBE9E7` | zastaveno, podvod |
| muted | `#5C6370` | `#A3A9B2` | `#2E333A` | sekundární text |
| **accent** (nové) | `#C6FF1A` | `#C6FF1A` | `#C6FF1A` | limetka, jen výplň nebo na tmavé |
| **onAccent** (nové) | `#0F1113` | `#0F1113` | `#0F1113` | |
| **inverse** (nové) | `#0F1113` | `#17191C` | `#0F1113` | karta Iris, hero, shrnutí |
| **onInverse** / **mutedOnInverse** (nové) | `#FFFFFF` / `#A9AFB8` | `#FFFFFF` / `#A9AFB8` | `#FFFFFF` / `#E1E4E8` | |
| **line** (nové) | `#E6E8EB` | `#26292E` | `#8C939C` | |

Pozor na páry `okContainer to ok` (`Components.kt:105` `Tone.OK`, `MainScreen.kt:342` `Health.OK`): na grafitovém
`okContainer` musí být obsah `accent`, ne `ok`. Tyto dva řádky změnit na `okContainer to accent`.

Kontrasty (WCAG 2.2, ověřeno): mut na bílé 6,0:1, na bg 5,6:1; lime-text na bílé 5,1:1; red 5,6:1; amber 5,4:1;
mutedOnInverse na grafitu 8,6:1; limetka na grafitu 16:1; grafit na bílé 18,9:1.

### 4.3 Písmo

Geist (OFL 1.1). Soubory připravené: `docs/design/iris/assets/android/font/geist_regular.ttf` (400),
`geist_medium.ttf` (500) a `OFL.txt` → `app/src/main/res/font/`. Česká diakritika ověřena. Atkinson se odstraní.
Číslice tabulkové: `fontFeatureSettings = "tnum"`.

| Slot M3 | Velikost / řádek | Řez | Prostrkání | Použití |
|---|---|---|---|---|
| displayLarge | 40 / 1.05 | 500 | −0,035 em | (rezerva) |
| displayMedium | 34 / 1.0 | 500 | −0,035 em | částka v detailu a na kartě Iris |
| displaySmall | 30 / 1.05 | 500 | −0,03 em | číslo ve shrnutí měsíce |
| headlineLarge | 28 / 1.15 | 500 | −0,03 em | nadpis obrazovky, hero |
| headlineMedium | 22 / 1.2 | 500 | −0,02 em | příjemce v detailu |
| headlineSmall | 20 / 1.25 | 500 | −0,02 em | |
| titleLarge | 18 / 1.3 | 500 | −0,015 em | titulek karty Iris |
| titleMedium | 15 / 1.3 | 500 | 0 | topbar |
| titleSmall | 14 / 1.3 | 500 | 0 | název v řádku seznamu |
| bodyLarge | 15 / 1.45 | 400 | 0 | |
| bodyMedium | 14 / 1.45 | 400 | 0 | text |
| bodySmall | 12 / 1.4 | 400 | 0 | meta, čas, účet |
| labelLarge | 15 / 1.2 | 500 | 0 | tlačítka |
| labelMedium | 13 / 1.2 | 500 | 0 | čipy, nadpisy skupin |
| labelSmall | 11 / 1.2 | 500 | 0 | navigace |

Velké písmo: celá škála × 1,25 (stávající `typography(scale)`). Nápis v logu (560) je v křivkách, ne písmem.

### 4.4 Tvary a mezery

`AppShapes`: extraSmall 6 (štítky), small 8 (tlačítka, čipy, přepínač, ikona v seznamu), medium 12 (karty, panely),
large 12, extraLarge 12 (horní rohy listu). Mřížka 4 dp. Okraj obrazovky 20 dp, uvnitř karet 16–20 dp, mezi bloky
24 dp, nová sekce 36 dp. Tlačítko 50 dp vysoké (malé 44 dp), řádek seznamu min. 64 dp. Navigace 66 dp.

### 4.5 Ikony

Material Symbols Outlined, tah 300, 19–22 dp. V Compose `Icons.Outlined.*` (material-icons-extended) nebo stažené
VectorDrawable. Mapování stavů:

| Stav | Ikona |
|---|---|
| KNOWN | `verified_user` |
| zaplaceno | `check` |
| zastaveno | `front_hand` |
| upozornění | `error` |
| jméno nesedí | `person_alert` |
| nahlášený účet | `report` |
| SMS | `sms` |
| podvodný odkaz | `link_off` |
| duplicita | `content_copy` |
| neobvyklá částka | `trending_up` |
| otisk | `fingerprint` |
| Iris mluví | `graphic_eq` |
| brýle | `eyeglasses` |
| banka | `account_balance` |

Ikony u stavu jsou dekorativní (`contentDescription = null`), význam nese text.

## 5. Logo a ikona aplikace

- **Symbol:**
  - Rozměr 40 × 40, zaoblení 7.
  - Limetkový roh r 12,5 se středem v pravém horním rohu.
  - Průhledné řezy r 19 / 25,5 / 32, šířka 1,9.
  - Na světlé grafitové tělo a limetkový roh. Na tmavé limetkové tělo a roh v barvě pozadí.
- **Lockup:** „iris“ je Geist 560 v křivkách, prostrkání −0,05 em. Podpis „concept for Česká spořitelna“ je přesně na šířku loga.
- **Ochranná zóna** = poloměr rohu.
- **Minimální velikost:** symbol 16 px, logo 72 px, logo s podpisem 120 px.
- **Soubory:** SVG v `docs/design/iris/assets/*.svg`, PNG v `png/ikony/` (`node docs/design/iris/render.js`).

**Drop-in do aplikace** (vše z `docs/design/iris/assets/android/`):

| Soubor | Kam |
|---|---|
| `ic_launcher.xml` | `res/mipmap-anydpi-v26/ic_launcher.xml` (+ kopie jako `ic_launcher_round.xml`) |
| `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_launcher_background.xml` | `res/drawable/` |
| `ic_iris_symbol.xml`, `ic_iris_symbol_inverse.xml`, `ic_iris_logo.xml`, `ic_iris_logo_inverse.xml` | `res/drawable/` |
| `font/geist_regular.ttf`, `font/geist_medium.ttf` | `res/font/` |
| `font/OFL.txt` | mimo `res/`, např. `app/src/main/assets/licenses/` |

- **Manifest:** `android:icon="@mipmap/ic_launcher"` a `android:roundIcon="@mipmap/ic_launcher_round"`. Dnes je tam `@android:drawable/ic_menu_view`. Při minSdk 29 stačí adaptivní ikona, PNG mipmapy nejsou potřeba.
- **Splash (Android 12+, P3, jen pokud je čas):** pozadí `#0F1113`, ikona `ic_launcher_foreground`, bez animace.
- **Logo v aplikaci:** `EyesMark` (`MainScreen.kt`, používá ho i `DemoScreen` a `Onboarding`) nahradit jedním composable `IrisMark(size, inverse)` nad `ic_iris_symbol*.xml`.
- **Ověření:** vektory jsou ověřené zpětným převodem do SVG. Na zařízení je ještě potřeba ověřit build (`assembleDebug`).

## 6. Motiv soustředných kruhů

Jediný ozdobný prvek. Kruhy vždy vycházejí z jednoho bodu: z rohu plochy, nebo ze stavového znaku.

| Kde | Střed | Krok | Linka | Záře |
|---|---|---|---|---|
| Karta Iris, shrnutí měsíce (tmavé) | 108 % / −14 % | 13 dp | bílá 5,5 % | barva stavu, 42 % → 0 v 58 % |
| Hero obrazovky rozhodnutí | střed znaku (50 %, 126 dp) | 18 dp | bílá 6,5 % | barva stavu, poloměr 170 dp |
| Úvod a průvodce (světlé) | 104 % / −4 % | 14 dp | grafit 9 % | limetka 58 %, maska do 460 dp |
| Projektor, slidy | roh 100 % / 0 % | 18 px | bílá 5 % | limetka / červená / jantar |
| Stavový znak na světlé | střed znaku | −12 / −25 dp | barva znaku 22 / 10 % | – |

**V Compose:** `Modifier.irisRings(cx, cy, step, line, glow, …, anim)` přes `drawBehind` (`DecisionScreen.kt`),
kreslení v `drawIrisRings` (`IrisMotion.kt`, sdílí ho i projektor).
- Záře: `Brush.radialGradient`.
- Kruhy: smyčka `drawCircle(style = Stroke(1.dp))` po kroku až k nejvzdálenějšímu rohu.
- Pohyb: `anim = rememberRingAnim(ringMotionOf(state, listening))`. Hodnoty se čtou až při kreslení
  (`drawBehind`, `graphicsLayer`), animace jen překresluje.

**Pravidla:**
- Na obrazovce nejvýš jeden zdroj kruhů.
- Kruhy nikdy pod textem na bílé kartě ani přes částky.
- Zvýrazněné kruhy (zaostření, signál, vlna) jen v barvě stavu.

### 6.1 Pohyb: „Klid dýchá, práce plyne“

Kruhy jsou duhovka Iris a ukazují, co Iris právě dělá: když se dívá, zornice zaostří; když vidí podvod,
clona se zavře. Hýbou se jen na tmavých plochách: karta Iris, hero rozhodnutí a projektor. Shrnutí měsíce
(Aktivita), úvod a průvodce zůstávají statické. Matematika je port schváleného náhledu pohybu (funkce `P`, `Smooth`, `drawRings`) v `app/…/ui/IrisMotion.kt`.

| Pohyb | Kdy | Co se děje | Časování |
|---|---|---|---|
| `IDLE` | Připravená (Idle), odpověď, dopis, Zrušeno, chyba | kruhy stojí, záře pomalu dýchá (jas 0,72 → 1, poloměr 0,88 → 1), tečka dýchá s ní | 4,8 s, sinus |
| `LOOK` | Dívám se (Capturing) | kruhy plynou **dovnitř** a zjasní (linky ×1,7), záře se stáhne na 0,68; jeden limetkový zaostřovací kruh se stahuje z 0,8 na 0,14 vzdálenosti (alfa 0,34·sin πu); tečka pulzuje | 1,4 s/krok, náběh 0,4 s |
| `CHECK` | Kontroluji příjemce (Assessed) | kruhy stojí (linky ×1,4), záře 0,85; dva limetkové signály odcházejí od zdroje ven z 0,06 na 0,86 vzdálenosti (alfa 0,28·(1−u)), druhý o půl periody později; tečka „pinguje“ | 1,2 s |
| `LISTEN` | mikrofon poslouchá (Listening, „ano / ne“) | kruhy pomalu plynou **ven**, záře dýchá ±15 % | 2,4 s/krok |
| `WORK` | otisk, platím, čekám na banku | pomalé plynutí ven | 3 s/krok |
| `OPEN` | Zaplatit? (limetka i jantar), zpráva bez podezření | clona se otevře: rozestup 0,55 → 1 (easeOutCubic), záře 0 → 1, znak 0,85 → 1; pak klid, při poslechu `LISTEN` | 700 ms |
| `DONE` | Zaplaceno | `OPEN` + jedna limetková vlna od znaku ven (alfa 0,65 → 0), jen jednou | vlna 900 ms od 150 ms |
| `CLOSE` | Platbu jsem zastavila, podvodná zpráva, nahlášeno | clona cvakne: rozestup 1 + 0,6·e^(−8t)·cos(13,9t), znak 1 − 0,3·totéž, záře 0 → 1; pak klid, při poslechu `LISTEN` | záře 150 ms, doznění ~600 ms |

- **Plynulost:** při změně pohybu kruhy zůstanou na místě (posun fáze) a jas linek i poloměr záře se dolévají
  s časovou konstantou ~110 ms. Nedokončená clona (`OPEN`/`CLOSE`/`DONE`) doběhne, než naváže `LISTEN`.
- **Volám blízké osobě** (`CallingContact`): beze změny (`STILL`).
- **Karta Iris:** při změně nadpisu nový text najede o 4 dp zdola a rozsvítí se (240 ms, ease-out); průběžný
  přepis řeči se mění bez animace. Karta ↔ obrazovka rozhodnutí: prolnutí 150 ms.
- **Vlna „Poslouchám“** (`Waveform(animated = true)`): sloupce se vlní (výška 0,3 → 1, 1,2 s tam a zpět,
  posun 0,17 s na sloupec). Vlna v bublině „Iris: …“ je statická.
- **Odstranit animace** (systém `ANIMATOR_DURATION_SCALE == 0`, `LocalReduceMotion`): vše v klidové poloze,
  žádné smyčky ani přechody. Snímky (Roborazzi) běží stejně, aby byly deterministické.

## 7. Komponenty a obrazovky

Vzor pro všechny stavy toku:
- **Průběžné stavy** jsou na **kartě Iris** na Domů (`.ic.glow`, `StateCard` / `cardModel()` v `Components.kt`, `SpokenCard` v `NewCards.kt`). Patří sem Idle, Listening, Capturing, Assessed, Paying, AwaitingBankSignature, BankAnswer, Spoken, Cancelled a Failed.
- **Rozhodnutí a výsledky** jsou na celé obrazovce. Patří sem Asking, AwaitingBiometric, Done, Warned, CallingContact, Reported a ScamText. Obrazovka má tři části:
  - nahoře tmavé **hero** se stavovým znakem a kruhy;
  - pod ním světlý **list** s „Co Iris ví“ nebo „Proč“;
  - bublinu „Iris: …“ (stejná věta, jakou Iris říká nahlas) a tlačítka.
- **Barva hero podle rizika.** Hero je vždy tmavé, i ve světlém režimu.

  | Barva | Stavy |
  |---|---|
  | limetka | KNOWN, Zaplaceno |
  | jantar | NEW_RECIPIENT, UNUSUAL_AMOUNT, DUPLICATE, NAME_MISMATCH |
  | červená | REPORTED, Warned |

| Komponenta | CSS (mockup) | Compose | Stránka |
|---|---|---|---|
| Karta Iris | `.ic.glow` (+ `.dot`, `.wave`, `.finder`, `.b1`) | `StateCard` | 01, 02 |
| Hero + list | `.hero(.lime/.amber)` + `.sheet` | nový `DecisionScreen` | 02, 07 |
| Tlačítka | `.btn.pri/.sec2/.lime/.link` | `Button` / `OutlinedButton` s `AppShapes.small` | 01 |
| Řádek aktivity | `.list .it` (`.ico`, `.tt`, `.am`, `.st`) | `HistoryScreen` řádek | 05 |
| Shrnutí měsíce | `.sum.glow` | `HistoryScreen` hlavička (`MonthSummary`) | 05 |
| Detail události | `.dhead` + `.emb` + `.why` + `.kv` | detail v `HistoryScreen` | 05 |
| Štítky, čipy | `.badge`, `.chip` | | 01, 05 |
| Banner brýlí | `.banner.warn/.bad/.info` | `GlassesIssue` banner v `MainScreen` | 11 |
| Nastavení | `.set`, `.tg`, `.seg`, `.field`, `.prof` | `SettingsScreen` | 06 |
| Navigace | `.nav` (aktivní položka limetková) | `NavigationBar`, 3 záložky Domů / Aktivita / Nastavení | 02 |
| Projektor | `.frame.proj(.red/.amber)` | `DemoScreen` (dnes `DemoBackground`/`DemoAccent`) | 03 |

`BankConcept.kt` (koncept se štítkem KONCEPT) a `StatsScreen.kt` mají barvy natvrdo; převést na tokeny (P3).
Záložka „Přehled“ se přejmenuje na **Aktivita**.

## 8. Texty v UI

- Mluví „Iris:“ v ženském rodě („zastavila jsem“). Marii oslovuje „zaplatila jste“, blízká osoba Lenka / „Lence“.
- V UI nikdy „Strážce“ ani dřívější pracovní názvy. Účet vždy jen „… 4821“.
- Nikdy „je to bezpečné“, nikdy kdo účet vlastní (výjimka: ověřený transparentní účet).
- Částky s pevnou mezerou („1 249 Kč“), záporné s pravým minus „−“.
- Data v mockupech jen z demo scénářů (O2 1 249 Kč, Parkování Praha 7 200 Kč, Energie Plus 3 200 Kč …).

## 9. Přístupnost

Podrobně viz `docs/design/iris/09-pristupnost.html`.

- Text má kontrast alespoň 4,5:1.
- Stav je vždy vyjádřen slovem i ikonou.
- Dotyková plocha je alespoň 48 dp.
- Velké písmo je 1,25× a zapne se samo při systémovém písmu ≥ 1,3.
- Tmavý režim se řídí systémem.
- Vysoký kontrast: tmavší sekundární text (mut) a obrys karet 1,5 dp.
- Pohyb jen podle stavu Iris (kruhy, záře, tečka, vlna při poslechu, přechody; §6.1). Při „Odstranit animace“ je vše statické v klidové poloze, bez smyček; stav vždy nese i text.
- TalkBack čte řádek jako celek („Energie Plus, 3 200 korun, zastaveno …“); dekorace se nečtou.

## 10. Projektor, slidy, tisk

- **Projektor (`DemoScreen`):**
  - Tmavé plátno, kruhy z rohu.
  - Titulky „Iris: …“ mají alespoň 4 % výšky (43 px při 1080p), nejvýš 2 řádky.
  - Výsledkový pruh má 7 % výšky:

    | Pruh | Pozadí | Text |
    |---|---|---|
    | ZAPLACENO | limetka | grafitový |
    | PLATBA ZASTAVENA | červená | bílý |
    | PODVOD NAHLÁŠEN | – | – |
- **Slidy:** nová verze je v `docs/design/iris/slidy/slides.html` (obsah 13 slidů beze změny). Do `pitch/slides.html` se převezme až po schválení týmem (Krab).
- **Tisk:** kartičky pro porotu jsou ve stylu Iris. Rekvizity (QR platby, faktura Energie Plus, podvodná SMS) jsou **bez značky**, aby vypadaly jako skutečné dokumenty od třetích stran.

## 11. Postup implementace (návrh pořadí pro hackathon)

1. `Theme.kt`: barvy, `Semantic` (+ nová pole), Geist, typografie, tvary. K tomu ikona aplikace a `IrisMark`. Ověřit scény A a B na zařízení (checkpoint 19:00).
2. Karta Iris a hero obrazovky rozhodnutí (Asking / Done / Warned), Domů, navigace, `DemoScreen`.
3. Aktivita, detail, Nastavení a nové stavy (NAME_MISMATCH, ScamText, asistent).
4. Průvodce, bannery, drobnosti, koncept, statistiky (do so 01:30).

Po každém kroku:
- `./gradlew :core:test assembleDebug`;
- Roborazzi snímky (`./gradlew :app:recordRoborazziDebug`): světlý, tmavý, velké písmo a projektor.

## 12. Nechávám na implementaci

- **Rozmístění v Compose** (Column / LazyColumn, scroll).
- **Animace přechodu karta → hero.** Rozhodnuto: prolnutí 150 ms, hlavní přechod nese clona `OPEN`/`CLOSE` v hero (§6.1).
- **Hero obrazovky rozhodnutí: samostatná destinace, nebo překryv nad Domů?** Doporučení: překryv, ať zpět vede na Domů.
- **Kde přesně zobrazit „Potvrďte v Georgi“** (AwaitingBankSignature). Mockup je v `11-drobnosti.html`.

## 13. Otevřené otázky pro tým (z práce na návrzích)

**Krab (pitch)**
- Slide 12 („V produkci to není nová aplikace“) a konec slidu 7 („Strážce patří do bankovní aplikace“) odporují
  Iris jako samostatné aplikaci. Text slidů zůstal beze změny.
- Žluté štítky `[DOPLNIT …]` na slidech 1, 3, 10 a 11 čekají na čísla a zdroje.
- Smí rekvizita podvodné SMS napodobovat banku (případ LOOKALIKE_DOMAIN)? Tištěná SMS teď banku nenapodobuje
  (odesílatel ZASILKA-INFO, doména `.example`).
- Ověřit, že „Energie Plus s.r.o.“ není skutečná firma.

**Poppy (hlas, falešné odkazy)**
- Navržené věty (nejsou v `Phrases`):
  - NAME_MISMATCH: „Pozor. Jméno na QR kódu nesedí s údaji banky k tomuto účtu. Doporučuji neplatit. Chcete zavolat Lence?“
  - ScamText: „Pozor. Tahle zpráva má znaky podvodu: neznámý odkaz a nátlak na čas. Na odkaz neklikejte. Chcete zavolat Lence?“
- Další věty z návrhů ke kontrole:
  - „Jméno se liší“
  - FAQ ztracená karta
  - „Nenašla jsem nic podezřelého“
  - uvítání průvodce „Hlídá vaše platby. Vidí, co vidíte vy, a řekne vám to do ucha.“
- Text SMS z rekvizity (`tiskoviny/podvodna-sms.html`) použít i v testech `ScamTextScorer`.
- Nabídka platby u dopisu v `PaymentFlow` zatím není (dnes jen „zaplaťte v Georgi“).
- Co dělá „Nahlásit“ u zprávy? `reportFraud` bere jen `PaymentRequest`.

**JayJay (data)**
- FAKE_ENERGY v `DemoData` sladit s návrhy a fakturou:
  - Energie Plus, 3 200 Kč
  - účet 2400184821/2010 (… 4821)
  - VS 2611202601
- CLOSE_MATCH jako vlastní jantarová obrazovka „Jméno se liší“, nebo jen řádek pod Nový příjemce?

**Design / implementace**
- Barva pruhu JMÉNO NESEDÍ na projektoru: jantar podle pravidla, nebo červená, protože se v demu chová jako
  zastavená platba? Doporučení: červená (Warned), stejně jako hero „Platbu jsem zastavila“.
- Titulek upozornění pro Lenku: kód skládá „Upozornění pro Lenka“ (špatný pád). Návrh: „Marie: Iris zastavila platbu“.
- Portrét `DemoScreen`: `displayLarge` s `maxLines = 1` nejspíš usekne „PLATBA ZASTAVENA“; ověřit na zařízení.
- Styly z mockupů, které stojí za převzetí do `iris.css` / composable, jsou zatím lokální na stránkách s prefixy
  `.p02-` až `.p11-`:
  - SMS box
  - zaměřené pole `.field.on`
  - kostra průvodce
  - snackbar
  - průběhový pruh
  - pruhy projektoru
