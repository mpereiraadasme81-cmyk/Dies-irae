package net.diesirae.trims.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.diesirae.trims.Efectos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    /** Oro: despues de comer una manzana dorada, mas Regeneracion. */
    @WrapMethod(method = "finishUsingItem")
    private ItemStack diesirae$trimsManzana(Level nivel, LivingEntity entidad, Operation<ItemStack> original) {
        ItemStack self = (ItemStack) (Object) this;
        boolean dorada = self.is(Items.GOLDEN_APPLE) || self.is(Items.ENCHANTED_GOLDEN_APPLE);
        ItemStack resultado = original.call(nivel, entidad);
        if (dorada) Efectos.manzanaDorada(entidad);
        return resultado;
    }

    /** Diamante: la pieza con trim de diamante pierde menos durabilidad. Es la variante a la que acaban llegando todas. */
    @ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int diesirae$trimsDurabilidad(int dano) {
        return Efectos.durabilidad((ItemStack) (Object) this, dano);
    }
}
