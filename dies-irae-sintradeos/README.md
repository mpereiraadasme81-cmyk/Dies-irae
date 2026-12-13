# Dies Irae - Sin tradeos

Los aldeanos no comercian: al hacer clic derecho no se abre la pantalla de comercio y sale un aviso en la barra de acción.
Poner nombre con etiqueta y atar con rienda siguen funcionando. El comerciante errante sigue comerciando salvo que se active en el config.

Basta con instalarlo en el servidor (o en el mundo local). Minecraft 26.4, Fabric API.

`config/dies-irae-sintradeos.json`:

| Opción | Por defecto | Qué hace |
|---|---|---|
| `activo` | `true` | `false` = los aldeanos comercian normal |
| `bloquearComercianteErrante` | `false` | `true` = el comerciante errante tampoco comercia |
| `creativoPuedeComerciar` | `false` | `true` = en creativo sí se puede comerciar |
| `mensaje` | `Los aldeanos no comercian en Dies Irae.` | Aviso al intentarlo (vacío = sin aviso) |
