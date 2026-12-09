package net.diesirae.encantamientos;

import net.diesirae.encantamientos.config.EncantamientosConfig;
import net.diesirae.encantamientos.efectos.Desangrado;
import net.diesirae.encantamientos.efectos.Vampirismo;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.EnchantmentTags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DiesIraeEncantamientos implements ModInitializer {
    public static final String MOD_ID = "dies-irae-encantamientos";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static EncantamientosConfig config;

    public static EncantamientosConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = EncantamientosConfig.load();
        Vampirismo.register();
        Desangrado.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Encantamientos activos");
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: comprueba que cada encantamiento cargo del datapack y sale en la mesa, y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            var registro = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            for (var clave : Encantamientos.TODOS) {
                var holder = registro.get(clave)
                    .orElseThrow(() -> new IllegalStateException("no se cargo el encantamiento " + clave.identifier()));
                if (!holder.is(EnchantmentTags.IN_ENCHANTING_TABLE))
                    throw new IllegalStateException(clave.identifier() + " no sale en la mesa de encantamientos");
                if (!holder.value().exclusiveSet().stream().anyMatch(h -> h.is(Encantamientos.VAMPIRISMO))
                    || !holder.value().exclusiveSet().stream().anyMatch(h -> h.is(Encantamientos.DESANGRADO)))
                    throw new IllegalStateException(clave.identifier() + " no es incompatible con el otro encantamiento de sangre");
                LOGGER.info("Encantamiento {} OK (nivel max {})", clave.identifier(), holder.value().getMaxLevel());
            }
            boolean mixin = java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("desangrado"));
            if (!mixin) throw new IllegalStateException("el mixin de curacion no se aplico");
            LOGGER.info("DIESIRAE_AUDIT OK (encantamientos)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
