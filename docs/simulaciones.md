# Simulaciones de estrategias de la computadora

Generado con `./gradlew :engine:simulate --args="table --out docs/simulaciones.md --games 1000 --duels 500 --seed 1"`.
Con la misma semilla el resultado es idéntico. Para probar otra semilla o más partidas, cambiar `--seed` o `--games`.

## Cómo leer la tabla

Cada estrategia es `búsqueda/persecución/momento/reparto`:

- **Búsqueda**: `azar`; `damero` según el barco más chico que queda; `barrido` (el método de la persona: rectángulos de saltos 3+1 en espiral corridos 2 en diagonal, saltando huecos donde no cabe el barco más chico); `densidad` de probabilidad; `densidad-espaciada` (densidad, pero primero en un damero del barco más largo que queda).
- **Persecución**: `sin-persecucion`; `vecinas` (alrededor del impacto, siguiendo la línea con dos impactos alineados); `densidad` (colocaciones que cubren los impactos).
- **Momento**: `enseguida` hunde lo tocado apenas lo encuentra; `tras-tres` sigue buscando hasta haber encontrado tres barcos.
- **Reparto** (solo con salvas y persecución): `todo-perseguir`, `mitad` (como mucho la mitad de la salva a perseguir) o `max-prob` (las celdas que más probabilidad suman; solo con búsqueda y persecución por densidad).

Sin persecución, el momento y el reparto no aplican; sin salvas, el reparto no aplica. «Partidas en solitario»: una estrategia contra una flota al azar, 1000 partidas, todas las estrategias contra las mismas flotas; con salvas tira siempre 5 por ronda porque nadie le hunde barcos. «Repetir turno» no cambia el resultado en solitario (solo cambia de quién es el turno), por eso las tablas en solitario con y sin esa variante son las mismas; se diferencia en los duelos. Duelos: 500 partidas, de a pares con las mismas flotas y los lados intercambiados, así cada lado empieza la mitad y juega con cada flota.

## Resumen: niveles

Estrategia asignada a cada nivel en el código (`Difficulty.strategy`). La última columna es solo una referencia: la que menos tiros necesita en solitario en cada combinación, que no siempre es la que mejor duela.

| Variantes | Fácil | Normal | Difícil | Extremo | Referencia: mejor en solitario |
|---|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` | `densidad/densidad/tras-tres/max-prob` |

### Tiros promedio por nivel, reglas clásicas (1000 partidas en solitario)

| Nivel | Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 95.3 | 97.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 50.1 | 50.0 | 62 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 42.4 | 43.0 | 50 |
| Extremo | `densidad/densidad/enseguida/todo-perseguir` | 38.3 | 38.0 | 46 |

Los tiros promedio bajan de nivel en nivel. ✅

### Duelos entre niveles vecinos (500 partidas)

| Variantes | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil | Referencia: mejor en solitario vs Difícil |
|---|---:|---:|---:|---:|
| clásicas | 100.0 % | 74.2 % | 68.0 % | 68.0 % |
| salvas | 100.0 % | 68.6 % | 56.2 % | 56.2 % |
| barcos pegados | 99.0 % | 70.6 % | 68.8 % | 68.8 % |
| barcos pegados + salvas | 100.0 % | 61.0 % | 55.8 % | 55.8 % |
| repetir turno | 100.0 % | 73.4 % | 68.8 % | 68.8 % |
| repetir turno + salvas | 99.4 % | 59.6 % | 53.0 % | 53.0 % |
| repetir turno + barcos pegados | 98.2 % | 69.8 % | 64.0 % | 64.0 % |
| repetir turno + barcos pegados + salvas | 97.6 % | 57.4 % | 59.4 % | 43.4 % |

Porcentaje de victorias del nivel más alto. ⚠️ marca los duelos entre niveles que no superan el 50 %. La columna de referencia no es un nivel y no lleva marca.

## clásicas

### Todas las estrategias en solitario

Ordenadas por tiros promedio. ★ la mejor.

| Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` ★ | 38.3 | 38.0 | 46 |
| `densidad/densidad/tras-tres/todo-perseguir` | 38.7 | 39.0 | 46 |
| `densidad/vecinas/enseguida/todo-perseguir` | 39.5 | 39.0 | 47 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 39.5 | 39.0 | 48 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 39.9 | 40.0 | 49 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 39.9 | 40.0 | 48 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 40.3 | 40.0 | 49 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 41.0 | 41.0 | 50 |
| `barrido/densidad/enseguida/todo-perseguir` | 41.2 | 42.0 | 48 |
| `barrido/densidad/tras-tres/todo-perseguir` | 41.7 | 42.0 | 49 |
| `damero/densidad/enseguida/todo-perseguir` | 42.4 | 42.0 | 50 |
| `barrido/vecinas/enseguida/todo-perseguir` | 42.4 | 43.0 | 50 |
| `damero/densidad/tras-tres/todo-perseguir` | 42.8 | 43.0 | 51 |
| `damero/vecinas/enseguida/todo-perseguir` | 43.1 | 43.0 | 51 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 43.7 | 44.0 | 51 |
| `damero/vecinas/tras-tres/todo-perseguir` | 44.3 | 44.0 | 53 |
| `azar/densidad/enseguida/todo-perseguir` | 48.9 | 49.0 | 62 |
| `azar/densidad/tras-tres/todo-perseguir` | 49.7 | 49.0 | 63 |
| `azar/vecinas/enseguida/todo-perseguir` | 50.1 | 50.0 | 62 |
| `azar/vecinas/tras-tres/todo-perseguir` | 50.9 | 51.0 | 65 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 53.6 | 53.0 | 59 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 54.4 | 55.0 | 59 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 74.4 | 75.0 | 80 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 74.7 | 75.0 | 80 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 95.3 | 97.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución | Enseguida (tiros) | Tras tres (tiros) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad | 38.3 | 38.7 | +0.4 |
| densidad / vecinas | 39.5 | 39.9 | +0.5 |
| densidad-espaciada / densidad | 39.5 | 39.9 | +0.4 |
| densidad-espaciada / vecinas | 40.3 | 41.0 | +0.7 |
| barrido / densidad | 41.2 | 41.7 | +0.5 |
| damero / densidad | 42.4 | 42.8 | +0.4 |
| barrido / vecinas | 42.4 | 43.7 | +1.3 |
| damero / vecinas | 43.1 | 44.3 | +1.3 |
| azar / densidad | 48.9 | 49.7 | +0.9 |
| azar / vecinas | 50.1 | 50.9 | +0.8 |

### Niveles

| Nivel | Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 95.3 | 97.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 50.1 | 50.0 | 62 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 42.4 | 43.0 | 50 |
| Extremo | `densidad/densidad/enseguida/todo-perseguir` | 38.3 | 38.0 | 46 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 500 de 500 (100.0 %) |
| Difícil vs Normal | 371 de 500 (74.2 %) |
| Extremo vs Difícil | 340 de 500 (68.0 %) |

## salvas

### Todas las estrategias en solitario

Ordenadas por rondas promedio. ★ la mejor.

| Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|---:|---:|---:|
| `densidad/vecinas/tras-tres/todo-perseguir` ★ | 10.0 | 10.0 | 12 | 49.8 | 50.0 | 60 |
| `densidad/densidad/enseguida/mitad` | 10.0 | 10.0 | 11 | 49.9 | 50.0 | 55 |
| `densidad/densidad/tras-tres/todo-perseguir` | 10.0 | 10.0 | 12 | 50.0 | 50.0 | 60 |
| `densidad/vecinas/enseguida/mitad` | 10.0 | 10.0 | 12 | 50.1 | 50.0 | 60 |
| `densidad/densidad/tras-tres/max-prob` | 10.1 | 10.0 | 12 | 50.5 | 50.0 | 60 |
| `densidad/vecinas/enseguida/todo-perseguir` | 10.1 | 10.0 | 12 | 50.6 | 50.0 | 60 |
| `densidad/densidad/tras-tres/mitad` | 10.2 | 10.0 | 12 | 50.8 | 50.0 | 60 |
| `barrido/densidad/tras-tres/mitad` | 10.2 | 10.0 | 11 | 50.9 | 50.0 | 55 |
| `densidad/densidad/enseguida/todo-perseguir` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad/densidad/enseguida/max-prob` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/max-prob` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad-espaciada/densidad/enseguida/max-prob` | 10.3 | 10.0 | 12 | 51.4 | 50.0 | 60 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.4 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `barrido/densidad/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `barrido/densidad/enseguida/mitad` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `densidad-espaciada/densidad/enseguida/mitad` | 10.3 | 10.0 | 12 | 51.6 | 50.0 | 60 |
| `densidad-espaciada/vecinas/enseguida/mitad` | 10.4 | 10.0 | 12 | 51.9 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.0 | 50.0 | 60 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 10.4 | 10.0 | 12 | 52.0 | 50.0 | 60 |
| `densidad/vecinas/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.1 | 50.0 | 60 |
| `damero/densidad/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.1 | 50.0 | 60 |
| `barrido/vecinas/enseguida/mitad` | 10.5 | 11.0 | 12 | 52.3 | 55.0 | 60 |
| `damero/densidad/tras-tres/todo-perseguir` | 10.5 | 11.0 | 12 | 52.4 | 55.0 | 60 |
| `barrido/densidad/enseguida/todo-perseguir` | 10.5 | 11.0 | 12 | 52.5 | 55.0 | 60 |
| `damero/densidad/enseguida/mitad` | 10.5 | 11.0 | 12 | 52.5 | 55.0 | 60 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| `barrido/vecinas/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| `densidad-espaciada/vecinas/tras-tres/mitad` | 10.6 | 11.0 | 12 | 52.9 | 55.0 | 60 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.9 | 55.0 | 60 |
| `barrido/vecinas/tras-tres/mitad` | 10.6 | 11.0 | 12 | 53.0 | 55.0 | 60 |
| `damero/vecinas/enseguida/mitad` | 10.7 | 11.0 | 12 | 53.3 | 55.0 | 60 |
| `damero/vecinas/tras-tres/todo-perseguir` | 10.7 | 11.0 | 12 | 53.3 | 55.0 | 60 |
| `damero/vecinas/enseguida/todo-perseguir` | 10.7 | 11.0 | 12 | 53.5 | 55.0 | 60 |
| `damero/densidad/enseguida/todo-perseguir` | 10.7 | 11.0 | 12 | 53.6 | 55.0 | 60 |
| `damero/vecinas/tras-tres/mitad` | 10.8 | 11.0 | 12 | 53.8 | 55.0 | 60 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 11.7 | 12.0 | 13 | 58.6 | 60.0 | 65 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 11.9 | 12.0 | 13 | 59.4 | 60.0 | 65 |
| `azar/densidad/tras-tres/mitad` | 12.0 | 12.0 | 15 | 59.9 | 60.0 | 75 |
| `azar/densidad/tras-tres/todo-perseguir` | 12.0 | 12.0 | 15 | 60.0 | 60.0 | 75 |
| `azar/vecinas/enseguida/mitad` | 12.0 | 12.0 | 15 | 60.2 | 60.0 | 75 |
| `azar/vecinas/tras-tres/todo-perseguir` | 12.1 | 12.0 | 15 | 60.3 | 60.0 | 75 |
| `azar/vecinas/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.4 | 60.0 | 75 |
| `azar/densidad/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.6 | 60.0 | 75 |
| `azar/densidad/enseguida/mitad` | 12.1 | 12.0 | 15 | 60.6 | 60.0 | 75 |
| `azar/vecinas/tras-tres/mitad` | 12.2 | 12.0 | 15 | 60.8 | 60.0 | 75 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 15.7 | 16.0 | 17 | 78.5 | 80.0 | 85 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 15.9 | 16.0 | 17 | 79.5 | 80.0 | 85 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.1 | 100.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución / reparto | Enseguida (rondas) | Tras tres (rondas) | Diferencia |
|---|---:|---:|---:|
| densidad / vecinas / todo-perseguir | 10.1 | 10.0 | -0.2 |
| densidad / densidad / mitad | 10.0 | 10.2 | +0.2 |
| densidad / densidad / todo-perseguir | 10.2 | 10.0 | -0.2 |
| densidad / vecinas / mitad | 10.0 | 10.4 | +0.4 |
| densidad / densidad / max-prob | 10.2 | 10.1 | -0.1 |
| barrido / densidad / mitad | 10.3 | 10.2 | -0.1 |
| densidad-espaciada / densidad / max-prob | 10.3 | 10.2 | -0.1 |
| densidad-espaciada / vecinas / todo-perseguir | 10.4 | 10.3 | -0.1 |
| densidad-espaciada / densidad / todo-perseguir | 10.6 | 10.3 | -0.3 |
| barrido / densidad / todo-perseguir | 10.5 | 10.3 | -0.2 |
| densidad-espaciada / densidad / mitad | 10.3 | 10.4 | +0.1 |
| densidad-espaciada / vecinas / mitad | 10.4 | 10.6 | +0.2 |
| damero / densidad / mitad | 10.5 | 10.4 | -0.1 |
| barrido / vecinas / mitad | 10.5 | 10.6 | +0.1 |
| damero / densidad / todo-perseguir | 10.7 | 10.5 | -0.2 |
| barrido / vecinas / todo-perseguir | 10.6 | 10.6 | -0.0 |
| damero / vecinas / mitad | 10.7 | 10.8 | +0.1 |
| damero / vecinas / todo-perseguir | 10.7 | 10.7 | -0.0 |
| azar / densidad / mitad | 12.1 | 12.0 | -0.1 |
| azar / densidad / todo-perseguir | 12.1 | 12.0 | -0.1 |
| azar / vecinas / mitad | 12.0 | 12.2 | +0.1 |
| azar / vecinas / todo-perseguir | 12.1 | 12.1 | -0.0 |

### Reparto de la salva entre perseguir y buscar

Rondas promedio. `max-prob` solo existe con búsqueda y persecución por densidad (—: no aplica).

| Búsqueda / persecución / momento | Todo a perseguir | Mitad | Máx. probabilidad |
|---|---:|---:|---:|
| densidad / vecinas / tras-tres | 10.0 | 10.4 | — |
| densidad / densidad / enseguida | 10.2 | 10.0 | 10.2 |
| densidad / densidad / tras-tres | 10.0 | 10.2 | 10.1 |
| densidad / vecinas / enseguida | 10.1 | 10.0 | — |
| barrido / densidad / tras-tres | 10.3 | 10.2 | — |
| densidad-espaciada / densidad / tras-tres | 10.3 | 10.4 | 10.2 |
| densidad-espaciada / densidad / enseguida | 10.6 | 10.3 | 10.3 |
| densidad-espaciada / vecinas / tras-tres | 10.3 | 10.6 | — |
| barrido / densidad / enseguida | 10.5 | 10.3 | — |
| densidad-espaciada / vecinas / enseguida | 10.4 | 10.4 | — |
| damero / densidad / tras-tres | 10.5 | 10.4 | — |
| barrido / vecinas / enseguida | 10.6 | 10.5 | — |
| damero / densidad / enseguida | 10.7 | 10.5 | — |
| barrido / vecinas / tras-tres | 10.6 | 10.6 | — |
| damero / vecinas / enseguida | 10.7 | 10.7 | — |
| damero / vecinas / tras-tres | 10.7 | 10.8 | — |
| azar / densidad / tras-tres | 12.0 | 12.0 | — |
| azar / vecinas / enseguida | 12.1 | 12.0 | — |
| azar / vecinas / tras-tres | 12.1 | 12.2 | — |
| azar / densidad / enseguida | 12.1 | 12.1 | — |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/enseguida/mitad` | 224 | 276 | 44.8 % |
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 236 | 264 | 47.2 % |
| `densidad/densidad/enseguida/mitad` | `densidad/densidad/tras-tres/todo-perseguir` | 265 | 235 | 53.0 % |

Mejor en la liga: `densidad/densidad/enseguida/mitad`.

### Niveles

| Nivel | Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.1 | 100.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.4 | 60.0 | 75 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| Extremo | `densidad/densidad/enseguida/mitad` | 10.0 | 10.0 | 11 | 49.9 | 50.0 | 55 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 500 de 500 (100.0 %) |
| Difícil vs Normal | 343 de 500 (68.6 %) |
| Extremo vs Difícil | 281 de 500 (56.2 %) |

## barcos pegados

### Todas las estrategias en solitario

Ordenadas por tiros promedio. ★ la mejor.

| Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` ★ | 44.8 | 45.0 | 58 |
| `densidad/vecinas/enseguida/todo-perseguir` | 44.9 | 44.0 | 58 |
| `densidad/densidad/tras-tres/todo-perseguir` | 45.1 | 44.0 | 59 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 46.3 | 46.0 | 60 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 46.4 | 46.0 | 59 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 46.7 | 46.5 | 59 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 46.7 | 46.0 | 61 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 47.7 | 47.0 | 60 |
| `barrido/densidad/tras-tres/todo-perseguir` | 48.8 | 50.0 | 58 |
| `damero/densidad/enseguida/todo-perseguir` | 49.0 | 50.0 | 60 |
| `barrido/densidad/enseguida/todo-perseguir` | 49.1 | 50.0 | 59 |
| `damero/densidad/tras-tres/todo-perseguir` | 49.1 | 50.0 | 59 |
| `barrido/vecinas/enseguida/todo-perseguir` | 49.9 | 50.0 | 60 |
| `damero/vecinas/enseguida/todo-perseguir` | 50.2 | 50.0 | 60 |
| `damero/vecinas/tras-tres/todo-perseguir` | 50.2 | 51.0 | 61 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 50.4 | 51.0 | 60 |
| `azar/vecinas/enseguida/todo-perseguir` | 58.3 | 57.5 | 78 |
| `azar/densidad/enseguida/todo-perseguir` | 58.8 | 57.0 | 80 |
| `azar/densidad/tras-tres/todo-perseguir` | 59.2 | 58.0 | 80 |
| `azar/vecinas/tras-tres/todo-perseguir` | 59.5 | 58.0 | 81 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 66.6 | 66.0 | 70 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 66.7 | 67.0 | 71 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 95.1 | 96.0 | 100 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 95.4 | 97.0 | 100 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 95.5 | 97.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución | Enseguida (tiros) | Tras tres (tiros) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad | 44.8 | 45.1 | +0.3 |
| densidad / vecinas | 44.9 | 46.4 | +1.5 |
| densidad-espaciada / densidad | 46.3 | 46.7 | +0.4 |
| densidad-espaciada / vecinas | 46.7 | 47.7 | +1.0 |
| barrido / densidad | 49.1 | 48.8 | -0.3 |
| damero / densidad | 49.0 | 49.1 | +0.2 |
| barrido / vecinas | 49.9 | 50.4 | +0.6 |
| damero / vecinas | 50.2 | 50.2 | +0.0 |
| azar / vecinas | 58.3 | 59.5 | +1.2 |
| azar / densidad | 58.8 | 59.2 | +0.4 |

### Niveles

| Nivel | Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 95.4 | 97.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 58.3 | 57.5 | 78 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 49.9 | 50.0 | 60 |
| Extremo | `densidad/densidad/enseguida/todo-perseguir` | 44.8 | 45.0 | 58 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 495 de 500 (99.0 %) |
| Difícil vs Normal | 353 de 500 (70.6 %) |
| Extremo vs Difícil | 344 de 500 (68.8 %) |

## barcos pegados + salvas

### Todas las estrategias en solitario

Ordenadas por rondas promedio. ★ la mejor.

| Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|---:|---:|---:|
| `densidad/densidad/tras-tres/max-prob` ★ | 11.0 | 11.0 | 13 | 55.2 | 55.0 | 65 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 11.0 | 11.0 | 13 | 55.2 | 55.0 | 65 |
| `densidad/densidad/tras-tres/todo-perseguir` | 11.1 | 11.0 | 13 | 55.5 | 55.0 | 65 |
| `densidad/vecinas/enseguida/mitad` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/enseguida/max-prob` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/enseguida/mitad` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/tras-tres/mitad` | 11.2 | 11.0 | 13 | 56.2 | 55.0 | 65 |
| `densidad/vecinas/tras-tres/mitad` | 11.2 | 11.0 | 13 | 56.2 | 55.0 | 65 |
| `densidad-espaciada/densidad/enseguida/max-prob` | 11.3 | 11.0 | 14 | 56.3 | 55.0 | 70 |
| `densidad/vecinas/enseguida/todo-perseguir` | 11.3 | 11.0 | 14 | 56.4 | 55.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/max-prob` | 11.3 | 11.0 | 14 | 56.6 | 55.0 | 70 |
| `densidad/densidad/enseguida/todo-perseguir` | 11.3 | 11.0 | 14 | 56.6 | 55.0 | 70 |
| `densidad-espaciada/densidad/enseguida/mitad` | 11.5 | 11.0 | 14 | 57.4 | 55.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 11.5 | 11.0 | 14 | 57.4 | 55.0 | 70 |
| `densidad-espaciada/vecinas/enseguida/mitad` | 11.5 | 11.0 | 14 | 57.5 | 55.0 | 70 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 11.5 | 12.0 | 14 | 57.7 | 60.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/mitad` | 11.6 | 11.0 | 14 | 57.9 | 55.0 | 70 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 11.6 | 12.0 | 14 | 58.1 | 60.0 | 70 |
| `densidad-espaciada/vecinas/tras-tres/mitad` | 11.6 | 12.0 | 14 | 58.2 | 60.0 | 70 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 11.6 | 12.0 | 14 | 58.2 | 60.0 | 70 |
| `barrido/densidad/tras-tres/mitad` | 11.7 | 12.0 | 13 | 58.5 | 60.0 | 65 |
| `barrido/densidad/tras-tres/todo-perseguir` | 11.7 | 12.0 | 13 | 58.6 | 60.0 | 65 |
| `damero/densidad/tras-tres/todo-perseguir` | 11.7 | 12.0 | 14 | 58.6 | 60.0 | 70 |
| `damero/densidad/tras-tres/mitad` | 11.8 | 12.0 | 13 | 58.9 | 60.0 | 65 |
| `damero/densidad/enseguida/mitad` | 11.8 | 12.0 | 14 | 59.2 | 60.0 | 70 |
| `barrido/densidad/enseguida/mitad` | 11.9 | 12.0 | 14 | 59.3 | 60.0 | 70 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 11.9 | 12.0 | 14 | 59.4 | 60.0 | 70 |
| `damero/vecinas/tras-tres/todo-perseguir` | 11.9 | 12.0 | 14 | 59.4 | 60.0 | 70 |
| `damero/vecinas/enseguida/mitad` | 11.9 | 12.0 | 14 | 59.7 | 60.0 | 70 |
| `barrido/vecinas/tras-tres/mitad` | 12.0 | 12.0 | 14 | 59.8 | 60.0 | 70 |
| `barrido/vecinas/enseguida/mitad` | 12.0 | 12.0 | 14 | 59.8 | 60.0 | 70 |
| `barrido/densidad/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 59.9 | 60.0 | 70 |
| `damero/vecinas/tras-tres/mitad` | 12.0 | 12.0 | 14 | 60.0 | 60.0 | 70 |
| `damero/densidad/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.0 | 60.0 | 70 |
| `barrido/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.1 | 60.0 | 70 |
| `damero/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.2 | 60.0 | 70 |
| `azar/vecinas/tras-tres/mitad` | 13.7 | 14.0 | 17 | 68.7 | 70.0 | 85 |
| `azar/densidad/enseguida/mitad` | 13.7 | 14.0 | 18 | 68.7 | 70.0 | 90 |
| `azar/vecinas/enseguida/mitad` | 13.8 | 14.0 | 18 | 68.8 | 70.0 | 90 |
| `azar/vecinas/tras-tres/todo-perseguir` | 13.8 | 14.0 | 18 | 69.0 | 70.0 | 90 |
| `azar/densidad/tras-tres/todo-perseguir` | 13.8 | 14.0 | 18 | 69.1 | 70.0 | 90 |
| `azar/densidad/tras-tres/mitad` | 13.8 | 14.0 | 18 | 69.1 | 70.0 | 90 |
| `azar/vecinas/enseguida/todo-perseguir` | 13.9 | 14.0 | 18 | 69.6 | 70.0 | 90 |
| `azar/densidad/enseguida/todo-perseguir` | 14.0 | 14.0 | 18 | 70.2 | 70.0 | 90 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 14.0 | 14.0 | 15 | 70.2 | 70.0 | 75 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 14.1 | 14.0 | 15 | 70.4 | 70.0 | 75 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 19.3 | 20.0 | 20 | 96.7 | 100.0 | 100 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.2 | 100.0 | 100 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 19.5 | 20.0 | 20 | 97.3 | 100.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución / reparto | Enseguida (rondas) | Tras tres (rondas) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad / max-prob | 11.1 | 11.0 | -0.1 |
| densidad / vecinas / todo-perseguir | 11.3 | 11.0 | -0.2 |
| densidad / densidad / todo-perseguir | 11.3 | 11.1 | -0.2 |
| densidad / vecinas / mitad | 11.1 | 11.2 | +0.1 |
| densidad / densidad / mitad | 11.1 | 11.2 | +0.1 |
| densidad-espaciada / densidad / max-prob | 11.3 | 11.3 | +0.1 |
| densidad-espaciada / densidad / mitad | 11.5 | 11.6 | +0.1 |
| densidad-espaciada / densidad / todo-perseguir | 11.6 | 11.5 | -0.1 |
| densidad-espaciada / vecinas / mitad | 11.5 | 11.6 | +0.1 |
| densidad-espaciada / vecinas / todo-perseguir | 11.6 | 11.5 | -0.1 |
| barrido / densidad / mitad | 11.9 | 11.7 | -0.2 |
| barrido / densidad / todo-perseguir | 12.0 | 11.7 | -0.3 |
| damero / densidad / todo-perseguir | 12.0 | 11.7 | -0.3 |
| damero / densidad / mitad | 11.8 | 11.8 | -0.1 |
| barrido / vecinas / todo-perseguir | 12.0 | 11.9 | -0.2 |
| damero / vecinas / todo-perseguir | 12.0 | 11.9 | -0.2 |
| damero / vecinas / mitad | 11.9 | 12.0 | +0.1 |
| barrido / vecinas / mitad | 12.0 | 12.0 | -0.0 |
| azar / vecinas / mitad | 13.8 | 13.7 | -0.0 |
| azar / densidad / mitad | 13.7 | 13.8 | +0.1 |
| azar / vecinas / todo-perseguir | 13.9 | 13.8 | -0.1 |
| azar / densidad / todo-perseguir | 14.0 | 13.8 | -0.2 |

