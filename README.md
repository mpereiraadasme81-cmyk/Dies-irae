# Dies Irae - Reglas

Mod de Fabric para el servidor (solo servidor) con las reglas del survival hardcore PvP Dies Irae.

- Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3, Loom 1.17, Java 25
- Configuracion: `config/dies-irae-reglas.json`

## Qué hace
- **Anti combat log**: un golpe PvP te deja 15 s en combate; si te desconectas, mueres.
- **Modo PvP con glowing**: los jugadores en combate brillan. Cada uno ve en **rojo** a los enemigos y en **verde** a los de su clan (también se colorea el nombre). Es por paquetes: no hace falta mod en el cliente.
- **Clanes**: `/clan crear <nombre>`, `/clan invitar <jugador>`, `/clan aceptar`, `/clan salir`, `/clan expulsar <jugador>`, `/clan disolver`, `/clan info`. Se guardan en `dies-irae-clanes.json`, dentro de la carpeta del mundo.

- **Cabeza al morir**: donde muere un jugador aparece una valla de ladrillo del Nether con su cabeza encima. Busca un hueco libre cerca (nunca reemplaza cofres ni bloques, ni la pone en lava o en el vacío); si no hay sitio, la cabeza cae al suelo. Por defecto solo en muertes PvP (también si te tiran al vacío o a la lava tras pegarte, o si haces combat log); con `"soloPvp": false` en la sección `cabezaAlMorir` pasa en cualquier muerte.

- **Encantamientos extra** (data-driven, se ven en clientes vanilla sin mods):
  - **Antimazo I-III** (pechera): reduce el daño extra por caída del mazo (y de Densidad) contra quien lo lleve: I quita un tercio, II dos tercios y III lo anula, y el mazo pega como un arma normal. Incompatible con Protección y sus variantes. Sale en la mesa de encantamientos, libros de aldeano y botín. Sección `antimazo` de la config: `reduccionPorNivel` cambia cuánto quita cada nivel y `"modo": "total"` hace que el golpe aplastante no haga daño con cualquier nivel.
  - Para añadir otro: JSON en `src/main/resources/data/diesirae/enchantment/`, su id en las tags de `data/minecraft/tags/enchantment/` y, si necesita un efecto propio, su clase en `encantamientos/`.

## Descargar el jar
Cada push compila el mod en GitHub Actions: abre la pestaña *Actions*, entra en la última ejecución y descarga el artefacto `dies-irae-reglas`.

## Compilar en local
1. Instala JDK 25.
2. Genera el wrapper una vez: `gradle wrapper --gradle-version 9.6.0`
3. `./gradlew build` -> el jar queda en `build/libs/`.
4. Copia el jar junto con Fabric API a la carpeta `mods/` del servidor.
