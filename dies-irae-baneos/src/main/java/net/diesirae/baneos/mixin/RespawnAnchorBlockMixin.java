package net.diesirae.baneos.mixin;

import net.diesirae.baneos.DiesIraeBaneos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Las anclas que ya existan (puestas antes del mod o en creativo) no hacen nada:
 * no se cargan con piedra luminosa, no guardan el punto de reaparicion y no explotan fuera del Nether.
 * Se pueden romper normal.
 */
@Mixin(RespawnAnchorBlock.class)
public class RespawnAnchorBlockMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void diesirae$noCargar(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (stack.is(Items.GLOWSTONE) && DiesIraeBaneos.bloqueaAncla(level, player)) {
            DiesIraeBaneos.avisar(player, DiesIraeBaneos.config().mensajeAncla);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void diesirae$noUsar(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
                                 CallbackInfoReturnable<InteractionResult> cir) {
        if (DiesIraeBaneos.bloqueaAncla(level, player)) {
            if (state.getValue(RespawnAnchorBlock.CHARGE) > 0) DiesIraeBaneos.avisar(player, DiesIraeBaneos.config().mensajeAncla);
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
