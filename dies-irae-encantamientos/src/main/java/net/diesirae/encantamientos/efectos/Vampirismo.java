package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Vampirismo: el atacante se cura un % del dano que hace con el arma encantada. */
public final class Vampirismo {
    private Vampirismo() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
            var cfg = DiesIraeEncantamientos.config().vampirismo;
            if (!cfg.activado || bloqueado || dano <= 0) return;
            // Solo golpes directos (no flechas ni tridentes lanzados).
            if (!(fuente.getDirectEntity() instanceof LivingEntity atacante) || fuente.getEntity() != atacante) return;
            if (cfg.soloContraJugadores && !(victima instanceof Player)) return;
            int nivel = Encantamientos.nivel(atacante, EquipmentSlot.MAINHAND, Encantamientos.VAMPIRISMO);
            if (nivel <= 0) return;
            float antes = atacante.getHealth();
            atacante.heal((float) (dano * cfg.porcentajeCuracion));
            float curado = atacante.getHealth() - antes; // ya descontado el Desangrado, si lo hay
            if (cfg.mostrarIndicador && curado > 0.01f && atacante instanceof ServerPlayer jugador) {
                // Texto encima de la hotbar: "❤ +1.5" en corazones.
                String corazones = String.format(java.util.Locale.ROOT, "%.1f", curado / 2.0f);
                jugador.connection.send(new ClientboundSetActionBarTextPacket(
                    Component.literal("\u2764 +" + corazones).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                        .append(Component.literal("  Vampirismo").withStyle(ChatFormatting.RED))));
                if (jugador.level() instanceof ServerLevel mundo)
                    mundo.sendParticles(jugador, ParticleTypes.HEART, false, false,
                        jugador.getX(), jugador.getY() + jugador.getBbHeight() + 0.3, jugador.getZ(), 1, 0.2, 0.1, 0.2, 0);
            }
        });
    }
}