### Reparto de la salva entre perseguir y buscar

Rondas promedio. `max-prob` solo existe con búsqueda y persecución por densidad (—: no aplica).

| Búsqueda / persecución / momento | Todo a perseguir | Mitad | Máx. probabilidad |
|---|---:|---:|---:|
| densidad / densidad / tras-tres | 11.1 | 11.2 | 11.0 |
| densidad / vecinas / tras-tres | 11.0 | 11.2 | — |
| densidad / vecinas / enseguida | 11.3 | 11.1 | — |
| densidad / densidad / enseguida | 11.3 | 11.1 | 11.1 |
| densidad-espaciada / densidad / enseguida | 11.6 | 11.5 | 11.3 |
| densidad-espaciada / densidad / tras-tres | 11.5 | 11.6 | 11.3 |
| densidad-espaciada / vecinas / enseguida | 11.6 | 11.5 | — |
| densidad-espaciada / vecinas / tras-tres | 11.5 | 11.6 | — |
| barrido / densidad / tras-tres | 11.7 | 11.7 | — |
| damero / densidad / tras-tres | 11.7 | 11.8 | — |
| damero / densidad / enseguida | 12.0 | 11.8 | — |
| barrido / densidad / enseguida | 12.0 | 11.9 | — |
| barrido / vecinas / tras-tres | 11.9 | 12.0 | — |
| damero / vecinas / tras-tres | 11.9 | 12.0 | — |
| damero / vecinas / enseguida | 12.0 | 11.9 | — |
| barrido / vecinas / enseguida | 12.0 | 12.0 | — |
| azar / vecinas / tras-tres | 13.8 | 13.7 | — |
| azar / densidad / enseguida | 14.0 | 13.7 | — |
| azar / vecinas / enseguida | 13.9 | 13.8 | — |
| azar / densidad / tras-tres | 13.8 | 13.8 | — |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/densidad/tras-tres/max-prob` | `densidad/vecinas/tras-tres/todo-perseguir` | 253 | 247 | 50.6 % |
| `densidad/densidad/tras-tres/max-prob` | `densidad/densidad/tras-tres/todo-perseguir` | 234 | 266 | 46.8 % |
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 238 | 262 | 47.6 % |

Mejor en la liga: `densidad/densidad/tras-tres/todo-perseguir`.

### Niveles

| Nivel | Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 19.3 | 20.0 | 20 | 96.7 | 100.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 13.9 | 14.0 | 18 | 69.6 | 70.0 | 90 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.1 | 60.0 | 70 |
| Extremo | `densidad/densidad/tras-tres/todo-perseguir` | 11.1 | 11.0 | 13 | 55.5 | 55.0 | 65 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 500 de 500 (100.0 %) |
| Difícil vs Normal | 305 de 500 (61.0 %) |
| Extremo vs Difícil | 279 de 500 (55.8 %) |

## repetir turno

### Todas las estrategias en solitario

Ordenadas por tiros promedio. ★ la mejor.

| Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` ★ | 38.3 | 38.0 | 46 |
| `densidad/densidad/tras-tres/todo-perseguir` | 38.7 | 39.0 | 46 |
| `densidad/vecinas/enseguida/todo-perseguir` | 39.5 | 39.0 | 47 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 39.5 | 39.0 | 48 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 39.9 | 40.0 | 49 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 39.9 | 40.0 | 48 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 40.3 | 40.0 | 49 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 41.0 | 41.0 | 50 |
| `barrido/densidad/enseguida/todo-perseguir` | 41.2 | 42.0 | 48 |
| `barrido/densidad/tras-tres/todo-perseguir` | 41.7 | 42.0 | 49 |
| `damero/densidad/enseguida/todo-perseguir` | 42.4 | 42.0 | 50 |
| `barrido/vecinas/enseguida/todo-perseguir` | 42.4 | 43.0 | 50 |
| `damero/densidad/tras-tres/todo-perseguir` | 42.8 | 43.0 | 51 |
| `damero/vecinas/enseguida/todo-perseguir` | 43.1 | 43.0 | 51 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 43.7 | 44.0 | 51 |
| `damero/vecinas/tras-tres/todo-perseguir` | 44.3 | 44.0 | 53 |
| `azar/densidad/enseguida/todo-perseguir` | 48.9 | 49.0 | 62 |
| `azar/densidad/tras-tres/todo-perseguir` | 49.7 | 49.0 | 63 |
| `azar/vecinas/enseguida/todo-perseguir` | 50.1 | 50.0 | 62 |
| `azar/vecinas/tras-tres/todo-perseguir` | 50.9 | 51.0 | 65 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 53.6 | 53.0 | 59 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 54.4 | 55.0 | 59 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 74.4 | 75.0 | 80 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 74.7 | 75.0 | 80 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 95.3 | 97.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución | Enseguida (tiros) | Tras tres (tiros) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad | 38.3 | 38.7 | +0.4 |
| densidad / vecinas | 39.5 | 39.9 | +0.5 |
| densidad-espaciada / densidad | 39.5 | 39.9 | +0.4 |
| densidad-espaciada / vecinas | 40.3 | 41.0 | +0.7 |
| barrido / densidad | 41.2 | 41.7 | +0.5 |
| damero / densidad | 42.4 | 42.8 | +0.4 |
| barrido / vecinas | 42.4 | 43.7 | +1.3 |
| damero / vecinas | 43.1 | 44.3 | +1.3 |
| azar / densidad | 48.9 | 49.7 | +0.9 |
| azar / vecinas | 50.1 | 50.9 | +0.8 |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 269 | 231 | 53.8 % |
| `densidad/densidad/enseguida/todo-perseguir` | `densidad/vecinas/enseguida/todo-perseguir` | 276 | 224 | 55.2 % |
| `densidad/densidad/tras-tres/todo-perseguir` | `densidad/vecinas/enseguida/todo-perseguir` | 252 | 248 | 50.4 % |

Mejor en la liga: `densidad/densidad/enseguida/todo-perseguir`.

### Niveles

| Nivel | Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 95.3 | 97.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 50.1 | 50.0 | 62 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 42.4 | 43.0 | 50 |
| Extremo | `densidad/densidad/enseguida/todo-perseguir` | 38.3 | 38.0 | 46 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 500 de 500 (100.0 %) |
| Difícil vs Normal | 367 de 500 (73.4 %) |
| Extremo vs Difícil | 344 de 500 (68.8 %) |

## repetir turno + salvas

### Todas las estrategias en solitario

Ordenadas por rondas promedio. ★ la mejor.

| Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|---:|---:|---:|
| `densidad/vecinas/tras-tres/todo-perseguir` ★ | 10.0 | 10.0 | 12 | 49.8 | 50.0 | 60 |
| `densidad/densidad/enseguida/mitad` | 10.0 | 10.0 | 11 | 49.9 | 50.0 | 55 |
| `densidad/densidad/tras-tres/todo-perseguir` | 10.0 | 10.0 | 12 | 50.0 | 50.0 | 60 |
| `densidad/vecinas/enseguida/mitad` | 10.0 | 10.0 | 12 | 50.1 | 50.0 | 60 |
| `densidad/densidad/tras-tres/max-prob` | 10.1 | 10.0 | 12 | 50.5 | 50.0 | 60 |
| `densidad/vecinas/enseguida/todo-perseguir` | 10.1 | 10.0 | 12 | 50.6 | 50.0 | 60 |
| `densidad/densidad/tras-tres/mitad` | 10.2 | 10.0 | 12 | 50.8 | 50.0 | 60 |
| `barrido/densidad/tras-tres/mitad` | 10.2 | 10.0 | 11 | 50.9 | 50.0 | 55 |
| `densidad/densidad/enseguida/todo-perseguir` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad/densidad/enseguida/max-prob` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/max-prob` | 10.2 | 10.0 | 12 | 51.0 | 50.0 | 60 |
| `densidad-espaciada/densidad/enseguida/max-prob` | 10.3 | 10.0 | 12 | 51.4 | 50.0 | 60 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.4 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `barrido/densidad/tras-tres/todo-perseguir` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `barrido/densidad/enseguida/mitad` | 10.3 | 10.0 | 12 | 51.5 | 50.0 | 60 |
| `densidad-espaciada/densidad/enseguida/mitad` | 10.3 | 10.0 | 12 | 51.6 | 50.0 | 60 |
| `densidad-espaciada/vecinas/enseguida/mitad` | 10.4 | 10.0 | 12 | 51.9 | 50.0 | 60 |
| `densidad-espaciada/densidad/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.0 | 50.0 | 60 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 10.4 | 10.0 | 12 | 52.0 | 50.0 | 60 |
| `densidad/vecinas/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.1 | 50.0 | 60 |
| `damero/densidad/tras-tres/mitad` | 10.4 | 10.0 | 12 | 52.1 | 50.0 | 60 |
| `barrido/vecinas/enseguida/mitad` | 10.5 | 11.0 | 12 | 52.3 | 55.0 | 60 |
| `damero/densidad/tras-tres/todo-perseguir` | 10.5 | 11.0 | 12 | 52.4 | 55.0 | 60 |
| `barrido/densidad/enseguida/todo-perseguir` | 10.5 | 11.0 | 12 | 52.5 | 55.0 | 60 |
| `damero/densidad/enseguida/mitad` | 10.5 | 11.0 | 12 | 52.5 | 55.0 | 60 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| `barrido/vecinas/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| `densidad-espaciada/vecinas/tras-tres/mitad` | 10.6 | 11.0 | 12 | 52.9 | 55.0 | 60 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.9 | 55.0 | 60 |
| `barrido/vecinas/tras-tres/mitad` | 10.6 | 11.0 | 12 | 53.0 | 55.0 | 60 |
| `damero/vecinas/enseguida/mitad` | 10.7 | 11.0 | 12 | 53.3 | 55.0 | 60 |
| `damero/vecinas/tras-tres/todo-perseguir` | 10.7 | 11.0 | 12 | 53.3 | 55.0 | 60 |
| `damero/vecinas/enseguida/todo-perseguir` | 10.7 | 11.0 | 12 | 53.5 | 55.0 | 60 |
| `damero/densidad/enseguida/todo-perseguir` | 10.7 | 11.0 | 12 | 53.6 | 55.0 | 60 |
| `damero/vecinas/tras-tres/mitad` | 10.8 | 11.0 | 12 | 53.8 | 55.0 | 60 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 11.7 | 12.0 | 13 | 58.6 | 60.0 | 65 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 11.9 | 12.0 | 13 | 59.4 | 60.0 | 65 |
| `azar/densidad/tras-tres/mitad` | 12.0 | 12.0 | 15 | 59.9 | 60.0 | 75 |
| `azar/densidad/tras-tres/todo-perseguir` | 12.0 | 12.0 | 15 | 60.0 | 60.0 | 75 |
| `azar/vecinas/enseguida/mitad` | 12.0 | 12.0 | 15 | 60.2 | 60.0 | 75 |
| `azar/vecinas/tras-tres/todo-perseguir` | 12.1 | 12.0 | 15 | 60.3 | 60.0 | 75 |
| `azar/vecinas/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.4 | 60.0 | 75 |
| `azar/densidad/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.6 | 60.0 | 75 |
| `azar/densidad/enseguida/mitad` | 12.1 | 12.0 | 15 | 60.6 | 60.0 | 75 |
| `azar/vecinas/tras-tres/mitad` | 12.2 | 12.0 | 15 | 60.8 | 60.0 | 75 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 15.7 | 16.0 | 17 | 78.5 | 80.0 | 85 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 15.9 | 16.0 | 17 | 79.5 | 80.0 | 85 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.1 | 100.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución / reparto | Enseguida (rondas) | Tras tres (rondas) | Diferencia |
|---|---:|---:|---:|
| densidad / vecinas / todo-perseguir | 10.1 | 10.0 | -0.2 |
| densidad / densidad / mitad | 10.0 | 10.2 | +0.2 |
| densidad / densidad / todo-perseguir | 10.2 | 10.0 | -0.2 |
| densidad / vecinas / mitad | 10.0 | 10.4 | +0.4 |
| densidad / densidad / max-prob | 10.2 | 10.1 | -0.1 |
| barrido / densidad / mitad | 10.3 | 10.2 | -0.1 |
| densidad-espaciada / densidad / max-prob | 10.3 | 10.2 | -0.1 |
| densidad-espaciada / vecinas / todo-perseguir | 10.4 | 10.3 | -0.1 |
| densidad-espaciada / densidad / todo-perseguir | 10.6 | 10.3 | -0.3 |
| barrido / densidad / todo-perseguir | 10.5 | 10.3 | -0.2 |
| densidad-espaciada / densidad / mitad | 10.3 | 10.4 | +0.1 |
| densidad-espaciada / vecinas / mitad | 10.4 | 10.6 | +0.2 |
| damero / densidad / mitad | 10.5 | 10.4 | -0.1 |
| barrido / vecinas / mitad | 10.5 | 10.6 | +0.1 |
| damero / densidad / todo-perseguir | 10.7 | 10.5 | -0.2 |
| barrido / vecinas / todo-perseguir | 10.6 | 10.6 | -0.0 |
| damero / vecinas / mitad | 10.7 | 10.8 | +0.1 |
| damero / vecinas / todo-perseguir | 10.7 | 10.7 | -0.0 |
| azar / densidad / mitad | 12.1 | 12.0 | -0.1 |
| azar / densidad / todo-perseguir | 12.1 | 12.0 | -0.1 |
| azar / vecinas / mitad | 12.0 | 12.2 | +0.1 |
| azar / vecinas / todo-perseguir | 12.1 | 12.1 | -0.0 |

### Reparto de la salva entre perseguir y buscar

Rondas promedio. `max-prob` solo existe con búsqueda y persecución por densidad (—: no aplica).

| Búsqueda / persecución / momento | Todo a perseguir | Mitad | Máx. probabilidad |
|---|---:|---:|---:|
| densidad / vecinas / tras-tres | 10.0 | 10.4 | — |
| densidad / densidad / enseguida | 10.2 | 10.0 | 10.2 |
| densidad / densidad / tras-tres | 10.0 | 10.2 | 10.1 |
| densidad / vecinas / enseguida | 10.1 | 10.0 | — |
| barrido / densidad / tras-tres | 10.3 | 10.2 | — |
| densidad-espaciada / densidad / tras-tres | 10.3 | 10.4 | 10.2 |
| densidad-espaciada / densidad / enseguida | 10.6 | 10.3 | 10.3 |
| densidad-espaciada / vecinas / tras-tres | 10.3 | 10.6 | — |
| barrido / densidad / enseguida | 10.5 | 10.3 | — |
| densidad-espaciada / vecinas / enseguida | 10.4 | 10.4 | — |
| damero / densidad / tras-tres | 10.5 | 10.4 | — |
| barrido / vecinas / enseguida | 10.6 | 10.5 | — |
| damero / densidad / enseguida | 10.7 | 10.5 | — |
| barrido / vecinas / tras-tres | 10.6 | 10.6 | — |
| damero / vecinas / enseguida | 10.7 | 10.7 | — |
| damero / vecinas / tras-tres | 10.7 | 10.8 | — |
| azar / densidad / tras-tres | 12.0 | 12.0 | — |
| azar / vecinas / enseguida | 12.1 | 12.0 | — |
| azar / vecinas / tras-tres | 12.1 | 12.2 | — |
| azar / densidad / enseguida | 12.1 | 12.1 | — |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/enseguida/mitad` | 204 | 296 | 40.8 % |
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 246 | 254 | 49.2 % |
| `densidad/densidad/enseguida/mitad` | `densidad/densidad/tras-tres/todo-perseguir` | 294 | 206 | 58.8 % |

