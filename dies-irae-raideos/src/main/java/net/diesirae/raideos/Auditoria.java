package net.diesirae.raideos;

import net.diesirae.raideos.registro.Autor;
import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.Registro;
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
    private static UUID mio;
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

                for (int i = 0; i < 3; i++) Explosivos.explotar(l, Vec3.atCenterOf(PIEDRA), PIEDRA, Explosivos.Tipo.C4, null);
                ok(l.getBlockState(PIEDRA).is(Blocks.STONE_BRICKS), "la piedra aguanta 3 C4 (" + VidaBloques.vidaActual(l, PIEDRA, VidaBloques.Tier.PIEDRA) + "/1500)");
                Explosivos.explotar(l, Vec3.atCenterOf(PIEDRA), PIEDRA, Explosivos.Tipo.C4, null);
                ok(l.getBlockState(PIEDRA).isAir(), "el 4o C4 rompe la piedra");
                Explosivos.explotar(l, Vec3.atCenterOf(OBSIDIANA), OBSIDIANA, Explosivos.Tipo.COHETE, null);
                ok(l.getBlockState(OBSIDIANA).is(Blocks.OBSIDIAN) && VidaBloques.vidaActual(l, OBSIDIANA, VidaBloques.Tier.BLINDADO) == 4800,
                    "cohete quita 200 a la obsidiana");

                l.explode(null, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, 3f, Level.ExplosionInteraction.MOB);
                ok(l.getBlockState(MADERA).is(Blocks.OAK_PLANKS), "explosion de creeper no rompe la base");
                l.explode(null, MADERA_FUERA.getX() + 0.5, MADERA_FUERA.getY() + 1.0, MADERA_FUERA.getZ() + 0.5, 3f, Level.ExplosionInteraction.MOB);
                ok(l.getBlockState(MADERA_FUERA).isAir(), "fuera de la base la explosion si rompe");

                PrimedTnt tnt = new PrimedTnt(l, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, null);
                l.explode(tnt, MADERA.getX() + 0.5, MADERA.getY() + 1.0, MADERA.getZ() + 0.5, 4f, Level.ExplosionInteraction.TNT);
                int vm = VidaBloques.vidaActual(l, MADERA, VidaBloques.Tier.MADERA);
                ok(l.getBlockState(MADERA).is(Blocks.OAK_PLANKS) && vm < 350 && vm >= 320, "TNT solo quita vida (" + vm + "/350)");

                base.ultimoConectado = System.currentTimeMillis() - 20 * 60_000L;
                ok(base.protegidoOffline(), "proteccion offline activa tras 20 min");
                Explosivos.explotar(l, Vec3.atCenterOf(HIERRO), HIERRO, Explosivos.Tipo.COHETE, null);
                ok(VidaBloques.vidaActual(l, HIERRO, VidaBloques.Tier.METAL) == 2980, "offline: cohete hace 10% (2980/3000)");
                base.ultimoConectado = System.currentTimeMillis();

                UUID yo = UUID.randomUUID();
                Explosivos.plantar(l, yo, Explosivos.Tipo.C4, HIERRO2, Direction.UP, RaideosRegistro.C4.getDefaultInstance());
                ok(Explosivos.cargasActivas() == 1 && Explosivos.c4Armados(yo) == 1, "C4 plantado y armado");
                ok(Explosivos.detonar(l, UUID.randomUUID(), Vec3.atCenterOf(HIERRO2)) == 0, "el mando de otro no detona mi C4");
                ok(Explosivos.detonar(l, yo, Vec3.atCenterOf(HIERRO2).add(100, 0, 0)) == 0, "fuera de alcance el mando no detona");
                mio = yo;
            }
            if (tick == 60) {
                ok(Explosivos.cargasActivas() == 1, "el C4 sigue armado sin apretar el mando");
                ok(Explosivos.detonar(l, mio, Vec3.atCenterOf(HIERRO2).add(10, 0, 0)) == 1, "el mando detona mi C4");
            }
            if (tick == 90) {
                ok(Explosivos.cargasActivas() == 0, "el C4 exploto");
                int v = VidaBloques.vidaActual(l, HIERRO2, VidaBloques.Tier.METAL);
                ok(l.getBlockState(HIERRO2).is(Blocks.IRON_BLOCK) && v == 2600, "C4 detonado quita 400 al hierro (" + v + "/3000)");
                ok(l.getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class, new net.minecraft.world.phys.AABB(HIERRO2).inflate(2)).isEmpty(),
                    "la carga visible desaparece");
                for (int i = 0; i < 8; i++) Explosivos.explotar(l, Vec3.atCenterOf(NUCLEO), NUCLEO, Explosivos.Tipo.C4, null);
                ok(l.getBlockState(NUCLEO).isAir() && Nucleos.todos().isEmpty(), "8 C4 destruyen el nucleo y la base queda libre");
                registro(l);
                DiesIraeRaideos.LOGGER.info("DIESIRAE_AUDIT OK (raideos)");
                Runtime.getRuntime().halt(0);
            }
        } catch (Throwable t) {
            DiesIraeRaideos.LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    /** Registro de propiedad: agrupar, no perder raideos al llenarse, mover entre clanes y guardar/leer del disco. */
    private static void registro(ServerLevel l) {
        String id = Registro.idJugador(base.dueno);
        ok(Registro.entradas(id).stream().anyMatch(e -> e.tipo == Entrada.Tipo.NUCLEO_DESTRUIDO), "registro: nucleo destruido apuntado");
        ok(Registro.entradas(id).stream().anyMatch(e -> e.tipo == Entrada.Tipo.DESTRUIDO && e.actor == null && "block.minecraft.stone_bricks".equals(e.objeto)),
            "registro: ladrillo destruido por una explosion sin autor");
        Autor otro = new Autor(UUID.randomUUID(), "Otro"), yo = new Autor(base.dueno, "Prueba");
        Nucleos.Nucleo b2 = Nucleos.crear(l, NUCLEO, base.dueno, "Prueba");
        Explosivos.explotar(l, Vec3.atCenterOf(MADERA), MADERA, Explosivos.Tipo.C4, null, otro);
        ok(Registro.entradas(id).stream().anyMatch(e -> e.tipo == Entrada.Tipo.DESTRUIDO && "Otro".equals(e.actor)), "registro: autor desconectado");
        for (int i = 0; i < 3000; i++) Registro.enBase(Entrada.Tipo.COLOCADO, b2, l, NUCLEO, yo, "bloque." + i);
        int max = DiesIraeRaideos.config().registro.maxEntradas;
        ok(Registro.entradas(id).size() == max, "registro: tope de " + max + " lineas");
        ok(Registro.entradas(id).stream().anyMatch(e -> e.tipo == Entrada.Tipo.NUCLEO_DESTRUIDO), "registro: construir mucho no borra el raideo");
        for (int i = 0; i < 64; i++) Registro.enBase(Entrada.Tipo.COLOCADO, b2, l, NUCLEO, yo, "bloque.igual");
        ok(Registro.entradas(id).get(max - 1).n == 64, "registro: 64 iguales en una linea");
        int enMemoria = Registro.entradas(id).size();
        Registro.parar();
        Registro.cargar(l.getServer());
        ok(Registro.entradas(id).size() == enMemoria && Registro.entradas(id).get(max - 1).n == 64, "registro: se guarda y se lee del disco");
        Object mover = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:registro_mover");
        @SuppressWarnings("unchecked") var f = (java.util.function.BiConsumer<String, String>) mover;
        f.accept(id, Registro.idClan("x"));
        ok(Registro.entradas(id).isEmpty() && Registro.entradas(Registro.idClan("x")).size() == enMemoria, "registro: pasa al clan al fundarlo");
        Nucleos.quitar(b2);
    }

    static void empezar() {
        tick = 0;
    }
}
