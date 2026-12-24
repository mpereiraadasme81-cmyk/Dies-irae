# Dies Irae - Recetas

Los admins (op nivel 2) cambian los crafteos desde el juego. Basta con instalarlo en el servidor (va dentro del jar
`dies-irae-completo`).

- `/recetas editar <receta>`: abre un cofre que hace de mesa de crafteo con la receta actual. Pones objetos con el
  cursor (se copian, no se gastan), clic sin nada vacía el hueco, el resultado se ajusta con clic izquierdo/derecho.
  Botones: con forma / sin forma, Guardar, Restaurar la original, Desactivar, Cancelar. Si la receta no existe, se crea
  nueva con ese nombre (por ejemplo `diesirae:mi_receta`).
- `/recetas desactivar <receta>`: nadie la puede craftear (pasa a pedir 9 barreras; borrarla del todo rompe el /reload
  porque los logros de Minecraft apuntan a las recetas).
- `/recetas restaurar <receta>`: vuelve a la original (o borra la receta nueva).
- `/recetas lista`: lo que han cambiado los admins.

Solo se editan recetas de mesa de crafteo (con o sin forma). Las de pociones, herrería o tintes se pueden desactivar o
restaurar, pero no editar. Si un hueco aceptaba varios objetos (por ejemplo cualquier tablón), se mantiene así mientras
no lo cambies por otro objeto.

Los cambios se guardan en un datapack del mundo: `world/datapacks/dies-irae-recetas/data/<namespace>/recipe/<nombre>.json`.
Se aplican al momento (hace un `/reload`) y se pueden copiar a otro servidor o editar a mano.
