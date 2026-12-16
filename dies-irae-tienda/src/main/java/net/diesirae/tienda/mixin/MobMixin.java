package net.diesirae.tienda.mixin;

import net.diesirae.tienda.Puntos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marca los mobs que salen de un spawner para que no den Esencia (la marca se guarda con el mob). */
@Mixin(Mob.class)
public abstract class MobMixin {
    @Inject(method = "finalizeSpawn", at = @At("HEAD"))
    private void tienda$marcarSpawner(ServerLevelAccessor nivel, DifficultyInstance dificultad, EntitySpawnReason razon,
                                      SpawnGroupData datos, CallbackInfoReturnable<SpawnGroupData> cir) {
        if (razon == EntitySpawnReason.SPAWNER) ((Mob) (Object) this).addTag(Puntos.MARCA_SPAWNER);
    }
}
