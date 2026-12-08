# Dies Irae - Reglas

Mod de Fabric para el servidor (solo servidor) con las reglas del survival hardcore PvP Dies Irae.

- Minecraft 26.3, Fabric Loader 0.19.5, Loom 1.17, Java 25
- Configuracion: `config/dies-irae-reglas.json`

## Descargar el jar
Cada push compila el mod en GitHub Actions: abre la pestaña *Actions*, entra en la última ejecución y descarga el artefacto `dies-irae-reglas`.

## Compilar en local
1. Instala JDK 25.
2. Genera el wrapper una vez: `gradle wrapper --gradle-version 9.6.0`
3. `./gradlew build` -> el jar queda en `build/libs/`.
4. Copia el jar junto con Fabric API a la carpeta `mods/` del servidor.
