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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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

            // Ojo + Oro (pillager: los no-muertos no aceptan Regeneracion)
            LivingEntity z2 = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("pillager")).create(nivel, EntitySpawnReason.COMMAND);
            z2.snapTo(3.5, 100, 0.5, 0f, 0f);
            nivel.addFreshEntity(z2);
            vestir(server, z2, "eye", "gold");
            z2.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
            MobEffectInstance ceguera = z2.getEffect(MobEffects.BLINDNESS);
            LOGGER.info("AUDIT ceguera con Ojo x4: {}", ceguera);
            ok &= comprobar("Ojo x4 anula la Ceguera", ceguera == null || ceguera.getDuration() <= 1);
            new ItemStack(Items.GOLDEN_APPLE).finishUsingItem(nivel, z2);
            MobEffectInstance regen = z2.getEffect(MobEffects.REGENERATION);
            LOGGER.info("AUDIT regeneracion tras manzana con Oro x4: {}", regen);
            ok &= comprobar("Oro x4 alarga la Regeneracion", regen != null && regen.getDuration() >= 100 + 4 * config.oroSegundosRegeneracion * 20 - 5);
            z2.discard();

            // Netherita: racha de golpes de un zombi con 4 piezas a otro
            LivingEntity z3 = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("zombie")).create(nivel, EntitySpawnReason.COMMAND);
            LivingEntity z4 = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("zombie")).create(nivel, EntitySpawnReason.COMMAND);
            z3.snapTo(6.5, 100, 0.5, 0f, 0f);
            z4.snapTo(7.5, 100, 0.5, 0f, 0f);
            nivel.addFreshEntity(z3);
            nivel.addFreshEntity(z4);
            vestir(server, z3, "flow", "netherite");
            var golpe = nivel.damageSources().mobAttack(z3);
            float primero = Efectos.danoEntrante(z4, nivel, golpe, 10f);
            for (int i = 0; i < 3; i++) Efectos.contarGolpe(z3, z4);
            float cuarto = Efectos.danoEntrante(z4, nivel, golpe, 10f);
            for (int i = 0; i < 10; i++) Efectos.contarGolpe(z3, z4);
            float tope = Efectos.danoEntrante(z4, nivel, golpe, 10f);
            LOGGER.info("AUDIT furia: primer golpe {} tras 3 golpes {} con racha larga {}", primero, cuarto, tope);
            ok &= comprobar("Netherita: primer golpe sin bonus", Math.abs(primero - 10f) < 1e-3);
            ok &= comprobar("Netherita: racha de 3", Math.abs(cuarto - 10 * (1 + 4 * config.netheritaDanoPorGolpe * 3)) < 1e-3);
            ok &= comprobar("Netherita: tope de racha", Math.abs(tope - 10 * (1 + 4 * config.netheritaDanoPorGolpe * config.netheritaGolpesMaximos)) < 1e-3);
            z3.discard();
            z4.discard();

            // Diamante: 100 golpes de durabilidad a una pechera con y sin trim de diamante
            ItemStack conDiamante = new ItemStack(Items.IRON_CHESTPLATE);
            conDiamante.set(DataComponents.TRIM, trim(server, "flow", "diamond"));
            ItemStack sinTrim = new ItemStack(Items.IRON_CHESTPLATE);
            for (int i = 0; i < 100; i++) {
                conDiamante.hurtAndBreak(1, nivel, null, item -> {});
                sinTrim.hurtAndBreak(1, nivel, null, item -> {});
            }
            LOGGER.info("AUDIT durabilidad: con diamante {} sin trim {}", conDiamante.getDamageValue(), sinTrim.getDamageValue());
            ok &= comprobar("Diamante ahorra durabilidad", sinTrim.getDamageValue() == 100
                && conDiamante.getDamageValue() >= 50 && conDiamante.getDamageValue() <= 95);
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

    private static ArmorTrim trim(MinecraftServer server, String patron, String material) {
        var patrones = server.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        var materiales = server.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        return new ArmorTrim(
            materiales.getOrThrow(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.withDefaultNamespace(material))),
            patrones.getOrThrow(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace(patron))));
    }

    private static void vestir(MinecraftServer server, LivingEntity z, String patron, String material) {
        ArmorTrim trim = trim(server, patron, material);
        ItemStack[] piezas = {new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS)};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            piezas[i].set(DataComponents.TRIM, trim);
            z.setItemSlot(slots[i], piezas[i]);
        }
    }
}
