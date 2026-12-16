package net.diesirae.aldeanos.cliente;

import net.diesirae.aldeanos.CambiarTradeosPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;

/** Añade el boton "Cambiar tradeos" encima de la pantalla de comercio de los aldeanos. */
public class DiesIraeAldeanosCliente implements ClientModInitializer {
    // Tamaño de la textura de la pantalla de comercio vanilla.
    private static final int ANCHO_GUI = 276;
    private static final int ALTO_GUI = 166;
    private static final int ANCHO_BOTON = 104;

    private static final Tooltip AYUDA = Tooltip.create(Component.literal(
        "Genera tradeos nuevos para este aldeano.\nSolo funciona si nadie ha comerciado con el todavia."));
    private static final Tooltip FIJOS = Tooltip.create(Component.literal(
        "Alguien ya comercio con este aldeano: normalmente sus tradeos estan fijos."));

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((cliente, pantalla, ancho, alto) -> {
            if (!(pantalla instanceof MerchantScreen comercio)) return;
            MerchantMenu menu = comercio.getMenu();

            int izquierda = (ancho - ANCHO_GUI) / 2;
            int arriba = (alto - ALTO_GUI) / 2;
            Button boton = Button.builder(Component.literal("Cambiar tradeos"),
                    b -> ClientPlayNetworking.send(CambiarTradeosPayload.INSTANCIA))
                .bounds(izquierda + ANCHO_GUI - ANCHO_BOTON, arriba - 22, ANCHO_BOTON, 20)
                .tooltip(AYUDA)
                .build();
            // La pantalla se abre ANTES de que llegue el paquete con los tradeos, asi que al iniciar
            // showProgressBar() todavia es false. Se comprueba en cada tick y se pone el boton cuando toca.
            ScreenEvents.afterTick(pantalla).register(p -> {
                var widgets = Screens.getWidgets(p);
                // Sin el mod en el servidor el boton no haria nada.
                // Los comerciantes errantes no tienen barra de experiencia ni profesion: no se tocan.
                boolean mostrar = ClientPlayNetworking.canSend(CambiarTradeosPayload.TYPE) && menu.showProgressBar();
                if (mostrar && !widgets.contains(boton)) widgets.add(boton);
                else if (!mostrar && widgets.contains(boton)) widgets.remove(boton);
                boton.setTooltip(yaComercio(menu) ? FIJOS : AYUDA);
            });
        });
    }

    private static boolean yaComercio(MerchantMenu menu) {
        if (menu.getTraderXp() > 0) return true;
        for (MerchantOffer oferta : menu.getOffers()) {
            if (oferta.getUses() > 0) return true;
        }
        return false;
    }
}
