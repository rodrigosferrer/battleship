#!/usr/bin/env python3
"""Genera los sonidos originales del tema Naval moderna.

Sólo usa la biblioteca estándar de Python. Todo es síntesis propia (osciladores
y ruido filtrado); no hay muestras de terceros. Ejecutar desde la raíz del repo:

    python3 app/src/main/java/com/battleship/theme/naval/tools/naval_sounds.py

Cada evento es un único archivo autocontenido, porque `Feedback` reproduce un
solo stream a la vez. El volumen se empareja por sonoridad: se aplica una
ponderación K aproximada (ITU-R BS.1770), se mide la ventana de 400 ms más
fuerte y se lleva a TARGET_LUFS con techo de pico en PEAK_CEILING.
"""

import math
import os
import random
import struct
import wave

RATE = 44100
TARGET_LUFS = -15.0
PEAK_CEILING = 10 ** (-1.0 / 20)
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), *[".."] * 6, "composeResources", "files")


# ---------------------------------------------------------------- primitives

def silence(seconds):
    return [0.0] * int(seconds * RATE)


def mix(target, source, start=0.0, gain=1.0):
    offset = int(start * RATE)
    needed = offset + len(source)
    if needed > len(target):
        target.extend([0.0] * (needed - len(target)))
    for i, value in enumerate(source):
        target[offset + i] += value * gain
    return target


def envelope(n, attack, decay, curve=1.0):
    """Ataque lineal y caída exponencial; decay es la constante de tiempo."""
    out = []
    a = max(1, int(attack * RATE))
    for i in range(n):
        if i < a:
            out.append((i / a) ** curve)
        else:
            out.append(math.exp(-(i - a) / (decay * RATE)))
    return out


def sweep(seconds, f0, f1, shape=math.sin, phase=0.0):
    n = int(seconds * RATE)
    out = []
    for i in range(n):
        t = i / n
        f = f0 * (f1 / f0) ** t
        phase += 2 * math.pi * f / RATE
        out.append(shape(phase))
    return out


def noise(seconds, rng):
    return [rng.uniform(-1, 1) for _ in range(int(seconds * RATE))]


def lowpass(signal, cutoff):
    alpha = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    y, out = 0.0, []
    for x in signal:
        y += alpha * (x - y)
        out.append(y)
    return out


def highpass(signal, cutoff):
    low = lowpass(signal, cutoff)
    return [x - l for x, l in zip(signal, low)]


def bandpass(signal, low, high):
    return highpass(lowpass(signal, high), low)


def apply(signal, env):
    return [s * e for s, e in zip(signal, env)]


def ping(freq, seconds, decay, rng=None, detune=0.0):
    """Ping de sonar: seno con un leve parcial inarmónico y cola larga."""
    n = int(seconds * RATE)
    env = envelope(n, 0.004, decay)
    out = []
    for i in range(n):
        t = i / RATE
        f = freq * (1 + detune * math.exp(-t * 8))
        out.append(env[i] * (math.sin(2 * math.pi * f * t)
                             + 0.18 * math.sin(2 * math.pi * f * 2.76 * t) * math.exp(-t * 9)))
    return out


def echo(signal, delay, feedback, taps=3):
    out = list(signal)
    for k in range(1, taps + 1):
        mix(out, signal, delay * k, feedback ** k)
    return out


def explosion(rng, seconds, body_cutoff, boom_from, boom_to, crackle_rate):
    n = int(seconds * RATE)
    body = apply(lowpass(lowpass(noise(seconds, rng), body_cutoff), body_cutoff * 1.4),
                 envelope(n, 0.006, seconds * 0.28))
    boom = apply(sweep(seconds, boom_from, boom_to), envelope(n, 0.003, seconds * 0.32))
    crack = [0.0] * n
    t = 0.0
    while t < seconds * 0.85:
        t += rng.expovariate(crackle_rate)
        start = int(t * RATE)
        grain = int(RATE * rng.uniform(0.002, 0.007))
        amp = math.exp(-t / (seconds * 0.35)) * rng.uniform(0.3, 1.0)
        for j in range(grain):
            if start + j < n:
                crack[start + j] += amp * rng.uniform(-1, 1) * (1 - j / grain)
    crack = highpass(crack, 1200)
    out = [0.0] * n
    mix(out, body, gain=1.6)
    mix(out, boom, gain=1.0)
    mix(out, crack, gain=0.55)
    return out


