package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Puntos;
import net.diesirae.tienda.Tienda;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.UUID;

/** Kills, muertes, jefes, Almas y Esencia de un jugador (el tuyo o el de otro desde la tabla de posiciones). */
public class EstadisticasMenu extends Pantalla {
    private final UUID objetivo;

    public EstadisticasMenu(int id, Inventory inv, ServerPlayer jugador, UUID objetivo) {
        super(id, inv, jugador);
        this.objetivo = objetivo;
        refrescar();
    }

    public static void abrir(ServerPlayer p, UUID objetivo) {
        Puntos.Saldo s = Puntos.todos().get(objetivo.toString());
        String titulo = objetivo.equals(p.getUUID()) ? DiesIraeTienda.config().interfaz.tituloEstadisticas
            : "Estadísticas de " + (s == null ? "?" : s.nombre);
        Pantalla.abrir(p, Component.literal(titulo), (id, inv) -> new EstadisticasMenu(id, inv, p, objetivo));
    }

    /** Cabeza con la skin del jugador (si esta conectado, al momento; si no, la busca el cliente por nombre). */
    public static ItemStack cabeza(ServerPlayer visor, UUID uuid, String nombre) {
        ItemStack c = new ItemStack(Items.PLAYER_HEAD);
        ServerPlayer online = visor.level().getServer() == null ? null : visor.level().getServer().getPlayerList().getPlayer(uuid);
        c.set(DataComponents.PROFILE, online != null ? ResolvableProfile.createResolved(online.getGameProfile())
            : ResolvableProfile.createUnresolved(nombre));
        return c;
    }

    @Override
    protected void rellenar() {
        var ui = DiesIraeTienda.config().interfaz;
        int k = DiesIraeTienda.config().esenciaPorAlma;
        Puntos.Saldo s = Puntos.todos().get(objetivo.toString());
        if (s == null) s = new Puntos.Saldo();
        int pos = RankingMenu.posicion(objetivo, RankingMenu.Orden.KILLS);

        poner(4, conTexto(cabeza(jugador, objetivo, s.nombre), linea(s.nombre, ChatFormatting.GOLD, ChatFormatting.BOLD),
            java.util.List.of(linea("Puesto #" + pos + " en kills", ChatFormatting.GRAY))), null);
        filaRelleno(0);

        poner(19, icono("minecraft:netherite_sword", linea("Kills: " + s.kills, ChatFormatting.RED, ChatFormatting.BOLD),
            linea("Jugadores que has matado", ChatFormatting.GRAY)), null);
        poner(20, icono("minecraft:skeleton_skull", linea("Muertes: " + s.muertes, ChatFormatting.GRAY, ChatFormatting.BOLD)), null);
        poner(21, icono("minecraft:target", linea("K/D: " + s.kd(), ChatFormatting.YELLOW, ChatFormatting.BOLD),
            linea("Kills divididas entre muertes", ChatFormatting.GRAY)), null);
        poner(23, icono("minecraft:dragon_head", linea("Jefes: " + s.jefes, ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
            linea("Jefes derrotados (o en los que ayudaste)", ChatFormatting.GRAY)), null);
        poner(24, icono(ui.iconoAlmas, linea("Almas: " + s.almas, ChatFormatting.RED, ChatFormatting.BOLD),
            linea("Ganadas en total: " + s.almasGanadas, ChatFormatting.GRAY)), null);
        poner(25, icono(ui.iconoEsencia, linea("Esencia: " + s.esencia, ChatFormatting.AQUA, ChatFormatting.BOLD),
            linea("Ganada en total: " + s.esenciaGanada, ChatFormatting.GRAY)), null);
        poner(31, icono("minecraft:gold_ingot", linea("Valor total: " + Puntos.valor(s) + " Esencia", ChatFormatting.GOLD, ChatFormatting.BOLD),
            linea("Almas × " + k + " + Esencia", ChatFormatting.GRAY)), null);

        poner(45, icono("minecraft:arrow", linea("Volver a la tienda", ChatFormatting.YELLOW)), c -> Tienda.abrir(jugador, 0, false));
        poner(49, icono(ui.iconoRanking, linea("Tabla de posiciones", ChatFormatting.GOLD, ChatFormatting.BOLD)), c -> RankingMenu.abrir(jugador));
        filaRelleno(5);
    }
}
