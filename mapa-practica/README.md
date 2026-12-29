# Mapa de práctica de PvP

Mundo hecho con código para practicar con todo lo del mod completo (1.7.0 o posterior) en Minecraft 26.4.
No necesita `dies-irae-practica`. Si ese mod está instalado, los rivales de las arenas son sus bots.

## Jugar

- Un jugador: descomprimir el zip en `saves`.
- Servidor: poner la carpeta como `world` (o cambiar `level-name`), con el mismo jar en servidor y clientes.
- `/trigger lobby` devuelve al lobby desde cualquier sitio.

## Zonas

| Zona | Qué hay |
|---|---|
| Lobby | 4 kits: Espada, Mazo, Dies Irae y Raideo |
| Coliseo, Ruinas, Infierno | Rondas entre jugadores, o contra un rival de 3 niveles. La arena se restaura sola |
| Armería y taller | Los objetos del mod, trims, mesa arcana, yunque y Almas |
| Base | Base con núcleo para raidear, defensores, cronómetro y botón para rehacerla |
| Entrenamiento | Maniquíes que muestran el daño, puntería, rivales y oleadas |
| Laguna y torre | Circuitos cronometrados de tridente y gancho, y caídas para el mazo |
| Borde | Tormenta a partir de 180 bloques del centro |

## Archivos

- `voxel.py`: bloques, plantillas NBT y ruido.
- `terreno.py`: las construcciones.
- `datapack.py`: kits, botones, rondas, maniquíes, circuitos y decoración.
- `obra.py` y `rcon.py`: colocan todo en un servidor en marcha.
- `construir.sh`: rehace el mundo desde cero. Necesita un servidor Fabric de pruebas con el jar completo y RCON activado.

El mundo usa el bioma `diesirae:mapa_practica`, que está en `dies-irae-episodios`: un bioma propio dentro de un
datapack haría salir el aviso de "ajustes experimentales" al abrirlo.
