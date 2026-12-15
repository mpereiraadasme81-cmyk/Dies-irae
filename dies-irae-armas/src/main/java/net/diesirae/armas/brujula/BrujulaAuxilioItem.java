package net.diesirae.armas.brujula;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Brujula de auxilio: te lleva junto a un aliado de tu clan que este en combate.
 *  - Agachado + clic derecho: elige a que aliado en combate ir (va rotando entre ellos).
 *  - Manten clic derecho unos segundos: te teletransporta al elegido (o al mas cercano si no elegiste).
 *  - No funciona si TU estas en combate: no se puede empezar y, si te marcan mientras canalizas, se corta.
 * Combate y clanes vienen del mod de reglas (ObjectShare dies-irae:en_combate y dies-irae:son_aliados).
 */
public class BrujulaAuxilioItem extends Item {
    /** Aliado elegido por cada jugador. */
    private static final Map<UUID, UUID> ELEGIDO = new HashMap<>();

    public BrujulaAuxilioItem(Properties properties) {
        super(properties);
    }

    private static ArmasConfig.BrujulaAuxilio cfg() {
        return DiesIraeArmas.config().brujulaAuxilio;
    }

    public static boolean activa() {
        return cfg().activado && ArmasRegistro.itemsCustomActivos();
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (jugador.isShiftKeyDown()) {
            if (level instanceof ServerLevel && jugador instanceof ServerPlayer sp) elegirSiguiente(sp);
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide()) {
            jugador.startUsingItem(mano);
            return InteractionResult.CONSUME;
        }
        ServerPlayer sp = (ServerPlayer) jugador;
        if (!activa()) return InteractionResult.FAIL;
        String error = motivoBloqueo(sp);
        if (error == null && objetivo(sp) == null) error = "Ningún aliado está en combate";
        if (error != null) {
            sp.sendSystemMessage(Component.literal("✦ " + error).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        ServerPlayer obj = objetivo(sp);
        sp.sendSystemMessage(Component.literal("✦ Canalizando hacia " + obj.getName().getString() + "...")
            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        jugador.startUsingItem(mano);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entidad) {
        return Math.max(1, (int) Math.round(cfg().segundosCanalizar * 20));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entidad) {
        if (level instanceof ServerLevel && entidad instanceof ServerPlayer sp && activa()) {
            teletransportar(sp, stack);
        }
        return stack;
    }

    // ---------------------------------------------------------------- logica

    /** Por que no puedes usar la brujula ahora mismo (null si puedes). */
    private static String motivoBloqueo(ServerPlayer p) {
        Predicate<Entity> combate = enCombate();
        if (combate == null || aliados() == null) return "Hace falta el mod de reglas (combate y clanes)";
        if (combate.test(p)) return "No puedes usarla mientras estás en combate";
        return null;
    }

    /** Aliados (de tu clan, no tu) en combate a los que puedes ir, del mas cercano al mas lejano. */
    private static List<ServerPlayer> candidatos(ServerPlayer p) {
        List<ServerPlayer> lista = new ArrayList<>();
        Predicate<Entity> combate = enCombate();
        BiPredicate<UUID, UUID> aliados = aliados();
        if (combate == null || aliados == null) return lista;
        ArmasConfig.BrujulaAuxilio c = cfg();
        for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers()) {
            if (o == p || o.isSpectator() || !o.isAlive()) continue;
            if (!aliados.test(p.getUUID(), o.getUUID()) || !combate.test(o)) continue;
            boolean mismaDim = o.level() == p.level();
            if (!mismaDim && c.mismaDimension) continue;
            if (mismaDim && c.distanciaMaxima > 0 && o.distanceTo(p) > c.distanciaMaxima) continue;
            lista.add(o);
        }
        lista.sort(Comparator.comparingDouble(o -> o.level() == p.level() ? o.distanceToSqr(p) : Double.MAX_VALUE));
        return lista;
    }

    /** El aliado elegido si sigue valido; si no, el mas cercano. */
    private static ServerPlayer objetivo(ServerPlayer p) {
        List<ServerPlayer> lista = candidatos(p);
        if (lista.isEmpty()) return null;
        UUID elegido = ELEGIDO.get(p.getUUID());
        for (ServerPlayer o : lista) if (o.getUUID().equals(elegido)) return o;
        return lista.get(0);
    }

    private static void elegirSiguiente(ServerPlayer p) {
        List<ServerPlayer> lista = candidatos(p);
        if (lista.isEmpty()) {
            ELEGIDO.remove(p.getUUID());
            p.sendSystemMessage(Component.literal("✦ Ningún aliado está en combate").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        UUID actual = ELEGIDO.get(p.getUUID());
        int i = 0;
        for (int k = 0; k < lista.size(); k++) if (lista.get(k).getUUID().equals(actual)) { i = (k + 1) % lista.size(); break; }
        ServerPlayer o = lista.get(i);
        ELEGIDO.put(p.getUUID(), o.getUUID());
        String donde = o.level() == p.level() ? (int) o.distanceTo(p) + " m" : "otra dimensión";
        p.sendSystemMessage(Component.literal("✦ Destino: " + o.getName().getString() + " (" + donde + ") · " + (i + 1) + "/" + lista.size())
            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4f, 1.6f);
    }

    private static void teletransportar(ServerPlayer p, ItemStack stack) {
        String error = motivoBloqueo(p);
        ServerPlayer obj = error == null ? objetivo(p) : null;
        if (error == null && obj == null) error = "Tu aliado ya no está en combate";
        if (error != null) {
            p.sendSystemMessage(Component.literal("✦ " + error).withStyle(ChatFormatting.RED), true);
            return;
        }
        ServerLevel origen = p.level();
        double ox = p.getX(), oy = p.getY(), oz = p.getZ();
        origen.sendParticles(ParticleTypes.REVERSE_PORTAL, ox, oy + 1, oz, 50, 0.4, 0.8, 0.4, 0.05);
        origen.playSound(null, ox, oy, oz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
        if (obj.level() != p.level()) {
            // Entre dimensiones solo si la config lo permite (mismaDimension = false).
            p.teleportTo(obj.level(), obj.getX(), obj.getY(), obj.getZ(), java.util.Set.of(), p.getYRot(), p.getXRot(), true);
        } else {
            p.teleportTo(obj.getX(), obj.getY(), obj.getZ());
        }
        p.fallDistance = 0;
        ServerLevel destino = p.level();
        destino.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 50, 0.4, 0.8, 0.4, 0.05);
        destino.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
        obj.sendSystemMessage(Component.literal("✦ " + p.getName().getString() + " llegó a ayudarte").withStyle(ChatFormatting.GREEN), true);
        p.sendSystemMessage(Component.literal("✦ Llegaste junto a " + obj.getName().getString()).withStyle(ChatFormatting.GREEN), true);
        ArmasConfig.BrujulaAuxilio c = cfg();
        if (c.durabilidadPorUso > 0) stack.hurtAndBreak(c.durabilidadPorUso, p,
            p.getUsedItemHand() == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
        int ticks = (int) Math.round(c.segundosCooldown * 20);
        if (ticks > 0) p.getCooldowns().addCooldown(stack, ticks);
    }

    // ---------------------------------------------------------------- canalizar

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BrujulaAuxilioItem::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ELEGIDO.remove(handler.getPlayer().getUUID()));
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isUsingItem() || !p.getUseItem().is(ArmasRegistro.BRUJULA_AUXILIO)) continue;
            String error = motivoBloqueo(p);
            if (error == null && objetivo(p) == null) error = "Tu aliado ya no está en combate";
            if (error != null) {
                p.stopUsingItem();
                p.sendSystemMessage(Component.literal("✦ Canalización cortada: " + error.toLowerCase()).withStyle(ChatFormatting.RED), true);
                continue;
            }
            if (server.getTickCount() % 2 == 0) {
                p.level().sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 6, 0.5, 0.8, 0.5, 0.4);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Predicate<Entity> enCombate() {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:en_combate");
        return o instanceof Predicate<?> pr ? (Predicate<Entity>) pr : null;
    }

    @SuppressWarnings("unchecked")
    private static BiPredicate<UUID, UUID> aliados() {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        return o instanceof BiPredicate<?, ?> b ? (BiPredicate<UUID, UUID>) b : null;
    }
}
