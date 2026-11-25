# Snímky obrazovek (Robolectric + Roborazzi, bez telefonu)

Generují se na JVM se skutečným `MainViewModel` a demo daty (vzorový obrázek, falešná čtečka QR, tichý hlas, bez otisku).

```bash
./gradlew :app:recordRoborazziDebug          # všechny snímky → docs/screenshots/
./gradlew :app:recordRoborazziDebug --tests "*PhoneLight*"   # jen jedna varianta
```

Testy: `app/src/test/java/cz/druheoci/screens/` (`AppScreens` – telefon světlý/tmavý/velké písmo, `DemoProjector` – projektor).
Robolectric si poprvé stahuje `android-all-instrumented` (~200 MB) z Maven Central do `~/.m2`.

Problémy nalezené při prohlídce: [ISSUES.md](ISSUES.md).

## Telefon – světlý motiv

### `light_01_domu.png`

<img src="light_01_domu.png" width="270">

### `light_02_otazka_O2.png`

<img src="light_02_otazka_O2.png" width="270">

### `light_03_varovani_podvod.png`

<img src="light_03_varovani_podvod.png" width="270">

### `light_04_zaplaceno.png`

<img src="light_04_zaplaceno.png" width="270">

### `light_05_ranni_prehled.png`

<img src="light_05_ranni_prehled.png" width="270">

### `light_06_pruvodce_1.png`

<img src="light_06_pruvodce_1.png" width="270">

### `light_06_pruvodce_2.png`

<img src="light_06_pruvodce_2.png" width="270">

### `light_06_pruvodce_3.png`

<img src="light_06_pruvodce_3.png" width="270">

### `light_06_pruvodce_4.png`

<img src="light_06_pruvodce_4.png" width="270">

### `light_06_pruvodce_5.png`

<img src="light_06_pruvodce_5.png" width="270">

### `light_06_pruvodce_6.png`

<img src="light_06_pruvodce_6.png" width="270">

### `light_07_nastaveni.png`

<img src="light_07_nastaveni.png" width="270">

### `light_08_prehled.png`

<img src="light_08_prehled.png" width="270">

### `light_09_statistika.png`

<img src="light_09_statistika.png" width="270">

### `light_10_koncept_prehled.png`

<img src="light_10_koncept_prehled.png" width="270">

### `light_11_koncept_strazce.png`

<img src="light_11_koncept_strazce.png" width="270">

### `light_12_koncept_nastaveni.png`

<img src="light_12_koncept_nastaveni.png" width="270">

## Telefon – tmavý motiv

### `dark_01_domu.png`

<img src="dark_01_domu.png" width="270">

### `dark_02_otazka_O2.png`

<img src="dark_02_otazka_O2.png" width="270">

### `dark_03_varovani_podvod.png`

<img src="dark_03_varovani_podvod.png" width="270">

### `dark_04_zaplaceno.png`

<img src="dark_04_zaplaceno.png" width="270">

### `dark_05_ranni_prehled.png`

<img src="dark_05_ranni_prehled.png" width="270">

### `dark_06_pruvodce_1.png`

<img src="dark_06_pruvodce_1.png" width="270">

### `dark_06_pruvodce_2.png`

<img src="dark_06_pruvodce_2.png" width="270">

### `dark_06_pruvodce_3.png`

<img src="dark_06_pruvodce_3.png" width="270">

### `dark_06_pruvodce_4.png`

<img src="dark_06_pruvodce_4.png" width="270">

### `dark_06_pruvodce_5.png`

<img src="dark_06_pruvodce_5.png" width="270">

### `dark_06_pruvodce_6.png`

<img src="dark_06_pruvodce_6.png" width="270">

### `dark_07_nastaveni.png`

<img src="dark_07_nastaveni.png" width="270">

### `dark_08_prehled.png`

<img src="dark_08_prehled.png" width="270">

### `dark_09_statistika.png`

<img src="dark_09_statistika.png" width="270">

### `dark_10_koncept_prehled.png`

<img src="dark_10_koncept_prehled.png" width="270">

### `dark_11_koncept_strazce.png`

<img src="dark_11_koncept_strazce.png" width="270">

### `dark_12_koncept_nastaveni.png`

<img src="dark_12_koncept_nastaveni.png" width="270">

## Telefon – velké písmo (1,6×)

### `bigfont_01_domu.png`

<img src="bigfont_01_domu.png" width="270">

### `bigfont_02_otazka_O2.png`

<img src="bigfont_02_otazka_O2.png" width="270">

### `bigfont_03_varovani_podvod.png`

<img src="bigfont_03_varovani_podvod.png" width="270">

### `bigfont_04_zaplaceno.png`

<img src="bigfont_04_zaplaceno.png" width="270">

### `bigfont_05_ranni_prehled.png`

<img src="bigfont_05_ranni_prehled.png" width="270">

### `bigfont_06_pruvodce_1.png`

<img src="bigfont_06_pruvodce_1.png" width="270">

### `bigfont_06_pruvodce_2.png`

<img src="bigfont_06_pruvodce_2.png" width="270">

### `bigfont_06_pruvodce_3.png`

<img src="bigfont_06_pruvodce_3.png" width="270">

### `bigfont_06_pruvodce_4.png`

<img src="bigfont_06_pruvodce_4.png" width="270">

### `bigfont_06_pruvodce_5.png`

<img src="bigfont_06_pruvodce_5.png" width="270">

### `bigfont_06_pruvodce_6.png`

<img src="bigfont_06_pruvodce_6.png" width="270">

### `bigfont_07_nastaveni.png`

<img src="bigfont_07_nastaveni.png" width="270">

### `bigfont_08_prehled.png`

<img src="bigfont_08_prehled.png" width="270">

### `bigfont_09_statistika.png`

<img src="bigfont_09_statistika.png" width="270">

### `bigfont_10_koncept_prehled.png`

<img src="bigfont_10_koncept_prehled.png" width="270">

### `bigfont_11_koncept_strazce.png`

<img src="bigfont_11_koncept_strazce.png" width="270">

### `bigfont_12_koncept_nastaveni.png`

<img src="bigfont_12_koncept_nastaveni.png" width="270">

## Projektor 1920×1080 (demo režim)

### `demo_01_klid.png`

<img src="demo_01_klid.png" width="480">

### `demo_02_platba_zastavena.png`

<img src="demo_02_platba_zastavena.png" width="480">

### `demo_03_otazka.png`

<img src="demo_03_otazka.png" width="480">

### `demo_04_zaplaceno.png`

<img src="demo_04_zaplaceno.png" width="480">
