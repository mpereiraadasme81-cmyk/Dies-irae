package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Tienda;
import net.diesirae.tienda.config.TiendaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

import java.util.Collections;
import java.util.List;

/** Las pestañas de la tienda: crear, renombrar, icono, compra/venta, mover y borrar. */
public class CategoriasMenu extends Pantalla {
    public CategoriasMenu(int id, Inventory inv, ServerPlayer jugador) {
        super(id, inv, jugador);
        refrescar();
    }

    public static void abrir(ServerPlayer p) {
        if (!DiesIraeTienda.esAdmin(p)) return;
        Pantalla.abrir(p, Component.literal("Categorías de la tienda"), (id, inv) -> new CategoriasMenu(id, inv, p));
    }

    private void guardar() {
        DiesIraeTienda.config().save();
        Tienda.limpiarCache();
        refrescar();
    }

    @Override
    public boolean usaObjetos() {
        return true;
    }

    @Override
    protected void rellenar() {
        List<TiendaConfig.Categoria> cats = DiesIraeTienda.config().categorias;
        poner(0, icono("minecraft:arrow", linea("Volver", ChatFormatting.YELLOW)), c -> AdminMenu.abrir(jugador));
        poner(4, icono("minecraft:writable_book", linea("Cómo se usa", ChatFormatting.GOLD, ChatFormatting.BOLD),
            linea("Clic izquierdo: renombrar", ChatFormatting.GRAY),
            linea("Clic derecho: compra / venta", ChatFormatting.GRAY),
            linea("Objeto (cursor o elegido en tu inventario) encima: nuevo icono", ChatFormatting.GRAY),
            linea("Tecla 1 / 2: mover a izq / der", ChatFormatting.GRAY),
            linea("Shift+clic: editar sus artículos", ChatFormatting.GRAY),
            linea("Q: borrar (con sus artículos)", ChatFormatting.GRAY),
            linea("Máximo " + TiendaMenu.MAX_CATEGORIAS + " pestañas", ChatFormatting.DARK_GRAY)), null);
        if (cats.size() < TiendaMenu.MAX_CATEGORIAS) {
            poner(8, icono("minecraft:lime_dye", linea("Nueva categoría", ChatFormatting.GREEN, ChatFormatting.BOLD),
                linea("Clic: de compra · Clic derecho: de venta", ChatFormatting.GRAY)), c -> {
                boolean venta = c.derecho();
                Entrada.pedir(jugador, "Nombre de la nueva categoría" + (venta ? " de venta" : "") + ":", v -> {
                    if (v != null && !v.isBlank()) {
                        cats.add(new TiendaConfig.Categoria(v, venta ? "minecraft:emerald" : "minecraft:chest", venta));
                        DiesIraeTienda.config().save();
                        mensaje("Categoría \"" + v + "\" creada. Pon un objeto encima para cambiar su icono.", ChatFormatting.GREEN);
                    }
                    abrir(jugador);
                });
            });
        }
        filaRelleno(0);

        for (int i = 0; i < cats.size(); i++) {
            TiendaConfig.Categoria cat = cats.get(i);
            final int idx = i;
            poner(19 + i, icono(cat.icono, linea((i + 1) + ". " + cat.nombre, ChatFormatting.YELLOW, ChatFormatting.BOLD),
                linea(cat.venta ? "Venta: los jugadores venden aquí" : "Compra: los jugadores compran aquí", cat.venta ? ChatFormatting.GREEN : ChatFormatting.AQUA),
                linea(cat.articulos.size() + " artículos", ChatFormatting.GRAY)), c -> {
                if (c.conCursor()) {
                    cat.icono = AdminMenu.id(c.cursor());
                } else if (c.izquierdo()) {
                    Entrada.pedir(jugador, "Nuevo nombre para \"" + cat.nombre + "\":", v -> {
                        if (v != null && !v.isBlank()) {
                            cat.nombre = v;
                            DiesIraeTienda.config().save();
                        }
                        abrir(jugador);
                    });
                    return;
                } else if (c.derecho()) {
                    cat.venta = !cat.venta;
                } else if (c.shift()) {
                    Tienda.abrir(jugador, idx, true);
                    return;
                } else if (c.tecla(1) && idx > 0) {
                    Collections.swap(cats, idx, idx - 1);
                } else if (c.tecla(2) && idx < cats.size() - 1) {
                    Collections.swap(cats, idx, idx + 1);
                } else if (c.tirar()) {
                    cats.remove(idx);
                    mensaje("Categoría \"" + cat.nombre + "\" borrada.", ChatFormatting.YELLOW);
                } else {
                    return;
                }
                guardar();
            });
        }
        filaRelleno(5);
    }
}
