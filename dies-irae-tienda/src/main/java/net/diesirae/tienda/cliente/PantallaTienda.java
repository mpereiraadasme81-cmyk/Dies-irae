package net.diesirae.tienda.cliente;

import net.diesirae.tienda.red.AccionTiendaPayload;
import net.diesirae.tienda.red.DatosTiendaPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla propia de la tienda (maqueta aprobada por Martin, 2026-12-13): pestañas a la izquierda, cuadricula de
 * articulos con sus dos precios al centro, detalle del elegido con botones de pago a la derecha, saldos arriba.
 * Paleta compartida con la mesa de encantamientos.
 */
public class PantallaTienda extends Screen {
    // ---- paleta celeste, la misma que la mesa de encantamientos (Martin, 2026-12-13)
    static final int FONDO = 0xFF0C1822, PANEL = 0xFF12263A, PANEL_SEL = 0xFF1A3850, ROJO = 0xFF1F6E9C, ORO = 0xFF8FDCFF,
        MARRON = 0xFF2C4C66, CREMA = 0xFFE6F4FB, GRIS = 0xFF7F9BAE, ALMAS = 0xFFE04848, ESENCIA = 0xFF4FD1D9,
        MEZCLA = 0xFFC878DC, OSCURO = 0xFF08121A, BLOQUEO = 0xFFE06060, VERDE = 0xFF7FD14F,
        HOVER = 0xFF162E44, BORDE_HOVER = 0xFF5A8AAA, PISTA = 0xFF1A3044;

    private static final int W = 360, H = 230, COLS = 3, FILAS = 4, CARD_W = 60, CARD_H = 41;

    private DatosTiendaPayload datos;
    private int categoria;
    private int seleccion = -1;
    private int scroll;
    private String busqueda = "";
    private EditBox buscador;
    private int x0, y0;

    public PantallaTienda(DatosTiendaPayload datos) {
        super(Component.literal(datos.titulo()));
        this.datos = datos;
        this.categoria = Math.max(0, Math.min(datos.categoriaInicial(), datos.categorias().size() - 1));
    }

    public void actualizar(DatosTiendaPayload nuevos) {
        this.datos = nuevos;
        if (categoria >= nuevos.categorias().size()) categoria = 0;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        buscador = new EditBox(font, x0 + 82, y0 + 29, 184, 10, Component.literal("Buscar"));
        buscador.setBordered(false);
        buscador.setMaxLength(40);
        buscador.setTextColor(CREMA);
        buscador.setHint(Component.literal("Buscar...").withColor(GRIS));
        buscador.setValue(busqueda);
        buscador.setResponder(t -> {
            busqueda = t;
            scroll = 0;
        });
        addRenderableWidget(buscador);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------ datos

    private DatosTiendaPayload.Categoria cat() {
        return datos.categorias().isEmpty() ? null : datos.categorias().get(categoria);
    }

    /** Indices (en la categoria) de los articulos que se ven con la busqueda actual. */
    private List<Integer> visibles() {
        List<Integer> l = new ArrayList<>();
        var c = cat();
        if (c == null) return l;
        String b = busqueda.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < c.articulos().size(); i++) {
            ItemStack s = c.articulos().get(i).objeto();
            if (s.isEmpty()) continue;
            if (!b.isEmpty() && !s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(b)) continue;
            l.add(i);
        }
        return l;
    }

    private DatosTiendaPayload.Articulo elegido() {
        var c = cat();
        if (c == null || seleccion < 0 || seleccion >= c.articulos().size()) return null;
        var a = c.articulos().get(seleccion);
        return a.objeto().isEmpty() ? null : a;
    }

