package net.diesirae.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * Menu in-game para editar la config de todos los mods Dies Irae.
 * /diesirae (o la tecla del menu) abre el menu. Solo admins (nivel de permisos 2, como /gamemode).
 * Al guardar: se comprueba el JSON, se hace copia .bak del archivo, se escribe y se recarga el mod en caliente.
 */
public class DiesIraeConfig implements ModInitializer {
    public static final String MOD_ID = "dies-irae-config";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final PermissionProviderCheck<CommandSourceStack> ADMIN =
        Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private static JsonObject ayuda;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Paquetes.PedirMenu.TYPE, Paquetes.PedirMenu.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Paquetes.Guardar.TYPE, Paquetes.Guardar.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Paquetes.Menu.TYPE, Paquetes.Menu.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Paquetes.PedirMenu.TYPE, (p, ctx) -> abrir(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(Paquetes.Guardar.TYPE, (p, ctx) -> guardar(ctx.player(), p.datos()));

        CommandRegistrationCallback.EVENT.register((d, registryAccess, environment) ->
            d.register(Commands.literal("diesirae").requires(ADMIN).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayer();
                if (p == null) {
                    ctx.getSource().sendFailure(Component.literal("El menú solo se puede abrir desde el juego."));
                    return 0;
                }
                if (!ServerPlayNetworking.canSend(p, Paquetes.Menu.TYPE)) {
                    ctx.getSource().sendFailure(Component.literal(
                        "Necesitas el mod Dies Irae - Configuración instalado en tu cliente para ver el menú."));
                    return 0;
                }
                abrir(p);
                return 1;
            })));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Configuración: {} mods editables", ModConfigurable.instalados().size());
            if (System.getenv("DIESIRAE_AUDIT_CONFIG") != null) Auditoria.auditarYSalir(server);
        });
    }

    public static boolean esAdmin(ServerPlayer p) {
        return ADMIN.test(p.createCommandSourceStack());
    }

    static void abrir(ServerPlayer p) {
        if (!esAdmin(p)) {
            p.sendSystemMessage(Component.literal("Solo los admins pueden cambiar la configuración.").withStyle(ChatFormatting.RED));
            return;
        }
        ServerPlayNetworking.send(p, new Paquetes.Menu(Archivos.comprimir(menu(null, true, null))));
    }

    /** Todo lo que necesita la pantalla. */
    static JsonObject menu(String guardado, boolean ok, String mensaje) {
        JsonObject res = new JsonObject();
        JsonArray entradas = new JsonArray();
        for (ModConfigurable m : ModConfigurable.instalados()) {
            Path ruta = m.ruta();
            if (!Files.exists(ruta)) continue;
            try {
                JsonObject e = new JsonObject();
                e.addProperty("id", m.id());
                e.addProperty("nombre", m.nombre());
                e.addProperty("nota", m.nota());
                JsonArray mapas = new JsonArray();
                m.mapas().forEach(mapas::add);
                e.add("mapas", mapas);
                JsonObject ay = ayuda().getAsJsonObject(m.archivo());
                e.add("ayuda", ay == null ? new JsonObject() : ay);
                e.add("json", m.visible(Archivos.leer(ruta)));
                entradas.add(e);
            } catch (Exception ex) {
                LOGGER.error("No se pudo leer {}", ruta, ex);
            }
        }
        res.add("entradas", entradas);
        if (guardado != null) res.addProperty("guardado", guardado);
        res.addProperty("ok", ok);
        if (mensaje != null) res.addProperty("mensaje", mensaje);
        return res;
    }

    static void guardar(ServerPlayer p, byte[] datos) {
        if (!esAdmin(p)) {
            p.sendSystemMessage(Component.literal("Solo los admins pueden cambiar la configuración.").withStyle(ChatFormatting.RED));
            return;
        }
        String id = null;
        String error;
        try {
            JsonObject pedido = Archivos.descomprimir(datos);
            id = pedido.get("id").getAsString();
            error = aplicarCambios(id, pedido.getAsJsonObject("json"));
        } catch (Exception e) {
            error = "Datos no válidos: " + e.getMessage();
        }
        ModConfigurable m = id == null ? null : ModConfigurable.buscar(id);
        String nombre = m == null ? String.valueOf(id) : m.nombre();
        if (error == null) {
            LOGGER.info("{} cambió la config de {}", p.getName().getString(), nombre);
            p.level().getServer().getPlayerList().getPlayers().stream()
                .filter(o -> o != p && esAdmin(o))
                .forEach(o -> o.sendSystemMessage(Component.literal(
                    "[Dies Irae] " + p.getName().getString() + " cambió la config de " + nombre + ".").withStyle(ChatFormatting.GRAY)));
        }
        String mensaje = error == null ? "Guardado y aplicado: " + nombre : "No se guardó " + nombre + ": " + error;
        ServerPlayNetworking.send(p, new Paquetes.Menu(Archivos.comprimir(menu(id, error == null, mensaje))));
    }

    /**
     * Mezcla las claves editadas con el archivo actual (las ocultas se conservan), comprueba, guarda y recarga.
     * Devuelve null si todo fue bien o el motivo del fallo. Si la recarga falla se vuelve al archivo anterior.
     */
    public static String aplicarCambios(String id, JsonObject cambios) {
        ModConfigurable m = ModConfigurable.buscar(id);
        if (m == null) return "el mod \"" + id + "\" no está instalado";
        if (cambios == null) return "faltan los datos";
        Path ruta = m.ruta();
        Path copia = ruta.resolveSibling(m.archivo() + ".bak");
        try {
            JsonObject actual = Files.exists(ruta) ? Archivos.leer(ruta) : new JsonObject();
            JsonObject nuevo = actual.deepCopy();
            for (Map.Entry<String, JsonElement> e : cambios.entrySet()) {
                if (m.ocultar().contains(e.getKey())) continue;
                nuevo.add(e.getKey(), e.getValue());
            }
            try {
                m.validar(nuevo);
            } catch (Exception e) {
                return "algún valor no tiene el tipo correcto (" + raiz(e) + ")";
            }
            if (Files.exists(ruta)) Files.copy(ruta, copia, StandardCopyOption.REPLACE_EXISTING);
            Archivos.escribir(ruta, nuevo);
            try {
                m.aplicar();
            } catch (Exception e) {
                LOGGER.error("Fallo al recargar {}", m.nombre(), e);
                if (Files.exists(copia)) {
                    Files.copy(copia, ruta, StandardCopyOption.REPLACE_EXISTING);
                    try {
                        m.aplicar();
                    } catch (Exception ignorada) {
                        // ya se aviso arriba
                    }
                }
                return "el mod no pudo recargar la config (" + raiz(e) + "); se dejó como estaba";
            }
            return null;
        } catch (Exception e) {
            LOGGER.error("No se pudo guardar {}", ruta, e);
            return raiz(e);
        }
    }

    private static String raiz(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String msg = t.getMessage();
        return msg == null ? t.getClass().getSimpleName() : msg;
    }

    /** Textos de ayuda de cada campo (sacados de los comentarios de cada config). */
    static synchronized JsonObject ayuda() {
        if (ayuda == null) {
            ayuda = new JsonObject();
            try (InputStream in = DiesIraeConfig.class.getResourceAsStream("/diesirae-config/ayuda.json")) {
                if (in != null) ayuda = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                LOGGER.warn("No se pudo leer la ayuda", e);
            }
        }
        return ayuda;
    }

}
