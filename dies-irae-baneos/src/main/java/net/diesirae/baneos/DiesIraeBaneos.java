package net.diesirae.baneos;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Banea los ender crystals y las anclas de reaparicion:
 * - no se pueden poner (mixins en EndCrystalItem.useOn y BlockItem.place),
 * - las anclas que ya existan no se cargan con piedra luminosa ni se usan (no explotan ni guardan el spawn),
 * - sus recetas desaparecen (condicion de carga RecetaPermitida).
 * Todo se decide en el servidor; en el cliente los mixins no hacen nada.
 */
public class DiesIraeBaneos implements ModInitializer {
    public static final String MOD_ID = "dies-irae-baneos";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    // Se carga ya aqui porque las recetas se leen antes de SERVER_STARTING.
    private static BaneosConfig config = BaneosConfig.load();

    @Override
    public void onInitialize() {
        ResourceConditions.register(RecetaPermitida.TIPO);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            servidor = server;
            config = BaneosConfig.load();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> servidor = null);
        // /reload relee el config antes de evaluar las recetas.
        ServerLifecycleEvents.START_DATA_PACK_RELOAD.register((server, recursos) -> config = BaneosConfig.load());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    private static MinecraftServer servidor;

    /** Lo llama el menu /diesirae al guardar. Si cambia que recetas estan permitidas, hace un /reload solo. */
    public static void recargar() {
        boolean cristalAntes = recetaPermitida("end_crystal"), anclaAntes = recetaPermitida("respawn_anchor");
        config = BaneosConfig.load();
        MinecraftServer server = servidor;
        if (server != null && (cristalAntes != recetaPermitida("end_crystal") || anclaAntes != recetaPermitida("respawn_anchor"))) {
            server.execute(() -> server.reloadResources(server.getPackRepository().getSelectedIds()));
        }
    }

    public static BaneosConfig config() {
        return config;
    }

    public static boolean recetaPermitida(String objeto) {
        return switch (objeto) {
            case "end_crystal" -> !config.banearCristalesDelEnd || config.permitirRevivirDragon;
            case "respawn_anchor" -> !config.banearAnclasDeReaparicion;
            default -> true;
        };
    }

    private static boolean exento(Player jugador) {
        return config.creativoIgnoraBaneo && jugador != null && jugador.isCreative();
    }

    /** true si hay que impedir poner un cristal en ese sitio. */
    public static boolean bloqueaCristal(Level nivel, boolean sobreBedrock, Player jugador) {
        if (nivel.isClientSide() || !config.banearCristalesDelEnd || exento(jugador)) return false;
        // Revivir al dragon: los cristales van sobre la bedrock del portal de salida, en el End.
        return !(config.permitirRevivirDragon && sobreBedrock && nivel.dimension() == Level.END);
    }

    /** true si hay que impedir poner o usar un ancla. */
    public static boolean bloqueaAncla(Level nivel, Player jugador) {
        return !nivel.isClientSide() && config.banearAnclasDeReaparicion && !exento(jugador);
    }

    public static void avisar(Player jugador, String mensaje) {
        if (jugador instanceof ServerPlayer sp && mensaje != null && !mensaje.isBlank())
            sp.sendSystemMessage(Component.literal(mensaje).withStyle(ChatFormatting.RED), true);
    }

    /** Solo en CI: aplica los mixins, comprueba que las recetas no estan y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            for (String receta : new String[]{"end_crystal", "respawn_anchor"}) {
                var clave = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(receta));
                if (server.getRecipeManager().byKey(clave).isPresent())
                    throw new IllegalStateException("la receta " + receta + " deberia estar quitada");
            }
            // Receta de control: las demas siguen ahi.
            var control = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("crafting_table"));
            if (server.getRecipeManager().byKey(control).isEmpty())
                throw new IllegalStateException("falta la receta de la mesa de crafteo (el filtro quita de mas)");
            if (!bloqueaCristal(server.overworld(), false, null)) throw new IllegalStateException("cristal no bloqueado");
            if (!bloqueaAncla(server.overworld(), null)) throw new IllegalStateException("ancla no bloqueada");
            config.permitirRevivirDragon = true;
            if (!recetaPermitida("end_crystal")) throw new IllegalStateException("con revivir dragon la receta deberia volver");
            if (!bloqueaCristal(server.overworld(), true, null)) throw new IllegalStateException("en el overworld sigue bloqueado");
            ServerLevel end = server.getLevel(Level.END);
            if (end != null && bloqueaCristal(end, true, null)) throw new IllegalStateException("en la bedrock del End deberia dejar");
            LOGGER.info("DIESIRAE_AUDIT OK (baneos)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
