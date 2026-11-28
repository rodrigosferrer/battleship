# Capturas: la app en horizontal

Tomadas en un emulador de 2340×1080 (API 26), tema naval moderno.

- **01–28**: cada pantalla en horizontal. Los «-abajo» muestran el resto de la pantalla
  desplazada. Dos dispositivos llega hasta el aviso «No se pudo conectar»: el emulador no
  tiene Bluetooth, así que la verificación y la reconexión no se pudieron capturar.
- **12–14**: arrastre de un barco y giro de la pantalla. Lo soltado queda en la misma celda;
  si se gira a mitad de un arrastre, el arrastre se cancela (el barco vuelve al muelle o a
  su lugar anterior) y nunca queda fuera del tablero ni encimado.
- **30–32**: vertical, la base (1439856) a la izquierda y esta rama a la derecha. La
  colocación es idéntica píxel a píxel; en la batalla solo cambia la flota, que es al azar.
- **40–43**: salva de 3 tiros. Los 2 objetivos elegidos sobreviven al giro de ida y vuelta y
  la salva sale con los 3.
- **50–51**: la cortina de pasar el dispositivo durante varios giros (cuadros de un video y
  `adb emu screenrecord screenshot`, que no queda en blanco por FLAG_SECURE). En ningún
  cuadro aparece un tablero. En 51 los cuadros horizontales se ven rotados porque la
  consola guarda la imagen en la orientación del panel.
