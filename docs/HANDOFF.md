# Předávka – přechod na jiný Claude účet (pá 27. 11. 2026)

Stav větve `jayjay/iris-ui` (pushnutá na `github`). Na `main` se **nic nesloučilo** – až po testu na telefonu.

## Hotovo na `jayjay/iris-ui`
- Celý vzhled Iris (Domů / Aktivita / Nastavení, rozhodovací obrazovky, projektor, průvodce, ikona, Geist).
- „Strážce“ pryč z textů UI, demo data podle návrhu (Energie Plus, …4821), QR z větší dálky (víceúrovňové čtení,
  režimy focení `adb shell setprop debug.iris.capture STREAM_MEDIUM|STREAM_HIGH|PHOTO_LARGE|PHOTO_FULL`).
- Dvojité ťuknutí přes DAT Inputs (`InputEvent.Select`) → otázka bance. V logu hledat `inputs událost`.
- Výzva po dvojitém ťuknutí jen **„Ptejte se.“**; příklady jen na „Co umíš?“ a při nepochopení (commit ad0a2a6).
- Na Pixelu je nainstalovaná `releases/iris-v25.apk` (po odinstalaci → znovu průvodce a registrace brýlí).

## Rozpracováno (subagenti ve worktree – po přechodu účtu skončí, práci ověřit/dokončit)
| Větev | Worktree | Co |
|---|---|---|
| `iris-hlas` | `.claude/worktrees/agent-aad5ee51d81654fa8` | Lepší hlas: nejlepší lokální český hlas (bez síťových), tempo 1,0, pauzy. **ElevenLabs na všechno**: pořadí asset mp3 → cache v telefonu → ElevenLabs online (flash, timeout 1,5 s) → lokální TTS. Online jen s demo bankou (FakeAccountData) + přepínač „Hlas ElevenLabs (online)“. Klíč `elevenlabs.apiKey` / `elevenlabs.voiceId` v `local.properties` → BuildConfig. Export vět `tools/voice/phrases.txt`, generátor `tools/voice/gen_elevenlabs.py`, `tools/voice/README.md`. |
| `iris-tutorial` | `.claude/worktrees/agent-aee9bbe03a6466362` | `ui/Tutorial.kt` „Co Iris umí“: 5 lekcí (platba, varování, otázka bance, dopis/cenovka, zastavit), mluvené, „Zopakovat/Další/Zpět/Vyzkoušet“. Cvičení přes `PHONE_SAMPLE` + FakeBank, pak obnoví nastavení. Karta na Domů, řádek v Nastavení, nabídka po průvodci, pokrok v SharedPreferences. |

Zkontroluj: `git log --oneline jayjay/iris-ui..iris-hlas`, totéž pro `iris-tutorial`, a `git -C <worktree> status`.
Nekomitnutá práce zůstává ve worktree – dokonči ji tam (build `./gradlew :core:test assembleDebug`), commitni
s prefixem `voice:` / `ui:`.

## Další kroky
1. Dokončit/ověřit `iris-hlas` a `iris-tutorial`, sloučit do `jayjay/iris-ui`
   (před merge `git checkout -- docs/screenshots && git clean -fdq docs/screenshots`), build, push.
2. JayJay: účet ElevenLabs, český ženský hlas, do `local.properties` `elevenlabs.apiKey=…`, `elevenlabs.voiceId=…`
   (klíč nikdy do chatu ani commitu). Pak `python3 tools/voice/gen_elevenlabs.py` a rebuild.
3. Připojit Pixel (`56101FDCR00156`), `NO_INSTALL=0 tools/release.sh "popis"` (nebo `adb install -r`).
   Pozor: v telefonu málo místa (~700 MB).
4. Test na telefonu: scéna A (O2 → ano → otisk → Zaplaceno), scéna B (parkování → varování → Lenka),
   Energie Plus (jméno nesedí), dvojité ťuknutí → „Ptejte se.“, „Co umíš?“, tutoriál, hlas ElevenLabs,
   QR z dálky (režimy výše). Log: `adb -s 56101FDCR00156 logcat -s Iris`.
5. Po testu (rozhoduje JayJay): merge `jayjay/iris-ui` → `main`.

## Otevřené body týmu
- Parkování: spec 7 200 Kč × mockupy 80 Kč (necháno 80 Kč).
- Poznámka na faktuře ještě obsahuje „Strážce“; obrazovka CLOSE_MATCH „Jméno se liší“ nerozhodnuta.
- Krab: ověřit, že „Energie Plus s.r.o.“ není skutečná firma.
- `ScamText` se z toku ještě nevyvolá (Poppy).
- Měnili jsme cizí soubory – říct týmu: `MainViewModel.kt`, `Phrases.kt`, `PaymentFlow.kt`, `Components.kt`,
  `build.gradle.kts`, `libs.versions.toml`.

## Startovní prompt pro nový účet
```
Jsem JayJay (release captain) na hackathonovém projektu Iris v ~/druhe-oci, větev jayjay/iris-ui.
Přečti CLAUDE.md a docs/HANDOFF.md. Pokračuj bodem „Další kroky“ 1: zkontroluj větve iris-hlas
a iris-tutorial (a jejich worktree v .claude/worktrees), dokonči rozpracované, ověř build
./gradlew :core:test assembleDebug, slouč do jayjay/iris-ui a pushni na remote github.
Pak mi řekni, ať připojím Pixel, a nainstaluj. Na main nesloučuj bez mého souhlasu.
```
