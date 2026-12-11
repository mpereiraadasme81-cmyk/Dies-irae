# Dies Irae - Tormenta

Mod de servidor (Fabric, Minecraft 26.4): una tormenta que hace de borde del mapa, al estilo battle royale.
Los jugadores no necesitan instalar nada (todo lo visual va por paquetes vanilla).

- **Zona segura**: un círculo (centro + radio). Fuera de él está la tormenta. Se puede entrar, pero:
  - **Daño** cada segundo que ignora la armadura (1 = medio corazón, +1 por cada 100 bloques que te metes; máx. 6).
  - **Radiación**: infinita mientras estás dentro y dura **5 minutos** después de salir. Mientras dura: Hambre II
    y toda la curación a la mitad (comida, regeneración, manzanas, pociones). La leche no la quita. Barra verde
    con el tiempo que queda. Morir la quita. Se guarda aunque te desconectes.
  - **Engendros**: alrededor de quien está en la tormenta salen mobs reforzados (x3 vida, x2 daño, +20% velocidad,
    resistencia al empuje, casco de netherita que no sueltan). Máx. 4 por jugador. Desaparecen si no hay nadie cerca.
  - **Visual**: quien está dentro ve lluvia, cielo de tormenta, ceniza y truenos (solo él). Cerca del borde se ve un
    muro de partículas moradas.
- Solo en el Overworld por defecto (`dimensiones`).

## Con el mod de episodios

Lee el episodio actual de `dies-irae-episodios` (sin depender de su jar). Por defecto:

| Episodio | Tormenta |
|---|---|
| 1 y 2 | no hay |
| 3 | aparece con radio 10000 y se cierra poco a poco hasta 3000 en 2 días (3500 por día) |
| 4 | sigue cerrándose desde donde esté hasta 100 en 2 días |

Para usarlo, en `config/dies-irae-episodios.json` pon `"habilitado": true` (y su `duracion`) en los episodios 3 y 4,
y ajusta el `cierre` de cada uno en `config/dies-irae-tormenta.json` para que coincida con lo que dura el episodio.
Cada episodio puede tener varias `oleadas` (`espera` quieta + `cierre`) si se quiere cerrar a tramos.

Sin el mod de episodios, la tormenta solo se maneja con comandos.

## Comandos

`/tormenta` (todos): radio, hacia dónde se mueve, a cuánto estás del borde y tu radiación. Para admins (nivel 2):

- `activar [radio]`, `desactivar`
- `radio <bloques> [tiempo]`: cierra o abre hasta ese radio, al momento o en `30m`, `2h`, `1d`...
- `centro <x> <z>`
- `episodio <n>`: aplica el plan de ese episodio de la config
- `pausar`, `reanudar`, `curar <jugador>`, `recargar`

## Config

`config/dies-irae-tormenta.json`, se aplica con `/tormenta recargar`: centro, radios, plan por episodio, daño,
radiación (duración, curación, efectos), engendros (tipos, probabilidad, multiplicadores, casco) y efectos visuales.

## Para otros mods

ObjectShare: `dies-irae:tormenta_radio` (DoubleSupplier, -1 = sin tormenta), `dies-irae:en_tormenta` y
`dies-irae:irradiado` (Predicate<Entity>).

Lee `dies-irae:proteccion_radiacion` (ToDoubleFunction<Entity>, 0-1) si otro mod la publica, p. ej. el traje
antirradiación de dies-irae-armas: el daño de la tormenta se multiplica por (1 - protección) y con 1 no te irradias
(la radiación que ya tenías sigue bajando).

## Compilar

GitHub Actions (`.github/workflows/tormenta.yml`) compila el jar y arranca un servidor de prueba.
El jar se descarga desde Actions → ejecución → Artifacts → `dies-irae-tormenta`.
