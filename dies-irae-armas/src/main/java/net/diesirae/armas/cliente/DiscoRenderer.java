package net.diesirae.armas.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.diesirae.armas.disco.DiscoEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** El disco vuela plano (paralelo al suelo) y girando rapido, como el del anuncio. Dos caras y canto. */
public class DiscoRenderer extends EntityRenderer<DiscoEntity, DiscoRenderer.Estado> {
    private static final Map<Identifier, RenderType> TIPOS = new HashMap<>();
    private static final float RADIO = 0.42f;
    private static final float GROSOR = 0.03f;

    public static class Estado extends EntityRenderState {
        public Identifier textura;
        public float giro;
    }

    public DiscoRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public Estado createRenderState() {
        return new Estado();
    }

    @Override
    public void extractRenderState(DiscoEntity disco, Estado estado, float partialTicks) {
        super.extractRenderState(disco, estado, partialTicks);
        Identifier item = BuiltInRegistries.ITEM.getKey(disco.getItem().getItem());
        estado.textura = Identifier.fromNamespaceAndPath(item.getNamespace(), "textures/item/" + item.getPath() + ".png");
        estado.giro = (disco.tickCount + partialTicks) * 50f;
    }

    @Override
    public void submit(Estado estado, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camara) {
        if (estado.textura == null) return;
        RenderType tipo = TIPOS.computeIfAbsent(estado.textura, RenderTypes::entityCutout);
        int luz = estado.lightCoords;
        pose.pushPose();
        pose.translate(0f, 0.1f, 0f);
        pose.rotateDegrees(Axis.YP, estado.giro);
        collector.submitCustomGeometry(pose, tipo, (p, buf) -> {
            // Cara de arriba, cara de abajo y una segunda capa un pelin desplazada para dar grosor.
            for (float h : new float[] {GROSOR, -GROSOR, 0f}) {
                cara(buf, p, luz, h, h >= 0);
            }
        });
        pose.popPose();
        super.submit(estado, pose, collector, camara);
    }

    private static void cara(VertexConsumer buf, PoseStack.Pose p, int luz, float y, boolean arriba) {
        float r = RADIO;
        float ny = arriba ? 1f : -1f;
        if (arriba) {
            v(buf, p, luz, -r, y, -r, 0, 0, ny);
            v(buf, p, luz, -r, y, r, 0, 1, ny);
            v(buf, p, luz, r, y, r, 1, 1, ny);
            v(buf, p, luz, r, y, -r, 1, 0, ny);
        } else {
            v(buf, p, luz, -r, y, -r, 0, 0, ny);
            v(buf, p, luz, r, y, -r, 1, 0, ny);
            v(buf, p, luz, r, y, r, 1, 1, ny);
            v(buf, p, luz, -r, y, r, 0, 1, ny);
        }
    }

    private static void v(VertexConsumer buf, PoseStack.Pose p, int luz, float x, float y, float z, float u, float vv, float ny) {
        buf.addVertex(p, x, y, z).setColor(-1).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(luz).setNormal(p, 0f, ny, 0f);
    }
}
