package net.diesirae.practica;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemContainerContents;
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

        KitsCustom.Kit guardado = KitsCustom.kitDe(modo);
        if (guardado != null) {
            KitsCustom.dar(p, guardado);
        } else {
            deSerie(s, p, modo, faltan);
        }
        KitsCustom.aplicarOrden(p, modo);
        p.inventoryMenu.broadcastChanges();
        return faltan;
    }

    private static void deSerie(ServerLevel s, ServerPlayer p, Modo modo, List<String> faltan) {
        Inventory inv = p.getInventory();
        armadura(s, p);
        if (modo.escudo) p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));

        ItemStack espada = enc(s, new ItemStack(Items.NETHERITE_SWORD), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
        ItemStack hacha = enc(s, new ItemStack(Items.NETHERITE_AXE), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
        ItemStack mazo = enc(s, new ItemStack(Items.MACE), Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 1);

        switch (modo.id()) {
            case "espada" -> {
                inv.setItem(0, espada);
                inv.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 4));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
            }
            case "hacha" -> {
                inv.setItem(0, hacha);
                inv.setItem(1, espada);
                inv.setItem(2, new ItemStack(Items.BOW));
                inv.setItem(3, new ItemStack(Items.GOLDEN_APPLE, 6));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
                inv.setItem(9, new ItemStack(Items.ARROW, 16));
            }
            case "mazo" -> {
                inv.setItem(0, espada);
                inv.setItem(1, hacha);
                inv.setItem(2, mazo);
                inv.setItem(3, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(4, new ItemStack(Items.ENDER_PEARL, 8));
                inv.setItem(5, new ItemStack(Items.GOLDEN_APPLE, 8));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 32));
            }
            case "diesirae" -> {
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
                darMod(inv, "estandarte_heroe", "Estandarte del héroe", faltan);
                darMod(inv, "brujula_auxilio", "Brújula de auxilio", faltan);
                darMod(inv, "totem_juicio", "Tótem del Juicio", faltan);
                Optional<Holder.Reference<Potion>> antimazo = BuiltInRegistries.POTION.get(Identifier.fromNamespaceAndPath("diesirae", "antimazo"));
                if (antimazo.isPresent()) inv.add(pocion(Items.POTION, antimazo.get(), 3));
                ItemStack tridente = enc(s, new ItemStack(Items.TRIDENT), Enchantments.LOYALTY, 3, Enchantments.UNBREAKING, 3);
                if (!encantarMod(s, tridente, "diluvio")) {
                    faltan.add("Diluvio");
                    tridente = enc(s, new ItemStack(Items.TRIDENT), Enchantments.RIPTIDE, 3, Enchantments.UNBREAKING, 3);
                }
                inv.add(tridente);
                extras(s, inv, faltan);
            }
            case "discos" -> {
                inv.setItem(0, espada);
                ItemStack net = disco(s, "netherita", faltan);
                ItemStack dia = disco(s, "diamante", faltan);
                ItemStack oro = disco(s, "oro", faltan);
                if (net != null) { modMax(s, net, "rebote", faltan); modMax(s, net, "escarcha", faltan); inv.setItem(1, net); }
                if (dia != null) { modMax(s, dia, "abanico", faltan); modMax(s, dia, "iman", faltan); inv.setItem(2, dia); }
                if (oro != null) { Bots.encantar(s, oro, Enchantments.FIRE_ASPECT, 2); modMax(s, oro, "iman", faltan); inv.setItem(3, oro); }
                inv.setItem(4, new ItemStack(Items.GOLDEN_APPLE, 12));
                inv.setItem(5, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(6, pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                inv.setItem(7, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(8, new ItemStack(Items.WATER_BUCKET));
                for (int i = 0; i < 6; i++) inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                inv.add(new ItemStack(Items.COBWEB, 16));
                extras(s, inv, faltan);
            }
            case "gancho" -> {
                inv.setItem(0, espada);
                Optional<Item> g = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "gancho"));
                if (g.isPresent()) {
                    ItemStack gancho = enc(s, new ItemStack(g.get()), Enchantments.UNBREAKING, 3, null, 0);
                    modMax(s, gancho, "alcance", faltan);
                    modMax(s, gancho, "retraccion", faltan);
                    modMax(s, gancho, "doble_cadena", faltan);
                    inv.setItem(1, gancho);
                } else faltan.add("Gancho");
                inv.setItem(2, hacha);
                inv.setItem(3, mazo);
                inv.setItem(4, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(5, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(6, new ItemStack(Items.GOLDEN_APPLE, 12));
                inv.setItem(7, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(8, new ItemStack(Items.WATER_BUCKET));
                for (int i = 0; i < 6; i++) inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                extras(s, inv, faltan);
            }
            case "tridente" -> {
                Optional<Item> lanzaItem = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace("netherite_spear"));
                if (lanzaItem.isPresent() && lanzaItem.get() != Items.AIR) {
                    ItemStack lanza = enc(s, new ItemStack(lanzaItem.get()), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
                    modMax(s, lanza, "jabalina", faltan);
                    modMax(s, lanza, "sangria", faltan);
                    inv.setItem(0, lanza);
                } else {
                    faltan.add("Lanza de netherita");
                    inv.setItem(0, espada.copy());
                }
                ItemStack riptide = enc(s, new ItemStack(Items.TRIDENT), Enchantments.RIPTIDE, 3, Enchantments.IMPALING, 5);
                Bots.encantar(s, riptide, Enchantments.UNBREAKING, 3);
                modMax(s, riptide, "diluvio", faltan);
                ItemStack leal = enc(s, new ItemStack(Items.TRIDENT), Enchantments.LOYALTY, 3, Enchantments.IMPALING, 5);
                Bots.encantar(s, leal, Enchantments.UNBREAKING, 3);
                modMax(s, leal, "ancla", faltan);
                inv.setItem(1, riptide);
                inv.setItem(2, leal);
                inv.setItem(3, espada);
                inv.setItem(4, new ItemStack(Items.GOLDEN_APPLE, 12));
                inv.setItem(5, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(6, pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                inv.setItem(7, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(8, new ItemStack(Items.WATER_BUCKET));
                for (int i = 0; i < 6; i++) inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                extras(s, inv, faltan);
            }
            default -> inv.setItem(0, espada);
        }
    }

    /** Bolsa con una armadura de repuesto y 2 shulkers de pociones (kits de Dies Irae). */
    private static void extras(ServerLevel s, Inventory inv, List<String> faltan) {
        Optional<Item> bolsaItem = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "bolsa_armadura"));
        if (bolsaItem.isPresent()) {
            ItemStack bolsa = new ItemStack(bolsaItem.get());
            NonNullList<ItemStack> piezas = NonNullList.withSize(4, ItemStack.EMPTY);
            piezas.set(0, enc(s, new ItemStack(Items.NETHERITE_HELMET), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
            piezas.set(1, enc(s, new ItemStack(Items.NETHERITE_CHESTPLATE), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
            piezas.set(2, enc(s, new ItemStack(Items.NETHERITE_LEGGINGS), Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3));
            ItemStack botas = enc(s, new ItemStack(Items.NETHERITE_BOOTS), Enchantments.PROTECTION, 4, Enchantments.FEATHER_FALLING, 4);
            piezas.set(3, enc(s, botas, Enchantments.UNBREAKING, 3, null, 0));
            bolsa.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(piezas));
            inv.add(bolsa);
        } else if (!faltan.contains("Bolsa de armadura")) faltan.add("Bolsa de armadura");

        NonNullList<ItemStack> a = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) a.set(i, pocion(Items.POTION, i < 14 ? Potions.STRONG_STRENGTH : Potions.STRONG_SWIFTNESS, 1));
        inv.add(shulker("purple_shulker_box", "Fuerza II y Velocidad II", ChatFormatting.LIGHT_PURPLE, a));

        Optional<Holder.Reference<Potion>> antimazo = BuiltInRegistries.POTION.get(Identifier.fromNamespaceAndPath("diesirae", "long_antimazo"));
        if (antimazo.isEmpty()) faltan.add("Antimazo largo");
        NonNullList<ItemStack> b = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) {
            boolean fuego = i < 14 || antimazo.isEmpty();
            b.set(i, fuego ? pocion(Items.POTION, Potions.LONG_FIRE_RESISTANCE, 1) : pocion(Items.POTION, antimazo.get(), 1));
        }
        inv.add(shulker("orange_shulker_box", "Resistencia al fuego y Antimazo (largas)", ChatFormatting.GOLD, b));
    }

    private static ItemStack shulker(String id, String nombre, ChatFormatting color, NonNullList<ItemStack> contenido) {
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id))
            .or(() -> BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace("shulker_box")))
            .orElse(Items.CHEST);
        ItemStack st = new ItemStack(item);
        st.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contenido));
        st.set(DataComponents.CUSTOM_NAME, Component.literal(nombre).withStyle(x -> x.withItalic(false).withColor(color)));
        return st;
    }

    private static ItemStack disco(ServerLevel s, String material, List<String> faltan) {
        Optional<Item> d = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "disco_" + material));
        if (d.isEmpty() || d.get() == Items.AIR) {
            if (!faltan.contains("Discos")) faltan.add("Discos");
            return null;
        }
        return enc(s, new ItemStack(d.get()), Enchantments.UNBREAKING, 3, null, 0);
    }

    private static void modMax(ServerLevel s, ItemStack st, String id, List<String> faltan) {
        if (!encantarMod(s, st, id)) {
            String n = Character.toUpperCase(id.charAt(0)) + id.substring(1).replace('_', ' ');
            if (!faltan.contains(n)) faltan.add(n);
        }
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
