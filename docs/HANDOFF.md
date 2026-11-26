# Předávka – pokračování na Macu

Tento dokument je pro Claude Code (a tým) při pokračování mimo cloudovou session. Kontext: `CLAUDE.md`,
`README.md`, `docs/DEMO.md`, `docs/PROGRESS.md`, `pitch/`.

## Stav (čt 26. 11. večer, APK v24)

Ověřeno na hardwaru (Pixel 10 + Ray-Ban Meta):
- celý tok jen s brýlemi: ťuknutí → fotka z brýlí → QR → Strážce → hlas → „ano“ (i mikrofonem brýlí) → otisk;
- platba přes **Payments API sandboxu ČS** (balanceCheck APPR → POST /my/payments → podpis DONE);
- dotaz na zůstatek ze sandboxu ČS (po opravě částek nad 10 mil. Kč);
- dvojí ťuknutí brýle posílají jako `KEYCODE_MEDIA_NEXT` (vždy po pauze session = 1× ťuknutí).

## Otevřené body (ověřit na zařízení)

1. **Dvojí ťuknutí → dotaz na banku** (v23): NEXT do 2 s po startu interakce přepne na askBank. Ověřit v logu
   řádek `dvojí ťuknutí … ms po startu`; případně upravit `DOUBLE_TAP_WINDOW_MS` v `MainViewModel`.
2. **Mikrofon brýlí (SCO):** fotka se dělá před přepnutím do SCO; pauzy z brýlí do 2,5 s po přepnutí se
   ignorují (`ROUTE_SETTLE_MS`). Na pódiu doporučen mikrofon telefonu („Připravit demo“).
3. **Zůstatek nejde do mínusu** (v24): kontrola nejdřív lokálně (LocalLedger), pak ČS balanceCheck.
4. **„Připravit demo“** vypíná mikrofon brýlí i platbu přes ČS – pokud je chcete na pódiu, zapnout znovu.
5. `NO_MATCH` v rozpoznávání při hluku – sledovat Statistiku zkoušek.

## Na Macu

- `local.properties` (není v gitu): `sdk.dir=/Users/<ty>/Library/Android/sdk` + `csas.apiKey`, `csas.clientId`,
  `csas.clientSecret`, `csas.sandbox=true` (hodnoty z developers.erstegroup.com → aplikace → Sandbox).
- Claude Code může sám: `./gradlew :core:test assembleDebug`, `adb install -r …`, `adb logcat -s DruheOci`.
  Tip: `adb logcat -G 16M` (Pixel má malou vyrovnávací paměť logu).
- Plugin s dokumentací Meta DAT: `claude plugin marketplace add meta/meta-wearables-dat-android` a
  `claude plugin install mwdat-android@mwdat-android-marketplace`.
- **Feature freeze** – jen opravy ze zkoušek (viz `CLAUDE.md`).
