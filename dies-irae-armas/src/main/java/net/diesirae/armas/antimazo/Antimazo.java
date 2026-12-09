package net.diesirae.armas.antimazo;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potion;

/**
 * Efecto Antimazo (diesirae:antimazo) y sus pociones. Mientras lo tienes, el mazo (y el gancho) no suman su
 * dano extra por caida contra ti:
 *  - modo "bonus": quita la parte "reduccion" del bonus (1.0 = todo); el mazo pega como un arma normal.
 *  - modo "total": el golpe aplastante no hace ningun dano.
 * Es un efecto de verdad: icono en el inventario, la leche lo quita y se pierde al morir.
 * Pociones: slow_falling + vara de breeze = antimazo (3:00), long_slow_falling + vara = antimazo larga (8:00).
 */
public final class Antimazo {
    public static Holder<MobEffect> EFECTO;
    public static Holder<Potion> POCION;
    public static Holder<Potion> POCION_LARGA;

    private Antimazo() {}

    static class EfectoAntimazo extends MobEffect {
        EfectoAntimazo() {
            super(MobEffectCategory.BENEFICIAL, 0x5A6C8C);
        }
    }

    private static ArmasConfig.Antimazo cfg() {
        return DiesIraeArmas.config().antimazo;
    }

    public static void register() {
        EFECTO = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            Identifier.fromNamespaceAndPath(ArmasRegistro.NS, "antimazo"), new EfectoAntimazo());
        POCION = Registry.registerForHolder(BuiltInRegistries.POTION,
            Identifier.fromNamespaceAndPath(ArmasRegistro.NS, "antimazo"), new Potion("antimazo", new MobEffectInstance(EFECTO, 3600)));
        POCION_LARGA = Registry.registerForHolder(BuiltInRegistries.POTION,
            Identifier.fromNamespaceAndPath(ArmasRegistro.NS, "long_antimazo"), new Potion("antimazo", new MobEffectInstance(EFECTO, 9600)));

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (!activoPara(entidad) || !"total".equalsIgnoreCase(cfg().modo)) return true;
            return !fuente.is(DamageTypes.MACE_SMASH);
        });
    }

    private static boolean activoPara(Entity entidad) {
        return cfg().activado && ArmasRegistro.itemsCustomActivos()
            && entidad instanceof LivingEntity vivo && EFECTO != null && vivo.hasEffect(EFECTO);
    }

    /** Lo llama MaceItemMixin con el bonus por caida que el mazo iba a sumar al golpe. */
    public static float reducirBonus(Entity objetivo, float bonus) {
        if (bonus <= 0 || !activoPara(objetivo) || !"bonus".equalsIgnoreCase(cfg().modo)) return bonus;
        double reduccion = Math.max(0.0, Math.min(1.0, cfg().reduccion));
        return (float) (bonus * (1.0 - reduccion));
    }
}
