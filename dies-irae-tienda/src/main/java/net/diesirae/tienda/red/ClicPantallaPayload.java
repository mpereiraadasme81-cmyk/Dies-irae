package net.diesirae.tienda.red;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Cliente -> servidor: clic en una casilla de un menu dibujado con la pantalla propia.
 * tipo: 0 clic, 1 shift+clic, 2 tecla numerica (boton = tecla-1), 3 Q. inventario: hueco del inventario elegido
 * como "cursor" (-1 ninguno).
 */
public record ClicPantallaPayload(int id, int slot, int boton, int tipo, int inventario) implements CustomPacketPayload {
    public static final int CLIC = 0, SHIFT = 1, TECLA = 2, TIRAR = 3;

    public static final Type<ClicPantallaPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("diesirae", "tienda_clic"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClicPantallaPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ClicPantallaPayload::id,
        ByteBufCodecs.VAR_INT, ClicPantallaPayload::slot,
        ByteBufCodecs.VAR_INT, ClicPantallaPayload::boton,
        ByteBufCodecs.VAR_INT, ClicPantallaPayload::tipo,
        ByteBufCodecs.VAR_INT, ClicPantallaPayload::inventario,
        ClicPantallaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
