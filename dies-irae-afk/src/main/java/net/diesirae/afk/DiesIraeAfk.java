package net.diesirae.afk;

import com.mojang.brigadier.context.CommandContext;
import net.diesirae.afk.config.AfkConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Predicate;

/**
 * /afk           -> entra o sale del modo AFK (cualquier jugador)
 * /afk recargar  -> vuelve a leer config/dies-irae-afk.json (admins)
 */
public class DiesIraeAfk implements ModInitializer {
    public static final String MOD_ID = "dies-irae-afk";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static AfkConfig config;

    public static AfkConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = AfkConfig.load();
        Afk.register();
        CommandRegistrationCallback.EVENT.register((d, registryAccess, environment) -> {
            Predicate<CommandSourceStack> admin = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
            d.register(Commands.literal("afk")
                .executes(DiesIraeAfk::afk)
                .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                    config = AfkConfig.load();
                    Afk.recargarDanos();
                    ctx.getSource().sendSuccess(() -> Component.literal("Config de AFK recargada.")
                        .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                })));
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    private static int afk(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getPlayer();
        if (p == null) {
            ctx.getSource().sendFailure(Component.literal("Solo un jugador puede usar /afk."));
            return 0;
        }
        String error = Afk.alternar(p);
        if (error != null) {
            ctx.getSource().sendFailure(Component.literal(error));
            return 0;
        }
        return 1;
    }

    /** Solo en CI: comprueba la config, los tipos de dano y el ObjectShare, y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            var nivel = server.overworld();
            if (!Afk.atraviesa(nivel.damageSources().outOfBorder())) throw new IllegalStateException("la tormenta deberia atravesar");
            if (!Afk.atraviesa(nivel.damageSources().genericKill())) throw new IllegalStateException("/kill deberia atravesar");
            if (Afk.atraviesa(nivel.damageSources().generic())) throw new IllegalStateException("el dano normal no deberia atravesar");
            if (Afk.atraviesa(nivel.damageSources().lava())) throw new IllegalStateException("la lava no deberia atravesar");
            Object o = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:afk");
            if (!(o instanceof Predicate<?>)) throw new IllegalStateException("ObjectShare dies-irae:afk");
            if (Afk.sonAliados(java.util.UUID.randomUUID(), java.util.UUID.randomUUID()))
                throw new IllegalStateException("sin mod de reglas nadie deberia ser aliado");
            if (server.getCommands().getDispatcher().getRoot().getChild("afk") == null)
                throw new IllegalStateException("no se registro /afk");
            LOGGER.info("DIESIRAE_AUDIT OK (afk)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
