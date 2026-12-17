package net.diesirae.raideos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.UUID;

/** Prueba automatica en un servidor real (CI / local): DIESIRAE_AUDIT=1 gradle runServer. */
final class Auditoria {
    private static int tick = -1;
    private static Nucleos.Nucleo base;
    private static final BlockPos NUCLEO = new BlockPos(0, -60, 0);
    private static final BlockPos PIEDRA = new BlockPos(4, -60, 0), OBSIDIANA = new BlockPos(10, -60, 0),
        MADERA = new BlockPos(-8, -60, 0), HIERRO = new BlockPos(0, -60, -8), HIERRO2 = new BlockPos(0, -60, 8),
        MADERA_FUERA = new BlockPos(200, -60, 200);

    private Auditoria() {}

    private static void ok(boolean c, String msg) {
        if (!c) throw new IllegalStateException(msg);
        DiesIraeRaideos.LOGGER.info("AUDIT ✓ {}", msg);
    }

    static void tick(MinecraftServer server) {
        if (tick < 0) return;
        try {
            ServerLevel l = server.overworld();
            tick++;
            if (tick == 1) {
                MixinEnvironment.getCurrentEnvironment().audit();
                for (BlockPos p : new BlockPos[]{NUCLEO, PIEDRA, OBSIDIANA, MADERA, HIERRO, HIERRO2, MADERA_FUERA}) l.getChunk(p);
                l.setBlockAndUpdate(NUCLEO, RaideosRegistro.NUCLEO.defaultBlockState());
                l.setBlockAndUpdate(PIEDRA, Blocks.STONE_BRICKS.defaultBlockState());
                l.setBlockAndUpdate(OBSIDIANA, Blocks.OBSIDIAN.defaultBlockState());
                l.setBlockAndUpdate(MADERA, Blocks.OAK_PLANKS.defaultBlockState());
                l.setBlockAndUpdate(HIERRO, Blocks.IRON_BLOCK.defaultBlockState());
                l.setBlockAndUpdate(HIERRO2, Blocks.IRON_BLOCK.defaultBlockState());
                l.setBlockAndUpdate(MADERA_FUERA, Blocks.OAK_PLANKS.defaultBlockState());
                base = Nucleos.crear(l, NUCLEO, UUID.randomUUID(), "Prueba");
                ok(Nucleos.en(l, PIEDRA) == base && Nucleos.en(l, MADERA_FUERA) == null, "zona protegida");
                ok(VidaBloques.tier(l.getBlockState(PIEDRA)) == VidaBloques.Tier.PIEDRA, "ladrillo = piedra");
                ok(VidaBloques.tier(l.getBlockState(OBSIDIANA)) == VidaBloques.Tier.BLINDADO, "obsidiana = blindado");
                ok(VidaBloques.tier(l.getBlockState(MADERA)) == VidaBloques.Tier.MADERA, "tablones = madera");
                ok(VidaBloques.tier(l.getBlockState(HIERRO)) == VidaBloques.Tier.METAL, "hierro = metal");
                ok(VidaBloques.tier(Blocks.BEDROCK.defaultBlockState()) == null, "bedrock indestructible");

                Explosivos.explotar(l, Vec3.atCenterOf(PIEDRA), PIEDRA, Explosivos.Tipo.C4, null);
                ok(l.getBlockState(PIEDRA).isAir(), "un C4 rompe piedra");
                Explosivos.explotar(l, Vec3.atCenterOf(OBSIDIANA), OBSIDIANA, Explosivos.Tipo.COHETE, null);
                ok(l.getBlockState(OBSIDIANA).is(Blocks.OBSIDIAN) && VidaBloques.vidaActual(l, OBSIDIANA, VidaBloques.Tier.BLINDADO) == 1080,
                    "cohete quita 120 a la obsidiana");

                l.explode(null, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, 3f, Level.ExplosionInteraction.MOB);
                ok(l.getBlockState(MADERA).is(Blocks.OAK_PLANKS), "explosion de creeper no rompe la base");
                l.explode(null, MADERA_FUERA.getX() + 0.5, MADERA_FUERA.getY() + 1.0, MADERA_FUERA.getZ() + 0.5, 3f, Level.ExplosionInteraction.MOB);
                ok(l.getBlockState(MADERA_FUERA).isAir(), "fuera de la base la explosion si rompe");

                PrimedTnt tnt = new PrimedTnt(l, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, null);
                l.explode(tnt, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, 4f, Level.ExplosionInteraction.TNT);
                int vm = VidaBloques.vidaActual(l, MADERA, VidaBloques.Tier.MADERA);
                ok(l.getBlockState(MADERA).is(Blocks.OAK_PLANKS) && vm < 100 && vm >= 70, "TNT solo quita vida (" + vm + "/100)");

                base.ultimoConectado = System.currentTimeMillis() - 20 * 60_000L;
                ok(base.protegidoOffline(), "proteccion offline activa tras 20 min");
                Explosivos.explotar(l, Vec3.atCenterOf(HIERRO), HIERRO, Explosivos.Tipo.COHETE, null);
                ok(VidaBloques.vidaActual(l, HIERRO, VidaBloques.Tier.METAL) == 588, "offline: cohete hace 10% (588/600)");
                base.ultimoConectado = System.currentTimeMillis();

                DiesIraeRaideos.config().segundosC4 = 1;
                Explosivos.plantar(l, UUID.randomUUID(), Explosivos.Tipo.C4, HIERRO2, Direction.UP, RaideosRegistro.C4.getDefaultInstance());
                ok(Explosivos.cargasActivas() == 1, "C4 plantado");
            }
            if (tick == 40) {
                ok(Explosivos.cargasActivas() == 0, "el C4 exploto");
                int v = VidaBloques.vidaActual(l, HIERRO2, VidaBloques.Tier.METAL);
                ok(l.getBlockState(HIERRO2).is(Blocks.IRON_BLOCK) && v == 200, "C4 plantado quita 400 al hierro (" + v + "/600)");
                ok(l.getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class, new net.minecraft.world.phys.AABB(HIERRO2).inflate(2)).isEmpty(),
                    "la carga visible desaparece");
                for (int i = 0; i < 4; i++) Explosivos.explotar(l, Vec3.atCenterOf(NUCLEO), NUCLEO, Explosivos.Tipo.C4, null);
                ok(l.getBlockState(NUCLEO).isAir() && Nucleos.todos().isEmpty(), "4 C4 destruyen el nucleo y la base queda libre");
                DiesIraeRaideos.LOGGER.info("DIESIRAE_AUDIT OK (raideos)");
                Runtime.getRuntime().halt(0);
            }
        } catch (Throwable t) {
            DiesIraeRaideos.LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    static void empezar() {
        tick = 0;
    }
}
