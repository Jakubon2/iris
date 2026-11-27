# Video Iris – scénář sekundu po sekundě (Higgsfield)

*Pro Poppy · pitch v2, slide 2 · cíl **34 s**, 16:9, 1920 × 1080, 24 fps · návrh: `docs/superpowers/specs/2026-11-27-pitch-v2-design.md` §6*

**Pravidlo č. 1:** všechno, co Iris ve videu řekne nebo zahraje, musí být přesně to, co udělá aplikace.
Porotci si to po pitchi vyzkouší. Proto **nejdřív nahrát zvuk z aplikace, pak generovat obraz a stříhat podle zvuku.**

## Postup

1. **Zvuk z aplikace** (do 21:00) – viz níže. Změřit skutečné délky, podle nich doladit časy v tabulce.
2. **VO od Kraba** (do 21:00) a „Ne.“ od tebe.
3. **Marie v Higgsfieldu**: Soul ID nebo postava v Popcornu (3–5 obrázků stejné ženy: portrét, profil, ruce s telefonem).
4. **Klipy 1–7** podle promptů. Na každý klip 3–4 pokusy (kreditů je dost), vybrat nejlepší.
5. **Střih** podle zvuku, vložit obrazovky a titulky, štítek. Hrubý střih 22:30, **tvrdý strop 01:00**
   (jinak záloha: 3 statické obrázky a Krab to odvypráví živě).

## 1. Zvuk z aplikace

1. Nastavení → Pro vývojáře → **Připravit demo**. Profil Marie, blízká osoba Lenka.
2. Spustit nahrávání: `scrcpy -s 56101FDCR00156 --record iris-zvuk.mp4 --audio-source=output`
3. Ťuknout a namířit na **nahlášený parkovací QR** (`print/rekvizity.pdf`, strana 2). Iris řekne stejnou větu,
   jakou chceme ve videu (nahlášený účet).
4. Na „Chcete zavolat Lence?“ odpovědět **„Ne.“** (nebo hlasitost dolů v demo režimu).
5. Z nahrávky vystřihnout tyto stopy:

| Stopa | Co to je | Odhad délky |
|---|---|---|
| `tón-start` | `Tone.LISTENING` hned po ťuknutí | ~0,4 s |
| `tón-mam-to` | `Tone.GOT_IT`, QR nalezen | ~0,3 s |
| `tón-varovani` | `Tone.WARNING` | ~0,6 s |
| `iris-varovani` | „Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit. Chcete zavolat Lence?“ (pomalu, 0,75) | **~13 s – změřit** |
| `iris-nic` | „Dobře. Nic jsem nezaplatila.“ | ~2,2 s |

Iris po ťuknutí **neříká „Moment.“** – jen tón. Nepřidávat žádná slova, která aplikace neříká.

**VO (Krab, klidně, pomalu, bez dramatu):**
- `vo-1` „Tohle je paní Marie. Právě jí přišel QR kód na platbu, se kterou si není jistá.“ (~6 s)
- `vo-2` „Tohle je Iris.“ (~1,2 s)
- `vo-3` „Stačí jedno ťuknutí.“ (~1,5 s)

**Marie (Poppy):** `marie-ne` „Ne.“ – klidně, rozhodně, ne vyděšeně (~0,5 s).

## 2. Sekunda po sekundě

