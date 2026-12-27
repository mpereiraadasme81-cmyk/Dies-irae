package net.diesirae.raideos.registro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Paquetes de la pantalla del registro. */
public final class RegistroPaquetes {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private RegistroPaquetes() {}

    /** Lo que ve el cliente. */
    public static final class Datos {
        public String titulo;
        public int revision;
        /** Hora del servidor, para que "hace 5 min" no dependa del reloj del jugador. */
        public long ahora;
        public List<Entrada> entradas;

        public byte[] comprimir() {
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                    gz.write(GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
                }
                return out.toByteArray();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        public static Datos leer(byte[] datos) throws IOException {
            try (InputStreamReader r = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(datos)), StandardCharsets.UTF_8)) {
                return GSON.fromJson(r, Datos.class);
            }
        }
    }

    /** Cliente -> servidor. revision -1: abre mi registro; si no, "tengo esta revision, manda si hay algo nuevo". */
    public record Pedir(int revision) implements CustomPacketPayload {
        public static final Type<Pedir> TYPE = new Type<>(Identifier.fromNamespaceAndPath("diesirae", "registro_pedir"));
        public static final StreamCodec<ByteBuf, Pedir> CODEC = ByteBufCodecs.VAR_INT.map(Pedir::new, Pedir::revision);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Servidor -> cliente: {@link Datos} en JSON con gzip. abrir = false si es solo un refresco. */
    public record Ver(boolean abrir, byte[] datos) implements CustomPacketPayload {
        public static final Type<Ver> TYPE = new Type<>(Identifier.fromNamespaceAndPath("diesirae", "registro_ver"));
        public static final StreamCodec<ByteBuf, Ver> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, Ver::abrir, ByteBufCodecs.byteArray(1 << 20), Ver::datos, Ver::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
