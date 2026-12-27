package net.diesirae.raideos.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import net.diesirae.raideos.DiesIraeRaideos;
import net.diesirae.raideos.registro.RegistroPaquetes;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Tecla (K por defecto) y pantalla del registro de propiedad. */
public class RaideosCliente implements ClientModInitializer {
    public static KeyMapping tecla;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category categoria = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("diesirae", "raideos"));
        tecla = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dies-irae-raideos.registro", InputConstants.KEY_K, categoria));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (tecla.consumeClick()) {
                if (mc.player == null) continue;
                if (ClientPlayNetworking.canSend(RegistroPaquetes.Pedir.TYPE)) ClientPlayNetworking.send(new RegistroPaquetes.Pedir(-1));
                else mc.player.sendSystemMessage(Component.literal("Este servidor no tiene el registro de propiedad.").withStyle(ChatFormatting.RED));
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(RegistroPaquetes.Ver.TYPE, (paquete, ctx) -> {
            RegistroPaquetes.Datos datos;
            try {
                datos = RegistroPaquetes.Datos.leer(paquete.datos());
            } catch (Exception e) {
                DiesIraeRaideos.LOGGER.error("Registro ilegible", e);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() instanceof PantallaRegistro abierta) abierta.recibir(datos);
            else if (paquete.abrir()) mc.gui.setScreen(new PantallaRegistro(datos));
        });
    }
}
