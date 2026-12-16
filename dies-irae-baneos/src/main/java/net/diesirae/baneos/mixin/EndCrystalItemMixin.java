package net.diesirae.baneos.mixin;

import net.diesirae.baneos.DiesIraeBaneos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No se pueden poner ender crystals (salvo para revivir al dragon, si el config lo deja). */
@Mixin(EndCrystalItem.class)
public class EndCrystalItemMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void diesirae$banearCristal(UseOnContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        boolean sobreBedrock = ctx.getLevel().getBlockState(ctx.getClickedPos()).is(Blocks.BEDROCK);
        if (DiesIraeBaneos.bloqueaCristal(ctx.getLevel(), sobreBedrock, ctx.getPlayer())) {
            DiesIraeBaneos.avisar(ctx.getPlayer(), DiesIraeBaneos.config().mensajeCristal);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
