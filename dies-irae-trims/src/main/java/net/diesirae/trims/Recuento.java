package net.diesirae.trims;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** Cuantas piezas de armadura puestas llevan cada patron y cada material de trim. */
public final class Recuento {
    private static final EquipmentSlot[] ARMADURA = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    public static final Recuento VACIO = new Recuento(Map.of(), Map.of());

    private final Map<String, Integer> patrones;
    private final Map<String, Integer> materiales;

    private Recuento(Map<String, Integer> patrones, Map<String, Integer> materiales) {
        this.patrones = patrones;
        this.materiales = materiales;
    }

    public static Recuento de(LivingEntity entidad) {
        Map<String, Integer> p = null, m = null;
        for (EquipmentSlot slot : ARMADURA) {
            ItemStack pieza = entidad.getItemBySlot(slot);
            if (pieza.isEmpty()) continue;
            var trim = pieza.get(DataComponents.TRIM);
            if (trim == null) continue;
            if (p == null) { p = new HashMap<>(); m = new HashMap<>(); }
            p.merge(id(trim.pattern().getRegisteredName()), 1, Integer::sum);
            m.merge(id(trim.material().getRegisteredName()), 1, Integer::sum);
        }
        return p == null ? VACIO : new Recuento(p, m);
    }

    /** "minecraft:bolt" -> "bolt" (los de otros namespaces se quedan enteros y no hacen nada). */
    public static String id(String registrado) {
        return registrado.startsWith("minecraft:") ? registrado.substring(10) : registrado;
    }

    public int patron(String id) {
        return patrones.getOrDefault(id, 0);
    }

    public int material(String id) {
        return materiales.getOrDefault(id, 0);
    }

    public boolean vacio() {
        return patrones.isEmpty();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Recuento r && r.patrones.equals(patrones) && r.materiales.equals(materiales);
    }

    @Override
    public int hashCode() {
        return patrones.hashCode() * 31 + materiales.hashCode();
    }

    @Override
    public String toString() {
        return "patrones=" + patrones + " materiales=" + materiales;
    }
}
