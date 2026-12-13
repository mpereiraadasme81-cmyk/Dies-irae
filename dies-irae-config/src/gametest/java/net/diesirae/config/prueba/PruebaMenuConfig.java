package net.diesirae.config.prueba;

import net.diesirae.config.Paquetes;
import net.diesirae.config.cliente.PantallaConfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;

/** Cliente real: abre el menu, cambia valores con el raton y el teclado, guarda y mira que el servidor los tiene. */
public class PruebaMenuConfig implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("dies-irae-config-prueba");
    private static final int CLIC_IZQ = 0;
    private static final int TECLA_A = 65;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1280, 720);

        // 1) Mundo local (servidor integrado), como prueba Martin.
        // En creativo el mundo nuevo tiene los trucos activados: el jugador es admin (no hay /op en local).
        try (TestSingleplayerContext mundo = ctx.worldBuilder()
                .adjustSettings(c -> c.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
            mundo.getConnection().waitForChunksRender();
            abrirMenu(ctx);
            ctx.takeScreenshot("config-1-menu");

            pulsar(ctx, "Armas y tótems", 0);
            pulsar(ctx, "▶ Gancho", 0);
            ctx.takeScreenshot("config-2-gancho");
            pulsar(ctx, "Sí", 0); // gancho.activado -> No
            escribir(ctx, "Alcance", "45");
            ctx.takeScreenshot("config-3-editado");
            pulsar(ctx, "Guardar y aplicar", 0);
            esperarGuardado(ctx);
            ctx.takeScreenshot("config-4-guardado");

            Object alcance = mundo.getServer().computeOnServer(s -> leer("net.diesirae.armas.DiesIraeArmas", "gancho", "alcance"));
            Object activado = mundo.getServer().computeOnServer(s -> leer("net.diesirae.armas.DiesIraeArmas", "gancho", "activado"));
            if (((Number) alcance).doubleValue() != 45.0 || !Boolean.FALSE.equals(activado))
                throw new AssertionError("el mundo local no aplico el cambio: alcance=" + alcance + " activado=" + activado);
            LOG.info("PRUEBA MUNDO LOCAL OK");
            ctx.setScreen(() -> null);
        }

        // 2) Servidor dedicado: el cliente edita, el servidor guarda y recarga.
        try (TestDedicatedServerContext servidor = ctx.worldBuilder().createServer();
             TestDedicatedServerConnection con = servidor.connect()) {
            con.waitForChunksRender();
            servidor.runCommand("op Player0");
            ctx.waitTicks(20);
            abrirMenu(ctx);
            pulsar(ctx, "Reglas y AFK", 0);
            pulsar(ctx, "▶ Afk", 0);
            escribir(ctx, "Segundos preparacion", "9");
            pulsar(ctx, "Guardar y aplicar", 0);
            esperarGuardado(ctx);
            ctx.takeScreenshot("config-5-servidor");
            Object seg = servidor.computeOnServer(s -> leer("net.diesirae.reglas.DiesIraeReglas", "afk", "segundosPreparacion"));
            if (((Number) seg).intValue() != 9) throw new AssertionError("el servidor no aplico el cambio: " + seg);
            LOG.info("PRUEBA SERVIDOR DEDICADO OK");
            ctx.setScreen(() -> null);
        }
        LOG.info("DIESIRAE_PRUEBA_CLIENTE OK");
    }

    private static void abrirMenu(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> ClientPlayNetworking.send(Paquetes.PedirMenu.INSTANCIA));
        ctx.waitForScreen(PantallaConfig.class);
        ctx.waitTicks(5);
    }

    private static void esperarGuardado(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> mc.gui.screen() instanceof PantallaConfig p && !p.mensaje().startsWith("Guardando"), 200);
        String msg = ctx.computeOnClient(mc -> ((PantallaConfig) mc.gui.screen()).mensaje());
        LOG.info("Mensaje tras guardar: {}", msg);
        if (!msg.startsWith("Guardado")) throw new AssertionError("no se guardo: " + msg);
    }

    /** Clic de raton de verdad en el boton n-esimo con ese texto. */
    private static void pulsar(ClientGameTestContext ctx, String texto, int n) {
        double[] pos = ctx.computeOnClient(mc -> centro(mc, buscar(mc, Button.class, texto, n)));
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.getInput().pressMouse(CLIC_IZQ);
        ctx.waitTicks(3);
    }

    private static void escribir(ClientGameTestContext ctx, String etiqueta, String valor) {
        double[] pos = ctx.computeOnClient(mc -> centro(mc, buscar(mc, EditBox.class, etiqueta, 0)));
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.getInput().pressMouse(CLIC_IZQ);
        ctx.getInput().holdControl();
        ctx.getInput().pressKey(TECLA_A);
        ctx.getInput().releaseControl();
        ctx.getInput().typeChars(valor);
        ctx.waitTicks(3);
    }

    private static <T extends AbstractWidget> T buscar(Minecraft mc, Class<T> tipo, String texto, int n) {
        if (!(mc.gui.screen() instanceof PantallaConfig p)) throw new AssertionError("el menu no esta abierto");
        int i = 0;
        for (var w : p.children()) {
            if (tipo.isInstance(w) && ((AbstractWidget) w).getMessage().getString().equals(texto) && i++ == n) return tipo.cast(w);
        }
        StringBuilder hay = new StringBuilder();
        for (var w : p.children()) if (w instanceof AbstractWidget a) hay.append(" [").append(a.getMessage().getString()).append(']');
        throw new AssertionError("no encuentro \"" + texto + "\" en el menu; hay:" + hay);
    }

    private static double[] centro(Minecraft mc, AbstractWidget w) {
        double escala = (double) mc.getWindow().getWidth() / mc.getWindow().getGuiScaledWidth();
        return new double[] {(w.getX() + w.getWidth() / 2.0) * escala, (w.getY() + w.getHeight() / 2.0) * escala};
    }

    private static Object leer(String clase, String seccion, String campo) {
        try {
            return leerConReflexion(clase, seccion, campo);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object leerConReflexion(String clase, String seccion, String campo) throws ReflectiveOperationException {
        Field f = Class.forName(clase).getDeclaredField("config");
        f.setAccessible(true);
        Object cfg = f.get(null);
        Object sec = cfg.getClass().getField(seccion).get(cfg);
        return sec.getClass().getField(campo).get(sec);
    }
}
