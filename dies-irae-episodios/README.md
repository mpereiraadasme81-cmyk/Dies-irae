# Dies Irae - Episodios

Mod de servidor (Fabric, Minecraft 26.4) que divide la partida en episodios con reglas distintas.
Los jugadores no necesitan instalar nada.

## Episodios por defecto

| Episodio | Duración | PvP | Hardcore | Nether | End | Objetos custom |
|---|---|---|---|---|---|---|
| 1 | 2 h | no | no | sí | no | no |
| 2 | 2 días | sí | sí | sí | sí | no |
| 3 | 2 días | sí | sí | sí | sí | sí |
| 4 | 2 días | sí | sí | sí | sí | sí |

En los episodios 3 y 4 la tormenta (mod `dies-irae-tormenta`) va cerrando el mapa. Cuando se acaban los 2 días
del episodio 4 la partida se queda en el 4 (sin límite). Un episodio con `"habilitado": false` se salta.

Todo se cambia en `config/dies-irae-episodios.json` y se aplica con `/episodio recargar`.
Duraciones: `"2h"`, `"2d"`, `"90m"`, `"1d12h"`; vacío = sin límite.

- **PvP desactivado**: se cancela el daño de jugador a jugador (golpes, flechas, tridentes, TNT de otro...).
- **Hardcore**: quien muere en ese episodio queda de espectador hasta que lo reviva un compañero con el Cáliz de
  resurrección (mod de armas) o un admin con `/episodio revivir <jugador>`.
- **Nether/End cerrados**: los portales no llevan a ningún sitio. Salir de esa dimensión siempre se puede.
- **Objetos custom desactivados**: no se pueden usar ni pegar con objetos cuyo `custom_data` tenga una clave `diesirae_...`
  (Poción Antimazo, Ojo del Juicio, Gancho...).
- El tiempo se guarda en la carpeta del mundo y sigue corriendo con el servidor apagado (`contarTiempoConServidorApagado`).
- Barra de jefe con el episodio y el tiempo restante, avisos en el chat a los 60/10/5/1 minutos y título al cambiar.

## Comandos

`/episodio` (todos) muestra el episodio y sus reglas. Para admins (nivel 2):
`iniciar`, `siguiente`, `ir <n>`, `restante <tiempo>`, `pausar`, `reanudar`, `revivir <jugador>`, `recargar`.

La partida **no empieza sola**: hasta `/episodio iniciar` se aplican las reglas del episodio 1 sin reloj.

## Para otros mods

Sin depender de este jar, con el ObjectShare de Fabric Loader:

```java
Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
boolean activos = !(o instanceof BooleanSupplier s) || s.getAsBoolean();
```

Claves: `dies-irae:items_custom_activos`, `dies-irae:pvp_activo`, `dies-irae:hardcore_activo` (BooleanSupplier),
`dies-irae:episodio` (IntSupplier, 0 = sin empezar), `dies-irae:es_item_custom` (Predicate<ItemStack>),
`dies-irae:caidos` (Supplier<Map<UUID, String>>, muertos en hardcore), `dies-irae:quitar_caido` (Predicate<UUID>).

## Compilar

GitHub Actions (`.github/workflows/episodios.yml`) compila el jar y arranca un servidor de prueba.
El jar se descarga desde la pestaña Actions → ejecución → Artifacts → `dies-irae-episodios`.
