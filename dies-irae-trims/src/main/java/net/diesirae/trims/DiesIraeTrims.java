package net.diesirae.trims;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;

/**
 * Hace utiles los armor trims: cada pieza con trim da el efecto de su patron y el de su material.
 * Todo se decide en el servidor; el cliente solo añade el texto al tooltip.
 */
public class DiesIraeTrims implements ModInitializer {
    public static final String MOD_ID = "dies-irae-trims";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static TrimsConfig config = TrimsConfig.load();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> config = TrimsConfig.load());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, recursos, ok) -> config = TrimsConfig.load());
        Efectos.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    public static TrimsConfig config() {
        return config;
    }

    /** Lo llama el menu /diesirae al guardar (y /reload). */
    public static void recargar() {
        config = TrimsConfig.load();
    }

    // ---------------- Auditoria de CI ----------------

    private static void auditarYSalir(MinecraftServer server) {
        boolean ok = true;
        try {
            ok &= comparar("patron", server.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).keySet(), Textos.PATRONES.keySet());
            ok &= comparar("material", server.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).keySet(), Textos.MATERIALES.keySet());
            for (var e : Textos.PATRONES.entrySet()) LOGGER.info("AUDIT tooltip {}: {}", e.getValue().nombre(), e.getValue().descripcion().apply(config));
            for (var e : Textos.MATERIALES.entrySet()) LOGGER.info("AUDIT tooltip {}: {}", e.getValue().nombre(), e.getValue().descripcion().apply(config));

            ServerLevel nivel = server.overworld();
            // Zombi con las 4 piezas: patron Flujo, material Hierro
            LivingEntity z = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("zombie")).create(nivel, EntitySpawnReason.COMMAND);
            z.snapTo(0.5, 100, 0.5, 0f, 0f);
            nivel.addFreshEntity(z);
            vestir(server, z, "flow", "iron");
            Recuento r = Recuento.de(z);
            LOGGER.info("AUDIT recuento: {}", r);
            ok &= comprobar("4 piezas Flujo", r.patron("flow") == 4);
            ok &= comprobar("4 piezas Hierro", r.material("iron") == 4);

            double armaduraAntes = z.getAttributeValue(Attributes.ARMOR);
            Efectos.aplicarAtributos(z);
            double armaduraDespues = z.getAttributeValue(Attributes.ARMOR);
            LOGGER.info("AUDIT armadura {} -> {}", armaduraAntes, armaduraDespues);
            ok &= comprobar("Hierro +2 armadura", Math.abs(armaduraDespues - armaduraAntes - 4 * config.hierroArmadura) < 1e-6);

            float vida = z.getHealth();
            z.hurtServer(nivel, nivel.damageSources().fall(), 10f);
            float perdida = vida - z.getHealth();
            LOGGER.info("AUDIT caida 10 -> perdio {}", perdida);
            ok &= comprobar("Flujo x4 = -40% caida (mixin hurtServer)", Math.abs(perdida - 10 * (1 - 4 * config.flujoCaida)) < 1e-3);

            float curar = Efectos.curacion(z, 4f);
            ok &= comprobar("sin Criador no cambia la curacion", curar == 4f);
            z.discard();
        } catch (Throwable t) {
            LOGGER.error("AUDIT excepcion", t);
            ok = false;
        }
        LOGGER.info(ok ? "DIESIRAE_AUDIT OK" : "DIESIRAE_AUDIT FALLO");
        server.halt(false);
    }

    private static boolean comparar(String que, Set<Identifier> registro, Set<String> nuestros) {
        Set<String> vanilla = new HashSet<>();
        for (Identifier id : registro) vanilla.add(Recuento.id(id.toString()));
        Set<String> faltan = new HashSet<>(vanilla);
        faltan.removeAll(nuestros);
        Set<String> sobran = new HashSet<>(nuestros);
        sobran.removeAll(vanilla);
        LOGGER.info("AUDIT {}: registro={} faltan={} sobran={}", que, vanilla, faltan, sobran);
        return faltan.isEmpty() && sobran.isEmpty();
    }

    private static boolean comprobar(String que, boolean bien) {
        LOGGER.info("AUDIT {}: {}", que, bien ? "OK" : "FALLO");
        return bien;
    }

    private static void vestir(MinecraftServer server, LivingEntity z, String patron, String material) {
        var patrones = server.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        var materiales = server.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        ArmorTrim trim = new ArmorTrim(
            materiales.getOrThrow(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.withDefaultNamespace(material))),
            patrones.getOrThrow(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace(patron))));
        ItemStack[] piezas = {new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS)};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            piezas[i].set(DataComponents.TRIM, trim);
            z.setItemSlot(slots[i], piezas[i]);
        }
    }
}
