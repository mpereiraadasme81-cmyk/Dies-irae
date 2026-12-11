package net.diesirae.tormenta;

import net.diesirae.tormenta.config.TormentaConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.Arrays;

public class DiesIraeTormenta implements ModInitializer {
    public static final String MOD_ID = "dies-irae-tormenta";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static TormentaConfig config;

    public static TormentaConfig config() {
        return config;
    }

    static void recargarConfig() {
        config = TormentaConfig.load();
        Tormenta.alCargarConfig(config);
    }

    @Override
    public void onInitialize() {
        recargarConfig();
        Tormenta.register();
        TormentaComandos.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: aplica el mixin, prueba la tormenta y un engendro, y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            if (Arrays.stream(LivingEntity.class.getDeclaredMethods()).noneMatch(m -> m.getName().contains("tormenta")))
                throw new IllegalStateException("no se aplico el mixin de LivingEntity");
            if (TormentaConfig.parsearDuracion("1d12h") != 129_600_000L) throw new IllegalStateException("duracion");
            if (TormentaConfig.parsearDuracion("5m") != 300_000L) throw new IllegalStateException("duracion 5m");
            var paso = new Estado.Paso(1000, 1000, 2000);
            if (Tormenta.radioEn(3000, paso, 500) != 3000) throw new IllegalStateException("radio en espera");
            if (Tormenta.radioEn(3000, paso, 2000) != 2000) throw new IllegalStateException("radio a mitad");
            if (Tormenta.radioEn(3000, paso, 9000) != 1000) throw new IllegalStateException("radio final");

            var nivel = server.overworld();
            Tormenta.aplicarEpisodio(3);
            if (Tormenta.radio() != 10000) throw new IllegalStateException("plan del episodio 3: " + Tormenta.radio());
            if (Tormenta.enTormenta(nivel, 100, 100) || !Tormenta.enTormenta(nivel, 15000, 0))
                throw new IllegalStateException("dentro/fuera de la tormenta");
            if (Tormenta.enTormenta(server.getLevel(net.minecraft.world.level.Level.NETHER), 15000, 0))
                throw new IllegalStateException("el Nether no deberia tener tormenta");
            Tormenta.aplicarEpisodio(1);
            if (Tormenta.radio() != -1) throw new IllegalStateException("el episodio 1 no tiene tormenta");

            Mob m = Engendros.preparar(nivel, "minecraft:skeleton", new BlockPos(0, -60, 0), nivel.getRandom());
            if (m == null) throw new IllegalStateException("no se creo el engendro");
            double vida = m.getAttributeValue(Attributes.MAX_HEALTH);
            if (Math.abs(vida - 60) > 0.01 || m.getHealth() < 59.9)
                throw new IllegalStateException("vida del engendro: " + vida);
            if (!m.entityTags().contains(Engendros.ETIQUETA)) throw new IllegalStateException("etiqueta");
            if (m.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) throw new IllegalStateException("casco");
            Object o = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:tormenta_radio");
            if (!(o instanceof java.util.function.DoubleSupplier)) throw new IllegalStateException("ObjectShare");
            var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            share.put("dies-irae:proteccion_radiacion", (java.util.function.ToDoubleFunction<net.minecraft.world.entity.Entity>) e -> 0.5);
            if (Tormenta.proteccionRadiacion(m) != 0.5) throw new IllegalStateException("proteccion_radiacion");
            share.remove("dies-irae:proteccion_radiacion");
            if (Tormenta.proteccionRadiacion(m) != 0) throw new IllegalStateException("proteccion_radiacion sin mod");
            LOGGER.info("DIESIRAE_AUDIT OK (tormenta)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
