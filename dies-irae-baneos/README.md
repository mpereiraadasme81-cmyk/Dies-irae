# Dies Irae - Baneos

Banea los **ender crystals** y las **anclas de reaparición**:

- No se pueden poner (sale un aviso en la barra de acción).
- Las anclas que ya existan no se cargan con piedra luminosa, no guardan el punto de reaparición y no explotan. Se pueden romper normal.
- Sus recetas desaparecen del crafteo y del libro de recetas.

Basta con instalarlo en el servidor (o en el mundo local). Minecraft 26.4, Fabric API.
Se puede configurar desde el menú `/diesirae` si está el mod de config.

`config/dies-irae-baneos.json`:

| Opción | Por defecto | Qué hace |
|---|---|---|
| `banearCristalesDelEnd` | `true` | `false` = los ender crystals funcionan normal |
| `banearAnclasDeReaparicion` | `true` | `false` = las anclas funcionan normal |
| `permitirRevivirDragon` | `false` | `true` = vuelve la receta del cristal y solo se pueden poner sobre la bedrock del portal de salida del End, para revivir al dragón |
| `creativoIgnoraBaneo` | `false` | `true` = en creativo sí se pueden poner |
| `mensajeCristal` / `mensajeAncla` | avisos en español | Texto del aviso (vacío = sin aviso) |

Si editas el archivo a mano con el servidor encendido, usa `/reload` para aplicar los cambios de recetas.
