package net.diesirae.aldeanos.mixin;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractVillager.class)
public interface AbstractVillagerAccessor {
    /** null hace que el siguiente getOffers() genere tradeos nuevos (como uno recien salido de su bloque de trabajo). */
    @Accessor("offers")
    void diesirae$setOffers(MerchantOffers offers);
}
