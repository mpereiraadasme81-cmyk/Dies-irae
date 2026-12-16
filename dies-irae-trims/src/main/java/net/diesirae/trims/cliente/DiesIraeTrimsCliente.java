package net.diesirae.trims.cliente;

import net.diesirae.trims.DiesIraeTrims;
import net.diesirae.trims.Recuento;
import net.diesirae.trims.Textos;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

/** Añade al tooltip de cada pieza con trim lo que hace su patron y su material. */
public class DiesIraeTrimsCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ItemTooltipCallback.EVENT.register((stack, contexto, tipo, lineas) -> {
            var trim = stack.get(DataComponents.TRIM);
            if (trim == null || !DiesIraeTrims.config().activado) return;
            Textos.Texto patron = Textos.PATRONES.get(Recuento.id(trim.pattern().getRegisteredName()));
            Textos.Texto material = Textos.MATERIALES.get(Recuento.id(trim.material().getRegisteredName()));
            if (patron == null && material == null) return;
            lineas.add(Component.literal("Efecto del trim (por pieza):").withStyle(ChatFormatting.DARK_AQUA));
            if (patron != null) lineas.add(linea(patron));
            if (material != null) lineas.add(linea(material));
        });
    }

    private static Component linea(Textos.Texto t) {
        return Component.literal(" ◆ " + t.nombre() + ": ").withStyle(ChatFormatting.AQUA)
            .append(Component.literal(t.descripcion().apply(DiesIraeTrims.config())).withStyle(ChatFormatting.GRAY));
    }
}
