package net.diesirae.raideos;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** C4 o carga de polvora: clic derecho sobre un bloque la pega a esa cara y empieza la cuenta atras. */
public class CargaItem extends Item {
    private final Explosivos.Tipo tipo;

    public CargaItem(Properties properties, Explosivos.Tipo tipo) {
        super(properties);
        this.tipo = tipo;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getPlayer() instanceof ServerPlayer jugador)) return InteractionResult.SUCCESS;
        if (!Explosivos.puedeUsar(jugador)) return InteractionResult.FAIL;
        Explosivos.plantar(jugador, tipo, ctx.getClickedPos(), ctx.getClickedFace(), ctx.getItemInHand());
        if (!jugador.isCreative()) ctx.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
