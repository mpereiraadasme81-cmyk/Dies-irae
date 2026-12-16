package net.diesirae.practica;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Lobby del servidor de práctica, pensado para un mundo superplano:
 * plaza circular de piedra con anillos de cuarzo, fuente con pilar de luz en el centro,
 * cuatro pabellones (uno por modo, con su color y una armadura con el kit), cerezos,
 * farolas y un muro con barrera invisible alrededor.
 */
public final class Lobby {
    private Lobby() {}

    public static final int RADIO = 30;
    private static final int ALTO_LIMPIEZA = 24;
    static final String TAG = "diesirae_lobby";

    private static BlockState b(String id, Block porDefecto) {
        return Arena.b(id, porDefecto);
    }

    private static void poner(ServerLevel s, BlockPos.MutableBlockPos p, int x, int y, int z, BlockState st) {
        s.setBlock(p.set(x, y, z), st, Block.UPDATE_CLIENTS);
    }

    /** Construye el lobby con el suelo justo debajo de {@code centro}. Devuelve dónde aparecen los jugadores. */
    public static Vec3 construir(ServerLevel s, BlockPos centro) {
        int cx = centro.getX(), y = centro.getY(), cz = centro.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Random rnd = new Random(cx * 31L + cz);

        BlockState aire = Blocks.AIR.defaultBlockState();
        BlockState base = b("polished_andesite", Blocks.STONE);
        BlockState anillo = b("smooth_quartz", Blocks.QUARTZ_BLOCK);
        BlockState camino = b("stone_bricks", Blocks.STONE);
        BlockState cruce = b("chiseled_stone_bricks", Blocks.STONE);
        BlockState relleno = Blocks.STONE.defaultBlockState();
        BlockState muro = b("stone_bricks", Blocks.STONE);
        BlockState muroTope = b("stone_brick_wall", Blocks.STONE);
        BlockState barrera = Blocks.BARRIER.defaultBlockState();

        // 1) Limpiar, suelo, muro y barrera.
        for (int dx = -RADIO - 2; dx <= RADIO + 2; dx++) {
            for (int dz = -RADIO - 2; dz <= RADIO + 2; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > RADIO + 2) continue;
                int x = cx + dx, z = cz + dz;
                for (int yy = y; yy <= y + ALTO_LIMPIEZA; yy++) poner(s, p, x, yy, z, aire);
                poner(s, p, x, y - 2, z, relleno);
                BlockState suelo;
                boolean ejeX = Math.abs(dz) <= 1, ejeZ = Math.abs(dx) <= 1;
                int anilloN = (int) Math.round(d);
                if ((ejeX || ejeZ) && (anilloN == 8 || anilloN == 16 || anilloN == 24)) suelo = cruce;
                else if (ejeX || ejeZ) suelo = camino;
                else if (anilloN == 8 || anilloN == 16 || anilloN == 24) suelo = anillo;
                else suelo = base;
                poner(s, p, x, y - 1, z, suelo);
                if (d > RADIO && d <= RADIO + 1.5) {
                    poner(s, p, x, y, z, muro);
                    poner(s, p, x, y + 1, z, muroTope);
                    for (int yy = y + 2; yy <= y + 5; yy++) poner(s, p, x, yy, z, barrera);
                }
            }
        }

