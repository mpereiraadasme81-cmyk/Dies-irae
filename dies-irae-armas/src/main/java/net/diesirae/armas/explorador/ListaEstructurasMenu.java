package net.diesirae.armas.explorador;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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

import java.util.List;

/** Cofre con un icono por tipo de estructura. No se puede sacar ni meter nada. */
class ListaEstructurasMenu extends ChestMenu {
    private static final int FILAS = 4;
    private static final int SLOTS = FILAS * 9;
    /** La ultima fila es para pasar de pagina. */
    private static final int POR_PAGINA = SLOTS - 9;
    private static final int ANTERIOR = SLOTS - 9, SIGUIENTE = SLOTS - 1;

    private final ServerPlayer jugador;
    private final InteractionHand mano;
    private final SimpleContainer cofre;
    private final List<GrupoEstructura> grupos;
    private int pagina;

    ListaEstructurasMenu(int id, Inventory inv, ServerPlayer jugador, InteractionHand mano, List<GrupoEstructura> grupos) {
        this(id, inv, jugador, mano, grupos, new SimpleContainer(SLOTS));
    }

    private ListaEstructurasMenu(int id, Inventory inv, ServerPlayer jugador, InteractionHand mano,
                                 List<GrupoEstructura> grupos, SimpleContainer cofre) {
        super(MenuType.GENERIC_9x4, id, inv, cofre, FILAS);
        this.jugador = jugador;
        this.mano = mano;
        this.cofre = cofre;
        this.grupos = grupos;
        rellenar();
    }

    private void rellenar() {
        cofre.clearContent();
        for (int i = 0; i < POR_PAGINA; i++) {
            int n = pagina * POR_PAGINA + i;
            if (n >= grupos.size()) break;
            GrupoEstructura g = grupos.get(n);
            cofre.setItem(i, texto(new ItemStack(g.icono()), linea(g.nombre(), ChatFormatting.GOLD, ChatFormatting.BOLD),
                linea("Clic: la más cercana", ChatFormatting.YELLOW),
                linea("Clic derecho: otra que esta brújula no haya encontrado", ChatFormatting.GRAY)));
        }
        if (pagina > 0) cofre.setItem(ANTERIOR, texto(new ItemStack(Items.ARROW), linea("Página anterior", ChatFormatting.YELLOW)));
        if ((pagina + 1) * POR_PAGINA < grupos.size())
            cofre.setItem(SIGUIENTE, texto(new ItemStack(Items.ARROW), linea("Página siguiente", ChatFormatting.YELLOW)));
        broadcastChanges();
    }

    private static Component linea(String texto, ChatFormatting... estilo) {
        return Component.literal(texto).withStyle(estilo).withStyle(st -> st.withItalic(false));
    }

    private static ItemStack texto(ItemStack s, Component nombre, Component... lore) {
        s.set(DataComponents.CUSTOM_NAME, nombre);
        s.set(DataComponents.LORE, new ItemLore(List.of(lore)));
        return s;
    }

    @Override
    public void clicked(int slot, int boton, ContainerInput tipo, Player p) {
        if (slot < 0 || slot >= SLOTS) {
            // El inventario se puede ordenar, pero nada puede acabar dentro del menu.
            if (tipo != ContainerInput.QUICK_MOVE && tipo != ContainerInput.PICKUP_ALL) super.clicked(slot, boton, tipo, p);
            return;
        }
        if (tipo == ContainerInput.PICKUP) {
            int n = pagina * POR_PAGINA + slot;
            if (slot == ANTERIOR && pagina > 0) {
                pagina--;
                rellenar();
            } else if (slot == SIGUIENTE && (pagina + 1) * POR_PAGINA < grupos.size()) {
                pagina++;
                rellenar();
            } else if (slot < POR_PAGINA && n < grupos.size()) {
                jugador.closeContainer();
                BrujulaExploradorItem.empezar(jugador, mano, grupos.get(n), boton == 1);
                return;
            }
        }
        // El cliente puede haber "cogido" el objeto en pantalla: le mandamos el estado real.
        sendAllDataToRemote();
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
        cofre.clearContent();
    }
}
