package net.diesirae.raideos.prueba;

import com.mojang.authlib.GameProfile;
import net.diesirae.raideos.Explosivos;
import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.RaideosRegistro;
import net.diesirae.raideos.cliente.PantallaRegistro;
import net.diesirae.raideos.cliente.RaideosCliente;
import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.Registro;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Registro de propiedad con un cliente real: se hacen las acciones de verdad y se mira que queda apuntado y como se ve. */
public class PruebaRegistro implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("dies-irae-raideos-prueba");
    private static final UUID PEDRO = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static BlockPos base, ajena;

    private static void ok(boolean c, String msg) {
        if (!c) throw new AssertionError(msg);
        LOG.info("REGISTRO ✓ {}", msg);
    }

    private static Entrada buscar(String id, Entrada.Tipo tipo, String objeto) {
        for (Entrada e : Registro.entradas(id)) if (e.tipo == tipo && (objeto == null || objeto.equals(e.objeto))) return e;
        return null;
    }

    private static void usar(ServerPlayer p, ItemStack st, BlockPos sobre) {
        p.setItemInHand(InteractionHand.MAIN_HAND, st);
        p.gameMode.useItemOn(p, p.level(), p.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(sobre).add(0, 0.5, 0), Direction.UP, sobre, false));
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        FabricLoader.getInstance().getObjectShare().put("dies-irae:clan_de",
            (Function<UUID, String[]>) u -> u.equals(PEDRO) ? new String[]{"prueba-lobos", "Lobos"} : null);
        try (TestSingleplayerContext mundo = ctx.worldBuilder()
                .adjustSettings(c -> c.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL)).create()) {
            mundo.getConnection().waitForChunksRender();
            mundo.getServer().runCommand("time set noon");
            mundo.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                ServerLevel l = (ServerLevel) p.level();
                String yo = Registro.idDe(p.getUUID());
                FakePlayer pedro = FakePlayer.get(l, new GameProfile(PEDRO, "Pedro"));
                Nucleos.todos().clear();
                BlockPos o = p.blockPosition();
                int y = o.getY();
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) l.setBlockAndUpdate(new BlockPos(o.getX() + x, y - 1, o.getZ() + z), Blocks.STONE.defaultBlockState());

                // Mi base
                base = o.offset(2, 0, 0);
                usar(p, new ItemStack(RaideosRegistro.NUCLEO_ITEM), base.below());
                ok(l.getBlockState(base).is(RaideosRegistro.NUCLEO) && buscar(yo, Entrada.Tipo.NUCLEO_PUESTO, null) != null, "poner el nucleo queda apuntado");
                for (int x = -2; x <= 1; x++) usar(p, new ItemStack(Items.STONE_BRICKS), new BlockPos(o.getX() + x, y - 1, o.getZ() - 3));
                Entrada col = buscar(yo, Entrada.Tipo.COLOCADO, "block.minecraft.stone_bricks");
                ok(col != null && col.n == 4 && !col.ajeno, "4 ladrillos en una linea x4");
                p.gameMode.destroyBlock(new BlockPos(o.getX() - 2, y, o.getZ() - 3));
                ok(buscar(yo, Entrada.Tipo.DEMOLIDO, "block.minecraft.stone_bricks") != null, "romper lo mio = demolido");
                p.gameMode.destroyBlock(new BlockPos(o.getX() + 3, y - 1, o.getZ() + 3));
                ok(buscar(yo, Entrada.Tipo.DEMOLIDO, "block.minecraft.stone") == null, "minar piedra en mi base no se apunta");

                // Pedro (clan Lobos) me raidea
                BlockPos muro = new BlockPos(o.getX(), y, o.getZ() - 3);
                pedro.gameMode.destroyBlock(muro);
                ok(!l.getBlockState(muro).isAir() && buscar(yo, Entrada.Tipo.DESTRUIDO, null) == null, "a mano no puede y no se apunta");
                for (int i = 0; i < 4; i++) Explosivos.explotar(l, Vec3.atCenterOf(muro), muro, Explosivos.Tipo.C4, pedro);
                Entrada des = buscar(yo, Entrada.Tipo.DESTRUIDO, "block.minecraft.stone_bricks");
                ok(des != null && des.ajeno && "Pedro".equals(des.actor) && "Lobos".equals(des.clan), "C4 de Pedro (Lobos): destruido");
                ok(buscar(yo, Entrada.Tipo.ATAQUE, null) != null, "aviso de ataque");

                // Animal
                var lobo = EntityTypes.WOLF.create(l, EntitySpawnReason.COMMAND);
                lobo.setPos(o.getX() + 0.5, y, o.getZ() + 2.5);
                l.addFreshEntity(lobo);
                lobo.tame(p);
                lobo.setCustomName(net.minecraft.network.chat.Component.literal("Firulais"));
                ok(buscar(yo, Entrada.Tipo.DOMADO, "entity.minecraft.wolf") != null, "lobo domado");
                lobo.hurtServer(l, l.damageSources().playerAttack(pedro), 1000f);
                Entrada am = buscar(yo, Entrada.Tipo.ANIMAL_MUERTO, null);
                ok(am != null && "Firulais".equals(am.nombre) && "Pedro".equals(am.actor), "Pedro mato a Firulais");
                var vaca = EntityTypes.COW.create(l, EntitySpawnReason.COMMAND);
                l.addFreshEntity(vaca);
                int antes = Registro.entradas(yo).size();
                vaca.hurtServer(l, l.damageSources().playerAttack(pedro), 1000f);
                ok(Registro.entradas(yo).size() == antes, "una vaca sin dueno no se apunta");

                // Base de Pedro lejos: ahora el intruso soy yo
                ajena = o.offset(60, 0, 0);
                l.getChunk(ajena);
                l.setBlockAndUpdate(ajena, RaideosRegistro.NUCLEO.defaultBlockState());
                Nucleos.crear(pedro, ajena);
                BlockPos cofre = ajena.offset(1, 0, 2);
                l.setBlockAndUpdate(cofre, Blocks.CHEST.defaultBlockState());
                ChestBlockEntity c = (ChestBlockEntity) l.getBlockEntity(cofre);
                c.setItem(0, new ItemStack(Items.DIAMOND, 12));
                c.setItem(1, new ItemStack(Items.IRON_INGOT, 30));
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.connection.teleport(ajena.getX() + 0.5, y, ajena.getZ() + 3.5, 180f, 0f);
                p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(cofre), Direction.UP, cofre, false));
                ok(p.containerMenu != p.inventoryMenu, "cofre ajeno abierto");
                p.containerMenu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
                // Coge el hierro, deja la mitad: neto -15
                p.containerMenu.clicked(1, 1, ContainerInput.PICKUP, p);
                c.setItem(5, new ItemStack(Items.DIRT, 64)); // otra cosa (tolva, otro jugador) que no es suya
                p.containerMenu.clicked(27, 0, ContainerInput.PICKUP, p);
                p.closeContainer();
                Entrada mov = buscar("clan-prueba-lobos", Entrada.Tipo.COFRE_MOVIDO, "block.minecraft.chest");
                ok(mov != null && mov.ajeno && mov.cosas.size() == 2, "saqueo en el registro del clan de Pedro");
                ok(mov.cosas.stream().anyMatch(x -> x.k.equals("item.minecraft.diamond") && x.n == -12)
                    && mov.cosas.stream().anyMatch(x -> x.k.equals("item.minecraft.iron_ingot") && x.n == -15), "12 diamantes y 15 hierros, sin la tierra ajena");
                ok(buscar(yo, Entrada.Tipo.COFRE_MOVIDO, null) == null, "y no en el mio");
                p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(cofre), Direction.UP, cofre, false));
                p.closeContainer();
                ok(buscar("clan-prueba-lobos", Entrada.Tipo.COFRE_ABIERTO, null) != null, "abrir sin sacar nada: solo abierto");

                // Destruyo su nucleo y lo que rompo despues a mano sigue saliendo (ruina)
                for (int i = 0; i < 8; i++) Explosivos.explotar(l, Vec3.atCenterOf(ajena), ajena, Explosivos.Tipo.C4, p);
                ok(buscar("clan-prueba-lobos", Entrada.Tipo.NUCLEO_DESTRUIDO, null) != null, "nucleo de Pedro destruido");
                BlockPos resto = ajena.offset(5, 0, 5);
                l.setBlockAndUpdate(resto, Blocks.BRICKS.defaultBlockState());
                p.gameMode.destroyBlock(resto);
                ok(buscar("clan-prueba-lobos", Entrada.Tipo.DESTRUIDO, "block.minecraft.bricks") != null, "saqueo tras caer el nucleo");
                p.connection.teleport(o.getX() + 0.5, y, o.getZ() + 0.5, 180f, 0f);

                // Para la captura: Pedro tambien me saquea (un FakePlayer no abre menus) y los sucesos con horas distintas.
                Entrada robo = new Entrada();
                robo.tipo = Entrada.Tipo.COFRE_MOVIDO;
                robo.t = System.currentTimeMillis();
                robo.reloj = l.getOverworldClockTime();
                robo.actor = "Pedro";
                robo.clan = "Lobos";
                robo.ajeno = true;
                robo.objeto = "block.minecraft.chest";
                robo.dim = "minecraft:overworld";
                robo.x = base.getX();
                robo.y = base.getY();
                robo.z = base.getZ();
                robo.cosas = List.of(new Entrada.Cosa("item.minecraft.diamond", -12), new Entrada.Cosa("item.minecraft.netherite_ingot", -3),
                    new Entrada.Cosa("item.minecraft.golden_apple", -8), new Entrada.Cosa("block.minecraft.dirt", 1));
                Registro.entradas(yo).add(robo);
                int n = Registro.entradas(yo).size();
                for (int i = 0; i < n; i++) {
                    Entrada e = Registro.entradas(yo).get(i);
                    e.t -= (n - 1 - i) * 23 * 60_000L;
                    e.reloj += (i - n + 1) * 1700L + 60_000;
                }
            });
            // Con la tecla K, como un jugador
            ctx.waitTicks(10);
            ctx.getInput().pressKey(o -> RaideosCliente.tecla);
            ctx.waitForScreen(PantallaRegistro.class);
            ctx.runOnClient(mc -> mc.gui.toastManager().clear());
            ctx.getInput().setCursorPos(5, 5);
            ctx.waitTicks(5);
            List<String> textos = ctx.computeOnClient(mc -> ((PantallaRegistro) mc.gui.screen()).textos());
            textos.forEach(t -> LOG.info("LINEA {}", t));
            ok(textos.size() >= 7, "la pantalla muestra " + textos.size() + " lineas");
            ctx.takeScreenshot("registro-1-todo");
            ctx.runOnClient(mc -> ((PantallaRegistro) mc.gui.screen()).elegirPestana(1));
            ctx.waitTicks(2);
            ctx.takeScreenshot("registro-2-raideos");
            // Se actualiza sola estando abierta
            int antes = ctx.computeOnClient(mc -> ((PantallaRegistro) mc.gui.screen()).textos().size());
            mundo.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                ServerLevel l = (ServerLevel) p.level();
                FakePlayer pedro = FakePlayer.get(l, new GameProfile(PEDRO, "Pedro"));
                for (int i = 0; i < 8; i++) Explosivos.explotar(l, Vec3.atCenterOf(base), base, Explosivos.Tipo.C4, pedro);
            });
            ctx.waitTicks(60);
            ok(ctx.computeOnClient(mc -> ((PantallaRegistro) mc.gui.screen()).textos().size()) > antes, "la pantalla abierta se actualiza sola");
            ctx.runOnClient(mc -> ((PantallaRegistro) mc.gui.screen()).elegirPestana(0));
            ctx.waitTicks(2);
            ctx.takeScreenshot("registro-3-nucleo-destruido");
            ctx.getInput().pressKey(o -> RaideosCliente.tecla);
            ctx.waitTicks(5);
            ok(ctx.computeOnClient(mc -> mc.gui.screen() == null), "la misma tecla la cierra");
        } finally {
            FabricLoader.getInstance().getObjectShare().remove("dies-irae:clan_de");
        }
        LOG.info("DIESIRAE_PRUEBA_REGISTRO OK");
    }
}
