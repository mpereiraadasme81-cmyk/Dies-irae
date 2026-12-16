package net.diesirae.encantamientos.jabalina;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.Encantamientos;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;

/**
 * Jabalina (lanza): shift + clic derecho lanza la lanza como un tridente. Sin shift la lanza carga como siempre.
 * La lanza vuelve sola a la mano a los pocos segundos (config jabalina.segundosVuelta).
 */
public final class Jabalina {
    private Jabalina() {}

    public static final ResourceKey<EntityType<?>> ID =
        ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("diesirae", "jabalina"));
    public static EntityType<JabalinaEntity> TIPO;

    public static void register() {
        TIPO = Registry.register(BuiltInRegistries.ENTITY_TYPE, ID,
            EntityType.Builder.<JabalinaEntity>of(JabalinaEntity::new, MobCategory.MISC)
                .sized(0.5f, 0.5f)
                .noSave()
                .noSummon()
                .clientTrackingRange(8)
                .updateInterval(1)
                .build(ID));

        // Corre en cliente y servidor: el cliente solo corta la carga de la lanza; el servidor la lanza.
        UseItemCallback.EVENT.register((jugador, mundo, mano) -> {
            if (!DiesIraeEncantamientos.config().jabalina.activado || !jugador.isShiftKeyDown() || jugador.isSpectator())
                return InteractionResult.PASS;
            ItemStack lanza = jugador.getItemInHand(mano);
            if (lanza.isEmpty() || Encantamientos.nivel(mundo, lanza, Encantamientos.JABALINA) <= 0) return InteractionResult.PASS;
            if (mundo instanceof ServerLevel servidor) {
                boolean creativo = jugador.getAbilities().instabuild;
                JabalinaEntity lanzada = new JabalinaEntity(servidor, jugador, lanza.copy(), mano, creativo);
                servidor.addFreshEntity(lanzada);
                if (!creativo) jugador.setItemInHand(mano, ItemStack.EMPTY);
                servidor.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.0f, 0.8f);
                jugador.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(lanza.getItem()));
            }
            return InteractionResult.SUCCESS;
        });

        // Shift + clic izquierdo (al aire, a un bloque o a una entidad): teletransporte a la lanza lanzada.
        // El clic al aire llega por el paquete "punch" (mixin TeletransporteJabalinaMixin).
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((jugador, mundo, mano, pos, cara) ->
            jugador instanceof net.minecraft.server.level.ServerPlayer sp && intentarTeletransporte(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((jugador, mundo, mano, entidad, golpe) ->
            jugador instanceof net.minecraft.server.level.ServerPlayer sp && intentarTeletransporte(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    /** true si el jugador (agachado) tenia una lanza lanzada y se teletransporto a ella. */
    public static boolean intentarTeletransporte(net.minecraft.server.level.ServerPlayer jugador) {
        var cfg = DiesIraeEncantamientos.config().jabalina;
        if (!cfg.activado || !cfg.teletransporte || !jugador.isShiftKeyDown() || jugador.isSpectator() || !jugador.isAlive()) return false;
        JabalinaEntity lanza = JabalinaEntity.activa(jugador);
        if (lanza == null || net.diesirae.encantamientos.efectos.Ancla.bloqueaTeleport(jugador)) return false;
        return lanza.teletransportar(jugador);
    }
}
