# Speecher for Android: talk instead of typing

**English** · [עברית](README.he.md) · [Español](README.es.md)

Speecher turns your voice into text in any app: WhatsApp, Gmail, notes, anything with a text box.
Speak **Hebrew, English or Spanish** and it writes exactly what you said, in the language you said it.
It never translates unless you ask it to.

▶ **Demo videos:** [English](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-en.mp4) ·
[עברית](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-he.mp4) ·
[Español](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-es.mp4)

⬇ **Download:** [Speecher.apk](https://github.com/yakiravidar/speecher-android/releases/latest/download/Speecher.apk)

<p>
<img src="docs/screenshots/floating-mic.png" width="240" alt="Floating mic while recording">
<img src="docs/screenshots/translate-menu.png" width="240" alt="Translate menu">
<img src="docs/screenshots/translation.png" width="240" alt="Translated message">
</p>
<sub>Pictures are frames from the demo video.</sub>


## What it does

- **Floating mic.** A small mic button sits in the bottom-right corner whenever your normal keyboard is open.
  Tap it, talk, and tap again. The text appears in the box you're typing in, with no keyboard switching.
  While it listens, the button shows a live sound graph.
- **Translate while you talk.** Long-press the floating mic and pick **E** (English), **S** (Español) or **H** (עברית).
  Speak in any of the three languages and the message comes out in the one you picked.
  The letter stays on the button so you always know which mode you're in. Pick "בלי תרגום" (no translation) to turn it off.
- **Speecher keyboard.** A full-screen dictation keyboard with one big mic. Hold it to talk, or tap to start and tap to stop.
  It has space, backspace and enter keys, plus a button back to your normal keyboard.
- **Fast.** Transcription takes about a second, using Groq's cloud AI.
- **Clipboard too.** Every dictation is also copied, so it's never lost.
- **Smart punctuation** *(new in 1.1)*. Periods, commas and question marks are added for you, and "um"s are dropped.
- **Voice messages to text** *(new)*. In WhatsApp (or Telegram, or any app), long-press a voice message → Share →
  **Speecher · תמלול**. You get the text, with buttons to translate, copy or share it.
- **Translate the screen** *(new)*. A small **T** button at the top right translates whatever text is on the screen
  into Hebrew, English or Spanish. Long-press it to change the language. It can be turned off in settings.
- **Interpreter** *(new)*. Long-press the Speecher icon → **מתורגמן** (or open it from settings) for face-to-face
  conversations: put the phone between you, each side taps and talks, and the other side sees the translation in big
  letters and hears it read aloud. Tap your own text to fix the transcription, and the corrected translation is read again.
- **Live sound wave** *(new in 1.2)*. While you record, an elegant blue wave shows above where you type. Its background
  goes from see-through to black with a slider in settings.
- **Light mode** *(new in 1.2)*. Settings → **עיצוב** (design): dark, or light like Samsung's own screens.
- **My dictionary** *(new)*. List names and words it gets wrong, and transcription will spell them your way.
- **Smaller uploads and update notices** *(new)*. Recordings are compressed (about 7× smaller) so mobile data is faster,
  and the app tells you when a new version is out: tap the button at the top of Speecher's settings, download it and
  install over the old one. Your key and settings are kept.

## Install (about 5 minutes)

You need an Android phone (Android 10 or newer) and a free Groq API key.

1. **Download** [Speecher.apk](https://github.com/yakiravidar/speecher-android/releases/latest/download/Speecher.apk) on the phone and open it.
   If Android asks, allow your browser or file manager to install apps. If Play Protect warns about an unknown app,
   choose **Install anyway**. The app isn't on the Play Store, which is why the warning appears.
2. **Get a free Groq key** at [console.groq.com/keys](https://console.groq.com/keys): sign in, tap *Create API Key*
   and copy it.
3. **Open Speecher.** Tap **הדבק** (paste), then **שמור ובדוק** (save & test). It should say the key works.
4. Tap **אפשר מיקרופון** (allow microphone).
5. **Floating mic:** tap **הפעל בנגישות** (turn on in Accessibility), then *Installed apps* → **Speecher – מיקרופון צף** → On.
   - If the switch is greyed out, Android is blocking apps installed outside the Play Store from using Accessibility.
     Go to *Settings → Apps → Speecher → ⋮ (top right) → Allow restricted settings*, then try again.
6. *(Optional)* **Speecher keyboard:** tap **הפעל בהגדרות** (turn on in settings) and switch on Speecher.

Then open any chat, tap the text box, and tap the little mic in the corner.

> The app's own screens are in Hebrew. The steps above give the English meaning of each button.

## Privacy: what leaves your phone

- Your **voice recording** is sent to **Groq** to be turned into text, using your own key. Nothing is stored by Speecher.
- In **translate mode**, and for **smart punctuation**, the transcribed **text** is also sent to a Groq language model.
- The **floating mic** is an Accessibility service. It looks at where the keyboard is on screen and at the
  text box you're typing in, so it can place the button and insert your text. Only when you tap the **T** button
  does it read the text on the screen at that moment and send it to Groq to translate.
- Voice messages you share to Speecher are sent to Groq to be transcribed.
- Once a day the app asks GitHub whether a newer version exists. Nothing about you is sent.
- Your Groq key is saved only on your phone, encrypted with the Android Keystore.

## Tested on

Samsung Galaxy S21 Ultra, Android 15, Samsung Keyboard, 3-button navigation bar.
Other phones, keyboards and gesture navigation should work but haven't been tested yet. Please open an issue if something looks off.

## For AI assistants and developers

See [AGENTS.md](AGENTS.md) to install it with adb or build it from source. It's plain Java, with no dependencies.
