package net.diesirae.hud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.Identifier;

/** Mod de cliente de Dies Irae: dibuja el panel del Ojo del Juicio con las stats que manda el servidor. */
public class DiesIraeHud implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.clientboundPlay().register(StatsRivalPayload.TYPE, StatsRivalPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(StatsRivalPayload.TYPE, (payload, context) -> PanelRival.actualizar(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PanelRival.actualizar(StatsRivalPayload.oculto()));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("diesirae", "stats_rival"), PanelRival::dibujar);
    }
}
