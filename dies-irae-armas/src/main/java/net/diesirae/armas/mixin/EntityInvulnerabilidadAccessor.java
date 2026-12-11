package net.diesirae.armas.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** En 26.3 invulnerableTime es privado: el encantamiento Rebote lo pone a 0 antes de cada golpe extra. */
@Mixin(Entity.class)
public interface EntityInvulnerabilidadAccessor {
    @Accessor("invulnerableTime")
    void diesirae$setInvulnerableTime(int ticks);
}
