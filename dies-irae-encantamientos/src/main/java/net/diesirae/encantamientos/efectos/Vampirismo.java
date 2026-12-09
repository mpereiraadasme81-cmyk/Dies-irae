package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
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
            atacante.heal((float) (dano * cfg.porcentajePorNivel * nivel));
        });
    }
}
