package net.diesirae.reglas.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Se guarda en config/dies-irae-reglas.json. Cada regla tendra su propia seccion. */
public class ReglasConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-reglas.json");

    public CombatLog combatLog = new CombatLog();
    public PvpGlow pvpGlow = new PvpGlow();
    public Clanes clanes = new Clanes();
    public CabezaAlMorir cabezaAlMorir = new CabezaAlMorir();
    public Antimazo antimazo = new Antimazo();
    public OjoDelJuicio ojoDelJuicio = new OjoDelJuicio();

    public static class CombatLog {
        public boolean activado = true;
        /** Segundos que dura el estado "en combate" tras el ultimo golpe PvP. */
        public int segundosEnCombate = 15;
        /** Cuenta atras en la barra de accion. */
        public boolean mostrarCuentaAtras = true;
        /** Mensaje en el chat al entrar en combate. */
        public boolean avisarAlEntrar = true;
        /** Anunciar a todo el servidor cuando alguien hace combat log. */
        public boolean anunciar = true;
    }

    public static class PvpGlow {
        /** Los jugadores en combate brillan: rojo para enemigos, verde para su clan. Usa el tiempo de combatLog. */
        public boolean activado = true;
    }

    public static class Clanes {
        /** Maximo de miembros por clan. 0 = sin limite. */
        public int maxMiembros = 0;
    }

    public static class CabezaAlMorir {
        /** Al morir, se pone una valla de ladrillo del Nether con la cabeza del jugador encima. */
        public boolean activado = true;
        /** true = solo cuando lo mata otro jugador (tambien si lo tiran a la lava o al vacio tras pegarle). false = en cualquier muerte. */
        public boolean soloPvp = true;
        /** Bloques alrededor del punto de muerte donde buscar sitio libre si esta ocupado. */
        public int radioBusqueda = 3;
        /** Si no hay sitio para la valla, soltar la cabeza como objeto en el suelo. */
        public boolean soltarSiNoHaySitio = true;
    }

    public static class Antimazo {
        /** Pocion Antimazo. Si se desactiva, la pocion se puede fabricar pero no hace nada. */
        public boolean activado = true;
        /** "bonus" = quita el dano extra por caida del mazo (pega como arma normal). "total" = el golpe aplastante no hace dano. */
        public String modo = "bonus";
        /** Solo en modo "bonus": parte del bonus que quita la pocion (1.0 = todo, 0.5 = la mitad). */
        public double reduccion = 1.0;
    }

    public static class OjoDelJuicio {
        /** Llevar el Ojo del Juicio en el inventario muestra las stats del jugador al que miras en una barra arriba. */
        public boolean activado = true;
        /** Bloques de alcance. */
        public double alcance = 32.0;
        /** Si no miras a nadie, segundos que se sigue mostrando a tu ultimo rival PvP. */
        public int segundosRecordarRival = 10;
        /** false = no muestra jugadores invisibles (la pocion de invisibilidad sigue sirviendo). */
        public boolean verInvisibles = false;
        public boolean mostrarEfectos = true;
        public int maxEfectos = 4;
        /** Avisa si lleva un totem en la mano. */
        public boolean mostrarTotem = true;
    }

    public static ReglasConfig load() {
        ReglasConfig cfg = new ReglasConfig();
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                ReglasConfig read = GSON.fromJson(r, ReglasConfig.class);
                if (read != null) cfg = read;
                if (cfg.combatLog == null) cfg.combatLog = new CombatLog();
                if (cfg.pvpGlow == null) cfg.pvpGlow = new PvpGlow();
                if (cfg.clanes == null) cfg.clanes = new Clanes();
                if (cfg.cabezaAlMorir == null) cfg.cabezaAlMorir = new CabezaAlMorir();
                if (cfg.antimazo == null) cfg.antimazo = new Antimazo();
                if (cfg.ojoDelJuicio == null) cfg.ojoDelJuicio = new OjoDelJuicio();
            } catch (IOException | RuntimeException e) {
                DiesIraeReglas.LOGGER.error("No se pudo leer {}, usando valores por defecto", PATH, e);
            }
        }
        cfg.save();
        return cfg;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, w);
            }
        } catch (IOException e) {
            DiesIraeReglas.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
