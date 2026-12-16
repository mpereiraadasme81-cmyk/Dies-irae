package net.diesirae.armas.manzana;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Manzana de cabeza dorada (diesirae:manzana_cabeza_dorada): cabeza de jugador + 8 lingotes de oro.
 *
 * Pensada para ultra late game con regeneracion natural: la vida lenta ya la da la regeneracion,
 * asi que esta manzana da lo que falta en una pelea: cura al instante, se come rapido, llena la
 * saturacion (lo que dispara la regeneracion natural rapida), absorcion y limpia efectos negativos.
 * Al craftearla guarda de quien era la cabeza (se ve en la descripcion).
 */
public class ManzanaCabezaItem extends Item {
    static final String CLAVE_UUID = "diesirae_cabeza_uuid";
    static final String CLAVE_NOMBRE = "diesirae_cabeza_nombre";

    public ManzanaCabezaItem(Properties properties) {
        super(properties);
    }

    private static ArmasConfig.ManzanaCabeza cfg() {
        return DiesIraeArmas.config().manzanaCabeza;
    }

    private static boolean activa() {
        return cfg().activado && ArmasRegistro.itemsCustomActivos();
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        ItemStack stack = jugador.getItemInHand(mano);
        if (activa() && cfg().bloquearPropiaCabeza && esSuCabeza(stack, jugador)) {
            if (jugador instanceof ServerPlayer sp)
                sp.sendSystemMessage(Component.literal("☠ No puedes comerte tu propia cabeza").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        return super.use(level, jugador, mano);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entidad) {
        // Se copia antes de comer: super() reduce el stack.
        ItemStack copia = stack.copy();
        ItemStack resultado = super.finishUsingItem(stack, level, entidad);
        if (level instanceof ServerLevel nivel && entidad instanceof ServerPlayer p && activa()) aplicar(nivel, p, copia);
        return resultado;
    }

    private static void aplicar(ServerLevel nivel, ServerPlayer p, ItemStack stack) {
        ArmasConfig.ManzanaCabeza c = cfg();
        if (c.quitarEfectosNegativos) {
            List<Holder<MobEffect>> malos = new ArrayList<>();
            for (MobEffectInstance e : p.getActiveEffects())
                if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) malos.add(e.getEffect());
            for (Holder<MobEffect> e : malos) p.removeEffect(e);
        }
        for (MobEffectInstance e : efectos(c)) p.addEffect(e);
        if (c.curacionInstantanea > 0) p.heal((float) c.curacionInstantanea);
        if (c.llenarSaturacion) {
            var comida = p.getFoodData();
            // La saturacion nunca puede superar al nivel de comida.
            comida.setSaturation(comida.getFoodLevel());
        }
        int ticks = (int) Math.round(c.segundosCooldown * 20);
        if (ticks > 0) p.getCooldowns().addCooldown(stack, ticks);
        nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1.0, p.getZ(), 20, 0.4, 0.6, 0.4, 0.15);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    private static List<MobEffectInstance> efectos(ArmasConfig.ManzanaCabeza c) {
        List<MobEffectInstance> lista = new ArrayList<>();
        if (c.efectos == null) return lista;
        for (ArmasConfig.Estandarte.Efecto e : c.efectos) {
            if (e == null || e.id == null) continue;
            Identifier id = Identifier.tryParse(e.id);
            Holder<MobEffect> efecto = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id).orElse(null);
            if (efecto == null) {
                DiesIraeArmas.LOGGER.warn("Manzana de cabeza: efecto desconocido {}", e.id);
                continue;
            }
            lista.add(new MobEffectInstance(efecto, (int) Math.round(e.segundos * 20), Math.max(0, e.nivel - 1), false, true, true));
        }
        return lista;
    }

    private static boolean esSuCabeza(ItemStack stack, Player jugador) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String uuid = tag.getStringOr(CLAVE_UUID, "");
        return !uuid.isEmpty() && uuid.equals(jugador.getUUID().toString());
    }

    /** Al craftear: copia de quien era la cabeza que hay en la mesa (aun no se ha consumido). */
    @Override
    public void onCraftedBy(ItemStack stack, Player jugador) {
        super.onCraftedBy(stack, jugador);
        if (jugador.level().isClientSide() || jugador.containerMenu == null) return;
        for (Slot slot : jugador.containerMenu.slots) {
            if (!(slot.container instanceof CraftingContainer)) continue;
            ItemStack cabeza = slot.getItem();
            if (!cabeza.is(Items.PLAYER_HEAD)) continue;
            ResolvableProfile perfil = cabeza.get(DataComponents.PROFILE);
            if (perfil == null) continue;
            marcarDuenio(stack, perfil);
            return;
        }
    }

    public static void marcarDuenio(ItemStack stack, ResolvableProfile perfil) {
        var gp = perfil.partialProfile();
        UUID uuid = gp.id();
        String nombre = gp.name();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (uuid != null && !uuid.equals(net.minecraft.util.Util.NIL_UUID)) tag.putString(CLAVE_UUID, uuid.toString());
            if (nombre != null && !nombre.isEmpty()) tag.putString(CLAVE_NOMBRE, nombre);
        });
        if (nombre == null || nombre.isEmpty()) return;
        List<Component> lineas = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lineas.add(0, Component.translatable("item.diesirae.manzana_cabeza_dorada.de", nombre)
            .withStyle(ChatFormatting.GOLD).withStyle(s -> s.withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(lineas));
    }
}
