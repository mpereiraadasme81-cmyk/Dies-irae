# Dies Irae - Encantamientos

Encantamientos custom orientados a PvP. Mod de cliente y servidor (`"environment": "*"`): hay que ponerlo en el servidor y en el perfil de cada jugador.

- Los encantamientos son data-driven: `src/main/resources/data/diesirae/enchantment/*.json` (rareza, nivel máximo, objetos).
- La lógica que no cabe en JSON va en `net.diesirae.encantamientos.efectos`.
- Ajustes en `config/dies-irae-encantamientos.json`.
- Con el mod de Episodios, los encantamientos custom no hacen nada mientras los objetos custom estén desactivados (episodios 1 y 2).

| Encantamiento | Objetos | Niveles | Efecto |
|---|---|---|---|
| Vampirismo | espada, hacha, lanza | I-III | te curas 5 % por nivel del daño que haces a jugadores |
| Desangrado | espada, hacha, lanza | I-III | el jugador golpeado sangra 5 s: toda su curación baja 25 % por nivel y pierde medio corazón cada 2 s |

Vampirismo y Desangrado son incompatibles entre sí (tag `diesirae:exclusive_set/sangre`).

El jar se descarga desde la pestaña Actions del repo (workflow `encantamientos`, artefacto `dies-irae-encantamientos`).
