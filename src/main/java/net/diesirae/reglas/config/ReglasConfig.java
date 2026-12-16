package net.diesirae.reglas.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Se guarda en config/dies-irae-reglas.json. Cada regla tendra su propia seccion. */
public class ReglasConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-reglas.json");

    public CombatLog combatLog = new CombatLog();
    public PvpGlow pvpGlow = new PvpGlow();
    public Clanes clanes = new Clanes();
    public CabezaAlMorir cabezaAlMorir = new CabezaAlMorir();
    public Afk afk = new Afk();
    public CartelMuerte cartelMuerte = new CartelMuerte();

    public static class CombatLog {
        public boolean activado = true;
        /** Segundos que dura el estado "en combate" tras el ultimo golpe PvP. */
        public int segundosEnCombate = 15;
        /** Cuenta atras en la barra de accion. */
        public boolean mostrarCuentaAtras = true;
        /** Mensaje en el chat al entrar en combate. */
        public boolean avisarAlEntrar = true;
        /** Anunciar a todo el servidor cuando alguien hace combat log. */
        public boolean anunciar = true;
    }

    public static class PvpGlow {
        /** Los jugadores en combate brillan: rojo para enemigos, verde para su clan. Usa el tiempo de combatLog. */
        public boolean activado = true;
    }

    public static class Clanes {
        /** Maximo de miembros por clan. 0 = sin limite. */
        public int maxMiembros = 0;
        /** Mostrar "[Clan]" delante del nombre: encima de la cabeza, en el tabulador y en el chat. */
        public boolean mostrarEtiqueta = true;
    }

    public static class CabezaAlMorir {
        /** Al morir, se pone una valla de ladrillo del Nether con la cabeza del jugador encima. */
        public boolean activado = true;
        /** true = solo cuando lo mata otro jugador (tambien si lo tiran a la lava o al vacio tras pegarle). false = en cualquier muerte. */
        public boolean soloPvp = true;
        /** Bloques alrededor del punto de muerte donde buscar sitio libre si esta ocupado. */
        public int radioBusqueda = 3;
        /** Si no hay sitio para la valla, soltar la cabeza como objeto en el suelo. */
        public boolean soltarSiNoHaySitio = true;
    }

    /** Cartel "Dies irae" en la pantalla de todos los conectados cuando muere un jugador, con musica. */
    public static class CartelMuerte {
        public boolean activado = true;
        /** true = solo cuando lo mata otro jugador. false = en cualquier muerte. */
        public boolean soloPvp = false;
        public String titulo = "Dies irae";
        /** Color de Minecraft en ingles: dark_red, red, gold, gray, white, dark_purple... */
        public String colorTitulo = "dark_red";
        public boolean tituloNegrita = true;
        /** Texto de abajo. {jugador} = el que murio. */
        public String subtitulo = "{jugador} ha caído";
        /** Texto de abajo si lo mato otro jugador. {asesino} = quien lo mato. Vacio = usar subtitulo. */
        public String subtituloPvp = "{jugador} ha caído a manos de {asesino}";
        public String colorSubtitulo = "gray";
        /** Duracion del cartel en ticks (20 ticks = 1 segundo): aparecer, quedarse y desvanecerse. */
        public int ticksEntrada = 10;
        public int ticksEnPantalla = 180;
        public int ticksSalida = 30;
        /** Tocar la melodia del Dies irae en piano (sonido del bloque musical, no hace falta mod en el cliente). */
        public boolean musica = true;
        /** Volumen de 0 a 1. */
        public double volumen = 1.0;
        /** Ticks por silaba del canto: mas = mas lento. 10 = medio segundo por silaba, unos 10 segundos en total. */
        public int ticksPorSilaba = 10;
    }

    /** /afk: inmortal mientras estas quieto. Se aplica en caliente con /afk recargar. */
    public static class Afk {
        public boolean activado = true;
        /** No se puede usar /afk si hay un jugador enemigo (de otro clan o sin clan) a esta distancia o menos. */
        public double radioEnemigos = 50;
        /** Segundos que hay que estar quieto tras escribir /afk antes de volverse inmortal (0 = al instante). */
        public int segundosPreparacion = 5;
        /** Segundos de espera tras salir del AFK para volver a usarlo. */
        public int segundosEsperaEntreUsos = 30;
        /** Minutos maximos seguidos en AFK (0 = sin limite). Al pasarlos se sale solo. */
        public int minutosMaximos = 0;
        /** No se puede entrar en AFK dentro de la tormenta (mod dies-irae-tormenta). */
        public boolean prohibidoEnTormenta = true;
        /**
         * Danos que SI afectan aunque estes en AFK. Por defecto: la tormenta / borde del mundo (outside_border),
         * caer al vacio y /kill. Asi el AFK no sirve para esperar a que la tormenta pase por encima.
         */
        public java.util.List<String> danosQueAtraviesan = new java.util.ArrayList<>(java.util.List.of(
            "minecraft:outside_border", "minecraft:fell_out_of_world", "minecraft:generic_kill"));
        /** Si algo te empuja o te rompen el suelo, vuelves a tu sitio (para que no te puedan tirar a la lava o al vacio). */
        public boolean congelarPosicion = true;
        /** Avisar en el chat a todo el servidor cuando alguien entra o sale del AFK. */
        public boolean anunciar = true;
    }

    public static ReglasConfig load() {
        ReglasConfig cfg = new ReglasConfig();
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                ReglasConfig read = GSON.fromJson(r, ReglasConfig.class);
                if (read != null) cfg = read;
                if (cfg.combatLog == null) cfg.combatLog = new CombatLog();
                if (cfg.pvpGlow == null) cfg.pvpGlow = new PvpGlow();
                if (cfg.clanes == null) cfg.clanes = new Clanes();
                if (cfg.cabezaAlMorir == null) cfg.cabezaAlMorir = new CabezaAlMorir();
                if (cfg.afk == null) cfg.afk = new Afk();
                if (cfg.cartelMuerte == null) cfg.cartelMuerte = new CartelMuerte();
                if (cfg.afk.danosQueAtraviesan == null) cfg.afk.danosQueAtraviesan = new java.util.ArrayList<>();
            } catch (IOException | RuntimeException e) {
                DiesIraeReglas.LOGGER.error("No se pudo leer {}, usando valores por defecto", PATH, e);
            }
        }
        cfg.save();
        return cfg;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, w);
            }
        } catch (IOException e) {
            DiesIraeReglas.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
