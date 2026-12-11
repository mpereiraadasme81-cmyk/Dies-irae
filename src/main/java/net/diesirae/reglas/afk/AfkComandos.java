package net.diesirae.reglas.afk;

import com.mojang.brigadier.context.CommandContext;
import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

/**
 * /afk           -> entra o sale del modo AFK (cualquier jugador)
 * /afk recargar  -> vuelve a leer config/dies-irae-reglas.json (admins)
 */
public final class AfkComandos {
    private AfkComandos() {}

    /** Para la auditoria de CI: en 26.4 Commands ya no expone el dispatcher. */
    public static volatile boolean registrado;

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, registryAccess, environment) -> {
            net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS);
            registrado = true;
            d.register(Commands.literal("afk")
                .executes(AfkComandos::afk)
                .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                    DiesIraeReglas.recargarConfig();
                    Afk.recargarDanos();
                    ctx.getSource().sendSuccess(() -> Component.literal("Config de reglas (y AFK) recargada.")
                        .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                })));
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
}
