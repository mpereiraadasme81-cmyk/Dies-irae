package net.diesirae.practica;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * /practica: todo lo del mundo de práctica.
 *   arena [radio]                 construye la arena donde estás
 *   bot <estilo> [nivel] [cant.]  saca bots (espada, hacha, mazo; nivel 1-4)
 *   duelo <estilo> [nivel]        te cura, quita tus bots y saca uno delante tuyo
 *   kit <basico|mazo|diesirae>    reemplaza tu inventario por el kit
 *   curar                         vida, comida y efectos a tope
 *   quitar                        quita tus bots
 */
public final class PracticaComandos {
    private PracticaComandos() {}

    public static void registrar() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registrar(dispatcher));
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS);
        var raiz = Commands.literal("practica").requires(admin).executes(PracticaComandos::ayuda);

        var radioArg = Commands.argument("radio", IntegerArgument.integer(8, 48)).executes(c -> arena(c, IntegerArgument.getInteger(c, "radio"), Arena.Bioma.PLANO));
        for (Arena.Bioma b : Arena.Bioma.values())
            radioArg.then(Commands.literal(b.id()).executes(c -> arena(c, IntegerArgument.getInteger(c, "radio"), b)));
        raiz.then(Commands.literal("arena").executes(c -> arena(c, 20, Arena.Bioma.PLANO)).then(radioArg));

        var bot = Commands.literal("bot");
        var duelo = Commands.literal("duelo");
        for (Estilo e : Estilo.values()) {
            bot.then(Commands.literal(e.id())
                .executes(c -> bots(c, e, 2, 1))
                .then(Commands.argument("nivel", IntegerArgument.integer(1, 4))
                    .executes(c -> bots(c, e, IntegerArgument.getInteger(c, "nivel"), 1))
                    .then(Commands.argument("cantidad", IntegerArgument.integer(1, 10))
                        .executes(c -> bots(c, e, IntegerArgument.getInteger(c, "nivel"), IntegerArgument.getInteger(c, "cantidad"))))));
            duelo.then(Commands.literal(e.id())
                .executes(c -> duelo(c, e, 2))
                .then(Commands.argument("nivel", IntegerArgument.integer(1, 4))
                    .executes(c -> duelo(c, e, IntegerArgument.getInteger(c, "nivel")))));
        }
        raiz.then(bot);
        raiz.then(duelo);

        var kit = Commands.literal("kit");
        var exhibicion = Commands.literal("exhibicion");
        for (Modo m : Modo.values()) {
            kit.then(Commands.literal(m.id()).executes(c -> kit(c, m)));
            exhibicion.then(Commands.literal(m.id())
                .then(Commands.argument("tamano", IntegerArgument.integer(1, Practica.TAMANO_MAX))
                    .then(Commands.argument("nivel", IntegerArgument.integer(1, 4))
                        .executes(c -> exhibicion(c, m, IntegerArgument.getInteger(c, "tamano"), IntegerArgument.getInteger(c, "nivel"))))));
        }
        raiz.then(kit);
        raiz.then(exhibicion);
        raiz.then(Commands.literal("servidor")
            .then(Commands.literal("on").executes(c -> modoServidor(c, true)))
            .then(Commands.literal("off").executes(c -> modoServidor(c, false))));
        raiz.then(Commands.literal("lobby").executes(c -> {
                Practica.fijarLobby(c.getSource().getPlayerOrException());
                ok(c, "Lobby fijado aquí.");
                return 1;
            })
            .then(Commands.literal("construir").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                ServerLevel s = (ServerLevel) p.level();
                Vec3 aparicion = Lobby.construir(s, p.blockPosition());
                Practica.fijarLobby(s, aparicion, 180f);
                p.teleportTo(s, aparicion.x, aparicion.y, aparicion.z, java.util.Set.of(), 180f, 0f, false);
                ok(c, "Lobby construido y fijado. Activa el servidor de práctica con /practica servidor on.");
                return 1;
            })));

        raiz.then(Commands.literal("curar").executes(PracticaComandos::curar));
        raiz.then(Commands.literal("quitar").executes(PracticaComandos::quitar));
        d.register(raiz);
        registrarJugadores(d);
    }

    /** Comandos para todos (sin permisos). */
    private static void registrarJugadores(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lobby").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Practica.Partida pa = Practica.PARTIDA_DE.get(p.getUUID());
            if (pa != null) {
                if (pa.estado != Practica.Partida.Estado.FIN && pa.vivo(p.getUUID())) pa.eliminar(pa.part(p.getUUID()), null);
                Practica.PARTIDA_DE.remove(p.getUUID());
            }
            Practica.salirCola(p, false);
            Practica.irALobby(p);
            return 1;
        }));
        d.register(Commands.literal("rendirse").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Practica.Partida pa = Practica.PARTIDA_DE.get(p.getUUID());
            if (pa == null || !pa.vivo(p.getUUID())) { Practica.aviso(p, "No estás peleando."); return 0; }
            pa.eliminar(pa.part(p.getUUID()), null);
            return 1;
        }));
        d.register(Commands.literal("salircola").executes(c -> { Practica.salirCola(c.getSource().getPlayerOrException(), true); return 1; }));
        d.register(Commands.literal("jugar").executes(c -> { Menus.colas(c.getSource().getPlayerOrException(), false); return 1; }));
        d.register(Commands.literal("ranked").executes(c -> { Menus.colas(c.getSource().getPlayerOrException(), true); return 1; }));

        var cola = Commands.literal("cola");
        var bots = Commands.literal("bots").executes(c -> { Menus.bots(c.getSource().getPlayerOrException()); return 1; });
        var top = Commands.literal("top");
        var duelo = Commands.literal("duelo");
        for (Modo m : Modo.values()) {
            for (String tipo : new String[]{"normal", "ranked"}) {
                cola.then(Commands.literal(tipo).then(Commands.literal(m.id())
                    .executes(c -> { Practica.entrarCola(c.getSource().getPlayerOrException(), m, tipo.equals("ranked"), 1); return 1; })
                    .then(Commands.argument("tamano", IntegerArgument.integer(1, Practica.TAMANO_MAX))
                        .executes(c -> { Practica.entrarCola(c.getSource().getPlayerOrException(), m, tipo.equals("ranked"), IntegerArgument.getInteger(c, "tamano")); return 1; }))));
            }
            bots.then(Commands.literal(m.id())
                .executes(c -> { Practica.contraBot(c.getSource().getPlayerOrException(), m, 2, 1); return 1; })
                .then(Commands.argument("nivel", IntegerArgument.integer(1, 4))
                    .executes(c -> { Practica.contraBot(c.getSource().getPlayerOrException(), m, IntegerArgument.getInteger(c, "nivel"), 1); return 1; })
                    .then(Commands.argument("cantidad", IntegerArgument.integer(1, 5))
                        .executes(c -> { Practica.contraBot(c.getSource().getPlayerOrException(), m, IntegerArgument.getInteger(c, "nivel"), IntegerArgument.getInteger(c, "cantidad")); return 1; }))));
            top.then(Commands.literal(m.id()).executes(c -> top(c, m)));
        }
        d.register(cola);
        d.register(bots);
        d.register(top);

        var objetivo = Commands.argument("jugador", EntityArgument.player());
        objetivo.executes(c -> { Practica.invitar(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "jugador"), Modo.ESPADA); return 1; });
        for (Modo m : Modo.values())
            objetivo.then(Commands.literal(m.id()).executes(c -> { Practica.invitar(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "jugador"), m); return 1; }));
        duelo.then(Commands.literal("aceptar").then(Commands.argument("de", EntityArgument.player())
            .executes(c -> { Practica.aceptar(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "de")); return 1; })));
        duelo.then(objetivo);
        d.register(duelo);

        d.register(Commands.literal("espectar").executes(c -> { Menus.partidas(c.getSource().getPlayerOrException()); return 1; })
            .then(Commands.argument("jugador", EntityArgument.player()).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                ServerPlayer o = EntityArgument.getPlayer(c, "jugador");
                Practica.Partida pa = Practica.PARTIDA_DE.get(o.getUUID());
                if (pa == null) { Practica.aviso(p, o.getGameProfile().name() + " no está en una partida."); return 0; }
                Practica.espectar(p, pa);
                return 1;
            })));
        d.register(Commands.literal("stats").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Menus.estadisticas(p, p.getUUID(), p.getGameProfile().name());
                return 1;
            })
            .then(Commands.argument("jugador", EntityArgument.player()).executes(c -> {
                ServerPlayer o = EntityArgument.getPlayer(c, "jugador");
                Menus.estadisticas(c.getSource().getPlayerOrException(), o.getUUID(), o.getGameProfile().name());
                return 1;
            })));
    }

    private static int top(CommandContext<CommandSourceStack> c, Modo m) {
        List<Estadisticas.Jugador> lista = Estadisticas.top(m, 10);
        c.getSource().sendSystemMessage(Component.literal("Top ELO · " + m.nombre).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (lista.isEmpty()) c.getSource().sendSystemMessage(Component.literal("Todavía nadie jugó ranked.").withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < lista.size(); i++) {
            Estadisticas.Jugador j = lista.get(i);
            Estadisticas.DeModo st = j.de(m);
            c.getSource().sendSystemMessage(Component.literal(String.format("%d. %s §7- §f%d %s §7(%dV %dD)",
                i + 1, j.nombre, st.elo, Estadisticas.rango(st.elo), st.victorias, st.derrotas)));
        }
        return lista.size();
    }

    private static int exhibicion(CommandContext<CommandSourceStack> c, Modo m, int tamano, int nivel) throws CommandSyntaxException {
        Practica.Partida pa = Practica.exhibicion(m, tamano, nivel);
        if (pa == null) { c.getSource().sendFailure(Component.literal("No hay arenas libres.")); return 0; }
        ok(c, "Exhibición de bots " + tamano + "v" + tamano + " empezada.");
        if (c.getSource().getEntity() instanceof ServerPlayer p) Practica.espectar(p, pa);
        return 1;
    }

    private static int modoServidor(CommandContext<CommandSourceStack> c, boolean on) {
        Practica.config.modoServidor = on;
        Practica.config.save();
        ok(c, on ? "Modo servidor de práctica activado: todos van al lobby." : "Modo servidor de práctica desactivado.");
        if (on) for (ServerPlayer p : c.getSource().getServer().getPlayerList().getPlayers()) if (Practica.libre(p.getUUID())) Practica.irALobby(p);
        return 1;
    }

    private static int ayuda(CommandContext<CommandSourceStack> c) {
        String[] lineas = {
            "§6§lMundo de práctica Dies Irae",
            "§e/practica arena [radio] [plano|llanura|badlands|desierto|sabana|montana]§7: construye una arena.",
            "§e/practica lobby construir§7: construye el lobby aquí (pensado para mundo superplano).",
            "§e/practica kit espada|hacha|mazo|diesirae§7: te reemplaza el inventario por un kit.",
            "§e/practica servidor on|off§7 · §e/practica lobby§7: servidor de práctica (lobby, colas, ELO).",
            "§e/practica exhibicion <modo> <1-5> <nivel>§7: bots contra bots.",
            "§7Jugadores: §e/jugar /ranked /bots /duelo /espectar /stats /top /lobby /rendirse",
            "§e/practica duelo espada|hacha|mazo [1-4]§7: te cura y saca un bot delante tuyo.",
            "§e/practica bot espada|hacha|mazo [1-4] [cantidad]§7: saca bots (para 1 contra varios).",
            "§e/practica curar§7 · §e/practica quitar",
            "§7Niveles: 1 Novato, 2 Normal, 3 Difícil (escudo, w-tap), 4 Experto (críticos casi siempre).",
            "§7Mientras tengas bots fuera no mueres de verdad: si pierdes te curas y ves las estadísticas.",
        };
        for (String l : lineas) c.getSource().sendSystemMessage(Component.literal(l));
        return 1;
    }

    private static int arena(CommandContext<CommandSourceStack> c, int radio, Arena.Bioma bioma) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel s = (ServerLevel) p.level();
        BlockPos centro = p.blockPosition();
        int n = Arena.construir(s, centro, radio, bioma, s.getRandom().nextLong());
        p.teleportTo(centro.getX() + 0.5, Arena.suelo(s, centro.getX(), centro.getZ(), centro, bioma), centro.getZ() + 0.5);
        ok(c, "Arena " + bioma.nombre + " de " + (radio * 2 + 1) + "x" + (radio * 2 + 1) + " lista (" + n + " bloques)."
            + (bioma == Arena.Bioma.PLANO ? " La piscina está en la esquina noroeste." : ""));
        return 1;
    }

    private static int bots(CommandContext<CommandSourceStack> c, Estilo estilo, int nivelNum, int cantidad) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel s = (ServerLevel) p.level();
        Nivel nivel = Nivel.de(nivelNum);
        for (int i = 0; i < cantidad; i++) {
            double angulo = (p.getYRot() + 90 + (i - (cantidad - 1) / 2.0) * 25) * Math.PI / 180;
            Vec3 pos = p.position().add(Math.cos(angulo) * 8, 0, Math.sin(angulo) * 8);
            Bots.crear(s, suelo(s, pos), p.getYRot() + 180, estilo, nivel, p.getUUID());
        }
        ok(c, (cantidad == 1 ? "Bot " : cantidad + " bots ") + estilo.nombre + " nivel " + nivel.numero() + " (" + nivel.nombre() + ") listo" + (cantidad == 1 ? "." : "s."));
        return cantidad;
    }

    private static int duelo(CommandContext<CommandSourceStack> c, Estilo estilo, int nivelNum) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel s = (ServerLevel) p.level();
        Bots.quitar(s, p.getUUID());
        curar(p);
        Nivel nivel = Nivel.de(nivelNum);
        Vec3 mirada = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 pos = p.position().add(mirada.scale(8));
        Bots.crear(s, suelo(s, pos), p.getYRot() + 180, estilo, nivel, p.getUUID());
        p.sendSystemMessage(Component.literal("Duelo contra Bot " + estilo.nombre + " " + nivel.romano() + " (" + nivel.nombre() + "). ¡Pelea!")
            .withStyle(ChatFormatting.GOLD), true);
        return 1;
    }

    /** Baja o sube la posición hasta el primer bloque sólido para que el bot no aparezca en el aire. */
    private static Vec3 suelo(ServerLevel s, Vec3 pos) {
        BlockPos b = BlockPos.containing(pos);
        for (int i = 0; i < 6 && !s.getBlockState(b).isAir(); i++) b = b.above();
        for (int i = 0; i < 12 && s.getBlockState(b.below()).isAir(); i++) b = b.below();
        return new Vec3(pos.x, b.getY(), pos.z);
    }

    private static int kit(CommandContext<CommandSourceStack> c, Modo kit) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        List<String> faltan = Kits.dar(p, kit);
        ok(c, "Kit " + kit.nombre + " listo.");
        if (faltan != null && !faltan.isEmpty())
            c.getSource().sendSystemMessage(Component.literal("No están instalados (faltan sus mods): " + String.join(", ", faltan) + ".").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int curar(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        curar(c.getSource().getPlayerOrException());
        ok(c, "Curado.");
        return 1;
    }

    static void curar(Player p) {
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20f);
        p.clearFire();
        p.resetFallDistance();
    }

    private static int quitar(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int n = Bots.quitar((ServerLevel) p.level(), p.getUUID());
        ok(c, n == 0 ? "No tenías bots." : "Quitados " + n + " bots.");
        return n;
    }

    private static void ok(CommandContext<CommandSourceStack> c, String texto) {
        c.getSource().sendSuccess(() -> Component.literal(texto).withStyle(ChatFormatting.GREEN), false);
    }
}
