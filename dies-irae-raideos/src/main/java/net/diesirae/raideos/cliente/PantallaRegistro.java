package net.diesirae.raideos.cliente;

import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.RegistroPaquetes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Registro de propiedad con el aspecto del Tribe Log de ARK: panel azul oscuro con borde celeste, una linea por suceso
 * con el dia y la hora del mundo y un color segun lo que paso. Lo nuevo arriba.
 */
public class PantallaRegistro extends Screen {
    private static final int BORDE = 0xFF3FC6DA, FONDO = 0xE6061A22, CABECERA = 0xF00B3540, PESTANA = 0x80104552, FILA_PAR = 0x18FFFFFF;
    private static final int GRIS = 0xFF7FA3AB, CELESTE = 0xFF9BEAF5;
    private static final int ROJO = 0xFFFF5A4F, NARANJA = 0xFFFFA545, AMARILLO = 0xFFF2DE6B, VERDE = 0xFF6BE36B, BLANCO = 0xFFE4F2F4, MORADO = 0xFFD59BFF;
    private static final int ALTO_LINEA = 10;

    private record Pestana(String nombre, Entrada.Categoria categoria) {}

    private static final List<Pestana> PESTANAS = List.of(new Pestana("Todo", null),
        new Pestana("Raideos", Entrada.Categoria.RAIDEO), new Pestana("Construcción", Entrada.Categoria.CONSTRUCCION),
        new Pestana("Cofres", Entrada.Categoria.COFRES), new Pestana("Miembros", Entrada.Categoria.MIEMBROS),
        new Pestana("Animales", Entrada.Categoria.ANIMALES));

    private record Fila(Entrada e, int color, List<FormattedCharSequence> lineas, int y, int alto) {}

    private RegistroPaquetes.Datos datos;
    private long desfase;
    private int pestana;
    private String filtro = "";
    private double scroll;
    private int altoTotal;
    private int ticks;
    private boolean arrastrando;
    private final List<Fila> filas = new ArrayList<>();
    private int x0, y0, x1, y1, listaY, listaY1;

    public PantallaRegistro(RegistroPaquetes.Datos datos) {
        super(Component.literal("Registro de propiedad"));
        poner(datos);
    }

    private void poner(RegistroPaquetes.Datos d) {
        this.datos = d;
        if (d.entradas == null) d.entradas = new ArrayList<>();
        this.desfase = d.ahora - System.currentTimeMillis();
    }

    /** Llegan cambios con la pantalla abierta. */
    public void recibir(RegistroPaquetes.Datos d) {
        int antes = altoTotal;
        poner(d);
        construir();
        // Si estaba leyendo mas abajo, que lo nuevo no le mueva el texto.
        if (scroll > 0) scroll = Math.max(0, scroll + altoTotal - antes);
        limitar();
    }

    public void elegirPestana(int i) {
        pestana = i;
        scroll = 0;
        construir();
    }

    /** Para las pruebas: el texto de lo que se ve en la pestana actual. */
    public List<String> textos() {
        return filas.stream().map(f -> texto(f.e()).getString()).toList();
    }

    @Override
    protected void init() {
        int ancho = Math.min(460, this.width - 16);
        int alto = Math.min(300, this.height - 16);
        x0 = (this.width - ancho) / 2;
        x1 = x0 + ancho;
        y0 = (this.height - alto) / 2;
        y1 = y0 + alto;
        listaY = y0 + 38;
        listaY1 = y1 - 6;
        EditBox buscar = new EditBox(this.font, x1 - 106, y0 + 4, 100, 14, Component.literal("Buscar"));
        buscar.setHint(Component.literal("Buscar...").withColor(GRIS));
        buscar.setMaxLength(40);
        buscar.setValue(filtro);
        buscar.setResponder(s -> {
            filtro = s;
            scroll = 0;
            construir();
        });
        addRenderableWidget(buscar);
        construir();
    }

    // ------------------------------------------------------------------ textos

    private static MutableComponent t(String s) {
        return Component.literal(s);
    }

    private static MutableComponent tr(String clave) {
        return clave == null ? t("algo") : Component.translatable(clave);
    }

    private static String por(Entrada e) {
        return e.clan == null ? e.actor : e.actor + " (" + e.clan + ")";
    }

    private static MutableComponent veces(Entrada e) {
        return e.n > 1 ? t(" x" + e.n) : t("");
    }

