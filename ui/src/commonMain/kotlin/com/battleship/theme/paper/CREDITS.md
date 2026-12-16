# Créditos del tema Retro papel

Todo lo que usa el tema vive en este paquete. Los recursos llevan el prefijo `paper_`.

## Tipografías (terceros)

| Recurso | Obra | Autor y copyright | Licencia | Origen |
|---|---|---|---|---|
| `composeResources/font/paper_kalam_bold.ttf` | Kalam Bold | Copyright 2014 Indian Type Foundry | SIL Open Font License 1.1 (`licenses/OFL-Kalam.txt`) | https://github.com/google/fonts/tree/main/ofl/kalam |
| `composeResources/font/paper_patrick_hand.ttf` | Patrick Hand Regular | Copyright 2010-2012 Patrick Wagesreiter | SIL Open Font License 1.1 (`licenses/OFL-PatrickHand.txt`) | https://github.com/google/fonts/tree/main/ofl/patrickhand |

La OFL 1.1 permite usar, empaquetar y distribuir las fuentes dentro de una aplicación, también comercial,
siempre que se incluya su licencia y no se vendan las fuentes por separado. Los archivos solo se renombraron
para cumplir las reglas de recursos de Android: no se modificaron. Cada TTF incluye en sus metadatos (tabla `name`,
entradas 0, 13 y 14) el copyright, el aviso de la OFL y su URL, así que el aviso viaja dentro del APK y de la app web.

## Sonidos (originales)

`composeResources/files/paper_shot.wav`, `paper_miss.wav`, `paper_hit.wav`, `paper_sunk.wav`, `paper_victory.wav`,
`paper_defeat.wav` y `paper_button.wav` son síntesis procedural original hecha para este tema. No se basan
en grabaciones ni en muestras de terceros. Se regeneran con `tools/paper_sounds.py` (Python 3 sin dependencias).

## Ilustraciones (originales)

La hoja cuadriculada, los barcos, las marcas de celda y los efectos se dibujan con código Compose propio
(`Paper*.kt`). No se usan imágenes externas.

## Capturas

`screenshots/` guarda capturas del tema. No se empaquetan en la app.

- `360x640_*` y `412x915_*`: la galería a 360x640 dp y 412x915 dp, con escala de fuente 1.0 y 1.3, y el tablero
  en escala de grises. Se tomaron en la app real, con las marcas actuales.
- `antes_despues_*`: comparación lado a lado de la versión anterior y la actual, fotograma por fotograma. Cubren
  agua, impacto y hundido en celda media y grande, las esquinas A1 y J10, salvas de 3 tiros contiguos (agua,
  impacto y mixta), el tablero de 12 dp, la flota, la zona prohibida en la colocación (también en grises) y la
  batalla vertical. El recuadro punteado marca el área de 3×3 celdas del contrato. Se generaron con un banco de
  pruebas que congela el progreso de cada efecto y dibuja el área entera: no aplica el recorte del tablero, así
  que en las esquinas muestran el efecto completo. No forma parte del repositorio.
- `app_*`: la app real en el emulador, con el recorte a las celdas del tablero. La galería con la salva
  A1-E5-J10, el hundido en A1 y en J10 y el impacto en A1; la colocación con la zona prohibida; y batallas
  locales con salvas: tiros en las cuatro esquinas, y tres impactos contiguos con un hundido (esta última se
  tomó antes del recorte, así que el hundido en A1-B1 todavía se sale del tablero). Las animaciones se
  capturaron a velocidad 1/8.
