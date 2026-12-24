package net.diesirae.episodios;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Aplica las reglas del episodio actual: PvP, hardcore, objetos custom y (con los mixins) Nether/End. */
public final class Reglas {
    /** Fase que corre antes que la de los demas mods, para cancelar el uso de un objeto custom antes de que actue. */
    private static final Identifier ANTES = Identifier.fromNamespaceAndPath("diesirae", "episodios");
    /** Para no repetir el mismo aviso cada tick: UUID -> tick del servidor del ultimo aviso. */
    private static final Map<UUID, Long> ULTIMO_AVISO = new HashMap<>();

    private Reglas() {}

    public static void register() {
        // PvP: cancela el dano de jugador a jugador (cuerpo a cuerpo, flechas, tridentes, TNT encendida por otro...).
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (Episodios.pvp() || !(entidad instanceof ServerPlayer victima)) return true;
            if (!(fuente.getEntity() instanceof ServerPlayer atacante) || atacante == victima) return true;
            avisar(atacante, "El PvP está desactivado en este episodio.");
            return false;
        });

        // Hardcore: quien muere en un episodio hardcore se queda de espectador.
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> {
            if (!(entidad instanceof ServerPlayer p) || !Episodios.hardcore()) return;
            if (p.isCreative() || p.isSpectator()) return;
            Episodios.estado().muertos.put(p.getUUID().toString(), p.getScoreboardName());
            Episodios.guardar();
            MinecraftServer server = Episodios.servidor();
            if (server != null) {
                server.getPlayerList().broadcastSystemMessage(Component.literal("☠ " + p.getScoreboardName()
                    + " ha caído y queda fuera de la partida.").withStyle(ChatFormatting.DARK_RED), false);
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((viejo, nuevo, vivo) -> aplicarMuerte(nuevo));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> aplicarMuerte(handler.player));

        // Objetos custom: no se pueden usar (clic derecho) ni pegar con ellos.
        UseItemCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(ANTES, (jugador, nivel, mano) -> {
            if (nivel.isClientSide() || Episodios.itemsCustom()) return InteractionResult.PASS;
            if (!Episodios.esItemCustom(jugador.getItemInHand(mano))) return InteractionResult.PASS;
            avisar(jugador, "Los objetos custom están desactivados en este episodio.");
            return InteractionResult.FAIL;
        });
        AttackEntityCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(ANTES, (jugador, nivel, mano, objetivo, golpe) -> {
            if (nivel.isClientSide() || Episodios.itemsCustom()) return InteractionResult.PASS;
            if (!Episodios.esItemCustom(jugador.getMainHandItem())) return InteractionResult.PASS;
            avisar(jugador, "Los objetos custom están desactivados en este episodio.");
            return InteractionResult.FAIL;
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ULTIMO_AVISO.remove(handler.player.getUUID()));
    }

    /** Si el jugador murio en hardcore y no ha sido revivido, lo pone en espectador. */
    private static void aplicarMuerte(ServerPlayer p) {
        if (Episodios.estado().revividos.remove(p.getUUID().toString())) {
            Episodios.guardar();
            if (p.isSpectator()) devolver(p);
        }
        if (!Episodios.estado().muertos.containsKey(p.getUUID().toString()) || p.isSpectator()) return;
        p.setGameMode(GameType.SPECTATOR);
        p.sendSystemMessage(Component.literal("Moriste en un episodio hardcore: ahora eres espectador.")
            .withStyle(ChatFormatting.DARK_RED));
    }

    /** Lo llaman los mixins de portales. true = se puede viajar a esa dimension. */
    public static boolean puedeViajar(Entity entidad, boolean alEnd) {
        boolean abierto = alEnd ? Episodios.endAbierto() : Episodios.netherAbierto();
        if (abierto) return true;
        if (entidad instanceof ServerPlayer p) {
            avisar(p, (alEnd ? "El End" : "El Nether") + " está cerrado en este episodio.");
        }
        return false;
    }

    static void alCambiarEpisodio(MinecraftServer server) {
        ULTIMO_AVISO.clear();
    }

    private static void avisar(Player jugador, String texto) {
        if (!(jugador instanceof ServerPlayer p)) return;
        long ahora = p.level().getServer().getTickCount();
        Long ultimo = ULTIMO_AVISO.get(p.getUUID());
        if (ultimo != null && ahora - ultimo < 40) return;
        ULTIMO_AVISO.put(p.getUUID(), ahora);
        p.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.RED), true);
    }

    /** /episodio revivir: lo saca de la lista de muertos y, si esta conectado, lo devuelve a supervivencia. */
    public static boolean revivir(MinecraftServer server, String nombre) {
        String clave = null;
        for (Map.Entry<String, String> e : Episodios.estado().muertos.entrySet()) {
            if (e.getValue().equalsIgnoreCase(nombre)) clave = e.getKey();
        }
        if (clave == null) return false;
        Episodios.estado().muertos.remove(clave);
        Episodios.guardar();
        ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(clave));
        if (p == null) {
            Episodios.estado().revividos.add(clave);
            Episodios.guardar();
        } else if (p.isSpectator()) {
            devolver(p);
        }
        return true;
    }

    private static void devolver(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL);
        p.sendSystemMessage(Component.literal("Has sido revivido.").withStyle(ChatFormatting.GREEN));
    }
}
