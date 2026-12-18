# Créditos del tema Realista

## Imágenes (terceros, modificadas)

Los barcos salen de modelos 3D; el mar, las marcas y los efectos, de fotos. Las licencias permiten usarlos y
modificarlos, también en una app comercial, si se da crédito y se avisa qué cambió.

| Recurso (`composeResources/drawable/`) | Título y barco | Autoría | Licencia | Origen | Archivo que usa la herramienta |
|---|---|---|---|---|---|
| `realistic_carrier*_{h,v}.webp` | «USS Enterprise - Model for small scale printing» (portaaviones USS Enterprise) | KTKloss | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-enterprise-model-for-small-scale-printing-bf79e093d4c94b0eb02097c178dd6e98 | `enterprise.glb` |
| `realistic_battleship*_{h,v}.webp` | «USS NC Battleship» (acorazado USS North Carolina) | h1ggs | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-nc-battleship-1565aa9d76784fffb0659e4a246a15aa | `north_carolina.glb` |
| `realistic_cruiser*_{h,v}.webp` | «USS Cleveland - Model fpr 1/4000 printing» (crucero USS Cleveland) | KTKloss | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-cleveland-model-fpr-14000-printing-da03808e0aa74ca89a237ce4da2ac29e | `cleveland.glb` |
| `realistic_submarine*_{h,v}.webp` | «French Submarine Cruiser Surcouf» (submarino Surcouf) | martyn169 | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/french-submarine-cruiser-surcouf-eb728c76b39f462683fa8987f55da59a | `surcouf.glb` |
| `realistic_destroyer*_{h,v}.webp` | «Samidare destroyer» (destructor Samidare) | everlasting17th (everlastinggrey) | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/samidare-destroyer-b37939147c854e61857f5b248f9efd29 | `samidare.glb` |
| `realistic_mark_miss.webp`, `realistic_mark_smoke.webp`, `realistic_fx_column.webp` | «Japanese battleship Yamato under air attack off Kure on 19 March 1945 (80-G-309662)» (salpicaduras de bombas y humo, foto aérea) | U.S. Navy, autor sin nombre (foto 80-G-309662) | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Japanese_battleship_Yamato_under_air_attack_off_Kure_on_19_March_1945_(80-G-309662).jpg | `kure.jpg` |
| `realistic_mark_burn.webp` | «Japanese heavy cruiser Mikuma sinking on 6 June 1942 (80-G-414422)» (chapa quemada del crucero Mikuma) | A. D. Brick o CP(PA) J. S. Mihalovitch, U.S. Navy (foto 80-G-414422) | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Japanese_heavy_cruiser_Mikuma_sinking_on_6_June_1942_(80-G-414422).jpg | `mikuma.jpg` |
| `realistic_mark_fire.webp` | «Closeup of raging flames in a large bonfire.» (llamas y brasas de una fogata) | Nenad Stojkovic (shixart1985 en Flickr) | CC BY 2.0 — [`licenses/CC-BY-2.0.txt`](licenses/CC-BY-2.0.txt) | https://commons.wikimedia.org/wiki/File:Closeup_of_raging_flames_in_a_large_bonfire._-_Flickr_-_shixart1985.jpg | `fogata.jpg` |
| `realistic_fx_blast.webp` | «Japanese bomb hits USS Enterprise (CV-6) flight deck during Battle of the Eastern Solomons on 24 August 1942 (80-G-17489)» (bomba que estalla en la cubierta) | PhoM 2/c Marion Riley, U.S. Navy (foto 80-G-17489) | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Japanese_bomb_hits_USS_Enterprise_(CV-6)_flight_deck_during_Battle_of_the_Eastern_Solomons_on_24_August_1942_(80-G-17489).jpg | `enterprise.jpg` |
| `realistic_sea.webp` | «Free rippled glitter magic sparkle water texture for layers Creative Commons» | D Sharon Pruitt (Pink Sherbet Photography) | CC BY 2.0 — [`licenses/CC-BY-2.0.txt`](licenses/CC-BY-2.0.txt) | https://commons.wikimedia.org/wiki/File:Free_rippled_glitter_magic_sparkle_water_texture_for_layers_Creative_Commons_(2987042594).jpg (original: https://www.flickr.com/photos/pinksherbet/2987042594/) | `sea.jpg` |

### Cambios

- **Todos los barcos**: se dibujaron vistos desde arriba, con la misma luz y la misma gama de
  color. Se ensancharon para que se lean en casillas chicas, así que no guardan la proporción
  real entre eslora y manga. Se agregó espuma en la línea de flotación.
- **Portaaviones, crucero y submarino**: el color y las líneas de la cubierta son propios. El
  portaaviones suma las marcas de la cubierta de vuelo y los aviones.
- **Versión destruida** (`*_sunk_*`): el casco se partió, se quemó y se hundió en parte. Es un
  agregado de este proyecto, no de quienes hicieron los modelos.
