package net.diesirae.practica;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Kits personalizables.
 *  - Admins: /practica kit crear <id> [nombre] guarda su inventario como kit. Si el id es de un modo de serie
 *    (espada, hacha, ...) lo reemplaza; si no, crea un modo nuevo con sus colas, ranked, bots y ELO.
 *    Se guardan en config/dies-irae-practica-kits.json.
 *  - Jugadores: /kit editar <modo> les da el kit para que lo ordenen a su gusto y /kit guardar guarda el orden.
 *    Solo se guarda dónde va cada objeto (no los objetos), así que no se pueden duplicar cosas.
 *    Se guarda en config/dies-irae-practica-orden.json.
 */
public final class KitsCustom {
    private KitsCustom() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path KITS = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-practica-kits.json");
    private static final Path ORDEN = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-practica-orden.json");
    /** Huecos que se guardan: 0-35 inventario, 36-39 armadura, 40 segunda mano. */
    static final int HUECOS = 41;
    static final List<String> RESERVADOS = List.of("crear", "borrar", "lista", "editar", "guardar", "cancelar", "restablecer");

    public static final class Hueco {
        public int hueco;
        public JsonElement objeto;
    }

    public static final class Kit {
        public String nombre = "";
        public String icono = "minecraft:chest";
        public String estilo = "espada";
        public boolean escudo;
        public String descripcion = "";
        public String creador = "";
        public List<Hueco> objetos = new ArrayList<>();
    }

    private static Map<String, Kit> kits;
    private static Map<String, Map<String, List<String>>> orden;
    private static List<Modo> modosCache;

    // ---------- Kits de admins ----------

    private static Map<String, Kit> kits() {
        if (kits == null) {
            kits = new LinkedHashMap<>();
            try {
                if (Files.exists(KITS)) {
                    Map<String, Kit> l = GSON.fromJson(Files.readString(KITS), new TypeToken<LinkedHashMap<String, Kit>>() {}.getType());
                    if (l != null) kits.putAll(l);
                }
            } catch (Exception e) {
                DiesIraePractica.LOGGER.error("No se pudieron leer los kits custom", e);
            }
        }
        return kits;
    }

    private static void guardarKits() {
        modosCache = null;
        try {
            Files.createDirectories(KITS.getParent());
            Files.writeString(KITS, GSON.toJson(kits()));
        } catch (IOException e) {
            DiesIraePractica.LOGGER.error("No se pudieron guardar los kits custom", e);
        }
    }

    static boolean esDeSerie(String id) {
        for (Modo m : Modo.DE_SERIE) if (m.id().equals(id)) return true;
        return false;
    }

    /** Kits custom que son modos nuevos (los que reemplazan uno de serie no salen aquí). */
    static List<Modo> modos() {
        if (modosCache == null) {
            List<Modo> l = new ArrayList<>();
            for (Map.Entry<String, Kit> e : kits().entrySet()) {
                if (esDeSerie(e.getKey())) continue;
                Kit k = e.getValue();
                Estilo est = Estilo.deId(k.estilo);
                l.add(new Modo(e.getKey(), k.nombre.isEmpty() ? e.getKey() : k.nombre, k.icono, est == null ? Estilo.ESPADA : est,
                    k.escudo, k.descripcion.isEmpty() ? "Kit custom de " + k.creador + "." : k.descripcion, k));
            }
            modosCache = l;
        }
        return modosCache;
    }

    /** Kit guardado para este modo (custom o de serie reemplazado), o null. */
    static Kit kitDe(Modo m) {
        if (m.custom != null) return m.custom;
        return kits().get(m.id());
    }

    static List<String> ids() {
        return new ArrayList<>(kits().keySet());
    }

