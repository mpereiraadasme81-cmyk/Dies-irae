package net.diesirae.armas.antiradiacion;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Traje antirradiacion: 4 piezas (casco, pechera, pantalones, botas). Cada pieza puesta protege un 25 %
 * contra la tormenta; con el traje completo no te irradias y la tormenta no te hace dano.
 * Lo aplica el mod de tormenta leyendo "dies-irae:proteccion_radiacion" (ToDoubleFunction&lt;Entity&gt;, 0..1)
 * del ObjectShare de Fabric Loader. Mientras estas dentro de la tormenta el traje se va gastando.
 */
public final class Antiradiacion {
    public static final String MARCA = "diesirae_armadura";
    public static final String ID = "antiradiacion";

    public static final ResourceKey<EquipmentAsset> ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(ArmasRegistro.NS, "antiradiacion"));

    /** Poca defensa en combate (algo mas que cuero), pensada para cruzar la tormenta, no para pelear. */
    public static final ArmorMaterial MATERIAL = new ArmorMaterial(
        20,
        Map.of(ArmorType.BOOTS, 1, ArmorType.LEGGINGS, 3, ArmorType.CHESTPLATE, 4, ArmorType.HELMET, 1, ArmorType.BODY, 3),
        10, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0f, 0.0f, ItemTags.REPAIRS_LEATHER_ARMOR, ASSET);

    private static final EquipmentSlot[] HUECOS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Antiradiacion() {}

    private static ArmasConfig.Antiradiacion cfg() {
        return DiesIraeArmas.config().antiradiacion;
    }

    public static CustomData marca() {
        CompoundTag tag = new CompoundTag();
        tag.putString(MARCA, ID);
        return CustomData.of(tag);
    }

    public static boolean esPieza(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        return datos != null && ID.equals(datos.copyTag().getStringOr(MARCA, ""));
    }

    /** 0 = nada, 1 = traje completo. */
    public static double proteccion(Entity entidad) {
        if (!(entidad instanceof LivingEntity vivo) || !cfg().activado || !ArmasRegistro.itemsCustomActivos()) return 0.0;
        int piezas = 0;
        for (EquipmentSlot hueco : HUECOS) {
            if (esPieza(vivo.getItemBySlot(hueco))) piezas++;
        }
        return piezas / 4.0;
    }

    public static void register() {
        FabricLoader.getInstance().getObjectShare()
            .put("dies-irae:proteccion_radiacion", (ToDoubleFunction<Entity>) Antiradiacion::proteccion);
        ServerTickEvents.END_SERVER_TICK.register(Antiradiacion::tick);
    }

    @SuppressWarnings("unchecked")
    private static void tick(MinecraftServer server) {
        int cada = Math.max(1, cfg().ticksPorPuntoDurabilidad);
        if (server.getTickCount() % cada != 0) return;
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:en_tormenta");
        if (!(o instanceof Predicate<?> p)) return;
        Predicate<Entity> enTormenta = (Predicate<Entity>) p;
        for (ServerPlayer jugador : server.getPlayerList().getPlayers()) {
            if (jugador.isCreative() || jugador.isSpectator() || !enTormenta.test(jugador)) continue;
            for (EquipmentSlot hueco : HUECOS) {
                ItemStack pieza = jugador.getItemBySlot(hueco);
                if (esPieza(pieza)) pieza.hurtAndBreak(1, jugador, hueco);
            }
        }
    }
}