| Čas | Obraz | Zvuk | Titulek |
|---|---|---|---|
| 0:00,0 | **Klip 1** začíná: Marie u stolu, telefon těsně u obličeje | tichý podkres kuchyně (hodiny, ptáci za oknem) | – |
| 0:00,3 | pomalý nájezd na tvář | `vo-1` začíná | „Tohle je paní Marie.“ |
| 0:02,0 | mžourá, mírně se mračí | `vo-1` pokračuje | „Právě jí přišel QR kód na platbu, se kterou si není jistá.“ |
| 0:06,5 | **střih → Klip 2**: odkládá telefon, bere brýle | – | – |
| 0:07,2 | nasazuje si brýle | `vo-2` | „Tohle je Iris.“ |
| 0:09,0 | **střih → Klip 3**: detail z profilu, prst u nožičky | `vo-3` | „Stačí jedno ťuknutí.“ |
| 0:10,4 | prst ťukne | – | – |
| 0:10,6 | – | `tón-start` | – |
| 0:11,0 | **střih → Klip 4a (pohled z očí)**: ruce zvedají telefon, na displeji e-mail s QR, **rozmazaný střed** | – | – |
| 0:11,9 | telefon se ustálí | `tón-mam-to` | – |
| 0:12,3 | – | `tón-varovani` | – |
| 0:12,9 | displej stále, jemné pohupování hlavy, **rozmazaný střed** | `iris-varovani` začíná: „Pozor.“ | „Iris: Pozor.“ |
| 0:13,9 | – | „Tomuto účtu jste nikdy neplatila“ | „Iris: Tomuto účtu jste nikdy neplatila“ |
| 0:17,1 | – | „a jiní klienti ho nahlásili jako podvodný.“ | „a jiní klienti ho nahlásili jako podvodný.“ |
| 0:17,5 | **plynule → Klip 4b** (stejný záběr, téměř bez pohybu), pomalý digitální nájezd na QR | `iris-varovani` pokračuje | ↑ |
| 0:21,8 | QR uprostřed obrazu, rozmazaný | „Doporučuji neplatit.“ | „Iris: Doporučuji neplatit.“ |
| 0:24,3 | – | „Chcete zavolat Lence?“ | „Iris: Chcete zavolat Lence?“ |
| 0:26,2 | konec varování | – | ↑ |
| 0:26,4 | **střih → Klip 5**: ruce pomalu sklápějí telefon ke stolu | – | – |
| 0:26,6 | telefon klesá | `marie-ne` | „Marie: Ne.“ |
| 0:27,4 | pohled sklouzne k oknu | `iris-nic` (do ~0:29,6) | „Iris: Dobře. Nic jsem nezaplatila.“ |
| 0:29,8 | **střih → Klip 6 (bez AI)**: grafitová plocha, telefon s obrazovkou „Platbu jsem zastavila“ | jemný dozvuk | – |
| 0:30,9 | prolnutí na Aktivitu „Zastaveno · nahlášený účet“ | – | – |
| 0:31,9 | **střih → Klip 7**: Marie odloží telefon displejem dolů, napije se čaje, lehký úsměv | podkres | – |
| 0:33,5 | prolnutí do grafitové `#0F1113` | podkres doznívá | – |
| 0:34,0 | konec, další klik → slide 3 | ticho | – |

Časy jsou odhad podle rychlosti hlasu v aplikaci (varování 0,75, ostatní 0,85). Když `iris-varovani` vyjde jinak
než ~13,3 s, posune se všechno od 0:26,2. Klip 4b se natáhne nebo zkrátí.
Stejná tabulka po sekundách a časová osa po stopách: `docs/pitch-v2/video-higgsfield.pdf`.
Video má 34 s, ubírá tedy 2 s z rezervy pitche. To je v pořádku.

## 3. Prompty pro Higgsfield

**Marie (Soul ID / Popcorn, referenční obrázky):**
```
Portrait of Marie, a 66-year-old Czech woman, short silver-grey hair, soft wrinkles, kind but tired eyes,
warm beige knitted cardigan over a light blouse, small pearl earrings, natural skin texture, no makeup look,
soft morning window light, photorealistic, 35mm film look
```
Vygenerovat 3–5 variant (zepředu, z profilu, ruce s telefonem) a natrénovat / zamknout postavu.

**Ke každému klipu připsat na konec (styl):**
```
photorealistic, cinematic, 35mm film look, soft natural morning window light, shallow depth of field,
muted warm palette, subtle film grain, no text, no logos, no watermarks, no subtitles
```

### Klip 1 · 0:00–0:06,5 · generovat 8 s
```
Medium close-up of Marie sitting at a small tidy kitchen table in a Prague apartment, by a window.
She holds a black smartphone very close to her face, about 15 cm away, squinting and slightly frowning,
trying to read the screen. The phone screen faces away from the camera. A ceramic mug of tea with gentle
steam on the table, plants on the windowsill. Slow gentle push-in on her face.
```
Displej je otočený od kamery, takže tady se nic nevkládá.

### Klip 2 · 0:06,5–0:09 · generovat 5 s
```
Close-up, same kitchen. Marie puts the phone down on the table, picks up a pair of classic black
wayfarer-style smart glasses with a tiny camera lens in the top front corner of the frame, no logos,
and puts them on, calm and deliberate. Static camera.
```

