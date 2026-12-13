<p align="center"><img src="assets/guitab-icono.png" width="128" alt="guitab"></p>

# guitab

Saca los acordes de cualquier canción y te los enseña en la guitarra mientras suena. El nombre viene de **gui**tarra y **tab**latura.

Busca una canción (o pega un enlace de YouTube o Spotify, o arrastra un MP3) y guitab:

- Escucha el audio y saca el tempo, el compás y los acordes, incluidos los acordes de paso cortos y las partes sin acordes (N.C.). Todo se calcula en tu ordenador a partir del sonido; no copia los acordes de ninguna web.
- Te enseña en grande el acorde que suena y el siguiente, para leerlo con la guitarra en la mano.
- Te da la forma del acorde en el mástil, en tablatura o en el piano, y la canción entera como cancionero que avanza solo.
- Te deja cambiar el tono, poner cejilla (y te sugiere dónde), elegir entre C D E y Do Re Mi, bajar la velocidad, poner un metrónomo y corregir a mano cualquier acorde con el clic derecho.
- Busca mientras escribes y te deja escuchar 30 segundos de cada resultado antes de abrirlo.
- Guarda tus canciones favoritas (el corazón junto al título, o la tecla F) y las tiene siempre a mano en la portada.

## Descargar

Ve a [Releases](../../releases/latest), baja `guitab-windows.zip`, descomprímelo y abre `guitab.exe`. Es para Windows 10 y 11; no hace falta instalar nada más.

Windows puede avisar de que el programa no es conocido, porque no está firmado: pulsa «Más información» y «Ejecutar de todas formas».

### Android

La última versión para Android es la 1.2.0: `guitab-android.apk` está en [su release](../../releases/tag/v1.2.0). Todavía no lleva lo nuevo de Windows (el diseño de catálogo, las guardadas, la preview, el modelo de IA). Ábrelo en el móvil y acepta instalar apps de fuera de Google Play. Hace lo mismo que el programa de Windows, y además puedes compartir una canción desde YouTube, YouTube Music o Spotify con «Compartir > guitab», o abrir con guitab un audio que tengas en el móvil. No está en Google Play porque baja el audio de YouTube.

## Ejecutarlo desde el código

Con Python 3.12 o más nuevo:

```
pip install -r requirements.txt
python app.py
```

Para compilar el .exe:

```
pip install pyinstaller
py tools/bajar_nn.py
pyinstaller --noconfirm --windowed --onedir --name guitab --icon guitab.ico --add-data "index.html;." --add-data "nn;nn" app.py
```

## Cómo está hecho

