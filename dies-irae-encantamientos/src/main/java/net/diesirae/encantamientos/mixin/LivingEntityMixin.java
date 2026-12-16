package net.diesirae.encantamientos.mixin;

import net.diesirae.encantamientos.efectos.Ancla;
import net.diesirae.encantamientos.efectos.Desangrado;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** Toda la curacion pasa por heal(): el Desangrado la reduce. */
    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float diesirae$desangrado(float cantidad) {
        return Desangrado.reducirCuracion((LivingEntity) (Object) this, cantidad);
    }

    /** Ancla: sin planear con elitros (se comprueba cada tick en cliente y servidor, asi que tambien corta el vuelo). */
    @Inject(method = "canGlide", at = @At("HEAD"), cancellable = true)
    private void diesirae$anclaSinElitros(CallbackInfoReturnable<Boolean> cir) {
        if (Ancla.bloqueaElitros((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }
}
