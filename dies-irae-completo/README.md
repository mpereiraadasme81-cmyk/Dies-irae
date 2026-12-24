# Dies Irae completo

**Un solo jar con todos los mods de Dies Irae**: reglas, aldeanos, armas, baneos, config, encantamientos, episodios,
raideos, recetas, sin tradeos, tienda, tormenta y trims.

- Va en la carpeta `mods` del servidor **y** de los jugadores (también en un mundo local), junto con Fabric API.
- **No pongas además los jars sueltos de esos mods**: estarían duplicados y el juego no arranca.
- Por dentro es el jar-in-jar de Fabric: cada mod sigue siendo el mismo, con su config de siempre
  (`config/dies-irae-*.json`) y el menú `/diesirae`. En el menú de mods salen todos bajo "Dies Irae (todos los mods)".
- La práctica (dies-irae-practica) NO va dentro desde la 1.1.0 (lo pidió Martín): sigue en su carpeta como mod
  aparte, por si algún día se monta el servidor de práctica.
- Carry On (port privado de un mod de otra persona) no va dentro: sigue siendo un jar aparte.

## Compilar
`gradle build` en esta carpeta (JDK 25, Gradle 9.8). Compila cada mod con su propio proyecto y deja el jar en
`build/libs/dies-irae-completo-<version>.jar`. En GitHub Actions: workflow `completo`, artefacto `dies-irae-completo`.

Para añadir un mod nuevo, añade su carpeta a la lista `carpetas` de `build.gradle` (y sube el 13 del workflow).
