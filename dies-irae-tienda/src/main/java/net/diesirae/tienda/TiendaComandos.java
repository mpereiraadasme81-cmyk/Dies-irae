package net.diesirae.tienda;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.diesirae.tienda.config.TiendaConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Jugadores:
 *   /tienda                       abre la tienda          /puntos [jugador]   saldo
 *   /estadisticas [jugador] (/stats)   kills, muertes, jefes, Almas, Esencia
 *   /ranking (/top)               tabla de posiciones de todos los jugadores
 * Admins (todo se guarda en config/dies-irae-tienda.json al momento):
 *   /tienda admin                 menu de administracion (interfaz, categorias, puntos, cambio, mobs)
 *   /tienda editar                modo edición del cofre (añadir, precios, cantidades, quitar, mover)
 *   /tienda categoria crear|crear-venta <nombre> · borrar <n> · renombrar <n> <nombre> · icono <n> (objeto en la mano)
 *   /tienda ganar                 muestra cómo se ganan los puntos
 *   /tienda ganar kill|victima|minutos|mobs <n> · mob <n> <id> · spawners si|no
 *   /tienda abrir|cerrar · /tienda recargar
 *   /puntos dar|quitar|fijar <jugador> almas|esencia <n>
 */
public final class TiendaComandos {
    private TiendaComandos() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> registrar(d));
    }

    private static TiendaConfig cfg() {
        return DiesIraeTienda.config();
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        LiteralArgumentBuilder<CommandSourceStack> tienda = Commands.literal("tienda")
            .executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                if (!cfg().tiendaAbierta && !admin.test(ctx.getSource())) return error(ctx, "La tienda está cerrada.");
                Tienda.abrir(p, 0, false);
                return 1;
            })
            .then(Commands.literal("admin").requires(admin).executes(ctx -> {
                net.diesirae.tienda.gui.AdminMenu.abrir(ctx.getSource().getPlayerOrException());
                return 1;
            }))
            .then(Commands.literal("editar").requires(admin).executes(ctx -> {
                Tienda.abrir(ctx.getSource().getPlayerOrException(), 0, true);
                return 1;
            }))
            .then(Commands.literal("abrir").requires(admin).executes(ctx -> {
                cfg().tiendaAbierta = true;
                return guardado(ctx, "Tienda abierta para todos.");
            }))
            .then(Commands.literal("cerrar").requires(admin).executes(ctx -> {
                cfg().tiendaAbierta = false;
                return guardado(ctx, "Tienda cerrada (los admins pueden seguir entrando).");
            }))
            .then(Commands.literal("recargar").requires(admin).executes(ctx -> {
                DiesIraeTienda.recargarConfig();
                return ok(ctx, "Config de la tienda recargada.");
            }));

        // ---- categorias
        var cat = Commands.literal("categoria").requires(admin)
            .then(Commands.literal("crear").then(Commands.argument("nombre", StringArgument.greedyString())
                .executes(ctx -> crearCategoria(ctx, false))))
            .then(Commands.literal("crear-venta").then(Commands.argument("nombre", StringArgument.greedyString())
                .executes(ctx -> crearCategoria(ctx, true))))
            .then(Commands.literal("borrar").then(Commands.argument("n", IntegerArgument.integer(1)).executes(ctx -> {
                TiendaConfig.Categoria c = categoria(ctx);
                if (c == null) return 0;
                cfg().categorias.remove(c);
                return guardado(ctx, "Categoría \"" + c.nombre + "\" borrada.");
            })))
            .then(Commands.literal("renombrar").then(Commands.argument("n", IntegerArgument.integer(1))
                .then(Commands.argument("nombre", StringArgument.greedyString()).executes(ctx -> {
                    TiendaConfig.Categoria c = categoria(ctx);
                    if (c == null) return 0;
                    c.nombre = StringArgument.getString(ctx, "nombre");
                    return guardado(ctx, "Categoría renombrada a \"" + c.nombre + "\".");
                }))))
            .then(Commands.literal("icono").then(Commands.argument("n", IntegerArgument.integer(1)).executes(ctx -> {
                TiendaConfig.Categoria c = categoria(ctx);
                if (c == null) return 0;
                ItemStack mano = ctx.getSource().getPlayerOrException().getMainHandItem();
                if (mano.isEmpty()) return error(ctx, "Ten en la mano el objeto que quieres de icono.");
                c.icono = BuiltInRegistries.ITEM.getKey(mano.getItem()).toString();
                return guardado(ctx, "Icono de \"" + c.nombre + "\": " + c.icono);
            })));
        tienda.then(cat);

        // ---- como se ganan los puntos
        var ganar = Commands.literal("ganar").requires(admin).executes(TiendaComandos::mostrarReglas);
        numero(ganar, "kill", "Almas por matar a un jugador", c -> c.almasPorKill, (c, n) -> c.almasPorKill = n);
        numero(ganar, "victima", "Almas que pierde quien muere a manos de otro jugador", c -> c.almasQuePierdeLaVictima, (c, n) -> c.almasQuePierdeLaVictima = n);
        numero(ganar, "minutos", "Minutos sin Almas al repetir víctima", c -> c.minutosSinPuntosMismaVictima, (c, n) -> c.minutosSinPuntosMismaVictima = n);
        numero(ganar, "mobs", "Esencia por cualquier mob hostil que no esté en la lista", c -> c.esenciaMobHostil, (c, n) -> c.esenciaMobHostil = n);
        ganar.then(Commands.literal("mob").then(Commands.argument("n", IntegerArgument.integer(0))
            .then(Commands.argument("mob", StringArgument.greedyString())
                .suggests(SuggestionProviders.serverOnly((server, ctx, b) -> {
                    for (var id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                        String t = id.toString();
                        if (t.startsWith(b.getRemaining()) || id.getPath().startsWith(b.getRemaining())) b.suggest(t);
                    }
                    return b.buildFuture();
                }))
                .executes(ctx -> {
                    String mob = StringArgument.getString(ctx, "mob").trim();
                    if (!mob.contains(":")) mob = "minecraft:" + mob;
                    var id = net.minecraft.resources.Identifier.tryParse(mob);
                    if (id == null || BuiltInRegistries.ENTITY_TYPE.getOptional(id).isEmpty()) return error(ctx, "No existe el mob " + mob + ".");
                    int n = IntegerArgument.getInteger(ctx, "n");
                    if (n == 0 && cfg().esenciaMobHostil == 0) cfg().esenciaPorMob.remove(mob);
                    else cfg().esenciaPorMob.put(mob, n);
                    return guardado(ctx, mob + " da " + n + " Esencia (a todos los que le peguen).");
                }))));
        ganar.then(Commands.literal("spawners")
            .then(Commands.literal("si").executes(ctx -> { cfg().spawnersDanPuntos = true; return guardado(ctx, "Los mobs de spawner dan Esencia."); }))
            .then(Commands.literal("no").executes(ctx -> { cfg().spawnersDanPuntos = false; return guardado(ctx, "Los mobs de spawner no dan Esencia."); })));
        tienda.then(ganar);
        d.register(tienda);

        // ---- saldos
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

        // ---- estadisticas y tabla de posiciones
        for (String nombre : new String[] {"estadisticas", "stats"}) {
            d.register(Commands.literal(nombre)
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    net.diesirae.tienda.gui.EstadisticasMenu.abrir(p, p.getUUID());
                    return 1;
                })
                .then(Commands.argument("jugador", StringArgument.word())
                    .suggests(SuggestionProviders.serverOnly((server, ctx, b) -> {
                        for (var s : Puntos.todos().values()) if (s.nombre != null) b.suggest(s.nombre);
                        return b.buildFuture();
                    }))
                    .executes(ctx -> {
                        String n = StringArgument.getString(ctx, "jugador");
                        for (var e : Puntos.todos().entrySet()) {
                            if (n.equalsIgnoreCase(e.getValue().nombre)) {
                                net.diesirae.tienda.gui.EstadisticasMenu.abrir(ctx.getSource().getPlayerOrException(), java.util.UUID.fromString(e.getKey()));
                                return 1;
                            }
                        }
                        return error(ctx, "No conozco a " + n + ".");
                    })));
        }
        for (String nombre : new String[] {"ranking", "top"}) {
            d.register(Commands.literal(nombre).executes(ctx -> {
                net.diesirae.tienda.gui.RankingMenu.abrir(ctx.getSource().getPlayerOrException());
                return 1;
            }));
        }
    }

    private static void numero(LiteralArgumentBuilder<CommandSourceStack> padre, String nombre, String desc,
                               Function<TiendaConfig, Integer> leer, BiConsumer<TiendaConfig, Integer> poner) {
        padre.then(Commands.literal(nombre)
            .executes(ctx -> ok(ctx, desc + ": " + leer.apply(cfg())))
            .then(Commands.argument("n", IntegerArgument.integer(0)).executes(ctx -> {
                poner.accept(cfg(), IntegerArgument.getInteger(ctx, "n"));
                return guardado(ctx, desc + ": " + leer.apply(cfg()));
            })));
    }

    private static int mostrarReglas(CommandContext<CommandSourceStack> ctx) {
        TiendaConfig c = cfg();
        var s = ctx.getSource();
        s.sendSuccess(() -> Component.literal("Cómo se ganan los puntos").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        s.sendSuccess(() -> Component.literal("Almas por kill: " + c.almasPorKill + "  (/tienda ganar kill <n>)").withStyle(ChatFormatting.RED), false);
        s.sendSuccess(() -> Component.literal("Almas que pierde la víctima: " + c.almasQuePierdeLaVictima + "  (victima <n>)").withStyle(ChatFormatting.RED), false);
        s.sendSuccess(() -> Component.literal("Minutos sin Almas al repetir víctima: " + c.minutosSinPuntosMismaVictima + "  (minutos <n>)").withStyle(ChatFormatting.RED), false);
        s.sendSuccess(() -> Component.literal("Esencia por mob hostil normal: " + c.esenciaMobHostil + "  (mobs <n>)").withStyle(ChatFormatting.AQUA), false);
        for (Map.Entry<String, Integer> e : c.esenciaPorMob.entrySet()) {
            s.sendSuccess(() -> Component.literal("  " + e.getKey() + ": " + e.getValue() + " Esencia").withStyle(ChatFormatting.AQUA), false);
        }
        s.sendSuccess(() -> Component.literal("  (mob <n> <id> para cambiar uno; 0 lo quita)").withStyle(ChatFormatting.DARK_AQUA), false);
        s.sendSuccess(() -> Component.literal("Mobs de spawner dan Esencia: " + (c.spawnersDanPuntos ? "sí" : "no") + "  (spawners si|no)").withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int crearCategoria(CommandContext<CommandSourceStack> ctx, boolean venta) throws CommandSyntaxException {
        List<TiendaConfig.Categoria> cats = cfg().categorias;
        if (cats.size() >= 7) return error(ctx, "Ya hay 7 categorías (el máximo). Borra una antes.");
        ItemStack mano = ctx.getSource().getPlayerOrException().getMainHandItem();
        String icono = mano.isEmpty() ? (venta ? "minecraft:emerald" : "minecraft:chest") : BuiltInRegistries.ITEM.getKey(mano.getItem()).toString();
        String nombre = StringArgument.getString(ctx, "nombre");
        cats.add(new TiendaConfig.Categoria(nombre, icono, venta));
        return guardado(ctx, "Categoría " + cats.size() + " \"" + nombre + "\" creada" + (venta ? " (para vender)" : "")
            + ". Añade objetos con /tienda editar.");
    }

    private static TiendaConfig.Categoria categoria(CommandContext<CommandSourceStack> ctx) {
        int n = IntegerArgument.getInteger(ctx, "n");
        if (n > cfg().categorias.size()) {
            error(ctx, "Solo hay " + cfg().categorias.size() + " categorías (se cuentan de izquierda a derecha).");
            return null;
        }
        return cfg().categorias.get(n - 1);
    }

    private static int mostrar(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        Puntos.Saldo s = Puntos.saldo(p);
        ctx.getSource().sendSuccess(() -> Component.literal(p.getScoreboardName() + ": ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(s.almas + " Almas").withStyle(ChatFormatting.RED))
            .append(Component.literal(" · ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(s.esencia + " Esencia").withStyle(ChatFormatting.AQUA)), false);
        return 1;
    }

    private static int modificar(CommandContext<CommandSourceStack> ctx, String accion, String moneda) throws CommandSyntaxException {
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

    private static int guardado(CommandContext<CommandSourceStack> ctx, String texto) {
        cfg().save();
        Tienda.limpiarCache();
        return ok(ctx, texto);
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
