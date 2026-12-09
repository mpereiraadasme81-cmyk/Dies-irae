package net.diesirae.armas.gancho;

import net.diesirae.armas.DiesIraeArmas;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.Level;

/**
 * Gancho: pega como un mazo (dano extra por caida, golpe aplastante, encantamientos de mazo)
 * y con clic derecho lanza unas cadenas. Si se clavan en un bloque te arrastran hacia el.
 * Clic derecho otra vez, o agacharse, las suelta.
 */
public class GanchoItem extends MaceItem {
    public GanchoItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel serverLevel) {
            CadenaGancho activa = CadenaGancho.activa(player);
            if (activa != null) {
                activa.terminar(true);
                return InteractionResult.SUCCESS;
            }
            if (!DiesIraeArmas.config().gancho.activado) return InteractionResult.PASS;
            serverLevel.addFreshEntity(new CadenaGancho(serverLevel, player, hand));
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0f, 0.6f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        }
        return InteractionResult.SUCCESS;
    }
}
