package net.diesirae.tienda.red;

import net.diesirae.tienda.DiesIraeTienda;
import net.diesirae.tienda.Puntos;
import net.diesirae.tienda.Tienda;
import net.diesirae.tienda.config.TiendaConfig;
import net.diesirae.tienda.gui.EstadisticasMenu;
import net.diesirae.tienda.gui.RankingMenu;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Lado servidor de la pantalla propia: decide si el jugador la tiene, le manda los datos y atiende sus clics. */
public final class RedTienda {
    private RedTienda() {}

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(DatosTiendaPayload.TYPE, DatosTiendaPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(AccionTiendaPayload.TYPE, AccionTiendaPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AccionTiendaPayload.TYPE, (payload, ctx) -> atender(ctx.player(), payload));
    }

    /** true si el jugador tiene el mod en el cliente (y puede ver la pantalla propia). */
    public static boolean tienePantalla(ServerPlayer p) {
        return ServerPlayNetworking.canSend(p, DatosTiendaPayload.TYPE);
    }

    public static void enviar(ServerPlayer p, boolean abrir, int categoria) {
        ServerPlayNetworking.send(p, datos(p, abrir, categoria));
    }

    public static DatosTiendaPayload datos(ServerPlayer p, boolean abrir, int categoria) {
        TiendaConfig cfg = DiesIraeTienda.config();
        var reg = p.level().registryAccess();
        List<DatosTiendaPayload.Categoria> cats = new ArrayList<>();
        for (TiendaConfig.Categoria c : cfg.categorias) {
            ItemStack icono = Tienda.crear(reg, c.icono, 1);
            if (icono.isEmpty()) icono = new ItemStack(Items.CHEST);
            List<DatosTiendaPayload.Articulo> arts = new ArrayList<>();
            for (TiendaConfig.Articulo a : c.articulos) {
                ItemStack s = Tienda.crear(reg, a);
                if (s.isEmpty()) {
                    // Mantener los indices iguales que en la config: un hueco vacio que el cliente no dibuja.
                    arts.add(new DatosTiendaPayload.Articulo(ItemStack.EMPTY, 0, false, true, 0));
                    continue;
                }
                arts.add(new DatosTiendaPayload.Articulo(s, a.precio, a.pagaAlmas(), Tienda.bloqueadoPorEpisodio(s),
                    c.venta ? Tienda.contar(p.getInventory(), s) : 0));
            }
            cats.add(new DatosTiendaPayload.Categoria(c.nombre, icono, c.venta, arts));
        }
        Puntos.Saldo s = Puntos.saldo(p);
        return new DatosTiendaPayload(abrir, cfg.interfaz.tituloTienda, s.almas, s.esencia, cfg.esenciaPorAlma,
            cfg.interfaz.mostrarPrecioEsencia, categoria, cats);
    }

    private static void atender(ServerPlayer p, AccionTiendaPayload a) {
        TiendaConfig cfg = DiesIraeTienda.config();
        if (a.accion() == AccionTiendaPayload.ESTADISTICAS) {
            EstadisticasMenu.abrir(p, p.getUUID());
            return;
        }
        if (a.accion() == AccionTiendaPayload.RANKING) {
            RankingMenu.abrir(p);
            return;
        }
        if (!cfg.tiendaAbierta && !DiesIraeTienda.esAdmin(p)) return;
        if (a.categoria() < 0 || a.categoria() >= cfg.categorias.size()) return;
        TiendaConfig.Categoria c = cfg.categorias.get(a.categoria());
        if (a.articulo() < 0 || a.articulo() >= c.articulos.size()) return;
        TiendaConfig.Articulo art = c.articulos.get(a.articulo());
        boolean ok;
        if (c.venta) {
            if (a.accion() != AccionTiendaPayload.VENDER_UNO && a.accion() != AccionTiendaPayload.VENDER_TODO) return;
            ok = Tienda.vender(p, art, a.accion() == AccionTiendaPayload.VENDER_TODO);
        } else {
            if (a.accion() < 0 || a.accion() > 2) return;
            ok = Tienda.comprar(p, art, a.accion());
        }
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
            ok ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7f, ok ? 1.2f : 1.0f);
        enviar(p, false, a.categoria());
    }
}