Mejor en la liga: `densidad/densidad/enseguida/mitad`.

### Niveles

| Nivel | Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.1 | 100.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 12.1 | 12.0 | 15 | 60.4 | 60.0 | 75 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 10.6 | 11.0 | 12 | 52.8 | 55.0 | 60 |
| Extremo | `densidad/densidad/enseguida/mitad` | 10.0 | 10.0 | 11 | 49.9 | 50.0 | 55 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 497 de 500 (99.4 %) |
| Difícil vs Normal | 298 de 500 (59.6 %) |
| Extremo vs Difícil | 265 de 500 (53.0 %) |

## repetir turno + barcos pegados

### Todas las estrategias en solitario

Ordenadas por tiros promedio. ★ la mejor.

| Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` ★ | 44.8 | 45.0 | 58 |
| `densidad/vecinas/enseguida/todo-perseguir` | 44.9 | 44.0 | 58 |
| `densidad/densidad/tras-tres/todo-perseguir` | 45.1 | 44.0 | 59 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 46.3 | 46.0 | 60 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 46.4 | 46.0 | 59 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 46.7 | 46.5 | 59 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 46.7 | 46.0 | 61 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 47.7 | 47.0 | 60 |
| `barrido/densidad/tras-tres/todo-perseguir` | 48.8 | 50.0 | 58 |
| `damero/densidad/enseguida/todo-perseguir` | 49.0 | 50.0 | 60 |
| `barrido/densidad/enseguida/todo-perseguir` | 49.1 | 50.0 | 59 |
| `damero/densidad/tras-tres/todo-perseguir` | 49.1 | 50.0 | 59 |
| `barrido/vecinas/enseguida/todo-perseguir` | 49.9 | 50.0 | 60 |
| `damero/vecinas/enseguida/todo-perseguir` | 50.2 | 50.0 | 60 |
| `damero/vecinas/tras-tres/todo-perseguir` | 50.2 | 51.0 | 61 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 50.4 | 51.0 | 60 |
| `azar/vecinas/enseguida/todo-perseguir` | 58.3 | 57.5 | 78 |
| `azar/densidad/enseguida/todo-perseguir` | 58.8 | 57.0 | 80 |
| `azar/densidad/tras-tres/todo-perseguir` | 59.2 | 58.0 | 80 |
| `azar/vecinas/tras-tres/todo-perseguir` | 59.5 | 58.0 | 81 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 66.6 | 66.0 | 70 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 66.7 | 67.0 | 71 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 95.1 | 96.0 | 100 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 95.4 | 97.0 | 100 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 95.5 | 97.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución | Enseguida (tiros) | Tras tres (tiros) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad | 44.8 | 45.1 | +0.3 |
| densidad / vecinas | 44.9 | 46.4 | +1.5 |
| densidad-espaciada / densidad | 46.3 | 46.7 | +0.4 |
| densidad-espaciada / vecinas | 46.7 | 47.7 | +1.0 |
| barrido / densidad | 49.1 | 48.8 | -0.3 |
| damero / densidad | 49.0 | 49.1 | +0.2 |
| barrido / vecinas | 49.9 | 50.4 | +0.6 |
| damero / vecinas | 50.2 | 50.2 | +0.0 |
| azar / vecinas | 58.3 | 59.5 | +1.2 |
| azar / densidad | 58.8 | 59.2 | +0.4 |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/densidad/enseguida/todo-perseguir` | `densidad/vecinas/enseguida/todo-perseguir` | 263 | 237 | 52.6 % |
| `densidad/densidad/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 252 | 248 | 50.4 % |
| `densidad/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 247 | 253 | 49.4 % |

Mejor en la liga: `densidad/densidad/enseguida/todo-perseguir`.

### Niveles

| Nivel | Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 95.4 | 97.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 58.3 | 57.5 | 78 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 49.9 | 50.0 | 60 |
| Extremo | `densidad/densidad/enseguida/todo-perseguir` | 44.8 | 45.0 | 58 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 491 de 500 (98.2 %) |
| Difícil vs Normal | 349 de 500 (69.8 %) |
| Extremo vs Difícil | 320 de 500 (64.0 %) |

## repetir turno + barcos pegados + salvas

### Todas las estrategias en solitario

Ordenadas por rondas promedio. ★ la mejor.

| Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---:|---:|---:|---:|---:|---:|
| `densidad/densidad/tras-tres/max-prob` ★ | 11.0 | 11.0 | 13 | 55.2 | 55.0 | 65 |
| `densidad/vecinas/tras-tres/todo-perseguir` | 11.0 | 11.0 | 13 | 55.2 | 55.0 | 65 |
| `densidad/densidad/tras-tres/todo-perseguir` | 11.1 | 11.0 | 13 | 55.5 | 55.0 | 65 |
| `densidad/vecinas/enseguida/mitad` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/enseguida/max-prob` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/enseguida/mitad` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |
| `densidad/densidad/tras-tres/mitad` | 11.2 | 11.0 | 13 | 56.2 | 55.0 | 65 |
| `densidad/vecinas/tras-tres/mitad` | 11.2 | 11.0 | 13 | 56.2 | 55.0 | 65 |
| `densidad-espaciada/densidad/enseguida/max-prob` | 11.3 | 11.0 | 14 | 56.3 | 55.0 | 70 |
| `densidad/vecinas/enseguida/todo-perseguir` | 11.3 | 11.0 | 14 | 56.4 | 55.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/max-prob` | 11.3 | 11.0 | 14 | 56.6 | 55.0 | 70 |
| `densidad/densidad/enseguida/todo-perseguir` | 11.3 | 11.0 | 14 | 56.6 | 55.0 | 70 |
| `densidad-espaciada/densidad/enseguida/mitad` | 11.5 | 11.0 | 14 | 57.4 | 55.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/todo-perseguir` | 11.5 | 11.0 | 14 | 57.4 | 55.0 | 70 |
| `densidad-espaciada/vecinas/enseguida/mitad` | 11.5 | 11.0 | 14 | 57.5 | 55.0 | 70 |
| `densidad-espaciada/vecinas/tras-tres/todo-perseguir` | 11.5 | 12.0 | 14 | 57.7 | 60.0 | 70 |
| `densidad-espaciada/densidad/tras-tres/mitad` | 11.6 | 11.0 | 14 | 57.9 | 55.0 | 70 |
| `densidad-espaciada/densidad/enseguida/todo-perseguir` | 11.6 | 12.0 | 14 | 58.1 | 60.0 | 70 |
| `densidad-espaciada/vecinas/tras-tres/mitad` | 11.6 | 12.0 | 14 | 58.2 | 60.0 | 70 |
| `densidad-espaciada/vecinas/enseguida/todo-perseguir` | 11.6 | 12.0 | 14 | 58.2 | 60.0 | 70 |
| `barrido/densidad/tras-tres/mitad` | 11.7 | 12.0 | 13 | 58.5 | 60.0 | 65 |
| `barrido/densidad/tras-tres/todo-perseguir` | 11.7 | 12.0 | 13 | 58.6 | 60.0 | 65 |
| `damero/densidad/tras-tres/todo-perseguir` | 11.7 | 12.0 | 14 | 58.6 | 60.0 | 70 |
| `damero/densidad/tras-tres/mitad` | 11.8 | 12.0 | 13 | 58.9 | 60.0 | 65 |
| `damero/densidad/enseguida/mitad` | 11.8 | 12.0 | 14 | 59.2 | 60.0 | 70 |
| `barrido/densidad/enseguida/mitad` | 11.9 | 12.0 | 14 | 59.3 | 60.0 | 70 |
| `barrido/vecinas/tras-tres/todo-perseguir` | 11.9 | 12.0 | 14 | 59.4 | 60.0 | 70 |
| `damero/vecinas/tras-tres/todo-perseguir` | 11.9 | 12.0 | 14 | 59.4 | 60.0 | 70 |
| `damero/vecinas/enseguida/mitad` | 11.9 | 12.0 | 14 | 59.7 | 60.0 | 70 |
| `barrido/vecinas/tras-tres/mitad` | 12.0 | 12.0 | 14 | 59.8 | 60.0 | 70 |
| `barrido/vecinas/enseguida/mitad` | 12.0 | 12.0 | 14 | 59.8 | 60.0 | 70 |
| `barrido/densidad/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 59.9 | 60.0 | 70 |
| `damero/vecinas/tras-tres/mitad` | 12.0 | 12.0 | 14 | 60.0 | 60.0 | 70 |
| `damero/densidad/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.0 | 60.0 | 70 |
| `barrido/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.1 | 60.0 | 70 |
| `damero/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.2 | 60.0 | 70 |
| `azar/vecinas/tras-tres/mitad` | 13.7 | 14.0 | 17 | 68.7 | 70.0 | 85 |
| `azar/densidad/enseguida/mitad` | 13.7 | 14.0 | 18 | 68.7 | 70.0 | 90 |
| `azar/vecinas/enseguida/mitad` | 13.8 | 14.0 | 18 | 68.8 | 70.0 | 90 |
| `azar/vecinas/tras-tres/todo-perseguir` | 13.8 | 14.0 | 18 | 69.0 | 70.0 | 90 |
| `azar/densidad/tras-tres/todo-perseguir` | 13.8 | 14.0 | 18 | 69.1 | 70.0 | 90 |
| `azar/densidad/tras-tres/mitad` | 13.8 | 14.0 | 18 | 69.1 | 70.0 | 90 |
| `azar/vecinas/enseguida/todo-perseguir` | 13.9 | 14.0 | 18 | 69.6 | 70.0 | 90 |
| `azar/densidad/enseguida/todo-perseguir` | 14.0 | 14.0 | 18 | 70.2 | 70.0 | 90 |
| `damero/sin-persecucion/enseguida/todo-perseguir` | 14.0 | 14.0 | 15 | 70.2 | 70.0 | 75 |
| `barrido/sin-persecucion/enseguida/todo-perseguir` | 14.1 | 14.0 | 15 | 70.4 | 70.0 | 75 |
| `azar/sin-persecucion/enseguida/todo-perseguir` | 19.3 | 20.0 | 20 | 96.7 | 100.0 | 100 |
| `densidad/sin-persecucion/enseguida/todo-perseguir` | 19.4 | 20.0 | 20 | 97.2 | 100.0 | 100 |
| `densidad-espaciada/sin-persecucion/enseguida/todo-perseguir` | 19.5 | 20.0 | 20 | 97.3 | 100.0 | 100 |

