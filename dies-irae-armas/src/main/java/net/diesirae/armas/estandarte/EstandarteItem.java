package net.diesirae.armas.estandarte;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Estandarte del heroe: arma de apoyo a dos manos.
 *  - Mientras lo llevas en la mano principal la otra mano tiene que ir vacia (lo que haya se guarda en el inventario).
 *    No se puede llevar en la mano secundaria.
 *  - Manten clic derecho para alzarlo; al terminar, tus aliados (tu clan, del mod de reglas) que esten cerca
 *    reciben los buffos de la config. Despues tiene cooldown.
 */
public class EstandarteItem extends Item {
    public EstandarteItem(Properties properties) {
        super(properties);
    }

    private static ArmasConfig.Estandarte cfg() {
        return DiesIraeArmas.config().estandarte;
    }

    public static boolean activo() {
        return cfg().activado && ArmasRegistro.itemsCustomActivos();
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (mano != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
        if (!level.isClientSide() && !activo()) return InteractionResult.FAIL;
        jugador.startUsingItem(mano);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entidad) {
        return Math.max(1, (int) Math.round(cfg().segundosAlzar * 20));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        // Brazo en alto, como al cargar un tridente: "alzar" el estandarte.
        return ItemUseAnimation.TRIDENT;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entidad) {
        if (level instanceof ServerLevel nivel && entidad instanceof ServerPlayer portador && activo()) {
            alzar(nivel, portador, stack);
        }
        return stack;
    }

    private static void alzar(ServerLevel nivel, ServerPlayer portador, ItemStack stack) {
        ArmasConfig.Estandarte c = cfg();
        List<MobEffectInstance> efectos = efectos(c);
        double r2 = c.radio * c.radio;
        int afectados = 0;
        for (ServerPlayer p : nivel.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            if (p.distanceToSqr(portador) > r2) continue;
            boolean esPortador = p == portador;
            if (esPortador ? !c.incluirPortador : !sonAliados(portador.getUUID(), p.getUUID())) continue;
            for (MobEffectInstance e : efectos) p.addEffect(new MobEffectInstance(e), portador);
            nivel.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY(1.0), p.getZ(), 12, 0.4, 0.6, 0.4, 0.0);
            if (!esPortador) {
                afectados++;
                p.sendSystemMessage(Component.literal("⚑ " + portador.getName().getString() + " alzó el Estandarte del héroe")
                    .withStyle(ChatFormatting.GOLD), true);
            }
        }
        // Anillo de particulas que marca el area.
        int puntos = Math.max(24, (int) (c.radio * 6));
        for (int i = 0; i < puntos; i++) {
            double a = 2 * Math.PI * i / puntos;
            nivel.sendParticles(ParticleTypes.END_ROD, portador.getX() + Math.cos(a) * c.radio, portador.getY() + 0.2,
                portador.getZ() + Math.sin(a) * c.radio, 1, 0, 0.05, 0, 0.0);
        }
        nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, portador.getX(), portador.getY(2.2), portador.getZ(), 40, 0.3, 0.6, 0.3, 0.3);
        nivel.playSound(null, portador.getX(), portador.getY(), portador.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 1.5f, 1.2f);
        portador.sendSystemMessage(Component.literal("⚑ Estandarte alzado: " + afectados + (afectados == 1 ? " aliado" : " aliados"))
            .withStyle(ChatFormatting.GOLD), true);
        if (c.durabilidadPorUso > 0) stack.hurtAndBreak(c.durabilidadPorUso, portador, EquipmentSlot.MAINHAND);
        int ticks = (int) Math.round(c.segundosCooldown * 20);
        if (ticks > 0) portador.getCooldowns().addCooldown(stack, ticks);
    }

    private static List<MobEffectInstance> efectos(ArmasConfig.Estandarte c) {
        List<MobEffectInstance> lista = new ArrayList<>();
        if (c.efectos == null) return lista;
        for (ArmasConfig.Estandarte.Efecto e : c.efectos) {
            if (e == null || e.id == null) continue;
            Identifier id = Identifier.tryParse(e.id);
            if (id == null) continue;
            Holder<MobEffect> efecto = BuiltInRegistries.MOB_EFFECT.get(id).orElse(null);
            if (efecto == null) {
                DiesIraeArmas.LOGGER.warn("Estandarte: efecto desconocido {}", e.id);
                continue;
            }
            lista.add(new MobEffectInstance(efecto, (int) Math.round(e.segundos * 20), Math.max(0, e.nivel - 1), false, true, true));
        }
        return lista;
    }

    /** Clanes del mod de reglas (ObjectShare). Sin ese mod nadie es aliado de nadie. */
    @SuppressWarnings("unchecked")
    private static boolean sonAliados(UUID a, UUID b) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        return o instanceof BiPredicate<?, ?> p && ((BiPredicate<UUID, UUID>) p).test(a, b);
    }

    // ---------------------------------------------------------------- dos manos

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(EstandarteItem::tick);
    }

    private static void tick(MinecraftServer server) {
        if (!cfg().dosManos) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            ItemStack secundaria = p.getOffhandItem();
            if (secundaria.isEmpty()) continue;
            boolean estandarteEnSecundaria = secundaria.is(ArmasRegistro.ESTANDARTE);
            if (!estandarteEnSecundaria && !p.getMainHandItem().is(ArmasRegistro.ESTANDARTE)) continue;
            // Saca lo de la mano secundaria al inventario (o al suelo si no cabe).
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            if (!p.getInventory().add(secundaria) || !secundaria.isEmpty()) {
                if (!secundaria.isEmpty()) p.drop(secundaria, false);
            }
            p.sendSystemMessage(Component.literal(estandarteEnSecundaria
                    ? "El Estandarte del héroe se lleva en la mano principal"
                    : "El Estandarte del héroe ocupa las dos manos")
                .withStyle(ChatFormatting.YELLOW), true);
        }
    }
}
