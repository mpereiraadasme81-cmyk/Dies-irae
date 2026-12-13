package net.diesirae.encantamientos.cliente;

import net.diesirae.encantamientos.mesa.MesaEncantamientos;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.WritableRegistry;

public class DiesIraeEncantamientosCliente implements ClientModInitializer {
    @Override
    @SuppressWarnings("unchecked")
    public void onInitializeClient() {
        MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
            MesaEncantamientos.MENU, MesaArcanaScreen::new);
    }
}