### Hundir enseguida o seguir buscando hasta encontrar tres barcos

| Búsqueda / persecución / reparto | Enseguida (rondas) | Tras tres (rondas) | Diferencia |
|---|---:|---:|---:|
| densidad / densidad / max-prob | 11.1 | 11.0 | -0.1 |
| densidad / vecinas / todo-perseguir | 11.3 | 11.0 | -0.2 |
| densidad / densidad / todo-perseguir | 11.3 | 11.1 | -0.2 |
| densidad / vecinas / mitad | 11.1 | 11.2 | +0.1 |
| densidad / densidad / mitad | 11.1 | 11.2 | +0.1 |
| densidad-espaciada / densidad / max-prob | 11.3 | 11.3 | +0.1 |
| densidad-espaciada / densidad / mitad | 11.5 | 11.6 | +0.1 |
| densidad-espaciada / densidad / todo-perseguir | 11.6 | 11.5 | -0.1 |
| densidad-espaciada / vecinas / mitad | 11.5 | 11.6 | +0.1 |
| densidad-espaciada / vecinas / todo-perseguir | 11.6 | 11.5 | -0.1 |
| barrido / densidad / mitad | 11.9 | 11.7 | -0.2 |
| barrido / densidad / todo-perseguir | 12.0 | 11.7 | -0.3 |
| damero / densidad / todo-perseguir | 12.0 | 11.7 | -0.3 |
| damero / densidad / mitad | 11.8 | 11.8 | -0.1 |
| barrido / vecinas / todo-perseguir | 12.0 | 11.9 | -0.2 |
| damero / vecinas / todo-perseguir | 12.0 | 11.9 | -0.2 |
| damero / vecinas / mitad | 11.9 | 12.0 | +0.1 |
| barrido / vecinas / mitad | 12.0 | 12.0 | -0.0 |
| azar / vecinas / mitad | 13.8 | 13.7 | -0.0 |
| azar / densidad / mitad | 13.7 | 13.8 | +0.1 |
| azar / vecinas / todo-perseguir | 13.9 | 13.8 | -0.1 |
| azar / densidad / todo-perseguir | 14.0 | 13.8 | -0.2 |

### Reparto de la salva entre perseguir y buscar

Rondas promedio. `max-prob` solo existe con búsqueda y persecución por densidad (—: no aplica).

| Búsqueda / persecución / momento | Todo a perseguir | Mitad | Máx. probabilidad |
|---|---:|---:|---:|
| densidad / densidad / tras-tres | 11.1 | 11.2 | 11.0 |
| densidad / vecinas / tras-tres | 11.0 | 11.2 | — |
| densidad / vecinas / enseguida | 11.3 | 11.1 | — |
| densidad / densidad / enseguida | 11.3 | 11.1 | 11.1 |
| densidad-espaciada / densidad / enseguida | 11.6 | 11.5 | 11.3 |
| densidad-espaciada / densidad / tras-tres | 11.5 | 11.6 | 11.3 |
| densidad-espaciada / vecinas / enseguida | 11.6 | 11.5 | — |
| densidad-espaciada / vecinas / tras-tres | 11.5 | 11.6 | — |
| barrido / densidad / tras-tres | 11.7 | 11.7 | — |
| damero / densidad / tras-tres | 11.7 | 11.8 | — |
| damero / densidad / enseguida | 12.0 | 11.8 | — |
| barrido / densidad / enseguida | 12.0 | 11.9 | — |
| barrido / vecinas / tras-tres | 11.9 | 12.0 | — |
| damero / vecinas / tras-tres | 11.9 | 12.0 | — |
| damero / vecinas / enseguida | 12.0 | 11.9 | — |
| barrido / vecinas / enseguida | 12.0 | 12.0 | — |
| azar / vecinas / tras-tres | 13.8 | 13.7 | — |
| azar / densidad / enseguida | 14.0 | 13.7 | — |
| azar / vecinas / enseguida | 13.9 | 13.8 | — |
| azar / densidad / tras-tres | 13.8 | 13.8 | — |

### Duelos entre las tres mejores en solitario (500 partidas)

| A | B | Victorias A | Victorias B | % A |
|---|---|---:|---:|---:|
| `densidad/densidad/tras-tres/max-prob` | `densidad/vecinas/tras-tres/todo-perseguir` | 250 | 250 | 50.0 % |
| `densidad/densidad/tras-tres/max-prob` | `densidad/densidad/tras-tres/todo-perseguir` | 252 | 248 | 50.4 % |
| `densidad/vecinas/tras-tres/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` | 250 | 250 | 50.0 % |

Mejor en la liga: `densidad/densidad/tras-tres/max-prob`.

### Niveles

| Nivel | Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |
|---|---|---:|---:|---:|---:|---:|---:|
| Fácil | `azar/sin-persecucion/enseguida/todo-perseguir` | 19.3 | 20.0 | 20 | 96.7 | 100.0 | 100 |
| Normal | `azar/vecinas/enseguida/todo-perseguir` | 13.9 | 14.0 | 18 | 69.6 | 70.0 | 90 |
| Difícil | `barrido/vecinas/enseguida/todo-perseguir` | 12.0 | 12.0 | 14 | 60.1 | 60.0 | 70 |
| Extremo | `densidad/densidad/enseguida/max-prob` | 11.1 | 11.0 | 13 | 55.6 | 55.0 | 65 |

| Duelo (500 partidas) | Victorias del nivel alto |
|---|---:|
| Normal vs Fácil | 488 de 500 (97.6 %) |
| Difícil vs Normal | 287 de 500 (57.4 %) |
| Extremo vs Difícil | 297 de 500 (59.4 %) |

## Niveles en el tablero Chico 8×8

Flota: battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 60.0 | 32.7 | 28.3 | 26.0 | ✅ | 100.0 % | 68.2 % | 66.0 % |
| salvas | 61.2 | 39.7 | 35.1 | 34.8 | ✅ | 99.8 % | 61.0 % | 52.2 % |
| barcos pegados | 60.3 | 39.2 | 32.4 | 29.3 | ✅ | 98.4 % | 66.4 % | 65.0 % |
| barcos pegados + salvas | 61.4 | 43.9 | 38.4 | 37.2 | ✅ | 99.4 % | 59.8 % | 37.4 % ⚠️ |
| repetir turno | 60.1 | 32.5 | 28.4 | 26.1 | ✅ | 99.8 % | 66.6 % | 66.8 % |
| repetir turno + salvas | 61.4 | 39.4 | 35.1 | 34.6 | ✅ | 97.0 % | 58.0 % | 51.2 % |
| repetir turno + barcos pegados | 59.9 | 38.7 | 32.9 | 29.7 | ✅ | 96.8 % | 66.4 % | 67.6 % |
| repetir turno + barcos pegados + salvas | 61.3 | 44.0 | 38.8 | 36.2 | ✅ | 96.2 % | 56.2 % | 59.2 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

