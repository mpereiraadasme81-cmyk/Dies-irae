package net.diesirae.armas.totem;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Totem vanilla solo contra dano PvE; Totem del Juicio (diesirae:totem_juicio) solo contra dano PvP.
 * La decision se toma en TotemMixin, dentro de LivingEntity.checkTotemDeathProtection.
 */
public final class Totems {
    /** Ultimo tick (gameTime) en que otro jugador le hizo dano a cada jugador. */
    private static final Map<UUID, Long> ULTIMO_GOLPE_PVP = new ConcurrentHashMap<>();

    private Totems() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (entidad instanceof Player && atacanteJugador(entidad, fuente))
                ULTIMO_GOLPE_PVP.put(entidad.getUUID(), entidad.level().getGameTime());
            return true;
        });
    }

    /** true si el atacante (o el dueno del proyectil/TNT) es otro jugador. */
    private static boolean atacanteJugador(LivingEntity victima, DamageSource fuente) {
        Entity atacante = fuente.getEntity();
        return atacante instanceof Player && atacante != victima;
    }

    /** Muerte PvP: la mata otro jugador, o un jugador le pego hace poco (lava, caida, vacio... despues de un golpe). */
    public static boolean esPvp(LivingEntity victima, DamageSource fuente) {
        if (atacanteJugador(victima, fuente)) return true;
        int segundos = DiesIraeArmas.config().totems.segundosCombate;
        if (segundos <= 0 || !(victima instanceof Player)) return false;
        Long ultimo = ULTIMO_GOLPE_PVP.get(victima.getUUID());
        return ultimo != null && victima.level().getGameTime() - ultimo <= segundos * 20L;
    }

    /** Decide si este objeto con proteccion contra la muerte puede salvar a la victima de esta fuente de dano. */
    public static boolean puedeSalvar(LivingEntity victima, ItemStack totem, DamageSource fuente) {
        if (victima.level().isClientSide()) return true;
        if (!DiesIraeArmas.config().totems.activado) return true;
        boolean esJuicio = totem.is(ArmasRegistro.TOTEM_JUICIO);
        // Con los objetos custom bloqueados (episodios 1-2) vuelve el comportamiento vanilla:
        // el totem normal salva de todo y el del juicio no hace nada.
        if (!ArmasRegistro.itemsCustomActivos()) return !esJuicio;
        if (esJuicio) return esPvp(victima, fuente);
        if (totem.is(Items.TOTEM_OF_UNDYING)) return !esPvp(victima, fuente);
        return true;
    }

    public static void olvidar(UUID jugador) {
        ULTIMO_GOLPE_PVP.remove(jugador);
    }
}
