package net.diesirae.reglas.pvp;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.clanes.Clanes;
import net.diesirae.reglas.mixin.EntityAccessor;
import net.diesirae.reglas.reglas.CombatLog;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Modo PvP: los jugadores en combate (segun CombatLog) brillan, pero solo los ven brillar los que
 * tambien estan en combate (los demas los ven normales). Cada uno ve en rojo a los enemigos y en verde
 * a su propio clan. Todo es por paquetes: el servidor no cambia el estado
 * real de nadie, y no hace falta mod en el cliente.
 *
 * - El brillo se anade reescribiendo los paquetes de datos de entidad que salen hacia cada cliente
 *   (ver mixin/ServerCommonPacketListenerImplMixin), asi no se pierde al agacharse o correr.
 * - El color sale del equipo del scoreboard: a cada cliente se le mandan equipos falsos
 *   (di_rojo / di_verde) que solo existen en su pantalla. Tambien colorean el nombre.
 */
public final class PvpGlow {
    private static final byte BIT_BRILLO = 0x40; // Entity.FLAG_GLOWING = 6

    private static final Scoreboard FALSO = new Scoreboard();
    private static final PlayerTeam ROJO = equipo("di_rojo", TeamColor.RED);
    private static final PlayerTeam VERDE = equipo("di_verde", TeamColor.GREEN);
    /** Sin color: donde vuelve un jugador al salir de combate si no tiene equipo real. */
    private static final PlayerTeam NEUTRO = equipo("di_neutro", null);

    private record Brillando(int entityId, String nombre) {}

    /** Jugadores que brillan ahora. */
    private static final Map<UUID, Brillando> ACTUAL = new HashMap<>();
    /** Ids de entidad que brillan; se lee al enviar paquetes. */
    private static final Map<Integer, Boolean> POR_ID = new ConcurrentHashMap<>();
    /** Jugadores que ven el brillo (los que estan en combate); se lee al enviar paquetes. */
    private static final java.util.Set<UUID> VEN = ConcurrentHashMap.newKeySet();

    private PvpGlow() {}

    private static PlayerTeam equipo(String nombre, TeamColor color) {
        PlayerTeam t = new PlayerTeam(FALSO, nombre);
        t.setColor(Optional.ofNullable(color));
        return t;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(PvpGlow::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> alEntrar(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ACTUAL.clear();
            POR_ID.clear();
            VEN.clear();
        });
        Clanes.alCambiar(PvpGlow::recolorear);
    }

    private static EntityDataAccessor<Byte> flags() {
        return EntityAccessor.diesirae$sharedFlags();
    }

    // ---- reescritura de paquetes (lo llama el mixin para cada paquete saliente) ----

    /** @param viendo jugador que recibe el paquete (null si aun no esta en el juego). */
    public static Packet<?> reescribir(Packet<?> packet, ServerPlayer viendo) {
        if (POR_ID.isEmpty() || viendo == null || !VEN.contains(viendo.getUUID())) return packet;
        if (packet instanceof ClientboundSetEntityDataPacket datos) return conBrillo(datos);
        if (packet instanceof ClientboundBundlePacket bundle) {
            List<Packet<? super ClientGamePacketListener>> nuevos = new ArrayList<>();
            boolean cambio = false;
            for (Packet<? super ClientGamePacketListener> sub : bundle.subPackets()) {
                Packet<? super ClientGamePacketListener> r = sub;
                if (sub instanceof ClientboundSetEntityDataPacket datos) r = conBrillo(datos);
                cambio |= r != sub;
                nuevos.add(r);
            }
            return cambio ? new ClientboundBundlePacket(nuevos) : packet;
        }
        return packet;
    }

    private static ClientboundSetEntityDataPacket conBrillo(ClientboundSetEntityDataPacket datos) {
        if (!POR_ID.containsKey(datos.id())) return datos;
        int idFlags = flags().id();
        List<SynchedEntityData.DataValue<?>> items = datos.packedItems();
        for (int i = 0; i < items.size(); i++) {
            SynchedEntityData.DataValue<?> v = items.get(i);
            if (v.id() == idFlags && v.value() instanceof Byte b) {
                if ((b & BIT_BRILLO) != 0) return datos;
                List<SynchedEntityData.DataValue<?>> copia = new ArrayList<>(items);
                copia.set(i, SynchedEntityData.DataValue.create(flags(), (byte) (b | BIT_BRILLO)));
                return new ClientboundSetEntityDataPacket(datos.id(), copia);
            }
        }
        return datos;
    }

