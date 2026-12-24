package net.diesirae.armas.resurreccion;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Revivir jugadores muertos en hardcore con el Caliz de resurreccion.
 *  1. Clic derecho con el caliz: lista de caidos. Se elige uno.
 *  2. Hay que quedarse quieto unos segundos con el caliz en la mano. Recibir dano o moverse lo corta (no se gasta).
 *  3. El caido vuelve a supervivencia donde esta quien lo revivio. Si esta desconectado, al entrar.
 * Los caidos salen del mod de episodios (ObjectShare dies-irae:caidos y dies-irae:quitar_caido) y, en un mundo
 * hardcore vanilla, de este mismo mod.
 */
public final class Resurreccion {
    private static final String ARCHIVO = "dies-irae-resurreccion.json";
    /** Cuanto se puede mover (bloques) quien canaliza sin que se corte. */
    private static final double MARGEN_MOVIMIENTO = 1.0;

    record Caido(UUID uuid, String nombre, boolean aliado) {}

    private static final class Ritual {
        final UUID objetivo;
        final String nombre;
        final InteractionHand mano;
        final ServerLevel nivel;
        final Vec3 sitio;
        final int total;
        int ticks;

        Ritual(UUID objetivo, String nombre, InteractionHand mano, ServerLevel nivel, Vec3 sitio, int total) {
            this.objetivo = objetivo;
            this.nombre = nombre;
            this.mano = mano;
            this.nivel = nivel;
            this.sitio = sitio;
            this.total = total;
        }
    }

    private static final Map<UUID, Ritual> RITUALES = new HashMap<>();
    private static EstadoResurreccion estado = new EstadoResurreccion();
    private static Path ruta;

    private Resurreccion() {}