        // 2) Fuente con pilar de luz en el centro.
        BlockState borde = b("quartz_bricks", Blocks.QUARTZ_BLOCK);
        BlockState agua = Blocks.WATER.defaultBlockState();
        BlockState pilar = b("quartz_pillar", Blocks.QUARTZ_BLOCK);
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int x = cx + dx, z = cz + dz;
                if (d <= 4.2) {
                    poner(s, p, x, y - 2, z, borde);
                    poner(s, p, x, y - 1, z, agua);
                } else if (d <= 5.4) {
                    poner(s, p, x, y, z, borde);
                }
            }
        }
        for (int yy = y - 2; yy <= y + 4; yy++) poner(s, p, cx, yy, cz, pilar);
        poner(s, p, cx, y + 5, cz, Blocks.SEA_LANTERN.defaultBlockState());
        poner(s, p, cx, y + 6, cz, b("end_rod", Blocks.GLOWSTONE));
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            poner(s, p, cx + o[0], y + 3, cz + o[1], b("lantern", Blocks.GLOWSTONE));
        }

        // 3) Farolas alrededor.
        BlockState poste = b("dark_oak_fence", Blocks.OAK_FENCE);
        BlockState farol = b("lantern", Blocks.GLOWSTONE);
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 + Math.PI / 16;
            int x = cx + (int) Math.round(Math.cos(a) * 27), z = cz + (int) Math.round(Math.sin(a) * 27);
            for (int yy = y; yy <= y + 2; yy++) poner(s, p, x, yy, z, poste);
            poner(s, p, x, y + 3, z, farol);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + Math.PI / 8;
            int x = cx + (int) Math.round(Math.cos(a) * 11), z = cz + (int) Math.round(Math.sin(a) * 11);
            poner(s, p, x, y, z, poste);
            poner(s, p, x, y + 1, z, farol);
        }

        // 4) Cerezos en las diagonales.
        for (int[] o : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            int x = cx + o[0] * 15, z = cz + o[1] * 15;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) poner(s, p, x + dx, y - 1, z + dz, Blocks.GRASS_BLOCK.defaultBlockState());
            cerezo(s, new BlockPos(x, y, z), rnd);
            for (int k = 0; k < 4; k++) {
                int fx = x + rnd.nextInt(3) - 1, fz = z + rnd.nextInt(3) - 1;
                if (fx == x && fz == z) continue;
                poner(s, p, fx, y, fz, b(k % 2 == 0 ? "pink_petals" : "short_grass", Blocks.AIR));
            }
        }

        // 5) Pabellones de los modos (norte, este, sur, oeste).
        for (Entity e : s.getEntities((Entity) null, new AABB(cx - RADIO - 2, y - 3, cz - RADIO - 2, cx + RADIO + 3, y + ALTO_LIMPIEZA, cz + RADIO + 3),
            e -> e.entityTags().contains(TAG))) e.discard();
        Modo[] modos = Modo.values();
        String[] colores = {"light_blue_concrete", "orange_concrete", "purple_concrete", "red_concrete"};
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int i = 0; i < 4; i++) {
            int px = cx + dirs[i][0] * 20, pz = cz + dirs[i][1] * 20;
            pabellon(s, p, px, y, pz, b(colores[i], Blocks.QUARTZ_BLOCK), i < modos.length ? modos[i] : null, dirs[i]);
        }

        return new Vec3(cx + 0.5, y, cz + 7.5);
    }

    private static void pabellon(ServerLevel s, BlockPos.MutableBlockPos p, int px, int y, int pz, BlockState color, Modo modo, int[] dir) {
        BlockState pilar = b("quartz_pillar", Blocks.QUARTZ_BLOCK);
        BlockState losa = b("smooth_stone_slab", Blocks.SMOOTH_STONE);
        BlockState techo = b("smooth_stone", Blocks.STONE);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean bordeP = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                poner(s, p, px + dx, y - 1, pz + dz, bordeP ? color : b("polished_diorite", Blocks.QUARTZ_BLOCK));
                poner(s, p, px + dx, y + 5, pz + dz, bordeP ? techo : losa);
            }
        }
        poner(s, p, px, y + 5, pz, Blocks.GLOWSTONE.defaultBlockState());
        for (int[] e : new int[][]{{3, 3}, {3, -3}, {-3, 3}, {-3, -3}}) {
            for (int yy = y; yy <= y + 4; yy++) poner(s, p, px + e[0], yy, pz + e[1], pilar);
            poner(s, p, px + e[0], y + 6, pz + e[1], color);
        }
        // Pedestal con una armadura que lleva el kit del modo.
        poner(s, p, px, y, pz, color);
        ArmorStand soporte = new ArmorStand(s, px + 0.5, y + 1, pz + 0.5);
        float yaw = (float) Math.toDegrees(Math.atan2(dir[0], -dir[1]));
        soporte.snapTo(px + 0.5, y + 1, pz + 0.5, yaw, 0);
        soporte.addTag(TAG);
        soporte.setNoGravity(true);
        soporte.setShowArms(true);
        soporte.setCustomName(Component.literal(modo == null ? "Contra bots" : modo.nombre).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        soporte.setCustomNameVisible(true);
        soporte.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
        soporte.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        soporte.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
        soporte.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
        if (modo == null) {
            soporte.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.ZOMBIE_HEAD));
            soporte.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        } else {
            soporte.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(modo.icono()));
            if (modo.escudo) soporte.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        }
        s.addFreshEntity(soporte);
    }

    private static void cerezo(ServerLevel s, BlockPos base, Random rnd) {
        BlockState tronco = b("cherry_log", Blocks.OAK_LOG);
        BlockState hoja = b("cherry_leaves", Blocks.OAK_LEAVES);
        if (hoja.hasProperty(LeavesBlock.PERSISTENT)) hoja = hoja.setValue(LeavesBlock.PERSISTENT, true);
        int alto = 5;
        for (int dy = 3; dy <= 6; dy++) {
            int r = dy == 6 ? 1 : 3;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r + 1) continue;
                if (r == 3 && dy == 3 && rnd.nextInt(3) == 0) continue;
                s.setBlock(base.offset(dx, dy, dz), hoja, Block.UPDATE_CLIENTS);
            }
        }
        for (int i = 0; i < alto; i++) s.setBlock(base.above(i), tronco, Block.UPDATE_CLIENTS);
    }
}
