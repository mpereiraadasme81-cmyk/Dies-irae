package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Puntos;
import net.diesirae.tienda.Tienda;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;

/** Todos los jugadores que han entrado al servidor, ordenados por kills, Almas, Esencia, jefes o valor total. */
public class RankingMenu extends Pantalla {
    public enum Orden {
        KILLS("Kills", "minecraft:netherite_sword", s -> s.kills),
        ALMAS("Almas", "minecraft:soul_lantern", s -> s.almas),
        ESENCIA("Esencia", "minecraft:amethyst_shard", s -> s.esencia),
        JEFES("Jefes", "minecraft:dragon_head", s -> s.jefes),
        VALOR("Valor total", "minecraft:gold_ingot", Puntos::valor);

        final String nombre;
        final String icono;
        final ToLongFunction<Puntos.Saldo> valor;

        Orden(String nombre, String icono, ToLongFunction<Puntos.Saldo> valor) {
            this.nombre = nombre;
            this.icono = icono;
            this.valor = valor;
        }
    }

    private static final int POR_PAGINA = 45;
    private Orden orden = Orden.KILLS;
    private int pagina = 0;

    public RankingMenu(int id, Inventory inv, ServerPlayer jugador) {
        super(id, inv, jugador);
        refrescar();
    }

    public static void abrir(ServerPlayer p) {
        Pantalla.abrir(p, Component.literal(DiesIraeTienda.config().interfaz.tituloRanking), (id, inv) -> new RankingMenu(id, inv, p));
    }

    static List<Map.Entry<String, Puntos.Saldo>> ordenados(Orden orden) {
        List<Map.Entry<String, Puntos.Saldo>> l = new ArrayList<>(Puntos.todos().entrySet());
        l.sort(Comparator.<Map.Entry<String, Puntos.Saldo>>comparingLong(e -> orden.valor.applyAsLong(e.getValue())).reversed()
            .thenComparing(e -> e.getValue().nombre == null ? "" : e.getValue().nombre.toLowerCase()));
        return l;
    }

    /** Puesto (desde 1) de un jugador. */
    static int posicion(UUID uuid, Orden orden) {
        List<Map.Entry<String, Puntos.Saldo>> l = ordenados(orden);
        for (int i = 0; i < l.size(); i++) if (l.get(i).getKey().equals(uuid.toString())) return i + 1;
        return l.size() + 1;
    }

    @Override
    protected void rellenar() {
        List<Map.Entry<String, Puntos.Saldo>> l = ordenados(orden);
        int paginas = Math.max(1, (l.size() + POR_PAGINA - 1) / POR_PAGINA);
        if (pagina >= paginas) pagina = paginas - 1;

        Orden[] todos = Orden.values();
        for (int i = 0; i < todos.length; i++) {
            Orden o = todos[i];
            boolean actual = o == orden;
            var it = icono(o.icono, linea("Ordenar por " + o.nombre, actual ? ChatFormatting.GOLD : ChatFormatting.YELLOW, ChatFormatting.BOLD),
                linea(actual ? "Orden actual" : "Clic para ordenar", ChatFormatting.GRAY));
            if (actual) it.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            poner(i, it, c -> {
                orden = o;
                pagina = 0;
                refrescar();
            });
        }
        int pos = posicion(jugador.getUUID(), orden);
        poner(5, icono("minecraft:arrow", linea("Volver a la tienda", ChatFormatting.YELLOW)), c -> Tienda.abrir(jugador, 0, false));
        poner(6, conTexto(EstadisticasMenu.cabeza(jugador, jugador.getUUID(), jugador.getScoreboardName()),
            linea("Tu puesto: #" + pos, ChatFormatting.GOLD, ChatFormatting.BOLD),
            List.of(linea("de " + l.size() + " jugadores, por " + orden.nombre, ChatFormatting.GRAY),
                linea("Clic: tus estadísticas", ChatFormatting.DARK_GRAY))), c -> EstadisticasMenu.abrir(jugador, jugador.getUUID()));
        if (pagina > 0) poner(7, icono("minecraft:spectral_arrow", linea("Página anterior", ChatFormatting.YELLOW)), c -> {
            pagina--;
            refrescar();
        });
        if (pagina < paginas - 1) poner(8, icono("minecraft:spectral_arrow", linea("Página siguiente (" + (pagina + 2) + "/" + paginas + ")", ChatFormatting.YELLOW)), c -> {
            pagina++;
            refrescar();
        });
        filaRelleno(0);

        for (int i = 0; i < POR_PAGINA; i++) {
            int n = pagina * POR_PAGINA + i;
            if (n >= l.size()) break;
            var e = l.get(n);
            Puntos.Saldo s = e.getValue();
            UUID uuid = UUID.fromString(e.getKey());
            ChatFormatting color = n == 0 ? ChatFormatting.GOLD : n == 1 ? ChatFormatting.WHITE : n == 2 ? ChatFormatting.RED : ChatFormatting.YELLOW;
            var cabeza = conTexto(EstadisticasMenu.cabeza(jugador, uuid, s.nombre),
                linea("#" + (n + 1) + " " + s.nombre, color, ChatFormatting.BOLD),
                List.of(linea(orden.nombre + ": " + orden.valor.applyAsLong(s), ChatFormatting.GOLD),
                    linea("Kills " + s.kills + " · Muertes " + s.muertes + " · K/D " + s.kd(), ChatFormatting.GRAY),
                    linea(s.almas + " Almas · " + s.esencia + " Esencia · " + s.jefes + " jefes", ChatFormatting.GRAY),
                    linea("Clic: ver estadísticas", ChatFormatting.DARK_GRAY)));
            if (n < 3) cabeza.setCount(1);
            poner(9 + i, cabeza, c -> EstadisticasMenu.abrir(jugador, uuid));
        }
    }
}
