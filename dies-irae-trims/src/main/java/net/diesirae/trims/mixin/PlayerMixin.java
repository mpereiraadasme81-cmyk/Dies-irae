package net.diesirae.trims.mixin;

import net.diesirae.trims.Efectos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    /** Modelador: menos gasto de hambre. */
    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float diesirae$trimsHambre(float cantidad) {
        return Efectos.hambre((Player) (Object) this, cantidad);
    }
}
