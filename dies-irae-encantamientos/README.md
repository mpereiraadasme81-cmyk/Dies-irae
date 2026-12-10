# Dies Irae - Encantamientos

Encantamientos custom orientados a PvP. Mod de cliente y servidor (`"environment": "*"`): hay que ponerlo en el servidor y en el perfil de cada jugador.

- Los encantamientos son data-driven: `src/main/resources/data/diesirae/enchantment/*.json` (rareza, nivel máximo, objetos).
- La lógica que no cabe en JSON va en `net.diesirae.encantamientos.efectos`.
- Ajustes en `config/dies-irae-encantamientos.json`.
- Activos desde el día 1, también en los episodios 1 y 2 (`bloquearConEpisodios: true` en la config los apaga mientras Episodios desactive los objetos custom). Los discos y el gancho siguen bloqueados en esos episodios por ser objetos custom.

| Encantamiento | Objetos | Niveles | Efecto |
|---|---|---|---|
| Vampirismo | espada, hacha, lanza | I-III | te curas 5 % por nivel del daño que haces a jugadores |
| Desangrado | espada, hacha, lanza | I-III | el jugador golpeado sangra 5 s: toda su curación baja 25 % por nivel y pierde medio corazón cada 2 s |
| Escarcha | discos | I-III | lentitud al golpeado, 2 s por nivel |
| Imán | discos | I-II | tira al golpeado hacia quien lanzó el disco |
| Abanico | discos | I | lanza 2 discos copia extra (lógica en el mod de armas) |
| Rebote | discos | I-III | 1 golpe extra por nivel a cada objetivo (lógica en el mod de armas); incompatible con Abanico |
| Alcance | gancho | I-III | la cadena llega más lejos (lógica en el mod de armas) |
| Retracción | gancho | I-III | menos espera entre lanzamientos (lógica en el mod de armas) |
| Doble cadena | gancho | I | segunda cadena mientras vas colgado (lógica en el mod de armas) |

Discos: también aceptan Afilado, Aspecto ígneo, Irrompibilidad y Reparación. Gancho: Densidad, Brecha, Carga de viento, Irrompibilidad y Reparación.

Vampirismo y Desangrado son incompatibles entre sí (tag `diesirae:exclusive_set/sangre`).

El jar se descarga desde la pestaña Actions del repo (workflow `encantamientos`, artefacto `dies-irae-encantamientos`).
