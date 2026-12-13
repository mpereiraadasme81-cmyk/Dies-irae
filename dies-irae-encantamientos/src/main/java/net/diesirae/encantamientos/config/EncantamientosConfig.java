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

    /** Mesa arcana (bloque propio, se craftea con una estrella del Nether): eliges encantamiento y nivel exactos. */
    public static class Mesa {
        /** Niveles de experiencia que cuesta cada encantamiento, sea del nivel que sea (Martin, 2026-12-13: 1). */
        public int nivelesPorEncantamiento = 1;
        /** Lapislazuli por encantamiento. 0 = no pide lapislazuli. */
        public int lapisPorEncantamiento = 0;
        /** Permite encantar libros (sirve para combinar en el yunque). */
        public boolean encantarLibros = true;
        /** true = tambien ofrece encantamientos de tesoro (Reparacion, Escarcha de hielo...). Las maldiciones nunca. */
        public boolean incluirTesoro = false;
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
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) { GSON.toJson(cfg, w); }
        } catch (IOException e) {
            DiesIraeEncantamientos.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
        return cfg;
    }
}
