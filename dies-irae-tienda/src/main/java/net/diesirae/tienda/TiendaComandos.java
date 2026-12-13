package net.diesirae.tienda;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;

/**
 * /tienda                                         -> abre la tienda
 * /tienda recargar                                -> vuelve a leer config/dies-irae-tienda.json (admins)
 * /puntos [jugador]                               -> saldo de Almas y Esencia
 * /puntos dar|quitar|fijar <jugador> almas|esencia <n>   (admins)
 */
public final class TiendaComandos {
    private TiendaComandos() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> registrar(d));
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        d.register(Commands.literal("tienda")
            .executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                if (!DiesIraeTienda.config().tiendaAbierta && !admin.test(ctx.getSource()))
                    return error(ctx, "La tienda está cerrada.");
                Tienda.abrir(p, 0);
                return 1;
            })
            .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                DiesIraeTienda.recargarConfig();
                ctx.getSource().sendSuccess(() -> Component.literal("Config de la tienda recargada.").withStyle(ChatFormatting.GREEN), true);
                return 1;
            })));

        LiteralArgumentBuilder<CommandSourceStack> puntos = Commands.literal("puntos")
            .executes(ctx -> mostrar(ctx, ctx.getSource().getPlayerOrException()))
            .then(Commands.argument("jugador", EntityArgument.player())
                .executes(ctx -> mostrar(ctx, EntityArgument.getPlayer(ctx, "jugador"))));
        for (String accion : new String[] {"dar", "quitar", "fijar"}) {
            var lit = Commands.literal(accion).requires(admin);
            var arg = Commands.argument("jugador", EntityArgument.player());
            for (String moneda : new String[] {"almas", "esencia"}) {
                arg.then(Commands.literal(moneda).then(Commands.argument("cantidad", IntegerArgument.integer(0))
                    .executes(ctx -> modificar(ctx, accion, moneda))));
            }
            puntos.then(lit.then(arg));
        }
        d.register(puntos);
    }

    private static int mostrar(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        Puntos.Saldo s = Puntos.saldo(p);
        ctx.getSource().sendSuccess(() -> Component.literal(p.getScoreboardName() + ": ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(s.almas + " Almas").withStyle(ChatFormatting.RED))
            .append(Component.literal(" · ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(s.esencia + " Esencia").withStyle(ChatFormatting.AQUA)), false);
        return 1;
    }

    private static int modificar(CommandContext<CommandSourceStack> ctx, String accion, String moneda) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "jugador");
        int n = IntegerArgument.getInteger(ctx, "cantidad");
        Puntos.Saldo s = Puntos.saldo(p);
        int actual = moneda.equals("almas") ? s.almas : s.esencia;
        int nuevo = switch (accion) {
            case "dar" -> actual + n;
            case "quitar" -> actual - n;
            default -> n;
        };
        int delta = Math.max(0, nuevo) - actual;
        if (moneda.equals("almas")) Puntos.sumar(p, delta, 0);
        else Puntos.sumar(p, 0, delta);
        return mostrar(ctx, p);
    }

    private static int error(CommandContext<CommandSourceStack> ctx, String texto) {
        ctx.getSource().sendFailure(Component.literal(texto));
        return 0;
    }
}