## Niveles en el tablero Clásico 10×10

Flota: carrier (5), battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 95.3 | 50.1 | 42.4 | 38.3 | ✅ | 100.0 % | 74.2 % | 68.0 % |
| salvas | 97.1 | 60.4 | 52.8 | 49.9 | ✅ | 100.0 % | 68.6 % | 56.2 % |
| barcos pegados | 95.4 | 58.3 | 49.9 | 44.8 | ✅ | 99.0 % | 70.6 % | 68.8 % |
| barcos pegados + salvas | 96.7 | 69.6 | 60.1 | 55.5 | ✅ | 100.0 % | 61.0 % | 55.8 % |
| repetir turno | 95.5 | 50.4 | 42.7 | 38.6 | ✅ | 100.0 % | 73.4 % | 68.8 % |
| repetir turno + salvas | 97.1 | 60.5 | 53.2 | 49.8 | ✅ | 99.4 % | 59.6 % | 53.0 % |
| repetir turno + barcos pegados | 95.4 | 59.3 | 50.0 | 44.8 | ✅ | 98.2 % | 69.8 % | 64.0 % |
| repetir turno + barcos pegados + salvas | 97.2 | 69.5 | 60.5 | 55.7 | ✅ | 97.6 % | 57.4 % | 59.4 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

## Niveles en el tablero Grande 12×12

Flota: carrier (5), battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 136.8 | 71.3 | 58.5 | 52.5 | ✅ | 100.0 % | 72.0 % | 67.0 % |
| salvas | 138.9 | 83.0 | 69.4 | 64.4 | ✅ | 100.0 % | 62.4 % | 64.4 % |
| barcos pegados | 136.9 | 82.7 | 65.3 | 58.5 | ✅ | 98.8 % | 73.4 % | 69.4 % |
| barcos pegados + salvas | 138.5 | 90.8 | 77.5 | 70.8 | ✅ | 100.0 % | 64.2 % | 52.0 % |
| repetir turno | 136.8 | 71.3 | 58.3 | 52.6 | ✅ | 99.8 % | 69.4 % | 73.0 % |
| repetir turno + salvas | 138.5 | 82.6 | 69.6 | 64.2 | ✅ | 99.6 % | 60.6 % | 62.6 % |
| repetir turno + barcos pegados | 137.0 | 81.7 | 66.3 | 58.9 | ✅ | 99.2 % | 72.0 % | 67.6 % |
| repetir turno + barcos pegados + salvas | 138.4 | 91.2 | 77.5 | 69.8 | ✅ | 100.0 % | 57.2 % | 59.4 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

## Niveles en el tablero Chico 8×8 con tiros especiales

Cada jugador tiene un sonar y una bomba en cruz. Cada celda de la bomba cuenta como un tiro; el sonar ocupa el turno sin tiros. Fácil los usa en momentos al azar; los demás, la bomba para perseguir y el sonar para buscar cuando el turno vale pocos tiros.

Flota: battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 59.6 | 29.1 | 26.2 | 24.0 | ✅ | 100.0 % | 63.6 % | 70.6 % |
| salvas | 60.4 | 39.9 | 35.2 | 35.0 | ✅ | 100.0 % | 59.2 % | 54.0 % |
| barcos pegados | 59.3 | 33.3 | 29.0 | 26.2 | ✅ | 98.8 % | 64.0 % | 70.2 % |
| barcos pegados + salvas | 60.9 | 44.3 | 38.6 | 37.1 | ✅ | 99.6 % | 56.6 % | 39.0 % ⚠️ |
| repetir turno | 59.4 | 29.1 | 26.1 | 24.1 | ✅ | 99.8 % | 67.2 % | 68.2 % |
| repetir turno + salvas | 60.9 | 39.5 | 35.2 | 34.8 | ✅ | 97.2 % | 59.6 % | 51.2 % |
| repetir turno + barcos pegados | 59.4 | 33.5 | 29.4 | 26.2 | ✅ | 98.8 % | 59.6 % | 67.2 % |
| repetir turno + barcos pegados + salvas | 60.6 | 44.2 | 39.0 | 36.3 | ✅ | 96.4 % | 57.0 % | 60.0 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

## Niveles en el tablero Clásico 10×10 con tiros especiales

Cada jugador tiene un sonar y una bomba en cruz. Cada celda de la bomba cuenta como un tiro; el sonar ocupa el turno sin tiros. Fácil los usa en momentos al azar; los demás, la bomba para perseguir y el sonar para buscar cuando el turno vale pocos tiros.

Flota: carrier (5), battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 95.1 | 46.3 | 39.9 | 36.4 | ✅ | 100.0 % | 71.6 % | 69.0 % |
| salvas | 96.4 | 60.4 | 52.8 | 49.9 | ✅ | 100.0 % | 66.6 % | 55.6 % |
| barcos pegados | 95.3 | 54.8 | 46.7 | 41.3 | ✅ | 99.4 % | 67.0 % | 66.8 % |
| barcos pegados + salvas | 96.4 | 69.6 | 60.1 | 55.5 | ✅ | 100.0 % | 60.0 % | 55.6 % |
| repetir turno | 95.2 | 46.9 | 40.5 | 36.3 | ✅ | 100.0 % | 70.4 % | 71.4 % |
| repetir turno + salvas | 96.6 | 60.5 | 53.2 | 49.8 | ✅ | 99.6 % | 59.6 % | 53.6 % |
| repetir turno + barcos pegados | 94.9 | 54.1 | 46.6 | 41.4 | ✅ | 99.8 % | 67.4 % | 68.8 % |
| repetir turno + barcos pegados + salvas | 96.2 | 69.5 | 60.5 | 55.7 | ✅ | 99.0 % | 57.8 % | 58.6 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

## Niveles en el tablero Grande 12×12 con tiros especiales

Cada jugador tiene un sonar y una bomba en cruz. Cada celda de la bomba cuenta como un tiro; el sonar ocupa el turno sin tiros. Fácil los usa en momentos al azar; los demás, la bomba para perseguir y el sonar para buscar cuando el turno vale pocos tiros.

Flota: carrier (5), battleship (4), cruiser (3), submarine (3), destroyer (2). Tiros promedio para hundir toda la flota en solitario (1000 partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos (500 partidas). ✅ si los tiros promedio bajan de nivel en nivel.

| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |
|---|---:|---:|---:|---:|:-:|---:|---:|---:|
| clásicas | 136.8 | 67.6 | 56.1 | 50.0 | ✅ | 99.8 % | 73.8 % | 69.6 % |
| salvas | 138.5 | 83.0 | 69.4 | 64.4 | ✅ | 100.0 % | 62.8 % | 65.0 % |
| barcos pegados | 136.5 | 75.7 | 61.9 | 54.8 | ✅ | 99.4 % | 72.4 % | 66.8 % |
| barcos pegados + salvas | 138.1 | 90.8 | 77.5 | 70.8 | ✅ | 100.0 % | 64.2 % | 52.8 % |
| repetir turno | 136.9 | 67.5 | 55.6 | 49.6 | ✅ | 100.0 % | 70.2 % | 68.8 % |
| repetir turno + salvas | 138.4 | 82.6 | 69.6 | 64.2 | ✅ | 99.8 % | 59.4 % | 62.0 % |
| repetir turno + barcos pegados | 136.5 | 76.2 | 62.8 | 55.5 | ✅ | 99.6 % | 67.6 % | 65.8 % |
| repetir turno + barcos pegados + salvas | 138.0 | 91.2 | 77.5 | 69.8 | ✅ | 99.6 % | 58.6 % | 60.6 % |

| Variantes | Fácil | Normal | Difícil | Extremo |
|---|---|---|---|---|
| clásicas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/tras-tres/todo-perseguir` |
| repetir turno | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/mitad` |
| repetir turno + barcos pegados | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/todo-perseguir` |
| repetir turno + barcos pegados + salvas | `azar/sin-persecucion/enseguida/todo-perseguir` | `azar/vecinas/enseguida/todo-perseguir` | `barrido/vecinas/enseguida/todo-perseguir` | `densidad/densidad/enseguida/max-prob` |

