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
            ItemStack vidrio = icono(Items.GLASS_PANE, " ", ChatFormatting.DARK_GRAY);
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

    /** Huecos donde van los modos en los menús de 6 filas (hasta 21 modos). */
    private static final int[] HUECOS_MODOS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private static void ponerModos(Constructor c, java.util.function.Function<Modo, ItemStack> icono, java.util.function.Function<Modo, Consumer<ServerPlayer>> accion) {
        Modo[] modos = Modo.values();
        for (int i = 0; i < modos.length && i < HUECOS_MODOS.length; i++) c.poner(HUECOS_MODOS[i], icono.apply(modos[i]), accion.apply(modos[i]));
    }

    /** Colas: primero el modo y después el tamaño (1v1 a 5v5). */
    public static void colas(ServerPlayer p, boolean ranked) {
        Constructor c = new Constructor(6);
        c.poner(4, icono(ranked ? Items.DIAMOND_SWORD : Items.IRON_SWORD, ranked ? "Ranked" : "Sin ranking",
            ranked ? ChatFormatting.AQUA : ChatFormatting.GREEN,
            ranked ? "Ganas o pierdes ELO. Los equipos se arman parejos." : "Para practicar sin presión. Equipos al azar.",
            "Elige un modo."), null);
        ponerModos(c, m -> {
            int en = 0;
            for (int t = 1; t <= Practica.TAMANO_MAX; t++) en += Practica.enCola(m, ranked, t);
            int elo = Estadisticas.de(p.getUUID(), null).de(m).elo;
            ItemStack st = icono(m.icono(), m.nombre + (m.esCustom() ? " (custom)" : ""), en > 0 ? ChatFormatting.YELLOW : ChatFormatting.GOLD,
                m.descripcion, ranked ? "Tu ELO: " + elo + " " + Estadisticas.rango(elo) : "", "En cola: " + en);
            return st;
        }, m -> sp -> colasModo(sp, m, ranked));
        c.poner(49, icono(Items.BARRIER, "Cerrar", ChatFormatting.RED), ServerPlayer::closeContainer);
        c.abrir(p, ranked ? "Ranked" : "Jugar sin ranking");
    }

    public static void colasModo(ServerPlayer p, Modo m, boolean ranked) {
        Constructor c = new Constructor(3);
        c.poner(4, icono(m.icono(), m.nombre, ChatFormatting.GOLD, m.descripcion), null);
        for (int t = 1; t <= Practica.TAMANO_MAX; t++) {
            int tam = t;
            int en = Practica.enCola(m, ranked, t);
            ItemStack st = icono(m.icono(), t + "v" + t + " · " + m.nombre + (ranked ? " ranked" : ""), en > 0 ? ChatFormatting.YELLOW : ChatFormatting.WHITE,
                "En cola: " + en + "/" + (t * 2), "Clic para entrar");
            st.setCount(t);
            c.poner(10 + t, st, sp -> { sp.closeContainer(); Practica.entrarCola(sp, m, ranked, tam); });
        }
        c.poner(22, icono(Items.ARROW, "Volver", ChatFormatting.GRAY), sp -> colas(sp, ranked));
        c.abrir(p, m.nombre + (ranked ? " · ranked" : ""));
    }

    /** Contra bots: primero el modo y después el nivel. */
    public static void bots(ServerPlayer p) {
        Constructor c = new Constructor(6);
        c.poner(4, icono(Items.ZOMBIE_HEAD, "Contra bots", ChatFormatting.GOLD,
            "Los bots hacen combos: w-tap, críticos, jump reset", "y rompen escudos. No cuenta para el ELO.", "Elige un modo."), null);
        ponerModos(c, m -> icono(m.icono(), m.nombre + (m.esCustom() ? " (custom)" : ""), ChatFormatting.GOLD, m.descripcion,
            "El bot pelea con " + m.estiloBot.nombre.toLowerCase(java.util.Locale.ROOT) + "."), m -> sp -> botsModo(sp, m));
        c.poner(49, icono(Items.BARRIER, "Cerrar", ChatFormatting.RED), ServerPlayer::closeContainer);
        c.abrir(p, "Contra bots");
    }

    public static void botsModo(ServerPlayer p, Modo m) {
        Constructor c = new Constructor(3);
        c.poner(4, icono(m.icono(), m.nombre, ChatFormatting.GOLD, m.descripcion), null);
        for (int n = 1; n <= 4; n++) {
            int nv = n;
            Nivel nivel = Nivel.de(n);
            ChatFormatting color = switch (n) { case 1 -> ChatFormatting.GREEN; case 2 -> ChatFormatting.YELLOW; case 3 -> ChatFormatting.GOLD; default -> ChatFormatting.RED; };
            ItemStack st = icono(Items.ZOMBIE_HEAD, "Nivel " + n + " · " + nivel.nombre(), color, descripcionNivel(n));
            st.setCount(n);
            c.poner(9 + n, st, sp -> { sp.closeContainer(); Practica.contraBot(sp, m, nv, 1); });
        }
        ItemStack dos = icono(Items.SKELETON_SKULL, "1 contra 2 bots (nivel 2)", ChatFormatting.LIGHT_PURPLE, "Para practicar salir de un 2 contra 1");
        c.poner(15, dos, sp -> { sp.closeContainer(); Practica.contraBot(sp, m, 2, 2); });
        c.poner(22, icono(Items.ARROW, "Volver", ChatFormatting.GRAY), Menus::bots);
        c.abrir(p, "Bots · " + m.nombre);
    }

    /** Editor de kits: eliges un modo, te da el kit y lo ordenas a tu gusto. */
    public static void kits(ServerPlayer p) {
        Constructor c = new Constructor(6);
        c.poner(4, icono(Items.CHEST, "Editar kits", ChatFormatting.GOLD,
            "Elige un kit: te lo da para que muevas los objetos", "donde quieras. Luego escribe /kit guardar.",
            "En las partidas lo recibirás con ese orden."), null);
        ponerModos(c, m -> icono(m.icono(), m.nombre + (m.esCustom() ? " (custom)" : ""), ChatFormatting.GOLD, m.descripcion,
            KitsCustom.tieneOrden(p.getUUID(), m) ? "§aTienes un orden guardado" : "§7Orden por defecto", "Clic para editar"),
            m -> sp -> KitsCustom.empezarEdicion(sp, m));
        c.poner(49, icono(Items.BARRIER, "Cerrar", ChatFormatting.RED), ServerPlayer::closeContainer);
        c.abrir(p, "Editar kits");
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
        Constructor c = new Constructor(6);
        Estadisticas.Jugador j = Estadisticas.de(de, null);
        c.poner(4, icono(Items.BOOK, "Estadísticas de " + nombre, ChatFormatting.YELLOW, "Por modo"), null);
        ponerModos(c, m -> {
            Estadisticas.DeModo st = j.de(m);
            int total = st.victorias + st.derrotas;
            String porc = total == 0 ? "-" : (st.victorias * 100 / total) + "%";
            return icono(m.icono(), m.nombre, ChatFormatting.GOLD,
                "ELO: " + st.elo + " " + Estadisticas.rango(st.elo),
                "Victorias: " + st.victorias + " · Derrotas: " + st.derrotas + " (" + porc + ")",
                "En equipo: " + st.victoriasEquipo + " V · " + st.derrotasEquipo + " D",
                "Kills: " + st.kills + " · Muertes: " + st.muertes,
                "Mejor combo: " + st.mejorCombo + " · Mejor racha: " + st.mejorRacha);
        }, m -> null);
        c.poner(49, icono(Items.PAPER, "Top", ChatFormatting.YELLOW, "Escribe /top <modo> para ver el ranking"), null);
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
            ItemStack st = icono(pa.modo.icono(), pa.modo.nombre + " " + pa.tamano + "v" + pa.tamano + (pa.ranked ? " ranked" : ""),
                ChatFormatting.LIGHT_PURPLE, String.join("§7, ", nombres), "Clic para mirar");
            c.poner(i, st, sp -> { sp.closeContainer(); Practica.espectar(sp, pa); });
        }
        c.abrir(p, "Partidas en curso");
    }
}
