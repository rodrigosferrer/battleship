#!/usr/bin/env python3
"""Dibuja las imágenes del tema Realista: 5 barcos, a flote y destruidos, en horizontal y vertical, y el mar.

Uso (con numpy, scipy, pillow y trimesh instalados, y cwebp en el PATH):
    python3 -I render_ships.py CARPETA_DE_ORIGINALES composeResources/drawable

La carpeta de originales tiene los archivos que nombra CREDITS.md: enterprise.glb, north_carolina.glb,
cleveland.glb, surcouf.glb, samidare.glb y sea.jpg. Cada modelo se proyecta desde arriba con la misma
luz, que viene de arriba a la izquierda también en los barcos verticales.
"""
import os
import subprocess
import sys
import tempfile

import numpy as np
import trimesh
from PIL import Image, ImageDraw
from scipy import ndimage as nd

CELL = 128  # px por casilla en la imagen final
SS = 4      # sobremuestreo
PX = CELL * SS

# archivo, casillas, lado del modelo en que está la proa (1: ya queda a la izquierda), manga (fracción de la casilla)
SHIPS = {
    "carrier": ("enterprise", 5, 1, .80),
    "battleship": ("north_carolina", 4, -1, .62),
    "cruiser": ("cleveland", 3, 1, .47),
    "submarine": ("surcouf", 3, 1, .50),
    "destroyer": ("samidare", 2, -1, .41),
}


def load(path, bow):
    """Triángulos con x = eslora (proa a la izquierda), y = manga, z = altura; en glTF, y apunta hacia arriba."""
    parts = []
    for g in trimesh.load(path, force="scene").dump():
        if not hasattr(g, "faces") or len(g.faces) == 0:
            continue
        uv = tex = None
        base = np.array([150., 155., 160.])
        m = getattr(g.visual, "material", None)
        if m is not None:
            f = getattr(m, "baseColorFactor", None)
            if f is not None:
                f = np.array(f, float)
                base = (f if f.max() > 1.001 else f * 255)[:3]
            t = getattr(m, "baseColorTexture", None)
            if t is not None and getattr(g.visual, "uv", None) is not None:
                tex, uv = np.asarray(t.convert("RGB")).astype(float), g.visual.uv[g.faces]
        parts.append([g.vertices[g.faces].astype(float), uv, tex, base])
    size = np.ptp(np.concatenate([p[0].reshape(-1, 3) for p in parts]), axis=0)
    long = int(np.argmax(size))
    rot = np.zeros((3, 3))
    rot[0, long] = bow
    rot[2, 1] = 1
    rot[1, 2 - long] = 1
    if np.linalg.det(rot) < 0:
        rot[1] *= -1
    for p in parts:
        p[0] = p[0] @ rot.T
    return parts


def raster(parts, width, height):
    """Proyección ortográfica desde arriba con z-buffer. Devuelve color, altura (px) y normal."""
    v = np.concatenate([p[0].reshape(-1, 3) for p in parts])
    lo, hi = v.min(0), v.max(0)
    scale = np.array([width / (hi[0] - lo[0]), height / (hi[1] - lo[1]), width / (hi[0] - lo[0])])
    z = np.full((height, width), -1e18)
    color, normal = np.zeros((height, width, 3)), np.zeros((height, width, 3))
    for tri, uv, tex, base in parts:
        p = (tri - lo) * scale
        p[:, :, 1] = height - p[:, :, 1]
        n = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0])
        n /= np.maximum(np.linalg.norm(n, axis=1), 1e-30)[:, None]
        n[n[:, 2] < 0] *= -1
        a, b, c = p[:, 0], p[:, 1], p[:, 2]
        x0 = np.clip(np.ceil(p[:, :, 0].min(1) - .5), 0, width).astype(int)
        x1 = np.clip(np.floor(p[:, :, 0].max(1) - .5) + 1, 0, width).astype(int)
        y0 = np.clip(np.ceil(p[:, :, 1].min(1) - .5), 0, height).astype(int)
        y1 = np.clip(np.floor(p[:, :, 1].max(1) - .5) + 1, 0, height).astype(int)
        den = (b[:, 1] - c[:, 1]) * (a[:, 0] - c[:, 0]) + (c[:, 0] - b[:, 0]) * (a[:, 1] - c[:, 1])
        for i in np.nonzero((x1 > x0) & (y1 > y0) & (np.abs(den) > 1e-9))[0]:
            x = np.arange(x0[i], x1[i]) + .5
            y = (np.arange(y0[i], y1[i]) + .5)[:, None]
            w0 = ((b[i, 1] - c[i, 1]) * (x - c[i, 0]) + (c[i, 0] - b[i, 0]) * (y - c[i, 1])) / den[i]
            w1 = ((c[i, 1] - a[i, 1]) * (x - c[i, 0]) + (a[i, 0] - c[i, 0]) * (y - c[i, 1])) / den[i]
            w2 = 1 - w0 - w1
            d = w0 * a[i, 2] + w1 * b[i, 2] + w2 * c[i, 2]
            box = (slice(y0[i], y1[i]), slice(x0[i], x1[i]))
            m = (w0 >= -1e-9) & (w1 >= -1e-9) & (w2 >= -1e-9) & (d > z[box])
            if not m.any():
                continue
            z[box][m] = d[m]
            normal[box][m] = n[i]
            if tex is None:
                color[box][m] = base
            else:
                q = (w0[..., None] * uv[i, 0] + w1[..., None] * uv[i, 1] + w2[..., None] * uv[i, 2])[m] % 1
                th, tw = tex.shape[:2]
                color[box][m] = tex[((1 - q[:, 1]) * th).astype(int) % th, (q[:, 0] * tw).astype(int) % tw]
    return color, z, normal


