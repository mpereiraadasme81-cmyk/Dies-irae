package net.diesirae.raideos.mixin;

import net.diesirae.raideos.DiesIraeRaideos;
import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.VidaBloques;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Las explosiones vanilla no rompen bloques de bases (creepers, camas, ghasts, withers...).
 * La TNT les quita un poco de vida en vez de romperlos.
 */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
    @Shadow public abstract ServerLevel level();
    @Shadow public abstract Vec3 center();
    @Shadow public abstract float radius();
    @Shadow public abstract Entity getDirectSourceEntity();

    @Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
    private void diesirae$protegerBases(CallbackInfoReturnable<List<BlockPos>> cir) {
        if (Nucleos.todos().isEmpty()) return;
        ServerLevel level = level();
        List<BlockPos> quedan = new ArrayList<>();
        boolean tnt = getDirectSourceEntity() instanceof PrimedTnt;
        ServerPlayer causante = null;
        if (tnt && ((PrimedTnt) getDirectSourceEntity()).getOwner() instanceof ServerPlayer sp) causante = sp;
        double danoTnt = DiesIraeRaideos.config().dano.tnt;
        Vec3 c = center();
        float r = Math.max(1f, radius());
        boolean cambio = false;
        for (BlockPos p : cir.getReturnValue()) {
            if (Nucleos.en(level, p) == null) {
                quedan.add(p);
                continue;
            }
            cambio = true;
            if (tnt) {
                double dist = Math.sqrt(p.distToCenterSqr(c));
                VidaBloques.danar(level, p, danoTnt * Math.max(0.25, 1 - dist / r), causante);
            }
        }
        if (cambio) cir.setReturnValue(quedan);
    }
}