- **Mar**: se recortó en un cuadrado que se repite sin costura, se emparejó la luz, se bajaron
  los destellos y se cambió el color.
- **Agua fallada** (`realistic_mark_miss`): una de las salpicaduras de la foto de Kure, recortada
  con una elipse, con más contraste adentro de la espuma y teñida de blanco azulado. El centro
  quedó más transparente.
- **Humo** (`realistic_mark_smoke`): el humo de la misma foto, oscurecido como humo de petróleo, con
  las crestas más claras y el borde recortado con ruido. En la foto es gris claro.
- **Chapa quemada** (`realistic_mark_burn`): un tramo del casco del Mikuma pasado a tonos de hollín
  y óxido, con el borde irregular. En el juego se recorta con la silueta de cada barco.
- **Fuego** (`realistic_mark_fire`): un recorte de la fogata con más brillo, sin el fondo negro y
  con el borde irregular.
- **Explosión** (`realistic_fx_blast`): en la foto, el estallido está abajo y se ve su mitad de
  arriba. Esa mitad se estiró en coordenadas polares hasta dar la vuelta completa, se recortó en un
  círculo de borde irregular y se tiñó de fuego: blanco amarillento en el centro, naranja en el
  medio y ceniza afuera. La foto es en blanco y negro.
- **Columna de agua** (`realistic_fx_column`): otra salpicadura de la foto de Kure, la que está
  subiendo. Se suavizó el grano, se recuperó la sombra de los blancos quemados, se recortó con un
  borde irregular y se tiñó de blanco azulado.

Para regenerar las imágenes, bajá los originales con los nombres de la tabla y corré, desde la
raíz del repo (necesitan `numpy`, `scipy`, `pillow` y `cwebp`; los barcos, además, `trimesh`):

```
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_ships.py CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/drawable
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_marks.py CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/drawable
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_effects.py CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/drawable
```

## Marcas dibujadas (originales)

`tools/render_marks.py` dibuja el sonar y las marcas de lápiz graso. No usan imágenes de terceros
ni imágenes generadas con IA:

- **Sonar** (`realistic_mark_scan_empty` y `realistic_mark_scan_echo`): una pantalla de fósforo
  verde con dos anillos, la cruz y el barrido. Con barco, además, un eco brillante.
- **Lápiz graso** (`realistic_mark_selected`, `_invalid`, `_forbidden` y `_queued`): trazos con
  temblor, textura de cera y un contorno oscuro. La elegida es una mira amarilla; la inválida, una
  cruz roja; la prohibida, el rayado magenta de una zona restringida de carta náutica; y la de en
  espera, un triángulo blanco más fino.

El movimiento del mar está en `RealisticSea.kt`.

## Efectos

`RealisticEffects.kt` mueve cuatro fotos con escala, giro y opacidad: `realistic_fx_blast`,
`realistic_fx_column`, y el fuego y el humo de las marcas de casilla. El destello, las chispas,
las gotas, los anillos de espuma, la mancha de petróleo, el remolino, las burbujas, la pantalla del
sonar, la sombra del bombardero y las bengalas de la victoria están dibujados en el código. No usan
imágenes de terceros ni imágenes generadas con IA.

## Sonidos (terceros, modificados)

Son grabaciones reales. CC0 permite usarlas y modificarlas sin dar crédito; igual se lo da. Las
obras del gobierno de EE. UU. son de dominio público. De Freesound se bajó la vista previa en MP3
(`-hq`), que no pide cuenta.

