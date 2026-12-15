package net.diesirae.encantamientos.mixin;

import net.diesirae.encantamientos.jabalina.Jabalina;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El clic izquierdo al aire manda un paquete "punch": con shift, te teletransporta a tu lanza lanzada (Jabalina). */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TeletransporteJabalinaMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handlePunch", at = @At("HEAD"))
    private void diesirae$teletransporteJabalina(CallbackInfo ci) {
        // El paquete pasa primero por el hilo de red y luego se reenvia al hilo del servidor: solo actuamos en este.
        if (this.player.level().getServer().isSameThread()) Jabalina.intentarTeletransporte(this.player);
    }
}
