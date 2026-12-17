package net.diesirae.raideos;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Cohete de asedio: clic derecho lo dispara en linea recta; al chocar explota y dana bloques de base. */
public class CoheteItem extends Item {
    public CoheteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        ItemStack stack = jugador.getItemInHand(mano);
        if (!(level instanceof ServerLevel serverLevel) || !(jugador instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (!Explosivos.puedeUsar(sp)) return InteractionResult.FAIL;
        // Proyectil vanilla (bola de nieve) que se ve como el cohete; el mixin de Projectile lo hace explotar.
        Snowball cohete = new Snowball(serverLevel, jugador, stack.copyWithCount(1));
        cohete.setNoGravity(true);
        cohete.addTag(Explosivos.TAG_COHETE);
        cohete.shootFromRotation(jugador, jugador.getXRot(), jugador.getYRot(), 0f, 2.2f, 0.5f);
        serverLevel.addFreshEntity(cohete);
        Explosivos.registrarCohete(cohete, sp);
        level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.5f, 0.6f);
        jugador.getCooldowns().addCooldown(stack, Math.max(0, DiesIraeRaideos.config().ticksEntreCohetes));
        if (!jugador.isCreative()) stack.shrink(1);
        return InteractionResult.SUCCESS;
    }
}
