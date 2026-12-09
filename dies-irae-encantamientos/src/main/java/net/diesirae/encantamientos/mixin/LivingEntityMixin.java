package net.diesirae.encantamientos.mixin;

import net.diesirae.encantamientos.efectos.Desangrado;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Toda la curacion pasa por heal(): el Desangrado la reduce. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float diesirae$desangrado(float cantidad) {
        return Desangrado.reducirCuracion((LivingEntity) (Object) this, cantidad);
    }
}
