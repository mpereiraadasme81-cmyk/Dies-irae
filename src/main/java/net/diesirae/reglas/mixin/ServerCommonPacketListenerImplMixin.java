package net.diesirae.reglas.mixin;

import net.diesirae.reglas.pvp.PvpGlow;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Todo paquete hacia un cliente pasa por aqui: si ese jugador esta en combate, PvpGlow le anade el brillo de los demas en combate. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin {
    @ModifyVariable(
        method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
        at = @At("HEAD"), argsOnly = true)
    private Packet<?> diesirae$brilloPvp(Packet<?> packet) {
        Object yo = this;
        return PvpGlow.reescribir(packet, yo instanceof ServerGamePacketListenerImpl juego ? juego.player : null);
    }
}
