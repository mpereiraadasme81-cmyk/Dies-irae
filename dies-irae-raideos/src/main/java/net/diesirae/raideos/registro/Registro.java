package net.diesirae.raideos.registro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.diesirae.raideos.DiesIraeRaideos;
import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.RaideosConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Registro de propiedad al estilo del Tribe Log de ARK. Hay uno por clan (o por jugador, si no tiene clan) y se guarda
 * en &lt;mundo&gt;/dies-irae-registro/&lt;id&gt;.json. Todo se llama desde el hilo del servidor.
 */
public final class Registro {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Type LISTA = new TypeToken<List<Entrada>>() {}.getType();
    private static final String CARPETA = "dies-irae-registro";
    /** Tras destruir un nucleo, cuanto se sigue apuntando lo que pasa en esa zona (para ver el saqueo). */
    private static final long MS_RUINA = 60 * 60_000L;

    private static final class Libro {
        List<Entrada> entradas = new ArrayList<>();
        boolean sucio;
        int revision = 1;
    }

    private record Ruina(Nucleos.Nucleo nucleo, long caduca) {}

    private static final Map<String, Libro> LIBROS = new HashMap<>();
    private static final List<Ruina> RUINAS = new ArrayList<>();
    private static Map<UUID, Long> visto = new HashMap<>();
    private static boolean vistoSucio;
    private static Path carpeta;
    private static MinecraftServer servidor;

    private Registro() {}

    public static RaideosConfig.RegistroPropiedad config() {
        return DiesIraeRaideos.config().registro;
    }

    // ------------------------------------------------------------------ de quien es

