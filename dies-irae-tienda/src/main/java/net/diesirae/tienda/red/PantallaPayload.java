package net.diesirae.tienda.red;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Servidor -> cliente: un menu de la tienda (estadisticas, ranking, administracion...) dibujado con la pantalla
 * propia. Los botones siguen viviendo en el servidor; el cliente solo dibuja casillas y devuelve los clics.
 * cerrar = true cierra la pantalla (por ejemplo, cuando se pide un texto por el chat).
 */
public record PantallaPayload(boolean cerrar, int id, Component titulo, boolean conInventario, List<Casilla> casillas)
    implements CustomPacketPayload {

    public record Casilla(int slot, ItemStack objeto, boolean clicable) {}

    public static final Type<PantallaPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("diesirae", "tienda_pantalla"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PantallaPayload> CODEC =
        CustomPacketPayload.codec(PantallaPayload::escribir, PantallaPayload::leer);

    public static PantallaPayload cierre() {
        return new PantallaPayload(true, 0, Component.empty(), false, List.of());
    }

    private void escribir(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(cerrar);
        buf.writeVarInt(id);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, titulo);
        buf.writeBoolean(conInventario);
        buf.writeVarInt(casillas.size());
        for (Casilla c : casillas) {
            buf.writeVarInt(c.slot());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.objeto());
            buf.writeBoolean(c.clicable());
        }
    }

    private static PantallaPayload leer(RegistryFriendlyByteBuf buf) {
        boolean cerrar = buf.readBoolean();
        int id = buf.readVarInt();
        Component titulo = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        boolean inv = buf.readBoolean();
        int n = buf.readVarInt();
        List<Casilla> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(new Casilla(buf.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readBoolean()));
        return new PantallaPayload(cerrar, id, titulo, inv, l);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
