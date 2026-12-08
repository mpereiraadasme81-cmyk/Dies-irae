package net.diesirae.reglas;

import net.diesirae.reglas.config.ReglasConfig;
import net.diesirae.reglas.reglas.CombatLog;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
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
        ServerLifecycleEvents.SERVER_STARTED.register(server ->
            LOGGER.info("Dies Irae - Reglas activas"));
        CombatLog.register();
    }
}
