package net.diesirae.armas.explorador;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;

/** Cliente real en un mundo normal: compara cada busqueda con la de /locate y usa la brujula desde el menu. */
public class PruebaExplorador implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("dies-irae-armas-prueba");
    private static BlockPos primera;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext mundo = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(c -> {
                c.setSeed("20261226");
                c.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            }).create()) {
            mundo.getServer().runCommand("time set noon");
            mundo.getServer().runCommand("difficulty peaceful");
            mundo.getServer().runOnServer(s -> {
                jugador(s).getInventory().setItem(0, new ItemStack(ArmasRegistro.BRUJULA_EXPLORADOR));
                jugador(s).getInventory().setSelectedSlot(0);
            });
            for (var dim : List.of(Level.OVERWORLD, Level.NETHER, Level.END))
                mundo.getServer().runOnServer(s -> comparar(s.getLevel(dim), jugador(s).blockPosition()));
            mundo.getServer().runOnServer(PruebaExplorador::comprobarOtraYBloqueadas);

            // Menu de verdad: clic derecho, elegir la aldea y esperar a que la aguja apunte.
            mundo.getServer().runOnServer(s -> brujula(s).use(jugador(s).level(), jugador(s), InteractionHand.MAIN_HAND));
            ctx.waitForScreen(ContainerScreen.class);
            ctx.waitTicks(5);
            ctx.takeScreenshot("explorador-1-menu");
            pulsar(mundo, "Aldea", 0);
            esperarDestino(ctx, mundo);
            mundo.getServer().runOnServer(s -> {
                ItemStack b = brujula(s);
                primera = destino(b);
                if (b.getDamageValue() != 1) throw new AssertionError("deberia gastar 1 de durabilidad: " + b.getDamageValue());
                if (!jugador(s).getCooldowns().isOnCooldown(b)) throw new AssertionError("falta la espera");
                if (!b.getHoverName().getString().contains("Aldea")) throw new AssertionError("nombre " + b.getHoverName().getString());
                jugador(s).connection.teleport(jugador(s).getX(), jugador(s).getY(), jugador(s).getZ(), haciaDestino(s), 5f);
            });
            ctx.waitTicks(60);
            ctx.takeScreenshot("explorador-2-aldea-de-frente");
            mundo.getServer().runOnServer(s -> jugador(s).connection.teleport(jugador(s).getX(), jugador(s).getY(), jugador(s).getZ(),
                haciaDestino(s) - 90f, 5f));
            ctx.waitTicks(60);
            ctx.takeScreenshot("explorador-3-aldea-a-la-derecha");

            // Clic derecho en el menu: otra aldea distinta.
            mundo.getServer().runOnServer(s -> {
                jugador(s).getCooldowns().removeCooldown(jugador(s).getCooldowns().getCooldownGroup(brujula(s)));
                brujula(s).use(jugador(s).level(), jugador(s), InteractionHand.MAIN_HAND);
            });
            ctx.waitForScreen(ContainerScreen.class);
            pulsar(mundo, "Aldea", 1);
            for (int i = 0; i < 700 && mundo.getServer().computeOnServer(s -> destino(brujula(s)).equals(primera)); i++) ctx.waitTick();
            mundo.getServer().runOnServer(s -> {
                if (destino(brujula(s)).equals(primera)) throw new AssertionError("clic derecho no busca otra aldea");
                // Gastada: no abre el menu, pero no se rompe.
                jugador(s).getCooldowns().removeCooldown(jugador(s).getCooldowns().getCooldownGroup(brujula(s)));
                brujula(s).setDamageValue(30);
                brujula(s).use(jugador(s).level(), jugador(s), InteractionHand.MAIN_HAND);
                if (jugador(s).containerMenu != jugador(s).inventoryMenu) throw new AssertionError("gastada y abre el menu");
                BlockPos p = destino(brujula(s));
                LOG.info("Primera aldea {}, segunda {}", primera, p);
                jugador(s).teleportTo(primera.getX() + 0.5, 140, primera.getZ() + 0.5);
                jugador(s).setNoGravity(true);
            });
            mundo.getServer().runCommand("gamemode spectator @a");
            mundo.getServer().runOnServer(s -> jugador(s).connection.teleport(primera.getX() + 0.5, 130, primera.getZ() + 40.5, 180f, 50f));
            ctx.waitTicks(100);
            mundo.getConnection().waitForChunksRender();
            ctx.takeScreenshot("explorador-4-la-aldea-existe");
        }
        LOG.info("DIESIRAE_PRUEBA_CLIENTE OK");
    }

    private static ServerPlayer jugador(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static ItemStack brujula(MinecraftServer s) {
        return jugador(s).getMainHandItem();
    }

    private static BlockPos destino(ItemStack b) {
        var t = b.get(DataComponents.LODESTONE_TRACKER);
        return t == null ? null : t.target().orElseThrow().pos();
    }

    private static float haciaDestino(MinecraftServer s) {
        BlockPos d = destino(brujula(s));
        return (float) Math.toDegrees(Math.atan2(-(d.getX() - jugador(s).getX()), d.getZ() - jugador(s).getZ()));
    }

    private static void pulsar(TestSingleplayerContext mundo, String nombre, int boton) {
        mundo.getServer().runOnServer(s -> {
            var menu = jugador(s).containerMenu;
            for (int i = 0; i < 27; i++) {
                if (!menu.getSlot(i).getItem().getHoverName().getString().equals(nombre)) continue;
                menu.clicked(i, boton, ContainerInput.PICKUP, jugador(s));
                return;
            }
            throw new AssertionError("no sale en el menu: " + nombre);
        });
    }

    private static void esperarDestino(ClientGameTestContext ctx, TestSingleplayerContext mundo) {
        for (int i = 0; i < 700; i++) {
            if (mundo.getServer().computeOnServer(s -> destino(brujula(s)) != null)) return;
            ctx.waitTick();
        }
        throw new AssertionError("la busqueda no termina");
    }

    /** Cada grupo: la nuestra nunca puede estar mas lejos que la de /locate. */
    private static void comparar(ServerLevel nivel, BlockPos origen) {
        for (GrupoEstructura g : GrupoEstructura.disponibles(nivel)) {
            Busqueda b = new Busqueda(g, nivel, origen, 10000, Set.of());
            long t0 = System.nanoTime();
            int ticks = 1;
            double peor = 0;
            for (boolean fin = false; !fin; ticks++) {
                long t = System.nanoTime();
                fin = b.avanzar(t + 8_000_000);
                peor = Math.max(peor, (System.nanoTime() - t) / 1e6);
                // Lo que haria el servidor entre tick y tick: atender a los hilos de generacion.
                while (!fin && nivel.getChunkSource().pollTask()) { }
            }
            double ms = (System.nanoTime() - t0) / 1e6;
            long t1 = System.nanoTime();
            var locate = nivel.getChunkSource().getGenerator().findNearestMapStructure(nivel,
                HolderSet.direct(List.copyOf(g.estructuras())), origen, 100, false);
            double msLocate = (System.nanoTime() - t1) / 1e6;
            var h = b.resultado();
            double dn = h == null ? -1 : Math.hypot(h.chunk().getMinBlockX() - origen.getX(), h.chunk().getMinBlockZ() - origen.getZ());
            double dl = locate == null ? -1 : Math.hypot(locate.getFirst().getX() - origen.getX(), locate.getFirst().getZ() - origen.getZ());
            LOG.info(String.format("%s | %s: %s a %.0f m, %.0f ms en %d turnos (peor turno %.1f ms) | locate %.0f m, %.0f ms despues",
                nivel.dimension().identifier().getPath(), g.nombre(), h == null ? "nada" : h.pos().toShortString(), dn, ms, ticks, peor, dl, msLocate));
            // 32 de margen: /locate da la esquina del chunk, con un desplazamiento propio de cada estructura.
            if (dl >= 0 && dl < 9900 && (h == null || dn > dl + 32)) throw new AssertionError(g.nombre() + ": peor que /locate");
        }
    }

    private static void comprobarOtraYBloqueadas(MinecraftServer s) {
        int antes = GrupoEstructura.disponibles(s.overworld()).size();
        DiesIraeArmas.config().brujulaExplorador.estructurasBloqueadas.addAll(List.of("village", "minecraft:igloo"));
        int despues = GrupoEstructura.disponibles(s.overworld()).size();
        DiesIraeArmas.config().brujulaExplorador.estructurasBloqueadas.clear();
        if (despues != antes - 2) throw new AssertionError("bloqueadas: " + antes + " -> " + despues);
    }
}
