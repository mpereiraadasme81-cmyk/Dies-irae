package net.diesirae.tormenta.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.tormenta.DiesIraeTormenta;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * config/dies-irae-tormenta.json. Se puede editar con el servidor encendido y aplicar con /tormenta recargar.
 *
 * La "zona segura" es un circulo (centroX, centroZ, radio). Todo lo que queda fuera es tormenta:
 * se puede estar en ella, pero hace daño, irradia y salen engendros.
 */
public class TormentaConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-tormenta.json");

    /** Una oleada: la zona se queda quieta "espera", y luego se cierra hasta "radio" en "cierre". */
    public static class Oleada {
        public String espera = "1h";
        public double radio = 1000;
        public String cierre = "30m";

        public Oleada() {}

        public Oleada(String espera, double radio, String cierre) {
            this.espera = espera;
            this.radio = radio;
            this.cierre = cierre;
        }
    }

    /** Que hace la tormenta cuando el mod de episodios entra en el episodio "episodio". */
    public static class PlanEpisodio {
        public int episodio = 3;
        /** false = en este episodio no hay tormenta. */
        public boolean activa = true;
        /** Radio con el que aparece la tormenta al empezar el episodio. 0 = sigue con el radio que tenia. */
        public double radioInicial = 0;
        public List<Oleada> oleadas = new ArrayList<>();

        public PlanEpisodio() {}

        PlanEpisodio(int episodio, boolean activa, double radioInicial, List<Oleada> oleadas) {
            this.episodio = episodio;
            this.activa = activa;
            this.radioInicial = radioInicial;
            this.oleadas = new ArrayList<>(oleadas);
        }
    }

    public static class Dano {
        /** Daño por segundo al estar en la tormenta (1 = medio corazon). Ignora la armadura, como el borde vanilla. */
        public float porSegundo = 1.0f;
        /** Daño extra por segundo por cada 100 bloques que te metes en la tormenta. */
        public float extraCada100Bloques = 1.0f;
        public float maximoPorSegundo = 6.0f;
    }

    public static class Efecto {
        public String efecto = "minecraft:hunger";
        /** 1 = nivel I, 2 = nivel II... */
        public int nivel = 1;

        public Efecto() {}

        Efecto(String efecto, int nivel) {
            this.efecto = efecto;
            this.nivel = nivel;
        }
    }

    public static class Radiacion {
        /** Mientras estas en la tormenta la radiacion es infinita; al salir dura esto. */
        public String duracionAlSalir = "5m";
        /** Multiplica toda la curacion (comida, regeneracion, manzanas, pociones). 1 = normal, 0.5 = la mitad, 0 = nada. */
        public float multiplicadorCuracion = 0.5f;
        /** Efectos vanilla que se aplican mientras dura la radiacion (la leche no los quita). */
        public List<Efecto> efectos = new ArrayList<>(List.of(new Efecto("minecraft:hunger", 2)));
        /** Barra de jefe verde con el tiempo de radiacion que te queda. */
        public boolean barraDeJefe = true;
    }

    public static class Engendros {
        public boolean activos = true;
        /** Cada cuantos segundos se intenta sacar un engendro cerca de cada jugador que esta en la tormenta. */
        public int cadaSegundos = 8;
        /** Probabilidad (0-1) de cada intento. */
        public double probabilidad = 0.6;
        /** Maximo de engendros a 64 bloques de un jugador. */
        public int maximoPorJugador = 4;
        public int distanciaMinima = 12;
        public int distanciaMaxima = 28;
        /** Tipos de mob (repetir uno lo hace mas comun). */
        public List<String> tipos = new ArrayList<>(List.of(
            "minecraft:zombie", "minecraft:zombie", "minecraft:husk", "minecraft:skeleton", "minecraft:stray",
            "minecraft:wither_skeleton", "minecraft:vindicator", "minecraft:spider"));
        public String nombre = "Engendro de la tormenta";
        public double multiplicadorVida = 3.0;
        public double multiplicadorDano = 2.0;
        public double multiplicadorVelocidad = 1.2;
        /** 0-1. */
        public double resistenciaEmpuje = 0.5;
        public double rangoSeguimiento = 48;
        /** Casco que llevan (evita que ardan al sol, no se suelta). Vacio = sin casco. */
        public String casco = "minecraft:netherite_helmet";
    }

    public static class Visual {
        /** Cada jugador en la tormenta ve lluvia y cielo de tormenta (solo el, el resto del mundo no cambia). */
        public boolean lluviaYCieloOscuro = true;
        public boolean truenos = true;
        /** Muro de particulas en el borde de la tormenta cuando estas cerca. */
        public boolean particulasBorde = true;
        public String colorBorde = "#8A2BE2";
        /** Ceniza cayendo alrededor del jugador dentro de la tormenta. */
        public boolean ceniza = true;
    }

    public double centroX = 0;
    public double centroZ = 0;
    /** Radio de la zona segura cuando se activa la tormenta sin otro valor. */
    public double radioInicial = 10000;
    /** Radio minimo al que puede llegar (para que no se cierre del todo por error). */
    public double radioMinimo = 25;
    /** Dimensiones con tormenta. */
    public List<String> dimensiones = new ArrayList<>(List.of("minecraft:overworld"));
    /** true = el reloj de las oleadas sigue con el servidor apagado (igual que el mod de episodios). */
    public boolean contarTiempoConServidorApagado = true;
    /** Avisos en el chat antes de que la tormenta empiece a cerrarse. */
    public List<Integer> avisarMinutosAntes = new ArrayList<>(List.of(10, 5, 1));

    /**
     * Plan por episodio (con el mod dies-irae-episodios). Sin ese mod se ignora y la tormenta se maneja con /tormenta.
     * Los episodios 1 y 2 no tienen tormenta. El 3 la trae y la cierra poco a poco de 10000 a 3000 de radio;
     * el 4 sigue de 3000 a 100. Pon en "cierre" lo que dure cada episodio. Se pueden poner varias oleadas
     * (espera + cierre) para que se cierre a tramos.
     */
    public List<PlanEpisodio> porEpisodio = new ArrayList<>(List.of(
        new PlanEpisodio(1, false, 0, List.of()),
        new PlanEpisodio(2, false, 0, List.of()),
        new PlanEpisodio(3, true, 10000, List.of(new Oleada("0", 3000, "1d"))),
        new PlanEpisodio(4, true, 0, List.of(new Oleada("0", 100, "1d")))
    ));

    public Dano dano = new Dano();
    public Radiacion radiacion = new Radiacion();
    public Engendros engendros = new Engendros();
    public Visual visual = new Visual();

    public PlanEpisodio plan(int episodio) {
        for (PlanEpisodio p : porEpisodio) if (p != null && p.episodio == episodio) return p;
        return null;
    }

    private static final Pattern PARTE = Pattern.compile("(\\d+)\\s*([dhms])");

    /** "2d", "2h", "90m", "1d12h", "45s" -> milisegundos. Vacio o "0" -> 0. Invalido -> -1. */
    public static long parsearDuracion(String texto) {
        if (texto == null) return 0;
        String t = texto.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty() || t.equals("0")) return 0;
        Matcher m = PARTE.matcher(t);
        long total = 0;
        int fin = 0;
        while (m.find()) {
            if (!t.substring(fin, m.start()).isBlank()) return -1;
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                case "d" -> n * 86_400_000L;
                case "h" -> n * 3_600_000L;
                case "m" -> n * 60_000L;
                default -> n * 1_000L;
            };
            fin = m.end();
        }
        return fin == t.length() ? total : -1;
    }

    /** Como parsearDuracion pero los invalidos cuentan como 0. */
    public static long ms(String texto) {
        return Math.max(0, parsearDuracion(texto));
    }

    public static TormentaConfig load() {
        TormentaConfig config = new TormentaConfig();
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                TormentaConfig leido = GSON.fromJson(reader, TormentaConfig.class);
                if (leido != null) config = leido;
            } catch (Exception e) {
                DiesIraeTormenta.LOGGER.error("No se pudo leer {}, se usan valores por defecto", PATH, e);
                return config; // no sobreescribir el archivo roto
            }
        }
        TormentaConfig def = new TormentaConfig();
        if (config.dimensiones == null) config.dimensiones = def.dimensiones;
        if (config.avisarMinutosAntes == null) config.avisarMinutosAntes = new ArrayList<>();
        if (config.porEpisodio == null) config.porEpisodio = new ArrayList<>();
        for (PlanEpisodio p : config.porEpisodio) if (p != null && p.oleadas == null) p.oleadas = new ArrayList<>();
        if (config.dano == null) config.dano = def.dano;
        if (config.radiacion == null) config.radiacion = def.radiacion;
        if (config.radiacion.efectos == null) config.radiacion.efectos = new ArrayList<>();
        if (config.engendros == null) config.engendros = def.engendros;
        if (config.engendros.tipos == null) config.engendros.tipos = new ArrayList<>();
        if (config.visual == null) config.visual = def.visual;
        config.save();
        return config;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            DiesIraeTormenta.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
