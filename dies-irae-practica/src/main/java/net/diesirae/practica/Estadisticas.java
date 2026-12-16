package net.diesirae.practica;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** ELO y estadísticas por jugador y modo. Se guardan en config/dies-irae-practica-stats.json. */
public final class Estadisticas {
    private Estadisticas() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-practica-stats.json");
    public static final int ELO_INICIAL = 1000;

    public static final class DeModo {
        public int elo = ELO_INICIAL;
        public int victorias, derrotas, empates, kills, muertes, mejorCombo, racha, mejorRacha;
        public int victoriasEquipo, derrotasEquipo;
    }

    public static final class Jugador {
        public String nombre = "";
        public Map<String, DeModo> modos = new HashMap<>();

        public DeModo de(Modo m) {
            return modos.computeIfAbsent(m.id(), k -> new DeModo());
        }
    }

    private static Map<String, Jugador> datos;

    private static Map<String, Jugador> datos() {
        if (datos == null) {
            datos = new HashMap<>();
            try {
                if (Files.exists(PATH)) {
                    Map<String, Jugador> leidos = GSON.fromJson(Files.readString(PATH), new TypeToken<Map<String, Jugador>>() {}.getType());
                    if (leidos != null) datos.putAll(leidos);
                }
            } catch (Exception e) {
                DiesIraePractica.LOGGER.error("No se pudieron leer las estadísticas de práctica", e);
            }
        }
        return datos;
    }

    public static Jugador de(UUID id, String nombre) {
        Jugador j = datos().computeIfAbsent(id.toString(), k -> new Jugador());
        if (nombre != null) j.nombre = nombre;
        return j;
    }

    public static Jugador buscar(String nombre) {
        for (Jugador j : datos().values()) if (j.nombre.equalsIgnoreCase(nombre)) return j;
        return null;
    }

    public static List<Jugador> top(Modo m, int cuantos) {
        List<Jugador> lista = new ArrayList<>();
        for (Jugador j : datos().values()) if (j.modos.containsKey(m.id())) lista.add(j);
        lista.sort(Comparator.comparingInt((Jugador j) -> j.de(m).elo).reversed());
        return lista.subList(0, Math.min(cuantos, lista.size()));
    }

    public static void guardar() {
        try {
            Files.createDirectories(PATH.getParent());
            Files.writeString(PATH, GSON.toJson(datos()));
        } catch (IOException e) {
            DiesIraePractica.LOGGER.error("No se pudieron guardar las estadísticas de práctica", e);
        }
    }

    /** Cambio de ELO de un equipo con media {@code propio} contra uno con media {@code rival}. */
    public static int cambioElo(double propio, double rival, double resultado, int k) {
        double esperado = 1.0 / (1.0 + Math.pow(10, (rival - propio) / 400.0));
        return (int) Math.round(k * (resultado - esperado));
    }

    /** Rango por ELO, para que se vea en el chat y en los menús. */
    public static String rango(int elo) {
        if (elo >= 1600) return "§4Dies Irae";
        if (elo >= 1450) return "§cMaestro";
        if (elo >= 1300) return "§6Diamante";
        if (elo >= 1150) return "§eOro";
        if (elo >= 1000) return "§fHierro";
        return "§7Piedra";
    }
}
