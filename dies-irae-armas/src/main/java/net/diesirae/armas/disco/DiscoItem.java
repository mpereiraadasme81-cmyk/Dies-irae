package net.diesirae.armas.disco;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Disco arrojadizo: clic derecho (con cualquier mano) lo lanza; atraviesa enemigos, rebota y vuelve solo. */
public class DiscoItem extends Item {
    public final float dano;

    public DiscoItem(Properties properties, float dano) {
        super(properties);
        this.dano = dano;
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        ItemStack disco = jugador.getItemInHand(mano);
        if (level instanceof ServerLevel serverLevel) {
            if (!DiesIraeArmas.config().disco.activado || !ArmasRegistro.itemsCustomActivos()) return InteractionResult.FAIL;
            // El disco sale de la mano y vuelve a ella (o al inventario) cuando lo atrapas.
            ItemStack lanzado = disco.copyWithCount(1);
            disco.shrink(1);
            serverLevel.addFreshEntity(new DiscoEntity(serverLevel, jugador, lanzado, mano));
            level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        jugador.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResult.SUCCESS;
    }
}
