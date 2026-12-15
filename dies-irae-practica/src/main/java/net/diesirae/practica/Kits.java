package net.diesirae.practica;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Kits de cada modo. Reemplazan el inventario entero. */
public final class Kits {
    private Kits() {}

    /** Devuelve los objetos de Dies Irae que no están instalados (para avisar). */
    public static List<String> dar(ServerPlayer p, Modo modo) {
        ServerLevel s = (ServerLevel) p.level();
        List<String> faltan = new ArrayList<>();
        Inventory inv = p.getInventory();
        inv.clearContent();
        p.getCooldowns().removeCooldown(Identifier.withDefaultNamespace("shield"));

        armadura(s, p);
        if (modo.escudo) p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));

        ItemStack espada = enc(s, new ItemStack(Items.NETHERITE_SWORD), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
        ItemStack hacha = enc(s, new ItemStack(Items.NETHERITE_AXE), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
        ItemStack mazo = enc(s, new ItemStack(Items.MACE), Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 1);

        switch (modo) {
            case ESPADA -> {
                inv.setItem(0, espada);
                inv.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 4));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
            }
            case HACHA -> {
                inv.setItem(0, hacha);
                inv.setItem(1, espada);
                inv.setItem(2, new ItemStack(Items.BOW));
                inv.setItem(3, new ItemStack(Items.GOLDEN_APPLE, 6));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
                inv.setItem(9, new ItemStack(Items.ARROW, 16));
            }
            case MAZO -> {
                inv.setItem(0, espada);
                inv.setItem(1, hacha);
                inv.setItem(2, mazo);
                inv.setItem(3, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(4, new ItemStack(Items.ENDER_PEARL, 8));
                inv.setItem(5, new ItemStack(Items.GOLDEN_APPLE, 8));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
            }
            case DIESIRAE -> {
                if (!encantarMod(s, espada, "vampirismo")) faltan.add("Vampirismo");
                if (!encantarMod(s, hacha, "desangrado")) faltan.add("Desangrado");
                inv.setItem(0, espada);
                inv.setItem(1, hacha);
                inv.setItem(2, new ItemStack(Items.GOLDEN_APPLE, 16));
                inv.setItem(3, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(4, pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 4));
                inv.setItem(5, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(6, mazo);
                inv.setItem(7, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(8, new ItemStack(Items.WATER_BUCKET));
                inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 8));
                inv.add(new ItemStack(Items.COBWEB, 16));
                darMod(inv, "gancho", "Gancho", faltan);
                darMod(inv, "perla_infinita", "Perla infinita", faltan);
                darMod(inv, "bolsa_armadura", "Bolsa de armadura", faltan);
                darMod(inv, "estandarte_heroe", "Estandarte del héroe", faltan);
                darMod(inv, "brujula_auxilio", "Brújula de auxilio", faltan);
                darMod(inv, "totem_juicio", "Tótem del Juicio", faltan);
                Optional<Holder.Reference<Potion>> antimazo = BuiltInRegistries.POTION.get(Identifier.fromNamespaceAndPath("diesirae", "antimazo"));
                if (antimazo.isPresent()) inv.add(pocion(Items.POTION, antimazo.get(), 3));
                else faltan.add("Poción de Antimazo");
                ItemStack tridente = enc(s, new ItemStack(Items.TRIDENT), Enchantments.LOYALTY, 3, Enchantments.UNBREAKING, 3);
                if (!encantarMod(s, tridente, "diluvio")) {
                    faltan.add("Diluvio");
                    tridente = enc(s, new ItemStack(Items.TRIDENT), Enchantments.RIPTIDE, 3, Enchantments.UNBREAKING, 3);
                }
                inv.add(tridente);
            }
        }
        p.inventoryMenu.broadcastChanges();
        return faltan;
    }

    private static void armadura(ServerLevel s, ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.HEAD, enc(s, new ItemStack(Items.NETHERITE_HELMET), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
        p.setItemSlot(EquipmentSlot.CHEST, enc(s, new ItemStack(Items.NETHERITE_CHESTPLATE), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
        p.setItemSlot(EquipmentSlot.LEGS, enc(s, new ItemStack(Items.NETHERITE_LEGGINGS), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
        ItemStack botas = enc(s, new ItemStack(Items.NETHERITE_BOOTS), Enchantments.PROTECTION, 4, Enchantments.FEATHER_FALLING, 4);
        p.setItemSlot(EquipmentSlot.FEET, enc(s, botas, Enchantments.UNBREAKING, 3, null, 0));
    }

    private static ItemStack pocion(Item tipo, Holder<Potion> pocion, int cantidad) {
        ItemStack st = PotionContents.createItemStack(tipo, pocion);
        st.setCount(Math.min(cantidad, st.getMaxStackSize()));
        return st;
    }

    private static ItemStack enc(ServerLevel s, ItemStack st, ResourceKey<Enchantment> a, int na, ResourceKey<Enchantment> b, int nb) {
        if (a != null) Bots.encantar(s, st, a, na);
        if (b != null) Bots.encantar(s, st, b, nb);
        return st;
    }

    private static boolean encantarMod(ServerLevel s, ItemStack st, String id) {
        ResourceKey<Enchantment> clave = ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("diesirae", id));
        var h = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave);
        h.ifPresent(e -> st.enchant(e, e.value().getMaxLevel()));
        return h.isPresent();
    }

    private static void darMod(Inventory inv, String id, String nombre, List<String> faltan) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", id));
        if (item.isPresent()) inv.add(new ItemStack(item.get()));
        else faltan.add(nombre);
    }
}
