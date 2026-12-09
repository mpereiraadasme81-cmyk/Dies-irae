package net.diesirae.armas.mixin;

import net.diesirae.armas.gancho.CadenaGancho;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * En 26.3 el cliente manda un paquete "punch" con cada clic izquierdo, aunque no le de a nada: asi el jugador
 * enganchado puede cortar la cadena del gancho dando un golpe al aire con un arma con filo.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CortarCadenaMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handlePunch", at = @At("HEAD"))
    private void diesirae$cortarCadena(CallbackInfo ci) {
        // El paquete llega primero por el hilo de red y luego se reenvia al hilo del servidor: solo actuamos en este.
        if (this.player.level().getServer().isSameThread()) {
            CadenaGancho.intentarCortar(this.player);
        }
    }
}
