package net.diesirae.armas;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

/**
 * Pestaña "Dies Irae" del modo creativo con todos los objetos de los mods de Dies Irae (namespace diesirae):
 * armas y objetos, bloques (raideos, mesa arcana), pociones custom y libros de los encantamientos custom.
 * Se llena sola al abrirla, así que también salen los objetos de otros mods Dies Irae y los que se añadan después.
 */
public final class PestanaCreativo {
    public static final String NAMESPACE = "diesirae";
    public static final ResourceKey<CreativeModeTab> CLAVE =
        ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(NAMESPACE, "dies_irae"));

    private PestanaCreativo() {}

    public static void register() {
        CreativeModeTab pestana = FabricCreativeModeTab.builder()
            .title(Component.literal("Dies Irae"))
            .icon(() -> new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(NAMESPACE, "gancho"))
                .orElse(Items.NETHER_STAR)))
            .displayItems((parametros, salida) -> {
                for (Item item : BuiltInRegistries.ITEM) {
                    if (NAMESPACE.equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())) salida.accept(new ItemStack(item));
                }
                parametros.holders().lookup(Registries.POTION).ifPresent(pociones -> pociones.listElements()
                    .filter(h -> NAMESPACE.equals(h.key().identifier().getNamespace()))
                    .forEach(h -> {
                        for (Item tipo : new Item[] {Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW})
                            salida.accept(PotionContents.createItemStack(tipo, h));
                    }));
                parametros.holders().lookup(Registries.ENCHANTMENT).ifPresent(encs -> encs.listElements()
                    .filter(h -> NAMESPACE.equals(h.key().identifier().getNamespace()))
                    .forEach(h -> salida.accept(EnchantmentHelper.createBook(new EnchantmentInstance(h, h.value().getMaxLevel())))));
            })
            .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CLAVE, pestana);
    }

    /** Para la auditoría: cuántos objetos de diesirae hay registrados. */
    static long objetos() {
        return BuiltInRegistries.ITEM.stream().filter(i -> NAMESPACE.equals(BuiltInRegistries.ITEM.getKey(i).getNamespace())).count();
    }
}
