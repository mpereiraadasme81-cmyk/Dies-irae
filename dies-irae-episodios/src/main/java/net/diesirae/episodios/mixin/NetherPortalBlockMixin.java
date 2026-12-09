package net.diesirae.episodios.mixin;

import net.diesirae.episodios.Reglas;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nether cerrado: el portal no lleva a ningun sitio (volver del Nether al mundo normal siempre se puede). */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void diesirae$episodioNether(ServerLevel nivel, Entity entidad, BlockPos pos,
                                         CallbackInfoReturnable<TeleportTransition> cir) {
        if (nivel.dimension() != Level.NETHER && !Reglas.puedeViajar(entidad, false)) cir.setReturnValue(null);
    }
}
