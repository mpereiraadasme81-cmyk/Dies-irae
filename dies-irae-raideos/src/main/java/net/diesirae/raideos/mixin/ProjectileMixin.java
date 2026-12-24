package net.diesirae.raideos.mixin;

import net.diesirae.raideos.Explosivos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableBallProjectile;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cohete de asedio: al chocar explota en vez de comportarse como una bola de nieve. */
@Mixin(ThrowableBallProjectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true)
    private void diesirae$cohete(HitResult hit, CallbackInfo ci) {
        Projectile self = (Projectile) (Object) this;
        if (self.level().isClientSide() || !self.entityTags().contains(Explosivos.TAG_COHETE)) return;
        BlockPos bloque = hit instanceof BlockHitResult bh ? bh.getBlockPos() : BlockPos.containing(hit.getLocation());
        Explosivos.impactoCohete(self, hit.getLocation(), bloque);
        ci.cancel();
    }
}
