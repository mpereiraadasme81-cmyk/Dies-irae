package net.diesirae.practica;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** config/dies-irae-practica.json */
public class PracticaConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-practica.json");

    /** true en el servidor de práctica: al entrar vas al lobby, con el menú en la barra y sin daño fuera de las partidas. */
    public boolean modoServidor = false;
    /** Lobby (si está vacío se usa el spawn del mundo). */
    public String lobbyDimension = "";
    public double lobbyX, lobbyY, lobbyZ;
    public float lobbyYaw, lobbyPitch;
    /** Segundos de cuenta atrás antes de cada pelea. */
    public int cuentaAtras = 5;
    /** Duración máxima de una partida en segundos (después gana el equipo con más vida). */
    public int duracionMaxima = 300;
    /** Factor K del ELO. */
    public int factorK = 32;
    /** Cuántas arenas a la vez como máximo. */
    public int maxArenas = 40;

    public static PracticaConfig load() {
        try {
            if (Files.exists(PATH)) {
                PracticaConfig c = GSON.fromJson(Files.readString(PATH), PracticaConfig.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            DiesIraePractica.LOGGER.error("Config de práctica inválida, se usan los valores por defecto", e);
        }
        PracticaConfig c = new PracticaConfig();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            Files.writeString(PATH, GSON.toJson(this));
        } catch (Exception e) {
            DiesIraePractica.LOGGER.error("No se pudo guardar la config de práctica", e);
        }
    }
}