    private static ArmasConfig.Resurreccion cfg() {
        return DiesIraeArmas.config().resurreccion;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            ruta = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO);
            estado = EstadoResurreccion.cargar(ruta);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            RITUALES.clear();
            estado = new EstadoResurreccion();
            ruta = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(Resurreccion::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> RITUALES.remove(handler.getPlayer().getUUID()));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entidad, fuente, base, dano, bloqueado) -> {
            if (entidad instanceof ServerPlayer p && dano > 0) cortar(p, "te hicieron daño");
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> {
            if (!(entidad instanceof ServerPlayer p)) return;
            cortar(p, "moriste");
            MinecraftServer server = p.level().getServer();
            if (!server.isHardcore() || p.isCreative() || p.isSpectator()) return;
            estado.caidosVanilla.put(p.getUUID().toString(), p.getScoreboardName());
            guardar();
        });
    }

    // ---------------------------------------------------------------- caidos

    /** Todos los que estan fuera de la partida (UUID -> nombre). */
    @SuppressWarnings("unchecked")
    public static Map<UUID, String> caidos() {
        Map<UUID, String> todos = new LinkedHashMap<>();
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:caidos");
        if (o instanceof Supplier<?> s && s.get() instanceof Map<?, ?> m) todos.putAll((Map<UUID, String>) m);
        for (Map.Entry<String, String> e : estado.caidosVanilla.entrySet())
            todos.putIfAbsent(UUID.fromString(e.getKey()), e.getValue());
        return todos;
    }

    @SuppressWarnings("unchecked")
    private static boolean quitarCaido(UUID uuid) {
        boolean estaba = estado.caidosVanilla.remove(uuid.toString()) != null;
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:quitar_caido");
        if (o instanceof Predicate<?> p) estaba |= ((Predicate<UUID>) p).test(uuid);
        return estaba;
    }

    @SuppressWarnings("unchecked")
    private static boolean aliados(UUID a, UUID b) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        return o instanceof BiPredicate<?, ?> p && ((BiPredicate<UUID, UUID>) p).test(a, b);
    }

    /** Los que este jugador puede revivir, primero los de su clan. */
    private static List<Caido> elegibles(ServerPlayer p) {
        List<Caido> lista = new ArrayList<>();
        for (Map.Entry<UUID, String> e : caidos().entrySet()) {
            boolean aliado = aliados(p.getUUID(), e.getKey());
            if (cfg().soloMiClan && !aliado) continue;
            lista.add(new Caido(e.getKey(), e.getValue(), aliado));
        }
        lista.sort(Comparator.comparing((Caido c) -> !c.aliado()).thenComparing(Caido::nombre, String.CASE_INSENSITIVE_ORDER));
        return lista;
    }

    // ---------------------------------------------------------------- uso del caliz

    /** Por que no se puede usar el caliz ahora mismo (null si se puede). */
    @SuppressWarnings("unchecked")
    private static String motivoBloqueo(ServerPlayer p) {
        if (!cfg().activado) return "La resurrección está desactivada";
        if (!ArmasRegistro.itemsCustomActivos()) return "Los objetos custom están desactivados en este episodio";
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:en_combate");
        if (cfg().bloquearEnCombate && o instanceof Predicate<?> pr && ((Predicate<Entity>) pr).test(p))
            return "No puedes revivir a nadie mientras estás en combate";
        return null;
    }

    static void abrirLista(ServerPlayer p, InteractionHand mano) {
        if (RITUALES.containsKey(p.getUUID())) return;
        String error = motivoBloqueo(p);
        List<Caido> lista = error == null ? elegibles(p) : List.of();
        if (error == null && lista.isEmpty()) error = cfg().soloMiClan ? "No hay caídos de tu clan" : "No hay ningún caído al que revivir";
        if (error != null) {
            aviso(p, error, ChatFormatting.RED);
            return;
        }
        p.openMenu(new SimpleMenuProvider((id, inv, j) -> new ListaCaidosMenu(id, inv, p, mano, lista),
            Component.literal("¿A quién quieres revivir?")));
    }

    static void empezar(ServerPlayer p, InteractionHand mano, UUID objetivo) {
        String nombre = caidos().get(objetivo);
        String error = motivoBloqueo(p);
        if (error == null && nombre == null) error = "Ya lo revivió otra persona";
        if (error == null && !p.getItemInHand(mano).is(ArmasRegistro.CALIZ)) error = "Necesitas el cáliz en la mano";
        if (error != null) {
            aviso(p, error, ChatFormatting.RED);
            return;
        }
        int total = Math.max(1, (int) Math.round(cfg().segundosCanalizar * 20));
        RITUALES.put(p.getUUID(), new Ritual(objetivo, nombre, mano, p.level(), p.position(), total));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 0.7f);
    }

    private static void cortar(ServerPlayer p, String motivo) {
        if (RITUALES.remove(p.getUUID()) == null) return;
        aviso(p, "Resurrección cortada: " + motivo, ChatFormatting.RED);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 1f);
    }

    private static void tick(MinecraftServer server) {
        for (UUID id : List.copyOf(RITUALES.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) RITUALES.remove(id);
            else avanzar(server, p, RITUALES.get(id));
        }
        if (!estado.pendientes.isEmpty()) traerPendientes(server);
    }

    private static void avanzar(MinecraftServer server, ServerPlayer p, Ritual r) {
        String error = motivoBloqueo(p);
        if (error == null && !p.getItemInHand(r.mano).is(ArmasRegistro.CALIZ)) error = "soltaste el cáliz";
        if (error == null && (p.level() != r.nivel || p.position().distanceTo(r.sitio) > MARGEN_MOVIMIENTO)) error = "te moviste";
        if (error == null && !caidos().containsKey(r.objetivo)) error = "ya lo revivió otra persona";
        if (error != null) {
            cortar(p, error);
            return;
        }
        if (++r.ticks < r.total) {
            if (r.ticks % 4 == 0) {
                double a = r.ticks * 0.3;
                for (int i = 0; i < 3; i++) {
                    double b = a + i * Math.PI * 2 / 3;
                    r.nivel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + Math.cos(b) * 1.3,
                        p.getY() + 0.2 + 1.8 * r.ticks / r.total, p.getZ() + Math.sin(b) * 1.3, 1, 0, 0, 0, 0);
                }
                aviso(p, "Reviviendo a " + r.nombre + "... " + (int) Math.ceil((r.total - r.ticks) / 20.0) + " s (no te muevas)",
                    ChatFormatting.AQUA);
            }
            return;
        }
        RITUALES.remove(p.getUUID());
        if (!revivir(server, r.objetivo, r.nivel, p.position(), p.getScoreboardName())) return;
        if (!p.isCreative()) p.getItemInHand(r.mano).shrink(1);
    }

    // ---------------------------------------------------------------- resurreccion

    /**
     * Saca al jugador de los caidos y lo hace volver en ese sitio (al momento si esta conectado; si no, al entrar
     * o al pulsar "reaparecer"). false si no estaba caido.
     */
    public static boolean revivir(MinecraftServer server, UUID uuid, ServerLevel nivel, Vec3 sitio, String por) {
        String nombre = caidos().get(uuid);
        if (nombre == null || !quitarCaido(uuid)) return false;
        EstadoResurreccion.Regreso r = new EstadoResurreccion.Regreso();
        r.dimension = nivel.dimension().identifier().toString();
        r.x = sitio.x;
        r.y = sitio.y;
        r.z = sitio.z;
        r.por = por;
        estado.pendientes.put(uuid.toString(), r);
        guardar();

        nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sitio.x, sitio.y + 1, sitio.z, 80, 0.5, 0.9, 0.5, 0.4);
        nivel.sendParticles(ParticleTypes.SOUL, sitio.x, sitio.y + 0.5, sitio.z, 30, 0.7, 0.5, 0.7, 0.05);
        nivel.playSound(null, sitio.x, sitio.y, sitio.z, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1f, 0.8f);
        boolean conectado = server.getPlayerList().getPlayer(uuid) != null;
        if (cfg().anunciar) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("✚ " + por + " ha revivido a " + nombre
                + (conectado ? "." : ". Volverá cuando se conecte.")).withStyle(ChatFormatting.GOLD), false);
        }
        DiesIraeArmas.LOGGER.info("{} ha revivido a {}", por, nombre);
        return true;
    }

    private static void traerPendientes(MinecraftServer server) {
        boolean cambio = false;
        Iterator<Map.Entry<String, EstadoResurreccion.Regreso>> it = estado.pendientes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, EstadoResurreccion.Regreso> e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(e.getKey()));
            // En la pantalla de muerte aun no esta vivo: se le trae en cuanto reaparece.
            if (p == null || !p.isAlive()) continue;
            it.remove();
            cambio = true;
            volver(server, p, e.getValue());
        }
        if (cambio) guardar();
    }

    private static void volver(MinecraftServer server, ServerPlayer p, EstadoResurreccion.Regreso r) {
        Identifier dim = Identifier.tryParse(r.dimension);
        ServerLevel nivel = dim == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (nivel != null) {
            // Si han construido ahi mientras estaba desconectado, sube hasta que quepa.
            double y = r.y;
            for (int i = 0; i < 32 && !nivel.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                .makeBoundingBox(r.x, y, r.z)); i++) y = Math.floor(y) + 1;
            p.teleportTo(nivel, r.x, y, r.z, Set.of(), p.getYRot(), 0f, true);
        }
        p.setGameMode(GameType.SURVIVAL);
        p.fallDistance = 0;
        ArmasConfig.Resurreccion c = cfg();
        p.setHealth((float) Math.max(1, Math.min(1, c.vidaAlVolver) * p.getMaxHealth()));
        int proteccion = (int) Math.round(c.segundosProteccion * 20);
        if (proteccion > 0) p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, proteccion, 4, false, true, true));
        int debil = (int) Math.round(c.segundosDebilidad * 20);
        if (debil > 0) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, debil, 0, false, true, true));
        p.sendSystemMessage(Component.literal("✚ " + r.por + " te ha revivido.").withStyle(ChatFormatting.GREEN));
    }

    private static void guardar() {
        if (ruta != null) estado.guardar(ruta);
    }

    private static void aviso(ServerPlayer p, String texto, ChatFormatting color) {
        p.sendOverlayMessage(Component.literal("✚ " + texto).withStyle(color));
    }
}
