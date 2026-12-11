package net.diesirae.armas.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.diesirae.armas.gancho.CadenaGancho;
import net.diesirae.armas.gancho.GanchoItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Dibuja la punta del gancho y una cadena de eslabones (textura de la cadena de hierro) hasta la mano. */
public class CadenaRenderer extends EntityRenderer<CadenaGancho, CadenaRenderState> {
    private static final Identifier TEXTURA_CADENA = Identifier.withDefaultNamespace("textures/block/iron_chain.png");
    private static final Identifier TEXTURA_PUNTA = Identifier.fromNamespaceAndPath("diesirae", "textures/item/gancho.png");
    private static final RenderType TIPO_CADENA = RenderTypes.entityCutout(TEXTURA_CADENA);
    private static final RenderType TIPO_PUNTA = RenderTypes.entityCutout(TEXTURA_PUNTA);
    /** Medio ancho de cada tira de eslabones (la textura vanilla tiene 3 px de ancho). */
    private static final float MEDIO_ANCHO = 0.1f;

    public CadenaRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(CadenaGancho entidad, Frustum culler, double camX, double camY, double camZ, float partialTicks) {
        return entidad.duenio() != null;
    }

    @Override
    protected boolean affectedByCulling(CadenaGancho entidad) {
        return false;
    }

    @Override
    public CadenaRenderState createRenderState() {
        return new CadenaRenderState();
    }

    @Override
    public void extractRenderState(CadenaGancho entidad, CadenaRenderState state, float partialTicks) {
        super.extractRenderState(entidad, state, partialTicks);
        Player duenio = entidad.duenio();
        if (duenio == null) {
            state.haciaMano = Vec3.ZERO;
            return;
        }
        Vec3 mano = posicionMano(duenio, partialTicks);
        state.haciaMano = mano.subtract(entidad.getPosition(partialTicks));
    }

    @Override
    public void submit(CadenaRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camara) {
        int luz = state.lightCoords;

        // Punta: el icono del gancho mirando a la camara.
        pose.pushPose();
        pose.scale(0.6f, 0.6f, 0.6f);
        pose.rotate(camara.orientation);
        collector.submitCustomGeometry(pose, TIPO_PUNTA, (p, buf) -> {
            vertice(buf, p, luz, -0.5f, -0.5f, 0, 1, 0, 0, 1);
            vertice(buf, p, luz, 0.5f, -0.5f, 0, 1, 1, 0, 1);
            vertice(buf, p, luz, 0.5f, 0.5f, 0, 1, 0, 0, 1);
            vertice(buf, p, luz, -0.5f, 0.5f, 0, 0, 0, 0, 1);
        });
        pose.popPose();

        // Cadena: dos tiras cruzadas como el bloque de cadena, en trozos de 1 bloque.
        Vec3 d = state.haciaMano;
        double largo = d.length();
        if (largo < 0.05) return;
        Vec3 dir = d.scale(1.0 / largo);
        Vec3 arriba = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 lado1 = dir.cross(arriba).normalize().scale(MEDIO_ANCHO);
        Vec3 lado2 = dir.cross(lado1).normalize().scale(MEDIO_ANCHO);
        collector.submitCustomGeometry(pose, TIPO_CADENA, (p, buf) -> {
            for (double i = 0; i < largo; i += 1.0) {
                double fin = Math.min(largo, i + 1.0);
                Vec3 a = dir.scale(i);
                Vec3 b = dir.scale(fin);
                float v1 = (float) (fin - i);
                tira(buf, p, luz, a, b, lado1, 0f, 3f / 16f, v1);
                tira(buf, p, luz, a, b, lado2, 3f / 16f, 6f / 16f, v1);
            }
        });
        super.submit(state, pose, collector, camara);
    }

    private static void tira(VertexConsumer buf, PoseStack.Pose p, int luz, Vec3 a, Vec3 b, Vec3 lado,
                             float u0, float u1, float v1) {
        vertice(buf, p, luz, (float) (a.x - lado.x), (float) (a.y - lado.y), (float) (a.z - lado.z), u0, 0, 0, 1);
        vertice(buf, p, luz, (float) (a.x + lado.x), (float) (a.y + lado.y), (float) (a.z + lado.z), u1, 0, 0, 1);
        vertice(buf, p, luz, (float) (b.x + lado.x), (float) (b.y + lado.y), (float) (b.z + lado.z), u1, v1, 0, 1);
        vertice(buf, p, luz, (float) (b.x - lado.x), (float) (b.y - lado.y), (float) (b.z - lado.z), u0, v1, 0, 1);
    }

    private static void vertice(VertexConsumer buf, PoseStack.Pose p, int luz, float x, float y, float z,
                                float u, float v, float nx, float ny) {
        buf.addVertex(p, x, y, z)
            .setColor(-1)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(luz)
            .setNormal(p, nx, ny, 0f);
    }

    /** Igual que la caña de pescar: la mano en primera persona o el brazo en tercera. */
    private Vec3 posicionMano(Player duenio, float partialTicks) {
        HumanoidArm brazo = duenio.getMainHandItem().getItem() instanceof GanchoItem
            ? duenio.getMainArm() : duenio.getMainArm().getOpposite();
        int signo = brazo == HumanoidArm.RIGHT ? 1 : -1;
        float giro = Mth.sin(Mth.sqrt(duenio.getSwingAnimation(partialTicks)) * (float) Math.PI);
        if (this.entityRenderDispatcher.options.getCameraType().isFirstPerson() && duenio == Minecraft.getInstance().player) {
            float fov = this.entityRenderDispatcher.options.fov().get().intValue();
            double escala = 960.0 / fov;
            Vec3 v = this.entityRenderDispatcher.camera.getNearPlane(fov)
                .getPointOnPlane(signo * 0.525f, -0.1f)
                .scale(escala)
                .yRot(giro * 0.5f)
                .xRot(-giro * 0.7f);
            return duenio.getEyePosition(partialTicks).add(v);
        }
        float rot = Mth.lerp(partialTicks, duenio.yBodyRotO, duenio.yBodyRot) * (float) (Math.PI / 180.0);
        double sin = Mth.sin(rot);
        double cos = Mth.cos(rot);
        float s = duenio.getScale();
        double derecha = signo * 0.35 * s;
        double adelante = 0.8 * s;
        float y = duenio.isCrouching() ? -0.1875f : 0.0f;
        return duenio.getEyePosition(partialTicks)
            .add(-cos * derecha - sin * adelante, y - 0.45 * s, -sin * derecha + cos * adelante);
    }
}
