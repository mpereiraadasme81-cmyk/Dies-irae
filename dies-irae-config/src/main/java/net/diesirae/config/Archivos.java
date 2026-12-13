package net.diesirae.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Utilidades de JSON y de compresion para los paquetes. */
public final class Archivos {
    private Archivos() {}

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static JsonObject leer(Path ruta) throws IOException {
        JsonElement e = JsonParser.parseString(Files.readString(ruta, StandardCharsets.UTF_8));
        if (!e.isJsonObject()) throw new IOException(ruta.getFileName() + " no es un objeto JSON");
        return e.getAsJsonObject();
    }

    public static void escribir(Path ruta, JsonElement json) throws IOException {
        Files.createDirectories(ruta.getParent());
        Path tmp = ruta.resolveSibling(ruta.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(json), StandardCharsets.UTF_8);
        Files.move(tmp, ruta, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    public static byte[] comprimir(JsonElement json) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                gz.write(json.toString().getBytes(StandardCharsets.UTF_8));
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static JsonObject descomprimir(byte[] datos) throws IOException {
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(datos));
             InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }
}
