package net.diesirae.encantamientos.mesa;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Interfaz de la mesa: un cofre de 6 filas que solo hace de "pantalla" (no se pueden sacar ni meter cosas).
 * Fila 1: el objeto que se encanta. Filas 2-5: un libro por encantamiento. Fila 6: paginas e info.
 * Clic izquierdo = sube un nivel. Clic derecho = sube directo al nivel maximo (pagando todos los niveles).
 */
public class MesaMenu extends ChestMenu {
    private static final int FILAS = 6;
    private static final int POR_PAGINA = 36;
    private static final int PRIMER_HUECO = 9;
    private static final int HUECO_OBJETO = 4;
    private static final int HUECO_ANTERIOR = 45;
    private static final int HUECO_INFO = 49;
    private static final int HUECO_SIGUIENTE = 53;

    private final SimpleContainer pantalla;
    private final ServerPlayer jugador;
    private final BlockPos mesa;
    private final int huecoMano;
    private ItemStack objeto;
    private int pagina = 0;
    private List<Catalogo.Opcion> opciones = List.of();

    public MesaMenu(int id, Inventory inventario, ServerPlayer jugador, BlockPos mesa) {
        this(id, inventario, new SimpleContainer(FILAS * 9), jugador, mesa);
    }

    private MesaMenu(int id, Inventory inventario, SimpleContainer pantalla, ServerPlayer jugador, BlockPos mesa) {
        super(MenuType.GENERIC_9x6, id, inventario, pantalla, FILAS);
        this.pantalla = pantalla;
        this.jugador = jugador;
        this.mesa = mesa;
        this.huecoMano = inventario.getSelectedSlot();
        this.objeto = jugador.getMainHandItem();
        refrescar(false);
    }

    private void refrescar() {
        refrescar(true);
    }

    private void refrescar(boolean enviar) {
        opciones = Catalogo.opciones(jugador.level().registryAccess(), objeto);
        int paginas = Math.max(1, (opciones.size() + POR_PAGINA - 1) / POR_PAGINA);
        if (pagina >= paginas) pagina = paginas - 1;

        ItemStack relleno = nombrado(new ItemStack(Items.GLASS_PANE), Component.literal(" "));
        for (int i = 0; i < pantalla.getContainerSize(); i++) pantalla.setItem(i, relleno.copy());

        pantalla.setItem(HUECO_OBJETO, objeto.copy());
        for (int i = 0; i < POR_PAGINA; i++) {
            int indice = pagina * POR_PAGINA + i;
            pantalla.setItem(PRIMER_HUECO + i, indice < opciones.size() ? icono(opciones.get(indice)) : ItemStack.EMPTY);
        }

        if (pagina > 0) pantalla.setItem(HUECO_ANTERIOR, nombrado(new ItemStack(Items.ARROW),
            Component.literal("◀ Página anterior").withStyle(ChatFormatting.YELLOW)));
        if (pagina < paginas - 1) pantalla.setItem(HUECO_SIGUIENTE, nombrado(new ItemStack(Items.ARROW),
            Component.literal("Página siguiente ▶").withStyle(ChatFormatting.YELLOW)));

        ItemStack info = nombrado(new ItemStack(Items.LAPIS_LAZULI),
            Component.literal("Tienes " + jugador.experienceLevel + " niveles y " + Catalogo.lapisDe(jugador) + " lapislázuli")
                .withStyle(ChatFormatting.AQUA));
        conLore(info, List.of(
            gris("Página " + (pagina + 1) + " de " + paginas),
            gris("Clic izquierdo: subir 1 nivel"),
            gris("Clic derecho: subir al nivel máximo")));
        pantalla.setItem(HUECO_INFO, info);
        if (enviar) broadcastChanges();
    }

    private ItemStack icono(Catalogo.Opcion o) {
        Enchantment e = o.encantamiento().value();
        int actual = o.nivelActual();
        List<Component> lore = new ArrayList<>();
        lore.add(gris("Rareza: " + Catalogo.rareza(e)));
        lore.add(gris("Nivel actual: " + (actual == 0 ? "ninguno" : actual) + " / " + e.getMaxLevel()));
        ItemStack icono;
        Component nombre;
        switch (o.estado()) {
            case INCOMPATIBLE -> {
                icono = new ItemStack(Items.BARRIER);
                nombre = e.description().copy().withStyle(ChatFormatting.DARK_GRAY);
                lore.add(Component.literal("Incompatible con ").withStyle(ChatFormatting.RED)
                    .append(o.conflicto().value().description()));
            }
            case MAXIMO -> {
                icono = new ItemStack(Items.ENCHANTED_BOOK);
                nombre = Enchantment.getFullname(o.encantamiento(), actual).copy().withStyle(ChatFormatting.GREEN);
                lore.add(Component.literal("✔ Nivel máximo").withStyle(ChatFormatting.GREEN));
            }
            default -> {
                icono = new ItemStack(Items.BOOK);
                int siguiente = actual + 1;
                nombre = Enchantment.getFullname(o.encantamiento(), siguiente).copy().withStyle(ChatFormatting.LIGHT_PURPLE);
                Catalogo.Coste uno = Catalogo.coste(e, actual, siguiente);
                lore.add(precio("Subir a nivel " + siguiente + ": ", uno));
                if (e.getMaxLevel() > siguiente)
                    lore.add(precio("Subir a nivel " + e.getMaxLevel() + ": ", Catalogo.coste(e, actual, e.getMaxLevel())));
            }
        }
        nombrado(icono, nombre);
        conLore(icono, lore);
        return icono;
    }

