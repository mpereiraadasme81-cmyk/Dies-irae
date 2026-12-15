package net.diesirae.practica;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Arena de práctica: suelo plano de pizarra pulida con luces, borde de piedra negra,
 * pared invisible (barrera) de 12 bloques y una piscina en una esquina para el tridente.
 */
public final class Arena {
    private Arena() {}

    public static final int ALTO = 16;

    /** Construye la arena centrada en {@code centro} (el suelo queda justo debajo). Devuelve los bloques puestos. */
    public static int construir(ServerLevel s, BlockPos centro, int radio) {
        int flags = Block.UPDATE_CLIENTS;
        int y = centro.getY();
        BlockState suelo = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState luz = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState borde = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState barrera = Blocks.BARRIER.defaultBlockState();
        BlockState aire = Blocks.AIR.defaultBlockState();
        BlockState agua = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int puestos = 0;

        // Piscina de 5x5 y 3 de hondo en la esquina noroeste (para Riptide/Diluvio y el Ancla).
        int px0 = centro.getX() - radio + 2, pz0 = centro.getZ() - radio + 2;

        for (int dx = -radio - 1; dx <= radio + 1; dx++) {
            for (int dz = -radio - 1; dz <= radio + 1; dz++) {
                int x = centro.getX() + dx, z = centro.getZ() + dz;
                boolean exterior = Math.abs(dx) == radio + 1 || Math.abs(dz) == radio + 1;
                boolean enPiscina = x >= px0 && x < px0 + 5 && z >= pz0 && z < pz0 + 5;
                boolean bordePiscina = x >= px0 - 1 && x <= px0 + 5 && z >= pz0 - 1 && z <= pz0 + 5;

                // Base sólida debajo del suelo para que no se caiga nada a cuevas.
                s.setBlock(p.set(x, y - 2, z), bordePiscina ? borde : suelo, flags);
                if (enPiscina) {
                    s.setBlock(p.set(x, y - 4, z), borde, flags);
                    s.setBlock(p.set(x, y - 3, z), agua, flags);
                    s.setBlock(p.set(x, y - 2, z), agua, flags);
                    s.setBlock(p.set(x, y - 1, z), agua, flags);
                } else if (bordePiscina) {
                    s.setBlock(p.set(x, y - 4, z), borde, flags);
                    s.setBlock(p.set(x, y - 3, z), borde, flags);
                    s.setBlock(p.set(x, y - 1, z), borde, flags);
                } else {
                    boolean conLuz = (dx % 6 == 0) && (dz % 6 == 0) && !exterior;
                    s.setBlock(p.set(x, y - 1, z), exterior ? borde : conLuz ? luz : suelo, flags);
                }
                puestos += 2;

                for (int dy = 0; dy <= ALTO; dy++) {
                    BlockState b;
                    if (exterior) b = dy == 0 ? borde : barrera;
                    else b = aire;
                    s.setBlock(p.set(x, y + dy, z), b, flags);
                    puestos++;
                }
                // Techo invisible: que nadie se escape con perlas, cargas de viento o el mazo.
                s.setBlock(p.set(x, y + ALTO + 1, z), barrera, flags);
                puestos++;
            }
        }
        return puestos;
    }

    /** Quita todo lo que no sea jugador de la arena (objetos tirados, flechas, perlas, bots que sobren). */
    public static void limpiar(ServerLevel s, BlockPos centro, int radio) {
        net.minecraft.world.phys.AABB caja = new net.minecraft.world.phys.AABB(
            centro.getX() - radio - 2, centro.getY() - 6, centro.getZ() - radio - 2,
            centro.getX() + radio + 3, centro.getY() + ALTO + 3, centro.getZ() + radio + 3);
        for (net.minecraft.world.entity.Entity e : s.getEntities((net.minecraft.world.entity.Entity) null, caja, e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
            e.discard();
        }
    }
}
