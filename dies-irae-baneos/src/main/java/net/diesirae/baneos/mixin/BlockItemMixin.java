package net.diesirae.baneos.mixin;

import net.diesirae.baneos.DiesIraeBaneos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No se pueden poner anclas de reaparicion. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Shadow
    public abstract Block getBlock();

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void diesirae$banearAncla(BlockPlaceContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (getBlock() == Blocks.RESPAWN_ANCHOR && DiesIraeBaneos.bloqueaAncla(ctx.getLevel(), ctx.getPlayer())) {
            DiesIraeBaneos.avisar(ctx.getPlayer(), DiesIraeBaneos.config().mensajeAncla);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
