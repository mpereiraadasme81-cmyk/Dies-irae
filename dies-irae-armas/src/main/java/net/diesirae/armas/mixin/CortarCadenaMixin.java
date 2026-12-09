package net.diesirae.armas.mixin;

import net.diesirae.armas.gancho.CadenaGancho;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cada clic izquierdo del cliente (aunque no le de a nada) hace que el servidor llame a swing() del jugador:
 * asi el jugador enganchado puede cortar la cadena del gancho dando un golpe al aire con un arma con filo.
 */
@Mixin(LivingEntity.class)
public abstract class CortarCadenaMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"))
    private void diesirae$cortarCadena(InteractionHand mano, boolean actualizar, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer jugador && mano == InteractionHand.MAIN_HAND) {
            CadenaGancho.intentarCortar(jugador);
        }
    }
}
