"""Datapack del mapa: kits, botones, rondas, munecos, recorridos y toda la decoracion con entidades."""
import json, math, os, shutil
import terreno as t
from terreno import G, M

F = {}          # nombre de funcion -> lineas
ZONA = 'lobby'  # zona a la que pertenece lo que se esta decorando
DECO = {}


def f(nombre, *lineas): F.setdefault(nombre, []).extend(l for l in lineas if l)
def deco(l): DECO.setdefault(ZONA, []).append(l)


# ---------------------------------------------------------------- objetos
class Obj:
    def __init__(s, id, ench=None, n=1, **comp):
        s.id = id if ':' in id else 'minecraft:' + id; s.n = n; s.c = {}
        if ench: s.c['enchantments'] = {(k if ':' in k else 'minecraft:' + k): v for k, v in ench.items()}
        s.c.update(comp)
    def cmd(s): return s.id + ('[' + ','.join(f'{k}={snbt(v)}' for k, v in s.c.items()) + ']' if s.c else '')
    def nbt(s): return Raw('{id:"%s",count:%d%s}' % (s.id, s.n, ',components:' + snbt({'minecraft:' + k: v for k, v in s.c.items()}) if s.c else ''))
class Raw(str): pass

def snbt(v):
    if isinstance(v, Raw): return v
    if isinstance(v, Obj): return v.nbt()
    if isinstance(v, bool): return '1b' if v else '0b'
    if isinstance(v, (int, float)): return str(v)
    if isinstance(v, str): return json.dumps(v, ensure_ascii=False)
    if isinstance(v, list): return '[' + ','.join(map(snbt, v)) + ']'
    return '{' + ','.join(f'{json.dumps(k)}:{snbt(x)}' for k, x in v.items()) + '}'

D = lambda x: 'diesirae:' + x
P4 = {'protection': 4, 'unbreaking': 3}
def armadura(mat='netherite', ench=P4, trim=None):
    ex = {'trim': trim} if trim else {}
    e = dict(ench or {})
    return [Obj(f'{mat}_helmet', e, **ex), Obj(f'{mat}_chestplate', e, **ex), Obj(f'{mat}_leggings', e, **ex),
            Obj(f'{mat}_boots', {**e, **({'feather_falling': 4} if e else {})}, **ex)]
def poc(tipo, p): return Obj(tipo, potion_contents={'potion': p})
def cont(objs): return [{'slot': i, 'item': o} for i, o in enumerate(objs) if o]
def nombre(tx, color='gold'): return {'text': tx, 'color': color, 'italic': False}

ESPADA = Obj('netherite_sword', {'sharpness': 5, 'unbreaking': 3})
ESPADA_V = Obj('netherite_sword', {'sharpness': 5, 'unbreaking': 3, 'fire_aspect': 2, D('vampirismo'): 1})
HACHA = Obj('netherite_axe', {'sharpness': 5, 'unbreaking': 3})
HACHA_D = Obj('netherite_axe', {'sharpness': 5, 'unbreaking': 3, D('desangrado'): 3})
G_DENS3 = Obj(D('gancho'), {'density': 5, 'wind_burst': 3, 'unbreaking': 3})
G_DENS1 = Obj(D('gancho'), {'density': 5, 'wind_burst': 1, 'unbreaking': 3})
G_BRE = Obj(D('gancho'), {'breach': 4, 'unbreaking': 3})
G_BRE_R = Obj(D('gancho'), {'breach': 4, 'unbreaking': 3, D('retraccion'): 3})
LANZA = Obj('netherite_spear', {'sharpness': 5, 'unbreaking': 3, 'lunge': 3, D('jabalina'): 1})
LANZA_S = Obj('netherite_spear', {'sharpness': 5, 'unbreaking': 3, 'lunge': 3, D('sangria'): 3})
TRID = Obj('trident', {'riptide': 3, 'impaling': 5, 'unbreaking': 3, D('diluvio'): 1})
TRID_A = Obj('trident', {'riptide': 3, 'impaling': 5, 'unbreaking': 3, D('ancla'): 1})
DISCO_R = Obj(D('disco_netherita'), {'unbreaking': 3, D('rebote'): 3, D('escarcha'): 3})
DISCO_A = Obj(D('disco_diamante'), {'unbreaking': 3, D('abanico'): 1, D('iman'): 2})
PERLA = Obj(D('perla_infinita'))
BOLSA = Obj(D('bolsa_armadura'), container=cont(armadura()))
FUE, VEL, FUEGO, ANTI = 'strong_strength', 'strong_swiftness', 'long_fire_resistance', D('long_antimazo')
GAP = lambda n: Obj('golden_apple', n=n)
VIENTO = Obj('wind_charge', n=64)
SH1 = Obj('purple_shulker_box', container=cont([poc('potion', FUE)] * 14 + [poc('potion', VEL)] * 13), custom_name=nombre('Fuerza II y Velocidad II', 'light_purple'))
SH2 = Obj('orange_shulker_box', container=cont([poc('potion', FUEGO)] * 14 + [poc('potion', ANTI)] * 13), custom_name=nombre('Resistencia al fuego y Antimazo (largas)'))

# Los tres primeros son los kits que Martin dejo en el mod de practica 0.6.0; "raideo" es nuevo.
def kit_espada():
    k = {0: ESPADA, 1: GAP(8), 2: poc('splash_potion', FUE), 3: poc('splash_potion', VEL), 4: Obj('ender_pearl', n=16), 8: Obj('cooked_beef', n=64), 'offhand': Obj('shield', {'unbreaking': 3})}
    for i in range(5): k[9 + i] = poc('splash_potion', FUE); k[18 + i] = poc('splash_potion', VEL)
    return k
def kit_mazo():
    k = {0: ESPADA, 1: G_DENS3, 2: G_BRE, 3: HACHA, 4: VIENTO, 5: PERLA, 6: GAP(64), 7: poc('splash_potion', FUE), 8: Obj('cooked_beef', n=64), 9: VIENTO, 10: VIENTO, 'offhand': Obj('shield', {'unbreaking': 3})}
    for i in range(5): k[18 + i] = poc('splash_potion', FUE)
    for i in range(6): k[27 + i] = poc('splash_potion', VEL)
    for i in range(4): k[11 + i] = poc('splash_potion', FUEGO)
    return k
def kit_diesirae():
    k = {0: ESPADA_V, 1: HACHA_D, 2: G_DENS1, 3: G_BRE_R, 4: LANZA, 5: PERLA, 6: GAP(64), 7: VIENTO, 8: TRID, 9: VIENTO, 10: VIENTO, 11: DISCO_R, 12: DISCO_A,
         13: Obj(D('estandarte_heroe')), 14: Obj(D('brujula_auxilio')), 15: Obj(D('totem_juicio')), 16: Obj('water_bucket'), 17: BOLSA, 26: SH1, 35: SH2}
    for i in range(4):
        k[18 + i] = poc('splash_potion', FUE); k[22 + i] = poc('splash_potion', VEL); k[27 + i] = poc('splash_potion', FUEGO); k[31 + i] = poc('splash_potion', ANTI)
    k[21] = Obj(D('manzana_cabeza_dorada'), n=4); k[25] = Obj(D('ojo_del_juicio'))   # llegaron despues del kit original
    return k
def kit_raideo():
    k = {0: ESPADA, 1: Obj(D('carga_c4'), n=16), 2: Obj(D('mando_c4')), 3: Obj(D('cohete_asedio'), n=16), 4: Obj(D('carga_polvora'), n=16), 5: PERLA, 6: GAP(64), 7: G_BRE_R, 8: Obj('cooked_beef', n=64)}
    for i in range(3): k[9 + i] = Obj(D('carga_c4'), n=16); k[12 + i] = Obj(D('cohete_asedio'), n=16)
    k[15] = Obj(D('carga_polvora'), n=16); k[16] = Obj('netherite_pickaxe', {'efficiency': 5, 'unbreaking': 3}); k[17] = Obj(D('totem_juicio'))
    for i in range(2): k[18 + i] = poc('splash_potion', FUE); k[20 + i] = poc('splash_potion', VEL); k[22 + i] = poc('splash_potion', FUEGO)
    return k
