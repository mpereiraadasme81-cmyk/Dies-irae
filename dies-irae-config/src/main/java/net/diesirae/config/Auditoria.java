package net.diesirae.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.server.MinecraftServer;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Solo en CI (DIESIRAE_AUDIT_CONFIG): cambia un numero de cada mod desde "el menu" y comprueba que el mod lo usa ya. */
final class Auditoria {
    private Auditoria() {}

    /** Donde guarda cada mod su config cargada, para comprobar que la recarga llega de verdad. */
    private static final Map<String, String> CONFIG_CARGADA = Map.of(
        "reglas", "net.diesirae.reglas.DiesIraeReglas#config",
        "armas", "net.diesirae.armas.DiesIraeArmas#config",
        "tormenta", "net.diesirae.tormenta.DiesIraeTormenta#config",
        "episodios", "net.diesirae.episodios.DiesIraeEpisodios#config",
        "encantamientos", "net.diesirae.encantamientos.DiesIraeEncantamientos#config",
        "aldeanos", "net.diesirae.aldeanos.DiesIraeAldeanos#config",
        "sintradeos", "net.diesirae.sintradeos.DiesIraeSinTradeos#config",
        "tienda", "net.diesirae.tienda.DiesIraeTienda#config"
    );

    static void auditarYSalir(MinecraftServer server) {
        try {
            String esperados = System.getenv("DIESIRAE_AUDIT_CONFIG");
            List<ModConfigurable> mods = ModConfigurable.instalados();
            for (String id : esperados.split(",")) {
                if (id.isBlank()) continue;
                if (mods.stream().noneMatch(m -> m.id().equals(id.trim())))
                    throw new IllegalStateException("falta el mod " + id + " en el menu");
            }
            JsonObject menu = DiesIraeConfig.menu(null, true, null);
            int bytes = Archivos.comprimir(menu).length;
            DiesIraeConfig.LOGGER.info("Menu: {} mods, {} bytes comprimido", menu.getAsJsonArray("entradas").size(), bytes);
            if (bytes > 1 << 20) throw new IllegalStateException("el menu no cabe en un paquete");

            for (JsonElement el : menu.getAsJsonArray("entradas")) {
                JsonObject entrada = el.getAsJsonObject();
                String id = entrada.get("id").getAsString();
                ModConfigurable m = ModConfigurable.buscar(id);
                JsonObject json = entrada.getAsJsonObject("json");
                for (String oculta : m.ocultar())
                    if (json.has(oculta)) throw new IllegalStateException(id + ": se envio la clave oculta " + oculta);

                // 1) Guardar sin cambios tiene que funcionar.
                String err = DiesIraeConfig.aplicarCambios(id, json);
                if (err != null) throw new IllegalStateException(id + ": guardar sin cambios fallo: " + err);

                // 2) Cambiar un numero y ver que el mod lo tiene ya cargado.
                List<String> ruta = new ArrayList<>();
                JsonObject padre = buscarNumero(json, ruta);
                if (padre == null) {
                    DiesIraeConfig.LOGGER.info("{}: sin numeros que probar", id);
                    continue;
                }
                String clave = ruta.getLast();
                JsonPrimitive original = padre.getAsJsonPrimitive(clave);
                int nuevo = original.getAsInt() + 7;
                padre.addProperty(clave, nuevo);
                err = DiesIraeConfig.aplicarCambios(id, json);
                if (err != null) throw new IllegalStateException(id + ": guardar " + ruta + " fallo: " + err);
                if (CONFIG_CARGADA.containsKey(id)) {
                    double cargado = ((Number) leer(CONFIG_CARGADA.get(id), ruta)).doubleValue();
                    if (cargado != nuevo) throw new IllegalStateException(id + ": " + ruta + " = " + cargado + " tras recargar, esperaba " + nuevo);
                }
                for (String oculta : m.ocultar())
                    if (!Archivos.leer(m.ruta()).has(oculta)) throw new IllegalStateException(id + ": se borro " + oculta);

                // 3) Un tipo incorrecto no se guarda.
                padre.addProperty(clave, "no es un numero");
                err = DiesIraeConfig.aplicarCambios(id, json);
                if (err == null) throw new IllegalStateException(id + ": acepto texto en " + ruta);
                if (!esIgual(navegar(Archivos.leer(m.ruta()), ruta), nuevo))
                    throw new IllegalStateException(id + ": el archivo cambio pese al error");

                padre.add(clave, original);
                err = DiesIraeConfig.aplicarCambios(id, json);
                if (err != null) throw new IllegalStateException(id + ": restaurar fallo: " + err);
                DiesIraeConfig.LOGGER.info("Config {} OK ({} se recarga en caliente)", id, String.join(".", ruta));
            }
            DiesIraeConfig.LOGGER.info("DIESIRAE_AUDIT OK (config)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            DiesIraeConfig.LOGGER.error("DIESIRAE_AUDIT FALLO (config)", t);
            Runtime.getRuntime().halt(1);
        }
    }

    /** Primer entero que haya (en objetos, sin entrar en listas). */
    private static JsonObject buscarNumero(JsonObject o, List<String> ruta) {
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            JsonElement v = e.getValue();
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && !v.getAsString().contains(".")) {
                ruta.add(e.getKey());
                return o;
            }
        }
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (e.getValue().isJsonObject()) {
                ruta.add(e.getKey());
                JsonObject r = buscarNumero(e.getValue().getAsJsonObject(), ruta);
                if (r != null) return r;
                ruta.removeLast();
            }
        }
        return null;
    }

    private static JsonElement navegar(JsonObject o, List<String> ruta) {
        JsonElement cur = o;
        for (String k : ruta) cur = cur.getAsJsonObject().get(k);
        return cur;
    }

    private static boolean esIgual(JsonElement e, int v) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() && e.getAsInt() == v;
    }

    private static Object leer(String spec, List<String> ruta) throws Exception {
        int h = spec.indexOf('#');
        Field f = Class.forName(spec.substring(0, h), true, Auditoria.class.getClassLoader()).getDeclaredField(spec.substring(h + 1));
        f.setAccessible(true);
        Object cur = f.get(null);
        for (String k : ruta) {
            Field c = cur.getClass().getField(k);
            cur = c.get(cur);
        }
        return cur;
    }
}
