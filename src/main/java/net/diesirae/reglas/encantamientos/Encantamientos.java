package net.diesirae.reglas.encantamientos;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.Optional;

/**
 * Encantamientos extra de Dies Irae.
 *
 * Cada encantamiento se define con un JSON en data/diesirae/enchantment/ (nombre, objetos, nivel maximo,
 * coste, encantamientos incompatibles...). Al ser data-driven, los clientes vanilla lo ven sin mods.
 * Si necesita un efecto que no existe en vanilla, se programa aqui en Java usando {@link #nivel}.
 *
 * Para anadir uno nuevo:
 *  1. Crear data/diesirae/enchantment/&lt;id&gt;.json
 *  2. Anadir el id a las tags de data/minecraft/tags/enchantment/ (mesa, aldeanos, botin...)
 *  3. Declarar su clave aqui y, si hace falta, su clase con el efecto y llamarla en {@link #register()}
 */
public final class Encantamientos {
    public static final String NAMESPACE = "diesirae";

    public static final ResourceKey<Enchantment> ANTIMAZO = clave("antimazo");

    /** Todos los encantamientos del mod, para comprobar en el arranque que se han cargado. */
    public static final java.util.List<ResourceKey<Enchantment>> TODOS = java.util.List.of(ANTIMAZO);

    private Encantamientos() {}

    public static void register() {
        Antimazo.register();
    }

    private static ResourceKey<Enchantment> clave(String id) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(NAMESPACE, id));
    }

    public static Optional<? extends Holder<Enchantment>> holder(LivingEntity entidad, ResourceKey<Enchantment> clave) {
        return entidad.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave);
    }

    /** Nivel del encantamiento en el equipo de la entidad (solo cuenta los huecos que define su JSON). */
    public static int nivel(LivingEntity entidad, ResourceKey<Enchantment> clave) {
        return holder(entidad, clave).map(h -> EnchantmentHelper.getEnchantmentLevel(h, entidad)).orElse(0);
    }
}
