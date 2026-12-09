package net.diesirae.reglas;

import net.diesirae.reglas.clanes.ClanComandos;
import net.diesirae.reglas.clanes.Clanes;
import net.diesirae.reglas.config.ReglasConfig;
import net.diesirae.reglas.objetos.OjoDelJuicio;
import net.diesirae.reglas.pociones.Pociones;
import net.diesirae.reglas.mixin.EntityAccessor;
import net.diesirae.reglas.pvp.PvpGlow;
import net.diesirae.reglas.reglas.CabezaAlMorir;
import net.diesirae.reglas.reglas.CombatLog;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.slf4j.LoggerFactory;

public class DiesIraeReglas implements ModInitializer {
    public static final String MOD_ID = "dies-irae-reglas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ReglasConfig config;

    public static ReglasConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = ReglasConfig.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Reglas activas");
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
        CombatLog.register();
        Clanes.register();
        ClanComandos.register();
        PvpGlow.register();
        CabezaAlMorir.register();
        Pociones.register();
        OjoDelJuicio.register();
        compartir();
    }

    /**
     * Para otros mods de Dies Irae (p. ej. dies-irae-afk) sin depender de este jar, con el ObjectShare de Fabric Loader:
     * dies-irae:en_combate (Predicate&lt;Entity&gt;, true si es un jugador con la marca de combate PvP) y
     * dies-irae:son_aliados (BiPredicate&lt;UUID, UUID&gt;, mismo jugador o mismo clan).
     */
    private static void compartir() {
        var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
        share.put("dies-irae:en_combate", (java.util.function.Predicate<net.minecraft.world.entity.Entity>)
            e -> e instanceof net.minecraft.server.level.ServerPlayer p && CombatLog.estaEnCombate(p));
        share.put("dies-irae:son_aliados", (java.util.function.BiPredicate<java.util.UUID, java.util.UUID>) Clanes::sonAliados);
    }

    /** Solo en CI: fuerza a aplicar todos los mixins para detectar errores y cierra el servidor. */
    private static void auditarYSalir(net.minecraft.server.MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            int id = EntityAccessor.diesirae$sharedFlags().id();
            boolean inyectado = java.util.Arrays.stream(
                    net.minecraft.server.network.ServerCommonPacketListenerImpl.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("brilloPvp"));
            if (!inyectado) throw new IllegalStateException("el mixin de paquetes no se aplico");
            boolean mazo = java.util.Arrays.stream(net.minecraft.world.item.MaceItem.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("antimazo"));
            if (!mazo) throw new IllegalStateException("el mixin del mazo no se aplico");
            boolean consumo = java.util.Arrays.stream(net.minecraft.world.item.component.Consumable.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("pociones"));
            if (!consumo) throw new IllegalStateException("el mixin de consumir no se aplico");
            for (String receta : java.util.List.of("antimazo", "antimazo_larga", "ojo_del_juicio")) {
                var clave = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", receta));
                if (server.getRecipeManager().byKey(clave).isEmpty())
                    throw new IllegalStateException("no se cargo la receta " + receta);
            }
            var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            if (!(share.get("dies-irae:en_combate") instanceof java.util.function.Predicate<?>)
                || !(share.get("dies-irae:son_aliados") instanceof java.util.function.BiPredicate<?, ?>))
                throw new IllegalStateException("ObjectShare en_combate / son_aliados");
            LOGGER.info("DIESIRAE_AUDIT OK (shared flags id {}, pociones extra cargadas)", id);
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
