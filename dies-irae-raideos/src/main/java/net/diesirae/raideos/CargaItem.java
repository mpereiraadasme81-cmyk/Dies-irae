package net.diesirae.raideos;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * C4 o carga de polvora: clic derecho sobre un bloque la pega a esa cara.
 * El C4 (como en ARK) necesita un mando de C4 en el inventario y no explota hasta que aprietas el mando.
 */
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
        if (tipo == Explosivos.Tipo.C4 && !tieneMando(jugador)) {
            jugador.sendOverlayMessage(Component.literal("Necesitas un mando de C4 en el inventario para colocar C4.").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        Explosivos.plantar(jugador, tipo, ctx.getClickedPos(), ctx.getClickedFace(), ctx.getItemInHand());
        if (!jugador.isCreative()) ctx.getItemInHand().shrink(1);
        if (tipo == Explosivos.Tipo.C4)
            jugador.sendOverlayMessage(Component.literal("C4 armado (" + Explosivos.c4Armados(jugador.getUUID())
                + "). Aprieta el mando para detonarlo.").withStyle(ChatFormatting.GOLD));
        return InteractionResult.SUCCESS;
    }

    static boolean tieneMando(ServerPlayer jugador) {
        var inv = jugador.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(RaideosRegistro.MANDO)) return true;
        return false;
    }
}
