package net.diesirae.tienda.cliente;

import net.diesirae.tienda.red.ClicPantallaPayload;
import net.diesirae.tienda.red.PantallaPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.diesirae.tienda.cliente.PantallaTienda.*;

/**
 * Pantalla propia para el resto de menus de la tienda (estadisticas, ranking, administracion, categorias, mobs y
 * modo edicion), con el mismo estilo rojo y dorado que la tienda. El servidor manda las casillas (objeto + texto) y
 * esta pantalla las dibuja como tarjetas; cada clic vuelve al servidor, que decide que hace.
 * En los menus de administracion se ve tu inventario a la derecha: eliges un objeto y haces clic en una casilla
 * (lo que en el cofre era "soltar el objeto del cursor").
 */
public class PantallaMenu extends Screen {
    private static final int COLS = 9, FILAS = 6;

    private PantallaPayload datos;
    private final Map<Integer, PantallaPayload.Casilla> casillas = new HashMap<>();
    private int elegido = -1; // hueco del inventario elegido como "cursor"
    private int x0, y0, w, h, tw, th;
    private int ratonX, ratonY;

    public PantallaMenu(PantallaPayload datos) {
        super(datos.titulo());
        actualizar(datos);
    }

    public void actualizar(PantallaPayload nuevos) {
        if (datos != null && datos.conInventario() != nuevos.conInventario()) elegido = -1;
        boolean cambia = datos != null && datos.conInventario() != nuevos.conInventario();
        this.datos = nuevos;
        casillas.clear();
        for (var c : nuevos.casillas()) casillas.put(c.slot(), c);
        if (cambia && minecraft != null) colocar();
    }

    @Override
    protected void init() {
        colocar();
    }

    private void colocar() {
        boolean inv = datos.conInventario();
        tw = inv ? 24 : 38;
        th = inv ? 22 : 32;
        w = 12 + COLS * tw + (inv ? 8 + 9 * 18 : 0);
        h = 30 + FILAS * th + (inv ? 18 : 8);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int gx() { return x0 + 6; }
    private int gy() { return y0 + 28; }
    private int ix() { return gx() + COLS * tw + 8; }
    private int iy() { return gy() + 12; }

    /** Hueco del inventario (0-35) en la posicion de la rejilla: 3 filas del inventario y abajo la barra. */
    private int invSlot(int fila, int col) {
        return fila < 3 ? 9 + fila * 9 + col : col;
    }

    private int invY(int fila) {
        return iy() + fila * 18 + (fila == 3 ? 4 : 0);
    }

    // ------------------------------------------------------------ dibujo

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0xA0000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        ratonX = mx;
        ratonY = my;
        ItemStack tooltip = ItemStack.EMPTY;

        g.fill(x0, y0, x0 + w, y0 + h, FONDO);
        g.outline(x0, y0, w, h, ORO);
        g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + 22, ROJO);
        g.fill(x0, y0 + 22, x0 + w, y0 + 23, ORO);
        g.text(font, "☩ " + recortar(datos.titulo().getString(), w - 40), x0 + 8, y0 + 8, ORO, true);
        boolean xHover = dentro(mx, my, x0 + w - 18, y0 + 5, 13, 13);
        g.fill(x0 + w - 18, y0 + 5, x0 + w - 5, y0 + 18, xHover ? 0xFF5A1414 : 0xFF3C0F0F);
        g.outline(x0 + w - 18, y0 + 5, 13, 13, xHover ? ORO : MARRON);
        g.centeredText(font, "✕", x0 + w - 11, y0 + 8, CREMA);

        // casillas
        for (int slot = 0; slot < COLS * FILAS; slot++) {
            var c = casillas.get(slot);
            int x = gx() + (slot % COLS) * tw, y = gy() + (slot / COLS) * th;
            if (c == null) {
                if (datos.conInventario()) g.fill(x + 1, y + 1, x + tw - 1, y + th - 1, 0xFF140B0B);
                continue;
            }
            boolean hover = dentro(mx, my, x + 1, y + 1, tw - 2, th - 2);
            int relleno = c.clicable() ? (hover ? PANEL_SEL : PANEL) : 0xFF1F1212;
            int borde = c.clicable() ? (hover ? ORO : MARRON) : 0xFF3A2620;
            g.fill(x + 1, y + 1, x + tw - 1, y + th - 1, relleno);
            g.outline(x + 1, y + 1, tw - 2, th - 2, borde);
            if (c.objeto().isEmpty()) {
                if (c.clicable() && hover) g.centeredText(font, "+", x + tw / 2, y + (th - 8) / 2, GRIS);
            } else if (datos.conInventario()) {
                g.item(c.objeto(), x + (tw - 16) / 2, y + (th - 16) / 2);
                g.itemDecorations(font, c.objeto(), x + (tw - 16) / 2, y + (th - 16) / 2);
            } else {
                g.item(c.objeto(), x + (tw - 16) / 2, y + 3);
                nombre(g, c.objeto(), x + tw / 2, y + 20);
            }
            if (hover && !c.objeto().isEmpty()) tooltip = c.objeto();
        }

