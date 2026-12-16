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

    public static final ResourceKey<Enchantment> ESCARCHA = clave("escarcha");
    public static final ResourceKey<Enchantment> IMAN = clave("iman");
    /** La logica de Abanico esta en el disco del mod de armas (lee este encantamiento por su id). */
    public static final ResourceKey<Enchantment> ABANICO = clave("abanico");
    /** Golpes extra del disco sobre cada objetivo: logica en el disco del mod de armas. */
    public static final ResourceKey<Enchantment> REBOTE = clave("rebote");

    /** Encantamientos del gancho: su logica esta en el gancho del mod de armas (los lee por su id). */
    public static final ResourceKey<Enchantment> ALCANCE = clave("alcance");
    public static final ResourceKey<Enchantment> RETRACCION = clave("retraccion");
    public static final ResourceKey<Enchantment> DOBLE_CADENA = clave("doble_cadena");

    /** Tridente: bloquea Riptide, perlas y elitros del golpeado unos segundos. */
    public static final ResourceKey<Enchantment> ANCLA = clave("ancla");
    /** Tridente, de tesoro (no sale en la mesa vanilla): Riptide en seco con enfriamiento. */
    public static final ResourceKey<Enchantment> DILUVIO = clave("diluvio");

    /** Lanza: con shift + clic derecho se lanza como un tridente y vuelve sola a los pocos segundos. */
    public static final ResourceKey<Enchantment> JABALINA = clave("jabalina");
    /** Lanza: cada golpe deja una marca; con 3 marcas explotan y hacen dano extra. */
    public static final ResourceKey<Enchantment> SANGRIA = clave("sangria");

    /** Los que salen en la mesa de encantamientos vanilla. */
    public static final List<ResourceKey<Enchantment>> TODOS = List.of(VAMPIRISMO, DESANGRADO, ESCARCHA, IMAN, ABANICO, REBOTE,
        ALCANCE, RETRACCION, DOBLE_CADENA, ANCLA, JABALINA, SANGRIA);
    /** De tesoro: solo Mesa arcana, tienda o libros. */
    public static final List<ResourceKey<Enchantment>> TESORO = List.of(DILUVIO);

    private Encantamientos() {}

    private static ResourceKey<Enchantment> clave(String nombre) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("diesirae", nombre));
    }

    /**
     * Los encantamientos custom estan activos desde el dia 1 (Martin, 2026-12-10). Solo si en la config
     * bloquearConEpisodios = true se apagan mientras el mod de Episodios desactive los objetos custom (episodios 1 y 2).
     */
    public static boolean activos() {
        if (!DiesIraeEncantamientos.config().bloquearConEpisodios) return true;
        Object v = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
        return !(v instanceof java.util.function.BooleanSupplier s) || s.getAsBoolean();
    }

    /** Nivel del encantamiento en un objeto cualquiera (por ejemplo el disco que va volando). */
    public static int nivel(net.minecraft.world.level.Level mundo, net.minecraft.world.item.ItemStack objeto, ResourceKey<Enchantment> clave) {
        if (!activos() || objeto.isEmpty()) return 0;
        Holder<Enchantment> holder = mundo.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave).orElse(null);
        return holder == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(holder, objeto);
    }

    /** Nivel del encantamiento en el objeto de ese hueco (0 si no lo tiene o si los encantamientos custom estan apagados). */
    public static int nivel(LivingEntity entidad, EquipmentSlot hueco, ResourceKey<Enchantment> clave) {
        if (!activos()) return 0;
        Holder<Enchantment> holder = entidad.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave).orElse(null);
        if (holder == null) return 0;
        return EnchantmentHelper.getItemEnchantmentLevel(holder, entidad.getItemBySlot(hueco));
    }
}
