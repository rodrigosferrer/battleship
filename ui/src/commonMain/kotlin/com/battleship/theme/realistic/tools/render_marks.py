"""Genera las marcas de casilla del tema Realista (`realistic_mark_*.webp`).

Uso, desde la raíz del repo:
    python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_marks.py ORIGINALES DESTINO [HOJA.png]

ORIGINALES tiene las tres fotos de CREDITS.md con estos nombres: `kure.jpg`, `mikuma.jpg` y
`fogata.jpg`. Los recortes van en fracciones de la imagen, así que sirve cualquier resolución de
la misma foto. HOJA.png, si se pasa, es una hoja de prueba con cada marca en color y en grises.

Necesita numpy, scipy, pillow y cwebp.
"""
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

SIDE = 128  # una casilla, como las imágenes de los barcos
WORK = SIDE * 4  # las marcas dibujadas se trazan a 4x y se reducen


def photo(path, box):
    """Recorte [x0, y0, x1, y1] en fracciones, en RGB de 0 a 1."""
    im = Image.open(path).convert('RGB')
    w, h = im.size
    im = im.crop((int(box[0] * w), int(box[1] * h), int(box[2] * w), int(box[3] * h)))
    return np.asarray(im, dtype=np.float32) / 255


def gray(rgb):
    return rgb @ np.array([.299, .587, .114], dtype=np.float32)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def radius(n):
    """Distancia al centro de un cuadrado de n × n: 0 en el centro, 1 en el medio de cada borde."""
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    c = (n - 1) / 2
    return np.hypot(x - c, y - c) / (n / 2)


def noise(n, sigma, seed):
    r = np.random.default_rng(seed).standard_normal((n, n)).astype(np.float32)
    r = ndimage.gaussian_filter(r, sigma, mode='wrap')
    return (r - r.mean()) / (r.std() + 1e-6)


def rgba(rgb, alpha):
    return np.dstack([np.clip(rgb, 0, 1), np.clip(alpha, 0, 1)])


