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
        // 26.4: los renderers de entidades van a un registro de cliente.
        net.minecraft.resources.ResourceKey<net.minecraft.client.renderer.entity.EntityRendererProvider<?>> clave =
            net.minecraft.resources.ResourceKey.create(net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER,
                net.diesirae.encantamientos.jabalina.Jabalina.ID.identifier());
        net.minecraft.core.Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, clave,
            (net.minecraft.client.renderer.entity.EntityRendererProvider<net.diesirae.encantamientos.jabalina.JabalinaEntity>) JabalinaRenderer::new);
    }
}
