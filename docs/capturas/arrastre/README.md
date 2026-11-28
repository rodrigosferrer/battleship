# Capturas: el barco arrastrado cae bajo el dedo

Tomadas en un emulador de 1080×1920 a 480 dpi (API 26, sin override de `wm size`), tema naval
moderno, con «Mostrar toques» y «Ubicación del puntero» activadas: la cruz azul y los
valores X/Y de arriba son dónde está el dedo según el sistema. El dedo se simuló con
`sendevent` sobre el touchscreen (DOWN, MOVE en 40 pasos, captura con el dedo apoyado, UP),
porque API 26 no tiene `input motionevent`. Las capturas son de `adb emu screenrecord
screenshot` (la partida local tiene FLAG_SECURE); las de pantalla horizontal se giraron
para leerlas derechas.

- **01–02 (antes)**: el dedo en el centro de la celda cae bien; el error estaba en los
  bordes. Medido con logs: desde el tablero, el puntero quedaba **24 px (el touch slop)
  detrás del dedo** durante todo el arrastre; desde el muelle, **adelantado por el
  overSlop** (≈11 px) y con el segmento agarrado leído donde terminó el slop. Con
  `adb shell input swipe` además se perdía el último tramo (el UP no se leía): con el dedo
  terminando en C3 el barco quedó en C4.
- **03–04**: portaaviones desde el muelle agarrado por su 3.er segmento, dedo en la esquina
  superior izquierda de E5: queda C5–G5, en vertical y en horizontal.
- **05–10**: barco ya colocado, horizontal y vertical, agarrado por punta, medio y cola, con
  el dedo justo pasando el borde de la celda en la dirección del movimiento (donde antes
  marcaba la celda anterior). La vista previa queda bajo el dedo.
- **11–12**: lo mismo con la pantalla en horizontal.
- **13**: fuera del tablero el barco flota con el segmento agarrado bajo el dedo.
