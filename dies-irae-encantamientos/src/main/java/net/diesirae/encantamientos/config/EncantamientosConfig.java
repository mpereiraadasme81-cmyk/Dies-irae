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

    /** Mesa de encantamientos tipo catalogo: eliges encantamiento y nivel exactos. */
    public static class Mesa {
        /** false = vuelve la mesa vanilla. */
        public boolean activado = true;
        /** Niveles de experiencia por nivel del encantamiento, segun rareza. Subir a nivel N cuesta N veces esto. */
        public NivelesPorRareza nivelesPorNivel = new NivelesPorRareza();
        /** Lapislazuli por nivel: subir a nivel N cuesta N veces esto. */
        public int lapisPorNivel = 1;
        /** Permite encantar libros (sirve para combinar en el yunque). */
        public boolean encantarLibros = true;
        /** true = tambien ofrece encantamientos de tesoro (Reparacion, Escarcha de hielo...). Las maldiciones nunca. */
        public boolean incluirTesoro = false;
    }

    public static class NivelesPorRareza {
        public int comun = 2;
        public int pocoComun = 3;
        public int raro = 5;
        public int muyRaro = 8;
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
        /** Parte del dano hecho que te curas (0.5 = 50 %). Nivel unico. */
        public double porcentajeCuracion = 0.5;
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
        if (cfg.mesa.nivelesPorNivel == null) cfg.mesa.nivelesPorNivel = new NivelesPorRareza();
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) { GSON.toJson(cfg, w); }
        } catch (IOException e) {
            DiesIraeEncantamientos.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
        return cfg;
    }
}
