# Original procedural synthesis of the Retro papel sound set (no samples used).
import math, random, struct, sys, wave, os
SR = 22050
out = sys.argv[1]

def biquad(x, kind, f, q=0.8):
    w = 2*math.pi*f/SR; a = math.sin(w)/(2*q); c = math.cos(w)
    if kind == 'bp': b0, b1, b2 = a, 0, -a
    elif kind == 'hp': b0, b1, b2 = (1+c)/2, -(1+c), (1+c)/2
    else: b0, b1, b2 = (1-c)/2, 1-c, (1-c)/2
    a0, a1, a2 = 1+a, -2*c, 1-a
    y = []; x1 = x2 = y1 = y2 = 0.0
    for s in x:
        v = (b0*s + b1*x1 + b2*x2 - a1*y1 - a2*y2)/a0
        x2, x1, y2, y1 = x1, s, y1, v
        y.append(v)
    return y

def silence(sec): return [0.0]*int(sec*SR)
def mix(base, add, at=0.0, gain=1.0):
    i0 = int(at*SR)
    need = i0 + len(add)
    if len(base) < need: base += [0.0]*(need-len(base))
    for i, v in enumerate(add): base[i0+i] += v*gain
    return base

def stroke(rng, dur, speed=lambda t: 1.0, bright=3800, grain=0.35):
    """Graphite dragged over paper: band-passed noise, modulated by stroke speed plus paper-tooth grain."""
    n = int(dur*SR)
    noise = [rng.uniform(-1, 1) for _ in range(n)]
    body = biquad(biquad(noise, 'bp', bright, 0.7), 'hp', 900)
    tooth = 0.0; res = []
    for i, v in enumerate(body):
        t = i/n
        if rng.random() < 0.004: tooth = 1.0
        tooth *= 0.985
        env = min(1, t*n/(0.006*SR)) * min(1, (1-t)*n/(0.012*SR))
        res.append(v*env*speed(t)*(1+grain*tooth*rng.uniform(.5, 1.5)))
    return res

def tap(rng, dur=0.05, f=1800):
    n = int(dur*SR)
    x = [rng.uniform(-1, 1)*math.exp(-i/(0.006*SR)) for i in range(n)]
    thump = [0.6*math.sin(2*math.pi*220*i/SR)*math.exp(-i/(0.01*SR)) for i in range(n)]
    return [a+b for a, b in zip(biquad(x, 'bp', f, 1.2), thump)]

def crumple(rng, dur):
    """Paper crumpling: sparse broadband crackles of varying size, denser in the middle."""
    n = int(dur*SR); res = [0.0]*n
    t = 0
    while t < n:
        p = t/n; density = 0.25 + math.sin(math.pi*p)
        size = int(rng.uniform(.002, .02)*SR)
        amp = rng.uniform(.2, 1)*(0.4+0.6*math.sin(math.pi*p))
        for i in range(min(size, n-t)):
            res[t+i] += rng.uniform(-1, 1)*amp*math.exp(-i/(size/3+1))
        t += int(rng.uniform(.004, .03)*SR/density)
    return biquad(biquad(res, 'hp', 500), 'lp', 7000)

def note(freq, dur, kind='marimba', vib=0.0, slide=0.0):
    n = int(dur*SR); res = []; ph = 0.0
    for i in range(n):
        t = i/SR; f = freq*(1+slide*t/dur)*(1+vib*math.sin(2*math.pi*5.5*t))
        ph += 2*math.pi*f/SR
        if kind == 'marimba':
            env = math.exp(-t*9)*min(1, t/0.003)
            v = math.sin(ph) + 0.25*math.sin(4*ph)*math.exp(-t*30)
        else:  # kazoo-ish buzzy hum
            env = min(1, t/0.03)*min(1, (dur-t)/0.06)
            v = sum(math.sin(k*ph)/k for k in range(1, 7))*0.6
        res.append(v*env)
    return res

def write(name, x, peak=0.85):
    m = max(abs(v) for v in x) or 1
    fade = int(0.01*SR)
    for i in range(fade): x[-1-i] *= i/fade
    with wave.open(os.path.join(out, name), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b''.join(struct.pack('<h', int(v/m*peak*32767)) for v in x))

rng = random.Random(1919)
# Button: soft pencil tick on the page.
write('paper_button.wav', tap(rng, 0.06, 2600) + silence(0.02), 0.6)
# Shot: pencil lands on the paper and starts a short flick.
x = tap(rng, 0.06, 1600); x = mix(x, stroke(rng, 0.09, lambda t: 1-t), 0.02, 0.5)
write('paper_shot.wav', x + silence(0.03), 0.75)
# Miss: tap and a tiny circular dot being inked.
x = tap(rng, 0.05, 1500)
x = mix(x, stroke(rng, 0.22, lambda t: 0.6+0.4*math.sin(2*math.pi*3*t)**2, 3200), 0.03, 0.6)
write('paper_miss.wav', x, 0.7)
# Hit: two firm crossing strokes (the X).
x = stroke(rng, 0.17, lambda t: math.sin(math.pi*t)**0.5, 4200)
x = mix(x, stroke(rng, 0.17, lambda t: math.sin(math.pi*t)**0.5, 4600), 0.24)
x = mix(x, tap(rng, 0.04, 1200), 0.0, 0.6)
write('paper_hit.wav', x, 0.85)
# Sunk: rapid back-and-forth scratch-out (tachón) then crumpled paper.
x = stroke(rng, 0.62, lambda t: 0.35+0.65*abs(math.sin(2*math.pi*5.5*t)), 3600, 0.6)
x = mix(x, crumple(rng, 0.55), 0.5, 0.55)
write('paper_sunk.wav', x, 0.85)
# Victory: playful marimba arpeggio with a pencil flourish under it.
x = []
for i, (f, at) in enumerate([(523.25, 0), (659.25, .11), (783.99, .22), (1046.5, .33), (783.99, .5), (1046.5, .6)]):
    x = mix(x, note(f, 0.6 if i == 5 else 0.3), at, 0.9 if i == 5 else 0.7)
x = mix(x, stroke(rng, 0.45, lambda t: math.sin(math.pi*t), 4500), 0.6, 0.12)
write('paper_victory.wav', x, 0.8)
# Defeat: kazoo "wah-wah" descending, then the sheet is crumpled.
x = []
for f, at, d in [(392, 0, .26), (370, .3, .26), (349.2, .6, .26), (329.6, .9, .55)]:
    x = mix(x, note(f, d, 'kazoo', vib=0.012 if d > .3 else 0, slide=-0.06 if d > .3 else 0), at, 0.5)
x = mix(x, crumple(rng, 0.5), 1.05, 0.35)
write('paper_defeat.wav', x, 0.78)
