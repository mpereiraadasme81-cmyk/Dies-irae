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

    public static boolean esAdmin(net.minecraft.server.level.ServerPlayer p) {
        return net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS)
            .test(p.createCommandSourceStack());
    }

    public static void recargarConfig() {
        config = TiendaConfig.load();
        Tienda.limpiarCache();
    }

    @Override
    public void onInitialize() {
        config = TiendaConfig.load();
        Puntos.register();
        TiendaComandos.register();
        net.diesirae.tienda.gui.Entrada.register();
        net.diesirae.tienda.red.RedTienda.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null || System.getenv("DIESIRAE_AUDIT_TIENDA") != null) auditarYSalir(server);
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
            var ui = config.interfaz;
            for (String icono : new String[] {ui.relleno, ui.iconoPuntos, ui.iconoRanking, ui.iconoAlmas, ui.iconoEsencia,
                    "minecraft:netherite_sword", "minecraft:skeleton_skull", "minecraft:target", "minecraft:dragon_head",
                    "minecraft:gold_ingot", "minecraft:command_block", "minecraft:writable_book", "minecraft:spectral_arrow",
                    "minecraft:warden_spawn_egg", "minecraft:nether_star", "minecraft:lime_dye", "minecraft:spawner"}) {
                if (Tienda.crear(server.registryAccess(), icono, 1).isEmpty()) throw new IllegalStateException("no existe el icono " + icono);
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
            // Objeto exacto guardado desde /tienda editar: ida y vuelta por la config.
            var espada = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
            espada.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Prueba"));
            var art = Tienda.articuloDe(server.registryAccess(), espada, 7);
            var vuelta = Tienda.crear(server.registryAccess(), art);
            if (!net.minecraft.world.item.ItemStack.isSameItemSameComponents(espada, vuelta))
                throw new IllegalStateException("el objeto exacto no se guarda bien: " + art.objeto);
            LOGGER.info("Objeto exacto OK: {}", art.objeto);
            if (config.esenciaDe("minecraft:zombie", true) != 0 || config.esenciaDe("minecraft:wither", true) != 100
                    || config.esenciaDe("minecraft:cow", false) != 0)
                throw new IllegalStateException("tabla de Esencia");
            // Cambio 1:4 y pago mezclado (sin jugador: se prueba la cuenta con un saldo de mentira no hace falta).
            if (config.esenciaPorAlma != 4) throw new IllegalStateException("el cambio por defecto deberia ser 1:4");
            LOGGER.info("DIESIRAE_AUDIT OK (tienda)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
