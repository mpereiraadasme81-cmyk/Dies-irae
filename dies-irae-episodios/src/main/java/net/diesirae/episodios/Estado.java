package net.diesirae.episodios;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Estado de la partida, guardado dentro del mundo (dies-irae-episodios.json en la carpeta del mundo). */
public class Estado {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** false hasta que un admin hace /episodio iniciar. Mientras tanto se aplican las reglas del episodio 1. */
    public boolean iniciado = false;
    /** Indice (desde 0) del episodio actual. */
    public int indice = 0;
    /** Tiempo jugado del episodio actual. */
    public long msTranscurridos = 0;
    /** Ultima vez que se sumo tiempo (hora real), para contar el tiempo con el servidor apagado. */
    public long ultimaMarca = 0;
    public boolean pausado = false;
    /** Se acabo el tiempo pero el siguiente episodio esta pendiente: el actual sigue sin limite. */
    public boolean esperandoSiguiente = false;
    /** Jugadores muertos en un episodio hardcore (UUID -> nombre). Se quedan de espectador hasta /episodio revivir. */
    public Map<String, String> muertos = new LinkedHashMap<>();
    /** Revividos con /episodio revivir mientras estaban desconectados: pasan a supervivencia al entrar. */
    public Set<String> revividos = new LinkedHashSet<>();
    /** Ultimo episodio cuyo anuncio vio cada jugador (UUID -> indice), para ensenarselo al entrar si se lo perdio. */
    public Map<String, Integer> vistos = new LinkedHashMap<>();

    /**
     * true = ESTE mundo se juega sin episodios aunque la config los tenga activados (mapa de practica). Usa siempre
     * PvP si, hardcore no y objetos custom si, sin tocar la config, que comparten todos los mundos de la instalacion.
     */
    public boolean mundoSinEpisodios = false;

    static Estado cargar(Path path) {
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                Estado e = GSON.fromJson(r, Estado.class);
                if (e != null) {
                    if (e.muertos == null) e.muertos = new LinkedHashMap<>();
                    if (e.revividos == null) e.revividos = new LinkedHashSet<>();
                    if (e.vistos == null) e.vistos = new LinkedHashMap<>();
                    return e;
                }
            } catch (Exception ex) {
                DiesIraeEpisodios.LOGGER.error("No se pudo leer {}", path, ex);
            }
        }
        return new Estado();
    }

    void guardar(Path path) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(this, w);
            }
            Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            DiesIraeEpisodios.LOGGER.error("No se pudo guardar {}", path, ex);
        }
    }
}
