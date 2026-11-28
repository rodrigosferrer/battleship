# Créditos del tema Retro papel

Todo lo que usa el tema vive en este paquete. Los recursos llevan el prefijo `paper_`.

## Tipografías (terceros)

| Recurso | Obra | Autor y copyright | Licencia | Origen |
|---|---|---|---|---|
| `res/font/paper_kalam_bold.ttf` | Kalam Bold | Copyright 2014 Indian Type Foundry | SIL Open Font License 1.1 (`licenses/OFL-Kalam.txt`) | https://github.com/google/fonts/tree/main/ofl/kalam |
| `res/font/paper_patrick_hand.ttf` | Patrick Hand Regular | Copyright 2010-2012 Patrick Wagesreiter | SIL Open Font License 1.1 (`licenses/OFL-PatrickHand.txt`) | https://github.com/google/fonts/tree/main/ofl/patrickhand |

La OFL 1.1 permite usar, empaquetar y distribuir las fuentes dentro de una aplicación, también comercial,
siempre que se incluya su licencia y no se vendan las fuentes por separado. Los archivos solo se renombraron
para cumplir las reglas de recursos de Android: no se modificaron. Cada TTF incluye en sus metadatos (tabla `name`,
entradas 0, 13 y 14) el copyright, el aviso de la OFL y su URL, así que el aviso viaja dentro del APK.

## Sonidos (originales)

`res/raw/paper_shot.wav`, `paper_miss.wav`, `paper_hit.wav`, `paper_sunk.wav`, `paper_victory.wav`,
`paper_defeat.wav` y `paper_button.wav` son síntesis procedural original hecha para este tema. No se basan
en grabaciones ni en muestras de terceros. Se regeneran con `tools/paper_sounds.py` (Python 3 sin dependencias).

## Ilustraciones (originales)

La hoja cuadriculada, los barcos, las marcas de celda y los efectos se dibujan con código Compose propio
(`Paper*.kt`). No se usan imágenes externas.

## Capturas

`screenshots/` guarda las capturas de la galería que se entregan con el tema, a 360x640 dp y 412x915 dp,
con escala de fuente 1.0 y 1.3, el tablero en escala de grises y fotogramas de los efectos. No se empaquetan
en la app.
