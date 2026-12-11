package net.diesirae.aldeanos;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Cliente -> servidor: "cambia los tradeos del aldeano con el que estoy comerciando". */
public record CambiarTradeosPayload() implements CustomPacketPayload {
    public static final CambiarTradeosPayload INSTANCIA = new CambiarTradeosPayload();
    public static final CustomPacketPayload.Type<CambiarTradeosPayload> TYPE =
        new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("diesirae", "cambiar_tradeos"));
    public static final StreamCodec<ByteBuf, CambiarTradeosPayload> CODEC = StreamCodec.unit(INSTANCIA);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
