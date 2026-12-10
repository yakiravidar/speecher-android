# Speecher para Android: habla en vez de escribir

[English](README.md) · [עברית](README.he.md) · **Español**

Speecher convierte tu voz en texto en cualquier app: WhatsApp, Gmail, notas, cualquier lugar donde se pueda escribir.
Habla en **hebreo, inglés o español** y escribe exactamente lo que dijiste, en el idioma en que lo dijiste.
Nunca traduce, salvo que se lo pidas.

▶ **Videos de demostración:** [Español](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-es.mp4) ·
[English](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-en.mp4) ·
[עברית](https://github.com/yakiravidar/speecher-android/releases/latest/download/speecher-demo-he.mp4)

⬇ **Descargar:** [Speecher.apk](https://github.com/yakiravidar/speecher-android/releases/latest/download/Speecher.apk)

<p>
<img src="docs/screenshots/floating-mic.png" width="240" alt="Micrófono flotante grabando">
<img src="docs/screenshots/translate-menu.png" width="240" alt="Menú de traducción">
<img src="docs/screenshots/translation.png" width="240" alt="Mensaje traducido">
</p>
<sub>Las imágenes son fotogramas del video de demostración.</sub>


## Qué hace

- **Micrófono flotante.** Un pequeño botón de micrófono aparece en la esquina inferior derecha cada vez que tu teclado
  normal está abierto. Tócalo, habla y vuelve a tocarlo. El texto aparece en el campo donde estás escribiendo,
  sin cambiar de teclado. Mientras escucha, el botón muestra un gráfico de sonido en vivo.
- **Traduce mientras hablas.** Mantén pulsado el micrófono flotante y elige **E** (inglés), **S** (español) o **H** (hebreo).
  Habla en cualquiera de los tres idiomas y el mensaje sale en el que elegiste.
  La letra queda en el botón para que siempre sepas en qué modo estás. "בלי תרגום" (sin traducción) lo desactiva.
- **Teclado Speecher.** Un teclado de dictado con un solo micrófono grande. Mantenlo pulsado para hablar,
  o tócalo una vez para empezar y otra para terminar. Tiene espacio, borrar, intro y un botón para volver a tu teclado normal.
- **Rápido.** La transcripción tarda alrededor de un segundo, con Whisper large-v3 en Groq.
- **También al portapapeles.** Cada dictado se copia, así nunca se pierde.

## Instalación (unos 5 minutos)

Necesitas un teléfono Android (Android 10 o más nuevo) y una clave gratuita de la API de Groq.

1. **Descarga** [Speecher.apk](https://github.com/yakiravidar/speecher-android/releases/latest/download/Speecher.apk) en el teléfono y ábrelo.
   Si Android lo pide, permite que el navegador o el gestor de archivos instale apps. Si Play Protect avisa de una app
   desconocida, elige **Instalar de todas formas**. El aviso aparece porque la app no está en Play Store.
2. **Consigue una clave gratis de Groq** en [console.groq.com/keys](https://console.groq.com/keys): entra,
   pulsa *Create API Key* y cópiala.
3. **Abre Speecher.** Pulsa **הדבק** (pegar) y luego **שמור ובדוק** (guardar y probar). Debe decir que la clave funciona.
4. Pulsa **אפשר מיקרופון** (permitir micrófono).
5. **Micrófono flotante:** pulsa **הפעל בנגישות** (activar en Accesibilidad), luego *Apps instaladas* →
   **Speecher – מיקרופון צף** → Activar.
   - Si el interruptor está gris, Android está bloqueando el uso de Accesibilidad a las apps instaladas fuera de Play Store.
     Ve a *Ajustes → Aplicaciones → Speecher → ⋮ (arriba a la derecha) → Permitir ajustes restringidos* y vuelve a intentarlo.
6. *(Opcional)* **Teclado Speecher:** pulsa **הפעל בהגדרות** (activar en ajustes) y activa Speecher.

Listo. Abre cualquier chat, toca el campo de texto y toca el pequeño micrófono de la esquina.

> Las pantallas de la app están en hebreo. Los pasos de arriba dan el significado de cada botón.

## Privacidad: qué sale de tu teléfono

- Tu **grabación de voz** se envía a **Groq** para convertirla en texto, con tu propia clave. Speecher no la guarda.
- En **modo traducción**, el **texto** transcrito también se envía a un modelo de lenguaje de Groq para traducirlo.
- El **micrófono flotante** es un servicio de Accesibilidad. Solo mira dónde está el teclado en la pantalla y el campo
  donde escribes, para colocar el botón e insertar tu texto. No lee ni envía nada más.
- Tu clave de Groq se guarda solo en tu teléfono.

## Probado en

Samsung Galaxy S21 Ultra, Android 15, Teclado Samsung, barra de navegación de 3 botones.
Otros teléfonos, teclados y la navegación por gestos deberían funcionar, pero aún no se han probado. Si algo falla, abre un issue.

## Para asistentes de IA y desarrolladores

En [AGENTS.md](AGENTS.md) se explica cómo instalarlo con adb o compilarlo desde el código. Es Java simple, sin dependencias.