def place(layer, fraction):
    """Reduce [layer] (RGBA) para que su lado mayor ocupe [fraction] de la casilla, centrada."""
    im = Image.fromarray((layer * 255).astype(np.uint8), 'RGBA')
    scale = fraction * SIDE / max(im.size)
    im = im.resize((max(1, round(im.width * scale)), max(1, round(im.height * scale))), Image.LANCZOS)
    out = Image.new('RGBA', (SIDE, SIDE))
    out.alpha_composite(im, ((SIDE - im.width) // 2, (SIDE - im.height) // 2))
    return out


# --- Marcas hechas con fotos -------------------------------------------------------------

def splash(src):
    """Agua fallada: la espuma blanca de una bomba que cayó al agua, vista desde el avión."""
    rgb = photo(os.path.join(src, 'kure.jpg'), (0, .165, .14, .285))
    l = gray(rgb)
    h, w = l.shape
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    # Elipse alrededor de la salpicadura de arriba: deja afuera la de abajo, que la toca.
    oval = np.hypot((x - w * .47) / (w * .47), (y - h * .45) / (h * .47))
    inside = smooth(.16, .5, l) * (1 - smooth(.9, 1.02, oval))
    # La foto quema los blancos: se estira el contraste adentro de la espuma para recuperar la textura.
    lo, hi = np.percentile(l[inside > .5], [5, 99])
    t = np.clip((l - lo) / (hi - lo + 1e-6), 0, 1)
    alpha = inside * (.5 + .45 * t)
    color = np.stack([.45 + .53 * t, .55 + .44 * t, .62 + .37 * t], -1)
    return place(rgba(color, alpha), .78)


def smoke(src):
    """Humo de petróleo visto desde arriba: oscuro, con las crestas iluminadas por el sol."""
    rgb = photo(os.path.join(src, 'kure.jpg'), (.225, .2, .425, .42))
    side = min(rgb.shape[:2])
    l = gray(rgb[:side, :side])
    l = (l - l.min()) / (l.max() - l.min() + 1e-6)
    edge = radius(side) + .25 * noise(side, side / 10, 9)
    mass = ndimage.gaussian_filter(smooth(.08, .4, l), side / 40)
    shape = np.clip(mass * 1.6, 0, 1) * (1 - smooth(.55, .95, edge))
    lit = l ** 1.4
    color = np.stack([.12 + .5 * lit, .11 + .47 * lit, .1 + .44 * lit], -1)
    return place(rgba(color, shape * .95), 1)


def fire(src):
    """Brasas y llamas de una fogata, en una mancha de bordes irregulares."""
    rgb = photo(os.path.join(src, 'fogata.jpg'), (.47, .5, .62, .6))
    side = min(rgb.shape[:2])
    rgb = rgb[:side, :side]
    heat = rgb.max(-1)
    edge = radius(side) + .1 * noise(side, side / 8, 5)
    alpha = smooth(.12, .45, heat) * (1 - smooth(.35, .72, edge))
    return place(rgba(rgb * 1.25, alpha), .74)


def burn(src):
    """Chapa quemada y abollada del crucero Mikuma, en tonos de hollín y óxido."""
    rgb = photo(os.path.join(src, 'mikuma.jpg'), (.25, .62, .42, .74))
    side = min(rgb.shape[:2])
    l = gray(rgb[:side, :side])
    l = (l - l.min()) / (l.max() - l.min() + 1e-6)
    color = np.stack([.05 + .34 * l, .045 + .24 * l, .04 + .18 * l], -1)
    edge = radius(side) + .18 * noise(side, side / 14, 3)
    return place(rgba(color, 1 - smooth(.62, .8, edge)), .8)


# --- Marcas dibujadas ---------------------------------------------------------------------

def stamp(path, width, seed, closed=False):
    """Trazo de lápiz graso: discos superpuestos a lo largo del camino, con un temblor suave."""
    pts = np.array(path + ([path[0]] if closed else []), dtype=np.float32) * WORK
    seg = np.hypot(*np.diff(pts, axis=0).T)
    t = np.concatenate([[0], np.cumsum(seg)])
    s = np.arange(0, t[-1], width / 5)
    xy = np.stack([np.interp(s, t, pts[:, 0]), np.interp(s, t, pts[:, 1])], -1)
    rng = np.random.default_rng(seed)
    wobble = ndimage.gaussian_filter1d(rng.standard_normal(len(s)), 12) * width * .9
    d = np.gradient(xy, axis=0)
    nrm = np.stack([-d[:, 1], d[:, 0]], -1) / (np.hypot(*d.T)[:, None] + 1e-6)
    xy += nrm * wobble[:, None]
    press = .85 + .15 * ndimage.gaussian_filter1d(rng.standard_normal(len(s)), 20)
    im = Image.new('L', (WORK, WORK))
    g = ImageDraw.Draw(im)
    for (x, y), p in zip(xy, press):
        r = width / 2 * p
        g.ellipse((x - r, y - r, x + r, y + r), fill=255)
    return np.asarray(im, dtype=np.float32) / 255


def wax(strokes, color, opacity=1.0):
    """Une los trazos, les da la textura de la cera y un contorno oscuro para que se lean sobre el casco."""
    a = np.clip(sum(strokes), 0, 1)
    grain = np.clip(.62 + .5 * noise(WORK, 1.3, 7), 0, 1)
    body = a * grain * opacity
    # Contorno oscuro alrededor del trazo: separa la marca del casco claro, también en grises.
    shade = np.clip(ndimage.gaussian_filter(ndimage.grey_dilation(a, size=(9, 9)), 5) * 1.4, 0, 1) * .7
    alpha = body + shade * (1 - body)
    rgb = np.zeros((WORK, WORK, 3), np.float32)
    rgb[:] = color
    rgb *= (body / np.maximum(alpha, 1e-6))[..., None]
    return place(rgba(rgb, alpha), 1)


def circle(cx, cy, r, turns=1.08, start=-.6, n=90):
    a = start + np.linspace(0, 2 * np.pi * turns, n)
    return list(zip(cx + r * np.cos(a), cy + r * np.sin(a)))


YELLOW = (.98, .83, .32)
RED = (1, .36, .28)
MAGENTA = (.9, .5, .9)
WHITE = (.94, .94, .9)


def selected():
    """Seleccionada: un círculo de lápiz graso amarillo con la cruz de una mira."""
    w = WORK * .075
    arms = [[(.5, .06), (.5, .36)], [(.5, .64), (.5, .94)], [(.06, .5), (.36, .5)], [(.64, .5), (.94, .5)]]
    return wax([stamp(circle(.5, .5, .3), w, 1)] + [stamp(p, w, 2 + i) for i, p in enumerate(arms)], YELLOW)


def invalid():
    """Inválida: una cruz roja gruesa de lápiz graso, de esquina a esquina."""
    w = WORK * .15
    return wax([stamp([(.2, .2), (.8, .8)], w, 11), stamp([(.8, .2), (.2, .8)], w, 12)], RED)


def forbidden():
    """Prohibida: rayado de zona restringida de una carta náutica. Las rayas siguen de una casilla a la otra."""
    w = WORK * .05
    lines = []
    for k in range(-4, 5):
        # Raya x - y = k/4: pasa por las esquinas y por los cuartos de cada borde.
        a, b = max(0, k / 4), min(1, 1 + k / 4)
        if b - a > .01:
            lines.append(stamp([(a, a - k / 4), (b, b - k / 4)], w, 20 + k))
    return wax(lines, MAGENTA, .9)


def queued():
    """En espera: un triángulo blanco, más chico y fino que la mira."""
    tri = [(.5, .24), (.76, .7), (.24, .7)]
    return wax([stamp(tri, WORK * .055, 31, closed=True)], WHITE, .85)


def sonar(echo):
    """Casilla barrida: una pantalla de sonar de fósforo verde. Con barco, además, el eco brillante."""
    n = WORK
    r = radius(n)
    y, x = np.mgrid[0:n, 0:n].astype(np.float32) / n - .5
    angle = np.arctan2(y, x)
    disc = 1 - smooth(.8, .84, r)
    glass = .55 + .12 * noise(n, 2, 41)
    ring = lambda rr, w: np.exp(-((r - rr) / w) ** 2)
    lines = .55 * (ring(.42, .012) + ring(.8, .016)) + .35 * (np.exp(-(x / .004) ** 2) + np.exp(-(y / .004) ** 2)) * (r < .8)
    trail = ((angle + 2.2) % (2 * np.pi)) / (2 * np.pi)
    sweep = np.where(trail > .82, (trail - .82) / .18, 0) ** 2 * (r < .8)
    glow = lines + .55 * sweep
    if echo:
        ex, ey = x - .1, y + .08
        glow = glow + 2.2 * np.exp(-((ex / .2) ** 2 + (ey / .14) ** 2) ** .8) * (.75 + .25 * noise(n, 4, 43))
    phosphor = np.stack([.16 + .5 * glow, .55 + .45 * glow, .3 + .4 * glow], -1)
    base = np.array([.03, .13, .07], np.float32)
    rgb = base * glass[..., None] + phosphor * np.clip(glow, 0, 1)[..., None]
    rim = ring(.82, .02) * .9
    rgb = rgb * (1 - rim[..., None]) + np.array([.6, .62, .58]) * rim[..., None]
    return place(rgba(rgb, np.maximum(disc * .9, rim)), .92)


def save(im, path):
    png = path[:-5] + '.png'
    im.save(png)
    subprocess.run(['cwebp', '-quiet', '-q', '82', '-alpha_q', '90', '-m', '6', png, '-o', path], check=True)
    os.remove(png)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    marks = {
        'miss': splash(src),
        'smoke': smoke(src),
        'fire': fire(src),
        'burn': burn(src),
        'scan_empty': sonar(False),
        'scan_echo': sonar(True),
        'selected': selected(),
        'invalid': invalid(),
        'forbidden': forbidden(),
        'queued': queued(),
    }
    for name, im in marks.items():
        save(im, os.path.join(dst, f'realistic_mark_{name}.webp'))
    if len(sys.argv) > 3:
        sheet(marks, dst, sys.argv[3])


def sheet(marks, dst, out):
    """Cada caso sobre el mar y sobre un barco, a 22 y 64 px, en color y en grises."""
    sea = Image.open(os.path.join(dst, 'realistic_sea.webp')).convert('RGBA').crop((0, 0, SIDE, SIDE))
    hull = Image.open(os.path.join(dst, 'realistic_battleship_h.webp')).convert('RGBA').crop((SIDE, 0, 2 * SIDE, SIDE))
    sunk = Image.open(os.path.join(dst, 'realistic_battleship_sunk_h.webp')).convert('RGBA').crop((SIDE, 0, 2 * SIDE, SIDE))

    def cell(*layers):
        c = sea.copy()
        for layer in layers:
            c.alpha_composite(layer)
        return c

    def hit_hull():
        burnt = Image.composite(marks['burn'], Image.new('RGBA', (SIDE, SIDE)), hull.getchannel('A'))
        return cell(hull, burnt, marks['smoke'].resize((96, 96)).crop((-16, -16, 112, 112)), marks['fire'])

    cases = [
        ('agua', cell()), ('fallada', cell(marks['miss'])), ('impacto rival', cell(marks['smoke'], marks['fire'])),
        ('barco', cell(hull)), ('impacto propio', hit_hull()), ('hundido', cell(marks['smoke'], sunk)),
        ('sonar vacío', cell(marks['scan_empty'])), ('sonar eco', cell(marks['scan_echo'])),
        ('elegida', cell(marks['selected'])), ('elegida barco', cell(hull, marks['selected'])),
        ('en espera', cell(marks['queued'])), ('inválida barco', cell(hull, marks['invalid'])),
        ('prohibida', cell(marks['forbidden'])), ('prohibida barco', cell(hull, marks['forbidden'])),
    ]
    rows = []
    for size in (64, 22):
        for mode in ('RGB', 'L'):
            row = Image.new('RGB', (len(cases) * (size + 6), size + 6), (90, 0, 0))
            for i, (_, c) in enumerate(cases):
                row.paste(c.convert('RGB').resize((size, size), Image.LANCZOS).convert(mode).convert('RGB'), (i * (size + 6), 3))
            rows.append(row.resize((row.width * 3 if size == 22 else row.width, row.height * 3 if size == 22 else row.height), Image.NEAREST))
    w = max(r.width for r in rows)
    out_im = Image.new('RGB', (w, sum(r.height for r in rows)), (90, 0, 0))
    y = 0
    for r in rows:
        out_im.paste(r, (0, y))
        y += r.height
    out_im.save(out)
    print(' | '.join(name for name, _ in cases))


if __name__ == '__main__':
    main()
