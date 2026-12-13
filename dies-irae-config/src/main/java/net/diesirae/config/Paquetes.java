package net.diesirae.config;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Paquetes del menu. Los datos van en JSON comprimido con gzip. */
public final class Paquetes {
    private Paquetes() {}

    /** Cliente -> servidor: "abreme el menu" (tecla). */
    public record PedirMenu() implements CustomPacketPayload {
        public static final PedirMenu INSTANCIA = new PedirMenu();
        public static final Type<PedirMenu> TYPE = new Type<>(Identifier.fromNamespaceAndPath("diesirae", "config_pedir"));
        public static final StreamCodec<ByteBuf, PedirMenu> CODEC = StreamCodec.unit(INSTANCIA);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Servidor -> cliente: las configs.
     * {"entradas": [{"id","nombre","nota","mapas":[...],"ayuda":{...},"json":{...}}], "mensaje", "ok", "guardado"}
     */
    public record Menu(byte[] datos) implements CustomPacketPayload {
        public static final Type<Menu> TYPE = new Type<>(Identifier.fromNamespaceAndPath("diesirae", "config_menu"));
        public static final StreamCodec<ByteBuf, Menu> CODEC =
            ByteBufCodecs.byteArray(1 << 20).map(Menu::new, Menu::datos);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Cliente -> servidor: {"id": "armas", "json": {...}} */
    public record Guardar(byte[] datos) implements CustomPacketPayload {
        public static final Type<Guardar> TYPE = new Type<>(Identifier.fromNamespaceAndPath("diesirae", "config_guardar"));
        public static final StreamCodec<ByteBuf, Guardar> CODEC =
            ByteBufCodecs.byteArray(30_000).map(Guardar::new, Guardar::datos);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