    /** Guarda el inventario del admin como kit. Devuelve el texto del resultado. */
    static String crear(ServerPlayer p, String id, String nombre) {
        Inventory inv = p.getInventory();
        HolderLookup.Provider reg = p.level().registryAccess();
        var ops = reg.createSerializationContext(JsonOps.INSTANCE);
        Kit k = new Kit();
        boolean deSerie = esDeSerie(id);
        Modo base = deSerie ? Modo.deId(id) : null;
        k.nombre = nombre != null && !nombre.isBlank() ? nombre : deSerie ? base.nombre : id;
        k.creador = p.getGameProfile().name();
        ItemStack icono = inv.getItem(0);
        k.icono = icono.isEmpty() ? (deSerie ? BuiltInRegistries.ITEM.getKey(base.icono()).toString() : "minecraft:chest")
            : BuiltInRegistries.ITEM.getKey(icono.getItem()).toString();
        int n = 0;
        boolean mazo = false, hacha = false;
        for (int i = 0; i < HUECOS; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (st.is(Items.MACE)) mazo = true;
            if (st.is(ItemTags.AXES)) hacha = true;
            var json = ItemStack.CODEC.encodeStart(ops, st).result();
            if (json.isEmpty()) continue;
            Hueco h = new Hueco();
            h.hueco = i;
            h.objeto = json.get();
            k.objetos.add(h);
            n++;
        }
        if (n == 0) return null;
        k.estilo = mazo ? "mazo" : hacha ? "hacha" : "espada";
        k.escudo = inv.getItem(40).is(Items.SHIELD);
        kits().put(id, k);
        guardarKits();
        return deSerie ? "Kit " + k.nombre + " personalizado con tu inventario (" + n + " objetos)."
            : "Kit custom " + k.nombre + " creado (" + n + " objetos). Ya tiene colas, ranked y bots: /cola normal " + id;
    }

    static boolean borrar(String id) {
        boolean ok = kits().remove(id) != null;
        if (ok) guardarKits();
        return ok;
    }

    /** Pone el kit guardado en el inventario (ya vacío). */
    static void dar(ServerPlayer p, Kit k) {
        Inventory inv = p.getInventory();
        var ops = p.level().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (Hueco h : k.objetos) {
            if (h.hueco < 0 || h.hueco >= HUECOS || h.objeto == null) continue;
            ItemStack.CODEC.parse(ops, h.objeto).result().ifPresent(st -> inv.setItem(h.hueco, st.copy()));
        }
    }

    // ---------- Orden de cada jugador ----------

    private static Map<String, Map<String, List<String>>> orden() {
        if (orden == null) {
            orden = new HashMap<>();
            try {
                if (Files.exists(ORDEN)) {
                    Map<String, Map<String, List<String>>> l = GSON.fromJson(Files.readString(ORDEN),
                        new TypeToken<Map<String, Map<String, List<String>>>>() {}.getType());
                    if (l != null) orden.putAll(l);
                }
            } catch (Exception e) {
                DiesIraePractica.LOGGER.error("No se pudo leer el orden de los kits", e);
            }
        }
        return orden;
    }

    private static void guardarOrden() {
        try {
            Files.createDirectories(ORDEN.getParent());
            Files.writeString(ORDEN, GSON.toJson(orden()));
        } catch (IOException e) {
            DiesIraePractica.LOGGER.error("No se pudo guardar el orden de los kits", e);
        }
    }

    static boolean tieneOrden(UUID id, Modo m) {
        Map<String, List<String>> d = orden().get(id.toString());
        return d != null && d.containsKey(m.id());
    }

