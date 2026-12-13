package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Puntos;
import net.diesirae.tienda.Tienda;
import net.diesirae.tienda.config.TiendaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * La tienda. Fila de arriba: pestañas (0-6), tabla de posiciones (7) y tus puntos (8).
 * En modo edicion (admins) el 7 abre el menu de administracion y el 8 es la ayuda.
 */
public class TiendaMenu extends Pantalla {
    public static final int MAX_CATEGORIAS = 7;
    private final boolean editar;
    private int categoria;

    public TiendaMenu(int id, Inventory inv, ServerPlayer jugador, int categoria, boolean editar) {
        super(id, inv, jugador);
        this.editar = editar;
        this.categoria = categoria;
        refrescar();
    }

    private TiendaConfig cfg() {
        return DiesIraeTienda.config();
    }

    private boolean esVenta() {
        List<TiendaConfig.Categoria> cats = cfg().categorias;
        return categoria < cats.size() && cats.get(categoria).venta;
    }

    private List<TiendaConfig.Articulo> lista() {
        List<TiendaConfig.Categoria> cats = cfg().categorias;
        return categoria < cats.size() ? cats.get(categoria).articulos : new ArrayList<>();
    }

    @Override
    protected void rellenar() {
        List<TiendaConfig.Categoria> cats = cfg().categorias;
        if (categoria >= cats.size()) categoria = 0;
        var ui = cfg().interfaz;
        int k = cfg().esenciaPorAlma;

        for (int i = 0; i < Math.min(cats.size(), MAX_CATEGORIAS); i++) {
            TiendaConfig.Categoria c = cats.get(i);
            boolean actual = i == categoria;
            ItemStack pest = icono(c.icono, linea(c.nombre, actual ? ChatFormatting.GOLD : ChatFormatting.YELLOW, ChatFormatting.BOLD),
                linea(c.venta ? "Aquí vendes objetos" : "Aquí compras objetos", ChatFormatting.GRAY),
                linea(actual ? "Estás aquí" : "Clic para ver", ChatFormatting.DARK_GRAY));
            if (actual) pest.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            final int n = i;
            poner(i, pest, c2 -> {
                if (n != categoria) {
                    categoria = n;
                    refrescar();
                }
            });
        }
        Puntos.Saldo s = Puntos.saldo(jugador);
        if (editar) {
            poner(7, icono("minecraft:command_block", linea("Administración", ChatFormatting.GOLD, ChatFormatting.BOLD),
                linea("Interfaz, categorías, cómo se ganan", ChatFormatting.GRAY),
                linea("los puntos, cambio Almas:Esencia...", ChatFormatting.GRAY)), c -> AdminMenu.abrir(jugador));
            poner(8, icono("minecraft:writable_book", linea("Modo edición", ChatFormatting.GOLD, ChatFormatting.BOLD),
                linea("Pon un objeto de tu cursor en un hueco:", ChatFormatting.GRAY),
                linea("  se añade con esa cantidad (no lo pierdes).", ChatFormatting.DARK_GRAY),
                linea("Clic izq/der en un artículo: precio +1 / -1", ChatFormatting.GRAY),
                linea("Shift+clic izq/der: precio +10 / -10", ChatFormatting.GRAY),
                linea("Tecla 1 / 2 encima: mover a izq / der", ChatFormatting.GRAY),
                linea("Tecla 3 / 4 encima: cantidad -1 / +1", ChatFormatting.GRAY),
                linea("Tecla 5 (pestaña de venta): Almas/Esencia", ChatFormatting.GRAY),
                linea("Q encima: quitar el artículo", ChatFormatting.GRAY),
                linea("Los precios se ponen en Almas.", ChatFormatting.DARK_GRAY)), null);
        } else {
            poner(7, icono(ui.iconoRanking, linea("Tabla de posiciones", ChatFormatting.GOLD, ChatFormatting.BOLD),
                linea("Clic para ver a todos los jugadores", ChatFormatting.GRAY)), c -> RankingMenu.abrir(jugador));
            poner(8, icono(ui.iconoPuntos, linea("Tus puntos", ChatFormatting.GOLD, ChatFormatting.BOLD),
                linea(s.almas + " Almas", ChatFormatting.RED),
                linea(s.esencia + " Esencia", ChatFormatting.AQUA),
                linea("1 Alma = " + k + " Esencia", ChatFormatting.DARK_GRAY),
                linea("Clic: tus estadísticas", ChatFormatting.GRAY)), c -> EstadisticasMenu.abrir(jugador, jugador.getUUID()));
        }
        filaRelleno(0);

        List<TiendaConfig.Articulo> lista = lista();
        int slot = 9;
        for (int i = 0; i < lista.size() && slot < SLOTS; i++) {
            TiendaConfig.Articulo a = lista.get(i);
            ItemStack venta = Tienda.crear(reg(), a);
            if (venta.isEmpty()) {
                if (!editar) continue; // objeto de un mod que no esta instalado
                venta = icono("minecraft:barrier", linea(a.item, ChatFormatting.RED), linea("No existe (¿falta un mod?)", ChatFormatting.GRAY));
            }
            List<Component> lore = new ArrayList<>();
            ItemLore original = venta.get(DataComponents.LORE);
            if (original != null) lore.addAll(original.lines());
            lore.add(Component.empty());
            if (esVenta()) loreVenta(lore, a, venta);
            else loreCompra(lore, a, venta, s, k);
            if (editar) {
                lore.add(linea("Cantidad: " + a.cantidad, ChatFormatting.GRAY));
                lore.add(linea("(edición: clics cambian el precio, Q quita)", ChatFormatting.DARK_GRAY));
            }
            venta.set(DataComponents.LORE, new ItemLore(lore));
            final int idx = i;
            poner(slot, venta, c -> clicArticulo(idx, c));
            slot++;
        }
        if (editar) {
            // Huecos vacios: soltar un objeto del cursor lo añade al final.
            for (int h = slot; h < SLOTS; h++) poner(h, ItemStack.EMPTY, c -> clicArticulo(-1, c));
        }
    }

