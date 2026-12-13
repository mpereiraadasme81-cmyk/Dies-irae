package net.diesirae.tienda.cliente;

import net.diesirae.tienda.red.DatosTiendaPayload;
import net.diesirae.tienda.red.PantallaPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Lado cliente: recibe los datos de la tienda y de sus menus y abre (o actualiza) las pantallas propias. */
public class DiesIraeTiendaCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(DatosTiendaPayload.TYPE, (datos, ctx) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() instanceof PantallaTienda p) {
                p.actualizar(datos);
            } else if (datos.abrir()) {
                mc.gui.setScreen(new PantallaTienda(datos));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(PantallaPayload.TYPE, (datos, ctx) -> {
            Minecraft mc = Minecraft.getInstance();
            if (datos.cerrar()) {
                if (mc.gui.screen() instanceof PantallaMenu) mc.gui.setScreen(null);
            } else if (mc.gui.screen() instanceof PantallaMenu p) {
                p.actualizar(datos);
            } else {
                mc.gui.setScreen(new PantallaMenu(datos));
            }
        });
    }
}
