"""Levanta el terreno en un servidor en marcha (RCON) con un datapack temporal de plantillas. uso: obra.py <carpeta del mundo>"""
import os, shutil, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import terreno, datapack
from rcon import R

T = 48
def main(mundo):
    M = terreno.construir(); datapack.generar()
    dp = os.path.join(mundo, 'datapacks', 'obra')
    shutil.rmtree(dp, ignore_errors=True)
    d = os.path.join(dp, 'data', 'obra', 'structure'); os.makedirs(d)
    open(os.path.join(dp, 'pack.mcmeta'), 'w').write('{"pack":{"description":"obra","min_format":129,"max_format":129}}')
    cubos = {}
    for (x, y, z), b in M.items():
        cubos.setdefault((x // T, z // T), type(M)())[(x, y, z)] = b
    r = R(); r.c('kill @e[type=!player]')
    y0 = min(p[1] for p in M); y1 = max(p[1] for p in M)
    for (a, b), m in cubos.items(): m.plantilla(f'{d}/t_{a + 9}_{b + 9}.nbt', a * T, y0, b * T, a * T + T - 1, y1, b * T + T - 1)
    print(r.c('reload')); time.sleep(3)
    print(r.c('datapack list'))
    malas = 0
    for a, b in cubos:
        x, z = a * T, b * T
        r.c(f'forceload add {x - 1} {z - 1} {x + T} {z + T}')
        for _ in range(200):
            if 'passed' in r.c(f'execute if loaded {x} 64 {z} if loaded {x + T - 1} 64 {z + T - 1} if loaded {x} 64 {z + T - 1} if loaded {x + T - 1} 64 {z}'): break
            time.sleep(.05)
        r.c(f'fill {x} {y0} {z} {x + T - 1} {y0 + 1} {z + T - 1} air')
        s = r.c(f'place template obra:t_{a + 9}_{b + 9} {x} {y0} {z}')
        if 'enerated' not in s and 'Loaded' not in s: malas += 1; print(a, b, s)
    print(len(cubos), 'trozos,', malas, 'fallidos')
    r.c('forceload remove all')
    if '--dejar' not in sys.argv: shutil.rmtree(dp)
    r.c('reload'); time.sleep(2)
    for z in (-144, 48): r.c(f'forceload add -144 {z} 143 {z + 191}')
    time.sleep(4)
    for c in PREPARAR: 
        s = r.c(c)
        if any(k in s for k in ('nknown', 'ncorrect', 'rror', 'nvalid')): print('!!', c, s)
    for z in datapack.DECO: print(z, r.c(f'function mapa:deco/{z}'))
    print(r.c('execute positioned 50 65 0 run function mapa:raideo/reconstruir'))
    time.sleep(2)
    print('entidades', r.c('execute if entity @e[tag=mapa_deco]'))
    r.c('scoreboard players set #raid mapa 0'); r.c('forceload remove all'); print(r.c('save-all flush'))

PREPARAR = ['gamerule ' + g for g in ('keep_inventory true', 'immediate_respawn true', 'respawn_radius 0', 'advance_time false', 'advance_weather false', 'spawn_mobs false', 'spawn_monsters false', 'spawn_phantoms false', 'spawn_patrols false',
    'spawn_wandering_traders false', 'mob_griefing false', 'raids false', 'show_advancement_messages false', 'mob_drops false', 'block_drops false', 'fire_spread_radius_around_player 0', 'random_tick_speed 0', 'command_block_output false', 'send_command_feedback true')] + [
    'difficulty normal', 'time set 6000', 'weather clear', 'setworldspawn 0 65 23 180 0', 'function mapa:load']

if __name__ == '__main__': main(sys.argv[1])
