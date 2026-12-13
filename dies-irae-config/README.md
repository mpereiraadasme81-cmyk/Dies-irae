# Dies Irae - Configuración

Menú in-game para cambiar la configuración de todos los mods Dies Irae sin tocar archivos ni reiniciar.

- **Abrir:** `/diesirae` (solo admins / op) o una tecla que puedes asignar en *Opciones → Controles → Dies Irae*.
- **Instalar:** en el servidor **y** en el cliente (como los otros mods con pantalla).
- A la izquierda los mods instalados; a la derecha sus opciones. Pasa el ratón por encima de una opción para ver qué hace.
  - Sí/No para interruptores, cajas para números y textos, listas separadas por comas.
  - Secciones (▶) que se abren y cierran. En listas como los episodios: **+** añade, **▲** sube, **⧉** duplica, **✕** quita.
  - Lo que está mal escrito sale en rojo y no se guarda.
- **Guardar y aplicar:** el servidor comprueba los valores, guarda una copia `config/<archivo>.json.bak`, escribe el archivo
  y recarga el mod en caliente. Si algo falla, deja la config como estaba y lo dice arriba.

Mods que salen (si están instalados): reglas/AFK, armas y tótems, tormenta, episodios, encantamientos (y mesa),
aldeanos, sin tradeos y tienda (los artículos de la tienda se siguen editando con `/tienda editar`).

Un mod nuevo puede salir en el menú añadiendo a su `fabric.mod.json`:

```json
"custom": { "diesirae:config": {
  "archivo": "dies-irae-nuevo.json", "nombre": "Nuevo", "clase": "net.diesirae.nuevo.NuevoConfig",
  "recargar": ["net.diesirae.nuevo.DiesIraeNuevo#config=net.diesirae.nuevo.NuevoConfig#load"]
} }
```

Los textos de ayuda (`src/main/resources/diesirae-config/ayuda.json`) salen de los comentarios de cada config.
