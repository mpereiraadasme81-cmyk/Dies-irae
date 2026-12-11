# Dies Irae - Aldeanos

Cambiar los tradeos de un aldeano sin romper y volver a poner su bloque de trabajo.

- Al abrir el comercio con un aldeano aparece el botón **Cambiar tradeos** encima de la ventana.
- Cada clic genera tradeos nuevos de nivel Novato (por ejemplo, otro libro encantado en un bibliotecario) y la lista se actualiza al momento.
- Regla vanilla: si alguien ya ha comerciado con ese aldeano, sus tradeos están fijos y el botón no hace nada.
- No funciona con comerciantes errantes, desempleados ni tontos.

Hay que instalarlo en el servidor y en el cliente (sin el mod en el servidor el botón no aparece).
Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.3+26.4.

## Configuración (`config/dies-irae-aldeanos.json`)

| Opción | Por defecto | Qué hace |
|---|---|---|
| `activo` | `true` | Apaga el botón sin quitar el mod. |
| `soloSinComerciar` | `true` | `false` = se pueden cambiar siempre (el aldeano vuelve a Novato y pierde su experiencia). |
| `costeObjeto` | `minecraft:emerald` | Objeto que cuesta cada cambio. |
| `costeCantidad` | `0` | Cuántos cuesta cada cambio. `0` = gratis, como vanilla. |
| `esperaTicks` | `10` | Espera mínima entre cambios por jugador (20 = 1 s). |
| `creativoGratis` | `true` | En creativo no se paga. |
