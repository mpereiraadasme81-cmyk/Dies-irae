package net.diesirae.tienda;

import net.diesirae.tienda.config.TiendaConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.Arrays;

public class DiesIraeTienda implements ModInitializer {
    public static final String MOD_ID = "dies-irae-tienda";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static TiendaConfig config;

    public static TiendaConfig config() {
        return config;
    }

    static void recargarConfig() {
        config = TiendaConfig.load();
        Tienda.limpiarCache();
    }

    @Override
    public void onInitialize() {
        config = TiendaConfig.load();
        Puntos.register();
        TiendaComandos.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: mixin aplicado, todos los articulos de la tienda existen y el cobro funciona. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            if (Arrays.stream(Mob.class.getDeclaredMethods()).noneMatch(m -> m.getName().contains("tienda")))
                throw new IllegalStateException("no se aplico el mixin de Mob");
            boolean conArmas = FabricLoader.getInstance().isModLoaded("dies-irae-armas");
            int ok = 0;
            for (var c : config.categorias) {
                for (var a : c.articulos) {
                    var stack = Tienda.crear(server.registryAccess(), a.item, a.cantidad);
                    if (stack.isEmpty() && (conArmas || !a.item.contains("diesirae:")))
                        throw new IllegalStateException("no existe el articulo " + a.item);
                    if (!stack.isEmpty()) ok++;
                }
                if (Tienda.crear(server.registryAccess(), c.icono, 1).isEmpty())
                    throw new IllegalStateException("no existe el icono " + c.icono);
            }
            LOGGER.info("Articulos OK: {} (armas instalado: {})", ok, conArmas);
            var gancho = Tienda.crear(server.registryAccess(), "diesirae:gancho", 1);
            if (conArmas && FabricLoader.getInstance().isModLoaded("dies-irae-episodios")) {
                // Sin /episodio iniciar se aplican las reglas del episodio 1: objetos custom bloqueados.
                if (!Tienda.bloqueadoPorEpisodio(gancho)) throw new IllegalStateException("el Gancho deberia estar bloqueado en el episodio 1");
                if (Tienda.bloqueadoPorEpisodio(Tienda.crear(server.registryAccess(), "minecraft:golden_apple", 1)))
                    throw new IllegalStateException("una manzana dorada no deberia estar bloqueada");
                LOGGER.info("Bloqueo por episodio OK");
            }
            if (config.esenciaDe("minecraft:zombie", true) != 1 || config.esenciaDe("minecraft:wither", true) != 100
                    || config.esenciaDe("minecraft:cow", false) != 0)
                throw new IllegalStateException("tabla de Esencia");
            LOGGER.info("DIESIRAE_AUDIT OK (tienda)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
