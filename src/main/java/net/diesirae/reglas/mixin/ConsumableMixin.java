package net.diesirae.reglas.mixin;

import net.diesirae.reglas.pociones.Pociones;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Al terminar de beber/comer algo: activa las pociones propias (y la leche las quita). */
@Mixin(Consumable.class)
public abstract class ConsumableMixin {
    @Inject(method = "onConsume", at = @At("HEAD"))
    private void diesirae$pociones(Level level, LivingEntity entidad, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (!level.isClientSide()) Pociones.alConsumir(entidad, stack);
    }
}
