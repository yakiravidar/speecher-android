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
- **Rápido.** La transcripción tarda alrededor de un segundo, con la IA en la nube de Groq.
- **También al portapapeles.** Cada dictado se copia, así nunca se pierde.
- **Puntuación inteligente** *(nuevo en 1.1)*. Añade puntos, comas y signos de interrogación, y quita los "eh".
- **Mensajes de voz a texto** *(nuevo)*. En WhatsApp (o Telegram, o cualquier app), mantén pulsado un mensaje de voz →
  Compartir → **Speecher · תמלול**. Recibes el texto, con botones para traducirlo, copiarlo o compartirlo.
- **Traduce la pantalla** *(nuevo)*. Un pequeño botón **T** arriba a la derecha traduce el texto que hay en la pantalla
  al hebreo, inglés o español. Mantenlo pulsado para cambiar el idioma. Se puede desactivar en los ajustes.
- **Intérprete** *(nuevo)*. Mantén pulsado el icono de Speecher → **מתורגמן** (o ábrelo desde los ajustes) para
  conversaciones cara a cara: pon el teléfono entre los dos, cada uno toca y habla, y el otro ve la traducción en letra
  grande y la oye en voz alta. Toca tu propio texto para corregir la transcripción, y se vuelve a leer la traducción corregida.
- **Onda de sonido en vivo** *(nuevo en 1.2)*. Mientras grabas, una onda azul y elegante aparece encima de donde escribes.
  Su fondo va de transparente a negro con un control deslizante en los ajustes.
- **Modo claro** *(nuevo en 1.2)*. Ajustes → **עיצוב** (diseño): oscuro, o claro como las pantallas de Samsung.
- **Mi diccionario** *(nuevo)*. Escribe nombres y palabras que transcribe mal, y los escribirá como tú quieres.
- **Envíos más pequeños y aviso de actualizaciones** *(nuevo)*. Las grabaciones se comprimen (unas 7 veces menos),
  así va más rápido con datos móviles, y la app te avisa cuando sale una versión nueva: toca el botón arriba en los
  ajustes de Speecher, descárgala e instálala encima de la anterior. Tu clave y tus ajustes se conservan.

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
- En **modo traducción** y para la **puntuación inteligente**, el **texto** transcrito también se envía a un modelo de lenguaje de Groq.
- El **micrófono flotante** es un servicio de Accesibilidad. Mira dónde está el teclado en la pantalla y el campo
  donde escribes, para colocar el botón e insertar tu texto. Solo cuando tocas el botón **T** lee el texto que hay
  en la pantalla en ese momento y lo envía a Groq para traducirlo.
- Los mensajes de voz que compartes con Speecher se envían a Groq para transcribirlos.
- Una vez al día la app pregunta a GitHub si hay una versión nueva. No se envía nada sobre ti.
- Tu clave de Groq se guarda solo en tu teléfono, cifrada con el Android Keystore.

## Probado en

Samsung Galaxy S21 Ultra, Android 15, Teclado Samsung, barra de navegación de 3 botones.
Otros teléfonos, teclados y la navegación por gestos deberían funcionar, pero aún no se han probado. Si algo falla, abre un issue.

## Para asistentes de IA y desarrolladores

En [AGENTS.md](AGENTS.md) se explica cómo instalarlo con adb o compilarlo desde el código. Es Java simple, sin dependencias.
