package net.diesirae.encantamientos;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.List;

/**
 * Claves de los encantamientos. Los encantamientos en si estan en
 * data/diesirae/enchantment/*.json (en 26.3 son data-driven); aqui va la logica que no cabe en JSON.
 */
public final class Encantamientos {
    public static final ResourceKey<Enchantment> VAMPIRISMO = clave("vampirismo");

    public static final ResourceKey<Enchantment> DESANGRADO = clave("desangrado");

    public static final List<ResourceKey<Enchantment>> TODOS = List.of(VAMPIRISMO, DESANGRADO);

    private Encantamientos() {}

    private static ResourceKey<Enchantment> clave(String nombre) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("diesirae", nombre));
    }

    /** False si el mod de Episodios ha desactivado lo custom (episodios 1 y 2). Sin ese mod, siempre activos. */
    public static boolean activos() {
        Object v = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
        return !(v instanceof java.util.function.BooleanSupplier s) || s.getAsBoolean();
    }

    /** Nivel del encantamiento en el objeto de ese hueco (0 si no lo tiene o si los encantamientos custom estan apagados). */
    public static int nivel(LivingEntity entidad, EquipmentSlot hueco, ResourceKey<Enchantment> clave) {
        if (!activos()) return 0;
        Holder<Enchantment> holder = entidad.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave).orElse(null);
        if (holder == null) return 0;
        return EnchantmentHelper.getItemEnchantmentLevel(holder, entidad.getItemBySlot(hueco));
    }
}
