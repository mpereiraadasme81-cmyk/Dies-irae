package net.diesirae.encantamientos.mesa;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** La mesa catalogo: un bloque propio, con la misma altura que la mesa vanilla (12 px). La interfaz la abre MesaEncantamientos. */
public class MesaArcanaBlock extends Block {
    public static final MapCodec<MesaArcanaBlock> CODEC = simpleCodec(MesaArcanaBlock::new);
    private static final VoxelShape FORMA = Block.box(0, 0, 0, 16, 12, 16);

    public MesaArcanaBlock(Properties propiedades) {
        super(propiedades);
    }

    @Override
    public MapCodec<MesaArcanaBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState estado, BlockGetter mundo, BlockPos pos, CollisionContext contexto) {
        return FORMA;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState estado) {
        return true;
    }
}
