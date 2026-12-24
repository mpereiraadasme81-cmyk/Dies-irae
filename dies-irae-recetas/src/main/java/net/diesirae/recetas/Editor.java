package net.diesirae.recetas;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * Cofre de 6 filas que hace de mesa de crafteo (funciona con el cliente vanilla).
 * Los objetos de la cuadricula y del resultado son copias: pones un objeto con el cursor y se copia, sin gastarlo.
 */
public final class Editor {
    private Editor() {}

    static final int[] CUADRICULA = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    static final int RESULTADO = 25;
    static final int INFO = 4, FLECHA = 23, FORMA = 45, GUARDAR = 47, RESTAURAR = 49, DESACTIVAR = 51, CANCELAR = 53;

    public static void abrir(ServerPlayer p, Identifier id, Modelo modelo) {
        SimpleContainer cont = new SimpleContainer(54);
        p.openMenu(new SimpleMenuProvider((ventana, inv, jugador) -> new Menu(ventana, inv, cont, id, modelo),
            Component.literal("Receta: " + id)));
    }

    static final class Menu extends ChestMenu {
        private final SimpleContainer cont;
        private final Identifier id;
        private final Modelo modelo;

        Menu(int ventana, Inventory inv, SimpleContainer cont, Identifier id, Modelo modelo) {
            super(MenuType.GENERIC_9x6, ventana, inv, cont, 6);
            this.cont = cont;
            this.id = id;
            this.modelo = modelo;
            dibujar();
        }

        private MinecraftServer servidor(Player p) {
            return ((ServerPlayer) p).level().getServer();
        }

        private void dibujar() {
            ItemStack vidrio = icono(Items.GLASS_PANE, " ", ChatFormatting.DARK_GRAY);
            for (int i = 0; i < 54; i++) cont.setItem(i, vidrio.copy());
            for (int i = 0; i < 9; i++) cont.setItem(CUADRICULA[i], modelo.cuadricula[i].copy());
            cont.setItem(RESULTADO, modelo.resultado.copy());
            cont.setItem(INFO, icono(Items.KNOWLEDGE_BOOK, id.toString(), ChatFormatting.GOLD,
                "Pon un objeto en la cuadrícula con el cursor: se copia, no lo gastas.",
                "Clic sin nada en la mano: vacía ese hueco.",
                "Resultado: pon el objeto; clic izquierdo/derecho sin nada = +1 / -1.",
                "Los cambios valen para todos al guardar."));
            cont.setItem(FLECHA, icono(Items.ARROW, "→", ChatFormatting.WHITE));
            cont.setItem(FORMA, modelo.conForma
                ? icono(Items.CRAFTING_TABLE, "Con forma", ChatFormatting.YELLOW, "Hay que poner los objetos en esa posición.", "Clic: cambiar a sin forma.")
                : icono(Items.CHEST, "Sin forma", ChatFormatting.YELLOW, "Los objetos valen en cualquier posición.", "Clic: cambiar a con forma."));
            cont.setItem(GUARDAR, icono(Items.EMERALD_BLOCK, "Guardar", ChatFormatting.GREEN, "Guarda la receta y la aplica a todos."));
            cont.setItem(RESTAURAR, icono(Items.GOLD_BLOCK, "Restaurar la original", ChatFormatting.GOLD, "Borra el cambio de los admins."));
            cont.setItem(DESACTIVAR, icono(Items.BARRIER, "Desactivar receta", ChatFormatting.RED, "Nadie la podrá craftear.", "Se deshace con Restaurar."));
            cont.setItem(CANCELAR, icono(Items.REDSTONE_BLOCK, "Cancelar", ChatFormatting.DARK_RED, "Sale sin guardar."));
        }

        private static int hueco(int slot) {
            for (int i = 0; i < 9; i++) if (CUADRICULA[i] == slot) return i;
            return -1;
        }

        @Override
        public void clicked(int slot, int boton, ContainerInput tipo, Player jugador) {
            if (!(jugador instanceof ServerPlayer sp)) return;
            // Nada de arrastrar, recoger todo ni mayús+clic: podrian meter objetos de verdad en el cofre.
            if (tipo == ContainerInput.QUICK_CRAFT || tipo == ContainerInput.PICKUP_ALL || tipo == ContainerInput.QUICK_MOVE) {
                sendAllDataToRemote();
                return;
            }
            if (slot < 0 || slot >= 54) {
                super.clicked(slot, boton, tipo, jugador);
                return;
            }
            if (tipo != ContainerInput.PICKUP) {
                sendAllDataToRemote();
                return;
            }
            ItemStack cursor = getCarried();
            int h = hueco(slot);
            if (h >= 0) {
                modelo.cuadricula[h] = cursor.isEmpty() ? ItemStack.EMPTY : Modelo.fantasma(cursor, 1);
                cont.setItem(slot, modelo.cuadricula[h].copy());
            } else if (slot == RESULTADO) {
                if (!cursor.isEmpty()) modelo.resultado = Modelo.fantasma(cursor, cursor.getCount());
                else if (!modelo.resultado.isEmpty()) {
                    int n = modelo.resultado.getCount() + (boton == 1 ? -1 : 1);
                    modelo.resultado.setCount(Math.max(1, Math.min(n, modelo.resultado.getMaxStackSize())));
                }
                cont.setItem(slot, modelo.resultado.copy());
            } else if (slot == FORMA) {
                modelo.conForma = !modelo.conForma;
                dibujar();
            } else if (slot == GUARDAR) {
                guardar(sp);
                return;
            } else if (slot == RESTAURAR) {
                sp.closeContainer();
                DiesIraeRecetas.restaurar(sp.createCommandSourceStack(), id);
                return;
            } else if (slot == DESACTIVAR) {
                sp.closeContainer();
                DiesIraeRecetas.desactivar(sp.createCommandSourceStack(), id);
                return;
            } else if (slot == CANCELAR) {
                sp.closeContainer();
                return;
            }
            sendAllDataToRemote();
        }

        private void guardar(ServerPlayer sp) {
            if (modelo.vacia()) {
                aviso(sp, "La receta necesita al menos un ingrediente.");
                return;
            }
            if (modelo.resultado.isEmpty()) {
                aviso(sp, "Falta el resultado (hueco a la derecha de la flecha).");
                return;
            }
            sp.closeContainer();
            DiesIraeRecetas.guardar(sp.createCommandSourceStack(), id, modelo);
        }

        private void aviso(ServerPlayer sp, String texto) {
            sp.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.RED), true);
            sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player jugador, int hueco) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player jugador) {
            return true;
        }

        @Override
        public void removed(Player jugador) {
            // El cofre solo tiene copias: se vacia para que nada salga de el.
            cont.clearContent();
            super.removed(jugador);
        }
    }

    static ItemStack icono(Item item, String nombre, ChatFormatting color, String... lore) {
        ItemStack st = new ItemStack(item);
        st.set(DataComponents.CUSTOM_NAME, Component.literal(nombre).withStyle(s -> s.withItalic(false).withColor(color).withBold(true)));
        List<Component> lineas = new ArrayList<>();
        for (String l : lore) lineas.add(Component.literal(l).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        if (!lineas.isEmpty()) st.set(DataComponents.LORE, new ItemLore(lineas));
        return st;
    }
}
