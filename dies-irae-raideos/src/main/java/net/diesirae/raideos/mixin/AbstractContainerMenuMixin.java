package net.diesirae.raideos.mixin;

import net.diesirae.raideos.registro.Cofres;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registro de propiedad: que saca y mete cada jugador en los cofres de una base. */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"))
    private void diesirae$antes(int slot, int boton, ContainerInput tipo, Player jugador, CallbackInfo ci) {
        if (jugador instanceof ServerPlayer p) Cofres.antesDeClic(p, (AbstractContainerMenu) (Object) this);
    }

    @Inject(method = "clicked", at = @At("RETURN"))
    private void diesirae$despues(int slot, int boton, ContainerInput tipo, Player jugador, CallbackInfo ci) {
        if (jugador instanceof ServerPlayer p) Cofres.despuesDeClic(p, (AbstractContainerMenu) (Object) this);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void diesirae$cerrado(Player jugador, CallbackInfo ci) {
        if (jugador instanceof ServerPlayer p) Cofres.cerrado(p, (AbstractContainerMenu) (Object) this);
    }
}
