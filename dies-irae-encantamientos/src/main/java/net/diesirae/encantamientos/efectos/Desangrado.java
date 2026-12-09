package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Desangrado (counter de Vampirismo): cada golpe deja sangrando al objetivo unos segundos.
 * Mientras sangra, toda su curacion se reduce (incluido Vampirismo, regeneracion y manzanas) y pierde vida poco a poco.
 */
public final class Desangrado {
    private Desangrado() {}

    private record Sangrado(int nivel, int ticksRestantes) {}

    private static final Map<LivingEntity, Sangrado> SANGRANDO = new WeakHashMap<>();
    private static int reloj;

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
            var cfg = DiesIraeEncantamientos.config().desangrado;
            if (!cfg.activado || bloqueado || dano <= 0) return;
            if (!(fuente.getDirectEntity() instanceof LivingEntity atacante) || fuente.getEntity() != atacante) return;
            if (cfg.soloContraJugadores && !(victima instanceof Player)) return;
            int nivel = Encantamientos.nivel(atacante, EquipmentSlot.MAINHAND, Encantamientos.DESANGRADO);
            if (nivel <= 0) return;
            Sangrado previo = SANGRANDO.get(victima);
            SANGRANDO.put(victima, new Sangrado(Math.max(nivel, previo == null ? 0 : previo.nivel()), cfg.segundos * 20));
        });
        ServerTickEvents.END_SERVER_TICK.register(Desangrado::tick);
    }

    private static void tick(MinecraftServer server) {
        if (SANGRANDO.isEmpty()) return;
        var cfg = DiesIraeEncantamientos.config().desangrado;
        reloj++;
        boolean toca = cfg.cadaSegundos > 0 && reloj % (cfg.cadaSegundos * 20) == 0;
        Iterator<Map.Entry<LivingEntity, Sangrado>> it = SANGRANDO.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            LivingEntity entidad = e.getKey();
            Sangrado s = e.getValue();
            if (!entidad.isAlive() || entidad.isRemoved() || s.ticksRestantes() <= 0 || !Encantamientos.activos()) {
                it.remove();
                continue;
            }
            e.setValue(new Sangrado(s.nivel(), s.ticksRestantes() - 1));
            if (!(entidad.level() instanceof ServerLevel nivel)) continue;
            if (reloj % 5 == 0)
                nivel.sendParticles(ParticleTypes.DAMAGE_INDICATOR, entidad.getX(), entidad.getY() + entidad.getBbHeight() * 0.6, entidad.getZ(), 1, 0.25, 0.3, 0.25, 0);
            if (toca && cfg.danoSangrado > 0)
                entidad.hurtServer(nivel, nivel.damageSources().magic(), (float) cfg.danoSangrado);
        }
    }

    /** Llamado desde el mixin de LivingEntity.heal: devuelve la curacion reducida si la entidad esta sangrando. */
    public static float reducirCuracion(LivingEntity entidad, float cantidad) {
        Sangrado s = SANGRANDO.get(entidad);
        if (s == null || s.ticksRestantes() <= 0) return cantidad;
        double factor = 1.0 - DiesIraeEncantamientos.config().desangrado.reduccionCuracionPorNivel * s.nivel();
        return (float) (cantidad * Math.max(0.0, factor));
    }
}
