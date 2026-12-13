package net.diesirae.tienda.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.diesirae.tienda.DiesIraeTienda;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * config/dies-irae-tienda.json. Se puede editar con el servidor encendido y aplicar con /tienda recargar.
 *
 * Dos monedas: Almas (se ganan matando jugadores) y Esencia (se ganan matando mobs). Cada objeto tiene un solo
 * precio y se puede pagar con cualquiera de las dos: clic izquierdo = Almas, clic derecho = Esencia,
 * shift+clic = mezcla (gasta primero Almas y el resto de Esencia).
 */
public class TiendaConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-tienda.json");

    // ------------------------------------------------------------ como se ganan los puntos

    /** Almas por matar a un jugador. */
    public int almasPorKill = 10;
    /** Si matas al mismo jugador otra vez antes de estos minutos, no ganas nada (anti farmeo entre amigos). 0 = sin limite. */
    public int minutosSinPuntosMismaVictima = 10;
    /** Almas que pierde quien muere a manos de otro jugador (nunca baja de 0). */
    public int almasQuePierdeLaVictima = 0;

    /** Esencia por cualquier mob hostil que no este en la lista de abajo. */
    public int esenciaMobHostil = 1;
    /** Esencia por mob concreto (id de entidad). Pon 0 para que uno no de nada. Tambien sirve para mobs no hostiles. */
    public Map<String, Integer> esenciaPorMob = new LinkedHashMap<>();
    /** Mobs cuya recompensa se da entera a TODOS los jugadores que les pegaron, no solo a quien los remata. */
    public List<String> jefes = new ArrayList<>(List.of("minecraft:warden", "minecraft:wither", "minecraft:ender_dragon"));
    /** false = los mobs que salen de un spawner (mazmorras, fortalezas...) no dan Esencia. */
    public boolean spawnersDanPuntos = false;

    // ------------------------------------------------------------ que se vende

    public static class Articulo {
        /** Objeto con la misma sintaxis que /give: "minecraft:golden_apple", "minecraft:enchanted_book[stored_enchantments={...}]"... */
        public String item = "minecraft:stone";
        public int cantidad = 1;
        public int precio = 1;

        public Articulo() {}

        Articulo(String item, int cantidad, int precio) {
            this.item = item;
            this.cantidad = cantidad;
            this.precio = precio;
        }
    }

    public static class Categoria {
        public String nombre = "Categoría";
        /** Objeto que se ve como pestaña arriba del cofre. */
        public String icono = "minecraft:chest";
        /** Hasta 45 articulos por categoria. Los objetos de mods que no estan instalados no salen. */
        public List<Articulo> articulos = new ArrayList<>();

        public Categoria() {}

        Categoria(String nombre, String icono, List<Articulo> articulos) {
            this.nombre = nombre;
            this.icono = icono;
            this.articulos = new ArrayList<>(articulos);
        }
    }

    /** Hasta 7 categorias (pestañas). */
    public List<Categoria> categorias = new ArrayList<>(List.of(
        new Categoria("Combate", "minecraft:netherite_sword", List.of(
            new Articulo("diesirae:gancho", 1, 60),
            new Articulo("diesirae:perla_infinita", 1, 80),
            new Articulo("diesirae:bolsa_armadura", 1, 40),
            new Articulo("diesirae:ojo_del_juicio", 1, 50),
            new Articulo("diesirae:disco_hierro", 1, 15),
            new Articulo("diesirae:disco_diamante", 1, 30),
            new Articulo("minecraft:potion[potion_contents={potion:\"diesirae:antimazo\"},custom_data={diesirae_pocion:\"antimazo\"}]", 1, 10),
            new Articulo("minecraft:golden_apple", 1, 8),
            new Articulo("minecraft:ender_pearl", 4, 6),
            new Articulo("minecraft:splash_potion[potion_contents={potion:\"minecraft:strong_healing\"}]", 1, 5),
            new Articulo("minecraft:arrow", 32, 4),
            new Articulo("minecraft:shield", 1, 4)
        )),
        new Categoria("Supervivencia", "minecraft:golden_carrot", List.of(
            new Articulo("minecraft:experience_bottle", 16, 10),
            new Articulo("minecraft:cooked_beef", 16, 3),
            new Articulo("minecraft:golden_carrot", 16, 6),
            new Articulo("minecraft:iron_ingot", 16, 8),
            new Articulo("minecraft:obsidian", 8, 8),
            new Articulo("minecraft:gunpowder", 16, 6),
            new Articulo("minecraft:oak_log", 32, 3),
            new Articulo("minecraft:enchanted_book[stored_enchantments={\"minecraft:protection\":2}]", 1, 12),
            new Articulo("minecraft:enchanted_book[stored_enchantments={\"minecraft:sharpness\":2}]", 1, 12),
            new Articulo("minecraft:enchanted_book[stored_enchantments={\"minecraft:efficiency\":3}]", 1, 10),
            new Articulo("minecraft:enchanted_book[stored_enchantments={\"minecraft:unbreaking\":2}]", 1, 10),
            new Articulo("minecraft:enchanted_book[stored_enchantments={\"minecraft:power\":2}]", 1, 12)
        ))
    ));

    /** false = /tienda no abre (los puntos se siguen ganando). */
    public boolean tiendaAbierta = true;

    public TiendaConfig() {
        // Mobs duros: 3. Jefes y minijefes: mas.
        for (String m : List.of("enderman", "blaze", "wither_skeleton", "piglin_brute", "evoker", "vindicator",
                "witch", "guardian", "breeze", "ghast", "shulker", "hoglin")) {
            esenciaPorMob.put("minecraft:" + m, 3);
        }
        esenciaPorMob.put("minecraft:ravager", 5);
        esenciaPorMob.put("minecraft:elder_guardian", 30);
        esenciaPorMob.put("minecraft:warden", 50);
        esenciaPorMob.put("minecraft:wither", 100);
        esenciaPorMob.put("minecraft:ender_dragon", 150);
    }

    public int esenciaDe(String idEntidad, boolean hostil) {
        Integer v = esenciaPorMob.get(idEntidad);
        if (v != null) return Math.max(0, v);
        return hostil ? Math.max(0, esenciaMobHostil) : 0;
    }

    public static TiendaConfig load() {
        TiendaConfig config = new TiendaConfig();
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                TiendaConfig leido = GSON.fromJson(reader, TiendaConfig.class);
                if (leido != null) config = leido;
            } catch (Exception e) {
                DiesIraeTienda.LOGGER.error("No se pudo leer {}, se usan valores por defecto", PATH, e);
                return config; // no sobreescribir el archivo roto
            }
        }
        TiendaConfig def = new TiendaConfig();
        if (config.esenciaPorMob == null) config.esenciaPorMob = def.esenciaPorMob;
        if (config.jefes == null) config.jefes = def.jefes;
        if (config.categorias == null) config.categorias = def.categorias;
        config.categorias.removeIf(c -> c == null);
        for (Categoria c : config.categorias) {
            if (c.articulos == null) c.articulos = new ArrayList<>();
            c.articulos.removeIf(a -> a == null || a.item == null);
        }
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
            DiesIraeTienda.LOGGER.error("No se pudo guardar {}", PATH, e);
        }
    }
}
