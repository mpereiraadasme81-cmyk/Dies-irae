package net.diesirae.tienda.gui;

import com.mojang.brigadier.StringReader;
import net.diesirae.tienda.DiesIraeTienda;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Base de todos los menus (tienda, admin, estadisticas, ranking): un cofre de 6 filas donde cada hueco puede tener
 * un boton. Nada se puede sacar ni meter; los clics se mandan al boton y luego se reenvia el estado real al cliente.
 */
public abstract class Pantalla extends ChestMenu {
    public static final int FILAS = 6;
    public static final int SLOTS = FILAS * 9;

    /** Lo que hizo el jugador al pulsar un boton. */
    public record Clic(int boton, ContainerInput tipo, ItemStack cursor) {
        public boolean izquierdo() { return tipo == ContainerInput.PICKUP && boton == 0; }
        public boolean derecho() { return tipo == ContainerInput.PICKUP && boton == 1; }
        public boolean shift() { return tipo == ContainerInput.QUICK_MOVE; }
        public boolean tirar() { return tipo == ContainerInput.THROW; }
        /** Tecla numerica 1-9 encima del hueco (n empieza en 1). */
        public boolean tecla(int n) { return tipo == ContainerInput.SWAP && boton == n - 1; }
        public boolean conCursor() { return tipo == ContainerInput.PICKUP && !cursor.isEmpty(); }
        /** +1 / -1 / +10 / -10 segun el clic (izq / der / shift+izq / shift+der). 0 si es otro tipo de clic. */
        public int delta() {
            if (tipo == ContainerInput.PICKUP) return boton == 1 ? -1 : 1;
            if (tipo == ContainerInput.QUICK_MOVE) return boton == 1 ? -10 : 10;
            return 0;
        }
    }

    public interface Accion {
        void click(Clic clic);
    }

    protected final ServerPlayer jugador;
    protected final SimpleContainer cofre;
    private final Map<Integer, Accion> acciones = new HashMap<>();
    /** Huecos de puro adorno (cristal de relleno): la pantalla propia no los dibuja. */
    private final java.util.Set<Integer> adorno = new java.util.HashSet<>();
    /** Titulo, para la pantalla propia. */
    private Component titulo = Component.empty();

    protected Pantalla(int id, Inventory inv, ServerPlayer jugador) {
        this(id, inv, jugador, new SimpleContainer(SLOTS));
    }

    private Pantalla(int id, Inventory inv, ServerPlayer jugador, SimpleContainer cofre) {
        super(MenuType.GENERIC_9x6, id, inv, cofre, FILAS);
        this.jugador = jugador;
        this.cofre = cofre;
    }

    /** Abre una pantalla. La subclase debe llamar a refrescar() al final de su constructor. */
    public static void abrir(ServerPlayer p, Component titulo, BiFunction<Integer, Inventory, Pantalla> crear) {
        if (net.diesirae.tienda.red.RedTienda.tienePantalla(p)) {
            // Con el mod en el cliente: pantalla propia. El menu vive solo en el servidor como modelo.
            if (p.containerMenu instanceof Pantalla) p.closeContainer();
            Pantalla m = crear.apply(0, p.getInventory());
            m.titulo = titulo;
            net.diesirae.tienda.red.RedTienda.mostrar(p, m, true);
            return;
        }
        p.openMenu(new SimpleMenuProvider((id, inv, jugador) -> crear.apply(id, inv), titulo));
    }

    /** Dibuja los botones. Se llama en cada refresco. */
    protected abstract void rellenar();

    public final void refrescar() {
        cofre.clearContent();
        acciones.clear();
        adorno.clear();
        rellenar();
        broadcastChanges();
    }

    protected void poner(int slot, ItemStack item, Accion accion) {
        if (slot < 0 || slot >= SLOTS) return;
        cofre.setItem(slot, item);
        if (accion != null) acciones.put(slot, accion);
        else acciones.remove(slot);
    }

    /** Rellena una fila con el cristal de relleno de la config. */
    protected void filaRelleno(int fila) {
        ItemStack relleno = icono(DiesIraeTienda.config().interfaz.relleno, Component.literal(" "));
        for (int i = fila * 9; i < fila * 9 + 9; i++) if (cofre.getItem(i).isEmpty()) {
            poner(i, relleno.copy(), null);
            adorno.add(i);
        }
    }

