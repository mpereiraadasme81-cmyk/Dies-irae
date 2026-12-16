package net.diesirae.practica.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Para cambiarle la IA al zombi: los dos selectores son protected. */
@Mixin(Mob.class)
public interface MobAccessor {
    @Accessor("goalSelector")
    GoalSelector diesirae$goalSelector();

    @Accessor("targetSelector")
    GoalSelector diesirae$targetSelector();
}
