package net.diesirae.encantamientos.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Se guarda en config/dies-irae-encantamientos.json. Cada encantamiento tiene su seccion.
 * Rareza, nivel maximo y en que objetos va se cambian en el JSON del encantamiento (datapack).
 */
public class EncantamientosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-encantamientos.json");

    /** false = activos desde el dia 1. true = apagados mientras Episodios desactive los objetos custom (ep. 1 y 2). */
    public boolean bloquearConEpisodios = false;

    public Vampirismo vampirismo = new Vampirismo();
    public Desangrado desangrado = new Desangrado();
    public Escarcha escarcha = new Escarcha();
    public Iman iman = new Iman();
    public Mesa mesa = new Mesa();
    public Ancla ancla = new Ancla();
    public Diluvio diluvio = new Diluvio();
    public Jabalina jabalina = new Jabalina();
    public Sangria sangria = new Sangria();

    /** Jabalina (lanza): shift + clic derecho lanza la lanza como un tridente; vuelve sola a tu mano. */
    public static class Jabalina {
        public boolean activado = true;
        /** Segundos desde que la lanzas hasta que vuelve sola (este clavada, en el suelo o donde sea). */
        public int segundosVuelta = 5;
        /** Velocidad del lanzamiento en bloques por tick (el tridente va a 2.5). */
        public double velocidad = 2.5;
        /** Dano del impacto = (1 + dano de ataque de la lanza) x este valor; luego se suma Afilado y demas. */
        public double multiplicadorDano = 2.0;
        /** Shift + clic izquierdo mientras la lanza esta lanzada: te teletransportas a ella y vuelve a tu mano. */
        public boolean teletransporte = true;
    }

    /** Sangria (lanza): cada golpe deja una marca; con 3 marcas explotan. */
    public static class Sangria {
        public boolean activado = true;
        /** Marcas necesarias para que explote. */
        public int marcas = 3;
        /** Dano de la explosion por nivel (2 = un corazon). */
        public double danoPorNivel = 4.0;
        /** Segundos sin recibir un golpe con Sangria tras los que se pierden las marcas. */
        public int segundosMarcas = 8;
        /** true = solo marca a jugadores. */
        public boolean soloContraJugadores = false;
    }

    /** Ancla (tridente): al golpear, el objetivo queda Anclado unos segundos. */
    public static class Ancla {
        public boolean activado = true;
        /** Segundos que dura el efecto Anclado (cada golpe lo reinicia). */
        public int segundos = 4;
        /** Sin Riptide mientras esta anclado. */
        public boolean bloquearRiptide = true;
        /** Sin perlas de ender (las del tag diesirae:bloqueado_por_ancla, incluida la perla infinita). */
        public boolean bloquearPerlas = true;
        /** Sin planear con elitros (si va volando, cae). */
        public boolean bloquearElitros = true;
        /** true = solo ancla a jugadores. */
        public boolean soloContraJugadores = false;
    }

    /** Diluvio (tridente, de tesoro): Riptide funciona fuera del agua y sin lluvia. */
    public static class Diluvio {
        public boolean activado = true;
        /** Segundos de enfriamiento tras usar Riptide en seco. En agua o lluvia no gasta ni espera enfriamiento. */
        public int segundosRecarga = 20;
    }

    /** Mesa arcana (bloque propio, se craftea con una estrella del Nether): eliges encantamiento y nivel exactos. */
    public static class Mesa {
        /** Niveles de experiencia que cuesta cada encantamiento, sea del nivel que sea (Martin, 2026-12-13: 1). */
        public int nivelesPorEncantamiento = 1;
        /** Lapislazuli por encantamiento. 0 = no pide lapislazuli. */
        public int lapisPorEncantamiento = 0;
        /** Permite encantar libros (sirve para combinar en el yunque). */
        public boolean encantarLibros = true;
        /**
         * true = ofrece TODOS los encantamientos (tambien Reparacion, Paso helado, Velocidad de alma... que la mesa
         * vanilla no da). false = solo los de la mesa vanilla. Las maldiciones nunca salen. (Martin, 2026-12-13: true)
         */
        public boolean todosLosEncantamientos = true;
    }

    public static class Escarcha {
        public boolean activado = true;
        /** Segundos de lentitud por nivel (nivel III = 6 s). La lentitud es de nivel igual al del encantamiento. */
        public int segundosPorNivel = 2;
    }

    public static class Iman {
        public boolean activado = true;
        /** Fuerza con la que tira al golpeado hacia quien lanzo el disco, por nivel. */
        public double fuerzaPorNivel = 0.6;
    }

    public static class Desangrado {
        public boolean activado = true;
        /** Segundos que sangra el objetivo tras cada golpe (cada golpe reinicia el contador). */
        public int segundos = 5;
        /** Cuanto se reduce TODA su curacion (comida, regeneracion, manzanas, Vampirismo) por nivel. 0.25 = 25 %; nivel III = 75 %. */
        public double reduccionCuracionPorNivel = 0.25;
        /** Dano que hace el sangrado cada `cadaSegundos` (1 = medio corazon). 0 = sin dano, solo anticuracion. */
        public double danoSangrado = 1.0;
        public int cadaSegundos = 2;
        /** true = solo sangran los jugadores. */
        public boolean soloContraJugadores = true;
    }

    public static class Vampirismo {
        public boolean activado = true;
        /**
         * Parte del dano hecho que te curas (0.25 = 25 %). Nivel unico. Antes era porcentajeCuracion = 0.5; se renombro
         * al nerfearlo a la mitad para que las configs ya guardadas no se queden con el 50 %.
         */
        public double parteCurada = 0.25;
        /** Muestra encima de la hotbar la vida robada en cada golpe. */
        public boolean mostrarIndicador = true;
        /** true = solo cura al pegar a jugadores. */
        public boolean soloContraJugadores = true;
    }

    public static EncantamientosConfig load() {
        EncantamientosConfig cfg = new EncantamientosConfig();
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                EncantamientosConfig leido = GSON.fromJson(r, EncantamientosConfig.class);
                if (leido != null) cfg = leido;
            } catch (Exception e) {
                DiesIraeEncantamientos.LOGGER.error("No se pudo leer {}, uso valores por defecto", PATH, e);
            }
        }
        if (cfg.vampirismo == null) cfg.vampirismo = new Vampirismo();
        if (cfg.desangrado == null) cfg.desangrado = new Desangrado();
        if (cfg.escarcha == null) cfg.escarcha = new Escarcha();
        if (cfg.iman == null) cfg.iman = new Iman();
        if (cfg.mesa == null) cfg.mesa = new Mesa();
        if (cfg.ancla == null) cfg.ancla = new Ancla();
        if (cfg.diluvio == null) cfg.diluvio = new Diluvio();
        if (cfg.jabalina == null) cfg.jabalina = new Jabalina();
        if (cfg.sangria == null) cfg.sangria = new Sangria();
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) { GSON.toJson(cfg, w); }
        } catch (IOException e) {
            DiesIraeEncantamientos.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
        return cfg;
    }
}
