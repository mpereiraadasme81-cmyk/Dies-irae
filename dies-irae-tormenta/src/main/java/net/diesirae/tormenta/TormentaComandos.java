package net.diesirae.tormenta;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import net.diesirae.tormenta.config.TormentaConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

/**
 * /tormenta                         -> info (cualquiera)
 * /tormenta activar [radio]         -> pone la tormenta con ese radio, quieta (admins)
 * /tormenta desactivar
 * /tormenta radio <bloques> [tiempo] -> cierra/abre hasta ese radio, al momento o en "30m", "2h"...
 * /tormenta centro <x> <z>          -> mueve el centro de la zona segura (se guarda en la config)
 * /tormenta episodio <n>            -> aplica el plan del episodio n de la config
 * /tormenta pausar | reanudar
 * /tormenta curar <jugador>         -> quita la radiacion
 * /tormenta recargar
 */
public final class TormentaComandos {
    private TormentaComandos() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registrar(dispatcher));
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS);
        d.register(Commands.literal("tormenta")
            .executes(TormentaComandos::info)
            .then(Commands.literal("activar").requires(admin)
                .executes(ctx -> {
                    Tormenta.activar(0);
                    return ok(ctx, "Tormenta activada con radio " + (int) Tormenta.radio() + ".");
                })
                .then(Commands.argument("radio", DoubleArgument.doubleArg(1)).executes(ctx -> {
                    Tormenta.activar(DoubleArgument.getDouble(ctx, "radio"));
                    return ok(ctx, "Tormenta activada con radio " + (int) Tormenta.radio() + ".");
                })))
            .then(Commands.literal("desactivar").requires(admin).executes(ctx -> {
                Tormenta.desactivar();
                return ok(ctx, "Tormenta desactivada.");
            }))
            .then(Commands.literal("radio").requires(admin)
                .then(Commands.argument("bloques", DoubleArgument.doubleArg(1))
                    .executes(ctx -> mover(ctx, ""))
                    .then(Commands.argument("tiempo", StringArgument.greedyString())
                        .executes(ctx -> mover(ctx, StringArgument.getString(ctx, "tiempo"))))))
            .then(Commands.literal("centro").requires(admin)
                .then(Commands.argument("x", DoubleArgument.doubleArg())
                    .then(Commands.argument("z", DoubleArgument.doubleArg()).executes(ctx -> {
                        TormentaConfig c = DiesIraeTormenta.config();
                        c.centroX = DoubleArgument.getDouble(ctx, "x");
                        c.centroZ = DoubleArgument.getDouble(ctx, "z");
                        c.save();
                        return ok(ctx, "Centro de la zona segura: " + (int) c.centroX + ", " + (int) c.centroZ + ".");
                    }))))
            .then(Commands.literal("episodio").requires(admin)
                .then(Commands.argument("numero", IntegerArgument.integer(0)).executes(ctx -> {
                    int n = IntegerArgument.getInteger(ctx, "numero");
                    if (!Tormenta.aplicarEpisodio(n)) return error(ctx, "La config no tiene plan para el episodio " + n + ".");
                    return ok(ctx, "Aplicado el plan de la tormenta del episodio " + n + ".");
                })))
            .then(Commands.literal("pausar").requires(admin).executes(ctx -> {
                Tormenta.pausar(true);
                return ok(ctx, "Tormenta en pausa (no se mueve; sigue haciendo daño).");
            }))
            .then(Commands.literal("reanudar").requires(admin).executes(ctx -> {
                Tormenta.pausar(false);
                return ok(ctx, "La tormenta sigue su curso.");
            }))
            .then(Commands.literal("curar").requires(admin)
                .then(Commands.argument("jugador", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer p = EntityArgument.getPlayer(ctx, "jugador");
                    Tormenta.curar(p.getUUID());
                    return ok(ctx, "Radiación quitada a " + p.getName().getString() + ".");
                })))
            .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                Tormenta.recargar();
                return ok(ctx, "Config de la tormenta recargada.");
            })));
    }

    private static int mover(CommandContext<CommandSourceStack> ctx, String tiempo) {
        double radio = DoubleArgument.getDouble(ctx, "bloques");
        long ms = TormentaConfig.parsearDuracion(tiempo);
        if (ms < 0) return error(ctx, "Tiempo no válido. Ejemplos: 30m, 2h, 1d12h, 45s.");
        Tormenta.moverA(radio, ms);
        String txt = ms == 0 ? "Zona segura: radio " + (int) radio + "."
            : "La tormenta irá hasta radio " + (int) radio + " en " + Tormenta.formatear(ms) + ".";
        Tormenta.difundir(Component.literal("☢ " + txt).withStyle(ChatFormatting.DARK_PURPLE));
        return ok(ctx, txt);
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        Estado e = Tormenta.estado();
        TormentaConfig c = DiesIraeTormenta.config();
        if (!e.activa) {
            src.sendSuccess(() -> Component.literal("No hay tormenta.").withStyle(ChatFormatting.LIGHT_PURPLE), false);
            return 1;
        }
        String cab = "☢ Tormenta · zona segura de radio " + (int) Tormenta.radio() + " alrededor de "
            + (int) c.centroX + ", " + (int) c.centroZ + (e.pausada ? " · en pausa" : "");
        src.sendSuccess(() -> Component.literal(cab).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), false);
        String sig = Tormenta.siguienteMovimiento();
        src.sendSuccess(() -> Component.literal(sig == null ? "No se está moviendo." : "Ahora: " + sig + ".")
            .withStyle(ChatFormatting.GRAY), false);
        if (src.getEntity() instanceof ServerPlayer p) {
            double borde = Tormenta.distanciaAlCentro(p.getX(), p.getZ()) - Tormenta.radio();
            String donde;
            if (!Tormenta.dimensionConTormenta(p.level())) donde = "En esta dimensión no hay tormenta.";
            else if (borde > 0) donde = "Estás en la tormenta: la zona segura está a " + (int) Math.ceil(borde) + " bloques.";
            else donde = "Estás a salvo, a " + (int) -borde + " bloques del borde.";
            src.sendSuccess(() -> Component.literal(donde).withStyle(ChatFormatting.GRAY), false);
            long r = Tormenta.radiacionRestante(p.getUUID());
            if (r != 0) src.sendSuccess(() -> Component.literal("☢ Radiación: " + (r < 0 ? "mientras sigas en la tormenta" : Tormenta.formatear(r)))
                .withStyle(ChatFormatting.GREEN), false);
        }
        return 1;
    }

    private static int ok(CommandContext<CommandSourceStack> ctx, String texto) {
        ctx.getSource().sendSuccess(() -> Component.literal(texto).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int error(CommandContext<CommandSourceStack> ctx, String texto) {
        ctx.getSource().sendFailure(Component.literal(texto));
        return 0;
    }
}
