# Hlas Iris (ElevenLabs)

Pořadí při mluvení (`app/.../voice/RecordedVoice.kt`, pro každou větu):

1. **nahrávka v aplikaci** – `app/src/main/assets/voice/<sha1>.mp3` podle `index.json`,
2. **cache v telefonu** – `files/voice-cache/<sha1>.mp3` (co už jednou přišlo z ElevenLabs),
3. **ElevenLabs online** (model `eleven_flash_v2_5`, timeout 1,5 s) – jen když platí `CloudVoicePolicy`:
   demo účet nebo sandbox ČS (nikdy ostrý účet Spořitelny), přepínač Nastavení → Hlas → „Hlas ElevenLabs (online)“, klíč v sestavení,
4. jinak **místní český hlas** telefonu (nejlepší nainstalovaný bez sítě, tempo 1,0, pauzy mezi větami).

Když chybí byť jedna věta, mluví celý text místní hlas (ne napůl dvěma hlasy). Do ElevenLabs jde jen text věty.

## Nastavení

Do `local.properties` (nikdy do commitu ani chatu):

```
elevenlabs.apiKey=…
elevenlabs.voiceId=…
# volitelně: elevenlabs.model=eleven_multilingual_v2  (nahrávky), elevenlabs.liveModel=eleven_flash_v2_5 (online)
```

## Nahrávky do aplikace

```bash
./gradlew :core:exportVoicePhrases     # tools/voice/phrases.txt + phrases-dated.txt (věty pro den pitche)
python3 tools/voice/gen_elevenlabs.py  # stáhne chybějící věty do assets/voice
./gradlew :core:test assembleDebug
```

Klíč nahrávky = SHA-1 normalizovaného textu (`VoiceText.key` v `:core`, stejně v Pythonu).
