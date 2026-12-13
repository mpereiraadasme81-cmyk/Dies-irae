package net.diesirae.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Un mod cuya config se puede editar desde el menu.
 *
 * @param id        nombre corto (reglas, armas...)
 * @param modId     id del mod en fabric.mod.json; si no esta instalado no sale en el menu
 * @param nombre    lo que se ve en el boton
 * @param archivo   archivo dentro de config/
 * @param clase     clase Gson de la config: se usa para comprobar el JSON antes de guardarlo
 * @param recargar  como aplicar el archivo nuevo sin reiniciar. Cada entrada es
 *                  "paquete.Clase#metodo" (metodo estatico sin argumentos) o
 *                  "paquete.Clase#campo=paquete.Config#load" (guarda en el campo estatico lo que devuelve el metodo)
 * @param ocultar   claves de primer nivel que no salen en el menu (se conservan al guardar)
 * @param mapas     rutas de objetos clave->valor que se editan como texto "clave=valor, clave=valor"
 * @param nota      texto que sale arriba del todo
 */
public record ModConfigurable(String id, String modId, String nombre, String archivo, String clase,
                              List<String> recargar, List<String> ocultar, List<String> mapas, String nota) {

    /** Los mods Dies Irae de ahora. Uno nuevo puede apuntarse con "custom": {"diesirae:config": {...}} en su fabric.mod.json. */
    private static final List<ModConfigurable> CONOCIDOS = List.of(
        new ModConfigurable("reglas", "dies-irae-reglas", "Reglas y AFK", "dies-irae-reglas.json",
            "net.diesirae.reglas.config.ReglasConfig",
            List.of("net.diesirae.reglas.DiesIraeReglas#recargarConfig", "net.diesirae.reglas.afk.Afk#recargarDanos"),
            List.of(), List.of(), "Combat log, glow PvP, clanes, cabeza al morir y /afk."),
        new ModConfigurable("armas", "dies-irae-armas", "Armas y tótems", "dies-irae-armas.json",
            "net.diesirae.armas.config.ArmasConfig",
            List.of("net.diesirae.armas.DiesIraeArmas#config=net.diesirae.armas.config.ArmasConfig#load"),
            List.of(), List.of(), "Gancho, bolsa, perla, antiradiación, antimazo, discos, Ojo del Juicio y tótems."),
        new ModConfigurable("tormenta", "dies-irae-tormenta", "Tormenta", "dies-irae-tormenta.json",
            "net.diesirae.tormenta.config.TormentaConfig",
            List.of("net.diesirae.tormenta.Tormenta#recargar"),
            List.of(), List.of(), "Duraciones como \"2d\", \"1h30m\", \"45s\". El estado actual (radio, paso) se cambia con /tormenta."),
        new ModConfigurable("episodios", "dies-irae-episodios", "Episodios", "dies-irae-episodios.json",
            "net.diesirae.episodios.config.EpisodiosConfig",
            List.of("net.diesirae.episodios.Episodios#recargar"),
            List.of("versionConfig"), List.of(), "Duraciones como \"2d\", \"2h\", \"90m\". Para cambiar de episodio usa /episodio."),
        new ModConfigurable("encantamientos", "dies-irae-encantamientos", "Encantamientos", "dies-irae-encantamientos.json",
            "net.diesirae.encantamientos.config.EncantamientosConfig",
            List.of("net.diesirae.encantamientos.DiesIraeEncantamientos#config=net.diesirae.encantamientos.config.EncantamientosConfig#load"),
            List.of(), List.of(), "Vampirismo, Desangrado, encantamientos de disco y la mesa de encantamientos."),
        new ModConfigurable("aldeanos", "dies-irae-aldeanos", "Aldeanos (cambiar tradeos)", "dies-irae-aldeanos.json",
            "net.diesirae.aldeanos.config.AldeanosConfig",
            List.of("net.diesirae.aldeanos.DiesIraeAldeanos#config=net.diesirae.aldeanos.config.AldeanosConfig#load"),
            List.of(), List.of(), "Botón \"Cambiar tradeos\" de la pantalla de comercio."),
        new ModConfigurable("sintradeos", "dies-irae-sintradeos", "Sin tradeos", "dies-irae-sintradeos.json",
            "net.diesirae.sintradeos.SinTradeosConfig",
            List.of("net.diesirae.sintradeos.DiesIraeSinTradeos#config=net.diesirae.sintradeos.SinTradeosConfig#load"),
            List.of(), List.of(), "Los aldeanos no comercian."),
        new ModConfigurable("tienda", "dies-irae-tienda", "Tienda", "dies-irae-tienda.json",
            "net.diesirae.tienda.config.TiendaConfig",
            List.of("net.diesirae.tienda.DiesIraeTienda#recargarConfig"),
            List.of("categorias"), List.of("esenciaPorMob"),
            "Cómo se ganan Almas y Esencia. Los artículos y categorías se editan dentro de la tienda con /tienda editar.")
    );

    public Path ruta() {
        return FabricLoader.getInstance().getConfigDir().resolve(archivo);
    }

    /** Los mods instalados ahora mismo, en el orden del menu. */
    public static List<ModConfigurable> instalados() {
        Map<String, ModConfigurable> porId = new LinkedHashMap<>();
        for (ModConfigurable m : CONOCIDOS) porId.put(m.id, m);
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            CustomValue v = mod.getMetadata().getCustomValue("diesirae:config");
            if (v == null || v.getType() != CustomValue.CvType.OBJECT) continue;
            try {
                ModConfigurable m = desdeMetadatos(mod.getMetadata().getId(), mod.getMetadata().getName(), v.getAsObject());
                porId.put(m.id, m);
            } catch (Exception e) {
                DiesIraeConfig.LOGGER.warn("diesirae:config mal escrito en {}: {}", mod.getMetadata().getId(), e.toString());
            }
        }
        List<ModConfigurable> res = new ArrayList<>();
        for (ModConfigurable m : porId.values()) {
            if (FabricLoader.getInstance().isModLoaded(m.modId)) res.add(m);
        }
        return res;
    }

    public static ModConfigurable buscar(String id) {
        for (ModConfigurable m : instalados()) if (m.id.equals(id)) return m;
        return null;
    }

    private static ModConfigurable desdeMetadatos(String modId, String nombreMod, CustomValue.CvObject o) {
        String archivo = o.get("archivo").getAsString();
        String id = o.containsKey("id") ? o.get("id").getAsString() : archivo.replace("dies-irae-", "").replace(".json", "");
        return new ModConfigurable(id, modId,
            o.containsKey("nombre") ? o.get("nombre").getAsString() : nombreMod,
            archivo,
            o.containsKey("clase") ? o.get("clase").getAsString() : null,
            lista(o, "recargar"), lista(o, "ocultar"), lista(o, "mapas"),
            o.containsKey("nota") ? o.get("nota").getAsString() : "");
    }

    private static List<String> lista(CustomValue.CvObject o, String clave) {
        List<String> res = new ArrayList<>();
        CustomValue v = o.get(clave);
        if (v == null) return res;
        if (v.getType() == CustomValue.CvType.STRING) res.add(v.getAsString());
        else for (CustomValue e : v.getAsArray()) res.add(e.getAsString());
        return res;
    }

    /** Lo que se manda al cliente: el archivo sin las claves ocultas. */
    public JsonObject visible(JsonObject completo) {
        JsonObject copia = completo.deepCopy();
        for (String k : ocultar) copia.remove(k);
        return copia;
    }

    /** Comprueba que Gson puede leer el JSON con la clase de la config (tipos correctos). */
    public void validar(JsonElement json) throws Exception {
        if (clase == null) return;
        Class<?> c = Class.forName(clase, true, ModConfigurable.class.getClassLoader());
        Object leido = Archivos.GSON.fromJson(json, c);
        if (leido == null) throw new IllegalArgumentException("config vacia");
    }

    /** Aplica el archivo que hay ahora en disco. */
    public void aplicar() throws Exception {
        ClassLoader cl = ModConfigurable.class.getClassLoader();
        for (String spec : recargar) {
            int igual = spec.indexOf('=');
            if (igual < 0) {
                invocar(cl, spec);
            } else {
                String destino = spec.substring(0, igual);
                Object valor = invocar(cl, spec.substring(igual + 1));
                int h = destino.indexOf('#');
                Field f = Class.forName(destino.substring(0, h), true, cl).getDeclaredField(destino.substring(h + 1));
                if (!Modifier.isStatic(f.getModifiers())) throw new IllegalStateException(destino + " no es estatico");
                f.setAccessible(true);
                f.set(null, valor);
            }
        }
    }

    private static Object invocar(ClassLoader cl, String spec) throws Exception {
        int h = spec.indexOf('#');
        Method m = Class.forName(spec.substring(0, h), true, cl).getDeclaredMethod(spec.substring(h + 1));
        if (!Modifier.isStatic(m.getModifiers())) throw new IllegalStateException(spec + " no es estatico");
        m.setAccessible(true);
        try {
            return m.invoke(null);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof Exception ex ? ex : e;
        }
    }
}