    private void loreCompra(List<Component> lore, TiendaConfig.Articulo a, ItemStack venta, Puntos.Saldo s, int k) {
        long esencia = (long) a.precio * k;
        lore.add(linea("Precio", ChatFormatting.GOLD, ChatFormatting.BOLD));
        lore.add(linea("  ☠ " + a.precio + " Almas", ChatFormatting.RED));
        if (cfg().interfaz.mostrarPrecioEsencia) {
            lore.add(linea("  ✦ " + esencia + " Esencia", ChatFormatting.AQUA));
            int deAlmas = Math.min(s.almas, a.precio);
            long resto = (long) (a.precio - deAlmas) * k;
            if (deAlmas > 0 && deAlmas < a.precio && s.esencia >= resto)
                lore.add(linea("  ⚖ " + deAlmas + " Almas + " + resto + " Esencia", ChatFormatting.LIGHT_PURPLE));
        }
        if (editar) return;
        if (Tienda.bloqueadoPorEpisodio(venta)) {
            lore.add(linea("Bloqueado en este episodio", ChatFormatting.DARK_RED));
            return;
        }
        int deAlmas = Math.min(s.almas, a.precio);
        boolean mezcla = s.esencia >= (long) (a.precio - deAlmas) * k;
        lore.add(Component.empty());
        lore.add(linea("Clic izquierdo: pagar con Almas", s.almas >= a.precio ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
        lore.add(linea("Clic derecho: pagar con Esencia", s.esencia >= esencia ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        lore.add(linea("Shift+clic: mezclar las dos", mezcla ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
    }

    private void loreVenta(List<Component> lore, TiendaConfig.Articulo a, ItemStack venta) {
        String moneda = a.pagaAlmas() ? " Almas" : " Esencia";
        lore.add(linea("Te da: " + a.precio + moneda + " por " + a.cantidad, a.pagaAlmas() ? ChatFormatting.RED : ChatFormatting.AQUA, ChatFormatting.BOLD));
        if (editar) {
            lore.add(linea("Tecla 5 encima: pagar en " + (a.pagaAlmas() ? "Esencia" : "Almas"), ChatFormatting.GRAY));
            return;
        }
        int tienes = Tienda.contar(jugador.getInventory(), venta);
        lore.add(linea("Tienes: " + tienes, ChatFormatting.GRAY));
        lore.add(linea("Clic: vender " + a.cantidad, tienes >= a.cantidad ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        lore.add(linea("Shift+clic: vender todo", tienes >= a.cantidad ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
    }

    private void clicArticulo(int idx, Clic c) {
        if (editar) {
            editarArticulo(idx, c);
            return;
        }
        if (idx < 0) return;
        TiendaConfig.Articulo a = lista().get(idx);
        if (esVenta()) {
            if (c.izquierdo() || c.derecho() || c.shift()) vender(a, c.shift());
            return;
        }
        if (c.shift()) comprar(a, 2);
        else if (c.izquierdo()) comprar(a, 0);
        else if (c.derecho()) comprar(a, 1);
    }

    private void editarArticulo(int idx, Clic c) {
        if (!DiesIraeTienda.esAdmin(jugador)) return;
        if (cfg().categorias.isEmpty()) {
            mensaje("Primero crea una categoría en /tienda admin → Categorías.", ChatFormatting.RED);
            return;
        }
        List<TiendaConfig.Articulo> lista = lista();
        if (c.conCursor()) {
            if (lista.size() >= SLOTS - 9) {
                mensaje("Esta categoría está llena (45 artículos).", ChatFormatting.RED);
                return;
            }
            TiendaConfig.Articulo nuevo = Tienda.articuloDe(reg(), c.cursor(), esVenta() ? 1 : 10);
            if (idx >= 0) lista.add(idx, nuevo); else lista.add(nuevo);
            jugador.sendSystemMessage(Component.literal("Añadido " + nuevo.cantidad + "x ").withStyle(ChatFormatting.GREEN)
                .append(c.cursor().getHoverName().copy())
                .append(Component.literal(" a " + nuevo.precio + (esVenta() ? " Esencia" : " Almas") + ". Clic encima para cambiar el precio.")
                    .withStyle(ChatFormatting.GREEN)));
        } else if (idx < 0) {
            return;
        } else {
            TiendaConfig.Articulo a = lista.get(idx);
            if (c.delta() != 0) a.precio = Math.max(0, a.precio + c.delta());
            else if (c.tirar()) lista.remove(idx);
            else if (c.tecla(1) && idx > 0) Collections.swap(lista, idx, idx - 1);
            else if (c.tecla(2) && idx < lista.size() - 1) Collections.swap(lista, idx, idx + 1);
            else if (c.tecla(3)) a.cantidad = Math.max(1, a.cantidad - 1);
            else if (c.tecla(4)) a.cantidad = Math.min(99 * 36, a.cantidad + 1);
            else if (c.tecla(5) && esVenta()) a.moneda = a.pagaAlmas() ? "esencia" : "almas";
            else return;
        }
        cfg().save();
        refrescar();
    }

    private void vender(TiendaConfig.Articulo a, boolean todo) {
        ItemStack plantilla = Tienda.crear(reg(), a);
        if (plantilla.isEmpty() || a.cantidad <= 0) return;
        Inventory inv = jugador.getInventory();
        int tienes = Tienda.contar(inv, plantilla);
        int lotes = todo ? tienes / a.cantidad : (tienes >= a.cantidad ? 1 : 0);
        if (lotes == 0) {
            jugador.sendSystemMessage(Component.literal("Necesitas " + a.cantidad + "x ").withStyle(ChatFormatting.RED)
                .append(plantilla.getHoverName().copy()).append(Component.literal(" para vender.").withStyle(ChatFormatting.RED)));
            sonido(false);
            return;
        }
        int quitar = lotes * a.cantidad;
        for (int i = 0; i < Math.min(36, inv.getContainerSize()) && quitar > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!Tienda.coincide(st, plantilla)) continue;
            int n = Math.min(quitar, st.getCount());
            st.shrink(n);
            quitar -= n;
        }
        inv.setChanged();
        int ganado = lotes * Math.max(0, a.precio);
        if (a.pagaAlmas()) Puntos.sumar(jugador, ganado, 0); else Puntos.sumar(jugador, 0, ganado);
        jugador.sendSystemMessage(Component.literal("Vendido: " + lotes * a.cantidad + "x ").withStyle(ChatFormatting.GREEN)
            .append(plantilla.getHoverName().copy())
            .append(Component.literal(" por " + ganado + (a.pagaAlmas() ? " Almas" : " Esencia")).withStyle(ChatFormatting.GREEN)));
        sonido(true);
        refrescar();
    }

    private void comprar(TiendaConfig.Articulo a, int modo) {
        ItemStack stack = Tienda.crear(reg(), a);
        if (stack.isEmpty()) return;
        if (Tienda.bloqueadoPorEpisodio(stack)) {
            mensaje("Ese objeto está bloqueado en este episodio.", ChatFormatting.RED);
            return;
        }
        Puntos.Saldo s = Puntos.saldo(jugador);
        int almasAntes = s.almas, esenciaAntes = s.esencia;
        if (!Puntos.cobrar(jugador, Math.max(0, a.precio), modo)) {
            mensaje(switch (modo) {
                case 0 -> "No tienes suficientes Almas.";
                case 1 -> "No tienes suficiente Esencia.";
                default -> "No te alcanzan los puntos.";
            }, ChatFormatting.RED);
            sonido(false);
            return;
        }
        Component nombre = stack.getHoverName();
        int cantidad = stack.getCount();
        jugador.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY); // si no cabe, al suelo
        String pagado = (almasAntes - s.almas > 0 ? (almasAntes - s.almas) + " Almas" : "")
            + (almasAntes - s.almas > 0 && esenciaAntes - s.esencia > 0 ? " + " : "")
            + (esenciaAntes - s.esencia > 0 ? (esenciaAntes - s.esencia) + " Esencia" : "");
        jugador.sendSystemMessage(Component.literal("Comprado: " + cantidad + "x ").withStyle(ChatFormatting.GREEN)
            .append(nombre.copy())
            .append(Component.literal(pagado.isEmpty() ? "" : " por " + pagado).withStyle(ChatFormatting.GREEN)));
        sonido(true);
        refrescar();
    }
}
