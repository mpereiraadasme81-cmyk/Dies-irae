package net.diesirae.armas.cliente;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.diesirae.armas.ojo.StatsRivalPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public class DiesIraeArmasCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // 26.4: los renderers de entidades van a un registro de cliente.
        registrarRenderer(ArmasRegistro.CADENA, CadenaRenderer::new);
        registrarRenderer(ArmasRegistro.DISCO, DiscoRenderer::new);
        // Panel del Ojo del Juicio (el tipo de paquete ya lo registra el lado comun).
        ClientPlayNetworking.registerGlobalReceiver(StatsRivalPayload.TYPE, (payload, context) -> PanelRival.actualizar(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PanelRival.actualizar(StatsRivalPayload.oculto()));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("diesirae", "ojo_del_juicio"), PanelRival::dibujar);
        // Aviso en el totem vanilla: ya no salva en PvP (para eso esta el Totem del Juicio).
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, contexto, flag, lineas) -> {
            if (stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING))
                lineas.add(net.minecraft.network.chat.Component.translatable("tooltip.diesirae.totem_vanilla")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        });
    }

    private static <T extends Entity> void registrarRenderer(EntityType<T> tipo, EntityRendererProvider<T> proveedor) {
        ResourceKey<EntityRendererProvider<?>> clave = ResourceKey.create(ClientRegistries.ENTITY_RENDERER,
            BuiltInRegistries.ENTITY_TYPE.getKey(tipo));
        Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, clave, proveedor);
    }
}