def noise(shape, scale, seed):
    """Ruido suave entre 0 y 1, en tres octavas."""
    rng = np.random.default_rng(seed)
    out = sum(nd.gaussian_filter(rng.standard_normal(shape), scale / 2 ** o) * (scale / 2 ** o) / 1.6 ** o
              for o in range(3))
    return np.clip((out - out.mean()) / (out.std() * 4) + .5, 0, 1)


def planks(shape, along):
    """Tablas de cubierta, cada una con un tono propio."""
    step = 10
    n = shape[0 if along else 1]
    i = np.arange(n)
    line = np.random.default_rng(3).uniform(.93, 1.05, n // step + 1)[i // step] * np.where(i % step < 1, .86, 1)
    return np.repeat(line[:, None], shape[1], 1) if along else np.repeat(line[None], shape[0], 0)


def paint(kind, color, z, normal, mask):
    """Los modelos sin textura se pintan acá; los que tienen se llevan a la misma gama."""
    flat = mask & (normal[..., 2] > .97)
    if kind == "carrier":
        deck = flat & (np.abs(z - np.median(z[flat])) < 4)
        color[mask] = (118, 126, 132)
        color[deck] = (92, 99, 108)
        color[deck] *= planks(mask.shape, False)[deck][:, None]
        flight_deck(color, z, normal, deck)
    elif kind == "cruiser":
        deck = flat & (z < np.median(z[flat]) + 6)
        color[mask] = (158, 166, 171)
        color[deck] = (104, 113, 121)
        color[deck] *= planks(mask.shape, True)[deck][:, None]
    elif kind == "submarine":
        color[mask] = (112, 120, 124)
        color[flat] = (92, 99, 103)
        color *= planks(mask.shape, True)[..., None]
    else:
        grey = color.mean(-1, keepdims=True)
        color[:] = (grey + (color - grey) * .62) * 1.06


def flight_deck(color, z, normal, deck):
    """Las líneas de la cubierta de vuelo y los aviones de hélice estacionados a popa."""
    h, w = deck.shape
    im = Image.new("L", (w, h))
    d = ImageDraw.Draw(im)
    mid = h // 2
    for x in range(int(w * .05), int(w * .96), 90):
        d.rectangle((x, mid - 4, x + 52, mid + 4), fill=200)
    for x in (.2, .47, .76):  # los tres ascensores
        d.rectangle((int(w * x), mid - int(h * .17), int(w * x) + int(h * .3), mid + int(h * .17)), outline=150, width=6)
    for y in range(int(h * .2), int(h * .8), int(h * .09)):  # las franjas de la popa
        d.rectangle((int(w * .955), y, int(w * .975), y + int(h * .045)), fill=200)
    lines = (np.asarray(im) / 255. * deck)[..., None]
    color[:] = color * (1 - lines) + np.array([225, 222, 205]) * lines

    k = h * .0125
    body, stars = Image.new("L", (w, h)), Image.new("L", (w, h))
    b, s = ImageDraw.Draw(body), ImageDraw.Draw(stars)
    for row, y in enumerate((h * .35, h * .68)):
        for i in range(5):
            x = w * (.60 + i * .068 + row * .03)
            b.rounded_rectangle((x - 3 * k, y - 9 * k, x + 2 * k, y + 9 * k), 2 * k, fill=255)
            b.ellipse((x - 8 * k, y - 1.7 * k, x + 13 * k, y + 1.7 * k), fill=255)
            b.rounded_rectangle((x + 9.5 * k, y - 3.6 * k, x + 12 * k, y + 3.6 * k), k, fill=255)
            for side in (-6, 6):
                s.ellipse((x - 2 * k, y + (side - 1.5) * k, x + k, y + (side + 1.5) * k), fill=255)
    plane = (np.asarray(body) > 127) & deck
    bulge = np.minimum(nd.distance_transform_edt(plane), 2 * k)
    gy, gx = np.gradient(nd.gaussian_filter(bulge, 2))
    color[plane] = (72, 88, 104)
    color[(np.asarray(stars) > 127) & plane] = (205, 208, 205)
    z[plane] += 10 + bulge[plane] * 1.5
    normal[plane] = np.stack([-gx, gy, np.ones_like(gx)], -1)[plane]


def shade(color, z, normal, mask, up):
    """Luz rasante desde la izquierda y desde arriba ([up] = 1) o desde abajo (-1), sombra proyectada y oclusión."""
    light = np.array([-.5, up * .5, .72])
    light /= np.linalg.norm(light)
    n = normal / np.maximum(np.linalg.norm(normal, axis=-1, keepdims=True), 1e-9)
    diffuse = np.clip(n @ light, 0, 1) / light[2]
    floor = z[mask].min()
    ground = np.where(mask, z, floor)
    lit = np.ones(mask.shape)
    for step in range(3, 90, 3):
        s = int(step * .7)
        caster = nd.shift(ground, (s * up, s), order=0, cval=floor)
        lit = np.where(caster > ground + step * 1.05 + 2, .52, lit)
    lit = nd.gaussian_filter(lit, 1.5)
    ao = np.clip(1 - np.maximum(nd.gaussian_filter(ground, 14) - ground, 0) / 55, .55, 1)
    return np.clip(color * ((.38 + .68 * diffuse * lit) * ao)[..., None], 0, 255)


def blend(top, alpha, under, under_alpha):
    a = alpha + under_alpha * (1 - alpha)
    mixed = top * alpha[..., None] + under * (under_alpha * (1 - alpha))[..., None]
    return mixed / np.maximum(a, 1e-6)[..., None], a


def plain(shape, *rgb):
    return np.full(shape + (3,), rgb, float)


def afloat(rgb, mask, submerged):
    """El casco con su sombra y su espuma, para que se despegue del mar, sobre la parte [submerged]."""
    alpha = mask.astype(float)
    shadow = nd.gaussian_filter(alpha, 16) * .75
    foam = np.clip(nd.gaussian_filter(nd.grey_dilation(alpha, size=(13, 13)), 5) * 1.1, 0, 1)
    foam *= (.35 + .65 * noise(mask.shape, 14, 1)) * .62
    under = blend(plain(mask.shape, 214, 230, 236), foam, plain(mask.shape, 5, 18, 30), shadow)
    under = blend(*under, plain(mask.shape, 52, 84, 98), nd.gaussian_filter(submerged.astype(float), 5) * .8)
    return blend(rgb, nd.gaussian_filter(alpha, .8), *under)


def turn(a, angle, pivot):
    """Gira [a] alrededor de [pivot] (fila, columna)."""
    t = np.deg2rad(angle)
    m = np.array([[np.cos(t), -np.sin(t)], [np.sin(t), np.cos(t)]])
    offset = np.array(pivot) - m @ np.array(pivot)
    if a.ndim == 3:
        return np.stack([nd.affine_transform(a[..., i], m, offset, order=1) for i in range(3)], -1)
    return nd.affine_transform(a, m, offset, order=1)


def destroyed(rgb, mask, cells):
    """El mismo casco quemado y partido en dos, con la rotura bajo el agua."""
    h, w = mask.shape
    alpha = mask.astype(float)
    burn, fine = noise(mask.shape, 60, 5), noise(mask.shape, 12, 6)
    grey = rgb.mean(-1, keepdims=True)
    char = grey * (.10 + .42 * burn[..., None] ** 1.5) * (.6 + .8 * fine[..., None])
    rust = (np.clip((burn - .5) * 3, 0, 1) * np.clip((fine - .35) * 2.4, 0, 1) * .5)[..., None]
    burnt = char * (1 - rust) + np.array([128., 62., 30.]) * rust * grey / 150

    x = np.arange(w)[None] / PX
    ragged = nd.gaussian_filter1d(np.random.default_rng(8).standard_normal(h), 7)[:, None] * .28
    cut = cells * .54 + ragged
    tilt = {5: 2.2, 4: 3.6, 3: 6.5, 2: 9.0}[cells]
    hull, hull_a, height = np.zeros_like(rgb), np.zeros_like(alpha), np.zeros_like(alpha)
    for side in (-1, 1):
        rise = np.abs(x - cut) / cells
        rise = rise * 3.4 - .05 if side < 0 else rise * 2.2 - .18
        pivot = (h / 2, w * (.25 if side < 0 else .78))
        half = turn(alpha * ((x - cut) * side > .035), tilt * side, pivot)
        on = half > .5
        hull[on] = turn(burnt, tilt * side, pivot)[on]
        height[on] = turn(np.clip(rise, 0, 1), tilt * side, pivot)[on]
        hull_a = np.maximum(hull_a, half)
    above = np.clip((height + (noise(mask.shape, 30, 9) - .5) * .4 - .17) * 7, 0, 1)  # 1 fuera del agua, 0 hundido

    body = hull * above[..., None] + (hull * .6 + np.array([22., 52., 70.]) * .4) * (1 - above)[..., None]
    line = np.clip(nd.gaussian_filter(np.clip(1 - np.abs(above - .5) * 2, 0, 1) * hull_a, 4) * 3.2, 0, 1)
    body = blend(plain(mask.shape, 206, 222, 228), line * fine * .8, body, hull_a * (.8 + .2 * above))
    oil = np.clip(nd.gaussian_filter(hull_a, 34) * 1.5, 0, 1) * np.clip(burn * 1.6, 0, 1) * .75
    foam = np.clip(nd.gaussian_filter(nd.grey_dilation(hull_a * above, size=(11, 11)), 5), 0, 1) * (.3 + .9 * fine) * .85
    under = blend(plain(mask.shape, 190, 208, 216), foam, plain(mask.shape, 6, 12, 16), oil)
    return blend(*body, *under)


def webp(image, path, quality):
    with tempfile.TemporaryDirectory() as d:
        image.save(d + "/i.png")
        subprocess.run(["cwebp", "-quiet", "-m", "6", "-q", str(quality), "-alpha_q", "90", "-metadata", "none",
                        d + "/i.png", "-o", path], check=True)


def save(rgb, alpha, path, vertical):
    # El color se reduce premultiplicado: si no, los bordes transparentes ensucian el casco.
    image = np.concatenate([rgb / 255 * alpha[..., None], alpha[..., None]], -1)
    if vertical:
        image = np.rot90(image, -1)
    h, w = image.shape[:2]
    image = image.reshape(h // SS, SS, w // SS, SS, 4).mean((1, 3))
    image[..., :3] /= np.maximum(image[..., 3:], 1e-4)
    webp(Image.fromarray((np.clip(image, 0, 1) * 255 + .5).astype(np.uint8), "RGBA"), path, 82)


def ships(src, dst):
    for kind, (name, cells, bow, beam) in SHIPS.items():
        w, h = int(cells * PX * .955), int(PX * beam)
        color, z, normal = raster(load(f"{src}/{name}.glb", bow), w, h)
        mask = z > -1e17
        under = np.zeros_like(mask)
        if kind == "submarine":  # la obra viva, roja en el modelo, se ve a través del agua
            under = mask & (color[..., 0] > 60) & (color[..., 1] < 40)
            mask &= ~under
        paint(kind, color, z, normal, mask)
        top, left = (PX - h) // 2, (cells * PX - w) // 2
        pad = ((top, PX - h - top), (left, cells * PX - w - left))
        color, normal = (np.pad(a, pad + ((0, 0),)) for a in (color, normal))
        z, mask, under = np.pad(z, pad), np.pad(mask, pad), np.pad(under, pad)
        for way in "hv":
            # Al girar la imagen vertical, la luz que venía de abajo queda arriba.
            lit = shade(color, z, normal, mask, 1 if way == "h" else -1)
            save(*afloat(lit, mask, under), f"{dst}/realistic_{kind}_{way}.webp", way == "v")
            save(*destroyed(lit, mask, cells), f"{dst}/realistic_{kind}_sunk_{way}.webp", way == "v")


def sea(src, dst, side=1024, seam=220):
    """Un cuadrado de la foto que se repite sin costura: cada borde se funde con el lado opuesto."""
    im = Image.open(f"{src}/sea.jpg").convert("RGB")
    left = (im.width - im.height) // 2
    im = im.crop((left, 0, left + im.height, im.height)).resize((side + seam,) * 2, Image.LANCZOS)
    a = np.asarray(im).astype(float).mean(-1)
    a -= nd.gaussian_filter(a, 160)  # luz pareja
    t = np.linspace(0, 1, seam)[:, None]
    for _ in range(2):
        a[:seam] = a[:seam] * np.sqrt(t) + a[side:] * np.sqrt(1 - t)
        a = a[:side].T
    a = (a - a.mean()) / a.std()
    a = np.where(a > 1, 1 + np.log(np.maximum(a, 1)) * .8, a)  # menos destellos
    rgb = np.array([17., 52., 74.]) + a[..., None] * np.array([11., 18., 21.])
    webp(Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)), f"{dst}/realistic_sea.webp", 62)


if __name__ == "__main__":
    ships(sys.argv[1], sys.argv[2])
    sea(sys.argv[1], sys.argv[2])
