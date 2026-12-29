"""Bloques del mapa. G = altura del suelo (los jugadores pisan G+1)."""
import math, os
from collections import deque
from voxel import Mundo, Ruido

G = 64
AQUI = os.path.dirname(os.path.abspath(__file__))
M = Mundo()
R = Ruido(11)

ROCA = ['blackstone'] * 4 + ['deepslate'] * 3 + ['basalt[axis=y]'] * 2 + ['tuff']
OSCURO = ['polished_blackstone_bricks'] * 6 + ['cracked_polished_blackstone_bricks']
LOSA = ['deepslate_tiles'] * 6 + ['cracked_deepslate_tiles']

# Zonas: centro y donde aparece quien viaja a ella (x, y, z, yaw)
LOBBY = (0, 0)
A1, A2, A3 = (0, -95), (95, -95), (-95, -95)
ARMERIA_X = (-94, -36)
TALLER = (-112, 0)
RAID = (82, 0)
ENTRENO = (0, 73)
LAGUNA = (85, 85)
MAZO = (-85, 85)
RADIO_TORMENTA = 180


def isla(celdas, y, prof, roca=ROCA, magma=False):
    """Parte de abajo de una isla flotante: mas honda cuanto mas lejos del borde."""
    celdas = set(celdas)
    dist, cola = {}, deque()
    for c in celdas:
        if any((c[0] + a, c[1] + b) not in celdas for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            dist[c] = 0; cola.append(c)
    while cola:
        c = cola.popleft()
        for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (c[0] + a, c[1] + b)
            if n in celdas and n not in dist: dist[n] = dist[c] + 1; cola.append(n)
    for (x, z), d in dist.items():
        h = min(prof, 1.0 + d * 0.75) * (0.55 + 0.9 * R.v(x, z, 7)) + 2 * R.h(x, z) * (d > 2)
        for i in range(int(h) + 1):
            if (x, y - i, z) not in M: M.p(x, y - i, z, 'magma_block' if magma and R.h(x + i, z - i) > .93 else roca)


def circ(cx, cz, r): return [(x, z) for x in range(cx - int(r) - 1, cx + int(r) + 2) for z in range(cz - int(r) - 1, cz + int(r) + 2) if math.hypot(x - cx, z - cz) <= r]
def rect(x0, z0, x1, z1): return [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]


def farol(x, y, z, alma=False):
    M.p(x, y, z, 'polished_blackstone_wall'); M.p(x, y + 1, z, 'polished_blackstone_wall')
    M.p(x, y + 2, z, 'soul_lantern' if alma else 'lantern')


def camino(puntos, ancho=3, alma=False):
    """Puente entre zonas siguiendo una linea de puntos."""
    celdas, largo = {}, 0
    for (ax, az), (bx, bz) in zip(puntos, puntos[1:]):
        n = int(math.hypot(bx - ax, bz - az) * 2)
        for i in range(n + 1):
            t = i / n; px, pz = ax + (bx - ax) * t, az + (bz - az) * t
            for x in range(int(px) - 5, int(px) + 6):
                for z in range(int(pz) - 5, int(pz) + 6):
                    d = math.hypot(x - px, z - pz)
                    if d <= ancho + .4: celdas[(x, z)] = min(d, celdas.get((x, z), 9))
    for (x, z), d in celdas.items():
        if (x, G, z) in M: continue
        borde = d > ancho - .6
        M.p(x, G, z, OSCURO if borde else LOSA)
        M.p(x, G - 1, z, ROCA)
        if d < 1.6: M.p(x, G - 2, z, ROCA)
        if borde: M.p(x, G + 1, z, 'polished_blackstone_brick_wall')
    # antepecho solo en el borde de verdad; faroles cada tanto
    for (x, z), d in celdas.items():
        if M.get((x, G + 1, z)) != 'polished_blackstone_brick_wall': continue
        vecinos = sum((x + a, G, z + b) in M for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if vecinos == 4: M.p(x, G + 1, z, None)
        elif (x * 7 + z * 3) % 11 == 0: M.p(x, G + 2, z, 'soul_lantern' if alma else 'lantern')


# ---------------------------------------------------------------- lobby
def lobby():
    cel = circ(0, 0, 30)
    for x, z in cel:
        d = math.hypot(x, z); a = math.degrees(math.atan2(z, x)) % 45
        a = min(a, 45 - a)
        b = LOSA
        if d > 28.5: b = 'polished_blackstone'
        elif 26.5 < d <= 27.5: b = 'gilded_blackstone'
        elif d > 9.5 and a * d < 75 + 20 * (d < 14): b = OSCURO
        elif 8.5 < d <= 9.5: b = 'gilded_blackstone'
        elif d <= 8.5: b = ['red_nether_bricks'] * 5 + ['nether_bricks']
        if 18.5 < d <= 19.5 and a * d >= 95: b = 'red_nether_bricks'
        M.p(x, G, z, b)
    isla(cel, G - 1, 26, magma=True)
    # muro bajo y 8 puertas
    for x, z in cel:
        d = math.hypot(x, z); a = math.degrees(math.atan2(z, x)) % 45; a = min(a, 45 - a)
        if d > 29 and a * d * math.pi / 180 > 4.6:
            M.p(x, G + 1, z, 'polished_blackstone_bricks')
            M.p(x, G + 2, z, 'polished_blackstone_brick_wall')
    for i in range(8):
        a = math.radians(i * 45)
        ux, uz = math.cos(a), math.sin(a); px, pz = -uz, ux
        for s in (-1, 1):
            cx, cz = round(ux * 28.5 + px * 5.2 * s), round(uz * 28.5 + pz * 5.2 * s)
            for dx in (0, 1):
                for dz in (0, 1):
                    for y in range(1, 9):
                        M.p(cx + dx, G + y, cz + dz, 'chiseled_polished_blackstone' if y in (1, 8) else 'gilded_blackstone' if y == 5 else 'polished_blackstone_bricks')
            M.p(cx, G + 9, cz, 'gold_block'); M.p(cx + 1, G + 9, cz + 1, 'gold_block')
            M.p(cx, G + 10, cz, 'soul_lantern'); M.p(cx + 1, G + 10, cz + 1, 'soul_lantern')
        for k in range(-10, 11):
            q = k / 2
            x, z = round(ux * 28.5 + px * q + .5), round(uz * 28.5 + pz * q + .5)
            alto = G + 8 + round(1.6 * math.cos(q / 5.2 * math.pi / 2))
            M.p(x, alto, z, OSCURO); M.p(x, alto + 1, z, 'red_nether_bricks')
    # altar central con el Gancho gigante (pixel art de la propia textura del mod)
    for r, y in ((7.5, 1), (5.5, 2), (3.6, 3)):
        M.disco(0, G + y, 0, r, OSCURO)
        M.disco(0, G + y, 0, r, 'polished_blackstone_brick_slab[type=bottom]', r - 1)
    M.cilindro(0, G + 4, G + 4, 0, 2.6, 'gilded_blackstone')
    for i in range(8):
        a = math.radians(22.5 + i * 45); x, z = round(6 * math.cos(a)), round(6 * math.sin(a))
        M.p(x, G + 1, z, 'soul_soil'); M.p(x, G + 2, z, 'soul_campfire[lit=true]')
    gancho_gigante(0, G + 5, 0)


PALETA = {}
def gancho_gigante(cx, y, cz):
    from PIL import Image
    im = Image.open(os.path.join(AQUI, '../dies-irae-armas/src/main/resources/assets/diesirae/textures/item/gancho.png')).convert('RGBA')
    col = {'light_blue_concrete': (36, 137, 199), 'cyan_concrete': (21, 119, 136), 'blue_concrete': (45, 47, 143), 'light_gray_concrete': (125, 125, 115),
           'white_concrete': (207, 213, 214), 'gray_concrete': (55, 58, 62), 'black_concrete': (8, 10, 15), 'spruce_planks': (115, 85, 49), 'dark_oak_planks': (67, 43, 20),
           'oak_planks': (162, 131, 79), 'packed_ice': (142, 180, 250), 'lapis_block': (31, 67, 140), 'diamond_block': (98, 237, 228), 'iron_block': (220, 220, 220),
           'gold_block': (246, 208, 62), 'prismarine_bricks': (99, 172, 158), 'dark_prismarine': (52, 92, 76), 'blue_terracotta': (74, 60, 91), 'light_blue_terracotta': (113, 109, 138),
           'blue_ice': (116, 168, 253), 'deepslate_tiles': (54, 54, 55), 'brown_concrete': (96, 60, 32)}
    w, h = im.size
    px = [(i, j) for i in range(w) for j in range(h) if im.getpixel((i, j))[3] > 100]
    abajo = max(j for _, j in px); medio = sum(i for i, _ in px) / len(px)
    for i, j in px:
        r, g, b, _ = im.getpixel((i, j))
        blo = min(col, key=lambda k: sum((a - c) ** 2 for a, c in zip(col[k], (r, g, b))))
        for dz in (0, 1): M.p(cx + round(i - medio), y + abajo - j, cz + dz, blo)


# ---------------------------------------------------------------- explanada comun de las arenas
def explanada(cx, z0):
    """Delante de una arena (lado sur). z0 = borde de la arena. Devuelve (rojo, azul, fila de botones z)."""
    cel = rect(cx - 16, z0, cx + 16, z0 + 13)
    for x, z in cel:
        b = LOSA
        for s, c in ((-1, 'red'), (1, 'blue')):
            u, v = x - (cx + 8 * s), z - (z0 + 9)
            if abs(u) <= 2 and abs(v) <= 2: b = f'{c}_concrete' if max(abs(u), abs(v)) < 2 else 'gold_block'
        if x in (cx - 16, cx + 16) or z in (z0, z0 + 13): b = 'polished_blackstone'
        M.p(x, G, z, b)
    isla(cel, G - 1, 9)
    for x, z in cel:
        if (x in (cx - 16, cx + 16)) or (z == z0 + 13 and abs(x - cx) > 4): M.p(x, G + 1, z, 'polished_blackstone_brick_wall')
    for x in (cx - 16, cx + 16):
        for z in (z0 + 2, z0 + 13): farol(x, G + 1, z)
    return (cx - 8, z0 + 9), (cx + 8, z0 + 9), z0 + 4


ARENAS = {}
def cierre(cx, cz, forma, alto=48):
    """Muros y techo de barrera."""
    for (x, z) in forma[0]: 
        for y in range(G + 1, G + alto): 
            if (x, y, z) not in M: M.p(x, y, z, 'barrier')
    for (x, z) in forma[1]: M.p(x, G + alto, z, 'barrier')


def coliseo():
    cx, cz = A1
    cel = circ(cx, cz, 40)
    for x, z in cel:
        d = math.hypot(x - cx, z - cz)
        M.p(x, G - 4, z, 'bedrock')
        for y in range(G - 3, G + 1): M.p(x, y, z, 'blackstone')
        if d <= 26:
            n = R.v(x, z, 6) + .25 * R.h(x, z)
            for y in range(G - 2, G + 1): M.p(x, y, z, 'red_sand' if n > .82 else 'smooth_sandstone' if n < .33 else 'sand')
            M.p(x, G - 3, z, 'sandstone')
            if 9 < d <= 10 or d <= 1.5: M.p(x, G, z, 'cut_red_sandstone')
    isla(cel, G - 5, 24)
    for x, z in cel:
        d = math.hypot(x - cx, z - cz); a = math.degrees(math.atan2(z - cz, x - cx)) % 30
        if 26 < d <= 27.5:
            for y in range(1, 6): M.p(x, G + y, z, 'chiseled_polished_blackstone' if y == 5 else OSCURO)
            if a < 2.2: M.p(x, G + 3, z, 'shroomlight')
        elif 27.5 < d <= 37.5:
            h = 5 + int((d - 27.5) // 2)
            for y in range(1, h + 1): M.p(x, G + y, z, 'red_nether_bricks' if y == h and int(d) % 2 else OSCURO)
            if (d - 27.5) % 2 >= 1: M.p(x, G + h + 1, z, 'polished_blackstone_brick_slab[type=bottom]')
        elif d > 37.5:
            for y in range(1, 17):
                arco = 4 < a < 26 and (1 < y < 6 or 9 < y < 14) and not (y in (5, 13) and (a < 7 or a > 23))
                if arco:
                    if d > 39.2: continue
                    if y > 9: continue
                M.p(x, G + y, z, 'gilded_blackstone' if y == 8 else 'polished_blackstone' if y == 16 else OSCURO)
            if int(a * d) % 60 < 25: M.p(x, G + 17, z, 'polished_blackstone_brick_wall')
    # columnas rotas de cobertura
    for i in range(6):
        a = math.radians(30 + 60 * i); x0, z0 = cx + round(14 * math.cos(a)), cz + round(14 * math.sin(a))
        h = [6, 3, 5, 7, 2, 4][i]
        M.caja(x0 - 1, G + 1, z0 - 1, x0 + 1, G + h, z0 + 1, ['smooth_quartz'] * 1 + ['cut_sandstone'] * 4 + ['chiseled_sandstone'])
        M.caja(x0 - 2, G + 1, z0 - 2, x0 + 2, G + 1, z0 + 2, 'smooth_sandstone_slab[type=bottom]', True)
        for _ in range(4): M.p(x0 + M.r.randint(-1, 1), G + h + 1, z0 + M.r.randint(-1, 1), 'smooth_sandstone_slab[type=bottom]')
    for i in range(12):
        a = math.radians(15 + 30 * i); x, z = cx + round(25.4 * math.cos(a)), cz + round(25.4 * math.sin(a))
        M.p(x, G + 1, z, 'cut_sandstone'); M.p(x, G + 2, z, 'lantern')
    borde = [(x, z) for x, z in cel if 26.4 < math.hypot(x - cx, z - cz) <= 27.5]
    cierre(cx, cz, (borde, circ(cx, cz, 27.5)))
    ARENAS[1] = dict(nombre='Coliseo', c=A1, caja=(cx - 26, G - 3, cz - 26, cx + 26, G + 12, cz + 26), rojo=(cx - 19, G + 1, cz), azul=(cx + 19, G + 1, cz),
                     gradas=(cx, G + 7, cz + 32), z0=cz + 40)


def muro_ruinas(cx, cz, piedra):
    """Anillo exterior de las arenas cuadradas: muro y grada para mirar."""
    for x, z in rect(cx - 33, cz - 33, cx + 33, cz + 33):
        d = max(abs(x - cx), abs(z - cz))
        if d == 26:
            for y in range(1, 5): M.p(x, G + y, z, piedra)
        elif 27 <= d <= 32:
            for y in range(1, 9): 
                if y == 8 or d in (27, 32) and (x + z) % 9 < 3 or d in (27, 32) and y == 7: M.p(x, G + y, z, piedra)
            if d == 32: M.p(x, G + 9, z, 'polished_blackstone_brick_wall')
            if d == 32 and (x + z) % 16 == 0: M.p(x, G + 10, z, 'lantern')
    borde = [(x, z) for x, z in rect(cx - 26, cz - 26, cx + 26, cz + 26) if max(abs(x - cx), abs(z - cz)) == 26]
    cierre(cx, cz, (borde, rect(cx - 26, cz - 26, cx + 26, cz + 26)))


def ruinas():
    cx, cz = A2
    cel = rect(cx - 33, cz - 33, cx + 33, cz + 33)
    P = ['mossy_stone_bricks'] * 3 + ['stone_bricks'] * 3 + ['cracked_stone_bricks'] * 2 + ['mossy_cobblestone']
    spawn = ((cx - 19, cz), (cx + 19, cz))
    alt = {}
    for x, z in cel:
        d = max(abs(x - cx), abs(z - cz))
        M.p(x, G - 4, z, 'bedrock')
        for y in range(G - 3, G + 1): M.p(x, y, z, 'dirt' if d <= 25 else 'stone')
        if d > 25: continue
        h = max(0, int(R.v(x + 50, z, 9) * 6.4 - 2))
        ds = min(math.hypot(x - a, z - b) for a, b in spawn)
        if ds < 4: h = 0
        elif ds < 7: h = min(h, 1)
        alt[(x, z)] = h
        for y in range(1, h + 1): M.p(x, G + y, z, 'dirt')
        n = R.v(x, z, 5)
        M.p(x, G + h, z, 'moss_block' if n > .6 else ['stone_bricks', 'mossy_stone_bricks', 'andesite'] if n < .3 else 'grass_block')
        if n > .45 and R.h(x, z) > .86 and ds > 3: M.p(x, G + h + 1, z, ['short_grass', 'fern', 'moss_carpet'])
    isla(cel, G - 5, 24, ['stone'] * 4 + ['andesite', 'tuff', 'mossy_cobblestone'])
    # torre rota en el centro, con escalera
    base = min(alt[(cx + a, cz + b)] for a in range(-4, 5) for b in range(-4, 5))
    for x, z in rect(cx - 4, cz - 4, cx + 4, cz + 4):
        for y in range(base + 1, 9): M.p(x, G + y, z, None)
        M.p(x, G + base, z, P)
        if max(abs(x - cx), abs(z - cz)) == 4:
            top = 5 + int(R.v(x * 3, z * 3, 5) * 9)
            for y in range(base + 1, top): 
                if (x == cx or z == cz) and y <= base + 3: continue
                M.p(x, G + y, z, P)
        elif max(abs(x - cx), abs(z - cz)) <= 3 and not (x > cx and z > cz): M.p(x, G + base + 6, z, ['spruce_planks'] * 5 + ['dark_oak_planks'])
    for i in range(6): 
        M.p(cx + 3, G + base + 1 + i, cz + 3 - i, None)
    for i in range(1, 7): M.caja(cx + 1, G + base + 1, cz + 3 - (i - 1) + 0, cx + 1, G + base + i, cz + 3 - (i - 1), P) if i <= 4 else None
    M.p(cx + 2, G + base + 5, cz, 'spruce_slab[type=bottom]'); M.p(cx + 1, G + base + 5, cz - 1, P)
    # muros y arcos
    for (ax, az, dx, dz, n) in ((-14, -14, 1, 0, 9), (-14, -14, 0, 1, 7), (12, -16, 0, 1, 10), (-16, 12, 1, 0, 8), (10, 14, 1, 0, 8), (14, 8, 0, 1, 7), (-6, 19, 1, 0, 11), (-5, -21, 1, 0, 12)):
        for i in range(n):
            x, z = cx + ax + dx * i, cz + az + dz * i
            h0 = alt.get((x, z), 0); al = 2 + int(R.h(x, z) * 3.4) + (i in (0, n - 1))
            if n > 9 and i in (4, 5): 
                M.p(x, G + h0 + 4, z, P); continue
            for y in range(1, al + 1): M.p(x, G + h0 + y, z, P)
    for a, b in ((-9, -4), (8, -7), (-8, 8), (7, 6), (0, -13), (0, 13)):
        h0 = alt[(cx + a, cz + b)]
        al = 3 + int(R.h(a, b) * 5)
        for y in range(1, al + 1): M.p(cx + a, G + h0 + y, cz + b, 'chiseled_stone_bricks' if y == al else 'stone_brick_wall' if y > 1 else 'stone_bricks')
    muro_ruinas(cx, cz, P)
    ARENAS[2] = dict(nombre='Ruinas', c=A2, caja=(cx - 26, G - 3, cz - 26, cx + 26, G + 14, cz + 26), rojo=(spawn[0][0], G + 1, spawn[0][1]), azul=(spawn[1][0], G + 1, spawn[1][1]),
                     gradas=(cx, G + 9, cz + 29), z0=cz + 34)


def infierno():
    cx, cz = A3
    cel = rect(cx - 33, cz - 33, cx + 33, cz + 33)
    NE = ['netherrack'] * 3 + ['blackstone'] * 3 + ['basalt[axis=y]'] * 2 + ['magma_block']
    for x, z in cel:
        d = max(abs(x - cx), abs(z - cz))
        M.p(x, G - 10, z, 'bedrock')
        for y in range(G - 9, G + 1):
            if d > 25: M.p(x, y, z, NE)
        if d <= 25:
            for y in range(G - 9, G - 5): M.p(x, y, z, 'lava' if y > G - 9 else 'blackstone')
    isla(cel, G - 11, 18, NE)
    islas = [(0, 0, 8, 1), (-18, 0, 5.5, 0), (18, 0, 5.5, 0), (-10, -15, 4.5, 4), (10, 15, 4.5, 4), (12, -15, 4.5, 2), (-12, 15, 4.5, 2), (0, -20, 3.2, 7), (0, 20, 3.2, 7), (-21, -20, 3, 6), (21, 20, 3, 6)]
    for a, b, r, h in islas:
        for x, z in circ(cx + a, cz + b, r):
            if max(abs(x - cx), abs(z - cz)) > 25: continue
            d = math.hypot(x - cx - a, z - cz - b); y0 = G + h
            M.p(x, y0, z, 'polished_blackstone_bricks' if d < r - 1.5 and R.h(x, z) > .3 else 'crimson_nylium' if R.h(z, x) > .4 else 'blackstone')
            for i in range(1, int((r - d) * 1.3) + 2): M.p(x, y0 - i, z, NE)
        for y in range(G - 8, G + h): M.disco(cx + a, y, cz + b, max(1.2, r / 3.2), ['basalt[axis=y]', 'polished_basalt[axis=y]', 'blackstone'])
        # escalones para salir de la lava (con Resistencia al fuego)
        if h <= 2:
            for i in range(0, 7 + h):
                an = math.radians(i * 26 + a * 9); q = r + 1.2
                x, z = cx + a + round(q * math.cos(an)), cz + b + round(q * math.sin(an))
                if max(abs(x - cx), abs(z - cz)) <= 25: 
                    M.caja(x, G - 6 + i, z, x + 0, G - 6 + i, z, 'nether_brick_slab[type=top]'); M.p(x, G - 6 + i, z + (1 if z < cz + 25 else -1), 'nether_brick_slab[type=top]')
    for x in range(cx - 13, cx + 14):
        if abs(x - cx) > 7:
            for z in (cz - 1, cz, cz + 1): 
                if (x, G + 1, z) not in M: M.p(x, G + (1 if abs(x - cx) < 11 else 0), z, 'nether_bricks')
    for (a, b) in ((-7, -7), (7, 7), (7, -7), (-7, 7)):
        for y in range(16, 24): M.p(cx + a, G + y, cz + b, 'iron_chain[axis=y]' if y < 20 else 'crying_obsidian')
        M.p(cx + a, G + 15, cz + b, 'shroomlight')
    for a, b in ((4, 4), (-4, -4), (4, -4), (-4, 4)):
        for y in range(2, 5 + (a > 0)): M.p(cx + a, G + y, cz + b, ['basalt[axis=y]', 'polished_basalt[axis=y]'])
    muro_ruinas(cx, cz, ['nether_bricks'] * 4 + ['red_nether_bricks', 'cracked_nether_bricks'])
    for x, z in rect(cx - 26, cz - 26, cx + 26, cz + 26):   # por encima de la lava el muro baja
        if max(abs(x - cx), abs(z - cz)) == 26:
            for y in range(G - 9, G + 1): M.p(x, y, z, 'nether_bricks')
    ARENAS[3] = dict(nombre='Infierno', c=A3, caja=(cx - 25, G - 9, cz - 25, cx + 25, G + 24, cz + 25), rojo=(cx - 18, G + 1, cz), azul=(cx + 18, G + 1, cz),
                     gradas=(cx, G + 9, cz + 29), z0=cz + 34)


# ---------------------------------------------------------------- armeria y taller
def armeria():
    x0, x1 = ARMERIA_X
    cel = rect(x0, -13, x1, 13)
    for x, z in cel:
        M.p(x, G, z, 'polished_blackstone' if abs(z) in (4, 12, 13) else ['red_carpet'] and 'red_nether_bricks' if abs(z) <= 1 else LOSA)
        borde = abs(z) == 13 or x in (x0, x1)
        if borde and not (x in (x0, x1) and abs(z) <= 3):
            vent = abs(z) == 13 and (x - x0) % 6 in (2, 3, 4)
            for y in range(1, 10): M.p(x, G + y, z, 'red_stained_glass' if vent and 3 < y < 8 else OSCURO)
        if borde and x in (x0, x1) and abs(z) <= 3:
            for y in range(6, 10): M.p(x, G + y, z, OSCURO)
    for x in range(x0, x1 + 1):     # techo a dos aguas
        for z in range(-14, 15):
            h = 10 + (14 - abs(z)) // 2
            M.p(x, G + h, z, 'deepslate_tiles' if (x - x0) % 6 else 'polished_blackstone_bricks')
            if x in (x0, x1):
                for y in range(10, h): M.p(x, G + y, z, OSCURO)
        if (x - x0) % 6 == 0:
            for z in range(-12, 13): M.p(x, G + 10, z, 'dark_oak_log[axis=z]')
            for z in (-6, 0, 6): M.p(x, G + 9, z, 'iron_chain[axis=y]'); M.p(x, G + 8, z, 'lantern[hanging=true]')
    for x in range(x0 + 3, x1, 5):
        for z in (-8, 0, 8): M.p(x, G + 5, z, 'light[level=15]')
    isla(cel, G - 1, 16)
    cx, cz = TALLER
    cel = circ(cx, cz, 17)
    for x, z in cel:
        d = math.hypot(x - cx, z - cz)
        M.p(x, G, z, 'gilded_blackstone' if 5 < d <= 6 else 'red_nether_bricks' if d <= 5 else 'polished_blackstone' if d > 15.5 else LOSA)
        if d > 16 and not (x > cx and abs(z) <= 3):
            M.p(x, G + 1, z, OSCURO); M.p(x, G + 2, z, OSCURO); M.p(x, G + 3, z, 'polished_blackstone_brick_wall')
    isla(cel, G - 1, 14)
    camino([(x0, 0), (cx + 14, 0)], 3)
    for i in range(8):
        a = math.radians(22.5 + 45 * i); x, z = cx + round(16.3 * math.cos(a)), cz + round(16.3 * math.sin(a))
        for y in range(1, 7): M.p(x, G + y, z, OSCURO)
        M.p(x, G + 7, z, 'soul_lantern')
    M.p(cx, G + 1, cz, 'diesirae:mesa_arcana')
    for a, b, bl in ((-3, -2, 'anvil[facing=north]'), (-3, 0, 'smithing_table'), (-3, 2, 'grindstone[face=floor,facing=north]'), (0, -4, 'crafting_table'), (0, 4, 'brewing_stand')): M.p(cx + a, G + 1, cz + b, bl)


# ---------------------------------------------------------------- base para raidear
def raideo():
    cx, cz = RAID
    cel = rect(46, -22, 104, 22)
    for x, z in cel:
        d = max(abs(x - cx), abs(z - cz))
        n = R.v(x, z, 6)
        M.p(x, G, z, ('coarse_dirt' if n > .55 else 'gravel' if n < .3 else 'podzol') if x > 60 else LOSA)
        M.p(x, G - 1, z, 'stone'); M.p(x, G - 2, z, 'bedrock')
    isla(cel, G - 3, 18)
    for x, z in cel:
        if (x == 104 or abs(z) == 22) : M.p(x, G + 1, z, ['cobblestone_wall', 'mossy_cobblestone_wall'])
    M.disco(cx, G, cz, 0, 'stone')
    # muralla de piedra con almenas
    PI = ['stone_bricks'] * 5 + ['cracked_stone_bricks', 'cobblestone']
    for x, z in rect(cx - 12, -12, cx + 12, 12):
        d = max(abs(x - cx), abs(z))
        M.p(x, G, z, 'polished_andesite')
        if d == 12:
            for y in range(1, 7): M.p(x, G + y, z, PI)
            if (x + z) % 2 == 0: M.p(x, G + 7, z, 'stone_brick_wall')
        if d == 11: M.p(x, G + 5, z, 'stone_brick_slab[type=top]')
    for sx in (-12, 12):
        for sz in (-12, 12):
            M.caja(cx + sx - 1, G + 1, sz - 1, cx + sx + 1, G + 9, sz + 1, PI); M.p(cx + sx, G + 10, sz, 'lantern')
    # porton de madera en la muralla (tier madera) y caseta
    M.caja(cx - 12, G + 1, -2, cx - 12, G + 4, 2, 'dark_oak_planks')
    M.caja(cx - 13, G + 1, -3, cx - 13, G + 5, -3, 'dark_oak_log[axis=y]'); M.caja(cx - 13, G + 1, 3, cx - 13, G + 5, 3, 'dark_oak_log[axis=y]')
    # nave interior de hierro (metal)
    for x, z in rect(cx - 6, -6, cx + 6, 6):
        d = max(abs(x - cx), abs(z))
        if d == 6:
            for y in range(1, 6): M.p(x, G + y, z, 'iron_block' if y != 3 else 'waxed_cut_copper')
        M.p(x, G + 6, z, 'waxed_cut_copper' if d < 6 else 'iron_block')
    # boveda blindada con el nucleo
    for x, z in rect(cx - 3, -3, cx + 3, 3):
        d = max(abs(x - cx), abs(z))
        if d == 3:
            for y in range(1, 5): M.p(x, G + y, z, 'obsidian')
        else: M.p(x, G + 4, z, 'obsidian')
        M.p(x, G, z, 'crying_obsidian')
    M.p(cx, G + 1, 0, 'diesirae:nucleo_base')
    for a, b, f in ((2, 0, 'west'), (0, 2, 'north'), (0, -2, 'south')): M.p(cx + a, G + 1, b, f'chest[facing={f}]')
    for a, b in ((-2, -2), (2, 2), (-2, 2), (2, -2)): M.p(cx + a, G + 1, b, 'soul_lantern')
    for a, b in ((-5, -5), (5, 5), (-5, 5), (5, -5), (-10, -10), (10, 10), (-10, 10), (10, -10)): M.p(cx + a, G + 1, b, 'lantern')
    for a, b in ((8, 8), (8, -8), (-8, 9)): M.p(cx + a, G + 1, b, 'barrel[facing=up]'); M.p(cx + a + 1, G + 1, b, 'hay_block')
    # parapetos fuera para cubrirse
    for a, b in ((-20, -9), (-20, 9), (-24, 0)): M.caja(cx + a, G + 1, b - 2, cx + a, G + 2, b + 2, ['cobblestone', 'mossy_cobblestone'])


# ---------------------------------------------------------------- entrenamiento
CARRILES = [(-20, 10), (-20, 20), (-20, 30)]
def entreno():
    cx, cz = ENTRENO
    cel = rect(-26, 46, 26, 100)
    for x, z in cel:
        b = LOSA
        if z < 62 and (x + 26) % 10 == 0: b = 'red_nether_bricks'
        if 62 <= z <= 78: b = 'smooth_sandstone' if R.v(x, z, 5) > .5 else 'sand'
        if z in (62, 78, 46, 100) or abs(x) == 26: b = 'polished_blackstone'
        if z > 78 and abs(x) < 24:
            b = 'polished_andesite'
            if z in (85, 92): b = 'red_nether_bricks'
            elif (x + 22) % 10 == 0: b = 'white_concrete'
        M.p(x, G, z, b); M.p(x, G - 1, z, 'stone')
    isla(cel, G - 2, 18)
    for x, z in cel:
        if (abs(x) == 26 or z == 46 and abs(x) > 4 or z == 100 and abs(x) > 4):
            M.p(x, G + 1, z, OSCURO); M.p(x, G + 2, z, 'polished_blackstone_brick_wall')
            if (x + z) % 10 == 0: M.p(x, G + 3, z, 'lantern')
    for x in range(-24, 25):    # paredes de los carriles (los discos rebotan)
        for z in (85, 92):
            if x > -16 and x % 8 in (0, 1, 2, 3): M.caja(x, G + 1, z, x, G + 2, z, ['blackstone', 'polished_blackstone'])


# ---------------------------------------------------------------- laguna del tridente
AROS = []
def laguna():
    cx, cz = LAGUNA
    cel = circ(cx, cz, 32)
    for x, z in cel:
        d = math.hypot(x - cx, z - cz)
        if d <= 26:
            f = G - 1 - int(min(9, (26 - d) * .8) * (.75 + .4 * R.v(x, z, 6)))
            for y in range(G - 12, f + 1): M.p(x, y, z, ['prismarine', 'gravel', 'sand', 'clay'] if y == f else 'stone')
            for y in range(f + 1, G): M.p(x, y, z, 'water')
            if R.h(x, z) > .97: M.p(x, f + 1, z, 'sea_lantern')
        else:
            M.p(x, G, z, 'prismarine_bricks' if d > 30.5 or d < 27.5 else ['dark_prismarine', 'prismarine_bricks', 'dark_prismarine'])
            for y in range(G - 12, G): M.p(x, y, z, 'stone')
            if d > 31.2 and (x * 5 + z * 3) % 13 == 0: farol(x, G + 1, z, True)
    isla(cel, G - 13, 14, ['stone', 'prismarine', 'tuff', 'andesite'])
    for a, b, r in ((0, 0, 5), (-14, 10, 3), (13, -11, 3)):
        for x, z in circ(cx + a, cz + b, r):
            for y in range(G - 12, G + 1): M.p(x, y, z, 'dark_prismarine' if y < G else 'prismarine_bricks')
    for i in range(8):
        an = math.radians(-135 + 45 * i); x, z = cx + round(19 * math.cos(an)), cz + round(19 * math.sin(an))
        y = G + [4, 9, 3, 8, 12, 4, 9, 5][i]
        ux, uz = -math.sin(an), math.cos(an)   # el aro mira en la direccion del recorrido
        px, pz = math.cos(an), math.sin(an)
        for t in range(0, 360, 8):
            q, h = 3.2 * math.cos(math.radians(t)), 3.2 * math.sin(math.radians(t))
            M.p(round(x + px * q), round(y + h), round(z + pz * q), 'waxed_oxidized_cut_copper' if t % 45 else 'sea_lantern')
        AROS.append((x, y, z))


# ---------------------------------------------------------------- torre del mazo + recorrido de gancho
SALTOS = [10, 20, 35, 50]
PUNTOS_G = []
def mazo():
    cx, cz = MAZO
    cel = circ(cx, cz, 31)
    for x, z in cel:
        d = math.hypot(x - cx, z - cz)
        M.p(x, G, z, 'polished_deepslate' if d > 29.5 else ['deepslate_bricks'] * 5 + ['cracked_deepslate_bricks'] if int(d) % 6 else 'chiseled_deepslate')
        M.p(x, G - 1, z, 'deepslate')
        if d > 30 and (x * 5 + z * 3) % 13 == 0: farol(x, G + 1, z)
    isla(cel, G - 2, 24, ['deepslate'] * 4 + ['tuff', 'cobbled_deepslate'])
    H = SALTOS[-1]
    for x, z in rect(cx - 3, cz - 3, cx + 3, cz + 3):
        esq = abs(x - cx) == 3 and abs(z - cz) == 3
        borde = max(abs(x - cx), abs(z - cz)) == 3
        for y in range(1, H + 1):
            if esq: M.p(x, G + y, z, 'polished_deepslate')
            elif borde: M.p(x, G + y, z, 'gray_stained_glass' if y % 5 in (2, 3) else 'deepslate_bricks')
    for h in SALTOS:
        for x, z in rect(cx - 6, cz - 6, cx + 6, cz + 6):
            d = max(abs(x - cx), abs(z - cz))
            if d > 3 or h == H: M.p(x, G + h, z, 'polished_deepslate' if d < 6 else 'gilded_blackstone')
            if d == 5 and abs(x - cx) == abs(z - cz): M.p(x, G + h + 1, z, 'lantern')
    # postes de cadenas
    for i in range(10):
        an = math.radians(200 + 37 * i); r = 20 + (i % 2) * 5
        x, z = cx + round(r * math.cos(an)), cz + round(r * math.sin(an)); y = G + 7 + i * 5
        M.disco(x, y, z, 2.3, 'polished_blackstone'); M.disco(x, y, z, 1.2, 'gold_block'); M.disco(x, y - 1, z, 1.3, 'blackstone')
        M.p(x, y - 2, z, 'shroomlight')
        for k in range(3, 6): M.p(x, y - k, z, 'iron_chain[axis=y]')
        PUNTOS_G.append((x, y + 1, z))


# ---------------------------------------------------------------- camara de la tormenta
def tormenta():
    cel = rect(-20, 150, 20, 226)
    for x, z in cel:
        n = R.v(x, z, 7)
        fuera = math.hypot(x, z) > RADIO_TORMENTA
        M.p(x, G, z, (['purple_concrete_powder', 'crying_obsidian', 'obsidian', 'blackstone', 'soul_soil'] if n > .5 else ['blackstone', 'soul_soil']) if fuera else LOSA)
        if abs(math.hypot(x, z) - RADIO_TORMENTA) < .7: M.p(x, G, z, 'amethyst_block')
        M.p(x, G - 1, z, 'blackstone')
        if (abs(x) == 20 or z == 226 or z == 150 and abs(x) > 4): M.p(x, G + 1, z, 'polished_blackstone_brick_wall')
        if fuera and R.h(x, z) > .985 and abs(x) < 18: 
            for y in range(1, 3 + int(5 * R.h(z, x))): M.p(x, G + y, z, ['crying_obsidian', 'obsidian', 'amethyst_block'])
    isla(cel, G - 2, 18)
    for z in (156, 166): 
        for x in (-19, 19): farol(x, G + 1, z, True)


def construir():
    lobby(); coliseo(); ruinas(); infierno()
    for a in ARENAS.values(): a['rojo_pad'], a['azul_pad'], a['bot_z'] = explanada(a['c'][0], a['z0'])
    armeria(); raideo(); entreno(); laguna(); mazo(); tormenta()
    k = 21
    camino([(0, -29), (0, ARENAS[1]['z0'] + 13)])
    camino([(k, -k), (62, -42), (95, ARENAS[2]['z0'] + 13)])
    camino([(-k, -k), (-62, -42), (-95, ARENAS[3]['z0'] + 13)])
    camino([(-29, 0), (ARMERIA_X[1], 0)])
    camino([(29, 0), (46, 0)])
    camino([(0, 29), (0, 46)])
    camino([(k, k), (63, 63)]); camino([(-k, k), (-63, 63)])
    camino([(0, 100), (0, 150)], alma=True)
    return M
