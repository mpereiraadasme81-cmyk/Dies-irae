package net.diesirae.raideos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Nucleos de base (el "armario" de Rust): cada uno protege un cubo de radio {@link RaideosConfig#radioNucleo}.
 * Autorizados = dueno + su clan (mod de reglas) + quien se haya autorizado en el nucleo.
 * Se guardan en &lt;mundo&gt;/dies-irae-raideos.json.
 */
public final class Nucleos {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String ARCHIVO = "dies-irae-raideos.json";

    public static final class Nucleo {
        public String dimension;
        public int x, y, z;
        public UUID dueno;
        public String nombreDueno;
        /** Base de entrenamiento (/raideos practica): nunca tiene proteccion offline. */
        public boolean practica;
        public Set<UUID> autorizados = new LinkedHashSet<>();
        /** Ultima vez (ms) que hubo alguien de la base conectado; no se guarda: al arrancar cuenta desde cero. */
        public transient long ultimoConectado = System.currentTimeMillis();
        public transient long ultimaAlarma;

        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public boolean contiene(String dim, BlockPos p) {
            int r = DiesIraeRaideos.config().radioNucleo;
            return dimension.equals(dim) && Math.abs(p.getX() - x) <= r && Math.abs(p.getY() - y) <= r && Math.abs(p.getZ() - z) <= r;
        }

        public boolean autorizado(UUID u) {
            if (u.equals(dueno) || autorizados.contains(u)) return true;
            return aliados(dueno, u);
        }

        /** true si toda la base lleva desconectada el tiempo configurado (proteccion offline). */
        public boolean protegidoOffline() {
            RaideosConfig.Offline o = DiesIraeRaideos.config().offline;
            return !practica && o.activada && System.currentTimeMillis() - ultimoConectado >= o.minutosParaActivar * 60_000L;
        }
    }

    private static final List<Nucleo> NUCLEOS = new ArrayList<>();
    private static Path ruta;

    private Nucleos() {}

    public static String dim(Level level) {
        return level.dimension().identifier().toString();
    }

    static boolean aliados(UUID a, UUID b) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        if (o instanceof BiPredicate<?, ?> p) {
            @SuppressWarnings("unchecked") BiPredicate<UUID, UUID> bp = (BiPredicate<UUID, UUID>) p;
            return bp.test(a, b);
        }
        return a.equals(b);
    }

    public static List<Nucleo> todos() {
        return NUCLEOS;
    }

    /** El nucleo que protege esa posicion, o null. */
    public static Nucleo en(Level level, BlockPos pos) {
        String d = dim(level);
        for (Nucleo n : NUCLEOS) if (n.contiene(d, pos)) return n;
        return null;
    }

    public static Nucleo exacto(Level level, BlockPos pos) {
        String d = dim(level);
        for (Nucleo n : NUCLEOS) if (n.dimension.equals(d) && n.x == pos.getX() && n.y == pos.getY() && n.z == pos.getZ()) return n;
        return null;
    }

    /** true si el jugador puede construir/romper ahi (no hay base, es de la base o es admin en creativo). */
    public static boolean puede(Player jugador, BlockPos pos) {
        Nucleo n = en(jugador.level(), pos);
        return n == null || puede(jugador, n);
    }

    public static boolean puede(Player jugador, Nucleo n) {
        if (DiesIraeRaideos.config().creativoIgnoraProteccion && jugador.isCreative()) return true;
        return n.autorizado(jugador.getUUID());
    }

    /** Motivo por el que no se puede poner un nucleo ahi, o null si se puede. */
    public static String motivoNoPoner(ServerPlayer jugador, BlockPos pos) {
        RaideosConfig c = DiesIraeRaideos.config();
        String d = dim(jugador.level());
        int r2 = c.radioNucleo * 2;
        for (Nucleo n : NUCLEOS) {
            if (!n.dimension.equals(d)) continue;
            if (Math.abs(pos.getX() - n.x) <= r2 && Math.abs(pos.getY() - n.y) <= r2 && Math.abs(pos.getZ() - n.z) <= r2)
                return "Hay otra base demasiado cerca (de " + n.nombreDueno + ").";
        }
        if (c.maxNucleosPorJugador > 0 && !jugador.isCreative()) {
            long mios = NUCLEOS.stream().filter(n -> n.dueno.equals(jugador.getUUID())).count();
            if (mios >= c.maxNucleosPorJugador) return "Ya tienes " + mios + " núcleos puestos (máximo " + c.maxNucleosPorJugador + ").";
        }
        return null;
    }

    public static Nucleo crear(ServerPlayer jugador, BlockPos pos) {
        return crear(jugador.level(), pos, jugador.getUUID(), jugador.getName().getString());
    }

    static Nucleo crear(Level level, BlockPos pos, UUID dueno, String nombre) {
        Nucleo n = new Nucleo();
        n.dimension = dim(level);
        n.x = pos.getX();
        n.y = pos.getY();
        n.z = pos.getZ();
        n.dueno = dueno;
        n.nombreDueno = nombre;
        NUCLEOS.add(n);
        guardar();
        return n;
    }

    public static void quitar(Nucleo n) {
        if (NUCLEOS.remove(n)) guardar();
    }

    /** Cada segundo: marca las bases con alguien conectado y borra nucleos cuyo bloque ya no existe. */
    static void tickSegundo(MinecraftServer server) {
        long ahora = System.currentTimeMillis();
        List<ServerPlayer> jugadores = server.getPlayerList().getPlayers();
        boolean cambio = false;
        for (Nucleo n : new ArrayList<>(NUCLEOS)) {
            for (ServerPlayer p : jugadores) {
                if (n.autorizado(p.getUUID())) {
                    n.ultimoConectado = ahora;
                    break;
                }
            }
            ServerLevel level = nivel(server, n.dimension);
            if (level == null) continue;
            BlockPos p = n.pos();
            if (level.isLoaded(p) && !level.getBlockState(p).is(RaideosRegistro.NUCLEO)) {
                NUCLEOS.remove(n);
                cambio = true;
            }
        }
        if (cambio) guardar();
    }

    static ServerLevel nivel(MinecraftServer server, String dimension) {
        for (ServerLevel l : server.getAllLevels()) if (dim(l).equals(dimension)) return l;
        return null;
    }

    static void cargar(MinecraftServer server) {
        ruta = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO);
        NUCLEOS.clear();
        if (!Files.exists(ruta)) return;
        try (Reader r = Files.newBufferedReader(ruta)) {
            List<Nucleo> leidos = GSON.fromJson(r, new TypeToken<List<Nucleo>>() {}.getType());
            if (leidos == null) return;
            long ahora = System.currentTimeMillis();
            for (Nucleo n : leidos) {
                if (n == null || n.dimension == null || n.dueno == null) continue;
                if (n.autorizados == null) n.autorizados = new LinkedHashSet<>();
                if (n.nombreDueno == null) n.nombreDueno = "?";
                n.ultimoConectado = ahora;
                NUCLEOS.add(n);
            }
            DiesIraeRaideos.LOGGER.info("Cargados {} núcleos de base", NUCLEOS.size());
        } catch (IOException | RuntimeException e) {
            DiesIraeRaideos.LOGGER.error("No se pudo leer {}", ruta, e);
        }
    }

    static void guardar() {
        if (ruta == null) return;
        try (Writer w = Files.newBufferedWriter(ruta)) {
            GSON.toJson(NUCLEOS, w);
        } catch (IOException e) {
            DiesIraeRaideos.LOGGER.error("No se pudo guardar {}", ruta, e);
        }
    }

    static void parar() {
        guardar();
        NUCLEOS.clear();
        ruta = null;
    }
}
