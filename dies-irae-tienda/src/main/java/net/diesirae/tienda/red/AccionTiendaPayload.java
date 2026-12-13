package net.diesirae.tienda.red;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Cliente -> servidor: lo que pulso el jugador en la pantalla propia. El servidor lo comprueba todo otra vez
 * (precio, saldo, episodio): el cliente solo dice que articulo y como pagar.
 */
public record AccionTiendaPayload(int accion, int categoria, int articulo) implements CustomPacketPayload {
    public static final int PAGAR_ALMAS = 0, PAGAR_ESENCIA = 1, MEZCLAR = 2, VENDER_UNO = 3, VENDER_TODO = 4,
        ESTADISTICAS = 10, RANKING = 11;

    public static final Type<AccionTiendaPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("diesirae", "tienda_accion"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AccionTiendaPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, AccionTiendaPayload::accion,
        ByteBufCodecs.VAR_INT, AccionTiendaPayload::categoria,
        ByteBufCodecs.VAR_INT, AccionTiendaPayload::articulo,
        AccionTiendaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
