package net.diesirae.armas.resurreccion;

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
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.List;
import java.util.UUID;

/** Cofre con la cabeza de cada caido; al pulsar una empieza la resurreccion. No se puede sacar ni meter nada. */
class ListaCaidosMenu extends ChestMenu {
    private static final int FILAS = 6;
    private static final int SLOTS = FILAS * 9;
    /** La ultima fila es para pasar de pagina. */
    private static final int POR_PAGINA = SLOTS - 9;
    private static final int ANTERIOR = SLOTS - 9, SIGUIENTE = SLOTS - 1;

    private final ServerPlayer jugador;
    private final InteractionHand mano;
    private final SimpleContainer cofre;
    private final List<Resurreccion.Caido> caidos;
    private int pagina;

    ListaCaidosMenu(int id, Inventory inv, ServerPlayer jugador, InteractionHand mano, List<Resurreccion.Caido> caidos) {
        this(id, inv, jugador, mano, caidos, new SimpleContainer(SLOTS));
    }

    private ListaCaidosMenu(int id, Inventory inv, ServerPlayer jugador, InteractionHand mano,
                            List<Resurreccion.Caido> caidos, SimpleContainer cofre) {
        super(MenuType.GENERIC_9x6, id, inv, cofre, FILAS);
        this.jugador = jugador;
        this.mano = mano;
        this.cofre = cofre;
        this.caidos = caidos;
        rellenar();
    }

    private void rellenar() {
        cofre.clearContent();
        for (int i = 0; i < POR_PAGINA; i++) {
            int n = pagina * POR_PAGINA + i;
            if (n >= caidos.size()) break;
            cofre.setItem(i, cabeza(caidos.get(n)));
        }
        if (pagina > 0) cofre.setItem(ANTERIOR, texto(new ItemStack(Items.ARROW), linea("Página anterior", ChatFormatting.YELLOW)));
        if ((pagina + 1) * POR_PAGINA < caidos.size())
            cofre.setItem(SIGUIENTE, texto(new ItemStack(Items.ARROW), linea("Página siguiente", ChatFormatting.YELLOW)));
        broadcastChanges();
    }

    private ItemStack cabeza(Resurreccion.Caido c) {
        ItemStack s = new ItemStack(Items.PLAYER_HEAD);
        ServerPlayer online = jugador.level().getServer().getPlayerList().getPlayer(c.uuid());
        s.set(DataComponents.PROFILE, online != null ? ResolvableProfile.createResolved(online.getGameProfile())
            : ResolvableProfile.createUnresolved(c.nombre()));
        return texto(s, linea(c.nombre(), ChatFormatting.GOLD, ChatFormatting.BOLD),
            c.aliado() ? linea("De tu clan", ChatFormatting.GREEN) : linea("No es de tu clan", ChatFormatting.GRAY),
            online != null ? linea("Conectado: vuelve al momento", ChatFormatting.GRAY)
                : linea("Desconectado: volverá aquí cuando entre", ChatFormatting.GRAY),
            linea("Clic para revivirlo", ChatFormatting.YELLOW));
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
            if (slot == ANTERIOR && pagina > 0) {
                pagina--;
                rellenar();
            } else if (slot == SIGUIENTE && (pagina + 1) * POR_PAGINA < caidos.size()) {
                pagina++;
                rellenar();
            } else if (slot < POR_PAGINA && pagina * POR_PAGINA + slot < caidos.size()) {
                UUID elegido = caidos.get(pagina * POR_PAGINA + slot).uuid();
                jugador.closeContainer();
                Resurreccion.empezar(jugador, mano, elegido);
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
