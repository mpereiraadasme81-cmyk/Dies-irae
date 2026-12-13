package net.diesirae.tienda.cliente;

import net.diesirae.tienda.red.DatosTiendaPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Lado cliente: recibe los datos de la tienda y abre (o actualiza) la pantalla propia. */
public class DiesIraeTiendaCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(DatosTiendaPayload.TYPE, (datos, ctx) -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.gui.screen() instanceof PantallaTienda p) {
                p.actualizar(datos);
            } else if (datos.abrir()) {
                mc.gui.setScreen(new PantallaTienda(datos));
            }
        });
    }
}