# ---------------------------------------------------------------- loudness

def biquad(signal, b, a):
    x1 = x2 = y1 = y2 = 0.0
    out = []
    for x in signal:
        y = (b[0] * x + b[1] * x1 + b[2] * x2 - a[1] * y1 - a[2] * y2) / a[0]
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def k_weight(signal):
    # High shelf +4 dB a 1.5 kHz y high-pass a 38 Hz (RBJ), como BS.1770.
    w = 2 * math.pi * 1500 / RATE
    gain = 10 ** (4 / 40)
    alpha = math.sin(w) / 2 * math.sqrt(2)
    cos = math.cos(w)
    sq = 2 * math.sqrt(gain) * alpha
    shelf_b = [gain * ((gain + 1) + (gain - 1) * cos + sq),
               -2 * gain * ((gain - 1) + (gain + 1) * cos),
               gain * ((gain + 1) + (gain - 1) * cos - sq)]
    shelf_a = [(gain + 1) - (gain - 1) * cos + sq,
               2 * ((gain - 1) - (gain + 1) * cos),
               (gain + 1) - (gain - 1) * cos - sq]
    w = 2 * math.pi * 38 / RATE
    alpha = math.sin(w) / (2 * 0.5)
    cos = math.cos(w)
    hp_b = [(1 + cos) / 2, -(1 + cos), (1 + cos) / 2]
    hp_a = [1 + alpha, -2 * cos, 1 - alpha]
    return biquad(biquad(signal, shelf_b, shelf_a), hp_b, hp_a)


def momentary_max(signal):
    weighted = k_weight(signal)
    window = int(0.4 * RATE)
    padded = weighted + [0.0] * window
    squares = [v * v for v in padded]
    acc = sum(squares[:window])
    best = acc
    for i in range(window, len(squares)):
        acc += squares[i] - squares[i - window]
        best = max(best, acc)
    return -0.691 + 10 * math.log10(max(best / window, 1e-12))


def soft_limit(signal, ceiling):
    knee = ceiling * 0.7
    out = []
    for s in signal:
        m = abs(s)
        if m > knee:
            m = knee + (ceiling - knee) * math.tanh((m - knee) / (ceiling - knee))
        out.append(math.copysign(m, s))
    return out


def finish(signal, fade=0.02):
    n = int(fade * RATE)
    signal = list(signal)
    for i in range(min(n, len(signal))):
        signal[-1 - i] *= i / n
    for _ in range(4):
        gain = 10 ** ((TARGET_LUFS - momentary_max(signal)) / 20)
        signal = soft_limit([s * gain for s in signal], PEAK_CEILING)
    return signal