KITS = [('Espada', kit_espada(), 'netherite_sword', 'red', 'Afilado V, manzanas, perlas\nFuerza II y Velocidad II'),
        ('Mazo', kit_mazo(), D('gancho'), 'aqua', 'Dos ganchos, 192 cargas de viento\nperla infinita y pociones'),
        ('Dies Irae', kit_diesirae(), D('totem_juicio'), 'gold', 'Todas las armas y encantamientos\ndel mod a la vez'),
        ('Raideo', kit_raideo(), D('carga_c4'), 'green', '64 C4 con mando, 64 cohetes\n32 cargas de pólvora')]


def kits():
    for i, (nom, k, *_ ) in enumerate(KITS, 1):
        f(f'kit/{i}', 'clear @s', f'scoreboard players set @s kit {i}')
        for sl, o in zip(('head', 'chest', 'legs', 'feet'), armadura()): f(f'kit/{i}', f'item replace entity @s armor.{sl} with {o.cmd()}')
        for s, o in k.items():
            sl = 'weapon.offhand' if s == 'offhand' else f'hotbar.{s}' if s < 9 else f'inventory.{s - 9}'
            f(f'kit/{i}', f'item replace entity @s {sl} with {o.cmd()} {o.n}')
        f(f'kit/elegir_{i}', f'function mapa:kit/{i}', 'function mapa:curar', actionbar(f'Kit {nom} listo. Se rellena solo al morir y en cada ronda.', 'green'), 'playsound item.armor.equip_netherite player @s ~ ~ ~ 1 1')
        f('kit/repetir', f'execute if score @s kit matches {i} run function mapa:kit/{i}')
    f('kit/rellenar', 'execute unless score @s kit matches 1.. run ' + actionbar('Usas tu propio inventario: elige un kit en el lobby para rellenarlo.', 'yellow'),
      'function mapa:kit/repetir', 'function mapa:curar', 'playsound entity.player.levelup player @s ~ ~ ~ 0.6 1.4')
    f('kit/vaciar', 'clear @s', 'scoreboard players set @s kit 0', 'function mapa:curar', actionbar('Inventario vacío. Lo que cojas en la armería ya no se reemplaza.', 'yellow'))
    f('curar', 'effect clear @s', 'effect give @s instant_health 1 20 true', 'effect give @s saturation 1 20 true', 'tormenta curar @s')


# ---------------------------------------------------------------- texto y botones
def tx(texto, color='white', **k): return {'text': texto, 'color': color, **k}
def comp(v): return snbt(v)
def actionbar(texto, color='white', quien='@s'): return f'title {quien} actionbar {comp(tx(texto, color))}'
def decir(texto, color='gray', quien='@s'): return f'tellraw {quien} {comp([tx("✦ ", "dark_red"), tx(texto, color)])}'

def esc(s): return Raw(f'{{scale:[{s}f,{s}f,{s}f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}')
def texto(x, y, z, partes, escala=.8, tag='', bill='center', yaw=0, ancho=260, fondo=0x70000000):
    deco(f'summon text_display {x} {y} {z} ' + snbt(Raw('{Tags:["mapa_deco","z_%s"%s],billboard:"%s",Rotation:[%sf,0f],line_width:%d,background:%d,brightness:{sky:15,block:15},view_range:0.7f,transformation:%s,text:%s}'
         % (ZONA, f',"{tag}"' if tag else '', bill, yaw, ancho, fondo, esc(escala), snbt(partes)))))
def objeto(x, y, z, o, escala=.8, bill='vertical', disp='fixed'):
    deco(f'summon item_display {x} {y} {z} {{Tags:["mapa_deco","z_{ZONA}"],billboard:"{bill}",item_display:"{disp}",brightness:{{sky:15,block:15}},view_range:0.5f,transformation:{esc(escala)},item:{o.nbt()}}}')
def zona_clic(x, y, z, func, w=1.3, h=2.5):
    deco(f'summon interaction {x} {y} {z} {{Tags:["mapa_deco","z_{ZONA}","mapa_b"],width:{w}f,height:{h}f,response:1b,data:{{f:"mapa:{func}"}}}}')

def boton(x, z, func, titulo, color='gold', icono='stone_button', desc='', y=G + 1, bloque='chiseled_polished_blackstone', escala=.62):
    """Pedestal de un bloque con un objeto flotando y su cartel. Se usa con clic derecho."""
    M.p(x, y, z, bloque)
    cx, cz = x + .5, z + .5
    objeto(cx, y + 1.5, cz, icono if isinstance(icono, Obj) else Obj(icono), .7)
    partes = [tx(titulo, color, bold=True)] + ([tx('\n' + desc, 'gray')] if desc else [])
    texto(cx, y + 2.15, cz, partes, escala)
    zona_clic(cx, y, cz, func)


# ---------------------------------------------------------------- viajes
SPAWN = (0.5, G + 1, 23.5, 180)
VIAJES = {}
def viajes():
    a = t.ARENAS
    VIAJES.update({
        'lobby': ('Lobby', SPAWN), 'coliseo': ('Coliseo', (.5, G + 1, a[1]['z0'] + 12.5, 180)), 'ruinas': ('Ruinas', (95.5, G + 1, a[2]['z0'] + 12.5, 180)),
        'infierno': ('Infierno', (-94.5, G + 1, a[3]['z0'] + 12.5, 180)), 'armeria': ('Armería', (-34.5, G + 1, .5, 90)), 'taller': ('Taller', (-96.5, G + 1, .5, 90)),
        'raideo': ('Base para raidear', (48.5, G + 1, .5, -90)), 'entreno': ('Entrenamiento', (.5, G + 1, 47.5, 0)), 'laguna': ('Laguna del tridente', (64.5, G + 1, 64.5, -45)),
        'mazo': ('Torre del mazo', (-63.5, G + 1, 64.5, 45)), 'tormenta': ('Tormenta', (.5, G + 1, 153.5, 0))})
    for k, (n, (x, y, z, yaw)) in VIAJES.items():
        f(f'ir/{k}', 'scoreboard players set @s curso 0', f'tp @s {x} {y} {z} {yaw} 0', 'playsound entity.enderman.teleport player @s ~ ~ ~ 0.5 1.2', f'title @s times 5 30 10', f'title @s title {{text:""}}', f'title @s subtitle {comp(tx(n, "gold"))}')
    f('ir/lobby', 'gamemode adventure @s[gamemode=survival]', 'tormenta curar @s')


