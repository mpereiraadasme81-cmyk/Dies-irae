"""Utilidades: mundo de bloques en memoria, escritor NBT y plantillas de estructura."""
import gzip, math, random, struct


class I(int):
    """int NBT"""


def _nombre(s):
    b = s.encode()
    return struct.pack('>H', len(b)) + b


def _tipo(v):
    if isinstance(v, bool): return 1
    if isinstance(v, int): return 3
    if isinstance(v, float): return 6
    if isinstance(v, str): return 8
    if isinstance(v, list): return 9
    if isinstance(v, dict): return 10
    raise TypeError(v)


def _valor(v):
    t = _tipo(v)
    if t == 1: return struct.pack('>b', v)
    if t == 3: return struct.pack('>i', v)
    if t == 6: return struct.pack('>d', v)
    if t == 8: return _nombre(v)
    if t == 9:
        return struct.pack('>bi', _tipo(v[0]) if v else 0, len(v)) + b''.join(map(_valor, v))
    return b''.join(struct.pack('>b', _tipo(x)) + _nombre(k) + _valor(x) for k, x in v.items()) + b'\0'


def guardar_nbt(ruta, raiz):
    with gzip.GzipFile(ruta, 'wb', mtime=0) as f:
        f.write(b'\x0a' + _nombre('') + _valor(raiz))


def estado(s):
    """'minecraft:x[a=b]' -> {Name, Properties}"""
    n, _, p = s.partition('[')
    d = {'id': n if ':' in n else 'minecraft:' + n}
    if p: d['properties'] = dict(kv.split('=') for kv in p.rstrip(']').split(','))
    return d


class Mundo(dict):
    def __init__(s, semilla=7):
        super().__init__()
        s.r = random.Random(semilla)

    def p(s, x, y, z, b):
        if b is None: s.pop((x, y, z), None); return
        s[(x, y, z)] = s.elige(b)

    def elige(s, b):
        """b puede ser un bloque o una lista (se elige al azar; repetir = mas probable)."""
        return b if isinstance(b, str) else s.r.choice(b)

    def caja(s, x0, y0, z0, x1, y1, z1, b, hueca=False):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if hueca and x0 < x < x1 and z0 < z < z1: continue
                    s.p(x, y, z, b)

    def disco(s, cx, y, cz, r, b, r0=-1):
        n = int(math.ceil(r))
        for x in range(-n, n + 1):
            for z in range(-n, n + 1):
                d = math.hypot(x, z)
                if r0 < d <= r: s.p(cx + x, y, cz + z, b)

    def cilindro(s, cx, y0, y1, cz, r, b, r0=-1):
        for y in range(y0, y1 + 1): s.disco(cx, y, cz, r, b, r0)

    def plantilla(s, ruta, x0, y0, z0, x1, y1, z1, aire=False, version=5136):
        pal, idx, bl = [], {}, []
        def add(p, b):
            if b not in idx: idx[b] = len(pal); pal.append(estado(b))
            bl.append({'state': idx[b], 'pos': [p[0] - x0, p[1] - y0, p[2] - z0]})
        if aire:
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    for x in range(x0, x1 + 1): add((x, y, z), s.get((x, y, z), 'air'))
        else:
            for p, b in s.items():
                if x0 <= p[0] <= x1 and y0 <= p[1] <= y1 and z0 <= p[2] <= z1: add(p, b)
        if not bl: return False
        guardar_nbt(ruta, {'DataVersion': version, 'size': [x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1],
                           'palette': pal, 'blocks': bl, 'entities': []})
        return True


class Ruido:
    def __init__(s, semilla): s.s = semilla
    def h(s, x, z):
        n = (x * 374761393 + z * 668265263 + s.s * 982451653) & 0xffffffff
        n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
        return ((n ^ (n >> 16)) & 0xffff) / 65535
    def v(s, x, z, esc):
        x /= esc; z /= esc
        a, b = math.floor(x), math.floor(z); f, g = x - a, z - b
        f = f * f * (3 - 2 * f); g = g * g * (3 - 2 * g)
        return ((s.h(a, b) * (1 - f) + s.h(a + 1, b) * f) * (1 - g) + (s.h(a, b + 1) * (1 - f) + s.h(a + 1, b + 1) * f) * g)