    // ---- estado ----

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 5 != 0) return;
        boolean activo = DiesIraeReglas.config().pvpGlow.activado;

        Map<UUID, ServerPlayer> enCombate = new HashMap<>();
        if (activo) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.isSpectator() && CombatLog.estaEnCombate(p)) enCombate.put(p.getUUID(), p);
            }
        }

        // Salen de combate (o se desconectaron).
        for (UUID u : new ArrayList<>(ACTUAL.keySet())) {
            ServerPlayer p = enCombate.get(u);
            Brillando b = ACTUAL.get(u);
            if (p != null && p.getId() == b.entityId()) continue;
            ACTUAL.remove(u);
            POR_ID.remove(b.entityId());
            VEN.remove(u);
            quitarColor(server, b.nombre());
            ServerPlayer online = server.getPlayerList().getPlayer(u);
            if (online == null) continue;
            refrescar(server, online);
            // Deja de ver brillar a los demas.
            for (UUID otro : ACTUAL.keySet()) {
                ServerPlayer o = server.getPlayerList().getPlayer(otro);
                if (o == null) continue;
                enviarFlags(online, o);
                enviarEquipoReal(server, online, o.getScoreboardName());
            }
        }

        // Entran en combate.
        for (ServerPlayer p : enCombate.values()) {
            if (ACTUAL.containsKey(p.getUUID())) continue;
            ACTUAL.put(p.getUUID(), new Brillando(p.getId(), p.getScoreboardName()));
            POR_ID.put(p.getId(), Boolean.TRUE);
            VEN.add(p.getUUID());
            // Los que estan en combate (el incluido) lo ven brillar...
            for (UUID u : ACTUAL.keySet()) {
                ServerPlayer viendo = server.getPlayerList().getPlayer(u);
                if (viendo != null) ponerColor(viendo, p.getUUID(), p.getScoreboardName());
            }
            refrescar(server, p);
            // ...y el empieza a ver brillar a los demas que ya estaban en combate.
            for (Map.Entry<UUID, Brillando> e : ACTUAL.entrySet()) {
                if (e.getKey().equals(p.getUUID())) continue;
                ServerPlayer o = server.getPlayerList().getPlayer(e.getKey());
                if (o == null) continue;
                ponerColor(p, e.getKey(), e.getValue().nombre());
                enviarFlags(p, o);
            }
        }
    }

    private static void alEntrar(ServerPlayer viendo) {
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(ROJO, true));
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(VERDE, true));
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(NEUTRO, true));
        // Al entrar no esta en combate: no ve el brillo ni los colores de nadie.
    }

    /** Vuelve a pintar a todos los que brillan (p. ej. cuando alguien entra o sale de un clan). */
    private static void recolorear() {
        if (ACTUAL.isEmpty()) return;
        MinecraftServer server = servidor();
        if (server == null) return;
        for (UUID u : ACTUAL.keySet()) {
            ServerPlayer viendo = server.getPlayerList().getPlayer(u);
            if (viendo == null) continue;
            for (Map.Entry<UUID, Brillando> e : ACTUAL.entrySet()) ponerColor(viendo, e.getKey(), e.getValue().nombre());
        }
    }

    private static MinecraftServer servidor() {
        return CombatLog.servidor();
    }

    private static void ponerColor(ServerPlayer viendo, UUID objetivo, String nombre) {
        PlayerTeam t = Clanes.sonAliados(viendo.getUUID(), objetivo) ? VERDE : ROJO;
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createPlayerPacket(t, nombre, ClientboundSetPlayerTeamPacket.Action.ADD));
    }

    /** Devuelve al jugador a su equipo real (si tiene) o a uno sin color, para todos. */
    private static void quitarColor(MinecraftServer server, String nombre) {
        PlayerTeam real = server.getScoreboard().getPlayersTeam(nombre);
        Packet<?> pkt = ClientboundSetPlayerTeamPacket.createPlayerPacket(real != null ? real : NEUTRO, nombre,
            ClientboundSetPlayerTeamPacket.Action.ADD);
        server.getPlayerList().broadcastAll(pkt);
    }

    /** Reenvia los flags reales del jugador; al salir, el mixin les anade el brillo si toca. */
    private static void refrescar(MinecraftServer server, ServerPlayer p) {
        Byte valor = p.getEntityData().get(flags());
        server.getPlayerList().broadcastAll(new ClientboundSetEntityDataPacket(p.getId(),
            List.of(SynchedEntityData.DataValue.create(flags(), valor))));
    }

    /** Manda a un solo jugador los flags reales de otro; el mixin les anade el brillo si ese jugador lo ve. */
    private static void enviarFlags(ServerPlayer viendo, ServerPlayer objetivo) {
        Byte valor = objetivo.getEntityData().get(flags());
        viendo.connection.send(new ClientboundSetEntityDataPacket(objetivo.getId(),
            List.of(SynchedEntityData.DataValue.create(flags(), valor))));
    }

    /** Devuelve a un jugador, solo en la pantalla de "viendo", a su equipo real (o a uno sin color). */
    private static void enviarEquipoReal(MinecraftServer server, ServerPlayer viendo, String nombre) {
        PlayerTeam real = server.getScoreboard().getPlayersTeam(nombre);
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createPlayerPacket(real != null ? real : NEUTRO, nombre,
            ClientboundSetPlayerTeamPacket.Action.ADD));
    }
}
