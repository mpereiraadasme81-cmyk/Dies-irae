package net.diesirae.encantamientos.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.diesirae.encantamientos.jabalina.JabalinaEntity;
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
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * La lanza en vuelo: el dibujo del objeto (que va en diagonal en su textura) puesto a lo largo de la direccion
 * de vuelo, en dos planos cruzados como las flechas, para que se vea desde cualquier lado.
 */
public class JabalinaRenderer extends EntityRenderer<JabalinaEntity, JabalinaRenderer.Estado> {
    private static final Map<Identifier, RenderType> TIPOS = new HashMap<>();
    /** Lado del cuadro de la textura en bloques: la diagonal (la lanza) mide ~1.4 x esto. */
    private static final float LADO = 1.3f;

    public static class Estado extends EntityRenderState {
        public Identifier textura;
        public float yRot;
        public float xRot;
    }

    public JabalinaRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public Estado createRenderState() {
        return new Estado();
    }

    @Override
    public void extractRenderState(JabalinaEntity lanza, Estado estado, float partialTicks) {
        super.extractRenderState(lanza, estado, partialTicks);
        Identifier item = BuiltInRegistries.ITEM.getKey(lanza.getItem().getItem());
        estado.textura = lanza.getItem().isEmpty() ? null
            : Identifier.fromNamespaceAndPath(item.getNamespace(), "textures/item/" + item.getPath() + ".png");
        estado.yRot = Mth.rotLerp(partialTicks, lanza.yRotO, lanza.getYRot());
        estado.xRot = Mth.lerp(partialTicks, lanza.xRotO, lanza.getXRot());
    }

    @Override
    public void submit(Estado estado, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camara) {
        if (estado.textura == null) return;
        RenderType tipo = TIPOS.computeIfAbsent(estado.textura, RenderTypes::entityCutout);
        int luz = estado.lightCoords;
        pose.pushPose();
        pose.translate(0f, 0.25f, 0f);
        // Igual que las flechas: despues de esto la punta mira hacia +X.
        pose.rotateDegrees(Axis.YP, estado.yRot - 90f);
        pose.rotateDegrees(Axis.ZP, estado.xRot);
        collector.submitCustomGeometry(pose, tipo, (p, buf) -> {
            plano(buf, p, luz, false);
            plano(buf, p, luz, true);
        });
        pose.popPose();
        super.submit(estado, pose, collector, camara);
    }

    /**
     * Un plano con la textura girada 45 grados: la esquina de arriba a la derecha (punta) queda en +X y la de abajo
     * a la izquierda (mango) en -X. Se dibuja por las dos caras.
     */
    private static void plano(VertexConsumer buf, PoseStack.Pose p, int luz, boolean horizontal) {
        float[][] esquinas = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] v = new float[4][3];
        for (int i = 0; i < 4; i++) {
            float a = esquinas[i][0] - 0.5f;   // derecha
            float b = 0.5f - esquinas[i][1];   // arriba
            float x = (a + b) * 0.7071f * LADO;
            float y = (b - a) * 0.7071f * LADO;
            v[i] = horizontal ? new float[] {x, 0f, y} : new float[] {x, y, 0f};
        }
        float nx = 0f, ny = horizontal ? 1f : 0f, nz = horizontal ? 0f : 1f;
        for (int i = 0; i < 4; i++) vertice(buf, p, luz, v[i], esquinas[i], nx, ny, nz);
        for (int i = 3; i >= 0; i--) vertice(buf, p, luz, v[i], esquinas[i], -nx, -ny, -nz);
    }

    private static void vertice(VertexConsumer buf, PoseStack.Pose p, int luz, float[] pos, float[] uv, float nx, float ny, float nz) {
        buf.addVertex(p, pos[0], pos[1], pos[2]).setColor(-1).setUv(uv[0], uv[1])
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(luz).setNormal(p, nx, ny, nz);
    }
}
