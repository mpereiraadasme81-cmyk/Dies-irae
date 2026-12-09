package net.diesirae.episodios.mixin;

import net.diesirae.episodios.Reglas;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** End cerrado: el portal del End no te lleva (salir del End siempre se puede). */
@Mixin(EndPortalBlock.class)
public abstract class EndPortalBlockMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void diesirae$episodioEnd(ServerLevel nivel, Entity entidad, BlockPos pos,
                                      CallbackInfoReturnable<TeleportTransition> cir) {
        if (nivel.dimension() != Level.END && !Reglas.puedeViajar(entidad, true)) cir.setReturnValue(null);
    }
}