| Recurso (`composeResources/files/`) | Título | Autoría | Licencia | Origen | Archivo que usa la herramienta | Cambios |
|---|---|---|---|---|---|---|
| `realistic_shot.mp3` | «Cannon Shot» | qubodup; extraído de un video de una agencia del gobierno de EE. UU., según la página | CC0 1.0 | https://freesound.org/people/qubodup/sounds/187767/ | `cannon_shot.mp3` | Tramo de 0,05 a 1,25 s, fundido de salida de 0,5 s |
| `realistic_miss.mp3` | «Rocks Thrown in Water» | Kraftaggregat; grabado con un Zoom H6, según la página | CC0 1.0 | https://freesound.org/people/Kraftaggregat/sounds/737644/ | `rocks_in_water.mp3` | Tramo de 7,75 a 9,15 s, más grave (velocidad × 0,72, así que más largo), fundido de salida de 0,6 s |
| `realistic_hit.mp3` | «Fire Explosion» | qubodup; extraído del «EOD Broll package» (18 de noviembre de 2020) de Seaman Kelly Meyer, AFN Okinawa, según la página | CC0 1.0 | https://freesound.org/people/qubodup/sounds/855898/ | `fire_explosion.mp3` | Tramo de 0 a 1,23 s, fundido de salida de 0,35 s |
| `realistic_sunk.mp3` | «Explosive 1 v2 [DOD 130303].flac» | qubodup; extraído de un video de una agencia del gobierno de EE. UU., según la página | CC0 1.0 | https://freesound.org/people/qubodup/sounds/182431/ | `explosive.mp3` | Tramo de 0 a 1,6 s, más grave (velocidad × 0,85), fundido de salida de 0,6 s, mezclado con las burbujas |
| `realistic_sunk.mp3` | «Bubbles In Water» | calebrankin | CC0 1.0 | https://freesound.org/people/calebrankin/sounds/529383/ | `bubbles.mp3` | Tramo de 2,3 a 3,3 s, más grave (velocidad × 0,8), fundido de entrada de 0,15 s y de salida de 0,45 s, al 55 % y desde los 0,7 s de la explosión. La mezcla termina con un fundido de salida de 0,3 s |
| `realistic_victory.mp3` | «Charge», pista 27 del disco 1 de «Ceremonial Music» (2005) | Concert Band of the United States Air Force Heritage of America Band | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Charge_-_Concert_Band_-_United_States_Air_Force_Heritage_of_America_Band.mp3 | `charge.mp3` | Tramo de 1,0 a 4,6 s, fundido de salida de 0,7 s |
| `realistic_defeat.mp3` | «Trumpet Taps.wav» (toque de silencio) | trumpetplayer | CC0 1.0 | https://freesound.org/people/trumpetplayer/sounds/651204/ | `taps.mp3` | Tramo de 0,2 a 5,0 s, fundido de salida de 1 s |
| `realistic_button.mp3` | «SWITCH.wav» | EricsSoundschmiede | CC0 1.0 | https://freesound.org/people/EricsSoundschmiede/sounds/457410/ | `switch.mp3` | Tramo de 0,28 a 0,5 s, fundido de salida de 0,08 s |

Todos los sonidos:
- se pasaron a mono de 44,1 kHz;
- empiezan con un fundido de entrada de 2 a 50 ms, para que no hagan clic;
- se igualaron con `ffmpeg` (`ebur128`): el tramo de 400 ms más fuerte de cada uno queda en
  −15 LUFS, con picos por debajo de −1 dBFS. El botón queda en −19 LUFS: es un clic de 0,22 s y,
  más fuerte, se recortaría;
- se guardaron en MP3 de 96 kbps.

Para regenerarlos, bajá los originales con los nombres de la tabla y corré, desde la raíz del repo
(necesita `numpy` y un `ffmpeg` con `libmp3lame`):

```
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_sounds.py RUTA_DE_FFMPEG CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/files
```

### Por qué MP3

- Safari lee Ogg recién desde la versión 18.4, así que Ogg queda descartado.
- MP3 se reproduce en Android 8.0, Chrome, Firefox y Safari.
- En Android 8.0, `SoundPool` reserva 1 MB para cada sonido decodificado. Si un sonido decodificado
  pasa de ese tamaño, lo corta sin aviso: en mono de 44,1 kHz, el límite es unos 11 segundos. El
  más largo dura 4,8 segundos.

## Vibración

Cada vibración sigue el sonido de su evento, en `RealisticTheme.vibration`.

## Peso

Las imágenes del tema suman 0,42 MB (421 502 bytes) y los sonidos 0,19 MB (188 079 bytes). Las
imágenes de los efectos y los sonidos suman 0,25 MB (246 881 bytes). Con las letras de Naval, el
tema pesa 1,16 MB (1 161 121 bytes).

## Letras

Son las del tema Naval moderna: ver [`../naval/CREDITS.md`](../naval/CREDITS.md).

## Capturas

`capturas/` documenta el tema en la web: ajustes, galería, colocación y batalla, con versiones en
grises. Los `mar_*.webm` duran 10 segundos: el mar en movimiento y quieto con movimiento
reducido.

`capturas/android/` es de un emulador con Android 16: colocación, batalla, la elección del tema
antes y después de cerrar la app, y la pantalla final con un barco rival a flote. Los
`textos_*_antes` y `textos_*_despues` comparan los textos de la batalla en Naval y Realista, en
12×12 con fuente 1.3; los `colocacion_*_antes` y `colocacion_*_despues`, los de la colocación en
640×360 con fuente 1.3. Los `marcas_*_antes` y `marcas_*_despues` comparan las marcas de casilla
antiguas y las de ahora: la galería en color y en grises, y una batalla en 412×915 y 640×360.
`marcas_hoja.webp` muestra cada marca en 64 y 22 px, en color y en grises. Las capturas web de
`capturas/` y las capturas Android sin el prefijo `marcas_` son anteriores y muestran las marcas
antiguas. Los `mar_*_quieto.mp4` pueden durar 0 segundos: el grabador de Android solo
guarda un cuadro cuando la pantalla cambia.

Nada de esto se empaqueta en la app.
