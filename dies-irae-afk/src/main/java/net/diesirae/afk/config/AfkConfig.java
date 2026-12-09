package net.diesirae.afk.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.afk.DiesIraeAfk;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Se guarda en config/dies-irae-afk.json. Se aplica en caliente con /afk recargar. */
public class AfkConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-afk.json");

    public boolean activado = true;
    /** No se puede usar /afk si hay un jugador enemigo (de otro clan o sin clan) a esta distancia o menos. */
    public double radioEnemigos = 50;
    /** Segundos que hay que estar quieto tras escribir /afk antes de volverse inmortal (0 = al instante). */
    public int segundosPreparacion = 5;
    /** Segundos de espera tras salir del AFK para volver a usarlo. */
    public int segundosEsperaEntreUsos = 30;
    /** Minutos maximos seguidos en AFK (0 = sin limite). Al pasarlos se sale solo. */
    public int minutosMaximos = 0;
    /** No se puede entrar en AFK dentro de la tormenta (mod dies-irae-tormenta). */
    public boolean prohibidoEnTormenta = true;
    /**
     * Danos que SI afectan aunque estes en AFK. Por defecto: la tormenta / borde del mundo (outside_border),
     * caer al vacio y /kill. Asi el AFK no sirve para esperar a que la tormenta pase por encima.
     */
    public List<String> danosQueAtraviesan = new ArrayList<>(List.of(
        "minecraft:outside_border", "minecraft:fell_out_of_world", "minecraft:generic_kill"));
    /** Si algo te empuja o te rompen el suelo, vuelves a tu sitio (para que no te puedan tirar a la lava o al vacio). */
    public boolean congelarPosicion = true;
    /** Avisar en el chat a todo el servidor cuando alguien entra o sale del AFK. */
    public boolean anunciar = true;

    public static AfkConfig load() {
        AfkConfig config = new AfkConfig();
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                AfkConfig leido = GSON.fromJson(reader, AfkConfig.class);
                if (leido != null) config = leido;
            } catch (Exception e) {
                DiesIraeAfk.LOGGER.error("No se pudo leer {}, se usan valores por defecto", PATH, e);
                return config; // no sobreescribir el archivo roto
            }
        }
        if (config.danosQueAtraviesan == null) config.danosQueAtraviesan = new ArrayList<>();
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
            DiesIraeAfk.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
