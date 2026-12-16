# Créditos del tema Naval moderna

## Tipografías (terceros)

Ambas familias se distribuyen bajo la **SIL Open Font License 1.1**, que permite
usarlas, empaquetarlas y redistribuirlas dentro de una app (también comercial),
siempre que no se vendan solas y que se conserve el aviso de copyright y la licencia.
Cada TTF lleva embebidos su copyright y el texto de la licencia (tabla `name`, IDs 0,
13 y 14), así que el aviso viaja dentro del APK y de la app web.

| Recurso | Archivos | Autoría | Licencia | Origen |
|---|---|---|---|---|
| Chakra Petch (Medium, SemiBold, Bold) | `composeResources/font/naval_chakra_petch_*.ttf` | Copyright 2018 The Chakra Petch Project Authors (https://github.com/m4rc1e/Chakra-Petch.git) | OFL 1.1 — [`licenses/ChakraPetch-OFL.txt`](licenses/ChakraPetch-OFL.txt) | https://github.com/google/fonts/tree/main/ofl/chakrapetch |
| Barlow (Regular, Medium, SemiBold) | `composeResources/font/naval_barlow_*.ttf` | Copyright 2017 The Barlow Project Authors (https://github.com/jpt/barlow) | OFL 1.1 — [`licenses/Barlow-OFL.txt`](licenses/Barlow-OFL.txt) | https://github.com/google/fonts/tree/main/ofl/barlow |

Los archivos se renombraron con el prefijo `naval_` sólo para cumplir la convención de
recursos de Android; no se modificó su contenido ni se usa el nombre reservado de la
fuente para una versión modificada.

## Sonidos (originales)

`composeResources/files/naval_fx_{shot,miss,hit,sunk,victory,defeat,button}.wav` son síntesis
original generada por [`tools/naval_sounds.py`](tools/naval_sounds.py) (Python sin
dependencias). No contienen muestras de terceros. Se normalizan a -15 LUFS (ventana
momentánea máxima, ponderación K) con techo de -1 dBFS para que el volumen sea parejo.
Para regenerarlos, desde la raíz del repo:

```
python3 ui/src/commonMain/kotlin/com/battleship/theme/naval/tools/naval_sounds.py
```

## Ilustraciones, fondo y efectos (originales)

Barcos, celdas, fondo de sonar y efectos (salpicadura, explosión, hundimiento,
victoria y derrota) están dibujados con primitivas de Compose en `Naval*.kt`. No usan
imágenes ni recursos de terceros.

## Capturas

`capturas/` documenta el tema (galería a 360x640 y 412x915 dp, versión en grises y
escala de fuente 1.3). No se empaqueta en el APK.
