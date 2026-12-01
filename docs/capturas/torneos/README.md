# Torneos

Capturas de la app real en dos emuladores de Android (API 34, 1080×2400) contra el Firebase Local
Emulator Suite, con las reglas de `database.rules.json`.

Ana (organizadora) y Beto usan la app, cada uno en su emulador. Caro y Dani son jugadores sin
dispositivo: se anotaron escribiendo en la base con su propio usuario, por las mismas reglas. En las
capturas 01 a 61 los informes de resultado también se escribieron directo en la base, cada uno con
el usuario de su autor (las partidas jugadas desde el torneo están del 62 en adelante):

- Ana le ganó a Beto y a Caro, Dani le ganó a Ana y Beto le ganó a Caro: los dos informes coinciden.
- Beto–Dani: solo informó Beto, así que queda «por confirmar» y no cuenta.
- Caro–Dani: cada uno dice que ganó, así que no vale.

Dani y Beto empatan en ganadas y su partida no está confirmada: define la precisión (38 % contra 33 %).

## El recorrido (tema naval, vertical)

| Captura | Qué muestra |
| --- | --- |
| `01-menu-con-torneos` | El menú con la entrada «Torneos». |
| `02-iniciar-sesion` | Sin sesión, pide iniciarla con Google. |
| `03-lista-vacia` | «Mis torneos» sin torneos, con crear y anotarse. |
| `04-crear-torneo` | Nombre y variantes (salvas activadas). |
| `05-inscripcion-codigo` | Recién creado: el código, compartir, las reglas y Ana ya anotada. |
| `06-compartir` | El menú de compartir de Android con el texto de invitación. |
| `07-anotarse-no-existe` | Beto escribe un código que no existe. |
| `08-anotado-esperando` | Beto se anotó escribiendo `tmw xtg`: ve a Ana conectada y puede salir. |
| `09-inscripcion-anotados` | Ana ve a los 4 anotados en vivo, quién está conectado y «Sacar». |
| `10-sacar-confirmar` | Confirmación para sacar a Dani (después volvió a anotarse). |
| `11-salir-confirmar` | Confirmación de Beto para salir (canceló). |
| `12-empezar-confirmar` | Empezar: 4 anotados, 6 partidas. |
| `13-tabla-recien-empezado` | En juego, sin resultados: todos comparten el puesto 1. |
| `14-tabla-con-resultados` | La tabla con 4 partidas confirmadas de 6. |
| `15-mis-partidas-organizadora` | Las partidas de Ana y «Cerrar torneo». |
| `16-mis-partidas-por-confirmar` | Beto: su fila resaltada y la partida con Dani «por confirmar». |
| `17-anotarse-ya-empezo` | Beto prueba el código de otro torneo que ya empezó. |
| `18-cancelar-confirmar` | Ana cancela otro torneo en inscripción («Liga de otoño»). |
| `19-torneo-borrado-aviso` | Beto lo tenía abierto: aviso de que ya no está. |
| `20-cerrar-confirmar` | Confirmación para cerrar. |
| `21-tabla-final-campeon` | Cerrado: campeona Ana y tabla final. |
| `22-cerrado-partidas-y-borrar` | Cerrado, más abajo: partidas y «Borrar torneo». |
| `23-tabla-final-jugador` | Beto ve la tabla final; su partida sin confirmar «no cuenta». |
| `24-lista-con-torneo-cerrado` | La lista de Beto con el torneo cerrado como historial. |
| `25-borrar-confirmar` | Confirmación para borrar el torneo cerrado. |

## Cada pantalla en los tres temas, vertical y horizontal

Del 26 al 61, de a pares vertical/horizontal, vistas por Ana:

