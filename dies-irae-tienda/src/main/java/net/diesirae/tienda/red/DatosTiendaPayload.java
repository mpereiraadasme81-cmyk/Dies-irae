package net.diesirae.tienda.red;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Servidor -> cliente: todo lo que la pantalla propia necesita para dibujar la tienda. Se manda al abrir
 * (abrir = true) y despues de cada compra/venta para actualizar saldos (abrir = false).
 */
public record DatosTiendaPayload(boolean abrir, String titulo, int almas, int esencia, int esenciaPorAlma,
                                 boolean mostrarEsencia, int categoriaInicial, List<Categoria> categorias)
    implements CustomPacketPayload {

    public record Articulo(ItemStack objeto, int precio, boolean pagaAlmas, boolean bloqueado, int tienes) {}

    public record Categoria(String nombre, ItemStack icono, boolean venta, List<Articulo> articulos) {}

    public static final Type<DatosTiendaPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("diesirae", "tienda_datos"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DatosTiendaPayload> CODEC =
        CustomPacketPayload.codec(DatosTiendaPayload::escribir, DatosTiendaPayload::leer);

    private void escribir(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(abrir);
        buf.writeUtf(titulo, 128);
        buf.writeVarInt(almas);
        buf.writeVarInt(esencia);
        buf.writeVarInt(esenciaPorAlma);
        buf.writeBoolean(mostrarEsencia);
        buf.writeVarInt(categoriaInicial);
        buf.writeVarInt(categorias.size());
        for (Categoria c : categorias) {
            buf.writeUtf(c.nombre(), 128);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.icono());
            buf.writeBoolean(c.venta());
            buf.writeVarInt(c.articulos().size());
            for (Articulo a : c.articulos()) {
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, a.objeto());
                buf.writeVarInt(a.precio());
                buf.writeBoolean(a.pagaAlmas());
                buf.writeBoolean(a.bloqueado());
                buf.writeVarInt(a.tienes());
            }
        }
    }

    private static DatosTiendaPayload leer(RegistryFriendlyByteBuf buf) {
        boolean abrir = buf.readBoolean();
        String titulo = buf.readUtf(128);
        int almas = buf.readVarInt(), esencia = buf.readVarInt(), k = buf.readVarInt();
        boolean mostrar = buf.readBoolean();
        int inicial = buf.readVarInt();
        int n = buf.readVarInt();
        List<Categoria> cats = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String nombre = buf.readUtf(128);
            ItemStack icono = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            boolean venta = buf.readBoolean();
            int m = buf.readVarInt();
            List<Articulo> arts = new ArrayList<>();
            for (int j = 0; j < m; j++) {
                arts.add(new Articulo(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readBoolean(),
                    buf.readBoolean(), buf.readVarInt()));
            }
            cats.add(new Categoria(nombre, icono, venta, arts));
        }
        return new DatosTiendaPayload(abrir, titulo, almas, esencia, k, mostrar, inicial, cats);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
