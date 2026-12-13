package net.diesirae.sintradeos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/dies-irae-sintradeos.json (se lee al arrancar el servidor/mundo). */
public class SinTradeosConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-sintradeos.json");

    /** false = los aldeanos comercian normal (se puede apagar sin quitar el mod). */
    public boolean activo = true;
    /** true = tampoco comercia el comerciante errante. */
    public boolean bloquearComercianteErrante = false;
    /** Los jugadores en creativo si pueden comerciar (para probar cosas). */
    public boolean creativoPuedeComerciar = false;
    /** Mensaje en la barra de accion al intentar comerciar. Vacio = sin mensaje. */
    public String mensaje = "Los aldeanos no comercian en Dies Irae.";

    public static SinTradeosConfig load() {
        SinTradeosConfig config = new SinTradeosConfig();
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    SinTradeosConfig leida = GSON.fromJson(r, SinTradeosConfig.class);
                    if (leida != null) config = leida;
                }
            }
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, w);
            }
        } catch (Exception e) {
            DiesIraeSinTradeos.LOGGER.error("No se pudo leer {}, uso los valores por defecto", PATH, e);
        }
        return config;
    }
}
