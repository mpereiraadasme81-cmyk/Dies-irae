package net.diesirae.reglas;

import net.diesirae.reglas.clanes.ClanComandos;
import net.diesirae.reglas.clanes.Clanes;
import net.diesirae.reglas.config.ReglasConfig;
import net.diesirae.reglas.encantamientos.Encantamientos;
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
        Encantamientos.register();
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
            var registro = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            for (var clave : Encantamientos.TODOS) {
                var h = registro.get(clave).orElseThrow(() -> new IllegalStateException("no se cargo el encantamiento " + clave));
                if (!h.is(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE))
                    throw new IllegalStateException("el encantamiento no esta en la mesa: " + clave);
            }
            LOGGER.info("DIESIRAE_AUDIT OK (shared flags id {}, {} encantamientos extra)", id, Encantamientos.TODOS.size());
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
