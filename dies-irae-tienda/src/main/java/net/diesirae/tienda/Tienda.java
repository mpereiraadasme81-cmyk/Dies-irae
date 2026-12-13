package net.diesirae.tienda;

import com.mojang.brigadier.StringReader;
import net.diesirae.tienda.config.TiendaConfig;
import net.fabricmc.loader.api.FabricLoader;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** La tienda: un cofre de 6 filas. Fila de arriba = pestañas y saldo; el resto = articulos. */
public final class Tienda {
    private static final int FILAS = 6;
    private static final int SLOTS = FILAS * 9;
    private static final int SLOT_SALDO = 8;
    private static final int MAX_CATEGORIAS = 7;

    /** Cache de objetos ya interpretados ("item" de la config -> stack, EMPTY si no existe o tiene un error). */
    private static final Map<String, ItemStack> CACHE = new HashMap<>();

    private Tienda() {}

    public static void limpiarCache() {
        CACHE.clear();
    }

    public static void abrir(ServerPlayer p, int categoria) {
        p.openMenu(new SimpleMenuProvider((id, inv, jugador) -> new Menu(id, inv, p, categoria),
            Component.literal("Tienda de Dies Irae")));
    }

    /** Interpreta un objeto con sintaxis de /give. Devuelve EMPTY si no existe (por ejemplo, de un mod no instalado). */
    public static ItemStack crear(HolderLookup.Provider registros, String texto, int cantidad) {
        ItemStack base = CACHE.computeIfAbsent(texto, t -> {
            try {
                ItemParser.ItemResult r = new ItemParser(registros).parse(new StringReader(t));
                return new ItemStack(r.item(), 1, r.components());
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

    /** true si el mod de episodios dice que ahora no se pueden usar objetos custom y este lo es. */
    static boolean bloqueadoPorEpisodio(ItemStack stack) {
        var share = FabricLoader.getInstance().getObjectShare();
        if (!(share.get("dies-irae:items_custom_activos") instanceof BooleanSupplier activos) || activos.getAsBoolean())
            return false;
        if (share.get("dies-irae:es_item_custom") instanceof Predicate<?> pred) {
            @SuppressWarnings("unchecked") Predicate<ItemStack> esCustom = (Predicate<ItemStack>) pred;
            return esCustom.test(stack);
        }
        return false;
    }

    private static ItemStack icono(HolderLookup.Provider reg, String item, Component nombre, List<Component> lore) {
        ItemStack s = crear(reg, item, 1);
        if (s.isEmpty()) s = new ItemStack(Items.CHEST);
        s.set(DataComponents.CUSTOM_NAME, nombre);
        s.set(DataComponents.LORE, new ItemLore(lore));
        return s;
    }

    private static Component linea(String texto, ChatFormatting... estilo) {
        return Component.literal(texto).withStyle(estilo).withStyle(st -> st.withItalic(false));
    }

    // ------------------------------------------------------------ menu

    static final class Menu extends ChestMenu {
        private final ServerPlayer jugador;
        private final SimpleContainer cofre;
        private int categoria;
        /** slot -> articulo que se vende ahi. */
        private final Map<Integer, TiendaConfig.Articulo> articulos = new HashMap<>();

        Menu(int id, Inventory inv, ServerPlayer jugador, int categoria) {
            this(id, inv, jugador, categoria, new SimpleContainer(SLOTS));
        }

        private Menu(int id, Inventory inv, ServerPlayer jugador, int categoria, SimpleContainer cofre) {
            super(MenuType.GENERIC_9x6, id, inv, cofre, FILAS);
            this.jugador = jugador;
            this.cofre = cofre;
            this.categoria = categoria;
            rellenar();
        }

        private void rellenar() {
            cofre.clearContent();
            articulos.clear();
            HolderLookup.Provider reg = jugador.level().registryAccess();
            List<TiendaConfig.Categoria> cats = DiesIraeTienda.config().categorias;
            if (categoria >= cats.size()) categoria = 0;

            ItemStack cristal = icono(reg, "minecraft:black_stained_glass_pane", Component.literal(" "), List.of());
            for (int i = 0; i < 9; i++) cofre.setItem(i, cristal.copy());
            for (int i = 0; i < Math.min(cats.size(), MAX_CATEGORIAS); i++) {
                TiendaConfig.Categoria c = cats.get(i);
                boolean actual = i == categoria;
                ItemStack pest = icono(reg, c.icono, linea(c.nombre, actual ? ChatFormatting.GOLD : ChatFormatting.YELLOW, ChatFormatting.BOLD),
                    List.of(linea(actual ? "Estás aquí" : "Clic para ver", ChatFormatting.GRAY)));
                if (actual) pest.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                cofre.setItem(i, pest);
            }
            Puntos.Saldo s = Puntos.saldo(jugador);
            cofre.setItem(SLOT_SALDO, icono(reg, "minecraft:experience_bottle", linea("Tus puntos", ChatFormatting.GOLD, ChatFormatting.BOLD), List.of(
                linea(s.almas + " Almas", ChatFormatting.RED),
                linea(s.esencia + " Esencia", ChatFormatting.AQUA),
                linea("Almas: matando jugadores.", ChatFormatting.DARK_GRAY),
                linea("Esencia: matando mobs.", ChatFormatting.DARK_GRAY))));

            if (cats.isEmpty()) return;
            int slot = 9;
            for (TiendaConfig.Articulo a : cats.get(categoria).articulos) {
                if (slot >= SLOTS) break;
                ItemStack venta = crear(reg, a.item, a.cantidad);
                if (venta.isEmpty()) continue; // objeto de un mod que no esta instalado
                List<Component> lore = new ArrayList<>();
                ItemLore original = venta.get(DataComponents.LORE);
                if (original != null) lore.addAll(original.lines());
                lore.add(Component.empty());
                lore.add(linea("Precio: " + a.precio, ChatFormatting.GOLD, ChatFormatting.BOLD));
                if (bloqueadoPorEpisodio(venta)) {
                    lore.add(linea("Bloqueado en este episodio", ChatFormatting.DARK_RED));
                } else {
                    lore.add(linea("Clic izquierdo: pagar con Almas", s.almas >= a.precio ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
                    lore.add(linea("Clic derecho: pagar con Esencia", s.esencia >= a.precio ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
                    lore.add(linea("Shift+clic: mezclar las dos", s.almas + s.esencia >= a.precio ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
                }
                venta.set(DataComponents.LORE, new ItemLore(lore));
                cofre.setItem(slot, venta);
                articulos.put(slot, a);
                slot++;
            }
        }

        @Override
        public void clicked(int slot, int boton, ContainerInput tipo, Player p) {
            if (slot < 0 || slot >= SLOTS) {
                // Inventario del jugador: se puede ordenar, pero nada puede acabar dentro de la tienda.
                if (tipo != ContainerInput.QUICK_MOVE && tipo != ContainerInput.PICKUP_ALL) super.clicked(slot, boton, tipo, p);
                return;
            }
            try {
                if (slot < 9) {
                    if (slot < Math.min(DiesIraeTienda.config().categorias.size(), MAX_CATEGORIAS) && slot != categoria) {
                        categoria = slot;
                        rellenar();
                    }
                    return;
                }
                TiendaConfig.Articulo a = articulos.get(slot);
                if (a == null) return;
                int modo;
                if (tipo == ContainerInput.QUICK_MOVE) modo = 2;
                else if (tipo == ContainerInput.PICKUP) modo = boton == 1 ? 1 : 0;
                else return;
                comprar(a, modo);
            } finally {
                // El cliente puede haber "cogido" el objeto en pantalla: le mandamos el estado real.
                sendAllDataToRemote();
            }
        }

        private void comprar(TiendaConfig.Articulo a, int modo) {
            ItemStack stack = crear(jugador.level().registryAccess(), a.item, a.cantidad);
            if (stack.isEmpty()) return;
            if (bloqueadoPorEpisodio(stack)) {
                jugador.sendSystemMessage(Component.literal("Ese objeto está bloqueado en este episodio.").withStyle(ChatFormatting.RED));
                return;
            }
            if (!Puntos.cobrar(jugador, Math.max(0, a.precio), modo)) {
                String falta = switch (modo) {
                    case 0 -> "No tienes suficientes Almas.";
                    case 1 -> "No tienes suficiente Esencia.";
                    default -> "No te alcanzan los puntos.";
                };
                jugador.sendSystemMessage(Component.literal(falta).withStyle(ChatFormatting.RED));
                jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
                return;
            }
            Component nombre = stack.getHoverName();
            int cantidad = stack.getCount();
            if (!jugador.getInventory().add(stack)) jugador.drop(stack, false);
            jugador.sendSystemMessage(Component.literal("Comprado: " + cantidad + "x ").withStyle(ChatFormatting.GREEN)
                .append(nombre.copy()));
            jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.2f);
            rellenar();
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
    }
}
