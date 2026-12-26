package net.diesirae.armas.gancho;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.antiradiacion.Antiradiacion;
import net.diesirae.armas.bolsa.BolsaArmaduraItem;
import net.minecraft.world.item.equipment.ArmorType;
import net.diesirae.armas.perla.PerlaInfinitaItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Weapon;

import java.util.List;

/** Objetos y entidades propios del mod (necesitan el mod tambien en el cliente). */
public final class ArmasRegistro {
    public static final String NS = "diesirae";

    public static final ResourceKey<Item> GANCHO_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "gancho"));
    public static final ResourceKey<EntityType<?>> CADENA_ID =
        ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(NS, "cadena_gancho"));

    public static final ResourceKey<Item> BOLSA_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "bolsa_armadura"));

    public static final ResourceKey<Item> PERLA_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "perla_infinita"));

    public static final ResourceKey<Item> OJO_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "ojo_del_juicio"));

    public static final ResourceKey<Item> TOTEM_JUICIO_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "totem_juicio"));

    public static final ResourceKey<Item> ESTANDARTE_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "estandarte_heroe"));

    public static Item GANCHO;
    public static Item ESTANDARTE;
    public static final ResourceKey<Item> BRUJULA_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "brujula_auxilio"));
    public static Item BRUJULA_AUXILIO;
    public static final ResourceKey<Item> BRUJULA_EXPLORADOR_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "brujula_explorador"));
    public static Item BRUJULA_EXPLORADOR;
    public static final ResourceKey<Item> MANZANA_CABEZA_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "manzana_cabeza_dorada"));
    public static Item MANZANA_CABEZA;
    public static final ResourceKey<Item> CALIZ_ID = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "caliz_resurreccion"));
    public static Item CALIZ;
    public static Item TOTEM_JUICIO;
    public static Item OJO_DEL_JUICIO;
    public static final java.util.List<Item> ANTIRADIACION = new java.util.ArrayList<>();
    public static Item PERLA_INFINITA;
    public static Item BOLSA_ARMADURA;
    public static EntityType<CadenaGancho> CADENA;
    public static EntityType<net.diesirae.armas.disco.DiscoEntity> DISCO;
    public static final java.util.List<Item> DISCOS = new java.util.ArrayList<>();

    private ArmasRegistro() {}

    private static CompoundTag marca(String id) {
        return marca("diesirae_arma", id);
    }

    private static CompoundTag marca(String clave, String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString(clave, id);
        return tag;
    }

    /** False si otro mod (Episodios) ha desactivado los objetos custom. Sin ese mod, siempre activos. */
    public static boolean itemsCustomActivos() {
        Object v = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
        return !(v instanceof java.util.function.BooleanSupplier s) || s.getAsBoolean();
    }

    public static void register() {
        // Mismas stats que el mazo vanilla: el bonus por caida lo hereda de MaceItem.
        Item.Properties props = new Item.Properties()
            .rarity(Rarity.EPIC)
            .durability(500)
            .component(DataComponents.TOOL, MaceItem.createToolProperties())
            .repairable(Items.IRON_INGOT)
            .attributes(MaceItem.createAttributes())
            .enchantable(15)
            .component(DataComponents.WEAPON, new Weapon(1))
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.gancho.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.gancho.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.gancho.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            // Marca comun de los objetos custom de Dies Irae (el mod de episodios los bloquea por esta clave).
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("gancho")))
            .setId(GANCHO_ID);
        GANCHO = Registry.register(BuiltInRegistries.ITEM, GANCHO_ID, new GanchoItem(props));

        BOLSA_ARMADURA = Registry.register(BuiltInRegistries.ITEM, BOLSA_ID, new BolsaArmaduraItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.bolsa_armadura.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.bolsa_armadura.desc2").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "bolsa_armadura")))
            .setId(BOLSA_ID)));

        PERLA_INFINITA = Registry.register(BuiltInRegistries.ITEM, PERLA_ID, new PerlaInfinitaItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.perla_infinita.desc1").withStyle(ChatFormatting.GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "perla_infinita")))
            .setId(PERLA_ID)));

        String[][] piezas = {{"casco", "HELMET"}, {"pechera", "CHESTPLATE"}, {"pantalones", "LEGGINGS"}, {"botas", "BOOTS"}};
        for (String[] pz : piezas) {
            ResourceKey<Item> id = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, pz[0] + "_antiradiacion"));
            Item item = new Item(new Item.Properties()
                .humanoidArmor(Antiradiacion.MATERIAL, ArmorType.valueOf(pz[1]))
                .component(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("item.diesirae.antiradiacion.desc1").withStyle(ChatFormatting.GRAY),
                    Component.translatable("item.diesirae.antiradiacion.desc2").withStyle(ChatFormatting.DARK_GRAY))))
                .component(DataComponents.CUSTOM_DATA, Antiradiacion.marca())
                .setId(id));
            ANTIRADIACION.add(Registry.register(BuiltInRegistries.ITEM, id, item));
        }

        OJO_DEL_JUICIO = Registry.register(BuiltInRegistries.ITEM, OJO_ID, new Item(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.ojo_del_juicio.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.ojo_del_juicio.desc2").withStyle(ChatFormatting.GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "ojo_del_juicio")))
            .setId(OJO_ID)));

        // Totem del Juicio: mismo efecto que el totem vanilla, pero solo salva de muertes PvP (ver totem.Totems).
        TOTEM_JUICIO = Registry.register(BuiltInRegistries.ITEM, TOTEM_JUICIO_ID, new Item(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .component(DataComponents.DEATH_PROTECTION, net.minecraft.world.item.component.DeathProtection.TOTEM_OF_UNDYING)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.totem_juicio.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.totem_juicio.desc2").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "totem_juicio")))
            .setId(TOTEM_JUICIO_ID)));

        ESTANDARTE = Registry.register(BuiltInRegistries.ITEM, ESTANDARTE_ID, new net.diesirae.armas.estandarte.EstandarteItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .durability(64)
            .repairable(Items.GOLD_INGOT)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.estandarte_heroe.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.estandarte_heroe.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.estandarte_heroe.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "estandarte_heroe")))
            .setId(ESTANDARTE_ID)));

        BRUJULA_AUXILIO = Registry.register(BuiltInRegistries.ITEM, BRUJULA_ID, new net.diesirae.armas.brujula.BrujulaAuxilioItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .durability(20)
            .repairable(Items.ENDER_PEARL)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.brujula_auxilio.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.brujula_auxilio.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.brujula_auxilio.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "brujula_auxilio")))
            .setId(BRUJULA_ID)));

        // Brujula del explorador: busca estructuras y apunta a ellas (ver explorador.BrujulaExploradorItem).
        BRUJULA_EXPLORADOR = Registry.register(BuiltInRegistries.ITEM, BRUJULA_EXPLORADOR_ID, new net.diesirae.armas.explorador.BrujulaExploradorItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.RARE)
            // 30 busquedas: con el ultimo punto no se rompe, solo deja de buscar hasta repararla.
            .durability(31)
            .repairable(Items.AMETHYST_SHARD)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.brujula_explorador.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.brujula_explorador.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.brujula_explorador.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "brujula_explorador")))
            .setId(BRUJULA_EXPLORADOR_ID)));

        // Manzana de cabeza dorada: comida de ultra late game (efectos en manzana.ManzanaCabezaItem).
        float segundosComer = (float) Math.max(0.1, DiesIraeArmas.config().manzanaCabeza.segundosComer);
        MANZANA_CABEZA = Registry.register(BuiltInRegistries.ITEM, MANZANA_CABEZA_ID, new net.diesirae.armas.manzana.ManzanaCabezaItem(new Item.Properties()
            .stacksTo(16)
            .rarity(Rarity.EPIC)
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(6).saturationModifier(1.2f).alwaysEdible().build(),
                net.minecraft.world.item.component.Consumables.defaultFood().consumeSeconds(segundosComer).build())
            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.manzana_cabeza_dorada.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.manzana_cabeza_dorada.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.manzana_cabeza_dorada.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "manzana_cabeza_dorada")))
            .setId(MANZANA_CABEZA_ID)));

        // Caliz de resurreccion: revive a un jugador muerto en hardcore (ver resurreccion.Resurreccion).
        CALIZ = Registry.register(BuiltInRegistries.ITEM, CALIZ_ID, new net.diesirae.armas.resurreccion.CalizItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .fireResistant()
            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.diesirae.caliz_resurreccion.desc1").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.caliz_resurreccion.desc2").withStyle(ChatFormatting.GRAY),
                Component.translatable("item.diesirae.caliz_resurreccion.desc3").withStyle(ChatFormatting.DARK_GRAY))))
            .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("diesirae_objeto", "caliz_resurreccion")))
            .setId(CALIZ_ID)));

        // Discos arrojadizos: material, dano, durabilidad, encantabilidad.
        Object[][] discos = {
            {"cobre", 4.0f, 180, 13, Items.COPPER_INGOT, false},
            {"hierro", 5.0f, 250, 14, Items.IRON_INGOT, false},
            {"oro", 4.0f, 60, 22, Items.GOLD_INGOT, false},
            {"diamante", 6.0f, 1000, 10, Items.DIAMOND, false},
            {"netherita", 7.0f, 1500, 15, Items.NETHERITE_INGOT, true},
        };
        for (Object[] d : discos) {
            ResourceKey<Item> id = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NS, "disco_" + d[0]));
            Item.Properties p = new Item.Properties()
                .durability((Integer) d[2])
                .enchantable((Integer) d[3])
                .repairable((Item) d[4])
                .component(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("item.diesirae.disco.desc1").withStyle(ChatFormatting.GRAY),
                    Component.translatable("item.diesirae.disco.desc2", d[1]).withStyle(ChatFormatting.DARK_GREEN))))
                .component(DataComponents.CUSTOM_DATA, CustomData.of(marca("disco")))
                .setId(id);
            if ((Boolean) d[5]) p = p.fireResistant();
            DISCOS.add(Registry.register(BuiltInRegistries.ITEM, id, new net.diesirae.armas.disco.DiscoItem(p, (Float) d[1])));
        }

        ResourceKey<EntityType<?>> discoId = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(NS, "disco"));
        DISCO = Registry.register(BuiltInRegistries.ENTITY_TYPE, discoId,
            EntityType.Builder.<net.diesirae.armas.disco.DiscoEntity>of(net.diesirae.armas.disco.DiscoEntity::new, MobCategory.MISC)
                .sized(0.5f, 0.25f)
                .noSave()
                .noSummon()
                .clientTrackingRange(6)
                .updateInterval(1)
                .build(discoId));

        CADENA = Registry.register(BuiltInRegistries.ENTITY_TYPE, CADENA_ID,
            EntityType.Builder.<CadenaGancho>of(CadenaGancho::new, MobCategory.MISC)
                .sized(0.25f, 0.25f)
                .noSave()
                .noSummon()
                .clientTrackingRange(8)
                .updateInterval(1)
                .build(CADENA_ID));
    }
}
