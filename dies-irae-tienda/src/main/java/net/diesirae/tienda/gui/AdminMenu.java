package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Tienda;
import net.diesirae.tienda.config.TiendaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * /tienda admin: todo lo de la tienda en un menu. Fila 1: accesos (articulos, categorias, mobs, estadisticas,
 * ranking). Fila 2: interfaz (titulos, relleno, iconos). Filas 3-4: numeros (clic izq/der +-1, shift +-10).
 */
public class AdminMenu extends Pantalla {
    public AdminMenu(int id, Inventory inv, ServerPlayer jugador) {
        super(id, inv, jugador);
        refrescar();
    }

    public static void abrir(ServerPlayer p) {
        if (!DiesIraeTienda.esAdmin(p)) return;
        Pantalla.abrir(p, Component.literal("Administración de la tienda"), (id, inv) -> new AdminMenu(id, inv, p));
    }

    private TiendaConfig cfg() {
        return DiesIraeTienda.config();
    }

    private void guardar() {
        cfg().save();
        Tienda.limpiarCache();
        refrescar();
    }

    @Override
    public boolean usaObjetos() {
        return true;
    }

    @Override
    protected void rellenar() {
        var ui = cfg().interfaz;
        poner(4, icono("minecraft:command_block", linea("Administración de la tienda", ChatFormatting.GOLD, ChatFormatting.BOLD),
            linea("Todo se guarda al momento en", ChatFormatting.GRAY),
            linea("config/dies-irae-tienda.json", ChatFormatting.DARK_GRAY)), null);
        filaRelleno(0);

        // ---- fila 1: accesos
        poner(10, icono("minecraft:chest", linea("Editar artículos", ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Abre la tienda en modo edición:", ChatFormatting.GRAY),
            linea("añadir, precios, cantidades, mover, quitar", ChatFormatting.GRAY)), c -> Tienda.abrir(jugador, 0, true));
        poner(11, icono("minecraft:bookshelf", linea("Categorías (pestañas)", ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Crear, renombrar, icono, mover, borrar,", ChatFormatting.GRAY),
            linea("compra o venta", ChatFormatting.GRAY)), c -> CategoriasMenu.abrir(jugador));
        poner(12, icono("minecraft:zombie_head", linea("Esencia por mob", ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Qué mobs (jefes) dan Esencia y cuánta", ChatFormatting.GRAY)), c -> MobsMenu.abrir(jugador));
        poner(14, icono(ui.iconoPuntos, linea("Ver la tienda como jugador", ChatFormatting.YELLOW, ChatFormatting.BOLD)), c -> Tienda.abrir(jugador, 0, false));
        poner(15, icono(ui.iconoRanking, linea("Tabla de posiciones", ChatFormatting.YELLOW, ChatFormatting.BOLD)), c -> RankingMenu.abrir(jugador));
        poner(16, icono(cfg().tiendaAbierta ? "minecraft:lime_dye" : "minecraft:red_dye",
            linea(cfg().tiendaAbierta ? "Tienda ABIERTA" : "Tienda CERRADA", cfg().tiendaAbierta ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD),
            linea("Clic para " + (cfg().tiendaAbierta ? "cerrarla" : "abrirla") + " a los jugadores", ChatFormatting.GRAY)), c -> {
            cfg().tiendaAbierta = !cfg().tiendaAbierta;
            guardar();
        });

        // ---- fila 2: interfaz
        texto(19, "minecraft:name_tag", "Título de la tienda", ui.tituloTienda, v -> ui.tituloTienda = v);
        texto(20, "minecraft:name_tag", "Título de estadísticas", ui.tituloEstadisticas, v -> ui.tituloEstadisticas = v);
        texto(21, "minecraft:name_tag", "Título del ranking", ui.tituloRanking, v -> ui.tituloRanking = v);
        objeto(22, "Relleno de los menús", ui.relleno, v -> ui.relleno = v);
        objeto(23, "Botón de tus puntos", ui.iconoPuntos, v -> ui.iconoPuntos = v);
        objeto(24, "Botón del ranking", ui.iconoRanking, v -> ui.iconoRanking = v);
        objeto(25, "Icono de las Almas", ui.iconoAlmas, v -> ui.iconoAlmas = v);
        objeto(26, "Icono de la Esencia", ui.iconoEsencia, v -> ui.iconoEsencia = v);
        poner(18, icono(ui.mostrarPrecioEsencia ? "minecraft:amethyst_shard" : "minecraft:gray_dye",
            linea("Precio en Esencia: " + (ui.mostrarPrecioEsencia ? "visible" : "oculto"), ChatFormatting.AQUA, ChatFormatting.BOLD),
            linea("Clic para cambiar", ChatFormatting.GRAY)), c -> {
            ui.mostrarPrecioEsencia = !ui.mostrarPrecioEsencia;
            guardar();
        });

        // ---- filas 3-4: como se ganan los puntos y cambio
        numero(28, "minecraft:soul_lantern", "1 Alma = X Esencia", c -> c.esenciaPorAlma, (c, n) -> c.esenciaPorAlma = Math.max(1, n));
        numero(29, "minecraft:netherite_sword", "Almas por kill", c -> c.almasPorKill, (c, n) -> c.almasPorKill = n);
        numero(30, "minecraft:skeleton_skull", "Almas que pierde la víctima", c -> c.almasQuePierdeLaVictima, (c, n) -> c.almasQuePierdeLaVictima = n);
        numero(31, "minecraft:clock", "Minutos sin Almas al repetir víctima", c -> c.minutosSinPuntosMismaVictima, (c, n) -> c.minutosSinPuntosMismaVictima = n);
        numero(32, "minecraft:rotten_flesh", "Esencia por mob normal", c -> c.esenciaMobHostil, (c, n) -> c.esenciaMobHostil = n);
        poner(33, icono("minecraft:spawner", linea("Mobs de spawner dan Esencia: " + (cfg().spawnersDanPuntos ? "sí" : "no"), ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Clic para cambiar", ChatFormatting.GRAY)), c -> {
            cfg().spawnersDanPuntos = !cfg().spawnersDanPuntos;
            guardar();
        });
        poner(34, icono("minecraft:repeating_command_block", linea("Recargar el archivo de config", ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Por si lo editaste a mano", ChatFormatting.GRAY)), c -> {
            DiesIraeTienda.recargarConfig();
            mensaje("Config de la tienda recargada.", ChatFormatting.GREEN);
            refrescar();
        });
        filaRelleno(5);
    }

    private void numero(int slot, String icono, String nombre, Function<TiendaConfig, Integer> leer, BiConsumer<TiendaConfig, Integer> poner) {
        poner(slot, icono(icono, linea(nombre + ": " + leer.apply(cfg()), ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Clic izq/der: +1 / -1", ChatFormatting.GRAY),
            linea("Shift+clic izq/der: +10 / -10", ChatFormatting.GRAY)), c -> {
            if (c.delta() == 0) return;
            poner.accept(cfg(), Math.max(0, leer.apply(cfg()) + c.delta()));
            guardar();
        });
    }

    private void texto(int slot, String icono, String nombre, String actual, Consumer<String> poner) {
        poner(slot, icono(icono, linea(nombre, ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Ahora: " + actual, ChatFormatting.WHITE),
            linea("Clic para escribir uno nuevo", ChatFormatting.GRAY)), c ->
            Entrada.pedir(jugador, "Nuevo " + nombre.toLowerCase() + ":", v -> {
                if (v != null && !v.isBlank()) {
                    poner.accept(v);
                    cfg().save();
                    mensaje(nombre + ": " + v, ChatFormatting.GREEN);
                }
                abrir(jugador);
            }));
    }

    private void objeto(int slot, String nombre, String actual, Consumer<String> poner) {
        poner(slot, icono(actual, linea(nombre, ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Ahora: " + actual, ChatFormatting.WHITE),
            linea("Pon encima un objeto (cursor, o elígelo", ChatFormatting.GRAY),
            linea("en tu inventario y haz clic) para cambiarlo", ChatFormatting.GRAY)), c -> {
            if (!c.conCursor()) return;
            poner.accept(BuiltInRegistries.ITEM.getKey(c.cursor().getItem()).toString());
            guardar();
        });
    }

    /** Id del objeto del cursor (para iconos). */
    static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }
}
