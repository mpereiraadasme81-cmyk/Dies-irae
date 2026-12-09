package net.diesirae.reglas.mixin;

import net.diesirae.reglas.clanes.Etiquetas;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * El nombre "bonito" de un jugador en el servidor (el que sale en el chat, en mensajes de muerte, /msg...)
 * lleva delante la etiqueta de su clan: "[Clan] Nombre".
 */
@Mixin(Player.class)
public abstract class PlayerDisplayNameMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void diesirae$etiquetaClan(CallbackInfoReturnable<Component> cir) {
        Object yo = this;
        if (!(yo instanceof ServerPlayer p)) return;
        Component prefijo = Etiquetas.prefijo(p.getUUID());
        if (prefijo != null) cir.setReturnValue(prefijo.copy().append(cir.getReturnValue()));
    }
}
