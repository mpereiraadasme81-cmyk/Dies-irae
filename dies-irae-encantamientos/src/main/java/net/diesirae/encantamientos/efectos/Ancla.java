package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Ancla (tridente): al golpear (cuerpo a cuerpo, con la embestida de Riptide o con el tridente lanzado) el objetivo
 * queda "Anclado" unos segundos: no puede usar Riptide, perlas de ender (tag diesirae:bloqueado_por_ancla) ni planear
 * con elitros. Es un efecto de verdad (icono, se sincroniza con el cliente, la leche lo quita).
 */
public final class Ancla {
    public static Holder<MobEffect> ANCLADO;
    public static final TagKey<Item> BLOQUEADOS = TagKey.create(Registries.ITEM,
        Identifier.fromNamespaceAndPath("diesirae", "bloqueado_por_ancla"));

    private Ancla() {}

    static class EfectoAnclado extends MobEffect {
        EfectoAnclado() {
            super(MobEffectCategory.HARMFUL, 0x2E3F5C);
        }
    }

    private static net.diesirae.encantamientos.config.EncantamientosConfig.Ancla cfg() {
        return DiesIraeEncantamientos.config().ancla;
    }

    public static void register() {
        ANCLADO = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            Identifier.fromNamespaceAndPath("diesirae", "anclado"), new EfectoAnclado());

        ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
            if (!cfg().activado || bloqueado || dano <= 0) return;
            if (!(fuente.getEntity() instanceof LivingEntity atacante) || atacante == victima) return;
            if (cfg().soloContraJugadores && !(victima instanceof Player)) return;
            ItemStack arma = fuente.getWeaponItem();
            if (arma == null || Encantamientos.nivel(victima.level(), arma, Encantamientos.ANCLA) <= 0) return;
            boolean yaEstaba = victima.hasEffect(ANCLADO);
            victima.addEffect(new MobEffectInstance(ANCLADO, Math.max(1, cfg().segundos) * 20, 0, false, true, true), atacante);
            if (!yaEstaba && victima instanceof ServerPlayer jugador) avisar(jugador);
        });

        // Perlas: se bloquean en cliente y servidor (el efecto se sincroniza), asi no se ve ni el lanzamiento.
        UseItemCallback.EVENT.register((jugador, nivel, mano) -> {
            if (!bloqueaPerlas(jugador, jugador.getItemInHand(mano))) return InteractionResult.PASS;
            if (jugador instanceof ServerPlayer sp) avisar(sp);
            return InteractionResult.FAIL;
        });
    }

    private static void avisar(ServerPlayer jugador) {
        jugador.connection.send(new ClientboundSetActionBarTextPacket(
            Component.translatable("mensaje.diesirae.anclado").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD)));
    }

    public static boolean anclado(LivingEntity e) {
        return ANCLADO != null && cfg().activado && e.hasEffect(ANCLADO);
    }

    private static boolean bloqueaPerlas(Player jugador, ItemStack stack) {
        return cfg().bloquearPerlas && anclado(jugador) && stack.is(BLOQUEADOS);
    }

    /** Lo usa el mixin del tridente: sin Riptide mientras esta anclado. */
    public static boolean bloqueaRiptide(LivingEntity e) {
        return cfg().bloquearRiptide && anclado(e);
    }

    /** Jabalina: tampoco puede teletransportarse a su lanza (cuenta como una perla). Avisa si lo bloquea. */
    public static boolean bloqueaTeleport(LivingEntity e) {
        boolean si = cfg().bloquearPerlas && anclado(e);
        if (si && e instanceof ServerPlayer jugador) avisar(jugador);
        return si;
    }

    /** Lo usa el mixin de LivingEntity: sin planear con elitros mientras esta anclado. */
    public static boolean bloqueaElitros(LivingEntity e) {
        return cfg().bloquearElitros && anclado(e);
    }
}
