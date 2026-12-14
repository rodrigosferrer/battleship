# Tiros especiales: capturas

Partidas contra la computadora (Extremo, 10×10, «Tiros especiales» encendido) en un emulador de 768×1280 (API 36), una por tema. En las tres partidas la computadora usó sus dos especiales:

- Naval: «Te pasaron el sonar en E6» y «Te tiraron una bomba en H7 · Te dieron: H7, G7, I7 · Agua: H6, H8» (en 09 se ve la bomba sobre «Tu flota», fila 7).
- Minimal: «Te pasaron el sonar en F6» y «Te tiraron una bomba en D8 · Te dieron: D7, D9 · Agua: C8, E8».
- Papel: «Te pasaron el sonar en F5» y «Te tiraron una bomba en G5 · Te dieron: G4, G6 · Agua: G5, F5, H5» (se ve en «Tu flota» de 19 a 24).

| Captura | Qué muestra |
|---|---|
| 01 | La regla en la configuración. |
| 02, 11, 18 | El kit en la batalla: «Sonar ×1», «Bomba ×1». |
| 03, 12, 19 | El sonar elegido: se marcan las 9 casillas que mira. |
| 04, 13, 20 | El efecto del sonar sobre su 3×3. |
| 05 | Resultado del sonar sin barcos (Naval): todas las casillas marcadas como agua. |
| 14, 21 | Resultado del sonar con barco: la casilla con barco tiene su propia marca (rombo en Minimal, boya en Papel). |
| 06, 15, 22 | La bomba elegida: el centro y sus vecinas sin disparar. |
| 07, 16, 23 | El efecto de la bomba en cruz sobre sus casillas. |
| 08, 17, 24 | Resultado de la bomba: hundió un barco; el kit queda en ×0. |
| 10 | La partida de 08 retomada después de cerrar la app (y cambiada a Minimal): vuelve con el kit en ×0 y las marcas del sonar. |

## Legibilidad por tamaño de tablero

Partidas aparte contra la computadora (Extremo, «Tiros especiales» encendido) en el mismo emulador: 12×12, donde las celdas son más chicas, en los tres temas, y 8×8 en Papel. Cada resultado del sonar tiene al lado impactos y aguas comunes para comparar. Las marcas se distinguen en todos los casos, así que no hizo falta ajustar ningún tema.

| Captura | Qué muestra |
|---|---|
| 25 | Naval 12×12, «Sonar en C3: barco en C2, C4». Barco: punto verde dentro del anillo punteado. Agua: anillo punteado vacío. Impacto: explosión. Agua disparada: anillo azul lleno. |
| 26 | Naval 12×12, la bomba en F6: la cruz de fuego sobre las cinco casillas, con un impacto en F7. |
| 27 | Minimal 12×12, «Sonar en D5: barco en D4, D6». Barco: rombo dentro del anillo punteado. Agua: anillo punteado vacío. Impacto: cruz coral. Agua disparada: punto gris. |
| 28 | Minimal 12×12, la bomba en D6: la cruz coral sobre las cinco casillas. A la derecha quedan las marcas de agua de un sonar sin barcos (F7 a H9). |
| 29 | Papel 12×12, «Sonar en A7: barco en A6», cortado en el borde. Barco: triángulo. Agua: ola. Impacto: cruz. Agua disparada: punto. |
| 30 | Papel 12×12, la bomba en E5: el trazo rojo que rodea la cruz sobre las cinco casillas. |
| 31 | Papel 8×8, «Sonar en F6: barco en F5». |

Los efectos se capturaron con `animator_duration_scale` en 10 para alcanzar a sacar la foto.