        // inventario (solo menus de administracion)
        if (datos.conInventario()) {
            var inv = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getInventory();
            g.text(font, "Tu inventario", ix(), gy() + 1, ORO, false);
            for (int f = 0; f < 4; f++) {
                for (int col = 0; col < 9; col++) {
                    int s = invSlot(f, col), x = ix() + col * 18, y = invY(f);
                    boolean sel = s == elegido, hover = dentro(mx, my, x, y, 18, 18);
                    g.fill(x, y, x + 18, y + 18, sel ? 0xFF4A2A10 : OSCURO);
                    g.outline(x, y, 18, 18, sel ? ORO : hover ? GRIS : 0xFF2E1E1A);
                    ItemStack st = inv == null ? ItemStack.EMPTY : inv.getItem(s);
                    if (!st.isEmpty()) {
                        g.item(st, x + 1, y + 1);
                        g.itemDecorations(font, st, x + 1, y + 1);
                        if (hover) tooltip = st;
                    }
                }
            }
            int ty = invY(3) + 22;
            ItemStack el = elegido < 0 || inv == null ? ItemStack.EMPTY : inv.getItem(elegido);
            if (el.isEmpty()) {
                g.text(font, "Elige un objeto y haz clic", ix(), ty, GRIS, false);
                g.text(font, "en una casilla para usarlo.", ix(), ty + 10, GRIS, false);
            } else {
                g.text(font, "Elegido: " + recortar(el.getHoverName().getString(), 9 * 18 - 50), ix(), ty, CREMA, false);
                g.text(font, "Clic otra vez para soltarlo", ix(), ty + 10, GRIS, false);
            }
            g.text(font, "Teclas 1-5 y Q encima de una casilla: ver la ayuda del menú", gx(), gy() + FILAS * th + 5, GRIS, false);
        }

        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, mx, my);
    }

    /** Nombre del objeto en letra pequeña (hasta 2 lineas), con su color. */
    private void nombre(GuiGraphicsExtractor g, ItemStack s, int cx, int y) {
        Component n = s.getHoverName();
        TextColor tc = n.getStyle().getColor();
        if (tc == null && !n.getSiblings().isEmpty()) tc = n.getSiblings().get(0).getStyle().getColor();
        int color = tc == null ? CREMA : 0xFF000000 | tc.getValue();
        List<String> lineas = partir(n.getString(), (tw - 4) * 2);
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(0.5f, 0.5f);
        for (int i = 0; i < lineas.size() && i < 2; i++) g.centeredText(font, lineas.get(i), 0, i * 10, color);
        g.pose().popMatrix();
    }

    private List<String> partir(String texto, int ancho) {
        List<String> l = new ArrayList<>();
        String actual = "";
        for (String palabra : texto.trim().split(" ")) {
            String prueba = actual.isEmpty() ? palabra : actual + " " + palabra;
            if (font.width(prueba) <= ancho || actual.isEmpty()) actual = prueba;
            else {
                l.add(actual);
                actual = palabra;
            }
        }
        if (!actual.isEmpty()) l.add(actual);
        if (l.size() > 2) l.set(1, l.get(1) + "…");
        for (int i = 0; i < l.size(); i++) l.set(i, recortarA(l.get(i), ancho));
        return l;
    }

    private String recortar(String s, int ancho) {
        return recortarA(s, ancho);
    }

    private String recortarA(String s, int ancho) {
        if (font.width(s) <= ancho) return s;
        while (s.length() > 1 && font.width(s + "…") > ancho) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static boolean dentro(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------ entrada

    private int casillaEn(double mx, double my) {
        if (mx < gx() || my < gy()) return -1;
        int col = (int) ((mx - gx()) / tw), fila = (int) ((my - gy()) / th);
        if (col >= COLS || fila >= FILAS) return -1;
        int slot = fila * COLS + col;
        var c = casillas.get(slot);
        return c != null && c.clicable() ? slot : -1;
    }

    private void enviar(int slot, int boton, int tipo) {
        ClientPlayNetworking.send(new ClicPantallaPayload(datos.id(), slot, boton, tipo, datos.conInventario() ? elegido : -1));
        sonido();
    }

    private void sonido() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
        double mx = e.x(), my = e.y();
        int boton = e.input();
        if (dentro(mx, my, x0 + w - 18, y0 + 5, 13, 13)) {
            onClose();
            return true;
        }
        if (datos.conInventario()) {
            for (int f = 0; f < 4; f++) {
                for (int col = 0; col < 9; col++) {
                    if (!dentro(mx, my, ix() + col * 18, invY(f), 18, 18)) continue;
                    int s = invSlot(f, col);
                    elegido = elegido == s ? -1 : s;
                    sonido();
                    return true;
                }
            }
        }
        int slot = casillaEn(mx, my);
        if (slot >= 0 && (boton == 0 || boton == 1)) {
            boolean shift = (e.modifiers() & 1) != 0;
            enviar(slot, boton, shift ? ClicPantallaPayload.SHIFT : ClicPantallaPayload.CLIC);
            return true;
        }
        return super.mouseClicked(e, doble);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        int slot = casillaEn(ratonX, ratonY);
        if (slot >= 0) {
            if (k >= 49 && k <= 57) { // teclas 1-9
                enviar(slot, k - 49, ClicPantallaPayload.TECLA);
                return true;
            }
            if (k == 81) { // Q
                enviar(slot, 0, ClicPantallaPayload.TIRAR);
                return true;
            }
        }
        return super.keyPressed(e);
    }
}