    private String recortar(String s, int ancho) {
        if (font.width(s) <= ancho) return s;
        while (s.length() > 1 && font.width(s + "…") > ancho) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    // ------------------------------------------------------------ dibujo

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0xA0000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        ItemStack tooltip = ItemStack.EMPTY;

        // marco y barra de titulo
        g.fill(x0, y0, x0 + W, y0 + H, FONDO);
        g.outline(x0, y0, W, H, ORO);
        g.fill(x0 + 1, y0 + 1, x0 + W - 1, y0 + 22, ROJO);
        g.fill(x0, y0 + 22, x0 + W, y0 + 23, ORO);
        g.text(font, "☩ " + recortar(datos.titulo().toUpperCase(Locale.ROOT), 150), x0 + 8, y0 + 8, ORO, true);

        // saldos y botones de arriba
        caja(g, x0 + 168, y0 + 5, 58, 13, 0xFF2A1218, ALMAS);
        g.text(font, "☠ " + datos.almas(), x0 + 172, y0 + 8, ALMAS, true);
        caja(g, x0 + 230, y0 + 5, 66, 13, 0xFF0F282D, ESENCIA);
        g.text(font, "✦ " + datos.esencia(), x0 + 234, y0 + 8, ESENCIA, true);
        boton(g, x0 + 300, y0 + 5, 26, 13, "Stats", PANEL, ORO, mx, my);
        boton(g, x0 + 330, y0 + 5, 24, 13, "Top", PANEL, ORO, mx, my);
        if (dentro(mx, my, x0 + 168, y0 + 5, 58, 13))
            g.setTooltipForNextFrame(Component.literal("Almas: se ganan matando jugadores. 1 Alma = " + datos.esenciaPorAlma() + " Esencia"), mx, my);
        if (dentro(mx, my, x0 + 230, y0 + 5, 66, 13))
            g.setTooltipForNextFrame(Component.literal("Esencia: jefes y vender objetos"), mx, my);

        // pestañas
        for (int i = 0; i < Math.min(datos.categorias().size(), 7); i++) {
            var c = datos.categorias().get(i);
            int ty = y0 + 28 + i * 20;
            boolean act = i == categoria;
            boolean hover = dentro(mx, my, x0 + 4, ty, 70, 17);
            caja(g, x0 + 4, ty, 70, 17, act ? ROJO : hover ? PANEL_SEL : PANEL, act ? ORO : MARRON);
            g.item(c.icono(), x0 + 6, ty + 1);
            g.text(font, recortar(c.nombre(), 48), x0 + 24, ty + 5, act ? ORO : CREMA, act);
        }

        // buscador
        caja(g, x0 + 80, y0 + 27, 188, 13, OSCURO, buscador.isFocused() ? ORO : MARRON);

        // cuadricula
        List<Integer> vis = visibles();
        int filasTotales = (vis.size() + COLS - 1) / COLS;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, filasTotales - FILAS)));
        var c = cat();
        for (int n = 0; n < COLS * FILAS; n++) {
            int k = scroll * COLS + n;
            if (k >= vis.size()) break;
            int idx = vis.get(k);
            var a = c.articulos().get(idx);
            int cx = x0 + 80 + (n % COLS) * 63, cy = y0 + 43 + (n / COLS) * 44;
            boolean sel = idx == seleccion;
            boolean hover = dentro(mx, my, cx, cy, CARD_W, CARD_H);
            caja(g, cx, cy, CARD_W, CARD_H, sel ? PANEL_SEL : hover ? HOVER : PANEL, sel ? ORO : hover ? BORDE_HOVER : MARRON);
            g.item(a.objeto(), cx + 22, cy + 3);
            g.itemDecorations(font, a.objeto(), cx + 22, cy + 3);
            String nombre = recortar(a.objeto().getHoverName().getString(), CARD_W - 4);
            g.centeredText(font, nombre, cx + CARD_W / 2, cy + 21, a.bloqueado() ? BLOQUEO : CREMA);
            String precio = c.venta() ? "+" + a.precio() + (a.pagaAlmas() ? " ☠" : " ✦")
                : "☠ " + a.precio() + (datos.mostrarEsencia() ? "  ✦ " + (long) a.precio() * datos.esenciaPorAlma() : "");
            g.centeredText(font, recortar(precio, CARD_W - 2), cx + CARD_W / 2, cy + 30, c.venta() ? VERDE : ORO);
            if (hover) tooltip = a.objeto();
        }
        if (vis.isEmpty()) g.centeredText(font, busqueda.isBlank() ? "Nada por aquí" : "Sin resultados", x0 + 174, y0 + 120, GRIS);

        // barra de desplazamiento
        g.fill(x0 + 270, y0 + 43, x0 + 273, y0 + 216, PISTA);
        if (filasTotales > FILAS) {
            int alto = Math.max(12, 173 * FILAS / filasTotales);
            int y = y0 + 43 + (173 - alto) * scroll / Math.max(1, filasTotales - FILAS);
            g.fill(x0 + 270, y, x0 + 273, y + alto, ORO);
        } else {
            g.fill(x0 + 270, y0 + 43, x0 + 273, y0 + 216, ORO);
        }

        // detalle
        int px = x0 + 278, py = y0 + 27;
        caja(g, px, py, 78, 199, PANEL, ORO);
        var a = elegido();
        if (a == null) {
            g.centeredText(font, "Elige un", px + 39, py + 90, GRIS);
            g.centeredText(font, "artículo", px + 39, py + 100, GRIS);
        } else {
            g.pose().pushMatrix();
            g.pose().translate(px + 23, py + 6);
            g.pose().scale(2f, 2f);
            g.item(a.objeto(), 0, 0);
            g.pose().popMatrix();
            if (dentro(mx, my, px + 23, py + 6, 32, 32)) tooltip = a.objeto();
            int ly = py + 42;
            for (var linea : font.split(a.objeto().getHoverName(), 72)) {
                g.text(font, linea, px + 39 - font.width(linea) / 2, ly, ORO, true);
                ly += 9;
                if (ly > py + 60) break;
            }
            ItemLore lore = a.objeto().get(DataComponents.LORE);
            if (lore != null) {
                ly += 2;
                for (Component l : lore.lines()) {
                    for (var linea : font.split(l, 72)) {
                        if (ly > py + 100) break;
                        g.text(font, linea, px + 4, ly, GRIS, false);
                        ly += 9;
                    }
                }
            }
            if (cat().venta()) detalleVenta(g, a, px, py, mx, my);
            else detalleCompra(g, a, px, py, mx, my);
        }

        super.extractRenderState(g); // el buscador
        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, mx, my);
    }

    private void detalleCompra(GuiGraphicsExtractor g, DatosTiendaPayload.Articulo a, int px, int py, int mx, int my) {
        int k = datos.esenciaPorAlma();
        long esencia = (long) a.precio() * k;
        int y = py + 104;
        g.text(font, "Precio", px + 4, y, CREMA, true);
        g.text(font, "☠ " + a.precio() + " Almas", px + 4, y + 10, ALMAS, false);
        if (datos.mostrarEsencia()) g.text(font, "✦ " + esencia + " Esencia", px + 4, y + 19, ESENCIA, false);
        int deAlmas = Math.min(datos.almas(), a.precio());
        long resto = (long) (a.precio() - deAlmas) * k;
        boolean mezcla = datos.esencia() >= resto;
        if (deAlmas > 0 && deAlmas < a.precio()) g.text(font, recortar("⚖ " + deAlmas + "☠ + " + resto + "✦", 72), px + 4, y + 28, MEZCLA, false);
        if (a.bloqueado()) {
            g.centeredText(font, "Bloqueado en", px + 39, py + 160, BLOQUEO);
            g.centeredText(font, "este episodio", px + 39, py + 170, BLOQUEO);
            return;
        }
        boolean puedeA = datos.almas() >= a.precio(), puedeE = datos.esencia() >= esencia;
        boton(g, px + 4, py + 140, 70, 15, "Pagar con Almas", puedeA ? 0xFF5A1414 : OSCURO, puedeA ? ALMAS : MARRON, mx, my);
        boton(g, px + 4, py + 158, 70, 15, "Pagar con Esencia", puedeE ? 0xFF0F373C : OSCURO, puedeE ? ESENCIA : MARRON, mx, my);
        boton(g, px + 4, py + 176, 70, 15, "Mezclar", mezcla ? 0xFF3C1946 : OSCURO, mezcla ? MEZCLA : MARRON, mx, my);
    }

    private void detalleVenta(GuiGraphicsExtractor g, DatosTiendaPayload.Articulo a, int px, int py, int mx, int my) {
        int y = py + 104;
        int cant = a.objeto().getCount();
        g.text(font, "Te da", px + 4, y, CREMA, true);
        g.text(font, recortar("+" + a.precio() + (a.pagaAlmas() ? " Almas" : " Esencia") + " por " + cant, 72), px + 4, y + 10,
            a.pagaAlmas() ? ALMAS : ESENCIA, false);
        g.text(font, "Tienes: " + a.tienes(), px + 4, y + 20, GRIS, false);
        boolean puede = a.tienes() >= cant;
        boton(g, px + 4, py + 158, 70, 15, recortar("Vender " + cant, 66), puede ? 0xFF1E3016 : OSCURO, puede ? VERDE : MARRON, mx, my);
        boton(g, px + 4, py + 176, 70, 15, "Vender todo", puede ? 0xFF1E3016 : OSCURO, puede ? VERDE : MARRON, mx, my);
    }

    private void caja(GuiGraphicsExtractor g, int x, int y, int w, int h, int relleno, int borde) {
        g.fill(x, y, x + w, y + h, relleno);
        g.outline(x, y, w, h, borde);
    }

    private void boton(GuiGraphicsExtractor g, int x, int y, int w, int h, String texto, int relleno, int borde, int mx, int my) {
        boolean hover = dentro(mx, my, x, y, w, h);
        caja(g, x, y, w, h, hover ? mezclar(relleno, 0xFFFFFFFF, 0.12f) : relleno, hover ? ORO : borde);
        g.centeredText(font, texto, x + w / 2, y + (h - 8) / 2, CREMA);
    }

    private static int mezclar(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | bb;
    }

    private static boolean dentro(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------ entrada

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (dentro(mx, my, x0 + 78, y0 + 41, 198, 180)) {
            scroll -= (int) Math.signum(sy);
            if (scroll < 0) scroll = 0;
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, doble)) return true;
        buscador.setFocused(dentro(mx, my, x0 + 80, y0 + 27, 188, 13));
        if (buscador.isFocused()) return true;

        if (dentro(mx, my, x0 + 300, y0 + 5, 26, 13)) return enviar(AccionTiendaPayload.ESTADISTICAS, 0, 0);
        if (dentro(mx, my, x0 + 330, y0 + 5, 24, 13)) return enviar(AccionTiendaPayload.RANKING, 0, 0);

        for (int i = 0; i < Math.min(datos.categorias().size(), 7); i++) {
            if (dentro(mx, my, x0 + 4, y0 + 28 + i * 20, 70, 17)) {
                if (i != categoria) {
                    categoria = i;
                    seleccion = -1;
                    scroll = 0;
                    click();
                }
                return true;
            }
        }

        List<Integer> vis = visibles();
        for (int n = 0; n < COLS * FILAS; n++) {
            int k = scroll * COLS + n;
            if (k >= vis.size()) break;
            int cx = x0 + 80 + (n % COLS) * 63, cy = y0 + 43 + (n / COLS) * 44;
            if (dentro(mx, my, cx, cy, CARD_W, CARD_H)) {
                seleccion = vis.get(k);
                click();
                return true;
            }
        }

        var a = elegido();
        if (a != null && !a.bloqueado()) {
            int px = x0 + 278, py = y0 + 27;
            if (cat().venta()) {
                if (dentro(mx, my, px + 4, py + 158, 70, 15)) return enviar(AccionTiendaPayload.VENDER_UNO, categoria, seleccion);
                if (dentro(mx, my, px + 4, py + 176, 70, 15)) return enviar(AccionTiendaPayload.VENDER_TODO, categoria, seleccion);
            } else {
                if (dentro(mx, my, px + 4, py + 140, 70, 15)) return enviar(AccionTiendaPayload.PAGAR_ALMAS, categoria, seleccion);
                if (dentro(mx, my, px + 4, py + 158, 70, 15)) return enviar(AccionTiendaPayload.PAGAR_ESENCIA, categoria, seleccion);
                if (dentro(mx, my, px + 4, py + 176, 70, 15)) return enviar(AccionTiendaPayload.MEZCLAR, categoria, seleccion);
            }
        }
        return false;
    }

    private boolean enviar(int accion, int cat, int art) {
        click();
        ClientPlayNetworking.send(new AccionTiendaPayload(accion, cat, art));
        return true;
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }
}
