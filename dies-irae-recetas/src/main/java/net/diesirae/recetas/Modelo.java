package net.diesirae.recetas;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Una receta de mesa de crafteo pasada a una cuadricula 3x3 de objetos "fantasma" (copias que no son de nadie) y al reves.
 * Si un hueco era una etiqueta (#minecraft:planks) o una lista, el objeto lo recuerda en su custom_data y se guarda igual
 * mientras no lo cambies por otro objeto.
 */
public final class Modelo {
    public static final String SHAPED = "minecraft:crafting_shaped";
    public static final String SHAPELESS = "minecraft:crafting_shapeless";
    private static final String MARCA_ING = "diesirae_receta_ing";
    private static final String MARCA_RES = "diesirae_receta_res";
    private static final String MARCA_ITEM = "diesirae_receta_item";

    public boolean conForma = true;
    public final ItemStack[] cuadricula = new ItemStack[9];
    public ItemStack resultado = ItemStack.EMPTY;
    /** Campos que se copian tal cual al guardar (category, group, show_notification). */
    private final JsonObject extra = new JsonObject();

    public Modelo() {
        for (int i = 0; i < 9; i++) cuadricula[i] = ItemStack.EMPTY;
    }

    public static boolean editable(JsonObject receta) {
        String t = Recetas.tipo(receta).orElse("");
        return t.equals(SHAPED) || t.equals(SHAPELESS);
    }

    public static Modelo desdeJson(MinecraftServer s, JsonObject receta) {
        Modelo m = new Modelo();
        if (receta == null) return m;
        for (String k : new String[] {"category", "group", "show_notification"}) if (receta.has(k)) m.extra.add(k, receta.get(k));
        m.conForma = !SHAPELESS.equals(Recetas.tipo(receta).orElse(SHAPED));
        if (m.conForma && receta.has("pattern") && receta.has("key")) {
            JsonArray patron = receta.getAsJsonArray("pattern");
            JsonObject clave = receta.getAsJsonObject("key");
            for (int fila = 0; fila < Math.min(3, patron.size()); fila++) {
                String linea = patron.get(fila).getAsString();
                for (int col = 0; col < Math.min(3, linea.length()); col++) {
                    String c = String.valueOf(linea.charAt(col));
                    if (clave.has(c)) m.cuadricula[fila * 3 + col] = ingrediente(s, clave.get(c));
                }
            }
        } else if (receta.has("ingredients")) {
            JsonArray ings = receta.getAsJsonArray("ingredients");
            for (int i = 0; i < Math.min(9, ings.size()); i++) m.cuadricula[i] = ingrediente(s, ings.get(i));
        }
        if (receta.has("result")) m.resultado = resultado(receta.get("result"));
        return m;
    }

    public JsonObject aJson() {
        JsonObject o = new JsonObject();
        o.addProperty("type", conForma ? SHAPED : SHAPELESS);
        for (var e : extra.entrySet()) o.add(e.getKey(), e.getValue());
        if (!o.has("category")) o.addProperty("category", "misc");
        if (conForma) {
            int minF = 3, maxF = -1, minC = 3, maxC = -1;
            for (int i = 0; i < 9; i++) {
                if (cuadricula[i].isEmpty()) continue;
                minF = Math.min(minF, i / 3); maxF = Math.max(maxF, i / 3);
                minC = Math.min(minC, i % 3); maxC = Math.max(maxC, i % 3);
            }
            Map<String, Character> letras = new LinkedHashMap<>();
            JsonObject clave = new JsonObject();
            JsonArray patron = new JsonArray();
            for (int f = minF; f <= maxF; f++) {
                StringBuilder sb = new StringBuilder();
                for (int c = minC; c <= maxC; c++) {
                    ItemStack st = cuadricula[f * 3 + c];
                    if (st.isEmpty()) { sb.append(' '); continue; }
                    JsonElement ing = ingredienteJson(st);
                    String txt = ing.toString();
                    Character letra = letras.get(txt);
                    if (letra == null) {
                        letra = (char) ('A' + letras.size());
                        letras.put(txt, letra);
                        clave.add(String.valueOf(letra), ing);
                    }
                    sb.append(letra);
                }
                patron.add(sb.toString());
            }
            o.add("pattern", patron);
            o.add("key", clave);
        } else {
            JsonArray ings = new JsonArray();
            for (ItemStack st : cuadricula) if (!st.isEmpty()) ings.add(ingredienteJson(st));
            o.add("ingredients", ings);
        }
        o.add("result", resultadoJson(resultado));
        return o;
    }

    public boolean vacia() {
        for (ItemStack st : cuadricula) if (!st.isEmpty()) return false;
        return true;
    }

    // ---------------------------------------------------------------- objetos fantasma

    /** Copia de un objeto para la cuadricula (o el resultado), con la cantidad dada. */
    public static ItemStack fantasma(ItemStack origen, int cantidad) {
        ItemStack st = origen.copyWithCount(Math.max(1, Math.min(cantidad, origen.getMaxStackSize())));
        return st;
    }

    private static ItemStack ingrediente(MinecraftServer s, JsonElement e) {
        String mostrado = null;
        String etiqueta = null;
        if (e.isJsonPrimitive()) {
            String t = e.getAsString();
            if (t.startsWith("#")) etiqueta = t.substring(1);
            else mostrado = t;
        } else if (e.isJsonArray() && !e.getAsJsonArray().isEmpty()) {
            JsonElement primero = e.getAsJsonArray().get(0);
            if (primero.isJsonPrimitive()) mostrado = primero.getAsString();
            else if (primero.isJsonObject() && primero.getAsJsonObject().has("item")) mostrado = primero.getAsJsonObject().get("item").getAsString();
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("item")) mostrado = o.get("item").getAsString();
            else if (o.has("tag")) etiqueta = o.get("tag").getAsString();
        }
        Item item = Items.BARRIER;
        if (etiqueta != null) {
            Identifier tid = Identifier.tryParse(etiqueta);
            if (tid != null) {
                for (Holder<Item> h : s.registryAccess().lookupOrThrow(Registries.ITEM).getTagOrEmpty(TagKey.create(Registries.ITEM, tid))) {
                    item = h.value();
                    break;
                }
            }
        } else if (mostrado != null) {
            Identifier iid = Identifier.tryParse(mostrado);
            if (iid != null) item = BuiltInRegistries.ITEM.getOptional(iid).orElse(Items.BARRIER);
        }
        ItemStack st = new ItemStack(item);
        boolean simple = mostrado != null && e.isJsonPrimitive();
        if (!simple) {
            CompoundTag tag = new CompoundTag();
            tag.putString(MARCA_ING, e.toString());
            tag.putString(MARCA_ITEM, BuiltInRegistries.ITEM.getKey(item).toString());
            CustomData.set(DataComponents.CUSTOM_DATA, st, tag);
            String texto = etiqueta != null ? "Acepta cualquiera de #" + etiqueta : "Acepta varios objetos: " + e;
            st.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal(texto).withStyle(x -> x.withItalic(false).withColor(ChatFormatting.AQUA)),
                Component.literal("Si lo cambias por otro objeto, solo valdrá ese.").withStyle(x -> x.withItalic(false).withColor(ChatFormatting.GRAY)))));
        }
        return st;
    }

    private static JsonElement ingredienteJson(ItemStack st) {
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        CustomData datos = st.get(DataComponents.CUSTOM_DATA);
        if (datos != null) {
            CompoundTag t = datos.copyTag();
            String marca = t.getStringOr(MARCA_ING, "");
            if (!marca.isEmpty() && id.equals(t.getStringOr(MARCA_ITEM, ""))) {
                try {
                    return JsonParser.parseString(marca);
                } catch (Exception ignored) {
                    // se guarda el objeto tal cual
                }
            }
        }
        return new com.google.gson.JsonPrimitive(id);
    }

    private static ItemStack resultado(JsonElement e) {
        String id;
        int cantidad = 1;
        if (e.isJsonPrimitive()) id = e.getAsString();
        else if (e.isJsonObject() && e.getAsJsonObject().has("id")) {
            id = e.getAsJsonObject().get("id").getAsString();
            if (e.getAsJsonObject().has("count")) cantidad = e.getAsJsonObject().get("count").getAsInt();
        } else return ItemStack.EMPTY;
        Identifier iid = Identifier.tryParse(id);
        Item item = iid == null ? Items.BARRIER : BuiltInRegistries.ITEM.getOptional(iid).orElse(Items.BARRIER);
        ItemStack st = new ItemStack(item, Math.max(1, Math.min(cantidad, 99)));
        if (e.isJsonObject() && e.getAsJsonObject().has("components")) {
            CompoundTag tag = new CompoundTag();
            tag.putString(MARCA_RES, e.toString());
            tag.putString(MARCA_ITEM, BuiltInRegistries.ITEM.getKey(item).toString());
            CustomData.set(DataComponents.CUSTOM_DATA, st, tag);
        }
        return st;
    }

    private static JsonObject resultadoJson(ItemStack st) {
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        CustomData datos = st.get(DataComponents.CUSTOM_DATA);
        if (datos != null) {
            CompoundTag t = datos.copyTag();
            String marca = t.getStringOr(MARCA_RES, "");
            if (!marca.isEmpty() && id.equals(t.getStringOr(MARCA_ITEM, ""))) {
                try {
                    JsonObject o = JsonParser.parseString(marca).getAsJsonObject();
                    o.addProperty("count", st.getCount());
                    return o;
                } catch (Exception ignored) {
                    // se guarda el objeto tal cual
                }
            }
        }
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        if (st.getCount() > 1) o.addProperty("count", st.getCount());
        return o;
    }

    /** Lista para el chat: "3x diamante, 1x palo". */
    public List<String> resumen() {
        List<String> l = new ArrayList<>();
        for (ItemStack st : cuadricula) if (!st.isEmpty()) l.add(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
        return l;
    }
}
