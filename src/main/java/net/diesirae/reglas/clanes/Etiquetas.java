package net.diesirae.reglas.clanes;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.pvp.PvpGlow;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Lo que cada jugador ve en el nombre de los demas (encima de la cabeza y en el tabulador):
 * la etiqueta del clan delante ("[Clan] Nombre") y, en modo PvP, el color rojo/verde.
 *
 * Todo va por paquetes: a cada cliente se le mandan equipos de scoreboard falsos que solo existen en su
 * pantalla (uno por clan y color), asi cada uno puede ver un color distinto. El chat lo pone
 * PlayerDisplayNameMixin (el nombre del que habla se calcula en el servidor).
 */
public final class Etiquetas {
    public enum Color { NINGUNO, ROJO, VERDE }

    private static final Scoreboard FALSO = new Scoreboard();
    private static final Map<String, PlayerTeam> EQUIPOS = new HashMap<>();
    /** Equipos que ya se mandaron a cada cliente. */
    private static final Map<UUID, Set<String>> CREADOS = new HashMap<>();
    /** Equipos que el cliente ya tiene pero con datos viejos (hay que mandarlos otra vez como "modificar"). */
    private static final Map<UUID, Set<String>> VIEJOS = new HashMap<>();

    private Etiquetas() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            CREADOS.remove(handler.player.getUUID());
            VIEJOS.remove(handler.player.getUUID());
            actualizarVisor(server, handler.player);
            actualizarObjetivo(server, handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CREADOS.remove(handler.player.getUUID());
            VIEJOS.remove(handler.player.getUUID());
        });
        Clanes.alCambiar(Etiquetas::actualizarTodo);
    }

    /** "[Clan] " para poner delante del nombre, o null si no tiene clan (o la etiqueta esta desactivada). */
    public static Component prefijo(UUID jugador) {
        if (!DiesIraeReglas.config().clanes.mostrarEtiqueta) return null;
        Clanes.Clan c = Clanes.clanDe(jugador);
        if (c == null) return null;
        return Component.literal("[").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(c.nombre).withStyle(ChatFormatting.GOLD))
            .append(Component.literal("] ").withStyle(ChatFormatting.GRAY));
    }

    private static PlayerTeam equipo(UUID objetivo, Color color) {
        Clanes.Clan c = DiesIraeReglas.config().clanes.mostrarEtiqueta ? Clanes.clanDe(objetivo) : null;
        String nombre = "di_" + (c == null ? "" : c.nombre.toLowerCase(Locale.ROOT)) + "_" + color.name().charAt(0);
        return EQUIPOS.computeIfAbsent(nombre, n -> {
            PlayerTeam t = new PlayerTeam(FALSO, n);
            Component p = prefijo(objetivo);
            if (p != null) t.setPlayerPrefix(p);
            t.setColor(Optional.ofNullable(switch (color) {
                case ROJO -> TeamColor.RED;
                case VERDE -> TeamColor.GREEN;
                case NINGUNO -> null;
            }));
            return t;
        });
    }

    /** Vuelve a mandar a "viendo" como tiene que ver el nombre de "objetivo". */
    public static void actualizar(ServerPlayer viendo, ServerPlayer objetivo) {
        PlayerTeam t = equipo(objetivo.getUUID(), PvpGlow.colorPara(viendo, objetivo));
        Set<String> creados = CREADOS.computeIfAbsent(viendo.getUUID(), u -> new HashSet<>());
        if (creados.add(t.getName())) {
            viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(t, true));
        } else {
            Set<String> viejos = VIEJOS.get(viendo.getUUID());
            if (viejos != null && viejos.remove(t.getName()))
                viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(t, false));
        }
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createPlayerPacket(t, objetivo.getScoreboardName(),
            ClientboundSetPlayerTeamPacket.Action.ADD));
    }

    /** Todos vuelven a ver bien el nombre de "objetivo". */
    public static void actualizarObjetivo(MinecraftServer server, ServerPlayer objetivo) {
        for (ServerPlayer viendo : server.getPlayerList().getPlayers()) actualizar(viendo, objetivo);
    }

    /** "viendo" vuelve a ver bien el nombre de todos. */
    public static void actualizarVisor(MinecraftServer server, ServerPlayer viendo) {
        for (ServerPlayer objetivo : server.getPlayerList().getPlayers()) actualizar(viendo, objetivo);
    }

    public static void actualizarTodo() {
        EQUIPOS.clear(); // el prefijo de un clan puede haber cambiado (disuelto, recreado...)
        for (Map.Entry<UUID, Set<String>> e : CREADOS.entrySet()) VIEJOS.put(e.getKey(), new HashSet<>(e.getValue()));
        MinecraftServer server = net.diesirae.reglas.reglas.CombatLog.servidor();
        if (server == null) return;
        for (ServerPlayer viendo : server.getPlayerList().getPlayers()) actualizarVisor(server, viendo);
    }
}
