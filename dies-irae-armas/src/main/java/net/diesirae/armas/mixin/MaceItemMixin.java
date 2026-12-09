package net.diesirae.armas.mixin;

import net.diesirae.armas.antimazo.Antimazo;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.MaceItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El dano extra del mazo por caida (y Densidad) sale de aqui: el efecto Antimazo lo reduce o lo anula. */
@Mixin(MaceItem.class)
public abstract class MaceItemMixin {
    @Inject(method = "getAttackDamageBonus", at = @At("RETURN"), cancellable = true)
    private void diesirae$antimazo(Entity objetivo, float dano, DamageSource fuente, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Antimazo.reducirBonus(objetivo, cir.getReturnValueF()));
    }
}
