package net.diesirae.episodios.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.episodios.DiesIraeEpisodios;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Se guarda en config/dies-irae-episodios.json. Cada episodio dice cuanto dura y que reglas tiene.
 * Se puede editar con el servidor encendido y aplicar con /episodio recargar.
 */
public class EpisodiosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-episodios.json");

    public static class Episodio {
        public String nombre = "Episodio";
        /** Texto corto que sale debajo del titulo al empezar. */
        public String descripcion = "";
        /** Cuanto dura: "2h", "2d", "90m", "1d12h"... Vacio o "0" = no termina solo (hace falta /episodio siguiente). */
        public String duracion = "";
        /** false = episodio pendiente: el servidor no entra en el y se queda en el anterior. */
        public boolean habilitado = true;
        public boolean pvp = false;
        /** Si mueres durante este episodio te quedas de espectador (como el modo hardcore vanilla). */
        public boolean hardcore = false;
        public boolean nether = true;
        public boolean end = false;
        /** false = los objetos custom de Dies Irae (pociones, Ojo del Juicio, armas...) no se pueden usar. */
        public boolean itemsCustom = true;
        /** Color de la barra de jefe: pink, blue, red, green, yellow, purple o white. */
        public String colorBarra = "white";

        public Episodio() {}

        Episodio(String nombre, String descripcion, String duracion, boolean habilitado, boolean pvp, boolean hardcore,
                 boolean nether, boolean end, boolean itemsCustom, String colorBarra) {
            this.nombre = nombre;
            this.descripcion = descripcion;
            this.duracion = duracion;
            this.habilitado = habilitado;
            this.pvp = pvp;
            this.hardcore = hardcore;
            this.nether = nether;
            this.end = end;
            this.itemsCustom = itemsCustom;
            this.colorBarra = colorBarra;
        }

        /** Duracion en milisegundos, 0 si no tiene limite. */
        public long duracionMs() {
            return parsearDuracion(duracion);
        }
    }

    public List<Episodio> episodios = new ArrayList<>(List.of(
        new Episodio("Episodio 1", "La calma antes del juicio", "2h",
            true, false, false, true, false, false, "green"),
        new Episodio("Episodio 2", "Dies Irae", "2d",
            true, true, true, true, true, false, "red"),
        // La tormenta (mod dies-irae-tormenta) cierra el mapa durante los episodios 3 y 4.
        new Episodio("Episodio 3", "La tormenta", "2d",
            true, true, true, true, true, true, "purple"),
        // La tormenta sigue cerrando el mapa hasta el final.
        new Episodio("Episodio 4", "El juicio final", "2d",
            true, true, true, true, true, true, "red")
    ));

    /**
     * false = el servidor juega SIN episodios: no hay fases, ni reloj, ni barra de jefe, ni anuncios, y siempre se
     * aplican las reglas de "reglasSinEpisodios". Tambien se cambia con /episodio desactivar y /episodio activar.
     */
    public boolean episodiosActivados = true;
    /** Reglas fijas cuando episodiosActivados es false (nombre, duracion, habilitado y colorBarra no se usan). */
    public Episodio reglasSinEpisodios = sinEpisodiosPorDefecto();

    public static Episodio sinEpisodiosPorDefecto() {
        return new Episodio("Sin episodios", "", "", true, true, false, true, true, true, "white");
    }

    /** Version del formato de este archivo. El mod la usa para actualizar configs viejas; no la cambies. */
    public int versionConfig = VERSION_ACTUAL;
    static final int VERSION_ACTUAL = 2;

    /** true = el tiempo sigue corriendo con el servidor apagado (reinicios, caidas). false = solo cuenta encendido. */
    public boolean contarTiempoConServidorApagado = true;
    /** Barra de jefe con el episodio y el tiempo que queda, para todos los jugadores. */
    public boolean barraDeJefe = true;
    /** Avisos en el chat cuando quedan estos minutos para el siguiente episodio. */
    public List<Integer> avisarMinutosAntes = new ArrayList<>(List.of(60, 10, 5, 1));
    /**
     * Marcas de los objetos custom: un objeto es custom si su custom_data tiene alguna clave que empiece por uno de
     * estos prefijos (la Antimazo usa diesirae_pocion, el Ojo del Juicio diesirae_objeto, el Gancho diesirae_arma).
     */
    public List<String> prefijosItemsCustom = new ArrayList<>(List.of("diesirae_"));

    private static final Pattern PARTE = Pattern.compile("(\\d+)\\s*([dhms])");

    /** "2d", "2h", "90m", "1d12h", "45s" -> milisegundos. Vacio, "0" o invalido -> 0 (sin limite). */
    public static long parsearDuracion(String texto) {
        if (texto == null) return 0;
        String t = texto.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return 0;
        Matcher m = PARTE.matcher(t);
        long total = 0;
        int fin = 0;
        while (m.find()) {
            if (!t.substring(fin, m.start()).isBlank()) return -1;
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                case "d" -> n * 86_400_000L;
                case "h" -> n * 3_600_000L;
                case "m" -> n * 60_000L;
                default -> n * 1_000L;
            };
            fin = m.end();
        }
        if (fin != t.length()) return t.equals("0") ? 0 : -1;
        return total;
    }

    public static EpisodiosConfig load() {
        EpisodiosConfig config = new EpisodiosConfig();
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                com.google.gson.JsonElement json = com.google.gson.JsonParser.parseReader(reader);
                EpisodiosConfig leido = GSON.fromJson(json, EpisodiosConfig.class);
                if (leido != null) {
                    config = leido;
                    // Gson deja el valor por defecto si falta el campo: miramos el JSON para saber si es un archivo viejo.
                    if (!json.isJsonObject() || !json.getAsJsonObject().has("versionConfig")) config.versionConfig = 1;
                }
            } catch (Exception e) {
                DiesIraeEpisodios.LOGGER.error("No se pudo leer {}, se usan valores por defecto", PATH, e);
                return config; // no sobreescribir el archivo roto
            }
        }
        if (config.episodios == null || config.episodios.isEmpty()) config.episodios = new EpisodiosConfig().episodios;
        if (config.versionConfig < VERSION_ACTUAL) migrar(config);
        if (config.reglasSinEpisodios == null) config.reglasSinEpisodios = sinEpisodiosPorDefecto();
        if (config.avisarMinutosAntes == null) config.avisarMinutosAntes = new ArrayList<>();
        if (config.prefijosItemsCustom == null) config.prefijosItemsCustom = new ArrayList<>(List.of("diesirae_"));
        for (int i = 0; i < config.episodios.size(); i++) {
            Episodio e = config.episodios.get(i);
            if (e == null) config.episodios.set(i, e = new Episodio());
            if (e.duracionMs() < 0) {
                DiesIraeEpisodios.LOGGER.error("Duracion invalida \"{}\" en {}: se toma como sin limite", e.duracion, e.nombre);
            }
        }
        config.save();
        return config;
    }

    /**
     * Archivos creados por la primera version del mod: aplica los cambios que pidio Martin despues
     * (objetos custom bloqueados en los episodios 1 y 2 y activados en 3 y 4; episodios 3 y 4 de 2 dias y habilitados).
     */
    private static void migrar(EpisodiosConfig config) {
        var def = new EpisodiosConfig().episodios;
        for (int i = 0; i < Math.min(config.episodios.size(), def.size()); i++) {
            Episodio e = config.episodios.get(i);
            Episodio d = def.get(i);
            if (e == null) continue;
            e.itemsCustom = d.itemsCustom;
            if (i >= 2) {
                if (!e.habilitado && (e.duracion == null || e.duracion.isBlank())) {
                    e.habilitado = d.habilitado;
                    e.duracion = d.duracion;
                    if ("Pendiente".equalsIgnoreCase(e.descripcion)) e.descripcion = d.descripcion;
                }
            }
        }
        DiesIraeEpisodios.LOGGER.info("Config de episodios actualizada de la version {} a la {}",
            config.versionConfig, VERSION_ACTUAL);
        config.versionConfig = VERSION_ACTUAL;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            DiesIraeEpisodios.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
