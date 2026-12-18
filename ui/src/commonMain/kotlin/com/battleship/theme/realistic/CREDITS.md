# Créditos del tema Realista

## Imágenes (terceros, modificadas)

Los barcos salen de modelos 3D y el mar, de una foto. Las licencias permiten usarlos y
modificarlos, también en una app comercial, si se da crédito y se avisa qué cambió.

| Recurso (`composeResources/drawable/`) | Título y barco | Autoría | Licencia | Origen | Archivo que usa la herramienta |
|---|---|---|---|---|---|
| `realistic_carrier*_{h,v}.webp` | «USS Enterprise - Model for small scale printing» (portaaviones USS Enterprise) | KTKloss | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-enterprise-model-for-small-scale-printing-bf79e093d4c94b0eb02097c178dd6e98 | `enterprise.glb` |
| `realistic_battleship*_{h,v}.webp` | «USS NC Battleship» (acorazado USS North Carolina) | h1ggs | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-nc-battleship-1565aa9d76784fffb0659e4a246a15aa | `north_carolina.glb` |
| `realistic_cruiser*_{h,v}.webp` | «USS Cleveland - Model fpr 1/4000 printing» (crucero USS Cleveland) | KTKloss | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/uss-cleveland-model-fpr-14000-printing-da03808e0aa74ca89a237ce4da2ac29e | `cleveland.glb` |
| `realistic_submarine*_{h,v}.webp` | «French Submarine Cruiser Surcouf» (submarino Surcouf) | martyn169 | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/french-submarine-cruiser-surcouf-eb728c76b39f462683fa8987f55da59a | `surcouf.glb` |
| `realistic_destroyer*_{h,v}.webp` | «Samidare destroyer» (destructor Samidare) | everlasting17th (everlastinggrey) | CC BY 4.0 — [`licenses/CC-BY-4.0.txt`](licenses/CC-BY-4.0.txt) | https://sketchfab.com/3d-models/samidare-destroyer-b37939147c854e61857f5b248f9efd29 | `samidare.glb` |
| `realistic_mark_miss.webp`, `realistic_mark_smoke.webp` | «Japanese battleship Yamato under air attack off Kure on 19 March 1945 (80-G-309662)» (salpicaduras de bombas y humo, foto aérea) | U.S. Navy, autor sin nombre (foto 80-G-309662) | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Japanese_battleship_Yamato_under_air_attack_off_Kure_on_19_March_1945_(80-G-309662).jpg | `kure.jpg` |
| `realistic_mark_burn.webp` | «Japanese heavy cruiser Mikuma sinking on 6 June 1942 (80-G-414422)» (chapa quemada del crucero Mikuma) | A. D. Brick o CP(PA) J. S. Mihalovitch, U.S. Navy (foto 80-G-414422) | Dominio público (obra del gobierno de EE. UU.) | https://commons.wikimedia.org/wiki/File:Japanese_heavy_cruiser_Mikuma_sinking_on_6_June_1942_(80-G-414422).jpg | `mikuma.jpg` |
| `realistic_mark_fire.webp` | «Closeup of raging flames in a large bonfire.» (llamas y brasas de una fogata) | Nenad Stojkovic (shixart1985 en Flickr) | CC BY 2.0 — [`licenses/CC-BY-2.0.txt`](licenses/CC-BY-2.0.txt) | https://commons.wikimedia.org/wiki/File:Closeup_of_raging_flames_in_a_large_bonfire._-_Flickr_-_shixart1985.jpg | `fogata.jpg` |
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

Para regenerar las imágenes, bajá los originales con los nombres de la tabla y corré, desde la
raíz del repo (necesitan `numpy`, `scipy`, `pillow` y `cwebp`; los barcos, además, `trimesh`):

```
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_ships.py CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/drawable
python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_marks.py CARPETA_DE_ORIGINALES ui/src/commonMain/composeResources/drawable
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

## Para la work order de explosiones y hundimientos

`realistic_mark_fire.webp` y `realistic_mark_smoke.webp` son fuego y humo sueltos, con fondo
transparente. Pueden servir de base para las animaciones de disparo y de hundimiento. Los
originales tienen más material: la fogata tiene más llamas y brasas, y la foto de Kure tiene más
humo y salpicaduras vistos desde el aire.

## Peso

Las imágenes del tema suman 0,36 MB (362 700 bytes); con las letras de Naval, 0,91 MB (914 240 bytes).

## Letras, efectos, sonidos y vibración

Son los del tema Naval moderna: ver [`../naval/CREDITS.md`](../naval/CREDITS.md).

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
