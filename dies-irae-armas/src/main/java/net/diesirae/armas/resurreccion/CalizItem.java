package net.diesirae.armas.resurreccion;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Caliz de resurreccion: clic derecho abre la lista de caidos (ver {@link Resurreccion}). Se gasta al revivir. */
public class CalizItem extends Item {
    public CalizItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (jugador instanceof ServerPlayer sp) Resurreccion.abrirLista(sp, mano);
        return InteractionResult.SUCCESS;
    }
}
