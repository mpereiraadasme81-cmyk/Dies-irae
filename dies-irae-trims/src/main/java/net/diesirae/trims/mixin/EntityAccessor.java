package net.diesirae.trims.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** invulnerableTime es privado en 26.x: Vex solo esquiva golpes que de verdad iban a entrar. */
@Mixin(Entity.class)
public interface EntityAccessor {
    @Accessor("invulnerableTime")
    int diesirae$getInvulnerableTime();
}
