package net.diesirae.reglas.mixin;

import net.diesirae.reglas.pvp.PvpGlow;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Todo paquete hacia un cliente pasa por aqui: PvpGlow anade el brillo a quien este en combate. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin {
    @ModifyVariable(
        method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
        at = @At("HEAD"), argsOnly = true)
    private Packet<?> diesirae$brilloPvp(Packet<?> packet) {
        return PvpGlow.reescribir(packet);
    }
}