    /**
     * Reordena el kit recién dado según lo que guardó el jugador. Cada objeto del kit va al hueco donde el jugador
     * puso uno igual; lo que no tenga sitio guardado va al primer hueco libre. La armadura puesta no se mueve.
     */
    static void aplicarOrden(ServerPlayer p, Modo m) {
        Map<String, List<String>> d = orden().get(p.getUUID().toString());
        List<String> o = d == null ? null : d.get(m.id());
        if (o == null) return;
        Inventory inv = p.getInventory();
        List<ItemStack> sueltos = new ArrayList<>();
        int[] huecos = huecosOrdenables();
        for (int i : huecos) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) sueltos.add(st);
            inv.setItem(i, ItemStack.EMPTY);
        }
        for (int i : huecos) {
            if (i >= o.size()) continue;
            String id = o.get(i);
            if (id == null || id.isEmpty()) continue;
            for (int k = 0; k < sueltos.size(); k++) {
                if (BuiltInRegistries.ITEM.getKey(sueltos.get(k).getItem()).toString().equals(id)) {
                    inv.setItem(i, sueltos.remove(k));
                    break;
                }
            }
        }
        for (ItemStack st : sueltos) {
            boolean puesto = false;
            for (int i = 0; i < 36 && !puesto; i++) {
                if (inv.getItem(i).isEmpty()) { inv.setItem(i, st); puesto = true; }
            }
            if (!puesto && inv.getItem(40).isEmpty()) inv.setItem(40, st);
        }
    }

    private static int[] huecosOrdenables() {
        int[] h = new int[37];
        for (int i = 0; i < 36; i++) h[i] = i;
        h[36] = 40;
        return h;
    }

    // ---------- Editor ----------

    record Edicion(Modo modo, List<ItemStack> copia) {}

    static final Map<UUID, Edicion> EDITANDO = new HashMap<>();

    static boolean editando(UUID id) {
        return EDITANDO.containsKey(id);
    }

    static void empezarEdicion(ServerPlayer p, Modo m) {
        if (!Practica.libre(p.getUUID())) { Practica.aviso(p, "No puedes editar kits en una partida."); return; }
        Practica.salirCola(p, false);
        p.closeContainer();
        Edicion vieja = EDITANDO.get(p.getUUID());
        List<ItemStack> copia = new ArrayList<>();
        if (vieja != null) copia = vieja.copia();
        else if (!Practica.config.modoServidor) {
            // Fuera del servidor de práctica el inventario es de verdad: se guarda y se devuelve al terminar.
            for (int i = 0; i < HUECOS; i++) copia.add(p.getInventory().getItem(i).copy());
        }
        EDITANDO.put(p.getUUID(), new Edicion(m, copia));
        Kits.dar(p, m);
        MutableComponent c = Component.literal("Editando el kit " + m.nombre + ". Ordénalo a tu gusto y luego ").withStyle(ChatFormatting.GOLD)
            .append(boton("[Guardar]", "/kit guardar", ChatFormatting.GREEN))
            .append(Component.literal(" "))
            .append(boton("[Cancelar]", "/kit cancelar", ChatFormatting.RED))
            .append(Component.literal(" "))
            .append(boton("[Por defecto]", "/kit restablecer " + m.id(), ChatFormatting.GRAY));
        p.sendSystemMessage(c);
    }

    private static MutableComponent boton(String texto, String cmd, ChatFormatting color) {
        return Component.literal(texto).withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new ClickEvent.RunCommand(cmd)));
    }

    static void guardarEdicion(ServerPlayer p) {
        Edicion e = EDITANDO.get(p.getUUID());
        if (e == null) { Practica.aviso(p, "No estás editando ningún kit. Usa /kit editar <modo>."); return; }
        List<String> o = new ArrayList<>();
        Inventory inv = p.getInventory();
        for (int i = 0; i < HUECOS; i++) {
            ItemStack st = inv.getItem(i);
            o.add(st.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
        }
        orden().computeIfAbsent(p.getUUID().toString(), k -> new HashMap<>()).put(e.modo().id(), o);
        guardarOrden();
        terminar(p, e);
        p.sendSystemMessage(Component.literal("Orden del kit " + e.modo().nombre + " guardado. Así lo recibirás en las partidas.").withStyle(ChatFormatting.GREEN));
    }

    static void cancelar(ServerPlayer p) {
        Edicion e = EDITANDO.get(p.getUUID());
        if (e == null) return;
        terminar(p, e);
        p.sendSystemMessage(Component.literal("Edición cancelada.").withStyle(ChatFormatting.GRAY));
    }

    static void restablecer(ServerPlayer p, Modo m) {
        Map<String, List<String>> d = orden().get(p.getUUID().toString());
        if (d != null && d.remove(m.id()) != null) guardarOrden();
        Edicion e = EDITANDO.get(p.getUUID());
        if (e != null) terminar(p, e);
        p.sendSystemMessage(Component.literal("El kit " + m.nombre + " vuelve a su orden por defecto.").withStyle(ChatFormatting.GREEN));
    }

    private static void terminar(ServerPlayer p, Edicion e) {
        EDITANDO.remove(p.getUUID());
        Inventory inv = p.getInventory();
        inv.clearContent();
        if (!e.copia().isEmpty()) {
            for (int i = 0; i < e.copia().size() && i < HUECOS; i++) inv.setItem(i, e.copia().get(i));
        }
        p.removeAllEffects();
        if (Practica.config.modoServidor) Practica.irALobby(p);
        p.inventoryMenu.broadcastChanges();
    }

    /** Al empezar una partida o desconectarse se olvida la edición (devolviendo el inventario si hacía falta). */
    static void olvidar(ServerPlayer p) {
        Edicion e = EDITANDO.remove(p.getUUID());
        if (e != null && !e.copia().isEmpty()) {
            Inventory inv = p.getInventory();
            inv.clearContent();
            for (int i = 0; i < e.copia().size() && i < HUECOS; i++) inv.setItem(i, e.copia().get(i));
        }
    }
}
