# Dies Irae - Reglas

Mod de Fabric. Va en el servidor; también carga en un mundo de un jugador si se pone en la carpeta mods del cliente con las reglas del survival hardcore PvP Dies Irae.

- Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3, Loom 1.17, Java 25
- Configuracion: `config/dies-irae-reglas.json`

## Qué hace
- **Anti combat log**: un golpe PvP te deja 15 s en combate; si te desconectas, mueres.
- **Modo PvP con glowing**: los jugadores en combate brillan. Cada uno ve en **rojo** a los enemigos y en **verde** a los de su clan (también se colorea el nombre). Es por paquetes: no hace falta mod en el cliente.
- **Clanes**: `/clan crear <nombre>`, `/clan invitar <jugador>`, `/clan aceptar`, `/clan salir`, `/clan expulsar <jugador>`, `/clan disolver`, `/clan info`. Se guardan en `dies-irae-clanes.json`, dentro de la carpeta del mundo.

- **Cabeza al morir**: donde muere un jugador aparece una valla de ladrillo del Nether con su cabeza encima. Busca un hueco libre cerca (nunca reemplaza cofres ni bloques, ni la pone en lava o en el vacío); si no hay sitio, la cabeza cae al suelo. Por defecto solo en muertes PvP (también si te tiran al vacío o a la lava tras pegarte, o si haces combat log); con `"soloPvp": false` en la sección `cabezaAlMorir` pasa en cualquier muerte.

- **Pociones extra** (pociones vanilla con nombre y descripción: no hace falta mod en el cliente):
  - **Poción antimazo**: mientras dura, el mazo no suma el daño extra por caída (ni Densidad) contra quien la bebió; pega como un arma normal. Se destila con **poción de caída lenta + vara de breeze** (3:00) o **caída lenta larga + vara de breeze** (8:00). El tiempo restante se ve en una barra arriba. Se pierde al morir o al beber leche; el tiempo no corre desconectado, pero se pierde si se reinicia el servidor. Sección `antimazo` de la config: `reduccion` (1.0 = todo el bonus) y `"modo": "total"` para que el golpe aplastante no haga daño.
  - Para añadir otra: receta en `src/main/resources/data/diesirae/recipe/` con su id en `custom_data.diesirae_pocion`, y su efecto en `pociones/`.

- **Ojo del Juicio**: catalejo especial que se craftea con **catalejo en el centro, ojo de ender arriba y 3 diamantes** (izquierda, derecha y abajo). Mientras lo lleves en cualquier hueco del inventario ves las stats del jugador al que miras (32 bloques, no atraviesa paredes ni muestra invisibles). Si no miras a nadie, sigue mostrando a tu último rival PvP 10 s. Sección `ojoDelJuicio` de la config.
  - **Con el mod de cliente `dies-irae-hud`**: panel arriba a la izquierda con nombre (rojo enemigo, verde de tu clan), distancia, barra de vida y absorción, armadura y dureza, su equipo (sin durabilidad), y sus efectos con nivel y tiempo restante.
  - **Sin el mod**: una barra de jefe que solo ves tú, con vida, armadura, tótem y efectos.

## Mod de cliente (dies-irae-hud)
Va en la carpeta `mods/` de cada jugador, junto con Fabric API. Es opcional: sin él se puede entrar al servidor igual. El jar `dies-irae-hud-*.jar` sale en el mismo artefacto de Actions.

## Descargar el jar
Cada push compila el mod en GitHub Actions: abre la pestaña *Actions*, entra en la última ejecución y descarga el artefacto `dies-irae-reglas`.

## Compilar en local
1. Instala JDK 25.
2. Genera el wrapper una vez: `gradle wrapper --gradle-version 9.6.0`
3. `./gradlew build` -> el jar queda en `build/libs/`.
4. Copia el jar junto con Fabric API a la carpeta `mods/` del servidor.
