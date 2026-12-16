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
                // Espada, manzanas y pociones arrojadizas de Fuerza II y Velocidad II.
                inv.setItem(0, espada);
                inv.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 8));
                inv.setItem(2, pocion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH, 1));
                inv.setItem(3, pocion(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS, 1));
                inv.setItem(4, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 64));
                for (int i = 0; i < 5; i++) {
                    inv.setItem(9 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH, 1));
                    inv.setItem(18 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS, 1));
                }
            }
            case "mazo" -> {
                // Dos ganchos con los encantamientos del mazo (Densidad V + Ráfaga de viento III, y Brecha IV).
                Optional<Item> g = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "gancho"));
                Item base = g.isPresent() && g.get() != Items.AIR ? g.get() : Items.MACE;
                if (base == Items.MACE) faltan.add("Gancho");
                ItemStack densidad = enc(s, new ItemStack(base), Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 3);
                Bots.encantar(s, densidad, Enchantments.UNBREAKING, 3);
                ItemStack brecha = enc(s, new ItemStack(base), Enchantments.BREACH, 4, Enchantments.UNBREAKING, 3);
                inv.setItem(0, espada);
                inv.setItem(1, densidad);
                inv.setItem(2, brecha);
                inv.setItem(3, hacha);
                inv.setItem(4, new ItemStack(Items.WIND_CHARGE, 64));
                ponerMod(inv, 5, "perla_infinita", "Perla infinita", faltan);
                inv.setItem(6, new ItemStack(Items.GOLDEN_APPLE, 64));
                inv.setItem(7, pocion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH, 1));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(9, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(10, new ItemStack(Items.WIND_CHARGE, 64));
                for (int i = 0; i < 5; i++) inv.setItem(18 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH, 1));
                for (int i = 0; i < 6; i++) inv.setItem(27 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS, 1));
                for (int i = 0; i < 4; i++) inv.setItem(11 + i, pocion(Items.SPLASH_POTION, Potions.LONG_FIRE_RESISTANCE, 1));
            }
            case "diesirae" -> {
                // Espada: Vampirismo + Filo V + Aspecto ígneo II. Hacha: Desangrado.
                if (!encantarMod(s, espada, "vampirismo")) faltan.add("Vampirismo");
                Bots.encantar(s, espada, Enchantments.FIRE_ASPECT, 2);
                if (!encantarMod(s, hacha, "desangrado")) faltan.add("Desangrado");
                // Dos ganchos: Densidad V + Ráfaga de viento I, y Brecha IV + Retracción.
                Optional<Item> g = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "gancho"));
                Item baseG = g.isPresent() && g.get() != Items.AIR ? g.get() : Items.MACE;
                if (baseG == Items.MACE) faltan.add("Gancho");
                ItemStack ganchoDensidad = enc(s, new ItemStack(baseG), Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 1);
                Bots.encantar(s, ganchoDensidad, Enchantments.UNBREAKING, 3);
                ItemStack ganchoBrecha = enc(s, new ItemStack(baseG), Enchantments.BREACH, 4, Enchantments.UNBREAKING, 3);
                modMax(s, ganchoBrecha, "retraccion", faltan);
                // Lanza: Embestida III + Jabalina + Filo V.
                Optional<Item> lanzaItem = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace("netherite_spear"));
                ItemStack lanza;
                if (lanzaItem.isPresent() && lanzaItem.get() != Items.AIR) {
                    lanza = enc(s, new ItemStack(lanzaItem.get()), Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3);
                    encVanilla(s, lanza, "lunge", 3, faltan);
                    modMax(s, lanza, "jabalina", faltan);
                } else {
                    faltan.add("Lanza de netherita");
                    lanza = ItemStack.EMPTY;
                }
                ItemStack tridente = enc(s, new ItemStack(Items.TRIDENT), Enchantments.RIPTIDE, 3, Enchantments.IMPALING, 5);
                Bots.encantar(s, tridente, Enchantments.UNBREAKING, 3);
                modMax(s, tridente, "diluvio", faltan);
                // Dos discos distintos: Rebote + Escarcha, y Abanico + Imán.
                ItemStack discoRebote = disco(s, "netherita", faltan);
                ItemStack discoAbanico = disco(s, "diamante", faltan);
                if (discoRebote != null) { modMax(s, discoRebote, "rebote", faltan); modMax(s, discoRebote, "escarcha", faltan); }
                if (discoAbanico != null) { modMax(s, discoAbanico, "abanico", faltan); modMax(s, discoAbanico, "iman", faltan); }

                inv.setItem(0, espada);
                inv.setItem(1, hacha);
                inv.setItem(2, ganchoDensidad);
                inv.setItem(3, ganchoBrecha);
                inv.setItem(4, lanza);
                ponerMod(inv, 5, "perla_infinita", "Perla infinita", faltan);
                inv.setItem(6, new ItemStack(Items.GOLDEN_APPLE, 64));
                inv.setItem(7, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(8, tridente);
                inv.setItem(9, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(10, new ItemStack(Items.WIND_CHARGE, 64));
                if (discoRebote != null) inv.setItem(11, discoRebote);
                if (discoAbanico != null) inv.setItem(12, discoAbanico);
                ponerMod(inv, 13, "estandarte_heroe", "Estandarte del héroe", faltan);
                ponerMod(inv, 14, "brujula_auxilio", "Brújula de auxilio", faltan);
                ponerMod(inv, 15, "totem_juicio", "Tótem del Juicio", faltan);
                inv.setItem(16, new ItemStack(Items.WATER_BUCKET));
                // Sin carne: las 64 manzanas alcanzan y así caben la bolsa y los 2 shulkers.
                // Pociones arrojadizas: Fuerza II, Velocidad II, Resistencia al fuego 8 min, Antimazo 8 min.
                Optional<Holder.Reference<Potion>> antimazo = BuiltInRegistries.POTION.get(Identifier.fromNamespaceAndPath("diesirae", "long_antimazo"));
                for (int i = 0; i < 4; i++) {
                    inv.setItem(18 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH, 1));
                    inv.setItem(22 + i, pocion(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS, 1));
                    inv.setItem(27 + i, pocion(Items.SPLASH_POTION, Potions.LONG_FIRE_RESISTANCE, 1));
                    if (antimazo.isPresent()) inv.setItem(31 + i, pocion(Items.SPLASH_POTION, antimazo.get(), 1));
                }
                if (antimazo.isEmpty()) faltan.add("Antimazo");
                extras(s, inv, faltan);
            }
            case "discos" -> {
                inv.setItem(0, espada);
                ItemStack net = disco(s, "netherita", faltan);
                ItemStack dia = disco(s, "diamante", faltan);
                ItemStack hie = disco(s, "hierro", faltan);
                ItemStack oro = disco(s, "oro", faltan);
                ItemStack cob = disco(s, "cobre", faltan);
                if (net != null) { modMax(s, net, "rebote", faltan); modMax(s, net, "escarcha", faltan); inv.setItem(1, net); }
                if (dia != null) { modMax(s, dia, "abanico", faltan); inv.setItem(2, dia); }
                if (hie != null) { modMax(s, hie, "iman", faltan); inv.setItem(3, hie); }
                if (oro != null) { Bots.encantar(s, oro, Enchantments.FIRE_ASPECT, 2); inv.setItem(4, oro); }
                if (cob != null) inv.setItem(5, cob);
                inv.setItem(6, new ItemStack(Items.GOLDEN_APPLE, 12));
                inv.setItem(7, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(9, new ItemStack(Items.COBWEB, 16));
                inv.setItem(10, new ItemStack(Items.WATER_BUCKET));
                for (int i = 0; i < 6; i++) inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                extras(s, inv, faltan);
            }
            case "gancho" -> {
                ItemStack densidad = enc(s, new ItemStack(Items.MACE), Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 1);
                inv.setItem(0, espada);
                Optional<Item> g = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", "gancho"));
                if (g.isPresent() && g.get() != Items.AIR) {
                    ItemStack gancho = enc(s, new ItemStack(g.get()), Enchantments.UNBREAKING, 3, null, 0);
                    modMax(s, gancho, "alcance", faltan);
                    modMax(s, gancho, "retraccion", faltan);
                    modMax(s, gancho, "doble_cadena", faltan);
                    inv.setItem(1, gancho);
                } else faltan.add("Gancho");
                inv.setItem(2, densidad);
                inv.setItem(3, hacha);
                inv.setItem(4, new ItemStack(Items.WIND_CHARGE, 64));
                inv.setItem(5, new ItemStack(Items.ENDER_PEARL, 16));
                inv.setItem(6, new ItemStack(Items.GOLDEN_APPLE, 12));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(9, new ItemStack(Items.WATER_BUCKET));
                for (int i = 0; i < 6; i++) inv.add(pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
                extras(s, inv, faltan);
            }
            case "construccion" -> {
                inv.setItem(0, espada);
                inv.setItem(1, hacha);
                inv.setItem(2, new ItemStack(Items.COBBLESTONE, 64));
                inv.setItem(3, new ItemStack(Items.WATER_BUCKET));
                inv.setItem(4, new ItemStack(Items.LAVA_BUCKET));
                inv.setItem(5, new ItemStack(Items.COBWEB, 16));
                inv.setItem(6, new ItemStack(Items.ENDER_PEARL, 8));
                inv.setItem(7, new ItemStack(Items.GOLDEN_APPLE, 8));
                inv.setItem(8, new ItemStack(Items.COOKED_BEEF, 64));
                inv.setItem(9, new ItemStack(Items.COBBLESTONE, 64));
                inv.setItem(10, new ItemStack(Items.WATER_BUCKET));
                inv.setItem(11, new ItemStack(Items.LAVA_BUCKET));
                inv.setItem(12, enc(s, new ItemStack(Items.DIAMOND_PICKAXE), Enchantments.EFFICIENCY, 5, Enchantments.UNBREAKING, 3));
            }
            default -> inv.setItem(0, espada);
        }
    }

    /** Encantamiento vanilla buscado por id (por si la constante no existe en esta versión). */
    private static void encVanilla(ServerLevel s, ItemStack st, String id, int nivel, List<String> faltan) {
        ResourceKey<Enchantment> clave = ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(id));
        var h = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave);
        if (h.isPresent()) st.enchant(h.get(), nivel);
        else faltan.add(id);
    }

    private static void ponerMod(Inventory inv, int hueco, String id, String nombre, List<String> faltan) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("diesirae", id));
        if (item.isPresent() && item.get() != Items.AIR) inv.setItem(hueco, new ItemStack(item.get()));
        else faltan.add(nombre);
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
