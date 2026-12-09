package net.diesirae.tormenta.mixin;

import net.diesirae.tormenta.Tormenta;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** La radiacion reduce toda la curacion del jugador (comida, regeneracion, manzanas, pociones). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float diesirae$tormentaCuracion(float cantidad) {
        if ((Object) this instanceof ServerPlayer p) return cantidad * Tormenta.factorCuracion(p);
        return cantidad;
    }
}
