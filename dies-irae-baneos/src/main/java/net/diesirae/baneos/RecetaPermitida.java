package net.diesirae.baneos;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Condicion de carga para las recetas de data/minecraft/recipe: si el objeto esta baneado la receta no se carga
 * (y como tapa a la vanilla, desaparece). Se vuelve a evaluar con cada /reload.
 * JSON: "fabric:load_conditions": [{"condition": "dies-irae-baneos:receta_permitida", "objeto": "end_crystal"}]
 */
public record RecetaPermitida(String objeto) implements ResourceCondition {
    public static final MapCodec<RecetaPermitida> CODEC =
        Codec.STRING.fieldOf("objeto").xmap(RecetaPermitida::new, RecetaPermitida::objeto);
    public static final ResourceConditionType<RecetaPermitida> TIPO =
        ResourceConditionType.create(Identifier.fromNamespaceAndPath(DiesIraeBaneos.MOD_ID, "receta_permitida"), CODEC);

    @Override
    public ResourceConditionType<?> getType() {
        return TIPO;
    }

    @Override
    public boolean test(HolderGetter.@Nullable Provider registryInfo) {
        return DiesIraeBaneos.recetaPermitida(objeto);
    }
}
