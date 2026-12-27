# Dies Irae - Raideos

Sistema de raideos inspirado en Rust y ARK. Va en el **servidor y en el cliente** (tiene bloque y objetos propios).

- **Núcleo de base** (tablones, hierro y un cofre): protege 16 bloques alrededor. El dueño, su clan y los autorizados
  construyen normal; el resto no puede romper ni poner bloques, ni abrir puertas, trampillas, portones, botones o palancas,
  ni usar cubos o fuego. Los cofres sí se abren si logran entrar. Clic derecho en el núcleo: info, o autorizarte si no lo
  estás (quien llega al núcleo se queda con la base, como en Rust). Agachado + clic: borra las autorizaciones extra.
- **Vida de bloques**: madera 350, piedra 1500, metal 3000, blindado (obsidiana, netherita) 5000, núcleo 3000.
  Con C4: madera 1, piedra 4, metal 8, blindado 13, núcleo 8.
  Se ven las grietas y, al golpear, la vida que queda. Se regeneran tras 10 minutos sin daño.
- **Explosivos**: C4 estilo ARK (400): se pega con clic derecho, hace falta tener un **mando de C4** en el inventario y
  explota cuando aprietas el mando (detona todos tus C4 a menos de 64 bloques). Carga de pólvora (100, 6 s, 20% de fallo),
  cohete de asedio (200, se dispara con clic derecho). Los bloques de alrededor reciben 50% (y 25% a 2 bloques con el C4).
  La TNT vanilla hace 30; creepers, camas, ghasts, etc. no hacen nada a las bases.
- **Alarma** al clan cuando les raidean o alguien se autoriza en su núcleo. Si destruyen el núcleo, la base queda libre.
- **Protección offline (ARK)**: si toda la base lleva 15 min desconectada, recibe solo el 10% del daño.
- **Registro de propiedad (Tribe Log de ARK)**: tecla **K** o `/registro`. Cada clan (o jugador sin clan) tiene el suyo, con
  el día y la hora del mundo: ataques, bloques y núcleo destruidos (quién y de qué clan), autorizaciones, lo que se construye
  y se demuele en la base, quién abre tus cofres y qué se lleva, muertes y entradas o salidas del clan, animales domados o
  muertos. Pestañas, buscador y, al pasar el ratón, coordenadas y fecha real. Al entrar avisa de lo que pasó sin ti.
  Tras caer el núcleo se sigue apuntando esa zona 60 minutos. Se guarda en `<mundo>/dies-irae-registro/`.
  Admins: `/registro ver <jugador>`. Opciones en la sección `registro` de la config.
- Los explosivos solo funcionan con el PvP activo (mod de episodios).

Todo se cambia en `config/dies-irae-raideos.json` o en el menú `/diesirae`.
Pruebas: `DIESIRAE_AUDIT=1 gradle runServer` (servidor) y `gradle runClientGameTest` (cliente con capturas).
