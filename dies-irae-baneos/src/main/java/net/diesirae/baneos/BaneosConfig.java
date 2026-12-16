package net.diesirae.baneos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/dies-irae-baneos.json (se lee al arrancar el servidor/mundo, con /reload y desde el menu /diesirae). */
public class BaneosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-baneos.json");

    /** true = no se pueden poner ender crystals y se quita su receta. */
    public boolean banearCristalesDelEnd = true;
    /** true = no se pueden poner anclas de reaparicion, las que ya existan no se cargan ni se usan, y se quita su receta. */
    public boolean banearAnclasDeReaparicion = true;
    /**
     * true = se deja la receta del cristal y se pueden poner cristales SOLO sobre la bedrock del portal de salida
     * en el End, para revivir al dragon. false = el dragon no se puede revivir.
     */
    public boolean permitirRevivirDragon = false;
    /** Los jugadores en creativo si pueden ponerlos (para construir o probar). */
    public boolean creativoIgnoraBaneo = false;
    /** Aviso en la barra de accion al intentar poner un ender crystal. Vacio = sin aviso. */
    public String mensajeCristal = "Los ender crystals están baneados en Dies Irae.";
    /** Aviso en la barra de accion al intentar poner o usar un ancla de reaparicion. Vacio = sin aviso. */
    public String mensajeAncla = "Las anclas de reaparición están baneadas en Dies Irae.";

    public static BaneosConfig load() {
        BaneosConfig config = new BaneosConfig();
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    BaneosConfig leida = GSON.fromJson(r, BaneosConfig.class);
                    if (leida != null) config = leida;
                }
            }
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, w);
            }
        } catch (Exception e) {
            DiesIraeBaneos.LOGGER.error("No se pudo leer {}, uso los valores por defecto", PATH, e);
        }
        return config;
    }
}
