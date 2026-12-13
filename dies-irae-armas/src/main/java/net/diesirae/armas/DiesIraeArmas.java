package net.diesirae.armas;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.diesirae.armas.config.ArmasConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DiesIraeArmas implements ModInitializer {
    public static final String MOD_ID = "dies-irae-armas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ArmasConfig config;

    public static ArmasConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = ArmasConfig.load();
        ArmasRegistro.register();
        net.diesirae.armas.antiradiacion.Antiradiacion.register();
        net.diesirae.armas.antimazo.Antimazo.register();
        net.diesirae.armas.ojo.OjoDelJuicio.register();
        net.diesirae.armas.totem.Totems.register();
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> net.diesirae.armas.totem.Totems.olvidar(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Armas activas");
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: comprueba que las recetas cargan y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            for (String receta : java.util.List.of("gancho", "bolsa_armadura", "perla_infinita", "casco_antiradiacion", "pechera_antiradiacion", "pantalones_antiradiacion", "botas_antiradiacion", "antimazo", "antimazo_larga", "ojo_del_juicio", "disco_cobre", "disco_hierro", "disco_oro", "disco_diamante", "disco_netherita", "totem_juicio")) {
                var clave = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("diesirae", receta));
                if (server.getRecipeManager().byKey(clave).isEmpty())
                    throw new IllegalStateException("no se cargo la receta " + receta);
            }
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.GANCHO_ID.identifier()))
                throw new IllegalStateException("no se registro el gancho");
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(ArmasRegistro.CADENA_ID.identifier()))
                throw new IllegalStateException("no se registro la cadena");
            boolean mazo = java.util.Arrays.stream(net.minecraft.world.item.MaceItem.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("antimazo"));
            if (!mazo) throw new IllegalStateException("el mixin del mazo no se aplico");
            boolean cortar = java.util.Arrays.stream(net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("cortarCadena"));
            if (!cortar) throw new IllegalStateException("el mixin de cortar la cadena no se aplico");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.TOTEM_JUICIO_ID.identifier()))
                throw new IllegalStateException("no se registro el totem del juicio");
            boolean totem = java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("totemSegunCombate"));
            if (!totem) throw new IllegalStateException("el mixin de los totems no se aplico");
            Object prot = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:proteccion_radiacion");
            if (!(prot instanceof java.util.function.ToDoubleFunction<?>)) throw new IllegalStateException("falta proteccion_radiacion");
            LOGGER.info("DIESIRAE_AUDIT OK (armas)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