### Klip 3 · 0:09–0:11 · generovat 5 s
```
Extreme close-up, side profile of Marie wearing black wayfarer-style smart glasses. Her index finger
lightly taps the right temple arm of the glasses once. Static camera, very shallow depth of field.
```
Hlídat: pět prstů, ťuknutí na nožičku (ne na sklo), brýle stejné jako v klipu 2.

### Klip 4a · 0:11–0:17,5 · generovat 8 s
```
First-person POV shot through smart glasses: looking down at an older woman's hands holding a black
smartphone at chest height above a kitchen table, mug of tea at the edge of frame. The phone screen is
a flat, evenly lit solid chroma-key green, no reflections. The hands raise the phone slightly and then
hold it still. Very subtle natural head sway. Slightly wide-angle lens like a glasses camera.
```

### Klip 4b · 0:17,5–0:26,4 · generovat 10 s
```
Same first-person POV through smart glasses, the older woman's hands hold the black smartphone still
above the kitchen table, screen flat solid chroma-key green, almost no movement, only a tiny breathing sway.
```
Když 4b nevyjde, prodloužit konec 4a zpomalením a pomalým digitálním nájezdem.

### Klip 5 · 0:26,4–0:29,8 · generovat 5 s
```
Same first-person POV through smart glasses. The hands slowly lower the phone towards the table, screen
turning away, and the view drifts up to the bright kitchen window. Calm, relieved pace.
```

### Klip 6 · 0:29,8–0:31,9 · bez AI
Grafitová plocha a obrazovky Iris, viz Střih.

### Klip 7 · 0:31,9–0:34 · generovat 5 s
```
Wide shot of the kitchen. Marie, wearing the black smart glasses, places her phone face-down on the
table, takes a sip of tea and gives a small relieved half-smile toward the window. Static camera.
```

**U každého pokusu kontrolovat:** stejná Marie (obličej, vlasy, svetr), stejné brýle, 5 prstů,
žádný text ani logo v obraze, displej opravdu jednolitě zelený (klipy 4a, 4b).

## 4. Střih

- **E-mail na zelený displej (klipy 4a, 4b):** obrázek od designu, rozměr displeje telefonu. Odesílatel „Energie Praha“
  (fiktivní, Mariin dodavatel z demo dat), předmět „Nedoplatek za elektřinu – uhraďte do zítřka“, velký QR kód.
  Žádná skutečná firma ani doména. Vložit přes corner pin / sledování rohů (CapCut, DaVinci).
- **Slabý zrak (klipy 4a, 4b):** rozmazaný střed obrazu a tmavší vinětace. Kruhová maska uprostřed s rozostřením,
  QR zůstane rozpoznatelný jako tvar, text nečitelný. Porota vidí to, co vidí Marie.
- **Klip 6 (bez AI):** grafitová plocha `#0F1113`, uprostřed telefon s obrazovkou
  `docs/design/iris/png/02-tok-platby/13-b2-platbu-jsem-zastavila.png`, prolnutí na
  `docs/design/iris/png/05-aktivita/04-zastaveno-nahlaseny-ucet.png`. Pokud už aplikace vypadá stejně,
  použít skutečné snímky: `adb exec-out screencap -p > obrazovka.png`.
- **Titulky:** natvrdo, Geist 500 (`docs/design/iris/slidy/fonts/`), bílé na grafitovém pruhu dole, jako projektor.
  Iris „Iris: …“, Marie „Marie: …“, VO bez jména. Max. 2 řádky, čitelné ze zadní řady.
- **Štítek** „Ilustrační video“ vlevo nahoře, malý, bílý na 60 %.
- **Zvuk:** hlas a tóny nahlas a čistě, podkres tiše. Žádná známá hudba.
- **Export:** H.264, 1920 × 1080, 24 fps, `iris-spot.mp4`. Na Mac technika, **necommitovat** (velikost).
  Přehrát z Macu offline, bez internetu.

## Hotovo, když

- [ ] Věty a tóny Iris jsou nahrané z aplikace, ne napsané znovu.
- [ ] Délka 33–35 s.
- [ ] Marie i brýle vypadají ve všech klipech stejně, v obraze není žádný AI text ani logo.
- [ ] QR v e-mailu je vidět, text e-mailu nečitelný (slabý zrak).
- [ ] Titulky se dají přečíst ze zadní řady, štítek „Ilustrační video“ je vidět.
- [ ] Video jde přehrát na Macu technika bez internetu.
