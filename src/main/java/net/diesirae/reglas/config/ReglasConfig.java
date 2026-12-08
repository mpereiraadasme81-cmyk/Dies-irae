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

    public static ReglasConfig load() {
        ReglasConfig cfg = new ReglasConfig();
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                ReglasConfig read = GSON.fromJson(r, ReglasConfig.class);
                if (read != null) cfg = read;
                if (cfg.combatLog == null) cfg.combatLog = new CombatLog();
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
