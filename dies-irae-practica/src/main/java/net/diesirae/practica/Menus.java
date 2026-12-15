package net.diesirae.practica;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Menús de cofre (funcionan con el cliente vanilla, no hace falta mod en el cliente). */
public final class Menus {
    private Menus() {}

    /** Cofre de solo lectura: cada clic llama a la acción del hueco. */
    static final class MenuPractica extends ChestMenu {
        private final int huecos;
        private final Map<Integer, Consumer<ServerPlayer>> acciones;

        MenuPractica(int id, Inventory inv, SimpleContainer cont, int filas, Map<Integer, Consumer<ServerPlayer>> acciones) {
            super(filas == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, inv, cont, filas);
            this.huecos = filas * 9;
            this.acciones = acciones;
        }

        @Override
        public void clicked(int hueco, int boton, ContainerInput tipo, Player jugador) {
            if (jugador instanceof ServerPlayer sp && hueco >= 0 && hueco < huecos) {
                Consumer<ServerPlayer> a = acciones.get(hueco);
                if (a != null && sp.level() instanceof ServerLevel s) s.getServer().execute(() -> a.accept(sp));
            }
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
    }

    private static final class Constructor {
        final int filas;
        final SimpleContainer cont;
        final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();

        Constructor(int filas) {
            this.filas = filas;
            this.cont = new SimpleContainer(filas * 9);
            ItemStack vidrio = icono(Items.GRAY_STAINED_GLASS_PANE, " ", ChatFormatting.DARK_GRAY);
            for (int i = 0; i < filas * 9; i++) cont.setItem(i, vidrio.copy());
        }

        Constructor poner(int hueco, ItemStack st, Consumer<ServerPlayer> accion) {
            cont.setItem(hueco, st);
            if (accion != null) acciones.put(hueco, accion);
            return this;
        }

        void abrir(ServerPlayer p, String titulo) {
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new MenuPractica(id, inv, cont, filas, acciones),
                Component.literal(titulo)));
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

    /** Colas: una fila por modo, de 1v1 a 5v5. */
    public static void colas(ServerPlayer p, boolean ranked) {
        Constructor c = new Constructor(6);
        c.poner(4, icono(ranked ? Items.DIAMOND_SWORD : Items.IRON_SWORD, ranked ? "Ranked" : "Sin ranking",
            ranked ? ChatFormatting.AQUA : ChatFormatting.GREEN,
            ranked ? "Ganas o pierdes ELO. Los equipos se arman parejos." : "Para practicar sin presión. Equipos al azar."), null);
        Modo[] modos = Modo.values();
        for (int f = 0; f < modos.length; f++) {
            Modo m = modos[f];
            int base = (f + 1) * 9;
            int elo = Estadisticas.de(p.getUUID(), null).de(m).elo;
            c.poner(base, icono(m.icono, m.nombre, ChatFormatting.GOLD, m.descripcion, ranked ? "Tu ELO: " + elo : ""), null);
            for (int t = 1; t <= Practica.TAMANO_MAX; t++) {
                int tam = t;
                int en = Practica.enCola(m, ranked, t);
                ItemStack st = icono(m.icono, t + "v" + t + " · " + m.nombre, en > 0 ? ChatFormatting.YELLOW : ChatFormatting.WHITE,
                    "En cola: " + en + "/" + (t * 2), "Clic para entrar");
                st.setCount(t);
                c.poner(base + 2 + t, st, sp -> { sp.closeContainer(); Practica.entrarCola(sp, m, ranked, tam); });
            }
        }
        c.poner(49, icono(Items.BARRIER, "Cerrar", ChatFormatting.RED), ServerPlayer::closeContainer);
        c.abrir(p, ranked ? "Ranked" : "Jugar sin ranking");
    }

