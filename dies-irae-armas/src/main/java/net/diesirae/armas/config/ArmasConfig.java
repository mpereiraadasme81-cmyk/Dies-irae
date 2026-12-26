package net.diesirae.armas.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.armas.DiesIraeArmas;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Se guarda en config/dies-irae-armas.json. Cada arma tiene su propia seccion. */
public class ArmasConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-armas.json");

    public Gancho gancho = new Gancho();
    public BolsaArmadura bolsaArmadura = new BolsaArmadura();
    public PerlaInfinita perlaInfinita = new PerlaInfinita();
    public Antiradiacion antiradiacion = new Antiradiacion();
    public Antimazo antimazo = new Antimazo();
    public Disco disco = new Disco();
    public Estandarte estandarte = new Estandarte();
    public BrujulaAuxilio brujulaAuxilio = new BrujulaAuxilio();
    public BrujulaExplorador brujulaExplorador = new BrujulaExplorador();
    public ManzanaCabeza manzanaCabeza = new ManzanaCabeza();

    public Resurreccion resurreccion = new Resurreccion();

    /** Caliz de resurreccion: revive a un jugador muerto en hardcore. */
    public static class Resurreccion {
        /** Si se desactiva, el caliz no hace nada. */
        public boolean activado = true;
        /** Segundos quieto y sin recibir dano, tras elegir a quien revivir. */
        public double segundosCanalizar = 5.0;
        /** true = solo se puede revivir a gente de tu clan. */
        public boolean soloMiClan = false;
        /** No se puede usar con la marca de combate PvP (mod de reglas). */
        public boolean bloquearEnCombate = true;
        /** Avisar en el chat a todo el servidor de quien ha revivido a quien. */
        public boolean anunciar = true;
        /** Parte de la vida con la que vuelve (1.0 = entera, 0.5 = la mitad). */
        public double vidaAlVolver = 0.5;
        /** Segundos de inmunidad a casi todo el dano (Resistencia V) al volver. */
        public double segundosProteccion = 5.0;
        /** Segundos de Debilidad al volver. 0 = sin Debilidad. */
        public double segundosDebilidad = 60.0;
    }

    /** Manzana de cabeza dorada: pensada para ultra late game con regeneracion natural activa. */
    public static class ManzanaCabeza {
        /** Si se desactiva, se come como comida normal sin efectos extra. */
        public boolean activado = true;
        /** Segundos que tarda en comerse (la manzana dorada vanilla tarda 1.6). */
        public double segundosComer = 1.0;
        /** Vida que cura AL INSTANTE al terminar de comerla (2 = 1 corazon). */
        public double curacionInstantanea = 8.0;
        /** Llena la saturacion al maximo: con la regeneracion natural activa eso cura muy rapido durante unos segundos. */
        public boolean llenarSaturacion = true;
        /** Quita los efectos negativos (veneno, wither, debilidad, lentitud...). */
        public boolean quitarEfectosNegativos = true;
        /** Segundos de espera entre manzanas (se ve en la barra como cualquier cooldown vanilla). 0 = sin espera. */
        public double segundosCooldown = 30.0;
        /** No puedes comerte la manzana hecha con tu propia cabeza. */
        public boolean bloquearPropiaCabeza = true;
        /** Efectos al comerla (id del efecto, nivel desde 1, segundos). */
        public java.util.List<Estandarte.Efecto> efectos = new java.util.ArrayList<>(java.util.List.of(
            new Estandarte.Efecto("minecraft:absorption", 4, 120),
            new Estandarte.Efecto("minecraft:regeneration", 3, 5),
            new Estandarte.Efecto("minecraft:resistance", 1, 6)));
    }

    public static class BrujulaAuxilio {
        /** Si se desactiva, la brujula no teletransporta. */
        public boolean activado = true;
        /** Segundos manteniendo clic derecho antes del teletransporte (se cancela si entras en combate). */
        public double segundosCanalizar = 3.0;
        /** Segundos de espera tras teletransportarte. */
        public double segundosCooldown = 90.0;
        /** Solo puedes ir a aliados de tu misma dimension. */
        public boolean mismaDimension = true;
        /** Distancia maxima en bloques al aliado (0 = sin limite). */
        public double distanciaMaxima = 0.0;
        /** Durabilidad que gasta cada teletransporte. */
        public int durabilidadPorUso = 1;
    }

    /** Brujula del explorador: busca la estructura mas cercana y apunta a ella. */
    public static class BrujulaExplorador {
        /** Si se desactiva, la brujula no busca (la aguja sigue apuntando a lo ultimo que encontro). */
        public boolean activado = true;
        /** Hasta cuantos bloques de distancia busca. */
        public double radioMaximo = 10000.0;
        /** Segundos de espera tras encontrar algo. Si no encuentra nada, 10 como mucho. */
        public double segundosCooldown = 60.0;
        /** Durabilidad que gasta cada busqueda con exito (30 en total, se repara con amatista). 0 = no gasta. */
        public int durabilidadPorUso = 1;
        /** Milisegundos de cada tick (50 ms) que puede usar el servidor para buscar, entre todos los jugadores. Mas = mas rapido, pero puede dar lag. */
        public double milisegundosPorTick = 8.0;
        /** Si la busqueda tarda mas que esto, se queda con lo mejor que haya encontrado. */
        public double segundosMaximos = 30.0;
        /** Estructuras que no salen en el menu, por id: "ancient_city", "village" (todas las aldeas), "village_plains", "otromod:torre"... */
        public java.util.List<String> estructurasBloqueadas = new java.util.ArrayList<>();
    }

    public static class Estandarte {
        /** Si se desactiva, el estandarte se puede llevar pero no da buffos. */
        public boolean activado = true;
        /** Ocupa las dos manos: con el estandarte en la mano principal la secundaria se vacia al inventario. */
        public boolean dosManos = true;
        /** Segundos manteniendo clic derecho para alzarlo. */
        public double segundosAlzar = 1.0;
        /** Bloques alrededor del portador en los que llegan los buffos. */
        public double radio = 12.0;
        /** El portador tambien recibe los buffos. */
        public boolean incluirPortador = true;
        /** Segundos de espera tras alzarlo. */
        public double segundosCooldown = 60.0;
        /** Al alzarlo suena el Dies irae con la trompeta del bloque musical (como un cuerno). */
        public boolean musica = true;
        /** Volumen del cuerno (1.0 = normal; mas alto se oye desde mas lejos). */
        public double volumen = 3.0;
        /** Ticks por silaba de la melodia (20 = 1 s). */
        public int ticksPorSilaba = 6;
        /** Durabilidad que gasta cada vez que se alza. */
        public int durabilidadPorUso = 1;
        /** Buffos para los aliados (id del efecto, nivel desde 1, segundos). */
        public java.util.List<Efecto> efectos = new java.util.ArrayList<>(java.util.List.of(
            new Efecto("minecraft:strength", 1, 15),
            new Efecto("minecraft:resistance", 1, 15),
            new Efecto("minecraft:speed", 1, 15),
            new Efecto("minecraft:regeneration", 1, 8)));

        public static class Efecto {
            public String id;
            public int nivel = 1;
            public double segundos = 10;

            public Efecto() {}

            public Efecto(String id, int nivel, double segundos) {
                this.id = id;
                this.nivel = nivel;
                this.segundos = segundos;
            }
        }
    }

    public static class Disco {
        public boolean activado = true;
        /** Bloques por tick que vuela (20 ticks = 1 s). */
        public double velocidad = 1.4;
        /** Bloques que se aleja antes de volver. */
        public double alcance = 18.0;
        /** Ticks maximos de ida antes de volver. */
        public int ticksIda = 20;
        /** Rebotes en bloques antes de volver. */
        public int rebotesMaximos = 3;
    }
    public OjoDelJuicio ojoDelJuicio = new OjoDelJuicio();
    public Totems totems = new Totems();

    public static class Totems {
        /** false = sin reglas: cualquier totem (normal o del juicio) salva de cualquier muerte, como en vanilla. */
        public boolean activado = true;
        /** Segundos tras un golpe de otro jugador en los que cualquier muerte (lava, caida, vacio...) cuenta como PvP. 0 = solo el golpe directo. */
        public int segundosCombate = 10;
    }

    public static class Antimazo {
        /** Efecto Antimazo. Si se desactiva, las pociones se pueden hacer y beber pero no hacen nada. */
        public boolean activado = true;
        /** "bonus" = quita el dano extra por caida del mazo (pega como arma normal). "total" = el golpe aplastante no hace dano. */
        public String modo = "bonus";
        /** Solo en modo "bonus": parte del bonus que quita (1.0 = todo, 0.5 = la mitad). */
        public double reduccion = 1.0;
    }

    public static class OjoDelJuicio {
        /** Llevar el Ojo del Juicio en el inventario muestra las stats del jugador al que miras. */
        public boolean activado = true;
        /** Bloques de alcance. */
        public double alcance = 32.0;
        /** Si no miras a nadie, segundos que se sigue mostrando a tu ultimo rival PvP. */
        public int segundosRecordarRival = 10;
        /** false = no muestra jugadores invisibles (la pocion de invisibilidad sigue sirviendo). */
        public boolean verInvisibles = false;
        public boolean mostrarEfectos = true;
        public int maxEfectos = 6;
    }

    public static class Antiradiacion {
        /** Si se desactiva, el traje es solo una armadura normal (no protege de la tormenta). */
        public boolean activado = true;
        /** Dentro de la tormenta, cada pieza pierde 1 de durabilidad cada estos ticks (20 = 1 s). */
        public int ticksPorPuntoDurabilidad = 20;
    }

    public static class PerlaInfinita {
        public boolean activado = true;
        /** Segundos de espera entre lanzamientos (la perla vanilla tiene 1 s). */
        public double segundosCooldown = 1.0;
    }

    public static class BolsaArmadura {
        /** Si se desactiva, la bolsa guarda piezas pero el clic derecho no cambia la armadura. */
        public boolean activado = true;
        /** Segundos de espera entre cambios de armadura. 0 = sin espera. */
        public double segundosCooldown = 0.0;
    }

    public static class Gancho {
        /** Si se desactiva, el gancho sigue pegando como un mazo pero las cadenas no salen. */
        public boolean activado = true;
        /** Bloques que alcanzan las cadenas. */
        public double alcance = 30.0;
        /** Bloques por tick que vuela la cadena al lanzarla (20 ticks = 1 s). */
        public double velocidadCadena = 2.5;
        /** Bloques por tick a los que te arrastran las cadenas (1.0 = 20 bloques/s). */
        public double fuerzaTiron = 1.6;
        /** Empujon extra hacia arriba al empezar el tiron, para despegar del suelo. */
        public double impulsoVertical = 0.35;
        /** Ticks maximos que tiran las cadenas antes de soltarse solas (20 = 1 s). */
        public int ticksMaximos = 30;
        /** Ticks que la cadena espera clavada o flotando al segundo clic antes de recogerse sola (20 = 1 s). */
        public int ticksEsperaMaxima = 60;
        /** Si la cadena toca a un jugador lo engancha y lo arrastra hacia ti. */
        public boolean engancharJugadores = true;
        /** Tambien engancha mobs (solo si engancharJugadores esta activo). */
        public boolean engancharMobs = true;
        /** Bloques por tick a los que arrastras al enganchado. */
        public double fuerzaArrastre = 1.3;
        /** Se suelta al enganchado cuando esta a esta distancia de ti. */
        public double distanciaSoltarEnganchado = 2.5;
        /** El enganchado puede cortar la cadena dando un golpe (clic izquierdo) con un arma con filo (espada, hacha...). */
        public boolean cortarConArmaConFilo = true;
        /** Durabilidad que gasta el arma con la que se corta la cadena. */
        public int durabilidadAlCortar = 1;
        /** Se sueltan al llegar a esta distancia del punto de enganche. */
        public double distanciaSoltar = 2.0;
        /** Segundos de espera tras soltar las cadenas (se ve en la barra como cualquier cooldown vanilla). */
        public double segundosCooldown = 2.0;
        /** Durabilidad que gasta cada tiron (segundo clic). 0 = no gasta. */
        public int durabilidadPorUso = 1;
        /** Mientras tiran las cadenas no acumulas caida (no te matas si te enganchas cayendo). */
        public boolean anularCaidaAlTirar = true;
    }

    public static ArmasConfig load() {
        ArmasConfig config = new ArmasConfig();
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                ArmasConfig leido = GSON.fromJson(reader, ArmasConfig.class);
                if (leido != null) config = leido;
            } catch (Exception e) {
                DiesIraeArmas.LOGGER.error("No se pudo leer {}, se usan valores por defecto", PATH, e);
            }
        }
        if (config.gancho == null) config.gancho = new Gancho();
        if (config.bolsaArmadura == null) config.bolsaArmadura = new BolsaArmadura();
        if (config.perlaInfinita == null) config.perlaInfinita = new PerlaInfinita();
        if (config.antiradiacion == null) config.antiradiacion = new Antiradiacion();
        if (config.antimazo == null) config.antimazo = new Antimazo();
        if (config.disco == null) config.disco = new Disco();
        if (config.estandarte == null) config.estandarte = new Estandarte();
        if (config.brujulaAuxilio == null) config.brujulaAuxilio = new BrujulaAuxilio();
        if (config.brujulaExplorador == null) config.brujulaExplorador = new BrujulaExplorador();
        if (config.resurreccion == null) config.resurreccion = new Resurreccion();
        if (config.manzanaCabeza == null) config.manzanaCabeza = new ManzanaCabeza();
        if (config.ojoDelJuicio == null) config.ojoDelJuicio = new OjoDelJuicio();
        if (config.totems == null) config.totems = new Totems();
        config.save();
        return config;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            DiesIraeArmas.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