    /** {id, nombre} del clan segun el mod de reglas, o null. */
    static String[] clan(UUID jugador) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:clan_de");
        if (o instanceof Function<?, ?> f) {
            @SuppressWarnings("unchecked") Function<UUID, String[]> fn = (Function<UUID, String[]>) f;
            return fn.apply(jugador);
        }
        return null;
    }

    public static String idClan(String clan) {
        return "clan-" + clan;
    }

    public static String idJugador(UUID jugador) {
        return "jugador-" + jugador;
    }

    /** En que registro se apuntan las cosas de ese jugador. */
    public static String idDe(UUID jugador) {
        String[] c = clan(jugador);
        return c == null ? idJugador(jugador) : idClan(c[0]);
    }

    /** La base que hay ahi, contando la zona de un nucleo recien destruido. */
    static Nucleos.Nucleo baseEn(Level level, BlockPos pos) {
        Nucleos.Nucleo n = Nucleos.en(level, pos);
        if (n != null || RUINAS.isEmpty()) return n;
        long ahora = System.currentTimeMillis();
        RUINAS.removeIf(r -> r.caduca() < ahora);
        String d = Nucleos.dim(level);
        for (Ruina r : RUINAS) if (r.nucleo().contiene(d, pos)) return r.nucleo();
        return null;
    }

    public static void ruina(Nucleos.Nucleo n) {
        RUINAS.add(new Ruina(n, System.currentTimeMillis() + MS_RUINA));
    }

    // ------------------------------------------------------------------ apuntar

    static Entrada nueva(Entrada.Tipo tipo, Autor autor, String idLibro) {
        Entrada e = new Entrada();
        e.tipo = tipo;
        if (autor != null) {
            e.actor = autor.nombre();
            String[] c = clan(autor.id());
            if (c != null) e.clan = c[1];
        }
        e.ajeno = autor == null || !idDe(autor.id()).equals(idLibro);
        return e;
    }

    static void lugar(Entrada e, Level level, BlockPos pos) {
        e.dim = Nucleos.dim(level);
        e.x = pos.getX();
        e.y = pos.getY();
        e.z = pos.getZ();
    }

    /** Algo que pasa en una base: va al registro del clan del dueno. */
    public static void enBase(Entrada.Tipo tipo, Nucleos.Nucleo base, Level level, BlockPos pos, Autor autor, String objeto) {
        if (base == null || !config().activado) return;
        String id = idDe(base.dueno);
        Entrada e = nueva(tipo, autor, id);
        // Si tu mismo revientas tu muro no es un raideo.
        if (tipo == Entrada.Tipo.DESTRUIDO && !e.ajeno) e.tipo = Entrada.Tipo.DEMOLIDO;
        if (tipo == Entrada.Tipo.ATAQUE && !e.ajeno) return;
        if (e.esConstruccion() && !e.ajeno && !config().construccion) return;
        e.objeto = objeto;
        lugar(e, level, pos);
        apuntar(id, e);
    }

    static void apuntar(String id, Entrada e) {
        if (carpeta == null || !config().activado) return;
        Libro l = libro(id);
        e.t = System.currentTimeMillis();
        e.reloj = servidor == null ? 0 : servidor.overworld().getOverworldClockTime();
        long ventana = Math.max(0, config().minutosAgrupar) * 60_000L;
        if (e.seJunta()) {
            for (int i = l.entradas.size() - 1, vistas = 0; i >= 0 && vistas < 40; i--, vistas++) {
                Entrada o = l.entradas.get(i);
                if (e.t - o.t > ventana) break;
                if (!o.igual(e)) continue;
                l.entradas.remove(i);
                e.n += o.n;
                break;
            }
        }
        l.entradas.add(e);
        recortar(l);
        l.sucio = true;
        l.revision++;
    }

    /** Al llegar al maximo se borra primero la construccion mas vieja: que poner bloques no tape un raideo. */
    private static void recortar(Libro l) {
        int max = Math.max(20, Math.min(2000, config().maxEntradas));
        while (l.entradas.size() > max) {
            int construccion = 0, primera = -1;
            for (int i = 0; i < l.entradas.size(); i++) {
                if (!l.entradas.get(i).esConstruccion()) continue;
                if (primera < 0) primera = i;
                construccion++;
            }
            l.entradas.remove(construccion > max / 3 ? primera : 0);
        }
    }

    /** Pasa el registro de uno a otro (al fundar o disolver un clan). */
    static void mover(String de, String a) {
        if (carpeta == null || de.equals(a)) return;
        Libro origen = libro(de);
        if (origen.entradas.isEmpty()) return;
        Libro destino = libro(a);
        destino.entradas.addAll(origen.entradas);
        destino.entradas.sort(java.util.Comparator.comparingLong(x -> x.t));
        recortar(destino);
        destino.sucio = true;
        destino.revision++;
        origen.entradas = new ArrayList<>();
        origen.sucio = true;
        origen.revision++;
    }

    // ------------------------------------------------------------------ leer

    public static List<Entrada> entradas(String id) {
        return carpeta == null ? List.of() : libro(id).entradas;
    }

    static int revision(String id) {
        return carpeta == null ? 0 : libro(id).revision;
    }

    /** Hasta cuando ha visto el registro ese jugador; null si nunca habia entrado. */
    static Long vistoPor(UUID jugador) {
        return visto.get(jugador);
    }

    static void marcarVisto(UUID jugador) {
        visto.put(jugador, System.currentTimeMillis());
        vistoSucio = true;
    }

    // ------------------------------------------------------------------ archivos

    private static Libro libro(String id) {
        return LIBROS.computeIfAbsent(id, k -> {
            Libro l = new Libro();
            Path f = carpeta.resolve(k + ".json");
            if (Files.exists(f)) {
                try (Reader r = Files.newBufferedReader(f)) {
                    List<Entrada> leidas = GSON.fromJson(r, LISTA);
                    if (leidas != null) for (Entrada e : leidas) if (e != null && e.tipo != null) l.entradas.add(e);
                } catch (IOException | RuntimeException e) {
                    DiesIraeRaideos.LOGGER.error("No se pudo leer {} (se guarda una copia .roto)", f, e);
                    try {
                        Files.move(f, f.resolveSibling(k + ".json.roto"), StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException ignorado) {
                        // Sin copia: se empieza de cero igualmente.
                    }
                }
            }
            return l;
        });
    }

    public static void cargar(MinecraftServer server) {
        servidor = server;
        carpeta = server.getWorldPath(LevelResource.ROOT).resolve(CARPETA);
        LIBROS.clear();
        RUINAS.clear();
        visto = new HashMap<>();
        Path f = carpeta.resolve("visto.json");
        if (!Files.exists(f)) return;
        try (Reader r = Files.newBufferedReader(f)) {
            Map<UUID, Long> m = GSON.fromJson(r, new TypeToken<Map<UUID, Long>>() {}.getType());
            if (m != null) visto.putAll(m);
        } catch (IOException | RuntimeException e) {
            DiesIraeRaideos.LOGGER.error("No se pudo leer {}", f, e);
        }
    }

    /** Escribe solo lo que cambio. */
    public static void guardar() {
        if (carpeta == null) return;
        Iterator<Map.Entry<String, Libro>> it = LIBROS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Libro> e = it.next();
            Libro l = e.getValue();
            if (l.sucio && escribir(e.getKey() + ".json", l.entradas)) l.sucio = false;
        }
        if (vistoSucio && escribir("visto.json", visto)) vistoSucio = false;
    }

    private static boolean escribir(String archivo, Object datos) {
        Path f = carpeta.resolve(archivo);
        try {
            Files.createDirectories(carpeta);
            Path tmp = f.resolveSibling(archivo + ".tmp");
            Files.writeString(tmp, GSON.toJson(datos), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            DiesIraeRaideos.LOGGER.error("No se pudo guardar {}", f, e);
            return false;
        }
    }

    public static void parar() {
        guardar();
        LIBROS.clear();
        RUINAS.clear();
        visto = new HashMap<>();
        carpeta = null;
        servidor = null;
    }
}
