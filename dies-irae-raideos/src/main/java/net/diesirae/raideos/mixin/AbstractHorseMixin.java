package net.diesirae.raideos.mixin;

import net.diesirae.raideos.registro.RegistroEventos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Registro de propiedad: caballos, burros, llamas... domados. */
@Mixin(AbstractHorse.class)
public abstract class AbstractHorseMixin {
    @Inject(method = "tameWithName", at = @At("RETURN"))
    private void diesirae$domado(Player jugador, CallbackInfoReturnable<Boolean> cir) {
        if (jugador instanceof ServerPlayer p) RegistroEventos.domado((LivingEntity) (Object) this, p);
    }
}
