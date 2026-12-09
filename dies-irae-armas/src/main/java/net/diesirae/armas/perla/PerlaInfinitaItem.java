package net.diesirae.armas.perla;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Perla infinita: se lanza como una perla de ender pero no se gasta. Tiene su propio cooldown. */
public class PerlaInfinitaItem extends Item {
    public PerlaInfinitaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        ItemStack perla = jugador.getItemInHand(mano);
        if (!level.isClientSide()) {
            if (!DiesIraeArmas.config().perlaInfinita.activado || !ArmasRegistro.itemsCustomActivos()) return InteractionResult.FAIL;
        }
        level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL,
            0.5f, 0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));
        if (level instanceof ServerLevel serverLevel) {
            Projectile.spawnProjectileFromRotation(ThrownEnderpearl::new, serverLevel, perla, jugador, 0.0f, 1.5f, 1.0f);
            int ticks = (int) Math.round(DiesIraeArmas.config().perlaInfinita.segundosCooldown * 20);
            if (ticks > 0) jugador.getCooldowns().addCooldown(perla, ticks);
        }
        jugador.awardStat(Stats.ITEM_USED.get(this));
        // No se consume: es infinita.
        return InteractionResult.SUCCESS;
    }
}