- **`index.html`:** toda la interfaz y el análisis del audio (Web Audio, un Web Worker y un decodificador de Viterbi para los acordes).
- **`server.py`:** un servidor local que sirve la interfaz, busca canciones (catálogo de Apple y YouTube), baja el audio con yt-dlp y busca la partitura de la canción en Ultimate Guitar (la versión de acordes con más votos, una vez por canción y guardada).
- **Posiciones:** cada acorde de guitarra tiene varias formas (abierta, cejilla con forma de Mi o de La, forma de Re, y la misma 12 trastes más arriba). Las flechas ‹ › bajo cada diagrama de "Acordes de la canción" eligen cuál; el mástil, la tablatura y los diagramas usan la elegida y se guarda por canción.
- **Modelo de IA (Windows):** además del análisis de siempre, guitab escucha la canción con un modelo de reconocimiento de acordes entrenado con miles de canciones anotadas ([ChordNet 2E1D de ChordMini](https://github.com/ptnghia-j/ChordMini), licencia MIT), que corre dentro de la propia página con [onnxruntime-web](https://github.com/microsoft/onnxruntime) (MIT). Para cada trozo de 0,09 s da la probabilidad de cada acorde, y el análisis la suma a lo que oye. Medido en 16 canciones con los acordes anotados por expertos ([Isophonics](http://isophonics.net/datasets): Beatles y Queen): 84,3 % de aciertos sin el modelo, 84,9 % el modelo solo, 86,8 % los dos juntos. Tarda unos segundos más por canción. Separar antes voz y batería (Demucs) no mejoraba nada y tardaba 100 s por canción, así que no se usa. El modelo y onnxruntime-web no están en el repositorio por tamaño: `py tools/bajar_nn.py` los baja a `nn/` comprobando su huella; `nn/plan.bin` (los filtros de la transformada constant-Q, sacados de librosa) sí está, y se rehace con `tools/plan_cqt.py`. La app de Android todavía no lo lleva.
- **Canciones bajadas:** cada canción que guitab baja de YouTube queda también, con su título como nombre, en la carpeta Música\guitab, para escucharla o usarla fuera de la app (la caché interna solo guarda las 40 últimas).
- **Letra sincronizada:** guitab busca la letra de la canción en [LRCLIB](https://lrclib.net), con el segundo en que se canta cada línea. Si la hoja de acordes se ha perdido al seguir la canción (se aleja más de 5 s de donde se canta cada palabra), la rehace haciendo que cada acorde caiga cuando se canta la palabra que tiene debajo. Además, los cambios de acorde prefieren caer al empezar un compás. Medido en 10 canciones: en las que se perdía, de 10 a 30 s de error a alrededor de 1 s (Despacito, La Bachata); en el resto, igual o algo mejor. Solo se usa si la letra es de la misma grabación (duración parecida).
- **Graves:** las notas de cada tiempo se guardan con todo y sin lo que suena por debajo de 150 Hz (bajo, bombo). Por defecto se mezclan a partes iguales, para que manden los acordes; en Ajustes, "Graves: Menos / Todos / Ninguno" cambia la mezcla al momento, por canción. Medido en 11 canciones con su partitura: 82,9 % de aciertos con la mezcla frente a 82,5 % escuchando todo (en Un buen día de Los Planetas, 77 % frente a 68 %).
- **Partituras:** si la canción está en Ultimate Guitar, el análisis solo usa los acordes de la partitura, pasados al tono de la grabación (así acierta también con cejilla o con la guitarra afinada medio tono abajo), y los coloca en el tiempo con el audio. Si no está, o no encaja con lo que suena, los acordes salen solo del audio, como siempre. En el cancionero, "Tablaturas" enseña todas las versiones de la canción en Ultimate Guitar (acordes, tablatura, solo, intro, bajo), de la más a la menos votada; elegir otra versión de acordes hace que el análisis se guíe por ella. Songsterr no deja que otros programas lean sus tablaturas, así que su botón abre la canción en el navegador.
- **La hoja sigue a la canción:** en las versiones de acordes, la hoja se recorre tiempo a tiempo contra el audio (cada tiempo se compara con el acorde escrito; cada acorde dura al menos unos tiempos; entiende las secciones repetidas, los "x2" y los acordes de paso), se marca el que suena y la hoja baja sola; pulsar un acorde salta ahí. Los acordes salen en el tono real de la grabación (o, si se prefiere, como en la hoja, con su cejilla). En tablaturas sin acordes (solos, bajo) la hoja baja a la velocidad que se elija.
- **Arriba ("Internet"):** la hoja de acordes de Ultimate Guitar en grande, siguiendo la canción, o sus tablaturas (completa, solo, intro, riff, bajo) en grande en el escenario, avanzando compás a compás con la canción. Cada compás escrito dura un compás de la canción (con los tiempos que saca el análisis) y cada sección (Intro, Solo, Verse 3...) empieza cuando empieza en la hoja de acordes emparejada con el audio. Si va desplazada, se corre un tiempo o un compás con los botones; pulsar un compás salta ahí.
- **Preview:** de las canciones del catálogo de Apple suena el trozo oficial de 30 s; de los vídeos de YouTube, `server.py` baja solo el principio del audio que hace falta (unos 2 MB, en memoria, sin guardarlo) y suena desde un tercio de la canción.
- **Diseño:** un catálogo de feria impreso en papel de periódico: cada canción es una casilla con su código, las portadas salen en tinta y se ven a color al pasar el ratón, y las guardadas van rodeadas a boli azul. Las notas de diseño están en `DESIGN.md`.
- **`app.py`:** abre todo en una ventana propia con pywebview.
- **`android/`:** la app de Android: el mismo `index.html` dentro de un WebView, y en Kotlin lo que en Windows hace `server.py`, con [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) en lugar de yt-dlp. Se compila con `gradlew assembleRelease` dentro de `android/` (JDK 17 y el SDK de Android). Como NewPipe Extractor es GPL-3.0, el APK de Android se distribuye bajo la GPL-3.0; el código de este repositorio sigue siendo MIT.

## Créditos

Desarrollado por [willydkx](https://github.com/willydkx), apoyándome en [Claude](https://claude.ai) (Anthropic) como asistente de programación. La letra de rotulador es [Permanent Marker](https://fonts.google.com/specimen/Permanent+Marker) (licencia Apache 2.0), y las del catálogo, [Archivo Black](https://fonts.google.com/specimen/Archivo+Black) y [Archivo Narrow](https://fonts.google.com/specimen/Archivo+Narrow) (SIL Open Font License 1.1).

## Licencia

[MIT](LICENSE)
