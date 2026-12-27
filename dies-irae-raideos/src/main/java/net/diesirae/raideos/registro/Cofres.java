package net.diesirae.raideos.registro;

import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.mixin.CompoundContainerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Quien abre los cofres de una base y que se lleva. Se compara el cofre justo antes y despues de cada clic del jugador,
 * asi que lo que muevan a la vez otros jugadores o las tolvas no se le apunta a el.
 */
public final class Cofres {
    private static final int MAX_COSAS = 12;

    private static final class Sesion {
        AbstractContainerMenu menu;
        Nucleos.Nucleo base;
        BlockPos pos;
        String bloque;
        Map<String, Integer> antes;
        final Map<String, Integer> cambios = new HashMap<>();
    }

    private static final Map<UUID, Sesion> SESIONES = new HashMap<>();

    private Cofres() {}

    private static BlockEntity bloque(Container c) {
        if (c instanceof BlockEntity be) return be;
        if (c instanceof CompoundContainerAccessor doble) return bloque(doble.diesirae$container1());
        return null;
    }

    /** Llamado al abrir cualquier menu. */
    public static void abierto(ServerPlayer p) {
        AbstractContainerMenu menu = p.containerMenu;
        if (menu == p.inventoryMenu || !Registro.config().activado) return;
        BlockEntity be = null;
        for (Slot s : menu.slots) if ((be = bloque(s.container)) != null) break;
        if (be == null) return;
        Nucleos.Nucleo base = Registro.baseEn(p.level(), be.getBlockPos());
        if (base == null) return;
        boolean ajeno = !Registro.idDe(p.getUUID()).equals(Registro.idDe(base.dueno));
        if (!ajeno && !Registro.config().cofresDeMiembros) return;
        Sesion s = new Sesion();
        s.menu = menu;
        s.base = base;
        s.pos = be.getBlockPos().immutable();
        s.bloque = be.getBlockState().getBlock().getDescriptionId();
        SESIONES.put(p.getUUID(), s);
    }

    private static Map<String, Integer> contar(AbstractContainerMenu menu) {
        Map<String, Integer> m = new HashMap<>();
        for (Slot s : menu.slots) {
            if (bloque(s.container) == null) continue;
            ItemStack st = s.getItem();
            if (!st.isEmpty()) m.merge(st.getItem().getDescriptionId(), st.getCount(), Integer::sum);
        }
        return m;
    }

    public static void antesDeClic(ServerPlayer p, AbstractContainerMenu menu) {
        Sesion s = SESIONES.get(p.getUUID());
        if (s != null && s.menu == menu) s.antes = contar(menu);
    }

    public static void despuesDeClic(ServerPlayer p, AbstractContainerMenu menu) {
        Sesion s = SESIONES.get(p.getUUID());
        if (s == null || s.menu != menu || s.antes == null) return;
        contar(menu).forEach((k, n) -> s.cambios.merge(k, n, Integer::sum));
        s.antes.forEach((k, n) -> s.cambios.merge(k, -n, Integer::sum));
        s.antes = null;
    }

    /** Al cerrar el menu (o desconectarse): una sola linea con todo lo que saco y metio. */
    public static void cerrado(ServerPlayer p, AbstractContainerMenu menu) {
        Sesion s = SESIONES.get(p.getUUID());
        if (s == null || (menu != null && s.menu != menu)) return;
        SESIONES.remove(p.getUUID());
        List<Entrada.Cosa> cosas = new ArrayList<>();
        s.cambios.forEach((k, n) -> {
            if (n != 0) cosas.add(new Entrada.Cosa(k, n));
        });
        cosas.sort(Comparator.comparingInt((Entrada.Cosa c) -> c.n).thenComparing(c -> c.k));
        String id = Registro.idDe(s.base.dueno);
        Entrada e = Registro.nueva(cosas.isEmpty() ? Entrada.Tipo.COFRE_ABIERTO : Entrada.Tipo.COFRE_MOVIDO, Autor.de(p), id);
        // Los de la casa abren cofres todo el rato: solo interesa si mueven algo.
        if (cosas.isEmpty() && !e.ajeno) return;
        if (!cosas.isEmpty()) {
            // n = cuantos tipos de objeto no caben en la linea, + 1
            e.n = 1 + Math.max(0, cosas.size() - MAX_COSAS);
            e.cosas = new ArrayList<>(cosas.subList(0, Math.min(MAX_COSAS, cosas.size())));
        }
        e.objeto = s.bloque;
        Registro.lugar(e, p.level(), s.pos);
        Registro.apuntar(id, e);
    }

    static void limpiar() {
        SESIONES.clear();
    }
}
