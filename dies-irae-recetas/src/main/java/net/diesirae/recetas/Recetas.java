package net.diesirae.recetas;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Los cambios de los admins se guardan como un datapack normal dentro del mundo:
 * world/datapacks/dies-irae-recetas/data/&lt;namespace&gt;/recipe/&lt;nombre&gt;.json
 * Ese datapack va por encima de los mods, asi que su receta sustituye a la original. Restaurar = borrar el archivo.
 * Tambien se pueden editar a mano esos archivos y aplicar con /reload.
 */
public final class Recetas {
    public static final String PACK = "dies-irae-recetas";
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /** Formato de datapack de Minecraft 26.4 (version.json -> pack_version.data_major). */
    private static final int FORMATO = 129;

    private Recetas() {}

    public static Path carpetaPack(MinecraftServer s) {
        return s.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
    }

    public static Path archivo(MinecraftServer s, Identifier id) {
        return carpetaPack(s).resolve("data").resolve(id.getNamespace()).resolve("recipe").resolve(id.getPath() + ".json");
    }

    private static Identifier fichero(Identifier id) {
        return Identifier.fromNamespaceAndPath(id.getNamespace(), "recipe/" + id.getPath() + ".json");
    }

    private static boolean esNuestro(Resource r) {
        return r.sourcePackId().endsWith(PACK);
    }

    private static JsonObject leer(Resource r) {
        try {
            var e = JsonParser.parseString(r.readAllAsString());
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    /** La receta como la traen los mods o Minecraft, sin los cambios de los admins. null si no existe. */
    public static JsonObject original(MinecraftServer s, Identifier id) {
        List<Resource> pila = s.getResourceManager().getResourceStack(fichero(id));
        for (int i = pila.size() - 1; i >= 0; i--) {
            if (!esNuestro(pila.get(i))) return leer(pila.get(i));
        }
        return null;
    }

    /** La receta que vale ahora (con el cambio del admin si lo hay). Lee el archivo directamente para no esperar a /reload. */
    public static JsonObject actual(MinecraftServer s, Identifier id) {
        Path p = archivo(s, id);
        if (Files.exists(p)) {
            try {
                var e = JsonParser.parseString(Files.readString(p));
                if (e.isJsonObject()) return e.getAsJsonObject();
            } catch (Exception ignored) {
                // archivo roto: se usa el original
            }
        }
        return original(s, id);
    }

    public static boolean tieneCambio(MinecraftServer s, Identifier id) {
        return Files.exists(archivo(s, id));
    }

    /** Grupo que marca una receta desactivada por los admins. */
    static final String GRUPO_DESACTIVADA = "diesirae_desactivada";

    public static boolean estaDesactivada(JsonObject receta) {
        return receta != null && receta.has("group") && GRUPO_DESACTIVADA.equals(receta.get("group").getAsString());
    }

    /** Todas las recetas que hay (de Minecraft, de los mods y de los datapacks). */
    public static List<Identifier> todas(MinecraftServer s) {
        List<Identifier> l = new ArrayList<>();
        for (Identifier f : s.getResourceManager().listResources("recipe", f -> f.getPath().endsWith(".json")).keySet()) {
            String p = f.getPath();
            l.add(Identifier.fromNamespaceAndPath(f.getNamespace(), p.substring("recipe/".length(), p.length() - ".json".length())));
        }
        l.sort(null);
        return l;
    }

    /** Recetas que los admins han cambiado, desactivado o creado. */
    public static List<Identifier> cambiadas(MinecraftServer s) {
        List<Identifier> l = new ArrayList<>();
        Path data = carpetaPack(s).resolve("data");
        if (!Files.isDirectory(data)) return l;
        try (Stream<Path> archivos = Files.walk(data)) {
            archivos.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                Path rel = data.relativize(p);
                if (rel.getNameCount() < 3 || !rel.getName(1).toString().equals("recipe")) return;
                String ns = rel.getName(0).toString();
                String ruta = rel.subpath(2, rel.getNameCount()).toString().replace('\\', '/');
                Identifier id = Identifier.tryBuild(ns, ruta.substring(0, ruta.length() - ".json".length()));
                if (id != null) l.add(id);
            });
        } catch (IOException e) {
            DiesIraeRecetas.LOGGER.error("No se pudo leer {}", data, e);
        }
        l.sort(null);
        return l;
    }

    public static void guardar(MinecraftServer s, Identifier id, JsonObject receta) throws IOException {
        asegurarPack(s);
        Path p = archivo(s, id);
        Files.createDirectories(p.getParent());
        Files.writeString(p, GSON.toJson(receta));
    }

    /**
     * Nadie la puede craftear: se cambia por una receta que pide 9 barreras (solo existen en creativo).
     * No se puede borrar del todo porque los logros de Minecraft apuntan a las recetas y el /reload fallaria.
     */
    public static void desactivar(MinecraftServer s, Identifier id) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shaped");
        o.addProperty("category", "misc");
        o.addProperty("group", GRUPO_DESACTIVADA);
        JsonArray patron = new JsonArray();
        for (int i = 0; i < 3; i++) patron.add("BBB");
        o.add("pattern", patron);
        JsonObject clave = new JsonObject();
        clave.addProperty("B", "minecraft:barrier");
        o.add("key", clave);
        JsonObject orig = original(s, id);
        if (orig != null && orig.has("result") && orig.get("result").isJsonObject()) o.add("result", orig.get("result"));
        else {
            JsonObject r = new JsonObject();
            r.addProperty("id", "minecraft:barrier");
            o.add("result", r);
        }
        guardar(s, id, o);
    }

    /** Vuelve a la receta original. false si no habia cambio. */
    public static boolean restaurar(MinecraftServer s, Identifier id) throws IOException {
        return Files.deleteIfExists(archivo(s, id));
    }

    private static void asegurarPack(MinecraftServer s) throws IOException {
        Path mcmeta = carpetaPack(s).resolve("pack.mcmeta");
        if (Files.exists(mcmeta)) return;
        Files.createDirectories(mcmeta.getParent());
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "Crafteos cambiados por los admins (/recetas)");
        pack.addProperty("min_format", FORMATO);
        pack.addProperty("max_format", FORMATO);
        JsonObject raiz = new JsonObject();
        raiz.add("pack", pack);
        Files.writeString(mcmeta, GSON.toJson(raiz));
    }

    /** Aplica los cambios a todos (como /reload). Activa el datapack si es nuevo. */
    public static void recargar(MinecraftServer s) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "reload");
    }

    public static Optional<String> tipo(JsonObject receta) {
        return receta != null && receta.has("type") ? Optional.of(receta.get("type").getAsString()) : Optional.empty();
    }
}
