# Dies Irae - Reglas

Mod de Fabric de **cliente y servidor** (como dies-irae-armas): se pone en la carpeta `mods` del servidor y de los jugadores, y también funciona en un mundo local (por ejemplo con Essential). La parte visual va en `cliente/` (entrypoint `client`); las reglas en sí corren en el servidor o en el mundo local.

- Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.3+26.4, Loom 1.19, Java 25
- Configuracion: `config/dies-irae-reglas.json`

## Qué hace
- **Anti combat log**: un golpe PvP te deja 15 s en combate; si te desconectas, mueres.
- **Modo PvP con glowing**: los jugadores en combate brillan, pero **solo los ven brillar los que también están en combate** (el resto los ve normales). Cada uno ve en **rojo** a los enemigos y en **verde** a los de su clan (también se colorea el nombre). Es por paquetes: no hace falta mod en el cliente.
- **Clanes**: la etiqueta del clan sale delante del nombre (`[Clan] Nombre`) encima de la cabeza, en el tabulador y en el chat (`mostrarEtiqueta` en la sección `clanes`). `/clan crear <nombre>`, `/clan invitar <jugador>`, `/clan aceptar`, `/clan salir`, `/clan expulsar <jugador>`, `/clan disolver`, `/clan info`. Se guardan en `dies-irae-clanes.json`, dentro de la carpeta del mundo.

- **Cabeza al morir**: donde muere un jugador aparece una valla de ladrillo del Nether con su cabeza encima. Busca un hueco libre cerca (nunca reemplaza cofres ni bloques, ni la pone en lava o en el vacío); si no hay sitio, la cabeza cae al suelo. Por defecto solo en muertes PvP (también si te tiran al vacío o a la lava tras pegarte, o si haces combat log); con `"soloPvp": false` en la sección `cabezaAlMorir` pasa en cualquier muerte.

- **Cartel "Dies irae" al morir**: cuando muere un jugador, todos los conectados ven en grande **Dies irae** (rojo oscuro) con `<jugador> ha caído` debajo (`... a manos de <asesino>` si lo mató otro jugador), y suena el comienzo del canto gregoriano *Dies irae* tocado con el piano del juego y un bajo. Solo paquetes vanilla: no hace falta mod en el cliente. Sección `cartelMuerte`: textos, colores, duración, `soloPvp`, `musica`, `volumen`, `ticksPorSilaba`.

- **/afk** (antes era el mod aparte dies-irae-afk): `/afk` → tienes que quedarte **5 s quieto** y después eres inmortal.
  - No se puede usar en combate, con un **enemigo a 50 bloques o menos** (de otro clan o sin clan), dentro de la tormenta, en el aire, montado, planeando o en lava.
  - Mientras estás AFK no recibes daño (salvo la tormenta, el vacío y `/kill`) y nadie te puede mover. Sales al moverte, pegar, usar algo o romper/poner bloques (esa acción no se hace), o con `/afk` otra vez. Luego hay **30 s** de espera.
  - Config: sección `afk` de `config/dies-irae-reglas.json`; `/afk recargar` (admins) vuelve a leer la config. Expone `dies-irae:afk` por ObjectShare para otros mods.

## Descargar el jar
Cada push compila el mod en GitHub Actions: abre la pestaña *Actions*, entra en la última ejecución y descarga el artefacto `dies-irae-reglas`.

## Compilar en local
1. Instala JDK 25.
2. Genera el wrapper una vez: `gradle wrapper --gradle-version 9.6.0`
3. `./gradlew build` -> el jar queda en `build/libs/`.
4. Copia el jar junto con Fabric API a la carpeta `mods/` del servidor.
