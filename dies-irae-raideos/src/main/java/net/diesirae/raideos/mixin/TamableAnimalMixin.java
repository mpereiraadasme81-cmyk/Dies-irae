package net.diesirae.raideos.mixin;

import net.diesirae.raideos.registro.RegistroEventos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registro de propiedad: lobos, gatos, loros... domados. */
@Mixin(TamableAnimal.class)
public abstract class TamableAnimalMixin {
    @Inject(method = "tame", at = @At("RETURN"))
    private void diesirae$domado(Player jugador, CallbackInfo ci) {
        if (jugador instanceof ServerPlayer p) RegistroEventos.domado((LivingEntity) (Object) this, p);
    }
}
