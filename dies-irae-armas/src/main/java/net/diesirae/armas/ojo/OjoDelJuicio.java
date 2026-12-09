package net.diesirae.armas.ojo;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Ojo del Juicio (diesirae:ojo_del_juicio): mientras lo llevas en cualquier hueco del inventario, el cliente
 * dibuja un panel con las stats del jugador al que miras (vida, absorcion, armadura, equipo y efectos).
 * Si no miras a nadie, sigue mostrando a tu ultimo rival PvP unos segundos.
 * Los aliados (clanes del mod de reglas, via ObjectShare "dies-irae:son_aliados") salen en verde.
 */
public final class OjoDelJuicio {
    private static final int CADA_TICKS = 4;

    private static final Map<UUID, UUID> ULTIMO_RIVAL = new HashMap<>();
    private static final Map<UUID, Long> TICK_RIVAL = new HashMap<>();
    private static final Set<UUID> PANEL_VISIBLE = new HashSet<>();

    private static final EquipmentSlot[] HUECOS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private OjoDelJuicio() {}

    private static ArmasConfig.OjoDelJuicio cfg() {
        return DiesIraeArmas.config().ojoDelJuicio;
    }

    public static void register() {
        StatsRivalPayload.registrarTipo();
        ServerTickEvents.END_SERVER_TICK.register(OjoDelJuicio::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(OjoDelJuicio::alRecibirDano);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            ULTIMO_RIVAL.remove(id);
            TICK_RIVAL.remove(id);
            PANEL_VISIBLE.remove(id);
        });
    }

    public static boolean lleva(ServerPlayer jugador) {
        Inventory inv = jugador.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ArmasRegistro.OJO_DEL_JUICIO)) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static boolean sonAliados(UUID a, UUID b) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        return o instanceof BiPredicate<?, ?> p && ((BiPredicate<UUID, UUID>) p).test(a, b);
    }

    private static void alRecibirDano(LivingEntity entidad, DamageSource fuente, float base, float dano, boolean bloqueado) {
        if (!(entidad instanceof ServerPlayer victima)) return;
        if (!(fuente.getEntity() instanceof ServerPlayer atacante) || atacante == victima) return;
        long ahora = victima.level().getServer().getTickCount();
        ULTIMO_RIVAL.put(victima.getUUID(), atacante.getUUID());
        TICK_RIVAL.put(victima.getUUID(), ahora);
        ULTIMO_RIVAL.put(atacante.getUUID(), victima.getUUID());
        TICK_RIVAL.put(atacante.getUUID(), ahora);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % CADA_TICKS != 0) return;
        boolean activos = cfg().activado && ArmasRegistro.itemsCustomActivos();
        for (ServerPlayer jugador : server.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(jugador, StatsRivalPayload.TYPE)) continue;
            ServerPlayer objetivo = null;
            if (activos && !jugador.isSpectator() && lleva(jugador)) objetivo = buscarObjetivo(jugador, server);
            if (objetivo != null) {
                ServerPlayNetworking.send(jugador, stats(jugador, objetivo));
                PANEL_VISIBLE.add(jugador.getUUID());
            } else if (PANEL_VISIBLE.remove(jugador.getUUID())) {
                ServerPlayNetworking.send(jugador, StatsRivalPayload.oculto());
            }
        }
    }

    private static StatsRivalPayload stats(ServerPlayer jugador, ServerPlayer objetivo) {
        List<ItemStack> equipo = new ArrayList<>(HUECOS.length);
        for (EquipmentSlot hueco : HUECOS) {
            // Sin durabilidad: no se manda el desgaste del rival.
            ItemStack copia = objetivo.getItemBySlot(hueco).copy();
            copia.remove(DataComponents.DAMAGE);
            equipo.add(copia);
        }
        List<StatsRivalPayload.Efecto> efectos = new ArrayList<>();
        if (cfg().mostrarEfectos) {
            for (MobEffectInstance e : objetivo.getActiveEffects()) {
                if (!e.isVisible() && !e.showIcon()) continue;
                if (efectos.size() >= cfg().maxEfectos) break;
                efectos.add(new StatsRivalPayload.Efecto(e.getEffect(), e.getAmplifier(),
                    e.isInfiniteDuration() ? -1 : e.getDuration()));
            }
        }
        return new StatsRivalPayload(true, objetivo.getName().getString(),
            sonAliados(jugador.getUUID(), objetivo.getUUID()),
            objetivo.getHealth(), objetivo.getMaxHealth(), objetivo.getAbsorptionAmount(),
            objetivo.getArmorValue(), (float) objetivo.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
            (float) Math.sqrt(jugador.distanceToSqr(objetivo)), equipo, efectos);
    }

    private static boolean valido(ServerPlayer jugador, ServerPlayer otro) {
        if (otro == null || otro == jugador || !otro.isAlive() || otro.isSpectator()) return false;
        if (otro.level() != jugador.level()) return false;
        if (!cfg().verInvisibles && otro.isInvisible()) return false;
        double rango = cfg().alcance;
        return jugador.distanceToSqr(otro) <= rango * rango;
    }

    private static ServerPlayer buscarObjetivo(ServerPlayer jugador, MinecraftServer server) {
        // 1) El jugador al que miras (rayo desde los ojos, sin paredes en medio).
        Vec3 ojos = jugador.getEyePosition();
        Vec3 fin = ojos.add(jugador.getViewVector(1.0f).scale(cfg().alcance));
        ServerPlayer mejor = null;
        double mejorDist = Double.MAX_VALUE;
        for (ServerPlayer otro : server.getPlayerList().getPlayers()) {
            if (!valido(jugador, otro)) continue;
            AABB caja = otro.getBoundingBox().inflate(0.3);
            Optional<Vec3> golpe = caja.clip(ojos, fin);
            if (golpe.isEmpty() && !caja.contains(ojos)) continue;
            double d = golpe.map(ojos::distanceToSqr).orElse(0.0);
            if (d < mejorDist && jugador.hasLineOfSight(otro)) {
                mejor = otro;
                mejorDist = d;
            }
        }
        if (mejor != null) return mejor;

        // 2) Si no, tu ultimo rival PvP durante unos segundos.
        UUID rival = ULTIMO_RIVAL.get(jugador.getUUID());
        Long cuando = TICK_RIVAL.get(jugador.getUUID());
        if (rival == null || cuando == null) return null;
        if (server.getTickCount() - cuando > cfg().segundosRecordarRival * 20L) return null;
        ServerPlayer otro = server.getPlayerList().getPlayer(rival);
        return valido(jugador, otro) ? otro : null;
    }
}
