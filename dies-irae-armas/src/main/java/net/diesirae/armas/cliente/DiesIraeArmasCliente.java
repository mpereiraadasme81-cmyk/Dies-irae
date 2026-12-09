package net.diesirae.armas.cliente;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.diesirae.armas.ojo.StatsRivalPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class DiesIraeArmasCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(ArmasRegistro.CADENA, CadenaRenderer::new);
        EntityRenderers.register(ArmasRegistro.DISCO, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        // Panel del Ojo del Juicio (el tipo de paquete ya lo registra el lado comun).
        ClientPlayNetworking.registerGlobalReceiver(StatsRivalPayload.TYPE, (payload, context) -> PanelRival.actualizar(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PanelRival.actualizar(StatsRivalPayload.oculto()));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("diesirae", "ojo_del_juicio"), PanelRival::dibujar);
    }
}
