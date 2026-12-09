package net.diesirae.armas.mixin;

import net.diesirae.armas.gancho.CadenaGancho;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * El cliente manda el paquete de "swing" con cada clic izquierdo, aunque no le de a nada: asi el jugador
 * enganchado puede cortar la cadena del gancho dando un golpe al aire con un arma con filo.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CortarCadenaMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void diesirae$cortarCadena(ServerboundSwingPacket packet, CallbackInfo ci) {
        if (packet.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            CadenaGancho.intentarCortar(this.player);
        }
    }
}
