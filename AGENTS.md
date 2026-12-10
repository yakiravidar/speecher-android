# Installing Speecher: notes for AI assistants (Claude, Codex, …) and developers

Your user wants Speecher on their Android phone. Prefer the ready-made APK and use the source only as a fallback.

## 1. Easiest: the user installs the APK on the phone

Send them to the install steps in [README.md](README.md) (also in [Hebrew](README.he.md) and [Spanish](README.es.md)).
The APK is at `https://github.com/yakiravidar/speecher-android/releases/latest/download/Speecher.apk`.

## 2. Install from a computer with adb

1. On the phone, the user enables *Developer options* (tap *Build number* 7 times), then *Wireless debugging*.
   Alternatively they can turn on *USB debugging* and plug in a cable.
2. Wireless: the user opens *Wireless debugging → Pair device with pairing code* and reads you the IP:port and the code.
   Run `adb pair <ip:pairport> <code>`, then `adb connect <ip:port>`, using the port shown on the main *Wireless debugging* screen.
3. Download the APK, then run `adb -s <device> install -r Speecher.apk`.
4. **The user does the rest on the phone** (steps 2–6 in the README): paste their own Groq key, allow the microphone,
   and turn on *Speecher – מיקרופון צף* under Accessibility and/or the Speecher keyboard.
   Don't enable the IME or accessibility service with `adb shell settings` or `ime enable`. That skips Android's
   own consent screens, which the user should see. Never ask the user to paste their API key into the chat.

## 3. Build from source

Requirements: JDK 17, Android SDK with platform 35 (`sdk.dir` in `local.properties` or `ANDROID_HOME`). The Gradle wrapper is included.

```
./gradlew assembleRelease        # Windows: gradlew.bat assembleRelease
```

- Without `keystore.properties` the release APK is **unsigned** and won't install. Either build
  `assembleDebug` (signed with the Android debug key), or create a keystore and a `keystore.properties`
  next to `settings.gradle`:
  ```
  storeFile=../my.keystore
  storePassword=…
  keyAlias=…
  keyPassword=…
  ```
- No third-party dependencies; only Android framework APIs.

## How it works (for debugging)

| File | Role |
|---|---|
| `GroqClient.java` | Groq speech-to-text (model in `GroqClient.MODEL`, `verbose_json`, no `language` = auto-detect; only he/en/es accepted) and translation through Groq chat (`qwen/qwen3.8-27b`, fallback `openai/gpt-oss-120b`). Also `punctuate()` (cleanup pass, output length guarded) and `translateScreen()`. Sends `User-Agent: Speecher/1.1`, because Cloudflare blocks default library agents with 403/1010. Plain Java, so it can be tested on a PC JVM. |
| `FloatingMicService.java` | Accessibility service. Draws the floating mic over the nav-bar corner when another keyboard is open. Tap starts/stops, long press opens the translate menu, drag moves it. Inserts text with `ACTION_PASTE`, falling back to `ACTION_SET_TEXT`. |
| `Speech.java` | Shared pipeline: PCM → AAC/m4a (`AacEncoder`, falls back to WAV) → transcribe with the personal dictionary as `prompt` → translate or punctuate. |
| `ScreenTranslator.java` | The "T" overlay (owned by `FloatingMicService`): collects visible text from app windows via the accessibility tree and translates it in a panel. |
| `ShareActivity.java` | `ACTION_SEND audio/*` target: transcribes shared voice messages (WhatsApp opus/ogg etc.). |
| `InterpreterActivity.java` | Face-to-face interpreter: two halves (top rotated 180°), record → transcribe → translate → TextToSpeech. |
| `SecretStore.java` | Groq key encrypted with AES-GCM in the Android Keystore; migrates the old plain pref. |
| `UpdateChecker.java` | Daily check of GitHub `releases/latest`; Settings shows a download button when newer. |
| `SpeecherIME.java` | The dictation keyboard (InputMethodService). |
| `Recorder.java` | 16 kHz mono PCM capture. |
| `SettingsActivity.java` | Setup screen (Hebrew UI). |
