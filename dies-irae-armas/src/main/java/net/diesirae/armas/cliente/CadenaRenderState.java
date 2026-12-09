package net.diesirae.armas.cliente;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;

public class CadenaRenderState extends EntityRenderState {
    /** Desde la punta hasta la mano del jugador. */
    public Vec3 haciaMano = Vec3.ZERO;
}
