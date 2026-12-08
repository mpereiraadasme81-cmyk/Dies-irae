package net.diesirae.reglas.pociones;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Pociones extra de Dies Irae, sin mods en el cliente.
 *
 * Son pociones vanilla (sin efectos) con nombre, color, descripcion y una marca en custom_data:
 *   {"diesirae_pocion": "<id>", "segundos": <duracion>}
 * Se fabrican con recetas de destilado data-driven (data/diesirae/recipe/). Al beberla,
 * ConsumableMixin llama a {@link #alConsumir}, que activa el efecto propio de esa pocion.
 *
 * Para anadir una nueva: su receta JSON con otra id en diesirae_pocion, su clase con el efecto
 * (como {@link Antimazo}) y una linea en {@link #alConsumir}.
 */
public final class Pociones {
    public static final String MARCA = "diesirae_pocion";

    private Pociones() {}

    public static void register() {
        Antimazo.register();
    }

    /** Lo llama ConsumableMixin cuando una entidad termina de beber o comer algo (solo en el servidor). */
    public static void alConsumir(LivingEntity entidad, ItemStack stack) {
        if (!(entidad instanceof ServerPlayer jugador)) return;
        if (stack.is(Items.MILK_BUCKET)) {
            Antimazo.quitar(jugador);
            return;
        }
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        if (datos == null) return;
        CompoundTag tag = datos.copyTag();
        String id = tag.getStringOr(MARCA, "");
        int segundos = tag.getIntOr("segundos", 180);
        switch (id) {
            case "antimazo" -> Antimazo.activar(jugador, segundos);
            default -> { }
        }
    }
}
