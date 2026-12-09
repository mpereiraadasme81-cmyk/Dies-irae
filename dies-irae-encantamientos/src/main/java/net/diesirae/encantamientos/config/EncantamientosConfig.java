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

    public Vampirismo vampirismo = new Vampirismo();

    public static class Vampirismo {
        public boolean activado = true;
        /** Parte del dano hecho que te curas por nivel (0.05 = 5 %; nivel III = 15 %). */
        public double porcentajePorNivel = 0.05;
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
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) { GSON.toJson(cfg, w); }
        } catch (IOException e) {
            DiesIraeEncantamientos.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
        return cfg;
    }
}
