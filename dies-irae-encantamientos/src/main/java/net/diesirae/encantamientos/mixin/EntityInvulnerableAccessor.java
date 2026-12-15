package net.diesirae.encantamientos.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** invulnerableTime es privado: Sangria lo pone a 0 para que la explosion no se la coma la invulnerabilidad del golpe. */
@Mixin(Entity.class)
public interface EntityInvulnerableAccessor {
    @Accessor("invulnerableTime")
    void diesirae$encSetInvulnerableTime(int ticks);
}
