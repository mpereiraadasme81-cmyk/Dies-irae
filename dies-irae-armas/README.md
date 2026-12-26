# Dies Irae - Armas

Armas, objetos y pociones custom para el servidor Dies Irae (Minecraft 26.4, Fabric). **Hay que instalarlo en el servidor y en el cliente de cada jugador** (junto con Fabric API), porque añade objetos y entidades nuevos.

## Gancho

- Pega como un mazo: daño extra por caída, golpe aplastante y encantamientos de mazo (Densidad, Brecha, Carga de viento) además de Irrompibilidad y Reparación. La poción Antimazo del mod de reglas también le afecta.
- **Clic derecho**: lanza las cadenas en línea recta (30 bloques). Si tocan un bloque se clavan; si llegan al final se quedan flotando. Esperan 3 s al segundo clic y luego se recogen solas.
- **Segundo clic derecho**: la cadena se para donde esté (aunque sea en el aire) y te arrastra hacia ella.
- **Si la cadena toca a un jugador (o mob)**: lo engancha y lo arrastra hacia ti hasta tenerlo delante. Agacharte o otro clic lo suelta.
- **El enganchado puede cortar la cadena** dando un golpe (clic izquierdo, aunque sea al aire) con un arma con filo en la mano principal: espada, hacha, lanza o la propia hoz. Gasta 1 de durabilidad del arma y el dueño del gancho se queda con el cooldown (config `cortarConArmaConFilo`, `durabilidadAlCortar`).
- **Encantamientos del gancho** (vienen del mod dies-irae-encantamientos; sin ese mod no hacen nada): **Alcance** I-III (+8 bloques de cadena por nivel), **Retracción** I-III (-25 % de cooldown por nivel) y **Doble cadena**: mientras la primera cadena tira de ti, clic derecho lanza una segunda; al clavarse, la primera se suelta y el tirón sigue hacia la nueva sin parar (para encadenar balanceos). Con la segunda en el aire otro clic suelta todo; agacharse también. El cooldown solo empieza cuando no queda ninguna cadena.
- **Agacharse o clic derecho durante el tirón**: las suelta. Al soltarlas el gancho entra en cooldown 2 s.
- Mientras las cadenas tiran no acumulas caída; al soltarlas sí, así que puedes subir con el gancho y caer encima de alguien para el golpe aplastante.
- Cada tirón gasta 1 de durabilidad (500 en total, se repara con lingotes de hierro).

Receta (mesa de crafteo):

```
 . G .      G = gancho de cuerda
 C N C      N = núcleo denso (heavy core)
 . C .      C = cadena de hierro
```

`/give @s diesirae:gancho` para probarlo.

## Bolsa de armadura

- Guarda un juego de armadura completo (casco, pechera, pantalones, botas; también vale un élitro en el hueco de la pechera).
- **Clic derecho con la bolsa en la mano**: cambia al instante la armadura que llevas puesta por la guardada. Con la bolsa vacía, te quita la armadura y la guarda.
- **En el inventario**: clic derecho con una pieza en el cursor sobre la bolsa la mete en su hueco; clic derecho con el cursor vacío saca una pieza.
- Las piezas con Maldición de ligamiento no se quitan. El contenido se ve en la descripción de la bolsa.
- Receta (sin forma): saco (bundle) + soporte para armaduras. `/give @s diesirae:bolsa_armadura`.

## Perla infinita

- Se lanza igual que una perla de ender (mismo tiro, mismo teletransporte y mismo daño al caer), pero no se gasta. Es dorada y tiene el brillo de encantado.
- Cooldown de 1 s, como la vanilla.
- Receta: 8 perlas de ender alrededor de una estrella del Nether. `/give @s diesirae:perla_infinita`.

## Traje antirradiación

- 4 piezas (casco, pechera, pantalones, botas), amarillas tipo traje de protección. Defensa algo mayor que el cuero: no es para pelear.
- Cada pieza puesta quita un 25 % del daño de la tormenta. Con el traje completo no te irradias ni te hace daño la tormenta.
- Dentro de la tormenta cada pieza pierde 1 de durabilidad por segundo (el casco dura ~3,5 min, la pechera ~5 min). Se repara con cuero.
- Receta (sin forma): la pieza de cuero correspondiente + un bloque de cobre.
- Necesita el mod de tormenta con el enganche `dies-irae:proteccion_radiacion`.

## Poción antimazo

