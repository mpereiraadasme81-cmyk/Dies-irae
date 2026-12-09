package net.diesirae.reglas.objetos;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.diesirae.reglas.clanes.Clanes;
import net.diesirae.reglas.red.StatsRivalPayload;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Ojo del Juicio: un catalejo vanilla con nombre y marca en custom_data {"diesirae_objeto": "ojo_del_juicio"}.
 * Mientras lo llevas en cualquier hueco del inventario ves las stats del jugador al que miras.
 * Si no miras a nadie, sigue mostrando a tu ultimo rival PvP unos segundos.
 *  - Con el mod de cliente dies-irae-hud: se le manda {@link StatsRivalPayload} y el cliente dibuja un panel
 *    (vida, absorcion, armadura, equipo con durabilidad y efectos).
 *  - Sin el mod: una barra de jefe que solo ve el, con vida, armadura, totem y efectos.
 */
public final class OjoDelJuicio {
    public static final String MARCA = "diesirae_objeto";
    public static final String ID = "ojo_del_juicio";
    private static final int CADA_TICKS = 4;

    private static final Map<UUID, ServerBossEvent> BARRAS = new HashMap<>();
    /** Ultimo rival PvP de cada jugador y tick en que se le pego o nos pego. */
    private static final Map<UUID, UUID> ULTIMO_RIVAL = new HashMap<>();
    private static final Map<UUID, Long> TICK_RIVAL = new HashMap<>();
    /** Jugadores con el mod de cliente a los que se les esta mostrando el panel. */
    private static final Set<UUID> PANEL_VISIBLE = new HashSet<>();

    private OjoDelJuicio() {}

    /** El mod de episodios puede apagar los items custom (episodio 2) sin depender de este jar. */
    private static boolean itemsCustomActivos() {
        Object o = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
        return !(o instanceof BooleanSupplier s) || s.getAsBoolean();
    }

    private static ReglasConfig.OjoDelJuicio cfg() {
        return DiesIraeReglas.config().ojoDelJuicio;
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(StatsRivalPayload.TYPE, StatsRivalPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(OjoDelJuicio::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(OjoDelJuicio::alRecibirDano);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            ServerBossEvent barra = BARRAS.remove(id);
            if (barra != null) barra.removeAllPlayers();
            ULTIMO_RIVAL.remove(id);
            TICK_RIVAL.remove(id);
            PANEL_VISIBLE.remove(id);
        });
    }

    public static boolean esOjo(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        return datos != null && ID.equals(datos.copyTag().getStringOr(MARCA, ""));
    }

    public static boolean lleva(ServerPlayer jugador) {
        Inventory inv = jugador.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (esOjo(inv.getItem(i))) return true;
        }
        return false;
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
        boolean activos = cfg().activado && itemsCustomActivos();
        for (ServerPlayer jugador : server.getPlayerList().getPlayers()) {
            ServerPlayer objetivo = null;
            if (activos && !jugador.isSpectator() && lleva(jugador)) {
                objetivo = buscarObjetivo(jugador, server);
            }
            boolean conMod = ServerPlayNetworking.canSend(jugador, StatsRivalPayload.TYPE);
            if (objetivo == null || conMod) ocultarBarra(jugador);
            if (conMod) {
                if (objetivo != null) {
                    ServerPlayNetworking.send(jugador, stats(jugador, objetivo));
                    PANEL_VISIBLE.add(jugador.getUUID());
                } else if (PANEL_VISIBLE.remove(jugador.getUUID())) {
                    ServerPlayNetworking.send(jugador, StatsRivalPayload.oculto());
                }
            } else if (objetivo != null) {
                mostrar(jugador, objetivo);
            }
        }
    }

    private static void ocultarBarra(ServerPlayer jugador) {
        ServerBossEvent barra = BARRAS.get(jugador.getUUID());
        if (barra != null) barra.setVisible(false);
    }

    private static final EquipmentSlot[] HUECOS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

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
                efectos.add(new StatsRivalPayload.Efecto(e.getEffect(), e.getAmplifier(),
                    e.isInfiniteDuration() ? -1 : e.getDuration()));
            }
        }
        return new StatsRivalPayload(true, objetivo.getName().getString(),
            Clanes.sonAliados(jugador.getUUID(), objetivo.getUUID()),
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

    private static void mostrar(ServerPlayer jugador, ServerPlayer objetivo) {
        float vida = objetivo.getHealth();
        float max = Math.max(1f, objetivo.getMaxHealth());
        float fraccion = Math.max(0f, Math.min(1f, vida / max));

        MutableComponent texto = Component.literal(objetivo.getName().getString()).withStyle(ChatFormatting.WHITE);
        texto.append(Component.literal("  ❤ " + num(vida) + "/" + num(max)).withStyle(ChatFormatting.RED));
        float absorcion = objetivo.getAbsorptionAmount();
        if (absorcion > 0) texto.append(Component.literal(" +" + num(absorcion)).withStyle(ChatFormatting.GOLD));
        texto.append(Component.literal("  🛡 " + objetivo.getArmorValue()).withStyle(ChatFormatting.AQUA));
        if (cfg().mostrarTotem && (objetivo.getMainHandItem().is(Items.TOTEM_OF_UNDYING)
                || objetivo.getOffhandItem().is(Items.TOTEM_OF_UNDYING))) {
            texto.append(Component.literal("  Tótem").withStyle(ChatFormatting.YELLOW));
        }
        if (cfg().mostrarEfectos) {
            int n = 0;
            for (MobEffectInstance efecto : objetivo.getActiveEffects()) {
                if (!efecto.isVisible() && !efecto.showIcon()) continue;
                if (n >= cfg().maxEfectos) {
                    texto.append(Component.literal(" …").withStyle(ChatFormatting.GRAY));
                    break;
                }
                texto.append(Component.literal(n == 0 ? "  | " : ", ").withStyle(ChatFormatting.GRAY));
                MutableComponent nombre = efecto.getEffect().value().getDisplayName().copy();
                int nivel = efecto.getAmplifier() + 1;
                if (nivel > 1) nombre.append(" ").append(Component.translatable("enchantment.level." + nivel));
                texto.append(nombre.withStyle(ChatFormatting.LIGHT_PURPLE));
                n++;
            }
        }

        BossEvent.BossBarColor color = fraccion > 0.5f ? BossEvent.BossBarColor.GREEN
            : fraccion > 0.25f ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;

        ServerBossEvent barra = BARRAS.computeIfAbsent(jugador.getUUID(), u -> {
            ServerBossEvent b = new ServerBossEvent(UUID.randomUUID(), texto, color, BossEvent.BossBarOverlay.NOTCHED_10);
            b.addPlayer(jugador);
            return b;
        });
        barra.setName(texto);
        barra.setColor(color);
        barra.setProgress(fraccion);
        barra.setVisible(true);
    }

    private static String num(float f) {
        return f == Math.floor(f) ? String.valueOf((int) f) : String.format(Locale.ROOT, "%.1f", f);
    }
}