    private static MutableComponent lista(List<Entrada.Cosa> cosas, boolean sacadas) {
        MutableComponent m = t("");
        boolean primero = true;
        for (Entrada.Cosa c : cosas) {
            if (c.n < 0 != sacadas) continue;
            if (!primero) m.append(", ");
            m.append(tr(c.k)).append(" x" + Math.abs(c.n));
            primero = false;
        }
        return m;
    }

    static MutableComponent texto(Entrada e) {
        boolean sabido = e.actor != null;
        return switch (e.tipo) {
            case ATAQUE -> t(sabido ? "¡" + por(e) + " está atacando tu base!" : "¡Están atacando tu base!");
            case DESTRUIDO -> (sabido ? t(por(e) + " destruyó tu ") : t("Una explosión destruyó tu ")).append(tr(e.objeto)).append(veces(e)).append("!");
            case NUCLEO_DESTRUIDO -> t(sabido ? "¡" + por(e) + " destruyó el núcleo de tu base!" : "¡Destruyeron el núcleo de tu base!");
            case AUTORIZADO -> t(por(e) + " se autorizó en el núcleo de tu base");
            case NUCLEO_PUESTO -> t(e.actor + " puso un núcleo de base");
            case NUCLEO_QUITADO -> t(por(e) + " quitó el núcleo de la base");
            case AUTORIZACIONES_BORRADAS -> t(por(e) + " borró las autorizaciones del núcleo");
            case COLOCADO -> t((e.ajeno ? por(e) : e.actor) + " colocó ").append(tr(e.objeto)).append(veces(e));
            case DEMOLIDO -> t(e.actor + " demolió ").append(tr(e.objeto)).append(veces(e));
            case COFRE_ABIERTO -> t(por(e) + " abrió tu ").append(tr(e.objeto)).append(veces(e));
            case COFRE_MOVIDO -> {
                boolean saco = e.cosas != null && e.cosas.stream().anyMatch(c -> c.n < 0);
                boolean metio = e.cosas != null && e.cosas.stream().anyMatch(c -> c.n > 0);
                MutableComponent m = t(e.ajeno ? por(e) : e.actor);
                if (saco) m.append(" sacó de tu ").append(tr(e.objeto)).append(": ").append(lista(e.cosas, true));
                if (metio) m.append(saco ? "; y metió " : " metió en tu ");
                if (metio && !saco) m.append(tr(e.objeto)).append(": ");
                if (metio) m.append(lista(e.cosas, false));
                yield e.n > 1 ? m.append(" y " + (e.n - 1) + " cosas más") : m;
            }
            case MUERTE -> sabido ? t(por(e) + " mató a " + e.nombre)
                : e.objeto != null ? t(e.nombre + " murió a manos de ").append(tr(e.objeto)) : t(e.nombre + " murió");
            case MATO -> t(e.actor + " mató a " + e.nombre + (e.clan == null ? "" : " (" + e.clan + ")"));
            case CLAN_CREADO -> t(e.actor + " fundó el clan " + e.nombre);
            case CLAN_ENTRA -> t(e.actor + " se unió al clan");
            case CLAN_SALE -> t(e.actor + " salió del clan");
            case CLAN_EXPULSADO -> t(e.actor + " expulsó a " + e.nombre + " del clan");
            case CLAN_LIDER -> t(e.actor + " es el nuevo líder del clan");
            case DOMADO -> t(e.actor + " domó: ").append(tr(e.objeto));
            case ANIMAL_MUERTO -> {
                MutableComponent m = t("Tu ").append(tr(e.objeto));
                if (e.nombre != null) m.append(" «" + e.nombre + "»");
                if (sabido) yield m.append(" murió a manos de " + (e.ajeno ? por(e) : e.actor));
                yield e.cosas != null && !e.cosas.isEmpty() ? m.append(" murió a manos de ").append(tr(e.cosas.get(0).k)) : m.append(" murió");
            }
        };
    }

    private static int color(Entrada e) {
        return switch (e.tipo) {
            case ATAQUE, DESTRUIDO, NUCLEO_DESTRUIDO, MUERTE, ANIMAL_MUERTO -> ROJO;
            case AUTORIZADO, COFRE_ABIERTO, NUCLEO_QUITADO -> NARANJA;
            case COFRE_MOVIDO -> e.ajeno ? NARANJA : BLANCO;
            case COLOCADO -> e.ajeno ? NARANJA : BLANCO;
            case DEMOLIDO, AUTORIZACIONES_BORRADAS -> AMARILLO;
            case MATO, CLAN_ENTRA, DOMADO, NUCLEO_PUESTO, CLAN_CREADO -> VERDE;
            case CLAN_SALE, CLAN_EXPULSADO, CLAN_LIDER -> MORADO;
        };
    }

