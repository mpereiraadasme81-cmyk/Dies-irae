package net.diesirae.encantamientos.mesa;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.block.Blocks;

/**
 * Sustituye la mesa de encantamientos vanilla por el catalogo: clic derecho a la mesa con el objeto
 * en la mano principal y se abre la lista de todos sus encantamientos posibles.
 */
public final class MesaEncantamientos {
    private MesaEncantamientos() {}

    public static void register() {
        UseBlockCallback.EVENT.register((jugador, nivel, mano, golpe) -> {
            if (!DiesIraeEncantamientos.config().mesa.activado || jugador.isSpectator()) return InteractionResult.PASS;
            BlockPos pos = golpe.getBlockPos();
            if (!nivel.getBlockState(pos).is(Blocks.ENCHANTING_TABLE)) return InteractionResult.PASS;
            // Con shift y un bloque en la mano se coloca el bloque, como en vanilla.
            if (jugador.isSecondaryUseActive() && !jugador.getItemInHand(mano).isEmpty()) return InteractionResult.PASS;
            if (mano != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
            // En el cliente no se hace nada: la interfaz la abre el servidor.
            if (!(jugador instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

            var objeto = sp.getMainHandItem();
            if (objeto.isEmpty()) {
                aviso(sp, "Sostén en la mano el objeto que quieres encantar.");
                return InteractionResult.SUCCESS;
            }
            if (Catalogo.opciones(sp.level().registryAccess(), objeto).isEmpty()) {
                aviso(sp, "Este objeto no se puede encantar.");
                return InteractionResult.SUCCESS;
            }
            sp.openMenu(new SimpleMenuProvider((id, inventario, p) -> new MesaMenu(id, inventario, sp, pos),
                Component.literal("Mesa de encantamientos")));
            return InteractionResult.SUCCESS;
        });
    }

    private static void aviso(ServerPlayer p, String texto) {
        p.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.YELLOW), true);
    }
}
