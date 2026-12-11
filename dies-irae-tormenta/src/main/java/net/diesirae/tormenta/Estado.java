package net.diesirae.tormenta;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Estado de la tormenta, guardado en la carpeta del mundo (dies-irae-tormenta.json). */
public class Estado {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Un paso pendiente: esperar esperaMs y luego cerrar (o abrir) hasta radio en cierreMs. */
    public static class Paso {
        public long esperaMs;
        public double radio;
        public long cierreMs;

        public Paso() {}

        public Paso(long esperaMs, double radio, long cierreMs) {
            this.esperaMs = esperaMs;
            this.radio = radio;
            this.cierreMs = cierreMs;
        }
    }

    public boolean activa = false;
    public boolean pausada = false;
    /** Radio al empezar el paso actual (o radio fijo si no quedan pasos). */
    public double radio = -1;
    /** El primero es el que esta en marcha. */
    public List<Paso> pasos = new ArrayList<>();
    public long msEnPaso = 0;
    public long ultimaMarca = 0;
    /** Ultimo episodio cuyo plan ya se aplico (-1 = ninguno). */
    public int episodioAplicado = -1;
    /** UUID -> ms de radiacion que le quedan a alguien que ya salio de la tormenta. */
    public Map<String, Long> radiacion = new LinkedHashMap<>();

    static Estado cargar(Path path) {
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                Estado e = GSON.fromJson(r, Estado.class);
                if (e != null) {
                    if (e.pasos == null) e.pasos = new ArrayList<>();
                    if (e.radiacion == null) e.radiacion = new LinkedHashMap<>();
                    return e;
                }
            } catch (Exception ex) {
                DiesIraeTormenta.LOGGER.error("No se pudo leer {}", path, ex);
            }
        }
        return new Estado();
    }

    void guardar(Path path) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(this, w);
            }
            Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            DiesIraeTormenta.LOGGER.error("No se pudo guardar {}", path, ex);
        }
    }
}
