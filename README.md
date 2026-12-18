# Ibis Voice Coach v3 — Huawei Nova 7i (Compile-fix + Smooth run)

## APK banabar niyom (PC lagbe na)
1. Zip unzip kore GitHub-e notun repo baniye shob file upload koro (`.github` folder soho).
2. Repo-r **Actions** tab > **Build Android APK** > **Run workflow**.
3. 3-5 minute pore **Artifacts** theke `IbisVoiceCoach-Nova7i-debug-apk` download kore install koro.
   (Build fail korle Actions-er lal step-er log amake pathao.)

## v3-e ki ki thik hoyeche
**Build bhange dito (compile error):**
- `FloatingOverlayService.kt`: nosto/duplicate import (`ContextCompatChannel`, `ContextCompatManager`) + `NotificationChannel`/`NotificationManager` import chilo na.
- `VideoStepLearner.kt`: prompt-er vitore `"` escape kora chilo na (syntax error).

**Runtime bug:**
- Stop chapar pore text/voice command kaj korto na (`stopRequested` reset hoto na).
- Auto All 41 step 0.6 sec-e uriye dito, voice kete jeto. Ekhon: tap/stroke step nijei kore, GUIDE_ONLY step-e pura bole tomar jonno thame.
- Run Step-e screen-e porer step dekhato, kintu voice agerta bolto. Thik kora + **Prev** button.
- Auto All duibar chaple duto loop cholto.
- Overlay panel gesture-er upor boshe thakle gesture atkate parto (gesture-er somoy panel touch-through).
- Keyboard khola obosthay Back/canvas atke jeto (bairer tap-e focus chere dey ekhon, keyboard-er Send key kaj kore).
- Mic: ibisPaint X-e giye record korle silent hoto (Android 11+ microphone foreground type lagbe). Audio format `audio/aac` kora hoyeche (Gemini support kore).
- Android 14-e mic permission chara service crash korto.
- Android 11+-e ibisPaint X khuje paoa jeto na (`<queries>` chilo na); TTS engine-o na.
- TTS: Banglish text-er jonno English-India voice (Bangla voice Nova 7i-te nai).

**Gemini:**
- Model `gemini-2.5-flash` purano hoye jachche; ekhon `gemini-3.8-flash` > `3.5-flash` > `2.5-flash` auto-fallback.
- API key URL theke header-e (error-e leak hobe na); JSON mode on; bhalo error message (key vul / limit sesh / block).
- Video theke 16 ta frame (age 10), timestamp soho.

**Notun:** learned step phone-e save thake (EMUI app kill korle haray na), Huawei battery button (3b), Android 13+ notification permission.

## Nova 7i-te smooth cholar jonno (khub dorkari)
- Main app > button **3b** > `Ibis Voice Coach` > **Manage manually** > Auto-launch, Secondary launch, Run in background — tinta ON.
- Settings > Accessibility > **Ibis Voice Coach** ON.
- Preset-e shob step GUIDE_ONLY, tai Run/Auto dile se bole dey, tumi ibisPaint X-e kaj korbe.
