package net.diesirae.encantamientos.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * En 26.4 la invulnerabilidad tras un golpe es LivingEntity.damageCooldownTime (ya no Entity.invulnerableTime).
 * Sangria la pone a 0 para que la explosion no se la coma el golpe que acaba de entrar.
 */
@Mixin(LivingEntity.class)
public interface EntityInvulnerableAccessor {
    @Accessor("damageCooldownTime")
    void diesirae$encSetInvulnerableTime(int ticks);
}
