# Dies Irae - Armas

Armas custom para el servidor Dies Irae (Minecraft 26.3, Fabric). **Hay que instalarlo en el servidor y en el cliente de cada jugador** (junto con Fabric API), porque añade objetos y entidades nuevos.

## Gancho

- Pega como un mazo: daño extra por caída, golpe aplastante y encantamientos de mazo (Densidad, Brecha, Carga de viento) además de Irrompibilidad y Reparación. La poción Antimazo del mod de reglas también le afecta.
- **Clic derecho**: lanza las cadenas en línea recta (30 bloques). Si se clavan en un bloque, te arrastran hacia él.
- **Clic derecho otra vez o agacharse**: las suelta. Al soltarlas el gancho entra en cooldown 2 s.
- Mientras las cadenas tiran no acumulas caída; al soltarlas sí, así que puedes subir con el gancho y caer encima de alguien para el golpe aplastante.
- Cada vez que se clavan gasta 1 de durabilidad (500 en total, se repara con lingotes de hierro).

Receta (mesa de crafteo):

```
 . G .      G = gancho de cuerda
 C N C      N = núcleo denso (heavy core)
 . C .      C = cadena de hierro
```

`/give @s diesirae:gancho` para probarlo.

Todo se ajusta en `config/dies-irae-armas.json` (alcance, fuerza del tirón, cooldown, durabilidad...).

## Compilar

Igual que el mod de reglas: GitHub Actions (workflow `armas`) compila el jar, arranca un servidor de prueba y deja el jar en *Artifacts* → `dies-irae-armas`.