    /** Para la pantalla propia: el titulo. */
    public Component titulo() {
        return titulo;
    }

    /** true si los clics de este menu usan un objeto "del cursor" (la pantalla propia muestra tu inventario). */
    public boolean usaObjetos() {
        return false;
    }

    /** Para la pantalla propia: lo que hay en un hueco. */
    public ItemStack objeto(int slot) {
        return cofre.getItem(slot);
    }

    public boolean clicable(int slot) {
        return acciones.containsKey(slot);
    }

    public boolean esAdorno(int slot) {
        return adorno.contains(slot) && !acciones.containsKey(slot);
    }

    /** Clic que llega de la pantalla propia. cursor = objeto de tu inventario elegido (o vacio). */
    public void clicRemoto(int slot, int boton, ContainerInput tipo, ItemStack cursor) {
        Accion a = acciones.get(slot);
        if (a == null) return;
        try {
            a.click(new Clic(boton, tipo, cursor));
        } catch (Exception e) {
            DiesIraeTienda.LOGGER.error("Error en un menu de la tienda", e);
        }
    }

    @Override
    public void clicked(int slot, int boton, ContainerInput tipo, Player p) {
        if (slot < 0 || slot >= SLOTS) {
            // Inventario del jugador: se puede ordenar, pero nada puede acabar dentro del menu.
            if (tipo != ContainerInput.QUICK_MOVE && tipo != ContainerInput.PICKUP_ALL) super.clicked(slot, boton, tipo, p);
            return;
        }
        try {
            Accion a = acciones.get(slot);
            if (a != null) a.click(new Clic(boton, tipo, getCarried()));
        } catch (Exception e) {
            DiesIraeTienda.LOGGER.error("Error en un menu de la tienda", e);
        } finally {
            // El cliente puede haber "cogido" el objeto en pantalla: le mandamos el estado real.
            sendAllDataToRemote();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player p, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return true;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        cofre.clearContent(); // que no se suelte nada al cerrar
    }

    // ------------------------------------------------------------ ayudas

    protected HolderLookup.Provider reg() {
        return jugador.level().registryAccess();
    }

    protected void sonido(boolean bien) {
        jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
            bien ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7f, bien ? 1.2f : 1.0f);
    }

    protected void mensaje(String texto, ChatFormatting color) {
        jugador.sendSystemMessage(Component.literal(texto).withStyle(color));
    }

    public static Component linea(String texto, ChatFormatting... estilo) {
        return Component.literal(texto).withStyle(estilo).withStyle(st -> st.withItalic(false));
    }

    /** Objeto con sintaxis de /give, o un cofre si no existe. Nombre y descripcion opcionales. */
    public ItemStack icono(String item, Component nombre, Component... lore) {
        ItemStack s = crearObjeto(reg(), item, 1);
        if (s.isEmpty()) s = new ItemStack(Items.CHEST);
        return conTexto(s, nombre, Arrays.asList(lore));
    }

    public static ItemStack conTexto(ItemStack s, Component nombre, List<Component> lore) {
        if (nombre != null) s.set(DataComponents.CUSTOM_NAME, nombre.copy().withStyle(st -> st.withItalic(false)));
        if (lore != null) s.set(DataComponents.LORE, new ItemLore(new ArrayList<>(lore)));
        return s;
    }

    private static final Map<String, ItemStack> CACHE = new HashMap<>();

    public static void limpiarCache() {
        CACHE.clear();
    }

    /** Interpreta un objeto con sintaxis de /give. EMPTY si no existe (por ejemplo, de un mod no instalado). */
    public static ItemStack crearObjeto(HolderLookup.Provider registros, String texto, int cantidad) {
        if (texto == null) return ItemStack.EMPTY;
        ItemStack base = CACHE.computeIfAbsent(texto, t -> {
            try {
                return new ItemParser(registros).parse(new StringReader(t)).createItemStack(1);
            } catch (Exception e) {
                DiesIraeTienda.LOGGER.warn("Tienda: no se pudo crear el objeto {} ({})", t, e.getMessage());
                return ItemStack.EMPTY;
            }
        });
        if (base.isEmpty()) return ItemStack.EMPTY;
        ItemStack s = base.copy();
        s.setCount(Math.max(1, cantidad));
        return s;
    }

    public static Map<String, ItemStack> cache() {
        return CACHE;
    }
}
