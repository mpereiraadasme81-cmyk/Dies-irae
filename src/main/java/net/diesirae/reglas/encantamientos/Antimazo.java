package net.diesirae.reglas.encantamientos;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Antimazo I-III (pechera): protege contra el golpe aplastante del mazo.
 *  - modo "bonus": quita el dano extra por caida (incluida Densidad); el mazo pega como un arma normal.
 *    Cada nivel quita reduccionPorNivel del bonus (por defecto un tercio: el nivel III lo anula).
 *  - modo "total": el golpe aplastante no hace ningun dano.
 */
public final class Antimazo {
    private Antimazo() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            ReglasConfig.Antimazo cfg = DiesIraeReglas.config().antimazo;
            if (!cfg.activado || !"total".equalsIgnoreCase(cfg.modo)) return true;
            if (!fuente.is(DamageTypes.MACE_SMASH)) return true;
            return Encantamientos.nivel(entidad, Encantamientos.ANTIMAZO) <= 0;
        });
    }

    /** Lo llama MaceItemMixin con el bonus por caida que el mazo iba a sumar al golpe. */
    public static float reducirBonus(Entity objetivo, float bonus) {
        if (bonus <= 0 || !(objetivo instanceof LivingEntity vivo)) return bonus;
        ReglasConfig.Antimazo cfg = DiesIraeReglas.config().antimazo;
        if (!cfg.activado || !"bonus".equalsIgnoreCase(cfg.modo)) return bonus;
        int nivel = Encantamientos.nivel(vivo, Encantamientos.ANTIMAZO);
        if (nivel <= 0) return bonus;
        double reduccion = Math.min(1.0, nivel * cfg.reduccionPorNivel);
        return (float) (bonus * (1.0 - reduccion));
    }
}
