package net.diesirae.raideos.prueba;

import net.diesirae.raideos.DiesIraeRaideos;
import net.diesirae.raideos.Explosivos;
import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.RaideosRegistro;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Cliente real: base con nucleo, muro de ladrillo, C4 y polvora plantados; capturas antes y despues. */
public class PruebaRaideo implements FabricClientGameTest {
    private static BlockPos c4Pos;
    private static final Logger LOG = LoggerFactory.getLogger("dies-irae-raideos-prueba");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext mundo = ctx.worldBuilder()
                .adjustSettings(c -> c.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL)).create()) {
            mundo.getConnection().waitForChunksRender();
            mundo.getServer().runCommand("time set noon");
            mundo.getServer().runCommand("gamerule doDaylightCycle false");
            mundo.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                ServerLevel l = (ServerLevel) p.level();

                BlockPos base = p.blockPosition();
                int y = base.getY();
                // Muro de ladrillo de 7x4 a 5 bloques al norte, nucleo a la izquierda del muro.
                for (int x = -3; x <= 3; x++)
                    for (int dy = 0; dy < 4; dy++)
                        l.setBlockAndUpdate(new BlockPos(base.getX() + x, y + dy, base.getZ() - 5), Blocks.STONE_BRICKS.defaultBlockState());
                BlockPos nucleo = new BlockPos(base.getX() - 2, y, base.getZ() - 3);
                l.setBlockAndUpdate(nucleo, RaideosRegistro.NUCLEO.defaultBlockState());
                l.setBlockAndUpdate(new BlockPos(base.getX() + 2, y, base.getZ() - 4), Blocks.IRON_DOOR.defaultBlockState());
                Nucleos.todos().clear();
                net.diesirae.raideos.Nucleos.crear(p, nucleo);
                p.teleportTo(base.getX() + 0.5, y, base.getZ() + 0.5);
                p.setYRot(180f);
                p.setXRot(5f);
                p.setYHeadRot(180f);
                p.connection.teleport(base.getX() + 0.5, y, base.getZ() + 0.5, 180f, 5f);
                p.getInventory().setItem(0, new ItemStack(RaideosRegistro.NUCLEO_ITEM));
                p.getInventory().setItem(1, new ItemStack(RaideosRegistro.C4, 8));
                p.getInventory().setItem(2, new ItemStack(RaideosRegistro.POLVORA, 16));
                p.getInventory().setItem(3, new ItemStack(RaideosRegistro.COHETE, 16));
                p.getInventory().setItem(4, new ItemStack(RaideosRegistro.MANDO));
                p.getInventory().setSelectedSlot(4);
                DiesIraeRaideos.config().segundosPolvora = 60;
                c4Pos = new BlockPos(base.getX(), y + 1, base.getZ() - 5);
                Explosivos.plantar(p, Explosivos.Tipo.C4, c4Pos, Direction.SOUTH,
                    new ItemStack(RaideosRegistro.C4));
                Explosivos.plantar(p, Explosivos.Tipo.POLVORA, new BlockPos(base.getX() - 2, y + 2, base.getZ() - 5), Direction.SOUTH,
                    new ItemStack(RaideosRegistro.POLVORA));
            });
            ctx.waitTicks(30);
            ctx.takeScreenshot("raideo-1-cargas");
            mundo.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                // 4 C4 seguidos en el mismo bloque: la piedra tiene que romperse justo con el 4o.
                int n = 0;
                for (int i = 0; i < 4; i++) {
                    if (i > 0) Explosivos.plantar(p, Explosivos.Tipo.C4, c4Pos, Direction.SOUTH, new ItemStack(RaideosRegistro.C4));
                }
                n = Explosivos.detonar((ServerLevel) p.level(), p.getUUID(), p.position());
                if (n != 4) throw new AssertionError("el mando deberia detonar 4 C4 y detono " + n);
            });
            ctx.waitTicks(80);
            ctx.takeScreenshot("raideo-2-explosion");
            ctx.setScreen(() -> new InventoryScreen(ctx.computeOnClient(mc -> mc.player)));
            ctx.waitTicks(5);
            ctx.takeScreenshot("raideo-3-inventario");
            ctx.setScreen(() -> null);
        }
        LOG.info("DIESIRAE_PRUEBA_CLIENTE OK");
    }
}
