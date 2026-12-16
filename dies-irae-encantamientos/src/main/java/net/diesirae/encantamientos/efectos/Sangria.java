package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.diesirae.encantamientos.mixin.EntityInvulnerableAccessor;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Sangria (lanza, I-III): cada golpe cuerpo a cuerpo con la lanza deja una marca de sangrado en el objetivo.
 * Al llegar a 3 marcas explotan: dano extra (4 por nivel) a nombre del atacante, y las marcas vuelven a 0.
 * Las marcas se pierden si pasan unos segundos sin otro golpe.
 */
public final class Sangria {
    private Sangria() {}

    private record Marcas(int cantidad, int ticksRestantes) {}

    private static final Map<LivingEntity, Marcas> MARCADOS = new WeakHashMap<>();
    /** Evita que la propia explosion (que tambien es dano del atacante) cuente como otro golpe. */
    private static boolean explotando;
    private static int reloj;

    private static final BlockParticleOption SANGRE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
            var cfg = DiesIraeEncantamientos.config().sangria;
            if (explotando || !cfg.activado || bloqueado || dano <= 0 || !victima.isAlive()) return;
            if (!(fuente.getDirectEntity() instanceof LivingEntity atacante) || fuente.getEntity() != atacante) return;
            if (cfg.soloContraJugadores && !(victima instanceof Player)) return;
            int nivel = Encantamientos.nivel(atacante, EquipmentSlot.MAINHAND, Encantamientos.SANGRIA);
            if (nivel <= 0 || !(victima.level() instanceof ServerLevel mundo)) return;
            int necesarias = Math.max(1, cfg.marcas);
            Marcas previas = MARCADOS.get(victima);
            int cantidad = (previas == null ? 0 : previas.cantidad()) + 1;
            double alto = victima.getBbHeight();
            if (cantidad < necesarias) {
                MARCADOS.put(victima, new Marcas(cantidad, Math.max(1, cfg.segundosMarcas) * 20));
                mundo.sendParticles(SANGRE, victima.getX(), victima.getY() + alto * 0.6, victima.getZ(), 6 * cantidad, 0.25, alto * 0.2, 0.25, 0.0);
                aviso(atacante, Component.translatable("mensaje.diesirae.sangria_marcas", cantidad).withStyle(ChatFormatting.RED));
                return;
            }
            MARCADOS.remove(victima);
            float extra = (float) (cfg.danoPorNivel * nivel);
            if (extra <= 0) return;
            explotando = true;
            try {
                ((EntityInvulnerableAccessor) victima).diesirae$encSetInvulnerableTime(0);
                victima.hurtServer(mundo, mundo.damageSources().indirectMagic(atacante, atacante), extra);
            } finally {
                explotando = false;
            }
            mundo.sendParticles(SANGRE, victima.getX(), victima.getY() + alto * 0.5, victima.getZ(), 60, 0.35, alto * 0.3, 0.35, 0.15);
            mundo.sendParticles(ParticleTypes.DAMAGE_INDICATOR, victima.getX(), victima.getY() + alto * 0.6, victima.getZ(), 8, 0.3, 0.3, 0.3, 0.1);
            mundo.playSound(null, victima.getX(), victima.getY(), victima.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.6f);
            mundo.playSound(null, victima.getX(), victima.getY(), victima.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.7f);
            aviso(atacante, Component.translatable("mensaje.diesirae.sangria_explota", String.format("%.1f", extra / 2.0) + " ❤")
                .withStyle(ChatFormatting.DARK_RED));
        });
        ServerTickEvents.END_SERVER_TICK.register(Sangria::tick);
    }

    /** Las marcas caducan, y mientras duran gotea un poco de sangre (mas cuantas mas marcas). */
    private static void tick(MinecraftServer server) {
        if (MARCADOS.isEmpty()) return;
        reloj++;
        Iterator<Map.Entry<LivingEntity, Marcas>> it = MARCADOS.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            LivingEntity entidad = e.getKey();
            Marcas m = e.getValue();
            if (!entidad.isAlive() || entidad.isRemoved() || m.ticksRestantes() <= 1) {
                it.remove();
                continue;
            }
            e.setValue(new Marcas(m.cantidad(), m.ticksRestantes() - 1));
            if (reloj % 5 == 0 && entidad.level() instanceof ServerLevel mundo)
                mundo.sendParticles(ParticleTypes.DRIPPING_LAVA, entidad.getX(), entidad.getY() + entidad.getBbHeight() * 0.5, entidad.getZ(),
                    m.cantidad(), 0.2, 0.2, 0.2, 0.0);
        }
    }

    /** Marcas actuales (para la auditoria). */
    public static int marcas(LivingEntity entidad) {
        Marcas m = MARCADOS.get(entidad);
        return m == null ? 0 : m.cantidad();
    }

    private static void aviso(LivingEntity atacante, Component texto) {
        if (atacante instanceof ServerPlayer jugador) jugador.connection.send(new ClientboundSetActionBarTextPacket(texto));
    }
}
