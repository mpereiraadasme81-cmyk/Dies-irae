package net.diesirae.armas.cliente;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class DiesIraeArmasCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ArmasRegistro.CADENA, CadenaRenderer::new);
    }
}
