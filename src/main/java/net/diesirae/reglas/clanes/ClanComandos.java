package net.diesirae.reglas.clanes;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** /clan crear | invitar | aceptar | salir | expulsar | disolver | info */
public final class ClanComandos {
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final long INVITACION_TICKS = 60 * 20L;

    private record Invitacion(String clan, long caduca) {}

    private static final Map<UUID, Invitacion> INVITACIONES = new HashMap<>();

    private ClanComandos() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registrar(dispatcher));
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("clan")
            .executes(ctx -> info(ctx))
            .then(Commands.literal("crear")
                .then(Commands.argument("nombre", StringArgument.word()).executes(ClanComandos::crear)))
            .then(Commands.literal("invitar")
                .then(Commands.argument("jugador", EntityArgument.player()).executes(ClanComandos::invitar)))
            .then(Commands.literal("aceptar").executes(ClanComandos::aceptar))
            .then(Commands.literal("salir").executes(ClanComandos::salir))
            .then(Commands.literal("expulsar")
                .then(Commands.argument("jugador", StringArgument.word()).executes(ClanComandos::expulsar)))
            .then(Commands.literal("disolver").executes(ClanComandos::disolver))
            .then(Commands.literal("info").executes(ClanComandos::info)));
    }

    private static int crear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String nombre = StringArgument.getString(ctx, "nombre");
        if (Clanes.clanDe(p) != null) return error(ctx, "Ya estás en un clan. Usa /clan salir primero.");
        if (!NOMBRE_VALIDO.matcher(nombre).matches())
            return error(ctx, "El nombre debe tener de 3 a 16 letras, números o _.");
        if (Clanes.buscar(nombre) != null) return error(ctx, "Ya existe un clan llamado " + nombre + ".");
        Clanes.apuntar(Clanes.crear(nombre, p), "CLAN_CREADO", p.getScoreboardName(), nombre);
        return ok(ctx, "Clan " + nombre + " creado. Invita gente con /clan invitar <jugador>.");
    }

    private static int invitar(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ServerPlayer objetivo = EntityArgument.getPlayer(ctx, "jugador");
        Clanes.Clan c = Clanes.clanDe(p);
        if (c == null) return error(ctx, "No estás en ningún clan.");
        if (!c.lider.equals(p.getUUID())) return error(ctx, "Solo el líder del clan puede invitar.");
        if (objetivo == p) return error(ctx, "No puedes invitarte a ti mismo.");
        if (Clanes.clanDe(objetivo) != null) return error(ctx, objetivo.getScoreboardName() + " ya está en un clan.");
        int max = DiesIraeReglas.config().clanes.maxMiembros;
        if (max > 0 && c.miembros.size() >= max) return error(ctx, "El clan está lleno (máximo " + max + ").");

        long ahora = p.level().getServer().getTickCount();
        INVITACIONES.put(objetivo.getUUID(), new Invitacion(c.nombre, ahora + INVITACION_TICKS));
        objetivo.sendSystemMessage(Component.literal(p.getScoreboardName() + " te invita al clan " + c.nombre
            + ". Escribe /clan aceptar en menos de 60 s.").withStyle(ChatFormatting.GOLD));
        return ok(ctx, "Invitación enviada a " + objetivo.getScoreboardName() + ".");
    }

    private static int aceptar(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Invitacion inv = INVITACIONES.remove(p.getUUID());
        if (inv == null || inv.caduca() < p.level().getServer().getTickCount())
            return error(ctx, "No tienes invitaciones pendientes.");
        if (Clanes.clanDe(p) != null) return error(ctx, "Ya estás en un clan.");
        Clanes.Clan c = Clanes.buscar(inv.clan());
        if (c == null) return error(ctx, "Ese clan ya no existe.");
        int max = DiesIraeReglas.config().clanes.maxMiembros;
        if (max > 0 && c.miembros.size() >= max) return error(ctx, "El clan está lleno.");
        Clanes.anadir(c, p);
        Clanes.apuntar(c, "CLAN_ENTRA", p.getScoreboardName(), null);
        avisarClan(p.level().getServer(), c, p.getScoreboardName() + " se unió al clan.");
        return 1;
    }

    private static int salir(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Clanes.Clan c = Clanes.clanDe(p);
        if (c == null) return error(ctx, "No estás en ningún clan.");
        boolean eraLider = c.lider.equals(p.getUUID());
        Clanes.apuntar(c, "CLAN_SALE", p.getScoreboardName(), null);
        Clanes.quitar(c, p.getUUID());
        if (eraLider && !c.miembros.isEmpty()) Clanes.apuntar(c, "CLAN_LIDER", c.miembros.get(c.lider), null);
        avisarClan(p.level().getServer(), c, p.getScoreboardName() + " salió del clan.");
        return ok(ctx, "Saliste del clan " + c.nombre + ".");
    }

    private static int expulsar(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String nombre = StringArgument.getString(ctx, "jugador");
        Clanes.Clan c = Clanes.clanDe(p);
        if (c == null) return error(ctx, "No estás en ningún clan.");
        if (!c.lider.equals(p.getUUID())) return error(ctx, "Solo el líder puede expulsar.");
        UUID objetivo = null;
        for (Map.Entry<UUID, String> e : c.miembros.entrySet()) {
            if (e.getValue().equalsIgnoreCase(nombre)) objetivo = e.getKey();
        }
        if (objetivo == null) return error(ctx, nombre + " no está en tu clan.");
        if (objetivo.equals(p.getUUID())) return error(ctx, "Usa /clan salir o /clan disolver.");
        Clanes.apuntar(c, "CLAN_EXPULSADO", p.getScoreboardName(), c.miembros.get(objetivo));
        Clanes.quitar(c, objetivo);
        ServerPlayer expulsado = p.level().getServer().getPlayerList().getPlayer(objetivo);
        if (expulsado != null)
            expulsado.sendSystemMessage(Component.literal("Te expulsaron del clan " + c.nombre + ".").withStyle(ChatFormatting.RED));
        avisarClan(p.level().getServer(), c, nombre + " fue expulsado del clan.");
        return 1;
    }

    private static int disolver(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Clanes.Clan c = Clanes.clanDe(p);
        if (c == null) return error(ctx, "No estás en ningún clan.");
        if (!c.lider.equals(p.getUUID())) return error(ctx, "Solo el líder puede disolver el clan.");
        avisarClan(p.level().getServer(), c, "El clan " + c.nombre + " fue disuelto.");
        Clanes.disolver(c);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Clanes.Clan c = Clanes.clanDe(p);
        if (c == null) {
            return ok(ctx, "No estás en ningún clan. Comandos: /clan crear <nombre>, /clan aceptar.");
        }
        StringBuilder sb = new StringBuilder("Clan " + c.nombre + " (" + c.miembros.size() + "): ");
        boolean primero = true;
        for (Map.Entry<UUID, String> e : c.miembros.entrySet()) {
            if (!primero) sb.append(", ");
            sb.append(e.getValue());
            if (e.getKey().equals(c.lider)) sb.append(" (líder)");
            primero = false;
        }
        return ok(ctx, sb.toString());
    }

    private static void avisarClan(MinecraftServer server, Clanes.Clan c, String texto) {
        Component msg = Component.literal("[" + c.nombre + "] " + texto).withStyle(ChatFormatting.GREEN);
        for (UUID u : c.miembros.keySet()) {
            ServerPlayer m = server.getPlayerList().getPlayer(u);
            if (m != null) m.sendSystemMessage(msg);
        }
    }

    private static int ok(CommandContext<CommandSourceStack> ctx, String texto) {
        ctx.getSource().sendSuccess(() -> Component.literal(texto).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int error(CommandContext<CommandSourceStack> ctx, String texto) {
        ctx.getSource().sendFailure(Component.literal(texto));
        return 0;
    }
}
