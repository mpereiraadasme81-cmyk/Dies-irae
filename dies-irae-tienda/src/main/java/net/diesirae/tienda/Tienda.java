package net.diesirae.tienda;

import com.mojang.serialization.JsonOps;
import net.diesirae.tienda.config.TiendaConfig;
import net.diesirae.tienda.gui.Pantalla;
import net.diesirae.tienda.gui.TiendaMenu;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Utilidades de la tienda: crear los objetos de los articulos, bloqueo por episodio, contar en el inventario. */
public final class Tienda {
    private Tienda() {}

    public static void limpiarCache() {
        Pantalla.limpiarCache();
    }

    public static void abrir(ServerPlayer p, int categoria, boolean editar) {
        // La tienda solo se abre con la pantalla propia (Martin): hace falta el mod en el cliente.
        // El modo edicion de los admins sigue siendo el cofre.
        if (!editar) {
            if (net.diesirae.tienda.red.RedTienda.tienePantalla(p)) {
                net.diesirae.tienda.red.RedTienda.enviar(p, true, categoria);
            } else {
                p.sendSystemMessage(Component.literal("Para usar la tienda necesitas instalar el mod \"Dies Irae - Tienda\" en tu Minecraft.")
                    .withStyle(ChatFormatting.RED));
            }
            return;
        }
        String titulo = DiesIraeTienda.config().interfaz.tituloTienda;
        Pantalla.abrir(p, Component.literal(editar ? titulo + " · edición" : titulo),
            (id, inv) -> new TiendaMenu(id, inv, p, categoria, editar));
    }

    /** Objeto con sintaxis de /give. EMPTY si no existe. */
    public static ItemStack crear(HolderLookup.Provider registros, String texto, int cantidad) {
        return Pantalla.crearObjeto(registros, texto, cantidad);
    }

    /** Stack de un articulo: el objeto exacto guardado desde el menu o, si no hay, el texto "item". */
    public static ItemStack crear(HolderLookup.Provider registros, TiendaConfig.Articulo a) {
        if (a.objeto == null) return crear(registros, a.item, a.cantidad);
        ItemStack base = Pantalla.cache().computeIfAbsent("#" + a.objeto, k -> {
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

    /** true si el mod de episodios dice que ahora no se pueden usar objetos custom y este lo es. */
    public static boolean bloqueadoPorEpisodio(ItemStack stack) {
        var share = FabricLoader.getInstance().getObjectShare();
        if (!(share.get("dies-irae:items_custom_activos") instanceof BooleanSupplier activos) || activos.getAsBoolean())
            return false;
        if (share.get("dies-irae:es_item_custom") instanceof Predicate<?> pred) {
            @SuppressWarnings("unchecked") Predicate<ItemStack> esCustom = (Predicate<ItemStack>) pred;
            return esCustom.test(stack);
        }
        return false;
    }

    /** Mismo objeto que la plantilla. Si la plantilla es un objeto custom (custom_data), tiene que ser igual. */
    public static boolean coincide(ItemStack st, ItemStack plantilla) {
        if (st.isEmpty() || !st.is(plantilla.getItem())) return false;
        var marca = plantilla.get(DataComponents.CUSTOM_DATA);
        return marca == null || marca.equals(st.get(DataComponents.CUSTOM_DATA));
    }

    public static int contar(Inventory inv, ItemStack plantilla) {
        int n = 0;
        for (int i = 0; i < Math.min(36, inv.getContainerSize()); i++) {
            ItemStack st = inv.getItem(i);
            if (coincide(st, plantilla)) n += st.getCount();
        }
        return n;
    }

    /** Vende al servidor una tanda (o todas) del articulo. true si vendio algo. Avisa por chat. */
    public static boolean vender(ServerPlayer jugador, TiendaConfig.Articulo a, boolean todo) {
        ItemStack plantilla = crear(jugador.level().registryAccess(), a);
        if (plantilla.isEmpty() || a.cantidad <= 0) return false;
        Inventory inv = jugador.getInventory();
        int tienes = contar(inv, plantilla);
        int lotes = todo ? tienes / a.cantidad : (tienes >= a.cantidad ? 1 : 0);
        if (lotes == 0) {
            jugador.sendSystemMessage(Component.literal("Necesitas " + a.cantidad + "x ").withStyle(ChatFormatting.RED)
                .append(plantilla.getHoverName().copy()).append(Component.literal(" para vender.").withStyle(ChatFormatting.RED)));
            return false;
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
        return true;
    }

    /** Compra el articulo. modo 0 Almas, 1 Esencia, 2 mezcla. true si lo compro. Avisa por chat. */
    public static boolean comprar(ServerPlayer jugador, TiendaConfig.Articulo a, int modo) {
        ItemStack stack = crear(jugador.level().registryAccess(), a);
        if (stack.isEmpty()) return false;
        if (bloqueadoPorEpisodio(stack)) {
            jugador.sendSystemMessage(Component.literal("Ese objeto está bloqueado en este episodio.").withStyle(ChatFormatting.RED));
            return false;
        }
        Puntos.Saldo s = Puntos.saldo(jugador);
        int almasAntes = s.almas, esenciaAntes = s.esencia;
        if (!Puntos.cobrar(jugador, Math.max(0, a.precio), modo)) {
            jugador.sendSystemMessage(Component.literal(switch (modo) {
                case 0 -> "No tienes suficientes Almas.";
                case 1 -> "No tienes suficiente Esencia.";
                default -> "No te alcanzan los puntos.";
            }).withStyle(ChatFormatting.RED));
            return false;
        }
        Component nombre = stack.getHoverName();
        int cantidad = stack.getCount();
        jugador.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY); // si no cabe, al suelo
        int pa = almasAntes - s.almas, pe = esenciaAntes - s.esencia;
        String pagado = (pa > 0 ? pa + " Almas" : "") + (pa > 0 && pe > 0 ? " + " : "") + (pe > 0 ? pe + " Esencia" : "");
        jugador.sendSystemMessage(Component.literal("Comprado: " + cantidad + "x ").withStyle(ChatFormatting.GREEN)
            .append(nombre.copy())
            .append(Component.literal(pagado.isEmpty() ? "" : " por " + pagado).withStyle(ChatFormatting.GREEN)));
        return true;
    }
}
