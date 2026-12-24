package net.diesirae.armas.resurreccion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.armas.DiesIraeArmas;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** Se guarda en la carpeta del mundo (dies-irae-resurreccion.json). */
class EstadoResurreccion {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Muertos en un mundo hardcore vanilla (UUID -> nombre). Los de los episodios los lleva el mod de episodios. */
    Map<String, String> caidosVanilla = new LinkedHashMap<>();
    /** Revividos que aun no han vuelto (desconectados o en la pantalla de muerte): UUID -> donde aparecen. */
    Map<String, Regreso> pendientes = new LinkedHashMap<>();

    static class Regreso {
        String dimension;
        double x, y, z;
        /** Quien lo revivio. */
        String por;
    }

    static EstadoResurreccion cargar(Path ruta) {
        if (Files.exists(ruta)) {
            try (Reader r = Files.newBufferedReader(ruta)) {
                EstadoResurreccion e = GSON.fromJson(r, EstadoResurreccion.class);
                if (e != null) {
                    if (e.caidosVanilla == null) e.caidosVanilla = new LinkedHashMap<>();
                    if (e.pendientes == null) e.pendientes = new LinkedHashMap<>();
                    return e;
                }
            } catch (Exception ex) {
                DiesIraeArmas.LOGGER.error("No se pudo leer {}", ruta, ex);
            }
        }
        return new EstadoResurreccion();
    }

    void guardar(Path ruta) {
        try {
            Path tmp = ruta.resolveSibling(ruta.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(this, w);
            }
            Files.move(tmp, ruta, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            DiesIraeArmas.LOGGER.error("No se pudo guardar {}", ruta, ex);
        }
    }
}
