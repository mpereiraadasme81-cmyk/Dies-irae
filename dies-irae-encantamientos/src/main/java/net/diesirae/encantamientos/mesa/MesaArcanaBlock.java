package net.diesirae.encantamientos.mesa;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** La mesa catalogo: un bloque propio, con la misma altura que la mesa vanilla (12 px). La interfaz la abre MesaEncantamientos. */
public class MesaArcanaBlock extends Block {
    private static final VoxelShape FORMA = Block.box(0, 0, 0, 16, 12, 16);

    public MesaArcanaBlock(Properties propiedades) {
        super(propiedades);
    }

    @Override
    protected VoxelShape getShape(BlockState estado, BlockGetter mundo, BlockPos pos, CollisionContext contexto) {
        return FORMA;
    }

    @Override
    public void setPlacedBy(Level mundo, BlockPos pos, BlockState estado, LivingEntity quien, ItemStack objeto) {
        super.setPlacedBy(mundo, pos, estado, quien, objeto);
        EstrellaMesa.asegurar(mundo, pos);
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState estado) {
        return true;
    }
}
