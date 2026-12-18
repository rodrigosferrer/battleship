"""Arma los siete sonidos del tema Realista a partir de las grabaciones de CREDITS.md.

Uso: python3 -I render_sounds.py FFMPEG CARPETA_DE_ORIGINALES CARPETA_DE_SALIDA

FFMPEG es la ruta del ejecutable de ffmpeg (con libmp3lame). Necesita numpy.

Cada sonido es un tramo de una grabación, a veces con el tono bajado o mezclado con otra. Después se
iguala el volumen: el tramo de 400 ms más fuerte de cada sonido queda en TARGET_LUFS, sin pasar de
PEAK_DBFS. La salida es MP3 mono de 44,1 kHz.
"""
import json
import subprocess
import sys
from pathlib import Path

import numpy as np

RATE = 44_100
TARGET_LUFS = -15.0
PEAK_DBFS = -1.0
BITRATE = "96k"

FFMPEG, SOURCES, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def load(name: str, start: float, end: float, pitch: float = 1.0) -> np.ndarray:
    """Un tramo mono de [start, end) segundos. Con [pitch] < 1 suena más grave y más largo."""
    filters = f"atrim={start}:{end},asetpts=N/SR/TB"
    if pitch != 1.0:
        filters += f",asetrate={RATE * pitch:.0f},aresample={RATE}"
    raw = subprocess.run(
        [FFMPEG, "-v", "error", "-i", str(SOURCES / name), "-af", filters, "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"],
        capture_output=True, check=True,
    ).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64)


def fade(x: np.ndarray, fade_in: float, fade_out: float) -> np.ndarray:
    x = x.copy()
    n_in, n_out = int(fade_in * RATE), int(fade_out * RATE)
    if n_in:
        x[:n_in] *= np.linspace(0, 1, n_in)
    if n_out:
        x[-n_out:] *= np.linspace(1, 0, n_out) ** 2
    return x


def mix(base: np.ndarray, other: np.ndarray, at: float, gain: float) -> np.ndarray:
    start = int(at * RATE)
    out = np.zeros(max(len(base), start + len(other)))
    out[:len(base)] += base
    out[start:start + len(other)] += other * gain
    return out


def max_momentary(x: np.ndarray) -> float:
    """El volumen del tramo de 400 ms más fuerte, en LUFS, medido por ffmpeg (ebur128)."""
    padded = np.concatenate([x, np.zeros(int(.4 * RATE))])
    result = subprocess.run(
        [FFMPEG, "-hide_banner", "-nostats", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-",
         "-af", "ebur128=metadata=1,ametadata=print:key=lavfi.r128.M:file=-", "-f", "null", "-"],
        input=padded.astype(np.float32).tobytes(), capture_output=True, check=True,
    ).stdout.decode()
    values = [float(line.split("=")[1]) for line in result.splitlines() if line.startswith("lavfi.r128.M=")]
    return max(v for v in values if v > -120)


def level(x: np.ndarray) -> np.ndarray:
    gain = 10 ** ((TARGET_LUFS - max_momentary(x)) / 20)
    x = x * gain
    peak = np.abs(x).max()
    ceiling = 10 ** (PEAK_DBFS / 20)
    if peak > ceiling:
        # Un limitador suave: comprime sólo las puntas que pasan del techo.
        x = np.where(np.abs(x) > ceiling * .7, np.sign(x) * (ceiling * .7 + (ceiling * .3) * np.tanh((np.abs(x) - ceiling * .7) / (ceiling * .3))), x)
    return x


def save(name: str, x: np.ndarray) -> dict:
    x = level(x)
    path = OUT / f"realistic_{name}.mp3"
    subprocess.run(
        [FFMPEG, "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-",
         "-c:a", "libmp3lame", "-b:a", BITRATE, "-map_metadata", "-1", "-id3v2_version", "0", "-write_xing", "1", str(path)],
        input=x.astype(np.float32).tobytes(), check=True,
    )
    return {"file": path.name, "seconds": round(len(x) / RATE, 2), "bytes": path.stat().st_size,
            "max_momentary_lufs": round(max_momentary(x), 1), "peak_dbfs": round(20 * np.log10(np.abs(x).max()), 1)}


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    report = [
        # Disparo: un cañonazo filmado por el gobierno de EE. UU., sin la cola larga del eco.
        save("shot", fade(load("cannon_shot.mp3", .05, 1.25), .005, .5)),
        # Agua: la piedra más grande que cae al agua, más grave para que suene a columna de agua.
        save("miss", fade(load("rocks_in_water.mp3", 7.75, 9.15, pitch=.72), .005, .6)),
        # Impacto: una explosión de la Marina de EE. UU., entera.
        save("hit", fade(load("fire_explosion.mp3", 0, 1.23), .003, .35)),
        # Hundido: la explosión grande, y el agua que burbujea sobre el casco que se va. Dura menos de
        # 2,2 s: el tiro que gana suena 280 ms después del tiro y la pantalla final llega a los 2600 ms.
        save("sunk", fade(mix(
            fade(load("explosive.mp3", 0, 1.6, pitch=.85), .003, .6),
            fade(load("bubbles.mp3", 2.3, 3.3, pitch=.8), .15, .45),
            at=.7, gain=.55,
        ), 0, .3)),
        # Victoria y derrota: los primeros compases de «Charge» y de «Taps».
        save("victory", fade(load("charge.mp3", 1.0, 4.6), .02, .7)),
        save("defeat", fade(load("taps.mp3", .2, 5.0), .05, 1.0)),
        # Botón: un interruptor.
        save("button", fade(load("switch.mp3", .28, .5), .002, .08)),
    ]
    print(json.dumps(report, indent=1))


main()
