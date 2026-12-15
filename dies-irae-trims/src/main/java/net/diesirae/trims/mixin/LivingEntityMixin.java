package net.diesirae.trims.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.diesirae.trims.Efectos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** Todo el dano pasa por hurtServer: aqui se aplican reducciones, bonos del atacante y el esquive de Vex. */
    @WrapMethod(method = "hurtServer")
    private boolean diesirae$trimsDano(ServerLevel nivel, DamageSource fuente, float dano, Operation<Boolean> original) {
        float d = Efectos.danoEntrante((LivingEntity) (Object) this, nivel, fuente, dano);
        if (d < 0) return false;
        return original.call(nivel, fuente, d);
    }

    /** Ojo: Ceguera, Oscuridad y Nausea duran menos. */
    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance diesirae$trimsEfecto(MobEffectInstance efecto) {
        return Efectos.efectoEntrante((LivingEntity) (Object) this, efecto);
    }

    /** Criador: mas curacion. */
    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float diesirae$trimsCuracion(float cantidad) {
        return Efectos.curacion((LivingEntity) (Object) this, cantidad);
    }
}
