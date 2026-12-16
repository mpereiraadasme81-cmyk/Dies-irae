package net.diesirae.encantamientos.cliente;

import net.diesirae.encantamientos.mesa.Catalogo;
import net.diesirae.encantamientos.mesa.MesaArcanaMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla de la Mesa arcana. Todo dibujado con fill/outline (sin texturas), paleta celeste:
 * fondo #0C1822, paneles #12263A, barra #1F6E9C con borde celeste #8FDCFF, texto blanco azulado/gris,
 * niveles de XP en verde y lapislazuli en azul.
 */
public class MesaArcanaScreen extends AbstractContainerScreen<MesaArcanaMenu> {
    // Paleta celeste (Martin, 2026-12-13). Los nombres de las constantes indican su papel, no el color.
    private static final int FONDO = 0xFF0C1822, PANEL = 0xFF12263A, PANEL_SEL = 0xFF1A3850, OSCURO = 0xFF08121A;
    private static final int ROJO = 0xFF1F6E9C, DORADO = 0xFF8FDCFF, MARRON = 0xFF2C4C66;
    private static final int CREMA = 0xFFE6F4FB, GRIS = 0xFF7F9BAE, ROJO_TXT = 0xFFFF7A7A, ROJO_MAL = 0xFFE05A5A;
    private static final int VERDE = 0xFF7FD14F, VERDE_F = 0xFF15301E, AZUL = 0xFF6F9BFF, AZUL_F = 0xFF14204A;
    private static final int MORADO = 0xFF5BD0F5, MORADO_F = 0xFF0F3A52;

    private static final int LISTA_X = 182, LISTA_Y = 42, LISTA_W = 170, FILA_H = 20, FILAS = 10;
    private static final int DET_X = 360, DET_W = 94;
    private static final String[] PESTANAS = {"Todos", "Disponibles", "Dies Irae"};

    private int pestana = 0;
    private int scroll = 0;
    private Holder<Enchantment> seleccionado;
    private int nivelElegido;
    private boolean panelesDibujados;

    public MesaArcanaScreen(MesaArcanaMenu menu, Inventory inventario, Component titulo) {
        super(menu, inventario, titulo, MesaArcanaMenu.ANCHO, MesaArcanaMenu.ALTO);
    }

    // ---------- datos ----------

    private List<Catalogo.Opcion> opciones() {
        var todas = Catalogo.opciones(minecraft.player.registryAccess(), menu.objeto(), menu.precios());
        List<Catalogo.Opcion> lista = new ArrayList<>();
        for (var o : todas) {
            if (pestana == 1 && o.estado() != Catalogo.Estado.DISPONIBLE) continue;
            if (pestana == 2 && !o.encantamiento().unwrapKey().map(k -> k.identifier().getNamespace().equals("diesirae")).orElse(false)) continue;
            lista.add(o);
        }
        return lista;
    }

    private Catalogo.Opcion opcionSeleccionada(List<Catalogo.Opcion> lista) {
        if (seleccionado == null) return null;
        // Se busca en la lista completa para que siga elegida aunque cambie la pestana.
        for (var o : Catalogo.opciones(minecraft.player.registryAccess(), menu.objeto(), menu.precios()))
            if (o.encantamiento().equals(seleccionado)) return o;
        return null;
    }

    private int lapis() {
        return Catalogo.lapisDe(minecraft.player);
    }

