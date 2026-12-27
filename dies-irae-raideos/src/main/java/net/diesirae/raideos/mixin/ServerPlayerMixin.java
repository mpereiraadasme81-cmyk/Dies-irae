package net.diesirae.raideos.mixin;

import net.diesirae.raideos.registro.Cofres;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

/** Registro de propiedad: quien abre los cofres de una base. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "openMenu", at = @At("RETURN"))
    private void diesirae$registroCofre(MenuProvider menu, CallbackInfoReturnable<OptionalInt> cir) {
        if (cir.getReturnValue().isPresent()) Cofres.abierto((ServerPlayer) (Object) this);
    }
}
