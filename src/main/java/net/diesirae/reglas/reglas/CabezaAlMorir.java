package net.diesirae.reglas.reglas;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;

/**
 * Al morir un jugador se pone una valla de ladrillo del Nether donde murio, con su cabeza encima.
 * Solo usa bloques libres (aire, agua, hierba...): nunca reemplaza cofres ni bloques solidos, ni pone
 * nada en lava o en el vacio. Si no hay sitio, la cabeza cae al suelo como objeto.
 */
public final class CabezaAlMorir {
    /** Cuantos bloques bajar como maximo si muere en el aire, para apoyar la valla en el suelo. */
    private static final int MAX_CAIDA = 16;

    private CabezaAlMorir() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(CabezaAlMorir::alMorir);
    }

    private static ReglasConfig.CabezaAlMorir cfg() {
        return DiesIraeReglas.config().cabezaAlMorir;
    }

    private static void alMorir(LivingEntity entity, DamageSource source) {
        if (!cfg().activado || !(entity instanceof ServerPlayer player) || player.isSpectator()) return;
        if (cfg().soloPvp && !muertePvp(player, source)) return;

        ServerLevel level = (ServerLevel) player.level();
        BlockPos muerte = player.blockPosition();
        if (muerte.getY() < level.getMinY()) return; // murio en el vacio: no hay donde ponerla

        ItemStack cabeza = new ItemStack(Items.PLAYER_HEAD);
        cabeza.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));

        BlockPos sitio = buscarSitio(level, apoyarEnSuelo(level, muerte));
        if (sitio == null) {
            if (cfg().soltarSiNoHaySitio) Block.popResource(level, muerte, cabeza);
            return;
        }

        level.setBlock(sitio, Blocks.NETHER_BRICK_FENCE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos arriba = sitio.above();
        BlockState estadoCabeza = Blocks.PLAYER_HEAD.defaultBlockState()
            .setValue(SkullBlock.ROTATION, RotationSegment.convertToSegment(player.getYRot()));
        level.setBlock(arriba, estadoCabeza, Block.UPDATE_ALL);
        BlockEntity be = level.getBlockEntity(arriba);
        if (be != null) {
            be.applyComponentsFromItemStack(cabeza);
            be.setChanged();
            level.sendBlockUpdated(arriba, estadoCabeza, estadoCabeza, Block.UPDATE_ALL);
        }
        DiesIraeReglas.LOGGER.info("Cabeza de {} puesta en {} {} {}",
            player.getName().getString(), sitio.getX(), sitio.getY(), sitio.getZ());
    }

    /**
     * Lo mato un jugador, o murio poco despues de que un jugador le pegara (caida, lava, vacio, combat log).
     * getKillCredit es lo que usa vanilla para atribuir la muerte en el chat.
     */
    private static boolean muertePvp(ServerPlayer player, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer asesino && asesino != player) return true;
        if (CombatLog.muertePorCombatLog()) return true;
        return player.getKillCredit() instanceof ServerPlayer asesino && asesino != player;
    }

    /** Si murio en el aire, baja hasta tocar suelo (sin pasar por lava ni salir del mundo). */
    private static BlockPos apoyarEnSuelo(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < MAX_CAIDA && libre(level, pos) && libre(level, pos.below())
                && pos.below().getY() >= level.getMinY(); i++) {
            pos = pos.below();
        }
        return pos;
    }

    /** Busca, de cerca a lejos, dos bloques libres (valla + cabeza), preferiblemente con suelo debajo. */
    private static BlockPos buscarSitio(ServerLevel level, BlockPos centro) {
        int radio = Math.max(0, cfg().radioBusqueda);
        for (int pasada = 0; pasada < 2; pasada++) {
            boolean exigirSuelo = pasada == 0;
            for (int r = 0; r <= radio; r++) {
                for (int dy : new int[] {0, 1, -1, 2, -2}) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue; // solo el anillo
                            BlockPos p = centro.offset(dx, dy, dz);
                            if (valido(level, p, exigirSuelo)) return p;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean valido(ServerLevel level, BlockPos p, boolean exigirSuelo) {
        if (p.getY() < level.getMinY() || p.above().getY() > level.getMaxY()) return false;
        if (!libre(level, p) || !libre(level, p.above())) return false;
        return !exigirSuelo || !libre(level, p.below());
    }

    /** Aire, agua, hierba, nieve fina... pero nunca lava ni bloques con contenido. */
    private static boolean libre(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.canBeReplaced() && !s.hasBlockEntity() && !s.getFluidState().is(FluidTags.LAVA);
    }
}
