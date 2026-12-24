package net.diesirae.episodios;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import net.diesirae.episodios.config.EpisodiosConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /episodio                      -> info (cualquiera)
 * /episodio iniciar              -> empieza el episodio 1 (admins)
 * /episodio siguiente            -> salta al siguiente episodio habilitado
 * /episodio ir <n>               -> salta al episodio n (aunque este pendiente)
 * /episodio restante <tiempo>    -> fija el tiempo que queda ("30m", "1d2h"...)
 * /episodio pausar | reanudar    -> congela / descongela el reloj
 * /episodio revivir <jugador>    -> saca a un jugador del modo espectador por muerte hardcore
 * /episodio recargar             -> vuelve a leer config/dies-irae-episodios.json
 * /episodio desactivar | activar -> jugar sin episodios (reglas fijas de reglasSinEpisodios) o volver a usarlos
 */
public final class EpisodioComandos {
    private EpisodioComandos() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registrar(dispatcher));
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS);
        d.register(Commands.literal("episodio")
            .executes(EpisodioComandos::info)
            .then(Commands.literal("iniciar").requires(admin).executes(ctx -> {
                if (!Episodios.activos()) return desactivados(ctx);
                Episodios.iniciar();
                return ok(ctx, "Empieza " + Episodios.actual().nombre + ".");
            }))
            .then(Commands.literal("siguiente").requires(admin).executes(ctx -> {
                if (!Episodios.activos()) return desactivados(ctx);
                if (!Episodios.estado().iniciado) return error(ctx, "Primero usa /episodio iniciar.");
                if (!Episodios.siguiente())
                    return error(ctx, "No hay más episodios habilitados. Usa /episodio ir <n> para forzar uno pendiente.");
                return ok(ctx, "Empieza " + Episodios.actual().nombre + ".");
            }))
            .then(Commands.literal("ir").requires(admin)
                .then(Commands.argument("numero", IntegerArgument.integer(1)).executes(ctx -> {
                    if (!Episodios.activos()) return desactivados(ctx);
                    int n = IntegerArgument.getInteger(ctx, "numero");
                    if (n > DiesIraeEpisodios.config().episodios.size())
                        return error(ctx, "Solo hay " + DiesIraeEpisodios.config().episodios.size() + " episodios.");
                    Episodios.irA(n - 1);
                    return ok(ctx, "Empieza " + Episodios.actual().nombre + ".");
                })))
            .then(Commands.literal("restante").requires(admin)
                .then(Commands.argument("tiempo", StringArgument.greedyString()).executes(ctx -> {
                    if (!Episodios.activos()) return desactivados(ctx);
                    if (!Episodios.estado().iniciado) return error(ctx, "Primero usa /episodio iniciar.");
                    if (Episodios.actual().duracionMs() <= 0) return error(ctx, "Este episodio no tiene límite de tiempo.");
                    long ms = EpisodiosConfig.parsearDuracion(StringArgument.getString(ctx, "tiempo"));
                    if (ms < 0) return error(ctx, "Tiempo no válido. Ejemplos: 30m, 2h, 1d12h, 45s.");
                    Episodios.fijarRestante(ms);
                    return ok(ctx, "Quedan " + Episodios.formatear(Episodios.msRestantes()) + " de " + Episodios.actual().nombre + ".");
                })))
            .then(Commands.literal("pausar").requires(admin).executes(ctx -> {
                if (!Episodios.activos()) return desactivados(ctx);
                Episodios.pausar(true);
                return ok(ctx, "Reloj del episodio en pausa.");
            }))
            .then(Commands.literal("reanudar").requires(admin).executes(ctx -> {
                if (!Episodios.activos()) return desactivados(ctx);
                Episodios.pausar(false);
                return ok(ctx, "Reloj del episodio en marcha.");
            }))
            .then(Commands.literal("revivir").requires(admin)
                .then(Commands.argument("jugador", StringArgument.word())
                    .suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, ctx, b) -> {
                        for (String n : Episodios.estado().muertos.values()) b.suggest(n);
                        return b.buildFuture();
                    }))
                    .executes(ctx -> {
                        String nombre = StringArgument.getString(ctx, "jugador");
                        if (!Reglas.revivir(ctx.getSource().getServer(), nombre))
                            return error(ctx, nombre + " no está en la lista de muertos.");
                        return ok(ctx, nombre + " revivido (si estaba conectado, ya está en supervivencia; muévelo con /tp si hace falta).");
                    })))
            .then(Commands.literal("desactivar").requires(admin).executes(ctx -> {
                if (!Episodios.activos()) return error(ctx, "Los episodios ya están desactivados.");
                Episodios.fijarActivos(false);
                return ok(ctx, "Episodios desactivados. Reglas fijas: PvP " + sino(Episodios.pvp()) + ", hardcore "
                    + sino(Episodios.hardcore()) + ", objetos custom " + sino(Episodios.itemsCustom())
                    + " (cámbialas en reglasSinEpisodios con /diesirae). Para volver: /episodio activar.");
            }))
            .then(Commands.literal("activar").requires(admin).executes(ctx -> {
                if (Episodios.activos()) return error(ctx, "Los episodios ya están activados.");
                Episodios.fijarActivos(true);
                return ok(ctx, Episodios.estado().iniciado ? "Episodios activados: seguimos en " + Episodios.actual().nombre + "."
                    : "Episodios activados. Usa /episodio iniciar para empezar la partida.");
            }))
            .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                Episodios.recargar();
                return ok(ctx, "Config de episodios recargada.");
            })));
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        Estado e = Episodios.estado();
        var ep = Episodios.actual();
        String cab;
        if (!Episodios.activos()) cab = "Episodios desactivados: las reglas no cambian por fases.";
        else if (!e.iniciado) cab = "La partida no ha empezado (reglas de " + ep.nombre + ").";
        else if (e.pausado) cab = ep.nombre + " · en pausa · quedan " + Episodios.formatear(Episodios.msRestantes());
        else cab = ep.nombre + " · quedan " + Episodios.formatear(Episodios.msRestantes());
        ctx.getSource().sendSuccess(() -> Component.literal(cab).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (Component linea : Episodios.resumen(ep, null)) ctx.getSource().sendSuccess(() -> linea, false);
        if (!e.muertos.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("Caídos: " + String.join(", ", e.muertos.values()))
                .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return 1;
    }

    private static int desactivados(CommandContext<CommandSourceStack> ctx) {
        return error(ctx, "Los episodios están desactivados. Usa /episodio activar para volver a usarlos.");
    }

    private static String sino(boolean b) {
        return b ? "sí" : "no";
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
