"""Genera las 32 texturas (32x32), modelos e item de la brujula del explorador. Uso: python3 textura_explorador.py"""
from PIL import Image
import json
import math
import pathlib

N, F = 32, 32
RAIZ = pathlib.Path(__file__).parent / 'src/main/resources/assets/diesirae'
COBRE = ['2f1710', '5a2c1b', '8c4a2b', 'bd6d3f', 'e39a5f', 'ffd19a']
ESFERA = ['071d24', '0c2f38', '124650', '1b626b']
AGUJA = ['8a1220', 'e0313f', 'ff8d84']
COLA = ['7f8f94', 'cfdde0']
AMATISTA = ['5b2f8f', 'a56be0', 'e6c8ff']
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
C = 15.5


def base():
    im = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    px = im.load()
    for y in range(N):
        for x in range(N):
            dx, dy = x - C, y - C
            r = math.hypot(dx, dy)
            luz = -(dx + dy) / (r + 0.01) / 1.42          # luz desde arriba a la izquierda
            if r > 14.6: continue
            if r > 13.7: px[x, y] = rgb(COBRE[0])
            elif r > 10.6:
                lomo = 1 - abs(r - 12.1) / 1.6
                px[x, y] = rgb(COBRE[max(1, min(5, round(2.4 + 1.6 * luz + 0.9 * lomo)))])
            elif r > 9.8: px[x, y] = rgb(COBRE[0])
            else: px[x, y] = rgb(ESFERA[max(0, min(3, round(1.4 - 1.1 * luz * r / 9.8 + (0.5 if r < 5 else 0))))])
    # Marcas de la esfera y cuatro amatistas en el aro.
    for k in range(8):
        a = k * math.pi / 4
        largo = 8.6
        px[round(C + math.sin(a) * largo), round(C - math.cos(a) * largo)] = rgb('6fb7b5' if k % 2 else 'd9f2e6')
    for sx, sy in ((0, -1), (1, 0), (0, 1), (-1, 0)):
        cx, cy = C + sx * 12.2, C + sy * 12.2
        for y in range(N):
            for x in range(N):
                d = abs(x - cx) + abs(y - cy)
                if d <= 2.1: px[x, y] = rgb(AMATISTA[0 if d > 1.2 else (2 if x + y < cx + cy else 1)])
    return im


def aguja(im, i):
    """El fotograma 16 apunta hacia arriba, como las texturas de la brujula vanilla."""
    a = (i - 16) / F * 2 * math.pi
    ux, uy = math.sin(a), -math.cos(a)
    px = im.load()
    for y in range(N):
        for x in range(N):
            dx, dy = x - C, y - C
            t, s = dx * ux + dy * uy, dx * -uy + dy * ux   # a lo largo y a lo ancho
            if 0 <= t <= 9.2 and abs(s) <= 2.5 * (1 - t / 9.6) + 0.25:
                px[x, y] = rgb(AGUJA[2 if s < -0.7 else (0 if s > 0.7 else 1)])
            elif -6.4 <= t < 0 and abs(s) <= 1.9 * (1 + t / 7.2) + 0.2:
                px[x, y] = rgb(COLA[1 if s < 0 else 0])
    for x, y in ((15, 15), (16, 15), (15, 16), (16, 16)):
        px[x, y] = rgb(COBRE[5 if (x, y) == (15, 15) else 4 if x + y == 31 else 2])
    return im


def escribir(ruta, datos):
    ruta.write_text(json.dumps(datos, indent=2) + '\n')


modelo = lambda i: {'type': 'minecraft:model', 'model': f'diesirae:item/brujula_explorador_{i:02d}'}
fondo = base()
for i in range(F):
    aguja(fondo.copy(), i).save(RAIZ / f'textures/item/brujula_explorador_{i:02d}.png')
    escribir(RAIZ / f'models/item/brujula_explorador_{i:02d}.json',
             {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'diesirae:item/brujula_explorador_{i:02d}'}})
entradas = [{'model': modelo(16), 'threshold': 0.0}]
entradas += [{'model': modelo((16 + k) % F), 'threshold': k - 0.5} for k in range(1, F)]
entradas.append({'model': modelo(16), 'threshold': F - 0.5})
escribir(RAIZ / 'items/brujula_explorador.json', {'model': {
    'type': 'minecraft:range_dispatch', 'property': 'minecraft:compass', 'target': 'lodestone', 'scale': float(F),
    'entries': entradas}})
