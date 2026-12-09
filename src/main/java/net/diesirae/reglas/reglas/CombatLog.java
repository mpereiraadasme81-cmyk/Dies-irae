package net.diesirae.reglas.reglas;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Anti combat log: si un jugador recibe o hace dano PvP queda "en combate" durante
 * combatLog.segundosEnCombate. Si se desconecta en ese tiempo, muere (suelta su inventario)
 * y se avisa a todo el servidor.
 */
public final class CombatLog {
    /** UUID del jugador -> tick del servidor en que deja de estar en combate. */
    private static final Map<UUID, Long> EN_COMBATE = new HashMap<>();
    private static boolean servidorParando = false;
    /** true mientras se mata a alguien por combat log (para que esa muerte cuente como PvP). */
    private static boolean castigandoCombatLog = false;

    public static boolean muertePorCombatLog() {
        return castigandoCombatLog;
    }
    private static MinecraftServer servidor;

    private CombatLog() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(CombatLog::alRecibirDano);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> EN_COMBATE.remove(entity.getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> alDesconectar(handler.player, server));
        ServerTickEvents.END_SERVER_TICK.register(CombatLog::tick);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            servidorParando = false;
            servidor = server;
            EN_COMBATE.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> servidor = null);
        // Al apagar el servidor todos se desconectan: eso no cuenta como combat log.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> servidorParando = true);
    }

    private static ReglasConfig.CombatLog cfg() {
        return DiesIraeReglas.config().combatLog;
    }

    public static MinecraftServer servidor() {
        return servidor;
    }

    public static boolean estaEnCombate(ServerPlayer player) {
        Long fin = EN_COMBATE.get(player.getUUID());
        return fin != null && fin > player.level().getServer().getTickCount();
    }

    private static void alRecibirDano(LivingEntity entity, DamageSource source, float baseDamage, float damage, boolean blocked) {
        if (!cfg().activado || !(entity instanceof ServerPlayer victima)) return;
        // getEntity() devuelve al dueno en flechas, tridentes, perlas, etc.
        if (!(source.getEntity() instanceof ServerPlayer atacante) || atacante == victima) return;
        if (victima.isCreative() || victima.isSpectator() || atacante.isCreative() || atacante.isSpectator()) return;

        long fin = victima.level().getServer().getTickCount() + cfg().segundosEnCombate * 20L;
        marcar(victima, fin);
        marcar(atacante, fin);
    }

    private static void marcar(ServerPlayer player, long fin) {
        Long anterior = EN_COMBATE.put(player.getUUID(), fin);
        if (anterior == null && cfg().avisarAlEntrar) {
            player.sendSystemMessage(Component.literal("Estás en combate. Si te desconectas, mueres.")
                .withStyle(ChatFormatting.RED));
        }
    }

    private static void tick(MinecraftServer server) {
        if (EN_COMBATE.isEmpty()) return;
        long ahora = server.getTickCount();
        boolean mostrar = ahora % 10 == 0; // actualizar la barra de accion cada medio segundo
        Iterator<Map.Entry<UUID, Long>> it = EN_COMBATE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            long restante = e.getValue() - ahora;
            if (p == null) {
                it.remove();
            } else if (restante <= 0) {
                it.remove();
                p.sendSystemMessage(Component.literal("Ya no estás en combate.").withStyle(ChatFormatting.GREEN), true);
            } else if (mostrar && cfg().mostrarCuentaAtras) {
                long seg = (restante + 19) / 20;
                p.sendSystemMessage(Component.literal("⚔ En combate: " + seg + " s").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    private static void alDesconectar(ServerPlayer player, MinecraftServer server) {
        if (servidorParando || !cfg().activado || !estaEnCombate(player)) {
            EN_COMBATE.remove(player.getUUID());
            return;
        }
        EN_COMBATE.remove(player.getUUID());
        DiesIraeReglas.LOGGER.info("{} se desconecto en combate", player.getName().getString());

        // genericKill ignora invulnerabilidad y totems: muere seguro y suelta el inventario.
        castigandoCombatLog = true;
        try {
            player.kill((ServerLevel) player.level());
        } finally {
            castigandoCombatLog = false;
        }

        if (cfg().anunciar) {
            server.getPlayerList().broadcastSystemMessage(
                Component.literal(player.getName().getString() + " se desconectó en combate y murió.")
                    .withStyle(ChatFormatting.DARK_RED), false);
        }
    }
}
