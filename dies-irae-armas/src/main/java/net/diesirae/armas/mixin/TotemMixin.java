package net.diesirae.armas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.diesirae.armas.totem.Totems;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla recorre las dos manos buscando un objeto con DEATH_PROTECTION. Si el totem de esa mano no vale
 * contra este tipo de dano (PvE / PvP) se hace como si no lo tuviera y se prueba la otra mano.
 */
@Mixin(LivingEntity.class)
public abstract class TotemMixin {
    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
    private Object diesirae$totemSegunCombate(ItemStack stack, DataComponentType<?> tipo, Operation<Object> original, DamageSource fuente) {
        Object valor = original.call(stack, tipo);
        if (valor != null && tipo == DataComponents.DEATH_PROTECTION
            && !Totems.puedeSalvar((LivingEntity) (Object) this, stack, fuente)) return null;
        return valor;
    }
}
