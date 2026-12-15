package net.diesirae.armas.mixin;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Estandarte del heroe: los dos brazos suben hacia delante y se juntan en el centro, agarrando el asta.
 * El modelo del estandarte (thirdperson en estandarte_heroe_3d.json) esta girado para que con esta pose
 * el asta quede vertical y la tela por encima de la cabeza. Si se cambian estos angulos hay que recalcular
 * la rotacion de ese json.
 */
@Mixin(HumanoidModel.class)
public abstract class EstandarteBrazosMixin {
    private static final float BRAZO_X = -1.2f;
    private static final float BRAZO_Y = 0.4f;

    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void diesirae$estandarteDosManos(HumanoidRenderState estado, CallbackInfo ci) {
        if (ArmasRegistro.ESTANDARTE == null || estado.getMainHandItemStack() == null) return;
        if (!estado.getMainHandItemStack().is(ArmasRegistro.ESTANDARTE)) return;
        rightArm.xRot = BRAZO_X;
        rightArm.yRot = -BRAZO_Y;
        rightArm.zRot = 0;
        leftArm.xRot = BRAZO_X;
        leftArm.yRot = BRAZO_Y;
        leftArm.zRot = 0;
    }
}