| Pantalla | Naval | Minimal | Papel |
| --- | --- | --- | --- |
| Lista (uno en inscripción, uno en juego) | 26, 27 | 38, 39 | 50, 51 |
| Crear torneo | 28, 29 | 40, 41 | 52, 53 |
| Anotarme con un código | 30, 31 | 42, 43 | 54, 55 |
| Inscripción («Liga de otoño», 3 anotados) | 32, 33 | 44, 45 | 56, 57 |
| Tabla en juego | 34, 35 | 46, 47 | 58, 59 |
| Tabla final con campeón | 36, 37 | 48, 49 | 60, 61 |

En horizontal el torneo se parte en dos columnas, cada una con su desplazamiento.

## Jugar las partidas desde el torneo (tema naval, vertical)

Del 62 al 82, en tres emuladores contra el Firebase Local Emulator Suite: Ana (organizadora), Beto y
Caro, cada uno con la app, en el torneo «Copa» (salvas activadas). Acá las partidas se juegan desde
el torneo y los informes los escribe la app.

| Captura | Qué muestra |
| --- | --- |
| `62-jugar-junto-a-cada-rival-pendiente` | «Tus partidas» de Ana: «Jugar» junto a cada rival pendiente. |
| `63-espera-con-cancelar` | Ana tocó «Jugar»: espera a Beto, con «Cancelar». |
| `64-rival-te-esta-esperando` | Beto: «Ana te está esperando» y «Jugar» resaltado. |
| `65-abandonar-en-colocacion-aviso-queda-pendiente` | Abandonar ubicando la flota: el diálogo avisa que la partida queda pendiente. |
| `66-abandono-en-colocacion-la-partida-queda-pendiente` | Ana, después de ese abandono de Beto: la partida queda pendiente. |
| `67-final-sin-revancha-volver-al-torneo-ganador` | Partida 1 (Ana–Beto): final de la ganadora, sin revancha, con «Volver al torneo». |
| `68-final-sin-revancha-volver-al-torneo-perdedor` | El mismo final, visto por Beto. |
| `69-tabla-despues-de-la-partida-1` | La tabla con 1 partida confirmada de 3. |
| `70-red-cortada-en-batalla-rival-desconectado` | Ana–Caro en batalla, Caro sin red: pausa con la cuenta de 5 minutos. |
| `71-red-cortada-mas-de-5-minutos-la-partida-queda-pendiente` | Pasados los 5 minutos: sin ganador, queda pendiente en el torneo. |
| `72-tras-el-corte-la-partida-figura-pendiente-para-los-dos` | Caro, ya con red: Ana–Caro pendiente con «Jugar»; la tabla sigue en 1 de 3. |
| `73-abandonar-en-batalla-aviso-cuenta-como-derrota` | Beto–Caro en batalla: el diálogo avisa a Caro que abandonar es perder la partida del torneo. |
| `74-rival-abandono-en-batalla-ganaste-por-abandono` | Beto: ganó por abandono y cuenta como victoria en el torneo. |
| `75-tabla-despues-de-la-partida-2-derrota-por-abandono` | La tabla con 2 de 3: la derrota de Caro sumada. |
| `76-rival-cerro-la-app-en-batalla-partida-en-pausa` | Ana–Caro de nuevo: Caro cerró la app en batalla y Ana ve la pausa. |
| `77-volver-a-los-2-minutos-menu-con-continuar` | Caro abre la app a los 2 minutos: el menú ofrece «Continuar». |
| `78-continuar-retoma-la-partida-del-torneo` | «Continuar» retoma la batalla donde estaba. |
| `79-tras-continuar-la-partida-termina-y-el-resultado-se-anota` | Esa partida terminada (ganó Ana), con «Volver al torneo». |
| `80-tabla-despues-de-la-partida-3` | La tabla con 3 de 3: el resultado entró una sola vez. |
| `81-tabla-final-con-campeon-organizador` | Ana cerró el torneo: campeona Ana y tabla final. |
| `82-tabla-final-con-campeon-otro-jugador` | La misma tabla final, vista por Beto. |