def write(name, signal):
    path = os.path.join(OUT, name)
    with wave.open(path, "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s)) * 32767)) for s in signal))
    peak = 20 * math.log10(max(abs(s) for s in signal))
    print(f"{name:24s} {len(signal) / RATE:5.2f} s  {momentary_max(signal):6.1f} LUFS(M max)  pico {peak:5.1f} dBFS")


# ---------------------------------------------------------------- events

def shot(rng):
    out = silence(0.5)
    mix(out, apply(highpass(noise(0.012, rng), 2500), envelope(int(0.012 * RATE), 0.0005, 0.003)), 0, 0.8)
    mix(out, apply(sweep(0.35, 140, 42), envelope(int(0.35 * RATE), 0.002, 0.07)), 0, 1.0)
    whoosh = bandpass(noise(0.45, rng), 300, 2600)
    mix(out, apply(whoosh, envelope(len(whoosh), 0.01, 0.11)), 0.005, 0.7)
    return out


def splash(rng):
    out = silence(0.85)
    mix(out, apply(sweep(0.06, 420, 140), envelope(int(0.06 * RATE), 0.002, 0.025)), 0, 0.7)
    body = bandpass(noise(0.7, rng), 500, 5200)
    mix(out, apply(body, envelope(len(body), 0.012, 0.16)), 0.01, 1.0)
    for _ in range(14):
        start = rng.uniform(0.12, 0.62)
        f0 = rng.uniform(700, 1500)
        drop = apply(sweep(0.035, f0, f0 * rng.uniform(1.6, 2.4)), envelope(int(0.035 * RATE), 0.002, 0.009))
        mix(out, drop, start, rng.uniform(0.12, 0.3) * (1.1 - start))
    return out


def hit(rng):
    out = silence(1.2)
    mix(out, apply(highpass(noise(0.02, rng), 1800), envelope(int(0.02 * RATE), 0.0005, 0.005)), 0, 0.9)
    mix(out, explosion(rng, 1.15, 700, 85, 32, 70), 0.004)
    return out


def sunk(rng):
    out = silence(2.4)
    mix(out, explosion(rng, 1.3, 900, 75, 28, 90), 0, 1.1)
    # Gemido metálico del casco que se parte.
    n = int(1.3 * RATE)
    groan, phase = [], 0.0
    for i in range(n):
        t = i / RATE
        f = 96 * (0.62 ** (t / 1.3)) * (1 + 0.025 * math.sin(2 * math.pi * 5.5 * t))
        phase += 2 * math.pi * f / RATE
        groan.append(sum(math.sin(phase * h) / h for h in range(1, 7)))
    groan = bandpass(groan, 120, 900)
    env = [min(1, i / (0.25 * RATE)) * math.exp(-i / (0.6 * RATE)) for i in range(n)]
    mix(out, apply(groan, env), 0.45, 0.9)
    # Burbujas que suben.
    t = 0.85
    while t < 2.2:
        size = rng.uniform(0.5, 1.0)
        f0 = rng.uniform(220, 520) / size
        bubble = apply(sweep(0.06, f0, f0 * 1.9), envelope(int(0.06 * RATE), 0.004, 0.018))
        mix(out, bubble, t, 0.28 * size * (2.3 - t))
        t += rng.expovariate(18)
    return out


def victory(rng):
    out = silence(1.9)
    notes = [523.25, 659.25, 783.99, 1046.5]
    for i, f in enumerate(notes):
        mix(out, echo(ping(f, 0.9, 0.22), 0.11, 0.3), i * 0.13, 0.55)
    for f in (523.25, 783.99, 1046.5, 1318.5):
        mix(out, ping(f, 1.3, 0.45, detune=0.0), 0.56, 0.32)
    return out


def defeat(rng):
    out = silence(2.1)
    for i, f in enumerate((392.0, 311.13, 261.63)):
        mix(out, echo(ping(f, 0.9, 0.24, detune=-0.01), 0.16, 0.35), i * 0.24, 0.6)
    n = int(1.5 * RATE)
    drone = []
    for i in range(n):
        t = i / RATE
        trem = 0.75 + 0.25 * math.sin(2 * math.pi * 3.2 * t)
        drone.append(trem * (math.sin(2 * math.pi * 130.81 * t) + 0.5 * math.sin(2 * math.pi * 155.56 * t)
                             + 0.3 * math.sin(2 * math.pi * 65.41 * t)))
    env = [min(1, i / (0.15 * RATE)) * math.exp(-i / (0.55 * RATE)) for i in range(n)]
    mix(out, apply(drone, env), 0.6, 0.45)
    return out


def button(rng):
    out = silence(0.11)
    mix(out, apply(highpass(noise(0.004, rng), 3000), envelope(int(0.004 * RATE), 0.0003, 0.001)), 0, 0.4)
    mix(out, ping(1480, 0.1, 0.028), 0.002, 0.8)
    return out


EVENTS = {
    "naval_fx_shot.wav": shot,
    "naval_fx_miss.wav": splash,
    "naval_fx_hit.wav": hit,
    "naval_fx_sunk.wav": sunk,
    "naval_fx_victory.wav": victory,
    "naval_fx_defeat.wav": defeat,
    "naval_fx_button.wav": button,
}

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for index, (name, make) in enumerate(EVENTS.items()):
        write(name, finish(make(random.Random(1940 + index))))
