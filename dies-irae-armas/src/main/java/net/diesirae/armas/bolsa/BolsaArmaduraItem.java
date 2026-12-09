package net.diesirae.armas.bolsa;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;

/**
 * Bolsa de armadura: guarda un juego de armadura (casco, pechera, pantalones y botas).
 *  - Clic derecho con ella en la mano: intercambia al instante la armadura puesta con la guardada.
 *    Con la bolsa vacia, te quita la armadura y la guarda.
 *  - En el inventario: clic derecho con una pieza de armadura sobre la bolsa la mete en su hueco;
 *    clic derecho con el cursor vacio saca una pieza.
 * Las piezas con Maldicion de ligamiento no se quitan (como en vanilla).
 * El contenido va en el componente minecraft:container, asi que se ve en la descripcion del objeto.
 */
public class BolsaArmaduraItem extends Item {
    /** Orden de los huecos dentro de la bolsa. */
    public static final EquipmentSlot[] HUECOS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public BolsaArmaduraItem(Properties properties) {
        super(properties);
    }

    private static NonNullList<ItemStack> leer(ItemStack bolsa) {
        NonNullList<ItemStack> piezas = NonNullList.withSize(HUECOS.length, ItemStack.EMPTY);
        bolsa.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(piezas);
        return piezas;
    }

    private static void guardar(ItemStack bolsa, NonNullList<ItemStack> piezas) {
        bolsa.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(piezas));
    }

    /** Hueco de la bolsa donde va esta pieza, o -1 si no es armadura. */
    public static int hueco(ItemStack pieza) {
        if (pieza.isEmpty() || pieza.getCount() != 1) return -1;
        Equippable eq = pieza.get(DataComponents.EQUIPPABLE);
        if (eq == null) return -1;
        for (int i = 0; i < HUECOS.length; i++) {
            if (HUECOS[i] == eq.slot()) return i;
        }
        return -1;
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        ItemStack bolsa = jugador.getItemInHand(mano);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!DiesIraeArmas.config().bolsaArmadura.activado || !ArmasRegistro.itemsCustomActivos()) return InteractionResult.FAIL;

        NonNullList<ItemStack> guardadas = leer(bolsa);
        boolean cambio = false;
        for (int i = 0; i < HUECOS.length; i++) {
            EquipmentSlot hueco = HUECOS[i];
            ItemStack puesta = jugador.getItemBySlot(hueco);
            ItemStack guardada = guardadas.get(i);
            if (puesta.isEmpty() && guardada.isEmpty()) continue;
            if (!puesta.isEmpty() && !jugador.isCreative()
                && EnchantmentHelper.has(puesta, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) continue;
            jugador.setItemSlot(hueco, guardada);
            guardadas.set(i, puesta);
            cambio = true;
        }
        if (!cambio) return InteractionResult.FAIL;
        guardar(bolsa, guardadas);
        level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
            SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 1.0f, 1.2f);
        level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
            SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.8f, 0.9f);
        int ticks = (int) Math.round(DiesIraeArmas.config().bolsaArmadura.segundosCooldown * 20);
        if (ticks > 0) jugador.getCooldowns().addCooldown(bolsa, ticks);
        return InteractionResult.SUCCESS;
    }

    /** Clic derecho sobre la bolsa en el inventario: meter la pieza que llevas en el cursor, o sacar una. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack bolsa, ItemStack cursor, Slot slot, ClickAction accion,
                                            Player jugador, SlotAccess enCursor) {
        if (accion != ClickAction.SECONDARY || !slot.allowModification(jugador)) return false;
        NonNullList<ItemStack> guardadas = leer(bolsa);
        if (cursor.isEmpty()) {
            for (int i = 0; i < HUECOS.length; i++) {
                if (!guardadas.get(i).isEmpty()) {
                    enCursor.set(guardadas.get(i));
                    guardadas.set(i, ItemStack.EMPTY);
                    guardar(bolsa, guardadas);
                    jugador.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8f, 1.0f);
                    return true;
                }
            }
            return false;
        }
        int i = hueco(cursor);
        if (i < 0 || !guardadas.get(i).isEmpty()) return false;
        guardadas.set(i, cursor.copy());
        enCursor.set(ItemStack.EMPTY);
        guardar(bolsa, guardadas);
        jugador.playSound(SoundEvents.BUNDLE_INSERT, 0.8f, 1.0f);
        return true;
    }
}