    /** "Día 12, 14:32:10" con el reloj del mundo (el dia cambia a medianoche). */
    static String hora(long reloj) {
        long r = reloj + 6000;
        long seg = Math.floorMod(r, 24000L) * 86400L / 24000L;
        return String.format(Locale.ROOT, "Día %d, %02d:%02d:%02d", Math.floorDiv(r, 24000L) + 1, seg / 3600, seg / 60 % 60, seg % 60);
    }

    private String hace(long t) {
        long s = Math.max(0, (System.currentTimeMillis() + desfase - t) / 1000);
        if (s < 60) return "ahora";
        if (s < 3600) return "hace " + s / 60 + " min";
        if (s < 86400) return "hace " + s / 3600 + " h";
        return "hace " + s / 86400 + " d";
    }

    private static String dimension(String d) {
        if (d == null) return "";
        return switch (d) {
            case "minecraft:overworld" -> "Superficie";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> d;
        };
    }

    // ------------------------------------------------------------------ lista

    private void construir() {
        filas.clear();
        altoTotal = 0;
        if (this.font == null || x1 == x0) return;
        Entrada.Categoria cat = PESTANAS.get(pestana).categoria();
        String f = filtro.trim().toLowerCase(Locale.ROOT);
        int ancho = x1 - x0 - 24 - 50;
        for (int i = datos.entradas.size() - 1; i >= 0; i--) {
            Entrada e = datos.entradas.get(i);
            if (e == null || e.tipo == null) continue;
            // Los ajenos en tus cofres tambien son parte de un raideo.
            if (cat != null && e.tipo.categoria != cat && !(cat == Entrada.Categoria.RAIDEO && e.ajeno && e.tipo.categoria == Entrada.Categoria.COFRES)) continue;
            MutableComponent texto = texto(e);
            if (!f.isEmpty() && !texto.getString().toLowerCase(Locale.ROOT).contains(f)) continue;
            int color = color(e);
            List<FormattedCharSequence> lineas = this.font.split(
                t(hora(e.reloj) + ": ").withColor(GRIS & 0xFFFFFF).append(texto.withColor(color & 0xFFFFFF)), ancho);
            int alto = lineas.size() * ALTO_LINEA + 4;
            filas.add(new Fila(e, color, lineas, altoTotal, alto));
            altoTotal += alto;
        }
        limitar();
    }

    private void limitar() {
        scroll = Math.max(0, Math.min(scroll, altoTotal - (listaY1 - listaY)));
    }

    /** Donde empieza cada pestana (la ultima posicion es el final): el sitio se reparte segun lo largo del nombre. */
    private int[] bordesPestanas() {
        int textos = 0;
        for (Pestana p : PESTANAS) textos += this.font.width(p.nombre());
        double libre = (x1 - x0 - 12 - textos) / (double) PESTANAS.size();
        int[] b = new int[PESTANAS.size() + 1];
        double x = x0 + 6;
        for (int i = 0; i < PESTANAS.size(); i++) {
            b[i] = (int) x;
            x += this.font.width(PESTANAS.get(i).nombre()) + libre;
        }
        b[PESTANAS.size()] = x1 - 6;
        return b;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(x0, y0, x1, y1, FONDO);
        g.fill(x0, y0, x1, y0 + 21, CABECERA);
        g.outline(x0, y0, x1 - x0, y1 - y0, BORDE);
        g.fill(x0, y0 + 21, x1, y0 + 22, BORDE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        double mx = this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow());
        double my = this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow());
        Component titulo = t("REGISTRO").withColor(CELESTE & 0xFFFFFF).append(t("  " + datos.titulo).withColor(0xFFFFFF));
        g.enableScissor(x0, y0, x1 - 110, y0 + 21);
        g.text(this.font, titulo, x0 + 8, y0 + 7, 0xFFFFFFFF);
        g.disableScissor();

        int[] bordes = bordesPestanas();
        for (int i = 0; i < PESTANAS.size(); i++) {
            int px = bordes[i], ap = bordes[i + 1] - px;
            boolean activa = i == pestana;
            boolean encima = mx >= px && mx < px + ap - 2 && my >= y0 + 24 && my < y0 + 36;
            g.fill(px, y0 + 24, px + ap - 2, y0 + 36, activa ? BORDE : encima ? 0xC01B6374 : PESTANA);
            g.enableScissor(px, y0 + 24, px + ap - 2, y0 + 36);
            int tx = px + (ap - 2 - this.font.width(PESTANAS.get(i).nombre())) / 2;
            g.text(this.font, PESTANAS.get(i).nombre(), Math.max(px + 1, tx), y0 + 26, activa ? 0xFF04222A : CELESTE, false);
            g.disableScissor();
        }