    // ---------- dibujo ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        dibujarPaneles(g);
        panelesDibujados = true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        if (!panelesDibujados) dibujarPaneles(g);
        super.extractRenderState(g);
        dibujarTooltips(g);
        panelesDibujados = false;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g) {
        // El titulo y los textos se dibujan en dibujarPaneles.
    }

    private void caja(GuiGraphicsExtractor g, int x, int y, int w, int h, int relleno, int borde) {
        g.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h, relleno);
        g.outline(leftPos + x, topPos + y, w, h, borde);
    }

    private void texto(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, s, leftPos + x, topPos + y, color, false);
    }

    private String recortar(String s, int ancho) {
        if (font.width(s) <= ancho) return s;
        while (s.length() > 1 && font.width(s + "…") > ancho) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static String romano(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    private void dibujarPaneles(GuiGraphicsExtractor g) {
        int W = imageWidth, H = imageHeight;
        var jugador = minecraft.player;
        List<Catalogo.Opcion> lista = opciones();

        // Marco y barra de titulo
        caja(g, 0, 0, W, H, FONDO, DORADO);
        g.fill(leftPos + 1, topPos + 1, leftPos + W - 1, topPos + 19, ROJO);
        g.fill(leftPos + 1, topPos + 19, leftPos + W - 1, topPos + 20, DORADO);
        texto(g, "☩ MESA ARCANA · DIES IRAE", 8, 6, DORADO);
        boolean pideLapis = menu.precios().lapis() > 0;
        String lap = "◆ " + lapis() + " lapislázuli";
        String xp = "✦ " + jugador.experienceLevel + " niveles";
        int lapW = pideLapis ? font.width(lap) + 10 : -6, xpW = font.width(xp) + 10;
        if (pideLapis) {
            caja(g, W - 6 - lapW, 4, lapW, 13, AZUL_F, AZUL);
            texto(g, lap, W - 1 - lapW, 7, AZUL);
        }
        caja(g, W - 12 - lapW - xpW, 4, xpW, 13, VERDE_F, VERDE);
        texto(g, xp, W - 7 - lapW - xpW, 7, VERDE);

        // Panel izquierdo: objeto y encantamientos actuales
        caja(g, 6, 24, 170, 132, PANEL, MARRON);
        texto(g, "Objeto", 12, 28, CREMA);
        caja(g, MesaArcanaMenu.CASILLA_X - 2, MesaArcanaMenu.CASILLA_Y - 2, 20, 20, OSCURO, DORADO);
        ItemStack objeto = menu.objeto();
        if (objeto.isEmpty()) {
            String a = "Pon aquí el objeto", b = "que quieres encantar";
            texto(g, a, 91 - font.width(a) / 2, 60, GRIS);
            texto(g, b, 91 - font.width(b) / 2, 71, GRIS);
        } else {
            String nombre = recortar(objeto.getHoverName().getString(), 160);
            texto(g, nombre, 91 - font.width(nombre) / 2, 58, CREMA);
            texto(g, "Encantamientos", 12, 72, CREMA);
            var actuales = EnchantmentHelper.getEnchantmentsForCrafting(objeto);
            int y = 84;
            int n = 0;
            for (var e : actuales.entrySet()) {
                if (n == 6) { texto(g, "…", 14, y, GRIS); break; }
                Holder<Enchantment> h = e.getKey();
                boolean nuestro = h.unwrapKey().map(k -> k.identifier().getNamespace().equals("diesirae")).orElse(false);
                String linea = recortar(Enchantment.getFullname(h, e.getIntValue()).getString(), 150);
                caja(g, 10, y - 2, 162, 11, 0xFF201212, MARRON);
                texto(g, linea, 14, y, nuestro ? ROJO_TXT : CREMA);
                y += 12;
                n++;
            }
            if (actuales.isEmpty()) texto(g, "Ninguno", 14, 84, GRIS);
            if (lista.isEmpty() && pestana == 0) texto(g, "Este objeto no se puede encantar.", 12, 144, ROJO_MAL);
        }

        // Inventario
        caja(g, 6, 160, 170, 84, PANEL, MARRON);
        for (Slot s : menu.slots) {
            if (s.index == 0) continue;
            caja(g, s.x - 1, s.y - 1, 18, 18, OSCURO, MARRON);
        }

        // Pestanas
        int tx = LISTA_X;
        for (int i = 0; i < PESTANAS.length; i++) {
            int w = font.width(PESTANAS[i]) + 12;
            boolean act = i == pestana;
            caja(g, tx, 24, w, 14, act ? ROJO : PANEL, act ? DORADO : MARRON);
            texto(g, PESTANAS[i], tx + 6, 27, act ? DORADO : CREMA);
            tx += w + 4;
        }

        // Lista de encantamientos
        int maxScroll = Math.max(0, lista.size() - FILAS);
        scroll = Math.min(scroll, maxScroll);
        for (int i = 0; i < FILAS; i++) {
            int idx = scroll + i;
            if (idx >= lista.size()) break;
            var o = lista.get(idx);
            int y = LISTA_Y + i * FILA_H;
            boolean sel = o.encantamiento().equals(seleccionado);
            caja(g, LISTA_X, y, LISTA_W, FILA_H - 2, sel ? PANEL_SEL : PANEL, sel ? DORADO : MARRON);
            boolean inc = o.estado() == Catalogo.Estado.INCOMPATIBLE;
            boolean nuestro = o.encantamiento().unwrapKey().map(k -> k.identifier().getNamespace().equals("diesirae")).orElse(false);
            int color = inc ? GRIS : (nuestro ? ROJO_TXT : CREMA);
            int max = o.nivelMaximo();
            int pipsW = max * 8;
            int finTexto = LISTA_W - 16 - pipsW;
            texto(g, recortar(o.encantamiento().value().description().getString(), finTexto - 6), LISTA_X + 5, y + 5, color);
            for (int k = 0; k < max; k++) {
                int px = LISTA_X + LISTA_W - 14 - pipsW + k * 8;
                boolean tiene = k < o.nivelActual();
                caja(g, px, y + 5, 6, 8, tiene ? DORADO : OSCURO, tiene ? DORADO : MARRON);
            }
            if (o.estado() == Catalogo.Estado.MAXIMO) texto(g, "✔", LISTA_X + LISTA_W - 10, y + 5, VERDE);
            if (inc) texto(g, "✖", LISTA_X + LISTA_W - 10, y + 5, ROJO_MAL);
        }
        if (lista.isEmpty() && !objeto.isEmpty() && pestana != 0) texto(g, "Nada en esta pestaña.", LISTA_X + 5, LISTA_Y + 5, GRIS);
        // Barra de scroll
        g.fill(leftPos + 354, topPos + LISTA_Y, leftPos + 357, topPos + LISTA_Y + FILAS * FILA_H - 2, 0xFF301A1A);
        if (maxScroll > 0) {
            int alto = Math.max(12, (FILAS * FILA_H - 2) * FILAS / lista.size());
            int y0 = LISTA_Y + (FILAS * FILA_H - 2 - alto) * scroll / maxScroll;
            g.fill(leftPos + 354, topPos + y0, leftPos + 357, topPos + y0 + alto, DORADO);
        }

        // Panel de detalle
        caja(g, DET_X - 2, 24, DET_W + 2, 220, PANEL, DORADO);
        var o = opcionSeleccionada(lista);
        if (o == null) {
            texto(g, "Elige un", DET_X + 4, 32, GRIS);
            texto(g, "encantamiento", DET_X + 4, 43, GRIS);
            texto(g, "de la lista.", DET_X + 4, 54, GRIS);
            return;
        }
        Enchantment e = o.encantamiento().value();
        int y = 30;
        for (var linea : font.split(e.description(), DET_W - 8)) {
            g.text(font, linea, leftPos + DET_X + 4, topPos + y, DORADO, false);
            y += font.lineHeight;
        }
        y += 2;
        texto(g, Catalogo.rareza(e), DET_X + 4, y, GRIS);
        y += 14;
        texto(g, "Nivel", DET_X + 4, y, CREMA);
        y += 11;
        for (int k = 1; k <= e.getMaxLevel(); k++) {
            int bx = DET_X + 4 + ((k - 1) % 5) * 18, by = y + ((k - 1) / 5) * 16;
            boolean tiene = k <= o.nivelActual(), elegido = k == nivelElegido;
            caja(g, bx, by, 16, 14, elegido ? PANEL_SEL : (tiene ? VERDE_F : OSCURO), elegido ? DORADO : (tiene ? VERDE : MARRON));
            String r = romano(k);
            texto(g, r, bx + 8 - font.width(r) / 2, by + 3, elegido ? DORADO : (tiene ? VERDE : CREMA));
        }
        y += ((e.getMaxLevel() - 1) / 5 + 1) * 16 + 4;

        String estado;
        int colorEstado;
        boolean puede = false;
        if (o.estado() == Catalogo.Estado.INCOMPATIBLE) {
            estado = "Incompatible con " + o.conflicto().value().description().getString();
            colorEstado = ROJO_MAL;
        } else if (o.estado() == Catalogo.Estado.MAXIMO) {
            estado = "Ya está al máximo";
            colorEstado = VERDE;
        } else if (nivelElegido <= o.nivelActual()) {
            estado = "Elige un nivel mayor";
            colorEstado = GRIS;
        } else {
            texto(g, (o.nivelActual() == 0 ? "—" : romano(o.nivelActual())) + " → " + romano(nivelElegido), DET_X + 4, y, GRIS);
            y += 14;
            texto(g, "Coste", DET_X + 4, y, CREMA);
            y += 11;
            var c = Catalogo.coste(e, o.nivelActual(), nivelElegido, menu.precios());
            boolean infinito = jugador.hasInfiniteMaterials();
            boolean xpOk = infinito || jugador.experienceLevel >= c.niveles();
            boolean lapOk = infinito || lapis() >= c.lapis();
            texto(g, "✦ " + c.niveles() + (c.niveles() == 1 ? " nivel" : " niveles"), DET_X + 4, y, xpOk ? VERDE : ROJO_MAL);
            y += 11;
            if (c.lapis() > 0) texto(g, "◆ " + c.lapis() + " lapislázuli", DET_X + 4, y, lapOk ? AZUL : ROJO_MAL);
            puede = xpOk && lapOk;
            estado = puede ? "Tienes suficiente" : (!xpOk ? "Te faltan niveles" : "Te falta lapislázuli");
            colorEstado = puede ? VERDE : ROJO_MAL;
        }
        g.textWithWordWrap(font, Component.literal(estado), leftPos + DET_X + 4, topPos + 194, DET_W - 8, colorEstado);
        boolean encima = dentro(g.mouseX(), g.mouseY(), DET_X + 4, 218, DET_W - 8, 20);
        caja(g, DET_X + 4, 218, DET_W - 8, 20, puede && encima ? 0xFF55184A : MORADO_F, puede ? MORADO : MARRON);
        String b = "✧ ENCANTAR";
        texto(g, b, DET_X + 4 + (DET_W - 8) / 2 - font.width(b) / 2, 224, puede ? CREMA : GRIS);
    }

    private void dibujarTooltips(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        List<Catalogo.Opcion> lista = opciones();
        for (int i = 0; i < FILAS; i++) {
            int idx = scroll + i;
            if (idx >= lista.size()) break;
            if (!dentro(mx, my, LISTA_X, LISTA_Y + i * FILA_H, LISTA_W, FILA_H - 2)) continue;
            var o = lista.get(idx);
            List<Component> lineas = new ArrayList<>();
            lineas.add(o.encantamiento().value().description());
            lineas.add(Component.literal(Catalogo.rareza(o.encantamiento().value()) + " · nivel " + o.nivelActual() + "/" + o.nivelMaximo()));
            if (o.estado() == Catalogo.Estado.INCOMPATIBLE)
                lineas.add(Component.literal("Incompatible con " + o.conflicto().value().description().getString()));
            g.setComponentTooltipForNextFrame(font, lineas, mx, my);
        }
    }

    private boolean dentro(double mx, double my, int x, int y, int w, int h) {
        return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
    }

    // ---------- raton ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doble) {
        double mx = ev.x(), my = ev.y();
        if (ev.isLeftMouse()) {
            // Pestanas
            int tx = LISTA_X;
            for (int i = 0; i < PESTANAS.length; i++) {
                int w = font.width(PESTANAS[i]) + 12;
                if (dentro(mx, my, tx, 24, w, 14)) { pestana = i; scroll = 0; clic(); return true; }
                tx += w + 4;
            }
            // Filas de la lista
            List<Catalogo.Opcion> lista = opciones();
            for (int i = 0; i < FILAS; i++) {
                int idx = scroll + i;
                if (idx >= lista.size()) break;
                if (dentro(mx, my, LISTA_X, LISTA_Y + i * FILA_H, LISTA_W, FILA_H - 2)) {
                    var o = lista.get(idx);
                    seleccionado = o.encantamiento();
                    nivelElegido = Math.min(o.nivelActual() + 1, o.nivelMaximo());
                    clic();
                    return true;
                }
            }
            var o = opcionSeleccionada(lista);
            if (o != null) {
                // Botones de nivel
                int y = 30 + alturaNombre(o) + 2 + 14 + 11;
                for (int k = 1; k <= o.nivelMaximo(); k++) {
                    int bx = DET_X + 4 + ((k - 1) % 5) * 18, by = y + ((k - 1) / 5) * 16;
                    if (dentro(mx, my, bx, by, 16, 14)) {
                        if (k > o.nivelActual()) nivelElegido = k;
                        clic();
                        return true;
                    }
                }
                // Encantar
                if (dentro(mx, my, DET_X + 4, 218, DET_W - 8, 20)) {
                    encantar(o);
                    return true;
                }
            }
        }
        return super.mouseClicked(ev, doble);
    }

    private int alturaNombre(Catalogo.Opcion o) {
        return font.split(o.encantamiento().value().description(), DET_W - 8).size() * font.lineHeight;
    }

    private void encantar(Catalogo.Opcion o) {
        if (o.estado() != Catalogo.Estado.DISPONIBLE || nivelElegido <= o.nivelActual()) return;
        var registro = minecraft.player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        int id = registro.getId(o.encantamiento().value());
        if (id < 0) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MesaArcanaMenu.idBoton(id, nivelElegido));
        // Tras encantar, el siguiente nivel queda preparado.
        nivelElegido = Math.min(nivelElegido + 1, o.nivelMaximo());
    }

    private void clic() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (dentro(mx, my, LISTA_X, LISTA_Y, LISTA_W + 8, FILAS * FILA_H)) {
            int max = Math.max(0, opciones().size() - FILAS);
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(sy)));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
