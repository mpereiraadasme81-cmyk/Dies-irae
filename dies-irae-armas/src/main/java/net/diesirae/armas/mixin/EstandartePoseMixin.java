package net.diesirae.armas.mixin;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Estandarte del heroe: se ve agarrado con las dos manos (pose de ballesta cargada) mientras no se alza. */
@Mixin(AvatarRenderer.class)
public class EstandartePoseMixin {
    @Inject(method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
        at = @At("RETURN"), cancellable = true)
    private static void diesirae$estandarteDosManos(Avatar avatar, HumanoidArm brazo, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        if (ArmasRegistro.ESTANDARTE == null || avatar.isUsingItem()) return;
        if (avatar.getMainHandItem().is(ArmasRegistro.ESTANDARTE)) cir.setReturnValue(HumanoidModel.ArmPose.CROSSBOW_HOLD);
    }
}
