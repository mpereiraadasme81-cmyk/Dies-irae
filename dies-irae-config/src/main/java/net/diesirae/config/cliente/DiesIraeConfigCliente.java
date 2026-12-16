package net.diesirae.config.cliente;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.diesirae.config.Archivos;
import net.diesirae.config.DiesIraeConfig;
import net.diesirae.config.Paquetes;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Abre el menu cuando llega del servidor y registra la tecla (sin asignar por defecto, se pone en Controles). */
public class DiesIraeConfigCliente implements ClientModInitializer {
    private static KeyMapping tecla;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category categoria = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("diesirae", "diesirae"));
        tecla = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dies-irae-config.menu",
            InputConstants.UNKNOWN.getValue() /* sin tecla (en 26.4 es 0, no -1) */, categoria));

        ClientTickEvents.END_CLIENT_TICK.register(cliente -> {
            // La version 0.1.0 creaba la tecla con -1, que en 26.4 crashea al entrar al mundo; si quedo guardada
            // asi en options.txt, se deja sin asignar.
            if (KeyMappingHelper.getBoundKeyOf(tecla).getValue() < 0) {
                tecla.setKey(InputConstants.UNKNOWN);
                KeyMapping.resetMapping();
                cliente.options.save();
            }
            while (tecla.consumeClick()) {
                if (cliente.player == null) continue;
                if (ClientPlayNetworking.canSend(Paquetes.PedirMenu.TYPE)) {
                    ClientPlayNetworking.send(Paquetes.PedirMenu.INSTANCIA);
                } else {
                    cliente.player.sendSystemMessage(Component.literal(
                        "Este servidor no tiene el mod Dies Irae - Configuración.").withStyle(ChatFormatting.RED));
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Paquetes.Menu.TYPE, (payload, context) -> {
            JsonObject datos;
            try {
                datos = Archivos.descomprimir(payload.datos());
            } catch (Exception e) {
                DiesIraeConfig.LOGGER.error("Menu de config ilegible", e);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() instanceof PantallaConfig abierta) abierta.recibir(datos);
            else if (!datos.has("guardado")) mc.gui.setScreen(new PantallaConfig(datos));
        });
    }
}
