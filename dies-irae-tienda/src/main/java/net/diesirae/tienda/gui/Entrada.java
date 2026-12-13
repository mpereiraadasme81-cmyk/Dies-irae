package net.diesirae.tienda.gui;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Para escribir un texto (nombre de categoria, titulo...): se cierra el menu y el siguiente mensaje de chat es la respuesta. */
public final class Entrada {
    private static final Map<UUID, Consumer<String>> PENDIENTES = new HashMap<>();

    private Entrada() {}

    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((mensaje, jugador, tipo) -> {
            Consumer<String> c = PENDIENTES.remove(jugador.getUUID());
            if (c == null) return true;
            String texto = mensaje.signedContent().trim();
            var server = jugador.level().getServer();
            Runnable r = () -> {
                if (texto.equalsIgnoreCase("cancelar")) {
                    jugador.sendSystemMessage(Component.literal("Cancelado.").withStyle(ChatFormatting.GRAY));
                    c.accept(null);
                } else {
                    c.accept(texto);
                }
            };
            if (server != null) server.execute(r); else r.run();
            return false; // no se manda al chat
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PENDIENTES.remove(handler.player.getUUID()));
    }

    /** Pide un texto por el chat. El callback recibe null si escribe "cancelar". */
    public static void pedir(ServerPlayer p, String pregunta, Consumer<String> respuesta) {
        p.closeContainer();
        net.diesirae.tienda.red.RedTienda.cerrar(p);
        PENDIENTES.put(p.getUUID(), respuesta);
        p.sendSystemMessage(Component.literal(pregunta).withStyle(ChatFormatting.GOLD)
            .append(Component.literal(" (escríbelo en el chat, o \"cancelar\")").withStyle(ChatFormatting.GRAY)));
    }
}