        Fila senalada = null;
        g.enableScissor(x0 + 1, listaY, x1 - 1, listaY1);
        int par = 0;
        for (Fila f : filas) {
            par++;
            int y = listaY + f.y() - (int) scroll;
            if (y + f.alto() < listaY) continue;
            if (y > listaY1) break;
            boolean encima = my >= Math.max(y, listaY) && my < Math.min(y + f.alto(), listaY1) && mx >= x0 + 6 && mx < x1 - 12;
            if (encima) senalada = f;
            if (encima || par % 2 == 0) g.fill(x0 + 6, y, x1 - 12, y + f.alto(), encima ? 0x303FC6DA : FILA_PAR);
            g.fill(x0 + 6, y + 1, x0 + 8, y + f.alto() - 1, f.color());
            for (int i = 0; i < f.lineas().size(); i++) g.text(this.font, f.lineas().get(i), x0 + 12, y + 3 + i * ALTO_LINEA, 0xFFFFFFFF);
            String h = hace(f.e().t);
            g.text(this.font, h, x1 - 15 - this.font.width(h), y + 3, GRIS);
        }
        g.disableScissor();

        if (filas.isEmpty()) {
            g.centeredText(this.font, datos.entradas.isEmpty() ? "Todavía no ha pasado nada." : "No hay nada que coincida.",
                this.width / 2, listaY + 30, GRIS);
            if (datos.entradas.isEmpty())
                g.centeredText(this.font, "Pon un núcleo de base para vigilar tu casa.", this.width / 2, listaY + 42, GRIS);
        }

        int visible = listaY1 - listaY;
        if (altoTotal > visible) {
            int barra = Math.max(12, visible * visible / altoTotal);
            int py = listaY + (int) ((visible - barra) * scroll / (altoTotal - visible));
            g.fill(x1 - 8, listaY, x1 - 4, listaY1, 0x40104552);
            g.fill(x1 - 8, py, x1 - 4, py + barra, BORDE);
        }

        if (senalada != null) {
            Entrada e = senalada.e();
            List<Component> tip = new ArrayList<>();
            if (e.dim != null) tip.add(t(dimension(e.dim) + ": " + e.x + " " + e.y + " " + e.z).withColor(CELESTE & 0xFFFFFF));
            tip.add(t(new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date(e.t))).withColor(GRIS & 0xFFFFFF));
            g.setComponentTooltipForNextFrame(this.font, tip, (int) mx, (int) my);
        }
    }

    // ------------------------------------------------------------------ entrada

    @Override
    public void tick() {
        super.tick();
        // Mientras esta abierta se va actualizando sola (el servidor solo contesta si hay algo nuevo).
        if (++ticks % 40 == 0 && ClientPlayNetworking.canSend(RegistroPaquetes.Pedir.TYPE))
            ClientPlayNetworking.send(new RegistroPaquetes.Pedir(datos.revision));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doble) {
        if (ev.isLeftMouse()) {
            int[] bordes = bordesPestanas();
            for (int i = 0; i < PESTANAS.size(); i++) {
                if (ev.y() < y0 + 24 || ev.y() >= y0 + 36 || ev.x() < bordes[i] || ev.x() >= bordes[i + 1]) continue;
                elegirPestana(i);
                return true;
            }
            if (ev.x() >= x1 - 10 && ev.x() < x1 && ev.y() >= listaY && ev.y() < listaY1) {
                arrastrando = true;
                arrastrar(ev.y());
                return true;
            }
        }
        return super.mouseClicked(ev, doble);
    }

    private void arrastrar(double y) {
        double visible = listaY1 - listaY;
        scroll = (y - listaY) / visible * altoTotal - visible / 2;
        limitar();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double dx, double dy) {
        if (arrastrando) {
            arrastrar(ev.y());
            return true;
        }
        return super.mouseDragged(ev, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        arrastrando = false;
        return super.mouseReleased(ev);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll -= dy * 24;
        limitar();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent ev) {
        // La misma tecla lo cierra, salvo que este escribiendo en el buscador.
        if (!(getFocused() instanceof EditBox) && RaideosCliente.tecla.matches(ev)) {
            onClose();
            return true;
        }
        return super.keyPressed(ev);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