    /** Contra bots: una fila por modo, niveles 1 a 4. */
    public static void bots(ServerPlayer p) {
        Constructor c = new Constructor(6);
        c.poner(4, icono(Items.ZOMBIE_HEAD, "Contra bots", ChatFormatting.GOLD,
            "Los bots hacen combos: w-tap, críticos, jump reset", "y rompen escudos. No cuenta para el ELO."), null);
        Modo[] modos = Modo.values();
        for (int f = 0; f < modos.length; f++) {
            Modo m = modos[f];
            int base = (f + 1) * 9;
            c.poner(base, icono(m.icono, m.nombre, ChatFormatting.GOLD, m.descripcion), null);
            for (int n = 1; n <= 4; n++) {
                int nv = n;
                Nivel nivel = Nivel.de(n);
                ChatFormatting color = switch (n) { case 1 -> ChatFormatting.GREEN; case 2 -> ChatFormatting.YELLOW; case 3 -> ChatFormatting.GOLD; default -> ChatFormatting.RED; };
                ItemStack st = icono(Items.ZOMBIE_HEAD, "Nivel " + n + " · " + nivel.nombre(), color, descripcionNivel(n));
                st.setCount(n);
                c.poner(base + 2 + n, st, sp -> { sp.closeContainer(); Practica.contraBot(sp, m, nv, 1); });
            }
            ItemStack dos = icono(Items.SKELETON_SKULL, "1 contra 2 bots (nivel 2)", ChatFormatting.LIGHT_PURPLE, "Para practicar salir de un 2 contra 1");
            c.poner(base + 8, dos, sp -> { sp.closeContainer(); Practica.contraBot(sp, m, 2, 2); });
        }
        c.poner(49, icono(Items.BARRIER, "Cerrar", ChatFormatting.RED), ServerPlayer::closeContainer);
        c.abrir(p, "Contra bots");
    }

    private static String descripcionNivel(int n) {
        return switch (n) {
            case 1 -> "Pega lento y no hace combos.";
            case 2 -> "Críticos y golpes corriendo a veces.";
            case 3 -> "W-tap, combos, escudo y jump reset.";
            default -> "Combos casi perfectos. Suerte.";
        };
    }

    public static void estadisticas(ServerPlayer p, UUID de, String nombre) {
        Constructor c = new Constructor(3);
        Estadisticas.Jugador j = Estadisticas.de(de, null);
        Modo[] modos = Modo.values();
        for (int i = 0; i < modos.length; i++) {
            Modo m = modos[i];
            Estadisticas.DeModo st = j.de(m);
            int total = st.victorias + st.derrotas;
            String porc = total == 0 ? "-" : (st.victorias * 100 / total) + "%";
            c.poner(10 + i * 2, icono(m.icono, m.nombre, ChatFormatting.GOLD,
                "ELO: " + st.elo + " " + Estadisticas.rango(st.elo),
                "Victorias: " + st.victorias + " · Derrotas: " + st.derrotas + " (" + porc + ")",
                "En equipo: " + st.victoriasEquipo + " V · " + st.derrotasEquipo + " D",
                "Kills: " + st.kills + " · Muertes: " + st.muertes,
                "Mejor combo: " + st.mejorCombo + " · Mejor racha: " + st.mejorRacha), null);
        }
        c.poner(22, icono(Items.PAPER, "Top", ChatFormatting.YELLOW, "Escribe /top <modo> para ver el ranking"), null);
        c.abrir(p, "Estadísticas de " + nombre);
    }

    public static void partidas(ServerPlayer p) {
        Constructor c = new Constructor(3);
        List<Practica.Partida> lista = Practica.partidasEnCurso();
        if (lista.isEmpty()) c.poner(13, icono(Items.CLOCK, "No hay partidas ahora", ChatFormatting.GRAY), null);
        for (int i = 0; i < Math.min(27, lista.size()); i++) {
            Practica.Partida pa = lista.get(i);
            List<String> nombres = new ArrayList<>();
            for (Practica.Partida.Part pt : pa.parts) nombres.add((pt.equipo == 0 ? "§c" : "§9") + pt.nombre);
            ItemStack st = icono(pa.modo.icono, pa.modo.nombre + " " + pa.tamano + "v" + pa.tamano + (pa.ranked ? " ranked" : ""),
                ChatFormatting.LIGHT_PURPLE, String.join("§7, ", nombres), "Clic para mirar");
            c.poner(i, st, sp -> { sp.closeContainer(); Practica.espectar(sp, pa); });
        }
        c.abrir(p, "Partidas en curso");
    }
}
