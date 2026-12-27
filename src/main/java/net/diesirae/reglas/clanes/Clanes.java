package net.diesirae.reglas.clanes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Datos de los clanes. Se guardan en la carpeta del mundo, en dies-irae-clanes.json.
 * Los comandos estan en ClanComandos.
 */
public final class Clanes {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String ARCHIVO = "dies-irae-clanes.json";

    public static final class Clan {
        /** Fijo para siempre (el nombre se puede reutilizar al disolver un clan): lo usa el registro de propiedad. */
        public String id = UUID.randomUUID().toString();
        public String nombre;
        public UUID lider;
        /** UUID -> ultimo nombre conocido (para /clan info y expulsar a desconectados). */
        public Map<UUID, String> miembros = new LinkedHashMap<>();
    }

    /** Clave: nombre en minusculas. */
    private static Map<String, Clan> clanes = new LinkedHashMap<>();
    private static final Map<UUID, Clan> CLAN_DE = new HashMap<>();
    private static final List<Runnable> AL_CAMBIAR = new ArrayList<>();
    private static Path ruta;

    private Clanes() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Clanes::cargar);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            clanes = new LinkedHashMap<>();
            CLAN_DE.clear();
        });
    }

    /** Se llama cuando cambia quien es aliado de quien (para refrescar el glowing). */
    public static void alCambiar(Runnable r) {
        AL_CAMBIAR.add(r);
    }

    public static Clan clanDe(UUID jugador) {
        return CLAN_DE.get(jugador);
    }

    public static Clan clanDe(ServerPlayer jugador) {
        return CLAN_DE.get(jugador.getUUID());
    }

    public static Clan buscar(String nombre) {
        return clanes.get(nombre.toLowerCase(Locale.ROOT));
    }

    /** Mismo jugador o mismo clan. */
    public static boolean sonAliados(UUID a, UUID b) {
        if (a.equals(b)) return true;
        Clan ca = CLAN_DE.get(a);
        return ca != null && ca == CLAN_DE.get(b);
    }

    public static Clan crear(String nombre, ServerPlayer lider) {
        Clan c = new Clan();
        c.nombre = nombre;
        c.lider = lider.getUUID();
        clanes.put(nombre.toLowerCase(Locale.ROOT), c);
        anadir(c, lider);
        moverRegistro("jugador-" + c.lider, "clan-" + c.id);
        return c;
    }

    public static void anadir(Clan c, ServerPlayer jugador) {
        c.miembros.put(jugador.getUUID(), jugador.getScoreboardName());
        CLAN_DE.put(jugador.getUUID(), c);
        cambiado();
    }

    /** Saca al jugador. Si era el lider pasa el liderazgo; si el clan queda vacio, se disuelve. */
    public static void quitar(Clan c, UUID jugador) {
        c.miembros.remove(jugador);
        CLAN_DE.remove(jugador);
        if (c.miembros.isEmpty()) {
            clanes.remove(c.nombre.toLowerCase(Locale.ROOT));
            moverRegistro("clan-" + c.id, "jugador-" + jugador);
        } else if (c.lider.equals(jugador)) {
            c.lider = c.miembros.keySet().iterator().next();
        }
        cambiado();
    }

    public static void disolver(Clan c) {
        for (UUID u : c.miembros.keySet()) CLAN_DE.remove(u);
        c.miembros.clear();
        moverRegistro("clan-" + c.id, "jugador-" + c.lider);
        clanes.remove(c.nombre.toLowerCase(Locale.ROOT));
        cambiado();
    }

    private static void cambiado() {
        guardar();
        for (Runnable r : AL_CAMBIAR) r.run();
    }

    private static void cargar(MinecraftServer server) {
        ruta = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO);
        clanes = new LinkedHashMap<>();
        CLAN_DE.clear();
        if (!Files.exists(ruta)) return;
        try (Reader r = Files.newBufferedReader(ruta)) {
            List<Clan> leidos = GSON.fromJson(r, new TypeToken<List<Clan>>() {}.getType());
            if (leidos == null) return;
            for (Clan c : leidos) {
                if (c == null || c.nombre == null || c.miembros == null || c.miembros.isEmpty()) continue;
                if (c.id == null) c.id = UUID.randomUUID().toString();
                Set<UUID> ids = new LinkedHashSet<>(c.miembros.keySet());
                if (c.lider == null || !ids.contains(c.lider)) c.lider = ids.iterator().next();
                clanes.put(c.nombre.toLowerCase(Locale.ROOT), c);
                for (UUID u : ids) CLAN_DE.put(u, c);
            }
            DiesIraeReglas.LOGGER.info("Cargados {} clanes", clanes.size());
            // Los clanes de versiones anteriores no tenian id: se guarda ya, para que no cambie en cada arranque.
            guardar();
        } catch (IOException | RuntimeException e) {
            DiesIraeReglas.LOGGER.error("No se pudo leer {}", ruta, e);
        }
    }

    /** Apunta algo en el registro de propiedad del clan (mod de raideos; sin ese mod no hace nada). */
    static void apuntar(Clan c, String tipo, String actor, String nombre) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:registro_clan");
        if (!(o instanceof BiConsumer<?, ?> f)) return;
        @SuppressWarnings("unchecked") BiConsumer<String, String[]> registro = (BiConsumer<String, String[]>) f;
        registro.accept(c.id, new String[]{tipo, actor, nombre});
    }

    /** Pasa el registro de propiedad del fundador al clan, o el del clan a quien se queda con sus cosas al disolverse. */
    private static void moverRegistro(String de, String a) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:registro_mover");
        if (!(o instanceof BiConsumer<?, ?> f)) return;
        @SuppressWarnings("unchecked") BiConsumer<String, String> mover = (BiConsumer<String, String>) f;
        mover.accept(de, a);
    }

    private static void guardar() {
        if (ruta == null) return;
        try (Writer w = Files.newBufferedWriter(ruta)) {
            GSON.toJson(new ArrayList<>(clanes.values()), w);
        } catch (IOException e) {
            DiesIraeReglas.LOGGER.error("No se pudo guardar {}", ruta, e);
        }
    }
}
