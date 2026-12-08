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
 * Modo PvP: los jugadores en combate (segun CombatLog) brillan. Cada jugador ve en rojo a los
 * enemigos y en verde a su propio clan. Todo es por paquetes: el servidor no cambia el estado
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
        });
        Clanes.alCambiar(PvpGlow::recolorear);
    }

    private static EntityDataAccessor<Byte> flags() {
        return EntityAccessor.diesirae$sharedFlags();
    }

    // ---- reescritura de paquetes (lo llama el mixin para cada paquete saliente) ----

    public static Packet<?> reescribir(Packet<?> packet) {
        if (POR_ID.isEmpty()) return packet;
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
            quitarColor(server, b.nombre());
            ServerPlayer online = server.getPlayerList().getPlayer(u);
            if (online != null) refrescar(server, online);
        }

        // Entran en combate.
        for (ServerPlayer p : enCombate.values()) {
            if (ACTUAL.containsKey(p.getUUID())) continue;
            ACTUAL.put(p.getUUID(), new Brillando(p.getId(), p.getScoreboardName()));
            POR_ID.put(p.getId(), Boolean.TRUE);
            for (ServerPlayer viendo : server.getPlayerList().getPlayers()) ponerColor(viendo, p.getUUID(), p.getScoreboardName());
            refrescar(server, p);
        }
    }

    private static void alEntrar(ServerPlayer viendo) {
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(ROJO, true));
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(VERDE, true));
        viendo.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(NEUTRO, true));
        for (Map.Entry<UUID, Brillando> e : ACTUAL.entrySet()) ponerColor(viendo, e.getKey(), e.getValue().nombre());
    }

    /** Vuelve a pintar a todos los que brillan (p. ej. cuando alguien entra o sale de un clan). */
    private static void recolorear() {
        if (ACTUAL.isEmpty()) return;
        MinecraftServer server = servidor();
        if (server == null) return;
        for (ServerPlayer viendo : server.getPlayerList().getPlayers()) {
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
}
