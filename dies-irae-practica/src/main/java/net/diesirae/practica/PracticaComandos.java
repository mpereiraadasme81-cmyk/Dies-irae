package net.diesirae.practica;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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

        raiz.then(Commands.literal("arena")
            .executes(c -> arena(c, 20))
            .then(Commands.argument("radio", IntegerArgument.integer(8, 48)).executes(c -> arena(c, IntegerArgument.getInteger(c, "radio")))));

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
        for (String k : Kits.NOMBRES) kit.then(Commands.literal(k).executes(c -> kit(c, k)));
        raiz.then(kit);

        raiz.then(Commands.literal("curar").executes(PracticaComandos::curar));
        raiz.then(Commands.literal("quitar").executes(PracticaComandos::quitar));
        d.register(raiz);
    }

    private static int ayuda(CommandContext<CommandSourceStack> c) {
        String[] lineas = {
            "§6§lMundo de práctica Dies Irae",
            "§e/practica arena [radio]§7: arena con luces, pared invisible y piscina para el tridente.",
            "§e/practica kit basico|mazo|diesirae§7: te reemplaza el inventario por un kit.",
            "§e/practica duelo espada|hacha|mazo [1-4]§7: te cura y saca un bot delante tuyo.",
            "§e/practica bot espada|hacha|mazo [1-4] [cantidad]§7: saca bots (para 1 contra varios).",
            "§e/practica curar§7 · §e/practica quitar",
            "§7Niveles: 1 Novato, 2 Normal, 3 Difícil (escudo, w-tap), 4 Experto (críticos casi siempre).",
            "§7Mientras tengas bots fuera no mueres de verdad: si pierdes te curas y ves las estadísticas.",
        };
        for (String l : lineas) c.getSource().sendSystemMessage(Component.literal(l));
        return 1;
    }

    private static int arena(CommandContext<CommandSourceStack> c, int radio) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel s = (ServerLevel) p.level();
        BlockPos centro = p.blockPosition();
        int n = Arena.construir(s, centro, radio);
        p.teleportTo(centro.getX() + 0.5, centro.getY(), centro.getZ() + 0.5);
        ok(c, "Arena de " + (radio * 2 + 1) + "x" + (radio * 2 + 1) + " lista (" + n + " bloques). La piscina está en la esquina noroeste.");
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

    private static int kit(CommandContext<CommandSourceStack> c, String kit) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        List<String> faltan = Kits.dar(p, kit);
        ok(c, "Kit " + kit + " listo.");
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