# ---------------------------------------------------------------- lobby
def lobby():
    global ZONA; ZONA = 'lobby'
    for i, (nom, k, icono, color, desc) in enumerate(KITS):
        an = math.radians([112.5, 67.5, 157.5, 22.5][i]); x, z = round(17 * math.cos(an)), round(17 * math.sin(an))
        M.disco(x, G + 1, z, 1.5, 'polished_blackstone_brick_slab[type=bottom]'); M.p(x, G + 1, z, 'gilded_blackstone')
        yaw = round(math.degrees(math.atan2(-(SPAWN[0] - x), SPAWN[2] + 6 - z)))
        a = armadura()
        deco(f'summon armor_stand {x + .5} {G + 2} {z + .5} {{Tags:["mapa_deco","z_lobby"],Invulnerable:1b,NoGravity:1b,ShowArms:1b,NoBasePlate:1b,DisabledSlots:4144959,Rotation:[{yaw}f,0f],Pose:{{RightArm:[-70f,10f,0f],LeftArm:[-30f,0f,-10f]}},'
             f'equipment:{{head:{a[0].nbt()},chest:{a[1].nbt()},legs:{a[2].nbt()},feet:{a[3].nbt()},mainhand:{[ESPADA, G_DENS3, LANZA, Obj(D("cohete_asedio"))][i].nbt()},offhand:{[Obj("shield"), PERLA, Obj(D("totem_juicio")), Obj(D("carga_c4"))][i].nbt()}}}}}')
        texto(x + .5, G + 4.3, z + .5, [tx(f'Kit {nom}', color, bold=True), tx('\n' + desc, 'gray'), tx('\nClic derecho para equiparlo', 'dark_gray')], .75)
        zona_clic(x + .5, G + 1.4, z + .5, f'kit/elegir_{i + 1}', 1.9, 2.8)
    for an, fn, ti, co, ic, de in ((-22.5, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple', 'Vida, comida y kit'), (-67.5, 'tienda', 'Tienda', 'gold', 'emerald', 'Almas y Esencia'),
                                   (-112.5, 'ayuda', 'Cómo funciona', 'aqua', 'writable_book', 'Guía rápida en el chat'), (-157.5, 'kit/vaciar', 'Vaciar inventario', 'red', 'lava_bucket', 'Para armar tu propio kit')):
        an = math.radians(an); boton(round(17 * math.cos(an)), round(17 * math.sin(an)), fn, ti, co, ic, de)
    f('tienda', 'execute at @s run tienda')
    puertas = {0: ('raideo', 'Raideo', 'Vuela la base con C4'), 1: ('laguna', 'Laguna', 'Tridente, Riptide y Diluvio'), 2: ('entreno', 'Entrenamiento', 'Muñecos, tiro y tormenta'), 3: ('mazo', 'Torre del mazo', 'Caídas y gancho'),
               4: ('armeria', 'Armería', 'Todos los objetos y trims'), 5: ('infierno', 'Arena Infierno', 'Islas sobre lava'), 6: ('coliseo', 'Arena Coliseo', 'Duelo abierto'), 7: ('ruinas', 'Arena Ruinas', 'Muros y cobertura')}
    iconos = {'raideo': Obj(D('carga_c4')), 'laguna': Obj('trident'), 'entreno': Obj('target'), 'mazo': Obj(D('gancho')), 'armeria': Obj(D('disco_netherita')), 'infierno': Obj('lava_bucket'), 'coliseo': Obj('netherite_sword'), 'ruinas': Obj('mossy_stone_bricks')}
    for i, (k, n, de) in puertas.items():
        a = math.radians(45 * i); ux, uz = math.cos(a), math.sin(a)
        texto(round(ux * 28.5, 1) + .5, G + 12.2, round(uz * 28.5, 1) + .5, [tx(n, 'gold', bold=True), tx('\n' + de, 'gray')], 2.2)
        boton(round(ux * 25 - uz * 3.6), round(uz * 25 + ux * 3.6), f'ir/{k}', 'Ir a ' + VIAJES[k][0], 'yellow', iconos[k], 'o camina por el puente')
    texto(.5, G + 23.5, 1, [tx('DIES IRAE', 'dark_red', bold=True), tx('\nMapa de práctica', 'gold')], 4, fondo=0)
    texto(.5, G + 3.4, 19.5, [tx('Elige un kit', 'gold', bold=True), tx('\ny camina a una arena', 'gray')], .8)
    f('ayuda', *[decir(s, c) for s, c in (
        ('MAPA DE PRÁCTICA DE DIES IRAE', 'gold'), ('Kits: clic derecho en un maniquí del lobby. Se rellenan solos al morir y al empezar cada ronda.', 'gray'),
        ('Arenas: súbete a la plataforma roja o azul y pulsa ¡Pelear!. Si estás solo, elige un rival fácil, normal o difícil.', 'gray'),
        ('Armería: coge cualquier objeto del mod. En el taller pruebas trims, la mesa arcana y el yunque.', 'gray'),
        ('Entrenamiento: los muñecos enseñan el daño de cada golpe, el combo y el total.', 'gray'),
        ('Raideo: vuela la base con el kit Raideo y pulsa Reconstruir para repetir.', 'gray'), ('Para volver al lobby desde cualquier sitio: /trigger lobby', 'yellow'))])


# ---------------------------------------------------------------- armeria
def armeria():
    global ZONA; ZONA = 'armeria'
    armas = [('Gancho', Obj(D('gancho')), 'Mazo con cadenas'), ('Gancho Densidad', G_DENS3, 'Densidad V, Ráfaga III'), ('Gancho Brecha', G_BRE_R, 'Brecha IV, Retracción III'),
             ('Gancho Alcance', Obj(D('gancho'), {'density': 5, 'unbreaking': 3, D('alcance'): 3, D('doble_cadena'): 1}), 'Alcance III, Doble cadena'),
             ('Espada', ESPADA_V, 'Vampirismo'), ('Hacha', HACHA_D, 'Desangrado III'), ('Lanza Jabalina', LANZA, 'Agachado: lánzala'), ('Lanza Sangría', LANZA_S, '3 marcas y explota'),
             ('Tridente Diluvio', TRID, 'Riptide en seco'), ('Tridente Ancla', TRID_A, 'Bloquea perlas y Riptide'), ('Disco Rebote', DISCO_R, 'Rebote III, Escarcha III'), ('Disco Abanico', DISCO_A, 'Abanico, Imán II')] + \
            [(f'Disco de {m}', Obj(D('disco_' + m)), f'{d} de daño') for m, d in (('cobre', 4), ('hierro', 5), ('oro', 4), ('diamante', 6), ('netherita', 7))] + \
            [('Mazo', Obj('mace', {'density': 5, 'wind_burst': 3, 'unbreaking': 3}), 'El vanilla, para comparar'), ('Armadura', None, 'Netherita Prot. IV')]
    util = [('Perla infinita', PERLA, 'Nunca se gasta'), ('Bolsa de armadura', BOLSA, 'Cambia de armadura al momento'), ('Tótem del Juicio', Obj(D('totem_juicio')), 'Solo salva en PvP'),
            ('Tótem vanilla', Obj('totem_of_undying'), 'Solo salva en PvE'), ('Manzana de cabeza', Obj(D('manzana_cabeza_dorada'), n=4), 'Cura 4 corazones'), ('Ojo del Juicio', Obj(D('ojo_del_juicio')), 'Ves el equipo del rival'),
            ('Estandarte', Obj(D('estandarte_heroe')), 'Buffos para tu clan'), ('Brújula de auxilio', Obj(D('brujula_auxilio')), 'Ve a un aliado en combate'), ('Brújula explorador', Obj(D('brujula_explorador')), 'Aquí no hay estructuras'),
            ('Cáliz', Obj(D('caliz_resurreccion')), 'Revive en hardcore'), ('Antimazo', poc('splash_potion', ANTI), 'Arrojadiza, 8 min'), ('Antimazo', poc('potion', ANTI), 'Bebible, 8 min'),
            ('Traje antirradiación', Obj(D('casco_antiradiacion')), 'Para la tormenta'), ('C4', Obj(D('carga_c4'), n=16), 'Necesita el mando'), ('Mando de C4', Obj(D('mando_c4')), 'Detona tus C4'),
            ('Carga de pólvora', Obj(D('carga_polvora'), n=16), 'Mecha de 6 s, puede fallar'), ('Cohete de asedio', Obj(D('cohete_asedio'), n=16), 'A distancia'), ('Cargas de viento', VIENTO, 'Para el mazo'), ('Manzanas doradas', GAP(64), '64')]
    assert len(armas) == len(util) == 19
    for lado, lista in ((-9, armas), (9, util)):
        for i, (n, o, de) in enumerate(lista):
            fn = f'dar/{"a" if lado < 0 else "u"}{i}'
            f(fn, 'execute if score @s kit matches 1.. run ' + decir('Ahora usas tu propio inventario: las rondas ya no te cambian el kit.', 'yellow'), 'scoreboard players set @s kit 0')
            if n == 'Armadura' or n.startswith('Traje'):
                piezas = armadura() if n == 'Armadura' else [Obj(D(p + '_antiradiacion')) for p in ('casco', 'pechera', 'pantalones', 'botas')]
                for sl, p in zip(('head', 'chest', 'legs', 'feet'), piezas): f(fn, f'item replace entity @s armor.{sl} with {p.cmd()}')
            else: f(fn, f'give @s {o.cmd()} {o.n}')
            f(fn, 'playsound entity.item.pickup player @s ~ ~ ~ 0.6 1')
            boton(-39 - 3 * i, lado, fn, n, 'gold' if (o or armas[0][1]).id.startswith('diesirae') or n.split()[0] in ('Antimazo', 'Lanza', 'Espada', 'Hacha', 'Tridente') else 'white', o or Obj('netherite_chestplate'), de)
    texto(-35.5, G + 5.2, .5, [tx('ARMERÍA', 'gold', bold=True), tx('\nClic derecho para coger · al fondo, el taller', 'gray')], 1.3)
    boton(-37, -4, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl'); boton(-37, 4, 'kit/vaciar', 'Vaciar inventario', 'red', 'lava_bucket')

PATRONES = [('sentry', 'Centinela', 'menos daño de proyectiles'), ('dune', 'Duna', 'tus golpes pueden frenar'), ('coast', 'Costa', 'nadas más rápido'), ('wild', 'Salvaje', 'menos daño de mobs'),
            ('ward', 'Guardián', 'explosión sónica al que te pega'), ('eye', 'Ojo', 'ves invisibles, menos ceguera'), ('vex', 'Vex', 'esquivas golpes'), ('tide', 'Marea', 'más oxígeno'), ('snout', 'Hocico', 'más daño a jugadores'),
            ('rib', 'Costilla', 'Wither al que te pega'), ('spire', 'Aguja', 'menos daño de perlas'), ('wayfinder', 'Guía', 'velocidad fuera de combate'), ('shaper', 'Moldeador', 'gastas menos hambre'), ('silence', 'Silencio', 'más daño por la espalda'),
            ('raiser', 'Criador', 'te curas más'), ('host', 'Anfitrión', 'Absorción al matar'), ('flow', 'Flujo', 'menos daño de caída'), ('bolt', 'Rayo', 'chispa con daño extra')]
MATS = [('iron', 'Hierro', 'iron_ingot', 'armadura'), ('copper', 'Cobre', 'copper_ingot', 'ardes menos'), ('gold', 'Oro', 'gold_ingot', 'manzanas más largas'), ('emerald', 'Esmeralda', 'emerald', 'más vida'), ('diamond', 'Diamante', 'diamond', 'se gasta menos'),
        ('lapis', 'Lapislázuli', 'lapis_lazuli', 'minas más rápido'), ('amethyst', 'Amatista', 'amethyst_shard', 'caes de más alto'), ('redstone', 'Redstone', 'redstone', 'velocidad'), ('quartz', 'Cuarzo', 'quartz', 'daño'),
        ('netherite', 'Netherita', 'netherite_ingot', 'golpes seguidos pegan más'), ('resin', 'Resina', 'resin_brick', 'agachado más rápido')]
def taller():
    global ZONA; ZONA = 'taller'
    cx, cz = t.TALLER
    for i, (p, n, de) in enumerate(PATRONES):
        a = math.radians(36 + 288 / 17 * i); boton(cx + round(13.6 * math.cos(a)), cz + round(13.6 * math.sin(a)), f'trim/p{i}', n, 'light_purple', p + '_armor_trim_smithing_template', de, escala=.5)
        f(f'trim/p{i}', f'scoreboard players set @s trim_p {i}', 'function mapa:trim/poner')
        f('trim/leer', f'execute if score @s trim_p matches {i} run data merge storage mapa:trim {{p:"{p}",pn:"{n}"}}')
    for i, (m, n, ic, de) in enumerate(MATS):
        a = math.radians(48 + 264 / 10 * i); boton(cx + round(8.6 * math.cos(a)), cz + round(8.6 * math.sin(a)), f'trim/m{i}', n, 'aqua', ic, de, bloque='polished_deepslate', escala=.5)
        f(f'trim/m{i}', f'scoreboard players set @s trim_m {i}', 'function mapa:trim/poner')
        f('trim/leer', f'execute if score @s trim_m matches {i} run data merge storage mapa:trim {{m:"{m}",mn:"{n}"}}')
    f('trim/poner', 'execute unless score @s trim_p matches 0.. run scoreboard players set @s trim_p 0', 'execute unless score @s trim_m matches 0.. run scoreboard players set @s trim_m 0', 'function mapa:trim/leer', 'function mapa:trim/macro with storage mapa:trim', 'playsound block.smithing_table.use player @s')
    for sl, o in zip(('head', 'chest', 'legs', 'feet'), armadura()):
        f('trim/macro', f'$item replace entity @s armor.{sl} with ' + o.cmd()[:-1] + ',trim={pattern:"$(p)",material:"$(m)"}]')
    f('trim/macro', '$title @s actionbar [{text:"Trim $(pn) de $(mn)",color:"light_purple"},{text:" en las 4 piezas",color:"gray"}]')
    texto(cx + .5, G + 3.2, cz + .5, [tx('Mesa arcana', 'gold', bold=True), tx('\nelige el encantamiento exacto', 'gray')], .7)
    texto(cx + 14.5, G + 5, cz + .5, [tx('TALLER', 'gold', bold=True), tx('\nFuera: dibujo del trim · Dentro: material', 'gray')], 1.1)
    boton(cx + 13, cz + 4, 'xp', '+50 niveles', 'green', 'experience_bottle', 'para la mesa arcana'); boton(cx + 13, cz - 4, 'monedas', '+100 Almas y Esencia', 'gold', 'emerald', 'para probar la tienda')
    f('xp', 'experience add @s 50 levels', 'playsound entity.player.levelup player @s')
    f('monedas', 'puntos dar @s almas 100', 'puntos dar @s esencia 100', actionbar('+100 Almas y +100 Esencia. Abre la tienda en el lobby o con /tienda.', 'gold'), 'playsound entity.experience_orb.pickup player @s')


# ---------------------------------------------------------------- arenas
def caja_sel(c, m=0):
    x0, y0, z0, x1, y1, z1 = c
    return f'x={x0 - m},y={y0 - m},z={z0 - m},dx={x1 - x0 + 2 * m},dy={y1 - y0 + 2 * m},dz={z1 - z0 + 2 * m}'

def arenas():
    global ZONA
    for i, a in t.ARENAS.items():
        ZONA = {1: 'coliseo', 2: 'ruinas', 3: 'infierno'}[i]
        n, (cx, cz) = a['nombre'], a['c']; p = f'arena/{i}/'
        cj = list(a['caja']); cj[4] = G + 48; caja = caja_sel(cj)
        R_, B_ = a['rojo'], a['azul']; z = a['bot_z']
        pad = lambda q: f'x={q[0] - 2},y={G},z={q[1] - 2},dx=4,dy=4,dz=4'
        for x, fn, ti, co, ic, de in ((-10, 'bot1', 'Rival fácil', 'green', 'iron_sword', 'hierro'), (-7, 'bot2', 'Rival normal', 'yellow', 'diamond_sword', 'diamante'), (-4, 'bot3', 'Rival difícil', 'red', 'netherite_sword', 'netherita'),
                                      (0, 'empezar', '¡PELEAR!', 'gold', 'bell', 'rojo contra azul'), (4, 'gradas', 'Ir a las gradas', 'aqua', 'spyglass', 'mirar la pelea'), (7, 'cancelar', 'Terminar ronda', 'gray', 'barrier', 'y limpiar la arena')):
            boton(cx + x, z, p + fn, ti, co, ic, de)
        boton(cx + 10, z, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple'); boton(cx + 13, z, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl')
        texto(a['rojo_pad'][0] + .5, G + 3.6, a['rojo_pad'][1] + .5, [tx('EQUIPO ROJO', 'red', bold=True), tx('\nponte aquí', 'gray')], 1); texto(a['azul_pad'][0] + .5, G + 3.6, a['azul_pad'][1] + .5, [tx('EQUIPO AZUL', 'blue', bold=True), tx('\nponte aquí', 'gray')], 1)
        texto(cx + .5, G + 7.5, z - 1.5, [tx('ARENA ' + n.upper(), 'gold', bold=True)], 2)
        gx, gy, gz = a['gradas']; f(p + 'gradas', f'tp @s {gx + .5} {gy + 1} {gz + .5} 180 25')
        zona_g = (gx + 3, gz)
        boton(*zona_g, 'ir/' + ZONA, 'Bajar', 'yellow', 'ender_pearl', y=gy + 1)
        ocupada = f'execute if score #e{i} mapa matches 1.. run return run ' + actionbar('Ya hay una ronda en curso. Puedes verla desde las gradas.', 'red')
        f(p + 'empezar', ocupada, f'execute unless entity @a[{pad(a["rojo_pad"])}] run return run ' + actionbar('Falta alguien en la plataforma roja.', 'red'),
          f'execute unless entity @a[{pad(a["azul_pad"])}] run return run ' + actionbar('Falta alguien en la azul. Si estás solo, elige un rival.', 'red'),
          f'tag @a[{pad(a["rojo_pad"])}] add a{i}r', f'tag @a[{pad(a["azul_pad"])}] add a{i}b', f'function mapa:{p}comenzar')
        for k in (1, 2, 3):
            f(p + f'bot{k}', ocupada, f'tag @a[{pad(a["rojo_pad"])}] add a{i}r', f'tag @a[{pad(a["azul_pad"])}] add a{i}r', f'tag @s add a{i}r', f'function mapa:{p}comenzar', f'scoreboard players set #nivel mapa {k}',
              f'execute positioned {B_[0] + .5} {B_[1]} {B_[2] + .5} run function mapa:rival/{k}', f'tag @e[tag=mapa_nuevo] add a{i}n', f'execute as @e[tag=mapa_nuevo] run data modify entity @s NoAI set value 1b', 'tag @e[tag=mapa_nuevo] remove mapa_nuevo')
        limpiar = [f'kill @e[type=!player,{caja}]', f'kill @e[tag=a{i}n]', f'place template mapa:arena{i} {a["caja"][0]} {a["caja"][1]} {a["caja"][2]}', f'kill @e[type=item,{caja}]']
        todos = [f'@a[tag=a{i}r]', f'@a[tag=a{i}b]']
        f(p + 'comenzar', *limpiar, f'scoreboard players set #e{i} mapa 1', f'scoreboard players set #t{i} mapa 100', f'tag @a[tag=a{i}r] add a{i}', f'tag @a[tag=a{i}b] add a{i}',
          f'tag @a[tag=a{i}r] remove a{i}b', f'execute as @a[tag=a{i}] run function mapa:arena/preparar',
          f'tp @a[tag=a{i}r] {R_[0] + .5} {R_[1]} {R_[2] + .5} -90 0', f'tp @a[tag=a{i}b] {B_[0] + .5} {B_[1]} {B_[2] + .5} 90 0')
        f('tick', f'execute if score #e{i} mapa matches 1.. run function mapa:{p}tick')
        f(p + 'tick', f'scoreboard players remove #t{i} mapa 1', f'execute if score #e{i} mapa matches 1 run function mapa:{p}cuenta', f'execute if score #e{i} mapa matches 2 run function mapa:{p}pelea', f'execute if score #e{i} mapa matches 3 if score #t{i} mapa matches ..0 run function mapa:{p}fin')
        for eq, q, y in (('r', R_, -90), ('b', B_, 90)):
            f(p + 'cuenta', f'execute as @a[tag=a{i}{eq}] at @s unless entity @s[x={q[0] + .5},y={q[1]},z={q[2] + .5},distance=..1.5] run tp @s {q[0] + .5} {q[1]} {q[2] + .5} {y} 0')
        for s, c in ((3, 'red'), (2, 'gold'), (1, 'yellow')):
            f(p + 'cuenta', f'execute if score #t{i} mapa matches {s * 20} run title @a[tag=a{i}] title {comp(tx(str(s), c, bold=True))}', f'execute if score #t{i} mapa matches {s * 20} as @a[tag=a{i}] at @s run playsound block.note_block.pling master @s ~ ~ ~ 1 1')
        f(p + 'cuenta', f'execute if score #t{i} mapa matches ..0 run function mapa:{p}ya')
        f(p + 'ya', f'scoreboard players set #e{i} mapa 2', f'title @a[tag=a{i}] title {comp(tx("¡PELEA!", "dark_red", bold=True))}', f'execute as @a[tag=a{i}] run function mapa:arena/soltar', f'execute as @e[tag=a{i}n] run data modify entity @s NoAI set value 0b',
          f'execute as @a[tag=a{i}] at @s run playsound entity.ender_dragon.growl master @s ~ ~ ~ 0.4 1.4')
        cj2 = list(cj); m = 3
        f(p + 'pelea', f'execute as @a[tag=a{i}] unless entity @s[{caja_sel(cj2, m)}] run function mapa:arena/salir', f'execute store result score #r mapa if entity @a[tag=a{i}r]', f'execute store result score #b mapa if entity @a[tag=a{i}b]', f'execute store result score #n mapa if entity @e[tag=a{i}n]', 'scoreboard players operation #b mapa += #n mapa',
          f'execute if score #r mapa matches 0 run return run function mapa:{p}gana_b', f'execute if score #b mapa matches 0 run function mapa:{p}gana_r')
        for eq, nom, co in (('r', 'ROJO', 'red'), ('b', 'AZUL', 'blue')):
            f(p + 'gana_' + eq, f'scoreboard players set #e{i} mapa 3', f'scoreboard players set #t{i} mapa 80', f'scoreboard players add @a[tag=a{i}{eq}] victorias 1',
              f'execute as @a[x={cx},y={G},z={cz},distance=..75] run title @s title {comp(tx("GANA EL " + nom, co, bold=True))}' if eq == 'r' else f'execute as @a[x={cx},y={G},z={cz},distance=..75] run title @s title {comp(tx("GANA EL " + nom, co, bold=True))}',
              f'tellraw @a [{comp(tx("✦ ", "dark_red"))},{comp(tx(n + ": gana el equipo " + nom.lower() + " ", co))},{{selector:"@a[tag=a{i}{eq}]",color:"white"}}]',
              f'execute as @a[tag=a{i}{eq}] at @s run summon firework_rocket ~ ~3 ~ {{LifeTime:15,FireworksItem:{{id:"firework_rocket",count:1,components:{{"minecraft:fireworks":{{explosions:[{{shape:"large_ball",colors:[I;{0xCC2222 if eq == "r" else 0x2244CC},16766720]}}]}}}}}}}}')
        f(p + 'fin', f'execute as @a[tag=a{i}] at @s run function mapa:arena/volver_{i}', *limpiar, f'scoreboard players set #e{i} mapa 0')
        f(f'arena/volver_{i}', 'function mapa:arena/quitar', 'function mapa:kit/repetir', 'function mapa:curar', f'function mapa:ir/{ZONA}')
        f(p + 'cancelar', f'execute if score #e{i} mapa matches 0 run return run ' + actionbar('No hay ninguna ronda en curso.', 'gray'), f'function mapa:{p}fin', actionbar('Ronda terminada y arena limpia.', 'yellow'))
        f('segundo', f'execute if score #e{i} mapa matches 0 as @a[tag=a{i}] run function mapa:arena/volver_{i}')
        f('renacer', f'execute if entity @s[tag=a{i}] if score #e{i} mapa matches 2.. run function mapa:{p}gradas')
        f('arena/quitar', *[f'tag @s remove a{i}{e}' for e in ('', 'r', 'b')])
    f('arena/quitar', 'function mapa:arena/soltar', 'gamemode adventure @s[gamemode=survival]')
    f('arena/preparar', 'gamemode survival @s[gamemode=!creative]', 'scoreboard players set @s curso 0', 'execute unless score @s kit matches 0.. run scoreboard players set @s kit 1', 'function mapa:kit/repetir', 'function mapa:curar',
      'effect give @s resistance 6 255 true', 'attribute @s movement_speed modifier add mapa:quieto -1 add_multiplied_total', 'attribute @s jump_strength modifier add mapa:quieto -1 add_multiplied_total', 'title @s times 0 18 4')
    f('arena/soltar', 'attribute @s movement_speed modifier remove mapa:quieto', 'attribute @s jump_strength modifier remove mapa:quieto', 'effect clear @s resistance')
    f('arena/salir', 'function mapa:arena/quitar', actionbar('Saliste de la arena: quedas eliminado.', 'red'))


def rivales():
    """Rival vanilla: un husk que pega y corre como un jugador. Con el mod de practica instalado salen sus bots con combos."""
    niveles = {1: ('Penitente', 'green', 'iron', {}, Obj('iron_sword'), 20, .29, 3), 2: ('Condenado', 'yellow', 'diamond', {'protection': 2}, Obj('diamond_sword', {'sharpness': 3}), 26, .35, 3), 3: ('Verdugo', 'red', 'netherite', P4, Obj('netherite_axe', {'sharpness': 4}), 40, .39, 4)}
    for k, (n, co, mat, en, arma, vida, vel, dano) in niveles.items():
        a = armadura(mat, en)
        f(f'rival/husk{k}', f'summon husk ~ ~ ~ {{Tags:["mapa_nuevo","mapa_rival"],PersistenceRequired:1b,CanPickUpLoot:0b,IsBaby:0b,Rotation:[90f,0f],CustomName:{comp(tx(n, co))},CustomNameVisible:1b,Health:{vida}f,'
          f'attributes:[{{id:"max_health",base:{vida}}},{{id:"movement_speed",base:{vel}}},{{id:"follow_range",base:70}},{{id:"attack_damage",base:{dano}}},{{id:"knockback_resistance",base:0}},{{id:"spawn_reinforcements",base:0}}],'
          f'drop_chances:{{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f}},equipment:{{head:{a[0].nbt()},chest:{a[1].nbt()},legs:{a[2].nbt()},feet:{a[3].nbt()},mainhand:{arma.nbt()},offhand:{Obj("shield").nbt()}}}}}')
        f(f'rival/{k}', 'scoreboard players set #hay mapa 0', f'execute store success score #hay mapa run function mapa:rival/con_practica_{k}', f'execute if score #hay mapa matches 0 run function mapa:rival/husk{k}')
        # Si el mod de practica no esta, esta funcion no carga (comando desconocido) y se usa el husk.
        f(f'rival/con_practica_{k}', f'practica bot espada {k + 1}', 'tag @e[type=zombie,tag=diesirae_bot,tag=!mapa_rival,distance=..200] add mapa_nuevo', 'tag @e[tag=mapa_nuevo] add mapa_rival', 'tp @e[tag=mapa_nuevo] ~ ~ ~ 90 0', 'return 1')


# ---------------------------------------------------------------- munecos
MUN = []
def muneco(x, y, z, yaw, nom, equipo, extra='', desc=''):
    i = len(MUN); MUN.append((x, y, z, yaw))
    eq = ','.join(f'{s}:{o.nbt()}' for s, o in zip(('head', 'chest', 'legs', 'feet'), equipo) if o)
    deco(f'summon mannequin {x} {y} {z} {{Tags:["mapa_deco","z_{ZONA}","mapa_mun","mun_{i}"],hide_description:1b,Rotation:[{yaw}f,0f],Health:1000f,attributes:[{{id:"max_health",base:1000}}]{extra},equipment:{{{eq}}}}}')
    idle = [tx(nom, 'gold', bold=True), tx('\n' + (desc or 'pégame'), 'gray')]
    texto(x, y + 2.5, z, idle, .75, f'mun_t{i}')
    f('mun/casa', f'execute if entity @s[tag=mun_{i}] run tp @s {x} {y} {z} {yaw} 0')
    f('mun/reposo', f'execute if entity @s[tag=mun_{i}] run data modify entity @e[type=text_display,tag=mun_t{i},limit=1] text set value {comp(idle)}')
    f('mun/quien', f'execute if entity @s[tag=mun_{i}] run data modify storage mapa:mun i set value {i}')

def munecos():
    f('tick', 'execute as @e[type=mannequin,tag=mapa_mun] run function mapa:mun/tick')
    f('mun/tick', 'execute store result score @s hp run data get entity @s Health 10', 'scoreboard players add @s quieto 1', 'execute if score @s hp matches ..9999 run function mapa:mun/golpe',
      'execute if score @s quieto matches 30 run function mapa:mun/casa', 'execute if score @s quieto matches 80 run function mapa:mun/reposo', 'execute if score @s quieto matches 80 run scoreboard players set @s combo 0', 'execute if score @s quieto matches 80 run scoreboard players set @s total 0')
    f('mun/golpe', 'data modify entity @s Health set value 1000f', 'scoreboard players set #d mapa 10000', 'scoreboard players operation #d mapa -= @s hp', 'scoreboard players set @s quieto 0', 'scoreboard players add @s combo 1', 'scoreboard players operation @s total += #d mapa', 'scoreboard players operation #c mapa = @s total',
      'execute store result storage mapa:mun n int 1 run scoreboard players get @s combo', 'function mapa:mun/quien',
      *sum(([f'scoreboard players operation #q mapa = #{v} mapa', 'scoreboard players operation #q mapa /= #10 mapa', f'execute store result storage mapa:mun {v} int 1 run scoreboard players get #q mapa', f'scoreboard players operation #q mapa = #{v} mapa', 'scoreboard players operation #q mapa %= #10 mapa', f'execute store result storage mapa:mun {v}d int 1 run scoreboard players get #q mapa'] for v in 'dc'), []),
      'function mapa:mun/texto with storage mapa:mun')
    f('mun/texto', '$data modify entity @e[type=text_display,tag=mun_t$(i),limit=1] text set value [{text:"-$(d).$(dd)",color:"red",bold:true},{text:"  x$(n)",color:"gold"},{text:"\\ntotal $(c).$(cd)",color:"gray"}]',
      '$execute on attacker run title @s[type=player] actionbar [{text:"$(d).$(dd) de daño",color:"red"},{text:"   combo x$(n)   total $(c).$(cd)",color:"gray"}]')


# ---------------------------------------------------------------- entrenamiento, laguna, torre, raideo, tormenta
def entreno():
    global ZONA; ZONA = 'entreno'
    y = G + 1
    for i, (n, e) in enumerate([('Sin armadura', []), ('Hierro', armadura('iron', None)), ('Diamante Prot. IV', armadura('diamond')), ('Netherita Prot. IV', armadura()),
                                ('Netherita + Guardián', armadura(trim={'pattern': 'ward', 'material': 'netherite'}))]):
        muneco(-19.5 + 10 * i - (0 if i < 5 else 0), y, 56.5, 180, n, e)
    for c, z in enumerate((81.5, 88.5, 96.5)):
        for d in ((10, 20, 30) if c < 2 else (15, 25, 38)):
            muneco(-20.5 + d, y, z, 90, f'{d} bloques', armadura('iron', None) if c else [], desc='discos, tridente o lanza')
        texto(-20.5, G + 3.4, z, [tx(f'Carril {c + 1}', 'gold', bold=True), tx('\ntira desde aquí', 'gray')], .8)
    texto(.5, G + 6, 47, [tx('ENTRENAMIENTO', 'gold', bold=True), tx('\nLos muñecos muestran el daño, el combo y el total', 'gray')], 1.3)
    boton(-6, 48, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl'); boton(6, 48, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple')
    for i, (n, co, ic) in enumerate((('Rival fácil', 'green', 'iron_sword'), ('Rival normal', 'yellow', 'diamond_sword'), ('Rival difícil', 'red', 'netherite_sword')), 1):
        boton(-22, 62 + 4 * i, f'entreno/rival{i}', n, co, ic, 'aparece en la arena')
        f(f'entreno/rival{i}', f'execute positioned 8 {y} 70 run function mapa:rival/{i}', 'tag @e[tag=mapa_nuevo] add entreno_n', 'tag @e[tag=mapa_nuevo] remove mapa_nuevo')
    boton(22, 66, 'entreno/oleada', 'Oleada', 'dark_red', 'zombie_head', '5 rivales a la vez'); boton(22, 70, 'entreno/limpiar', 'Quitar rivales', 'gray', 'barrier')
    f('entreno/oleada', *[f'execute positioned {8 + 2 * i} {y} {66 + 2 * i} run function mapa:rival/husk{1 + i // 2}' for i in range(5)], 'tag @e[tag=mapa_nuevo] add entreno_n', 'tag @e[tag=mapa_nuevo] remove mapa_nuevo')
    f('entreno/limpiar', 'kill @e[tag=entreno_n]', 'kill @e[type=zombie,tag=diesirae_bot,x=0,y=65,z=70,distance=..60]')
    boton(5, 98, 'ir/tormenta', 'Ir a la tormenta', 'light_purple', Obj(D('casco_antiradiacion')), 'o sigue el puente')

def curso(c, nom, puntos, radio, inicio, icono, x, z, yb=G + 1):
    """Recorrido cronometrado por puntos de control."""
    f(f'curso/{c}/empezar', f'scoreboard players set @s curso {c}', 'scoreboard players set @s punto 0', 'scoreboard players set @s tc 0', f'tp @s {inicio[0]} {inicio[1]} {inicio[2]} {inicio[3]} -10', actionbar('¡Ya! Sigue las chispas doradas.', 'gold'), 'playsound entity.firework_rocket.launch player @s')
    f('curso/tick', f'execute if score @s curso matches {c} run function mapa:curso/{c}/tick')
    for i, (px, py, pz) in enumerate(puntos):
        f(f'curso/{c}/tick', f'execute if score @s punto matches {i} positioned {px + .5} {py + .5} {pz + .5} run function mapa:curso/{c}/p{i}')
        fin = i == len(puntos) - 1
        f(f'curso/{c}/p{i}', 'execute if score #m5 mapa matches 0 run particle totem_of_undying ~ ~ ~ 0.8 0.8 0.8 0.05 12 force @s', f'execute if entity @s[distance=..{radio}] run function mapa:curso/{"%d/fin" % c if fin else "punto"}')
    f(f'curso/{c}/fin', f'scoreboard players set @s curso 0', 'function mapa:curso/tiempo', f'execute unless score @s mejor{c} matches 1.. run scoreboard players operation @s mejor{c} = @s tc', f'execute if score @s tc < @s mejor{c} run scoreboard players operation @s mejor{c} = @s tc',
      f'execute if score @s tc = @s mejor{c} run ' + decir('¡Es tu mejor marca!', 'yellow'), 'playsound ui.toast.challenge_complete player @s ~ ~ ~ 1 1')
    f(f'curso/{c}/fin', f'data modify storage mapa:tc n set value {json.dumps(nom, ensure_ascii=False)}', 'function mapa:curso/anuncio with storage mapa:tc')
    boton(x, z, f'curso/{c}/empezar', nom, 'gold', icono, f'{len(puntos)} puntos contra reloj', y=yb)

def cursos():
    f('tick', 'execute as @a[scores={curso=1..}] at @s run function mapa:curso/tick')
    f('curso/tick', 'scoreboard players add @s tc 1', 'execute if score @s tc matches 6000.. run scoreboard players set @s curso 0', 'execute if score #m5 mapa matches 0 run function mapa:curso/reloj')
    f('curso/punto', 'scoreboard players add @s punto 1', 'execute at @s run playsound entity.experience_orb.pickup player @s ~ ~ ~ 1 1.3')
    f('curso/tiempo', 'scoreboard players operation #q mapa = @s tc', 'scoreboard players operation #q mapa /= #20 mapa', 'execute store result storage mapa:tc s int 1 run scoreboard players get #q mapa', 'scoreboard players operation #q mapa = @s tc', 'scoreboard players operation #q mapa %= #20 mapa', 'scoreboard players operation #q mapa /= #2 mapa', 'execute store result storage mapa:tc c int 1 run scoreboard players get #q mapa')
    f('curso/reloj', 'function mapa:curso/tiempo', 'function mapa:curso/barra with storage mapa:tc')
    f('curso/barra', '$title @s actionbar [{text:"⏱ $(s).$(c) s",color:"gold"},{text:"   punto ",color:"gray"},{score:{name:"@s",objective:"punto"},color:"white"}]')
    f('curso/anuncio', '$tellraw @a [{text:"✦ ",color:"dark_red"},{selector:"@s",color:"white"},{text:" terminó «$(n)» en $(s).$(c) s",color:"gold"}]')

def laguna():
    global ZONA; ZONA = 'laguna'
    cx, cz = t.LAGUNA; y = G + 1
    curso(1, 'Circuito de aros', t.AROS, 3.4, (cx - 19.5, G + 1, cz - 19.5, -45), TRID, 66, 62)
    boton(62, 66, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl'); boton(60, 70, 'laguna/tridentes', 'Coger tridentes', 'aqua', TRID_A, 'Diluvio y Ancla'); boton(70, 60, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple')
    f('laguna/tridentes', f'give @s {TRID.cmd()}', f'give @s {TRID_A.cmd()}', 'effect give @s water_breathing 600 0 true', actionbar('Riptide en el agua sin espera; con Diluvio también en seco (20 s).', 'aqua'))
    muneco(cx + .5, y, cz + .5, 135, 'Netherita Prot. IV', armadura(), desc='embístelo con Riptide'); muneco(cx - 13.5, y, cz + 10.5, 180, 'Diamante', armadura('diamond', None)); muneco(cx + 13.5, y, cz - 10.5, 90, 'Sin armadura', [])
    texto(65, G + 6, 65, [tx('LAGUNA DEL TRIDENTE', 'aqua', bold=True), tx('\nRiptide, Diluvio y Ancla', 'gray')], 1.3)

def torre():
    global ZONA; ZONA = 'mazo'
    cx, cz = t.MAZO; y = G + 1
    curso(2, 'Circuito de gancho', t.PUNTOS_G, 3.2, (-93.5, y, 75.5, 180), Obj(D('gancho')), -65, 62)
    boton(-61, 66, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl'); boton(-59, 70, 'mazo/armas', 'Coger armas', 'aqua', G_DENS3, 'dos ganchos y viento'); boton(-69, 60, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple')
    f('mazo/armas', f'give @s {G_DENS3.cmd()}', f'give @s {Obj(D("gancho"), {"breach": 4, "unbreaking": 3, D("alcance"): 3, D("retraccion"): 3}).cmd()}', f'give @s {VIENTO.cmd()} 64')
    for i, h in enumerate(t.SALTOS):
        boton(cx + 8, cz - 6 + 4 * i, f'mazo/s{h}', f'Subir a {h} bloques', 'yellow', 'feather'); f(f'mazo/s{h}', f'tp @s {cx + 5.5} {G + h + 1} {cz + .5} -90 40')
        boton(cx - 5, cz + 2, 'mazo/bajar', 'Bajar', 'gray', 'ender_pearl', y=G + h + 1)
    f('mazo/bajar', f'tp @s {cx + 11.5} {y} {cz + .5} 90 0')
    for i, (n, e, x) in enumerate((('Netherita Prot. IV', armadura(), ''), ('Con Antimazo', armadura(), ',active_effects:[{id:"diesirae:antimazo",amplifier:0,duration:-1,show_particles:1b}]'), ('Diamante', armadura('diamond', None), ''), ('Sin armadura', [], ''))):
        muneco(cx + 13.5, y, cz - 8.5 + 6 * i, 90, n, e, x, 'cae encima con el gancho')
    texto(-63, G + 6, 65, [tx('TORRE DEL MAZO', 'gold', bold=True), tx('\nSube, salta y golpea al muñeco', 'gray')], 1.3)

LOOT = [Obj('netherite_ingot', n=4), Obj('diamond', n=32), Obj(D('totem_juicio')), GAP(16), Obj(D('carga_c4'), n=8), Obj('enchanted_golden_apple', n=2)]
def raideo():
    global ZONA; ZONA = 'raideo'
    cx, cz = t.RAID; y = G + 1; X0, Z0 = cx - 14, -14
    dentro = f'x={cx - 13},y={G - 2},z=-13,dx=26,dy=14,dz=26'
    f('raideo/reconstruir', f'execute as @a[{dentro}] run function mapa:ir/raideo', f'kill @e[type=item,x={cx},y={G},z=0,distance=..40]', 'kill @e[tag=raideo_n]', f'place template mapa:base {X0} {G - 2} {Z0}', f'raideos practica {cx} {y} 0',
      *[f'item replace block {cx + a} {y} {b} container.{s} with {o.cmd()} {o.n}' for a, b in ((2, 0), (0, 2), (0, -2)) for s, o in zip((2, 4, 11, 13, 15, 22), LOOT)],
      f'kill @e[type=item,x={cx},y={G},z=0,distance=..40]', 'scoreboard players set #raid mapa 1', 'scoreboard players set #traid mapa 0', 'title @s times 5 30 10', f'title @s title {{text:""}}', f'title @s subtitle {comp(tx("Base reconstruida: ¡a raidear!", "green"))}', 'playsound block.anvil.use player @s ~ ~ ~ 0.7 0.8')
    f('raideo/defensores', 'function mapa:raideo/reconstruir', *[f'execute positioned {cx + a} {y} {b} run function mapa:rival/husk{k}' for a, b, k in ((-9, 0, 2), (9, 0, 2), (0, 9, 1), (0, -9, 1))], 'tag @e[tag=mapa_nuevo] add raideo_n', 'tag @e[tag=mapa_nuevo] remove mapa_nuevo')
    f('segundo', 'execute if score #raid mapa matches 1 run function mapa:raideo/vigilar')
    f('raideo/vigilar', 'scoreboard players add #traid mapa 1', f'execute if loaded {cx} {y} 0 unless block {cx} {y} 0 diesirae:nucleo_base run function mapa:raideo/caida')
    f('raideo/caida', 'scoreboard players set #raid mapa 0', f'execute as @a[x={cx},y={G},z=0,distance=..60] run title @s title {comp(tx("¡BASE RAIDEADA!", "gold", bold=True))}',
      f'tellraw @a[x={cx},y={G},z=0,distance=..60] [{comp(tx("✦ ", "dark_red"))},{comp(tx("Núcleo destruido en ", "gold"))},{{score:{{name:"#traid",objective:"mapa"}}}},{comp(tx(" segundos desde que se reconstruyó la base.", "gold"))}]')
    boton(50, -5, 'kit/elegir_4', 'Kit Raideo', 'green', Obj(D('carga_c4')), 'C4, mando y cohetes'); boton(50, -9, 'raideo/reconstruir', 'Reconstruir base', 'gold', 'bricks', 'repara todo y rellena el botín')
    boton(50, 5, 'raideo/defensores', 'Con defensores', 'red', 'iron_sword', 'reconstruye y pone 4 guardias'); boton(50, 9, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple'); boton(48, 13, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl')
    texto(56.5, G + 5, .5, [tx('BASE PARA RAIDEAR', 'gold', bold=True), tx('\nLlega al núcleo y destrúyelo', 'gray'), tx('\n\nMadera 350 · Piedra 1500 · Metal 3000\nObsidiana 5000 · Núcleo 3000', 'white'), tx('\nC4 400 · Cohete 200 · Pólvora 100', 'yellow')], 1.1)

def tormenta():
    global ZONA; ZONA = 'tormenta'
    boton(-6, 153, 'ir/lobby', 'Volver al lobby', 'yellow', 'ender_pearl'); boton(6, 153, 'tormenta/traje', 'Traje antirradiación', 'gold', Obj(D('casco_antiradiacion')), 'equípatelo y entra'); boton(6, 158, 'tormenta/curar', 'Quitar radiación', 'green', 'milk_bucket'); boton(-6, 158, 'kit/rellenar', 'Curar y rellenar', 'green', 'golden_apple')
    f('tormenta/traje', *[f'item replace entity @s armor.{s} with diesirae:{p}_antiradiacion' for s, p in (('head', 'casco'), ('chest', 'pechera'), ('legs', 'pantalones'), ('feet', 'botas'))], 'playsound item.armor.equip_leather player @s')
    f('tormenta/curar', 'function mapa:curar', actionbar('Radiación curada.', 'green'))
    texto(.5, G + 5, 160, [tx('LA TORMENTA', 'light_purple', bold=True), tx('\nPasada la línea morada hay radiación,\ndaño y engendros', 'gray')], 1.4)


def nucleo():
    f('load', *[f'scoreboard objectives add {o} {c}' for o, c in (('mapa', 'dummy'), ('kit', 'dummy'), ('cd', 'dummy'), ('hp', 'dummy'), ('quieto', 'dummy'), ('combo', 'dummy'), ('total', 'dummy'), ('curso', 'dummy'), ('punto', 'dummy'), ('tc', 'dummy'), ('mejor1', 'dummy'), ('mejor2', 'dummy'), ('trim_p', 'dummy'), ('trim_m', 'dummy'), ('victorias', 'dummy'), ('muertes', 'deathCount'), ('lobby', 'trigger'))],
      *[f'scoreboard players set #{n} mapa {n}' for n in (2, 5, 10, 20)], *[f'execute unless score #e{i} mapa matches 0.. run scoreboard players set #e{i} mapa 0' for i in (1, 2, 3)])
    f('tick', 'scoreboard players add #m5 mapa 1', 'execute if score #m5 mapa matches 5.. run scoreboard players set #m5 mapa 0', 'scoreboard players add #m20 mapa 1', 'execute if score #m20 mapa matches 20.. run function mapa:segundo',
      'scoreboard players remove @a[scores={cd=1..}] cd 1', 'execute as @a[tag=!mapa_visto] at @s run function mapa:bienvenida', 
      'execute as @a[scores={lobby=1..}] at @s run function mapa:pedir_lobby', 'execute as @a[gamemode=!creative,gamemode=!spectator,x=-400,y=-80,z=-400,dx=800,dy=118,dz=800] at @s run function mapa:vacio')
    cx = t.RAID[0]; raid = f'x={cx - 16},y={G - 3},z=-16,dx=32,dy=30,dz=32'
    f('tick', f'execute as @a[gamemode=adventure,{raid}] run gamemode survival @s', f'execute as @a[gamemode=survival,tag=!a1,tag=!a2,tag=!a3] unless entity @s[{raid}] run gamemode adventure @s')
    # Cohetes de asedio: solo rompen dentro de la zona de raideo y de una arena con ronda.
    f('tick', 'execute as @e[type=snowball,tag=diesirae_cohete] at @s run function mapa:cohete')
    f('cohete', f'execute if entity @s[x=60,y={G - 3},z=-22,dx=44,dy=60,dz=44] run return 0', *[f'execute if score #e{i} mapa matches 2 if entity @s[{caja_sel(a["caja"], 1)}] run return 0' for i, a in t.ARENAS.items()], 'kill @s')
    f('segundo', 'scoreboard players set #m20 mapa 0', 'scoreboard players enable @a lobby', f'effect give @a[x=0,y={G},z=0,distance=..36] resistance 3 255 true', f'effect give @a[x=0,y={G},z=0,distance=..36] saturation 3 0 true')
    f('pedir_lobby', 'scoreboard players set @s lobby 0', 'function mapa:arena/quitar', 'function mapa:ir/lobby')
    f('vacio', 'execute if score @s curso matches 1.. run ' + decir('Te caíste: el circuito se reinicia desde su botón.', 'yellow'), 'effect give @s resistance 2 255 true', 'function mapa:arena/quitar', 'function mapa:ir/lobby')
    f('bienvenida', 'tag @s add mapa_visto', 'scoreboard players set @s muertes 0', 'gamemode adventure @s[gamemode=survival]', 'function mapa:ir/lobby', 'title @s times 10 70 20', f'title @s title {comp(tx("DIES IRAE", "dark_red", bold=True))}', f'title @s subtitle {comp(tx("Mapa de práctica", "gold"))}', decir('Clic derecho en un maniquí para coger un kit y ve a una arena. Pulsa «Cómo funciona» para ver la guía.', 'yellow'))
    # Antes que las arenas: si no, el que reaparece cuenta como que se salio.
    F['tick'].insert(0, 'execute as @e[type=player,scores={muertes=1..}] at @s run function mapa:renacer')
    F['renacer'].insert(0, 'scoreboard players set @s muertes 0'); F['renacer'].insert(1, 'scoreboard players set @s curso 0')
    f('renacer', 'function mapa:arena/quitar', 'function mapa:kit/repetir')
    f('clic', 'advancement revoke @s only mapa:clic', 'execute at @s as @e[type=interaction,tag=mapa_b,distance=..9] if data entity @s interaction run function mapa:pulsar with entity @s data')
    f('pulsar', '$execute on target if score @s cd matches 1.. run return run data remove entity @n[type=interaction,tag=mapa_b,nbt={data:{f:"$(f)"}}] interaction', '$execute on target at @s run function mapa:hacer {f:"$(f)"}', 'data remove entity @s interaction')
    F['pulsar'] = ['$execute on target at @s unless score @s cd matches 1.. run function mapa:hacer {f:"$(f)"}', 'data remove entity @s interaction']
    f('hacer', 'scoreboard players set @s cd 6', 'playsound ui.button.click player @s ~ ~ ~ 0.4 1.2', '$function $(f)')


def generar():
    """Llena F, DECO y anade a M los pedestales."""
    viajes(); kits(); lobby(); armeria(); taller(); arenas(); rivales(); entreno(); cursos(); laguna(); torre(); raideo(); tormenta(); munecos(); nucleo()


def escribir(dp):
    shutil.rmtree(dp, ignore_errors=True)
    b = os.path.join(dp, 'data', 'mapa')
    def g(ruta, txt):
        os.makedirs(os.path.dirname(ruta), exist_ok=True); open(ruta, 'w').write(txt)
    g(f'{dp}/pack.mcmeta', json.dumps({'pack': {'description': 'Mapa de práctica Dies Irae', 'min_format': 129, 'max_format': 129}}, ensure_ascii=False))
    for n, l in F.items(): g(f'{b}/function/{n}.mcfunction', '\n'.join(l) + '\n')
    for z, l in DECO.items(): g(f'{b}/function/deco/{z}.mcfunction', '\n'.join([f'kill @e[tag=z_{z}]'] + l) + '\n')
    g(f'{b}/advancement/clic.json', json.dumps({'criteria': {'c': {'trigger': 'minecraft:player_interacted_with_entity'}}, 'rewards': {'function': 'mapa:clic'}}))
    for k in ('load', 'tick'): g(f'{dp}/data/minecraft/tags/function/{k}.json', json.dumps({'values': [f'mapa:{k}']}))
    os.makedirs(f'{b}/structure')
    for i, a in t.ARENAS.items(): M.plantilla(f'{b}/structure/arena{i}.nbt', *a['caja'], aire=True)
    cx = t.RAID[0]; M.plantilla(f'{b}/structure/base.nbt', cx - 14, G - 2, -14, cx + 14, G + 12, 14, aire=True)
