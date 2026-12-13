package net.diesirae.tienda;

import com.mojang.brigadier.StringReader;
import com.mojang.serialization.JsonOps;
import net.diesirae.tienda.config.TiendaConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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

    public static void abrir(ServerPlayer p, int categoria, boolean editar) {
        p.openMenu(new SimpleMenuProvider((id, inv, jugador) -> new Menu(id, inv, p, categoria, editar),
            Component.literal(editar ? "Tienda · modo edición" : "Tienda de Dies Irae")));
    }

    /** Stack de un articulo: el objeto exacto guardado desde /tienda editar o, si no hay, el texto "item". */
    public static ItemStack crear(HolderLookup.Provider registros, TiendaConfig.Articulo a) {
        if (a.objeto == null) return crear(registros, a.item, a.cantidad);
        ItemStack base = CACHE.computeIfAbsent("#" + a.objeto, k -> {
            try {
                return ItemStack.CODEC.parse(registros.createSerializationContext(JsonOps.INSTANCE), a.objeto).getOrThrow();
            } catch (Exception e) {
                DiesIraeTienda.LOGGER.warn("Tienda: no se pudo crear el objeto {} ({})", a.objeto, e.getMessage());
                return ItemStack.EMPTY;
            }
        });
        if (base.isEmpty()) return ItemStack.EMPTY;
        ItemStack s = base.copy();
        s.setCount(Math.max(1, a.cantidad));
        return s;
    }

    /** Guarda un objeto exacto (nombre, encantamientos, componentes...) para la config. */
    public static TiendaConfig.Articulo articuloDe(HolderLookup.Provider registros, ItemStack stack, int precio) {
        TiendaConfig.Articulo a = new TiendaConfig.Articulo();
        ItemStack uno = stack.copyWithCount(1);
        a.item = BuiltInRegistries.ITEM.getKey(uno.getItem()).toString();
        a.objeto = ItemStack.CODEC.encodeStart(registros.createSerializationContext(JsonOps.INSTANCE), uno)
            .getOrThrow().getAsJsonObject();
        a.cantidad = stack.getCount();
        a.precio = precio;
        return a;
    }

    /** Interpreta un objeto con sintaxis de /give. Devuelve EMPTY si no existe (por ejemplo, de un mod no instalado). */
    public static ItemStack crear(HolderLookup.Provider registros, String texto, int cantidad) {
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

    /** Mismo objeto que la plantilla. Si la plantilla es un objeto custom (custom_data), tiene que ser igual. */
    static boolean coincide(ItemStack st, ItemStack plantilla) {
        if (st.isEmpty() || !st.is(plantilla.getItem())) return false;
        var marca = plantilla.get(DataComponents.CUSTOM_DATA);
        return marca == null || marca.equals(st.get(DataComponents.CUSTOM_DATA));
    }

    static int contar(Inventory inv, ItemStack plantilla) {
        int n = 0;
        for (int i = 0; i < Math.min(36, inv.getContainerSize()); i++) {
            ItemStack st = inv.getItem(i);
            if (coincide(st, plantilla)) n += st.getCount();
        }
        return n;
    }

    // ------------------------------------------------------------ menu

    static final class Menu extends ChestMenu {
        private final ServerPlayer jugador;
        private final SimpleContainer cofre;
        private final boolean editar;
        private int categoria;
        /** slot -> indice del articulo en la categoria. */
        private final Map<Integer, Integer> articulos = new HashMap<>();

        Menu(int id, Inventory inv, ServerPlayer jugador, int categoria, boolean editar) {
            this(id, inv, jugador, categoria, editar, new SimpleContainer(SLOTS));
        }

        private Menu(int id, Inventory inv, ServerPlayer jugador, int categoria, boolean editar, SimpleContainer cofre) {
            super(MenuType.GENERIC_9x6, id, inv, cofre, FILAS);
            this.jugador = jugador;
            this.cofre = cofre;
            this.editar = editar;
            this.categoria = categoria;
            rellenar();
        }

        private HolderLookup.Provider reg() {
            return jugador.level().registryAccess();
        }

        private boolean esVenta() {
            List<TiendaConfig.Categoria> cats = DiesIraeTienda.config().categorias;
            return categoria < cats.size() && cats.get(categoria).venta;
        }

        private List<TiendaConfig.Articulo> lista() {
            List<TiendaConfig.Categoria> cats = DiesIraeTienda.config().categorias;
            return categoria < cats.size() ? cats.get(categoria).articulos : new ArrayList<>();
        }

        private void rellenar() {
            cofre.clearContent();
            articulos.clear();
            HolderLookup.Provider reg = reg();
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
            if (editar) {
                cofre.setItem(SLOT_SALDO, icono(reg, "minecraft:writable_book", linea("Modo edición", ChatFormatting.GOLD, ChatFormatting.BOLD), List.of(
                    linea("Pon un objeto de tu cursor en un hueco:", ChatFormatting.GRAY),
                    linea("  se añade con esa cantidad (tú no lo pierdes).", ChatFormatting.DARK_GRAY),
                    linea("Clic izq/der en un artículo: precio +1 / -1", ChatFormatting.GRAY),
                    linea("Shift+clic izq/der: precio +10 / -10", ChatFormatting.GRAY),
                    linea("Tecla 1 / 2 encima: mover a izq / der", ChatFormatting.GRAY),
                    linea("Tecla 3 / 4 encima: cantidad -1 / +1", ChatFormatting.GRAY),
                    linea("Tecla 5 encima (pestaña Vender): Almas/Esencia", ChatFormatting.GRAY),
                    linea("Q encima: quitar el artículo", ChatFormatting.GRAY),
                    linea("Categorías: /tienda categoria ...", ChatFormatting.DARK_GRAY))));
            } else {
                cofre.setItem(SLOT_SALDO, icono(reg, "minecraft:experience_bottle", linea("Tus puntos", ChatFormatting.GOLD, ChatFormatting.BOLD), List.of(
                    linea(s.almas + " Almas", ChatFormatting.RED),
                    linea(s.esencia + " Esencia", ChatFormatting.AQUA),
                    linea("Almas: matando jugadores.", ChatFormatting.DARK_GRAY),
                    linea("Esencia: matando jefes.", ChatFormatting.DARK_GRAY))));
            }

            List<TiendaConfig.Articulo> lista = lista();
            int slot = 9;
            for (int i = 0; i < lista.size() && slot < SLOTS; i++) {
                TiendaConfig.Articulo a = lista.get(i);
                ItemStack venta = crear(reg, a);
                if (venta.isEmpty()) {
                    if (!editar) continue; // objeto de un mod que no esta instalado
                    venta = icono(reg, "minecraft:barrier", linea(a.item, ChatFormatting.RED), List.of(
                        linea("No existe (¿falta un mod?)", ChatFormatting.GRAY)));
                }
                List<Component> lore = new ArrayList<>();
                ItemLore original = venta.get(DataComponents.LORE);
                if (original != null) lore.addAll(original.lines());
                lore.add(Component.empty());
                if (esVenta()) {
                    String moneda = a.pagaAlmas() ? " Almas" : " Esencia";
                    lore.add(linea("Te da: " + a.precio + moneda + " por " + a.cantidad, a.pagaAlmas() ? ChatFormatting.RED : ChatFormatting.AQUA, ChatFormatting.BOLD));
                    if (editar) {
                        lore.add(linea("Tecla 5 encima: cambiar a " + (a.pagaAlmas() ? "Esencia" : "Almas"), ChatFormatting.GRAY));
                    } else {
                        int tienes = contar(jugador.getInventory(), venta);
                        lore.add(linea("Tienes: " + tienes, ChatFormatting.GRAY));
                        lore.add(linea("Clic: vender " + a.cantidad, tienes >= a.cantidad ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
                        lore.add(linea("Shift+clic: vender todo", tienes >= a.cantidad ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
                    }
                } else {
                    lore.add(linea("Precio: " + a.precio, ChatFormatting.GOLD, ChatFormatting.BOLD));
                }
                if (editar || esVenta()) {
                    if (editar) lore.add(linea("Cantidad: " + a.cantidad, ChatFormatting.GRAY));
                } else if (bloqueadoPorEpisodio(venta)) {
                    lore.add(linea("Bloqueado en este episodio", ChatFormatting.DARK_RED));
                } else {
                    lore.add(linea("Clic izquierdo: pagar con Almas", s.almas >= a.precio ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
                    lore.add(linea("Clic derecho: pagar con Esencia", s.esencia >= a.precio ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
                    lore.add(linea("Shift+clic: mezclar las dos", s.almas + s.esencia >= a.precio ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
                }
                venta.set(DataComponents.LORE, new ItemLore(lore));
                cofre.setItem(slot, venta);
                articulos.put(slot, i);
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
                if (editar) {
                    editarSlot(slot, boton, tipo);
                    return;
                }
                Integer i = articulos.get(slot);
                if (i == null) return;
                if (esVenta()) {
                    if (tipo == ContainerInput.PICKUP || tipo == ContainerInput.QUICK_MOVE)
                        vender(lista().get(i), tipo == ContainerInput.QUICK_MOVE);
                    return;
                }
                int modo;
                if (tipo == ContainerInput.QUICK_MOVE) modo = 2;
                else if (tipo == ContainerInput.PICKUP) modo = boton == 1 ? 1 : 0;
                else return;
                comprar(lista().get(i), modo);
            } finally {
                // El cliente puede haber "cogido" el objeto en pantalla: le mandamos el estado real.
                sendAllDataToRemote();
            }
        }

        private void editarSlot(int slot, int boton, ContainerInput tipo) {
            if (!DiesIraeTienda.esAdmin(jugador)) return;
            List<TiendaConfig.Articulo> lista = lista();
            if (DiesIraeTienda.config().categorias.isEmpty()) {
                jugador.sendSystemMessage(Component.literal("Primero crea una categoría: /tienda categoria crear <nombre>").withStyle(ChatFormatting.RED));
                return;
            }
            Integer i = articulos.get(slot);
            ItemStack cursor = getCarried();
            if (tipo == ContainerInput.PICKUP && !cursor.isEmpty()) {
                if (lista.size() >= SLOTS - 9) {
                    jugador.sendSystemMessage(Component.literal("Esta categoría está llena (45 artículos).").withStyle(ChatFormatting.RED));
                    return;
                }
                TiendaConfig.Articulo nuevo = articuloDe(reg(), cursor, esVenta() ? 1 : 10);
                if (i != null) lista.add(i, nuevo); else lista.add(nuevo);
                jugador.sendSystemMessage(Component.literal("Añadido " + nuevo.cantidad + "x ").withStyle(ChatFormatting.GREEN)
                    .append(cursor.getHoverName().copy()).append(Component.literal(" a " + nuevo.precio + " puntos. Clic encima para cambiar el precio.").withStyle(ChatFormatting.GREEN)));
            } else if (i == null) {
                return;
            } else {
                TiendaConfig.Articulo a = lista.get(i);
                switch (tipo) {
                    case PICKUP -> a.precio = Math.max(0, a.precio + (boton == 1 ? -1 : 1));
                    case QUICK_MOVE -> a.precio = Math.max(0, a.precio + (boton == 1 ? -10 : 10));
                    case THROW -> lista.remove((int) i);
                    case SWAP -> {
                        if (boton == 0 && i > 0) java.util.Collections.swap(lista, i, i - 1);
                        else if (boton == 1 && i < lista.size() - 1) java.util.Collections.swap(lista, i, i + 1);
                        else if (boton == 2) a.cantidad = Math.max(1, a.cantidad - 1);
                        else if (boton == 3) a.cantidad = Math.min(99 * 36, a.cantidad + 1);
                        else if (boton == 4 && esVenta()) a.moneda = a.pagaAlmas() ? "esencia" : "almas";
                        else return;
                    }
                    default -> { return; }
                }
            }
            DiesIraeTienda.config().save();
            rellenar();
        }

        private void vender(TiendaConfig.Articulo a, boolean todo) {
            ItemStack plantilla = crear(reg(), a);
            if (plantilla.isEmpty() || a.cantidad <= 0) return;
            Inventory inv = jugador.getInventory();
            int tienes = contar(inv, plantilla);
            int lotes = todo ? tienes / a.cantidad : (tienes >= a.cantidad ? 1 : 0);
            if (lotes == 0) {
                jugador.sendSystemMessage(Component.literal("Necesitas " + a.cantidad + "x ").withStyle(ChatFormatting.RED)
                    .append(plantilla.getHoverName().copy()).append(Component.literal(" para vender.").withStyle(ChatFormatting.RED)));
                jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
                return;
            }
            int quitar = lotes * a.cantidad;
            for (int i = 0; i < Math.min(36, inv.getContainerSize()) && quitar > 0; i++) {
                ItemStack st = inv.getItem(i);
                if (!coincide(st, plantilla)) continue;
                int n = Math.min(quitar, st.getCount());
                st.shrink(n);
                quitar -= n;
            }
            inv.setChanged();
            int ganado = lotes * Math.max(0, a.precio);
            if (a.pagaAlmas()) Puntos.sumar(jugador, ganado, 0); else Puntos.sumar(jugador, 0, ganado);
            jugador.sendSystemMessage(Component.literal("Vendido: " + lotes * a.cantidad + "x ").withStyle(ChatFormatting.GREEN)
                .append(plantilla.getHoverName().copy())
                .append(Component.literal(" por " + ganado + (a.pagaAlmas() ? " Almas" : " Esencia")).withStyle(ChatFormatting.GREEN)));
            jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.2f);
            rellenar();
        }

        private void comprar(TiendaConfig.Articulo a, int modo) {
            ItemStack stack = crear(reg(), a);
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
            jugador.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY); // si no cabe, lo suelta al suelo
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
