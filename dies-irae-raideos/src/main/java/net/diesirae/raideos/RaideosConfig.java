package net.diesirae.raideos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/dies-irae-raideos.json (se lee al arrancar el servidor/mundo y desde el menu /diesirae). */
public class RaideosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-raideos.json");

    /** No tocar: sirve para actualizar valores por defecto entre versiones del mod. */
    public int versionConfig = 0;
    private static final int VERSION = 2;

    /** Radio (en bloques, horizontal y vertical) que protege cada nucleo de base. */
    public int radioNucleo = 16;
    /** Cuantos nucleos puede tener puestos a la vez cada jugador (0 = sin limite). */
    public int maxNucleosPorJugador = 2;
    /** Los jugadores en creativo ignoran las protecciones de las bases (para admins). */
    public boolean creativoIgnoraProteccion = true;
    /** Los que no son de la base no pueden abrir puertas, trampillas, portones, botones ni palancas. */
    public boolean protegerPuertas = true;
    /** Los bloques destruidos por explosivos sueltan su objeto (en Rust no sueltan nada). Los cofres siempre sueltan lo de dentro. */
    public boolean soltarBloquesDestruidos = false;

    /** Vida de los bloques segun su tier (dentro de una base). */
    public Vidas vida = new Vidas();
    /** Dano de cada explosivo al bloque donde explota (los de alrededor reciben menos). */
    public Danos dano = new Danos();
    /** Proteccion offline al estilo ARK. */
    public Offline offline = new Offline();
    /** Registro de propiedad al estilo del Tribe Log de ARK (tecla K o /registro). */
    public RegistroPropiedad registro = new RegistroPropiedad();

    /** Minutos sin recibir dano tras los que un bloque recupera toda su vida. */
    public int minutosRegeneracion = 10;
    /** Segundos entre avisos de raideo al clan de la misma base. */
    public int segundosEntreAlarmas = 30;
    /** Los explosivos solo funcionan cuando el PvP esta activo (mod de episodios). Sin ese mod, siempre. */
    public boolean soloConPvp = true;

    /** Distancia maxima (bloques) a la que el mando de C4 detona tus cargas. */
    public double alcanceMando = 64;
    /** Ticks entre apretar el mando y que explote el primer C4 (20 = 1 segundo). */
    public int ticksDetonacion = 15;
    /** Segundos de mecha de la carga de polvora. */
    public int segundosPolvora = 6;
    /** Probabilidad (0-1) de que la carga de polvora falle y se pueda recoger. */
    public double probabilidadFalloPolvora = 0.2;
    /** Ticks de espera entre cohetes (20 = 1 segundo). */
    public int ticksEntreCohetes = 60;

    public static class Vidas {
        /** Tierra, madera, cristal, lana y todo lo que no se pica con pico. */
        public int madera = 350;
        /** Lo que se pica con pico: piedra, ladrillo, hormigon, deepslate... */
        public int piedra = 1500;
        /** Hierro, cobre, oro, diamante, esmeralda y puertas/trampillas de hierro. */
        public int metal = 3000;
        /** Obsidiana, netherita y todo lo muy resistente a explosiones. */
        public int blindado = 5000;
        /** El propio nucleo de base. */
        public int nucleo = 3000;
    }

    public static class Danos {
        public double c4 = 400;
        public double cohete = 200;
        public double polvora = 100;
        /** TNT vanilla contra bases (los creepers, ghasts, camas, etc. no hacen nada). */
        public double tnt = 30;
    }

    public static class Offline {
        public boolean activada = true;
        /** Minutos que tiene que estar desconectado TODO el clan de la base para que se active. */
        public int minutosParaActivar = 15;
        /** Parte del dano que recibe una base protegida (0.1 = 10%). */
        public double multiplicadorDano = 0.1;
    }

    public static class RegistroPropiedad {
        public boolean activado = true;
        /** Lineas que guarda cada clan (20 a 2000). Al llenarse se borra primero la construccion mas vieja. */
        public int maxEntradas = 500;
        /** Apuntar tambien lo que la gente de la base construye y demuele. */
        public boolean construccion = true;
        /** Apuntar tambien lo que la propia gente del clan saca y mete en los cofres (lo de los ajenos se apunta siempre). */
        public boolean cofresDeMiembros = false;
        /** Las acciones iguales seguidas en estos minutos se juntan en una sola linea (x4). */
        public int minutosAgrupar = 10;
        /** Al entrar al servidor, avisar de cuantas cosas pasaron mientras no estabas. */
        public boolean avisarAlEntrar = true;
    }

    public static RaideosConfig load() {
        RaideosConfig config = new RaideosConfig();
        config.versionConfig = VERSION;
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    RaideosConfig leida = GSON.fromJson(r, RaideosConfig.class);
                    if (leida != null) config = leida;
                }
            }
            // v2 (C4 estilo ARK): vidas x5 para que la piedra aguante 4 C4, cohete y polvora mas fuertes.
            if (config.versionConfig < 2) {
                config.vida = new Vidas();
                config.dano = new Danos();
            }
            config.versionConfig = VERSION;
            if (config.vida == null) config.vida = new Vidas();
            if (config.dano == null) config.dano = new Danos();
            if (config.offline == null) config.offline = new Offline();
            if (config.registro == null) config.registro = new RegistroPropiedad();
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, w);
            }
        } catch (Exception e) {
            DiesIraeRaideos.LOGGER.error("No se pudo leer {}, uso los valores por defecto", PATH, e);
        }
        return config;
    }
}
