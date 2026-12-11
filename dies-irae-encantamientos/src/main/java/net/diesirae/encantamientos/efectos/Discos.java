package net.diesirae.encantamientos.efectos;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Encantamientos que actuan cuando golpea un proyectil con objeto (el disco del mod de armas):
 * Escarcha, Iman y, de paso, Aspecto igneo (el disco no aplica los efectos de golpe vanilla por si solo).
 * Afilado no necesita nada: el disco ya calcula su dano con los encantamientos.
 */
public final class Discos {
    private Discos() {}

    private record Tiron(LivingEntity victima, Vec3 velocidad) {}

    private static final List<Tiron> TIRONES = new ArrayList<>();

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
            if (bloqueado || dano <= 0) return;
            if (!(fuente.getDirectEntity() instanceof Projectile proyectil) || !(proyectil instanceof ItemSupplier conObjeto)) return;
            if (!(victima.level() instanceof ServerLevel nivel)) return;
            ItemStack objeto = conObjeto.getItem();
            if (objeto.isEmpty()) return;
            Entity lanzador = fuente.getEntity();
            var cfg = DiesIraeEncantamientos.config();

            int escarcha = Encantamientos.nivel(nivel, objeto, Encantamientos.ESCARCHA);
            if (escarcha > 0 && cfg.escarcha.activado) {
                victima.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, cfg.escarcha.segundosPorNivel * 20 * escarcha, escarcha - 1), lanzador);
                nivel.sendParticles(ParticleTypes.SNOWFLAKE, victima.getX(), victima.getY() + victima.getBbHeight() * 0.5, victima.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            }

            int fuego = nivelVanilla(nivel, objeto, Enchantments.FIRE_ASPECT);
            if (fuego > 0) victima.igniteForSeconds(4 * fuego);

            int iman = Encantamientos.nivel(nivel, objeto, Encantamientos.IMAN);
            if (iman > 0 && cfg.iman.activado && lanzador != null && lanzador != victima) {
                Vec3 hacia = lanzador.position().subtract(victima.position());
                if (hacia.lengthSqr() > 1.0e-4) {
                    Vec3 v = hacia.normalize().scale(cfg.iman.fuerzaPorNivel * iman);
                    // Se aplica al final del tick, despues del pequeno empuje que da el propio disco.
                    TIRONES.add(new Tiron(victima, new Vec3(v.x, Math.max(0.25, v.y + 0.25), v.z)));
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (TIRONES.isEmpty()) return;
            for (Tiron t : TIRONES) {
                if (!t.victima().isAlive()) continue;
                t.victima().setDeltaMovement(t.velocidad());
                if (t.victima() instanceof ServerPlayer jugador)
                    jugador.connection.send(new ClientboundSetEntityMotionPacket(jugador));
            }
            TIRONES.clear();
        });
    }

    private static int nivelVanilla(ServerLevel nivel, ItemStack objeto, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> clave) {
        return nivel.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(clave)
            .map(h -> net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(h, objeto)).orElse(0);
    }
}
