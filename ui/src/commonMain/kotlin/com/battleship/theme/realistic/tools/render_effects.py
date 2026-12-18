"""Genera las imágenes de los efectos del tema Realista (`realistic_fx_*.webp`).

Uso, desde la raíz del repo:
    python3 -I ui/src/commonMain/kotlin/com/battleship/theme/realistic/tools/render_effects.py ORIGINALES DESTINO [HOJA.png]

ORIGINALES tiene las fotos de CREDITS.md con estos nombres: `enterprise.jpg` y `kure.jpg`. Los
recortes van en fracciones de la imagen, así que sirve cualquier resolución de la misma foto.
HOJA.png, si se pasa, es una hoja de prueba con cada imagen sobre el mar oscuro.

El fuego y el humo de los efectos son las marcas de casilla de `render_marks.py`.

Necesita numpy, scipy, pillow y cwebp.
"""
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage

# Con -I, Python no busca módulos en la carpeta del script.
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from render_marks import gray, noise, photo, radius, rgba, save, smooth

SIDE = 256  # el efecto crece hasta unas dos casillas: el doble de una marca


def place(layer):
    im = Image.fromarray((np.clip(layer, 0, 1) * 255).astype(np.uint8), 'RGBA')
    return im.resize((SIDE, SIDE), Image.LANCZOS)


def blast(src):
    """La bomba que estalla en la cubierta del Enterprise, vuelta un estallido redondo y teñida de fuego.

    En la foto el estallido está abajo y sólo se ve su mitad de arriba. Esa mitad se estira en
    coordenadas polares hasta dar la vuelta completa.
    """
    l = gray(photo(os.path.join(src, 'enterprise.jpg'), (0, 0, 1, 1)))
    h, w = l.shape
    cx, cy, reach = .317 * w, .81 * h, .3 * w
    n = SIDE * 2
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    dx, dy = (x - n / 2) / (n / 2), (y - n / 2) / (n / 2)
    r = np.hypot(dx, dy)
    theta = np.arctan2(dy, dx) % (2 * np.pi)
    phi = np.radians(195) + theta / (2 * np.pi) * np.radians(150)  # de 195° a 345°: arriba en la foto
    sx, sy = cx + np.cos(phi) * r * reach, cy + np.sin(phi) * r * reach
    l = ndimage.map_coordinates(l, [sy, sx], order=1, mode='nearest')
    # La costura en 0° y 360° se esconde con un fundido entre las dos puntas.
    seam = smooth(0, .12, np.minimum(theta, 2 * np.pi - theta))
    l = l * seam + ndimage.gaussian_filter(l, 6) * (1 - seam)
    edge = r + .12 * noise(n, n / 16, 13)
    alpha = smooth(.36, .66, l) * (1 - smooth(.7, 1, edge)) + (1 - smooth(.1, .28, r))
    heat = 1 - smooth(.05, .62, r)
    hot = np.array([1, .93, .7], np.float32)
    flame = np.array([1, .52, .16], np.float32)
    ash = np.array([.78, .74, .7], np.float32)
    color = (hot * heat[..., None] ** 2 + flame * (heat * (1 - heat))[..., None] * 2.2
             + ash * ((1 - heat) ** 2)[..., None])
    color = color * (.55 + .6 * l[..., None])
    return place(rgba(color, np.clip(alpha, 0, 1)))


def column(src):
    """La columna de agua de una bomba que cae cerca del Yamato, vista desde el avión."""
    rgb = photo(os.path.join(src, 'kure.jpg'), (.255, .697, .385, .863))
    side = min(rgb.shape[:2])
    # El grano de la foto, agrandado, parece ruido: se suaviza antes de recortar.
    l = ndimage.gaussian_filter(gray(rgb[:side, :side]), side / 160)
    lo, hi = np.percentile(l, [50, 99.8])
    t = np.clip((l - lo) / (hi - lo + 1e-6), 0, 1)
    edge = radius(side) + .16 * noise(side, side / 12, 21)
    alpha = smooth(.05, .45, t) * (1 - smooth(.6, .95, edge))
    # La foto quema los blancos: la sombra de cada borbotón se recupera con una curva.
    shade = t ** 2.2
    color = np.stack([.38 + .6 * shade, .48 + .5 * shade, .56 + .43 * shade], -1)
    return place(rgba(color, alpha))


def sheet(images, path):
    out = Image.new('RGBA', (SIDE * len(images), SIDE), (9, 26, 38, 255))
    for i, im in enumerate(images):
        out.alpha_composite(im, (i * SIDE, 0))
    out.save(path)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    effects = {'blast': blast(src), 'column': column(src)}
    for name, im in effects.items():
        save(im, os.path.join(dst, f'realistic_fx_{name}.webp'))
    if len(sys.argv) > 3:
        sheet(list(effects.values()), sys.argv[3])


if __name__ == '__main__':
    main()