    private Component precio(String texto, Catalogo.Coste c) {
        boolean alcanza = Catalogo.puedePagar(jugador, c);
        return Component.literal(texto).withStyle(ChatFormatting.GRAY)
            .append(Component.literal(c.niveles() + " niveles + " + c.lapis() + " lapislázuli")
                .withStyle(alcanza ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    @Override
    public void clicked(int hueco, int boton, ContainerInput tipo, Player p) {
        // Nada se mueve: se procesa el clic y se reenvia todo al cliente para deshacer su prediccion.
        try {
            if (tipo == ContainerInput.PICKUP && hueco >= 0 && hueco < FILAS * 9) alPulsar(hueco, boton == 1);
        } finally {
            sendAllDataToRemote();
        }
    }

    private void alPulsar(int hueco, boolean alMaximo) {
        if (hueco == HUECO_ANTERIOR && pagina > 0) { pagina--; refrescar(); return; }
        if (hueco == HUECO_SIGUIENTE) { pagina++; refrescar(); return; }
        int indice = pagina * POR_PAGINA + (hueco - PRIMER_HUECO);
        if (hueco < PRIMER_HUECO || hueco >= PRIMER_HUECO + POR_PAGINA || indice >= opciones.size()) return;
        if (!objetoValido()) { jugador.closeContainer(); return; }

        Catalogo.Opcion o = opciones.get(indice);
        if (o.estado() != Catalogo.Estado.DISPONIBLE) return;
        if (objeto.is(Items.BOOK) && objeto.getCount() > 1) {
            aviso("Encanta los libros de uno en uno: deja un solo libro en la mano.");
            return;
        }
        Enchantment e = o.encantamiento().value();
        int destino = alMaximo ? e.getMaxLevel() : o.nivelActual() + 1;
        Catalogo.Coste coste = Catalogo.coste(e, o.nivelActual(), destino);
        if (!Catalogo.puedePagar(jugador, coste)) {
            aviso("Te falta: " + coste.niveles() + " niveles y " + coste.lapis() + " lapislázuli.");
            jugador.level().playSound(null, jugador.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1f, 1f);
            return;
        }
        Catalogo.cobrar(jugador, coste);
        ItemStack nuevo = Catalogo.aplicar(objeto, o.encantamiento(), destino);
        if (nuevo != objeto) {
            jugador.setItemInHand(InteractionHand.MAIN_HAND, nuevo);
            objeto = nuevo;
        }
        jugador.awardStat(Stats.ENCHANT_ITEM);
        jugador.level().playSound(null, mesa, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1f,
            jugador.level().getRandom().nextFloat() * 0.1f + 0.9f);
        refrescar();
    }

    private void aviso(String texto) {
        jugador.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.RED), true);
    }

    /** El objeto sigue en la mano (no se cambio de hueco ni se tiro). */
    private boolean objetoValido() {
        return jugador.getInventory().getSelectedSlot() == huecoMano && jugador.getMainHandItem() == objeto && !objeto.isEmpty();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int hueco) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return objetoValido()
            && p.level().getBlockState(mesa).is(Blocks.ENCHANTING_TABLE)
            && p.distanceToSqr(mesa.getX() + 0.5, mesa.getY() + 0.5, mesa.getZ() + 0.5) <= 64.0;
    }

    private static ItemStack nombrado(ItemStack s, Component nombre) {
        s.set(DataComponents.CUSTOM_NAME, nombre.copy().withStyle(st -> st.withItalic(false)));
        return s;
    }

    private static void conLore(ItemStack s, List<Component> lineas) {
        s.set(DataComponents.LORE, new ItemLore(lineas.stream()
            .map(c -> (Component) c.copy().withStyle(st -> st.withItalic(false))).toList()));
    }

    private static MutableComponent gris(String texto) {
        return Component.literal(texto).withStyle(ChatFormatting.GRAY);
    }
}
