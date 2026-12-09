package net.diesirae.armas.disco;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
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

    private static final ResourceKey<Enchantment> ABANICO =
        ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("diesirae", "abanico"));

    /** 0 si el encantamiento no existe (sin el mod de encantamientos) o el disco no lo tiene. */
    private static int nivelAbanico(ServerLevel level, ItemStack disco) {
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ABANICO)
            .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, disco)).orElse(0);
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
            // Encantamiento Abanico (mod dies-irae-encantamientos): 2 discos extra a +-15 grados que no se devuelven.
            if (nivelAbanico(serverLevel, lanzado) > 0) {
                serverLevel.addFreshEntity(DiscoEntity.copia(serverLevel, jugador, lanzado, mano, 15f));
                serverLevel.addFreshEntity(DiscoEntity.copia(serverLevel, jugador, lanzado, mano, -15f));
            }
            level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        jugador.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResult.SUCCESS;
    }
}
