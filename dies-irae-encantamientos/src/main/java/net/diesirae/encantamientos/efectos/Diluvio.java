package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Diluvio (tridente, de tesoro): Riptide funciona tambien fuera del agua y sin lluvia, con un enfriamiento.
 * En agua o lluvia Riptide va como siempre y no gasta el enfriamiento. El enfriamiento se lleva por separado en
 * cliente y servidor (los dos ven el mismo lanzamiento), asi el cliente no predice un impulso que el servidor niega.
 */
public final class Diluvio {
    private Diluvio() {}

    private static final Map<UUID, Long> USADO_SERVIDOR = new HashMap<>();
    private static final Map<UUID, Long> USADO_CLIENTE = new HashMap<>();

    private static Map<UUID, Long> mapa(Player p) {
        return p.level().isClientSide() ? USADO_CLIENTE : USADO_SERVIDOR;
    }

    private static long recargaTicks() {
        return Math.max(0, DiesIraeEncantamientos.config().diluvio.segundosRecarga) * 20L;
    }

    private static long restante(Player p) {
        Long usado = mapa(p).get(p.getUUID());
        if (usado == null) return 0;
        long r = usado + recargaTicks() - p.level().getGameTime();
        if (r <= 0 || r > recargaTicks()) { mapa(p).remove(p.getUUID()); return 0; } // tambien si cambio el reloj del mundo
        return r;
    }

    private static boolean tiene(Player p, ItemStack tridente) {
        return DiesIraeEncantamientos.config().diluvio.activado
            && Encantamientos.nivel(p.level(), tridente, Encantamientos.DILUVIO) > 0;
    }

    /** Al empezar a cargar el tridente: puede usar Riptide en seco si tiene Diluvio y no esta recargando. */
    public static boolean puedeEmpezar(Player p, ItemStack tridente) {
        if (!tiene(p, tridente)) return false;
        long r = restante(p);
        if (r > 0 && p instanceof ServerPlayer sp) aviso(sp, Component.translatable("mensaje.diesirae.diluvio_recarga",
            (r + 19) / 20).withStyle(ChatFormatting.GRAY));
        return r == 0;
    }

    /** Al soltar el tridente en seco: lanza y empieza el enfriamiento. */
    public static boolean usar(Player p, ItemStack tridente) {
        if (!tiene(p, tridente) || restante(p) > 0) return false;
        mapa(p).put(p.getUUID(), p.level().getGameTime());
        if (p instanceof ServerPlayer sp && recargaTicks() > 0) aviso(sp, Component.translatable("mensaje.diesirae.diluvio_usado",
            recargaTicks() / 20).withStyle(ChatFormatting.AQUA));
        return true;
    }

    private static void aviso(ServerPlayer jugador, Component texto) {
        jugador.connection.send(new ClientboundSetActionBarTextPacket(texto));
    }
}
