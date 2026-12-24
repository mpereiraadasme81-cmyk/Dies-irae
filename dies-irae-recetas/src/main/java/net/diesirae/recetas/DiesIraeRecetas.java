package net.diesirae.recetas;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/**
 * /recetas                       -> ayuda y lista de recetas cambiadas (admins)
 * /recetas editar &lt;receta&gt;       -> abre el editor (si no existe, crea una receta nueva con ese nombre)
 * /recetas desactivar &lt;receta&gt;   -> nadie la puede craftear
 * /recetas restaurar &lt;receta&gt;    -> vuelve a la original (o borra la receta nueva)
 * /recetas lista                 -> recetas cambiadas
 */
public class DiesIraeRecetas implements ModInitializer {
    public static final String MOD_ID = "dies-irae-recetas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> registrar(d));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) Auditoria.empezar(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(Auditoria::tick);
    }

    private static void registrar(CommandDispatcher<CommandSourceStack> d) {
        net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack> admin = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        d.register(Commands.literal("recetas").requires(admin)
            .executes(ctx -> ayuda(ctx.getSource()))
            .then(Commands.literal("lista").executes(ctx -> lista(ctx.getSource())))
            .then(Commands.literal("editar").then(argReceta(true).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                Identifier id = IdentifierArgument.getId(ctx, "receta");
                JsonObject receta = Recetas.actual(ctx.getSource().getServer(), id);
                if (receta != null && Recetas.estaDesactivada(receta)) receta = Recetas.original(ctx.getSource().getServer(), id);
                if (receta != null && !Modelo.editable(receta)) {
                    return error(ctx.getSource(), id + " es una receta de tipo " + Recetas.tipo(receta).orElse("?")
                        + ": el editor solo cambia recetas de mesa de crafteo. Sí puedes desactivarla o restaurarla.");
                }
                Editor.abrir(p, id, Modelo.desdeJson(ctx.getSource().getServer(), receta));
                if (receta == null) ok(ctx.getSource(), id + " no existe: al guardar se crea como receta nueva.");
                return 1;
            })))
            .then(Commands.literal("desactivar").then(argReceta(false).executes(ctx ->
                desactivar(ctx.getSource(), IdentifierArgument.getId(ctx, "receta")))))
            .then(Commands.literal("restaurar").then(argReceta(false).executes(ctx ->
                restaurar(ctx.getSource(), IdentifierArgument.getId(ctx, "receta"))))));
    }

    /** Argumento de receta con sugerencias (primero las de los mods y las ya cambiadas). nuevas: tambien vale un nombre que no existe. */
    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> argReceta(boolean nuevas) {
        return Commands.argument("receta", IdentifierArgument.id())
            .suggests(SuggestionProviders.serverOnly((server, ctx, b) -> {
                String escrito = b.getRemaining().toLowerCase(Locale.ROOT);
                List<Identifier> ids = Recetas.todas(server);
                ids.sort((a, c) -> Integer.compare(peso(a), peso(c)));
                int n = 0;
                for (Identifier id : ids) {
                    String t = id.toString();
                    if (t.contains(escrito) && n++ < 300) b.suggest(t);
                }
                for (Identifier id : Recetas.cambiadas(server)) if (id.toString().contains(escrito)) b.suggest(id.toString());
                return b.buildFuture();
            }));
    }

    private static int peso(Identifier id) {
        return id.getNamespace().equals("minecraft") ? 1 : 0;
    }

    private static int ayuda(CommandSourceStack s) {
        s.sendSuccess(() -> Component.literal("Recetas de Dies Irae").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        s.sendSuccess(() -> Component.literal(" /recetas editar <receta> · cambiar (o crear) un crafteo").withStyle(ChatFormatting.GRAY), false);
        s.sendSuccess(() -> Component.literal(" /recetas desactivar <receta> · que nadie la pueda craftear").withStyle(ChatFormatting.GRAY), false);
        s.sendSuccess(() -> Component.literal(" /recetas restaurar <receta> · volver a la original").withStyle(ChatFormatting.GRAY), false);
        return lista(s);
    }

    private static int lista(CommandSourceStack s) {
        MinecraftServer server = s.getServer();
        List<Identifier> l = Recetas.cambiadas(server);
        if (l.isEmpty()) {
            s.sendSuccess(() -> Component.literal("No hay recetas cambiadas.").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }
        s.sendSuccess(() -> Component.literal("Cambiadas por los admins (" + l.size() + "):").withStyle(ChatFormatting.YELLOW), false);
        for (Identifier id : l) {
            JsonObject r = Recetas.actual(server, id);
            String estado = Recetas.estaDesactivada(r) ? "desactivada" : Recetas.original(server, id) == null ? "nueva" : "cambiada";
            s.sendSuccess(() -> Component.literal(" • " + id + " (" + estado + ")").withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    static int guardar(CommandSourceStack s, Identifier id, Modelo modelo) {
        try {
            Recetas.guardar(s.getServer(), id, modelo.aJson());
        } catch (Exception e) {
            LOGGER.error("No se pudo guardar la receta {}", id, e);
            return error(s, "No se pudo guardar: " + e.getMessage());
        }
        Recetas.recargar(s.getServer());
        LOGGER.info("{} cambió la receta {}", s.getTextName(), id);
        return ok(s, "Receta " + id + " guardada y aplicada.");
    }

    static int desactivar(CommandSourceStack s, Identifier id) {
        if (Recetas.original(s.getServer(), id) == null && !Recetas.tieneCambio(s.getServer(), id))
            return error(s, "No existe la receta " + id + ".");
        try {
            Recetas.desactivar(s.getServer(), id);
        } catch (Exception e) {
            LOGGER.error("No se pudo desactivar la receta {}", id, e);
            return error(s, "No se pudo desactivar: " + e.getMessage());
        }
        Recetas.recargar(s.getServer());
        LOGGER.info("{} desactivó la receta {}", s.getTextName(), id);
        return ok(s, "Receta " + id + " desactivada. Para volver: /recetas restaurar " + id);
    }

    static int restaurar(CommandSourceStack s, Identifier id) {
        boolean habia;
        try {
            habia = Recetas.restaurar(s.getServer(), id);
        } catch (Exception e) {
            return error(s, "No se pudo restaurar: " + e.getMessage());
        }
        if (!habia) return error(s, id + " no tiene cambios.");
        Recetas.recargar(s.getServer());
        LOGGER.info("{} restauró la receta {}", s.getTextName(), id);
        return ok(s, Recetas.original(s.getServer(), id) == null ? "Receta nueva " + id + " borrada." : "Receta " + id + " restaurada a la original.");
    }

    static boolean existeEnJuego(MinecraftServer s, Identifier id) {
        return s.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, id)).isPresent();
    }

    private static int ok(CommandSourceStack s, String texto) {
        s.sendSuccess(() -> Component.literal(texto).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int error(CommandSourceStack s, String texto) {
        s.sendFailure(Component.literal(texto));
        return 0;
    }
}
