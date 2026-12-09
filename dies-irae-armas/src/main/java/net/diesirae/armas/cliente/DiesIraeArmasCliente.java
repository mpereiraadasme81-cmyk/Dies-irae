package net.diesirae.armas.cliente;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class DiesIraeArmasCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(ArmasRegistro.CADENA, CadenaRenderer::new);
    }
}
