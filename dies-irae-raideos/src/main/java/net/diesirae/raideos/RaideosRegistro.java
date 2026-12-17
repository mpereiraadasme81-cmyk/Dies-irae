package net.diesirae.raideos;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.List;

/** Bloque y objetos del mod (necesitan el mod tambien en el cliente). */
public final class RaideosRegistro {
    public static final String NS = "diesirae";

    public static Block NUCLEO;
    public static Item NUCLEO_ITEM;
    public static Item C4;
    public static Item MANDO;
    public static Item POLVORA;
    public static Item COHETE;

    private RaideosRegistro() {}

    private static ResourceKey<Item> item(String id) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, id));
    }

    private static ItemLore lore(String id, int lineas) {
        Component[] l = new Component[lineas];
        for (int i = 0; i < lineas; i++)
            l[i] = Component.translatable("item.diesirae." + id + ".desc" + (i + 1)).withStyle(i == lineas - 1 ? ChatFormatting.DARK_GRAY : ChatFormatting.GRAY);
        return new ItemLore(List.of(l));
    }

    public static void register() {
        ResourceKey<Block> nucleoId = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(NS, "nucleo_base"));
        NUCLEO = Registry.register(BuiltInRegistries.BLOCK, nucleoId, new NucleoBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_RED)
            .strength(5f, 1200f)
            .lightLevel(s -> 7)
            .setId(nucleoId)));
        NUCLEO_ITEM = Registry.register(BuiltInRegistries.ITEM, item("nucleo_base"), new BlockItem(NUCLEO, new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("block.diesirae.nucleo_base.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("block.diesirae.nucleo_base.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("block.diesirae.nucleo_base.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .useBlockDescriptionPrefix()
            .setId(item("nucleo_base"))));

        C4 = Registry.register(BuiltInRegistries.ITEM, item("carga_c4"), new CargaItem(new Item.Properties()
            .stacksTo(16)
            .rarity(Rarity.RARE)
            .component(DataComponents.LORE, lore("carga_c4", 2))
            .setId(item("carga_c4")), Explosivos.Tipo.C4));
        MANDO = Registry.register(BuiltInRegistries.ITEM, item("mando_c4"), new MandoItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.RARE)
            .component(DataComponents.LORE, lore("mando_c4", 2))
            .setId(item("mando_c4"))));
        POLVORA = Registry.register(BuiltInRegistries.ITEM, item("carga_polvora"), new CargaItem(new Item.Properties()
            .stacksTo(16)
            .component(DataComponents.LORE, lore("carga_polvora", 2))
            .setId(item("carga_polvora")), Explosivos.Tipo.POLVORA));
        COHETE = Registry.register(BuiltInRegistries.ITEM, item("cohete_asedio"), new CoheteItem(new Item.Properties()
            .stacksTo(16)
            .rarity(Rarity.UNCOMMON)
            .component(DataComponents.LORE, lore("cohete_asedio", 2))
            .setId(item("cohete_asedio"))));
    }
}
