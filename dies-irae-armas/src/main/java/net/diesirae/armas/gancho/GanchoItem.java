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
 * y con clic derecho lanza unas cadenas. El segundo clic derecho te arrastra hacia la punta de la cadena,
 * aunque este en el aire. Agacharse (o un tercer clic durante el tiron) las suelta.
 */
public class GanchoItem extends MaceItem {
    public GanchoItem(Properties properties) {
        super(properties);
    }

    /** Sin objetos custom activos (episodio 2), pega como un arma normal: sin bonus por caida. */
    @Override
    public float getAttackDamageBonus(net.minecraft.world.entity.Entity victima, float dano, net.minecraft.world.damagesource.DamageSource fuente) {
        return ArmasRegistro.itemsCustomActivos() ? super.getAttackDamageBonus(victima, dano, fuente) : 0.0f;
    }

    @Override
    public void hurtEnemy(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.LivingEntity victima, net.minecraft.world.entity.LivingEntity atacante) {
        if (ArmasRegistro.itemsCustomActivos()) super.hurtEnemy(stack, victima, atacante);
    }

    @Override
    public net.minecraft.world.damagesource.DamageSource getItemDamageSource(net.minecraft.world.entity.LivingEntity atacante) {
        return ArmasRegistro.itemsCustomActivos() ? super.getItemDamageSource(atacante) : null;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel serverLevel) {
            CadenaGancho activa = CadenaGancho.activa(player);
            if (activa != null) {
                if (activa.esSegundaEnVuelo()) {
                    // Con dos cadenas fuera, otro clic las suelta todas.
                    activa.terminar(true);
                } else if (activa.admiteSegunda(player)) {
                    // Doble cadena: mientras la primera tira de ti, lanza la segunda; al clavarse, el tiron sigue hacia ella.
                    serverLevel.addFreshEntity(new CadenaGancho(serverLevel, player, hand, activa));
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.6f);
                } else {
                    // Segundo clic: te arrastra hacia la cadena, este donde este. Tercer clic: la suelta.
                    activa.empezarTiron(player);
                }
                return InteractionResult.SUCCESS;
            }
            if (!DiesIraeArmas.config().gancho.activado || !ArmasRegistro.itemsCustomActivos()) return InteractionResult.FAIL;
            serverLevel.addFreshEntity(new CadenaGancho(serverLevel, player, hand));
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0f, 0.6f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        }
        return InteractionResult.SUCCESS;
    }
}
