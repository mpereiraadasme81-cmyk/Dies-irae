package net.diesirae.aldeanos.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.aldeanos.DiesIraeAldeanos;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/dies-irae-aldeanos.json (se lee al arrancar el servidor/mundo). */
public class AldeanosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-aldeanos.json");

    /** false = el boton no hace nada (se puede apagar sin quitar el mod). */
    public boolean activo = true;
    /**
     * Regla vanilla: en cuanto alguien comercia con un aldeano sus tradeos quedan fijos.
     * true = se mantiene; false = se pueden cambiar siempre (vuelve a nivel Novato y pierde la experiencia).
     */
    public boolean soloSinComerciar = true;
    /** Objeto que cuesta cada cambio (se quita del inventario del jugador). Vacio = gratis. */
    public String costeObjeto = "minecraft:emerald";
    /** Cuantos objetos cuesta cada cambio. 0 = gratis. */
    public int costeCantidad = 0;
    /** Espera minima entre cambios, por jugador, en ticks (20 = 1 s). Evita el spam de clics. */
    public int esperaTicks = 10;
    /** Los jugadores en creativo no pagan. */
    public boolean creativoGratis = true;

    public static AldeanosConfig load() {
        AldeanosConfig config = new AldeanosConfig();
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    AldeanosConfig leida = GSON.fromJson(r, AldeanosConfig.class);
                    if (leida != null) config = leida;
                }
            }
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, w);
            }
        } catch (Exception e) {
            DiesIraeAldeanos.LOGGER.error("No se pudo leer {}, uso los valores por defecto", PATH, e);
        }
        return config;
    }
}
