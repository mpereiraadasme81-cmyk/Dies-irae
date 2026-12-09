# Dies Irae - AFK

Mod de Fabric solo para el servidor (Minecraft 26.3). Añade `/afk`: te vuelves inmortal mientras estás quieto.

## Cómo funciona
- `/afk` → tienes que quedarte **5 s quieto** (sin moverte, sin recibir daño). Después eres inmortal.
- **No se puede usar** si estás en combate (marca de 15 s del mod de reglas), si hay un **enemigo a 50 bloques o menos** (jugador de otro clan o sin clan, en la misma dimensión, en supervivencia/aventura), dentro de la tormenta, en el aire, montado, planeando o en lava. Si pasa algo de eso durante los 5 s, se cancela.
- **Mientras estás AFK**: no recibes daño de jugadores, mobs, caídas, fuego, hambre ni efectos; nadie te puede empujar ni tirar (vuelves a tu sitio). La tormenta, el vacío y `/kill` sí te afectan.
- **Sales del AFK** al pulsar cualquier tecla de movimiento (andar o saltar; correr y agacharte no cuentan, porque con "alternar" en las opciones el cliente las manda siempre), al pegar, usar un objeto, abrir un cofre o romper/poner bloques (esa acción no se hace), o con `/afk` otra vez. Al salir hay **30 s** de espera para volver a usarlo.
- Se avisa en el chat cuando alguien entra o sale del AFK. Al desconectarte se pierde.

## Config (`config/dies-irae-afk.json`, `/afk recargar`)
`radioEnemigos` (50), `segundosPreparacion` (5), `segundosEsperaEntreUsos` (30), `minutosMaximos` (0 = sin límite), `prohibidoEnTormenta`, `danosQueAtraviesan` (ids de tipos de daño), `congelarPosicion`, `anunciar`, `activado`.

## Otros mods
Lee por ObjectShare `dies-irae:en_combate` y `dies-irae:son_aliados` (mod de reglas) y `dies-irae:en_tormenta` (tormenta). Sin ellos funciona igual: nadie cuenta como aliado y no hay combate ni tormenta. Expone `dies-irae:afk` (`Predicate<Entity>`).

## Descargar
Pestaña *Actions* → workflow **afk** → artefacto `dies-irae-afk`.
