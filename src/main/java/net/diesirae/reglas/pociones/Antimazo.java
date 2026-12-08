package net.diesirae.reglas.pociones;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Pocion Antimazo: mientras dura, el mazo no suma su dano extra por caida (ni Densidad) contra quien la bebio.
 *  - modo "bonus": quita la parte "reduccion" del bonus (1.0 = todo); el mazo pega como un arma normal.
 *  - modo "total": el golpe aplastante no hace ningun dano.
 * El tiempo restante se ve en una barra de jefe. Como las pociones vanilla, se pierde al morir o al beber leche,
 * y el tiempo no corre mientras el jugador esta desconectado.
 */
public final class Antimazo {
    /** Ticks que le quedan a cada jugador. */
    private static final Map<UUID, Integer> RESTANTE = new HashMap<>();
    private static final Map<UUID, Integer> TOTAL = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> BARRAS = new HashMap<>();

    private Antimazo() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            ReglasConfig.Antimazo cfg = DiesIraeReglas.config().antimazo;
            if (!cfg.activado || !"total".equalsIgnoreCase(cfg.modo)) return true;
            return !(fuente.is(DamageTypes.MACE_SMASH) && activo(entidad));
        });
        ServerTickEvents.END_SERVER_TICK.register(Antimazo::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> {
            if (entidad instanceof ServerPlayer jugador) quitar(jugador);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerBossEvent barra = BARRAS.get(handler.player.getUUID());
            if (barra != null) barra.addPlayer(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerBossEvent barra = BARRAS.get(handler.player.getUUID());
            if (barra != null) barra.removePlayer(handler.player);
        });
    }

    public static boolean activo(Entity entidad) {
        return RESTANTE.containsKey(entidad.getUUID());
    }

    public static void activar(ServerPlayer jugador, int segundos) {
        UUID id = jugador.getUUID();
        int ticks = Math.max(1, segundos) * 20;
        // Como las pociones vanilla: si ya la tienes, se queda la duracion mas larga.
        if (RESTANTE.getOrDefault(id, 0) >= ticks) return;
        RESTANTE.put(id, ticks);
        TOTAL.put(id, ticks);
        ServerBossEvent barra = BARRAS.computeIfAbsent(id, u -> new ServerBossEvent(
            UUID.randomUUID(), texto(ticks), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS));
        barra.setProgress(1f);
        barra.setName(texto(ticks));
        barra.addPlayer(jugador);
    }

    public static void quitar(ServerPlayer jugador) {
        UUID id = jugador.getUUID();
        RESTANTE.remove(id);
        TOTAL.remove(id);
        ServerBossEvent barra = BARRAS.remove(id);
        if (barra != null) barra.removeAllPlayers();
    }

    private static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Integer>> it = RESTANTE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            ServerPlayer jugador = server.getPlayerList().getPlayer(e.getKey());
            if (jugador == null) continue; // desconectado: el tiempo no corre
            int quedan = e.getValue() - 1;
            if (quedan <= 0) {
                it.remove();
                TOTAL.remove(e.getKey());
                ServerBossEvent barra = BARRAS.remove(e.getKey());
                if (barra != null) barra.removeAllPlayers();
                continue;
            }
            e.setValue(quedan);
            if (quedan % 20 == 0) {
                ServerBossEvent barra = BARRAS.get(e.getKey());
                if (barra != null) {
                    barra.setName(texto(quedan));
                    barra.setProgress(quedan / (float) TOTAL.getOrDefault(e.getKey(), quedan));
                }
            }
        }
    }

    private static Component texto(int ticks) {
        int s = (ticks + 19) / 20;
        return Component.literal(String.format("Antimazo %d:%02d", s / 60, s % 60));
    }

    /** Lo llama MaceItemMixin con el bonus por caida que el mazo iba a sumar al golpe. */
    public static float reducirBonus(Entity objetivo, float bonus) {
        if (bonus <= 0 || !activo(objetivo)) return bonus;
        ReglasConfig.Antimazo cfg = DiesIraeReglas.config().antimazo;
        if (!cfg.activado || !"bonus".equalsIgnoreCase(cfg.modo)) return bonus;
        double reduccion = Math.max(0.0, Math.min(1.0, cfg.reduccion));
        return (float) (bonus * (1.0 - reduccion));
    }
}
