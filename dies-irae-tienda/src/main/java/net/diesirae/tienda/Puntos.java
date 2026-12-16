package net.diesirae.tienda;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Saldos de Almas y Esencia (guardados en el mundo) y como se ganan. */
public final class Puntos {
    /** Marca que pone MobMixin a los mobs que salen de un spawner. */
    public static final String MARCA_SPAWNER = "diesirae_spawner";
    private static final String ARCHIVO = "dies-irae-tienda.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static class Saldo {
        public String nombre = "";
        public int almas;
        public int esencia;
        /** Estadisticas (no se gastan). */
        public int kills;
        public int muertes;
        public int jefes;
        public int almasGanadas;
        public int esenciaGanada;

        public String kd() {
            return muertes == 0 ? String.valueOf(kills) : String.format(java.util.Locale.ROOT, "%.2f", kills / (double) muertes);
        }
    }

    private static Map<String, Saldo> saldos = new HashMap<>();
    private static Path ruta;
    private static boolean sucio;
    /** "asesino|victima" -> momento (ms) de la ultima kill que dio Almas. */
    private static final Map<String, Long> ULTIMAS_KILLS = new HashMap<>();
    /** Jefe -> jugadores que le pegaron. */
    private static final Map<UUID, Set<UUID>> ATACANTES_JEFE = new HashMap<>();

    private Puntos() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Puntos::cargar);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> guardar());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (sucio && s.getTickCount() % 200 == 0) guardar();
        });

        // Que todos los que entran salgan en la tabla de posiciones aunque no tengan puntos.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            saldo(handler.player);
            sucio = true;
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entidad, fuente, base, recibido, bloqueado) -> {
            if (!(fuente.getEntity() instanceof ServerPlayer p) || !daEsencia(entidad)) return;
            ATACANTES_JEFE.computeIfAbsent(entidad.getUUID(), k -> new LinkedHashSet<>()).add(p.getUUID());
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> {
            if (entidad instanceof ServerPlayer victima) {
                alMorirJugador(victima);
            } else {
                Set<UUID> atacantes = ATACANTES_JEFE.remove(entidad.getUUID());
                ServerPlayer asesino = fuente.getEntity() instanceof ServerPlayer p ? p
                    : entidad.getKillCredit() instanceof ServerPlayer p2 ? p2 : null;
                alMorirMob(entidad, asesino, atacantes);
            }
        });
    }

    // ------------------------------------------------------------ ganar puntos

    private static void alMorirJugador(ServerPlayer victima) {
        if (victima.isCreative() || victima.isSpectator()) return;
        saldo(victima).muertes++;
        sucio = true;
        if (!(victima.getKillCredit() instanceof ServerPlayer asesino) || asesino == victima) return;
        saldo(asesino).kills++;
        var cfg = DiesIraeTienda.config();
        long ahora = System.currentTimeMillis();
        String clave = asesino.getUUID() + "|" + victima.getUUID();
        Long antes = ULTIMAS_KILLS.get(clave);
        if (cfg.minutosSinPuntosMismaVictima > 0 && antes != null
                && ahora - antes < cfg.minutosSinPuntosMismaVictima * 60_000L) {
            asesino.sendSystemMessage(Component.literal("Ya mataste a " + victima.getScoreboardName()
                + " hace poco: esta kill no da Almas.").withStyle(ChatFormatting.GRAY));
            return;
        }
        ULTIMAS_KILLS.put(clave, ahora);
        if (cfg.almasPorKill > 0) {
            ganar(asesino, cfg.almasPorKill, 0);
            avisar(asesino, "+" + cfg.almasPorKill + " Almas", ChatFormatting.RED);
        }
        if (cfg.almasQuePierdeLaVictima > 0) {
            Saldo s = saldo(victima);
            int quitado = Math.min(s.almas, cfg.almasQuePierdeLaVictima);
            if (quitado > 0) {
                s.almas -= quitado;
                sucio = true;
                victima.sendSystemMessage(Component.literal("Has perdido " + quitado + " Almas.").withStyle(ChatFormatting.DARK_RED));
            }
        }
    }

    private static void alMorirMob(LivingEntity mob, ServerPlayer asesino, Set<UUID> atacantes) {
        var cfg = DiesIraeTienda.config();
        if (!cfg.spawnersDanPuntos && mob.entityTags().contains(MARCA_SPAWNER)) return;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        int esencia = cfg.esenciaDe(id, mob instanceof Enemy);
        if (esencia <= 0) return;

        Set<ServerPlayer> premiados = new LinkedHashSet<>();
        if (asesino != null) premiados.add(asesino);
        if (atacantes != null && mob.level().getServer() != null) {
            for (UUID u : atacantes) {
                ServerPlayer p = mob.level().getServer().getPlayerList().getPlayer(u);
                if (p != null) premiados.add(p);
            }
        }
        boolean especial = cfg.esenciaPorMob.containsKey(id);
        for (ServerPlayer p : premiados) {
            if (especial) saldo(p).jefes++;
            ganar(p, 0, esencia);
            avisar(p, "+" + esencia + " Esencia", ChatFormatting.AQUA);
        }
    }

    /** Solo se apunta quien pega a los mobs que dan Esencia (asi no se guarda nada de cada zombie). */
    private static boolean daEsencia(Entity e) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        return DiesIraeTienda.config().esenciaDe(id, e instanceof Enemy) > 0;
    }

    private static void avisar(ServerPlayer p, String texto, ChatFormatting color) {
        Saldo s = saldo(p);
        p.sendOverlayMessage(Component.literal(texto).withStyle(color, ChatFormatting.BOLD)
            .append(Component.literal("   (" + s.almas + " Almas · " + s.esencia + " Esencia)").withStyle(ChatFormatting.GRAY)));
    }

    // ------------------------------------------------------------ saldos

    public static Saldo saldo(ServerPlayer p) {
        Saldo s = saldos.computeIfAbsent(p.getUUID().toString(), k -> new Saldo());
        s.nombre = p.getScoreboardName();
        return s;
    }

    public static void sumar(ServerPlayer p, int almas, int esencia) {
        Saldo s = saldo(p);
        s.almas = Math.max(0, s.almas + almas);
        s.esencia = Math.max(0, s.esencia + esencia);
        sucio = true;
    }

    /** Puntos ganados (cuentan para las estadisticas). Los de /puntos dar y las ventas no cuentan como ganados en combate. */
    public static void ganar(ServerPlayer p, int almas, int esencia) {
        Saldo s = saldo(p);
        s.almasGanadas += Math.max(0, almas);
        s.esenciaGanada += Math.max(0, esencia);
        sumar(p, almas, esencia);
    }

    /** Valor total en Esencia (para ordenar). */
    public static long valor(Saldo s) {
        return (long) s.almas * DiesIraeTienda.config().esenciaPorAlma + s.esencia;
    }

    /**
     * Cobra un precio en Almas. modo 0 = solo Almas, 1 = solo Esencia (precio * cambio), 2 = mezcla (primero Almas,
     * lo que falta en Esencia al cambio). false si no alcanza.
     */
    public static boolean cobrar(ServerPlayer p, int precioAlmas, int modo) {
        Saldo s = saldo(p);
        int k = DiesIraeTienda.config().esenciaPorAlma;
        long enEsencia = (long) precioAlmas * k;
        switch (modo) {
            case 0 -> {
                if (s.almas < precioAlmas) return false;
                s.almas -= precioAlmas;
            }
            case 1 -> {
                if (s.esencia < enEsencia) return false;
                s.esencia -= (int) enEsencia;
            }
            default -> {
                int deAlmas = Math.min(s.almas, precioAlmas);
                long resto = (long) (precioAlmas - deAlmas) * k;
                if (s.esencia < resto) return false;
                s.almas -= deAlmas;
                s.esencia -= (int) resto;
            }
        }
        sucio = true;
        return true;
    }

    public static Map<String, Saldo> todos() {
        return saldos;
    }

    // ------------------------------------------------------------ archivo

    private static void cargar(MinecraftServer server) {
        ruta = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO);
        saldos = new HashMap<>();
        if (Files.exists(ruta)) {
            try (Reader r = Files.newBufferedReader(ruta)) {
                Map<String, Saldo> leido = GSON.fromJson(r, new TypeToken<Map<String, Saldo>>() {}.getType());
                if (leido != null) saldos = new HashMap<>(leido);
            } catch (Exception e) {
                DiesIraeTienda.LOGGER.error("No se pudieron leer los puntos de {}", ruta, e);
            }
        }
    }

    public static void guardar() {
        if (ruta == null) return;
        try {
            Path tmp = ruta.resolveSibling(ARCHIVO + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(saldos, w);
            }
            Files.move(tmp, ruta, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            sucio = false;
        } catch (Exception e) {
            DiesIraeTienda.LOGGER.error("No se pudieron guardar los puntos en {}", ruta, e);
        }
    }
}