- Efecto propio **Antimazo** (con icono): mientras dura, el mazo y el gancho no suman su daño extra por caída contra ti. Modo `total` en la config: el golpe aplastante no hace nada.
- Destilado: poción de caída lenta + vara de breeze = antimazo (3:00); caída lenta larga + vara = antimazo (8:00). Se puede hacer arrojadiza/persistente como cualquier poción.
- La leche lo quita y se pierde al morir, como cualquier efecto.

## Ojo del Juicio

- Llévalo en cualquier hueco del inventario: arriba a la izquierda sale un panel con la vida, absorción, armadura, equipo (sin durabilidad) y efectos del jugador al que miras (32 bloques). Si no miras a nadie, sigue mostrando a tu último rival unos segundos. Los de tu clan salen en verde.
- Receta: catalejo al centro, ojo de ender arriba, diamantes a los lados y abajo.

## Discos arrojadizos

Versión propia del arma anunciada por Mojang para la primera drop de 2027 (texturas y código nuestros, imitando el anuncio: anillo plano tipo chakram que vuela horizontal girando).
- Cobre, hierro, oro, diamante y netherita (4 / 5 / 4 / 6 / 7 de daño; durabilidad 180 / 250 / 60 / 1000 / 1500).
- **Clic derecho** (cualquier mano): sale de la mano volando recto, atraviesa a todos los enemigos, rebota en los bloques (hasta 3 veces) y vuelve solo a tu mano golpeando otra vez de vuelta. Se lo atrapa al tocarlo. Con el encantamiento Abanico (mod de encantamientos) salen 2 discos extra a ±15° que no vuelven.
- **Encantamiento Rebote** (I-III, del mod de encantamientos): cuando el disco le pega a alguien rebota en él, se separa un poco y vuelve a pegarle, 1 golpe extra por nivel (Rebote III = 4 golpes al mismo objetivo). Cada golpe extra ignora la invulnerabilidad tras el golpe anterior y gasta 1 de durabilidad. Luego el disco sigue su camino.
- Cada golpe gasta 1 de durabilidad. Acepta Filo, Irrompibilidad y Reparación. Si mueres o te desconectas, el disco cae al suelo.
- Receta: 4 del material en rombo (arriba, abajo, izquierda, derecha). Netherita: mejora en la mesa de herrería desde el de diamante.

## Brújula del explorador

- **Clic derecho**: abre un menú con las estructuras que existen en la dimensión donde estás (aldeas, ciudades antiguas, cámaras de desafío, fortalezas, bastiones, ciudades del End...). También salen las de otros mods o datapacks.
- **Clic** en una: la aguja apunta a la más cercana. **Clic derecho** en una: busca otra que esa brújula no haya encontrado ya.
- Con la brújula en la mano se ve la distancia y, en las estructuras subterráneas o del Nether, cuánto hay que subir o bajar.
- Busca hasta 10 000 bloques, repartiendo el trabajo entre ticks para no congelar el servidor (`/locate` lo hace todo de golpe). No sale del borde del mundo.
- 30 búsquedas; al gastarse no se rompe, se repara con amatista en un yunque. Espera de 60 s. Si no encuentra nada no gasta.
- Se bloquea en los episodios sin objetos custom, como el resto.
- Receta: brújula al centro, catalejo arriba, ojos de ender a los lados, mapa vacío abajo, amatista en las esquinas. `/give @s diesirae:brujula_explorador`.
- Config: sección `brujulaExplorador` (`estructurasBloqueadas` quita estructuras del menú).

## Cáliz de resurrección

- Revive a un jugador que murió en hardcore (episodios hardcore o mundo hardcore vanilla) y quedó de espectador.
- **Clic derecho**: abre la lista de caídos, primero los de tu clan. Al elegir uno hay que quedarse quieto 5 s con el cáliz en la mano. Moverse, recibir daño, soltarlo o entrar en combate lo corta, pero el cáliz no se gasta.
- El revivido aparece donde estás, con media vida, 5 s de protección y 60 s de Debilidad. No recupera sus cosas. Si está desconectado, vuelve ahí mismo cuando entre.
- Se bloquea en los episodios sin objetos custom, como el resto.
- Receta: tótem de la inmortalidad al centro, estrella del Nether arriba, bloques de oro a los lados y abajo, diamantes en las esquinas. `/give @s diesirae:caliz_resurreccion`.
- Config: sección `resurreccion`.

Todo se ajusta en `config/dies-irae-armas.json` (alcance, fuerza del tirón, cooldown, durabilidad...).

## Compilar

Igual que el mod de reglas: GitHub Actions (workflow `armas`) compila el jar, arranca un servidor de prueba y deja el jar en *Artifacts* → `dies-irae-armas`.
