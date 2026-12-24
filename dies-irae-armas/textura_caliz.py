"""Genera la textura 32x32 del caliz de resurreccion. Uso: python3 textura_caliz.py"""
from PIL import Image
import math

N = 32
ORO = ['4a2a08', '7a4a0e', 'a86d14', 'd49a22', 'f0c23c', 'fbe27a', 'fff6c8']
ALMA = ['0b3b46', '12636e', '1c97a0', '35c9cb', '86f1ea', 'e4fffb']
RUBI = ['4d0612', '8f0f22', 'd12a3c', 'ff8a8f']
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
im = Image.new('RGBA', (N, N), (0, 0, 0, 0))
px = im.load()

def put(x, y, c):
    if 0 <= x < N and 0 <= y < N:
        px[x, y] = rgb(c)

# Semiancho de cada fila: copa, nudo, tallo y pie (eje entre x=15 y x=16).
PERFIL = {11: 10, 12: 10, 13: 10, 14: 10, 15: 9, 16: 9, 17: 8, 18: 7, 19: 5, 20: 3, 21: 2, 22: 3, 23: 4, 24: 3,
          25: 2, 26: 2, 27: 4, 28: 7, 29: 9, 30: 9}
for y, w in PERFIL.items():
    for x in range(16 - w, 16 + w):
        u = (x + 0.5 - 16) / w                       # -1 izquierda, 1 derecha
        luz = 0.62 - 0.55 * u * abs(u) - 0.25 * max(0, u) # luz desde la izquierda
        if abs(u + 0.55) < 0.14: luz += 0.35          # brillo vertical
        if y in (17, 18, 19): luz -= 0.12             # panza en sombra
        if y in (22, 27, 28): luz += 0.12
        if y == 30: luz -= 0.3
        put(x, y, ORO[max(0, min(6, round(luz * 6)))])

# Boca de la copa: elipse con el alma liquida dentro.
for y in range(8, 13):
    for x in range(5, 27):
        d = ((x + 0.5 - 16) / 10.4) ** 2 + ((y + 0.5 - 10.5) / 2.5) ** 2
        if d > 1: continue
        if d > 0.66: put(x, y, ORO[5 if y <= 9 or x < 12 else 4])
        else: put(x, y, ALMA[max(1, min(5, round(4.4 - 3 * d - (0.8 if x > 19 else 0))))])

# Banda grabada y rubies.
for x in range(7, 25):
    if px[x, 14][3]: put(x, 14, ORO[1 if x % 2 else 2])
for cx in (10, 15, 20):
    for dx, dy, c in ((0, 0, 3), (1, 0, 2), (0, 1, 2), (1, 1, 1)): put(cx + dx, 15 + dy, RUBI[c])
for dx, dy, c in ((0, 0, 3), (1, 0, 2), (0, 1, 1), (1, 1, 0)): put(15 + dx, 22 + dy, RUBI[c])

# Asas.
for s in (-1, 1):
    for x, y in ((11, 13), (12, 13), (13, 14), (13, 15), (13, 16), (12, 17), (11, 18), (10, 19), (9, 19)):
        put(16 + s * x - (1 if s > 0 else 0), y, ORO[4 if s < 0 else 2])

# Alma que sube de la copa.
for y in range(0, 10):
    t = (9 - y) / 9
    c = 16 + 2.6 * math.sin(t * 5.2) * (0.35 + t * 0.65)
    w = 3.4 * (1 - t) ** 0.8 + 0.5
    for x in range(N):
        d = abs(x + 0.5 - c) / w
        if d <= 1: put(x, y, ALMA[max(1, min(5, round(5 - 2.6 * d - 1.2 * t)))])
for x, y, c in ((9, 5, 3), (10, 3, 2), (22, 6, 3), (23, 3, 4), (21, 1, 2), (8, 1, 2)): put(x, y, ALMA[c])

# Contorno oscuro del color vecino.
base = im.copy().load()
for y in range(N):
    for x in range(N):
        if base[x, y][3]: continue
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            X, Y = x + dx, y + dy
            if 0 <= X < N and 0 <= Y < N and base[X, Y][3] and Y >= 10:
                r, g, b, _ = base[X, Y]
                px[x, y] = (int(r * .3), int(g * .27), int(b * .3), 255)
                break
im.save('src/main/resources/assets/diesirae/textures/item/caliz_resurreccion.png')
