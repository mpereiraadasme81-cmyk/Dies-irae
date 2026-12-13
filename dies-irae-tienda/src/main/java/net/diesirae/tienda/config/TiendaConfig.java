package net.diesirae.tienda.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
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
 * Dos monedas: Almas (se ganan matando jugadores) y Esencia (jefes y vender). Cada precio esta en Almas y se puede
 * pagar tambien en Esencia al cambio esenciaPorAlma (1 Alma = 4 Esencia): clic izquierdo = Almas,
 * clic derecho = Esencia, shift+clic = mezcla (gasta primero Almas y el resto en Esencia).
 * Casi todo se cambia in-game con /tienda admin.
 */
public class TiendaConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-tienda.json");

    // ------------------------------------------------------------ cambio e interfaz

    /** Cuanta Esencia vale 1 Alma. Un objeto de 10 Almas cuesta 10 * esto en Esencia. */
    public int esenciaPorAlma = 4;

    public static class Interfaz {
        public String tituloTienda = "Tienda de Dies Irae";
        public String tituloEstadisticas = "Tus estadísticas";
        public String tituloRanking = "Tabla de posiciones";
        /** Cristal (u otro objeto) que rellena los huecos vacios de las filas de botones. */
        public String relleno = "minecraft:black_stained_glass_pane";
        /** Boton de "tus puntos" arriba a la derecha de la tienda (abre las estadisticas). */
        public String iconoPuntos = "minecraft:experience_bottle";
        /** Boton de la tabla de posiciones en la tienda. */
        public String iconoRanking = "minecraft:gold_block";
        /** Iconos de las monedas en las estadisticas. */
        public String iconoAlmas = "minecraft:soul_lantern";
        public String iconoEsencia = "minecraft:amethyst_shard";
        /** false = en la tienda solo se ve el precio en Almas (se puede seguir pagando con Esencia). */
        public boolean mostrarPrecioEsencia = true;
    }

    public Interfaz interfaz = new Interfaz();

    // ------------------------------------------------------------ como se ganan los puntos

    /** Almas por matar a un jugador. */
    public int almasPorKill = 10;
    /** Si matas al mismo jugador otra vez antes de estos minutos, no ganas nada (anti farmeo entre amigos). 0 = sin limite. */
    public int minutosSinPuntosMismaVictima = 10;
    /** Almas que pierde quien muere a manos de otro jugador (nunca baja de 0). */
    public int almasQuePierdeLaVictima = 0;

    /** Esencia por cualquier mob hostil que no este en la lista de abajo. 0 = los mobs normales no dan nada (Martin). */
    public int esenciaMobHostil = 0;
    /**
     * Esencia por mob concreto (id de entidad). Se reparte entera a TODOS los jugadores que le pegaron.
     * Se cambia in-game con /tienda esencia <cantidad> <mob>.
     */
    public Map<String, Integer> esenciaPorMob = new LinkedHashMap<>();
    /** false = los mobs que salen de un spawner (mazmorras, fortalezas...) no dan Esencia. */
    public boolean spawnersDanPuntos = false;

    // ------------------------------------------------------------ que se vende

    public static class Articulo {
        /** Objeto con la misma sintaxis que /give: "minecraft:golden_apple", "minecraft:enchanted_book[stored_enchantments={...}]"... */
        public String item = "minecraft:stone";
        /** Objeto exacto (con nombre, encantamientos...) cuando se añade desde /tienda editar. Si esta, manda sobre "item". */
        public JsonObject objeto;
        public int cantidad = 1;
        /** En Almas. En Esencia cuesta precio * esenciaPorAlma. En categorias de venta: lo que se recibe, en "moneda". */
        public int precio = 1;
        /** Solo en categorias de venta: que moneda recibe quien vende, "almas" o "esencia". */
        public String moneda = "esencia";

        public Articulo() {}

        Articulo(String item, int cantidad, int precio) {
            this.item = item;
            this.cantidad = cantidad;
            this.precio = precio;
        }

        public boolean pagaAlmas() {
            return "almas".equalsIgnoreCase(moneda);
        }
    }

    public static class Categoria {
        public String nombre = "Categoría";
        /** Objeto que se ve como pestaña arriba del cofre. */
        public String icono = "minecraft:chest";
        /** true = en esta pestaña los jugadores VENDEN a la tienda (cada articulo dice cuanto paga y en que moneda). */
        public boolean venta = false;
        /** Hasta 45 articulos por categoria. Los objetos de mods que no estan instalados no salen. */
        public List<Articulo> articulos = new ArrayList<>();

        public Categoria() {}

        Categoria(String nombre, String icono, List<Articulo> articulos) {
            this.nombre = nombre;
            this.icono = icono;
            this.articulos = new ArrayList<>(articulos);
        }

        public Categoria(String nombre, String icono, boolean venta) {
            this.nombre = nombre;
            this.icono = icono;
            this.venta = venta;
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
        )),
        venta("Vender", "minecraft:emerald", List.of(
            new Articulo("minecraft:diamond", 1, 5),
            new Articulo("minecraft:netherite_scrap", 1, 15),
            new Articulo("minecraft:iron_ingot", 16, 3),
            new Articulo("minecraft:gold_ingot", 8, 3),
            new Articulo("minecraft:emerald", 4, 2),
            new Articulo("minecraft:blaze_rod", 4, 3),
            new Articulo("minecraft:ender_pearl", 4, 3),
            new Articulo("minecraft:gunpowder", 16, 2),
            new Articulo("minecraft:bone", 32, 1),
            new Articulo("minecraft:rotten_flesh", 64, 1)
        ))
    ));

    private static Categoria venta(String nombre, String icono, List<Articulo> articulos) {
        Categoria c = new Categoria(nombre, icono, articulos);
        c.venta = true;
        return c;
    }

    /** false = /tienda no abre (los puntos se siguen ganando). */
    public boolean tiendaAbierta = true;

    public TiendaConfig() {
        // Solo los jefes dan Esencia (Martin, 2026-12-13).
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
        if (config.categorias == null) config.categorias = def.categorias;
        if (config.interfaz == null) config.interfaz = new Interfaz();
        if (config.esenciaPorAlma < 1) config.esenciaPorAlma = 1;
        config.categorias.removeIf(c -> c == null);
        for (Categoria c : config.categorias) {
            if (c.articulos == null) c.articulos = new ArrayList<>();
            c.articulos.removeIf(a -> a == null || (a.item == null && a.objeto == null));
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
