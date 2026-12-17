package net.diesirae.raideos.mixin;

import net.diesirae.raideos.Nucleos;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El fuego no quema bloques de bases (si no, las bases de madera se raidean con un mechero). */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void diesirae$noQuemarBases(Level level, BlockPos pos, int chance, RandomSource random, int age, CallbackInfo ci) {
        if (!level.isClientSide() && Nucleos.en(level, pos) != null) ci.cancel();
    }
}
