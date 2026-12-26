package net.diesirae.armas.explorador;

import net.diesirae.armas.DiesIraeArmas;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lo que se puede elegir en el menu de la brujula: una estructura o varias parecidas juntas (todas las aldeas, todos los
 * portales en ruinas...). Las estructuras de otros mods o datapacks salen solas, cada una por su lado.
 */
record GrupoEstructura(String nombre, Item icono, boolean profunda, Set<Holder<Structure>> estructuras) {

    /** clave: id de la estructura de Minecraft o principio de ella ("village" vale por village_plains, village_desert...). */
    private record Conocido(String clave, String nombre, String icono, boolean profunda) {}

    private static final List<Conocido> CONOCIDOS = List.of(
        new Conocido("village", "Aldea", "bell", false),
        new Conocido("pillager_outpost", "Puesto de saqueadores", "crossbow", false),
        new Conocido("mansion", "Mansión del bosque", "totem_of_undying", false),
        new Conocido("stronghold", "Fortaleza del End", "ender_eye", true),
        new Conocido("ancient_city", "Ciudad antigua", "sculk_shrieker", true),
        new Conocido("trial_chambers", "Cámaras de desafío", "trial_key", true),
        new Conocido("monument", "Monumento oceánico", "prismarine_shard", false),
        new Conocido("desert_pyramid", "Templo del desierto", "chiseled_sandstone", false),
        new Conocido("jungle_pyramid", "Templo de la jungla", "mossy_cobblestone", false),
        new Conocido("swamp_hut", "Cabaña de bruja", "cauldron", false),
        new Conocido("igloo", "Iglú", "snow_block", false),
        new Conocido("trail_ruins", "Ruinas del camino", "brush", false),
        new Conocido("abandoned_camp", "Campamento abandonado", "campfire", false),
        new Conocido("mineshaft", "Mina abandonada", "rail", true),
        new Conocido("shipwreck", "Barco hundido", "oak_boat", false),
        new Conocido("ocean_ruin", "Ruinas oceánicas", "nautilus_shell", false),
        new Conocido("buried_treasure", "Tesoro enterrado", "heart_of_the_sea", false),
        new Conocido("ruined_portal", "Portal en ruinas", "crying_obsidian", false),
        new Conocido("fortress", "Fortaleza del Nether", "blaze_rod", true),
        new Conocido("bastion_remnant", "Bastión en ruinas", "gilded_blackstone", true),
        new Conocido("nether_fossil", "Fósil del Nether", "bone_block", true),
        new Conocido("end_city", "Ciudad del End", "elytra", false));

    /** Todo lo que se puede generar en esta dimension y no esta bloqueado en la config, en el orden de la lista de arriba. */
    static List<GrupoEstructura> disponibles(ServerLevel nivel) {
        if (!nivel.structureManager().shouldGenerateStructures()) return List.of();
        var biomas = nivel.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        Map<String, GrupoEstructura> grupos = new LinkedHashMap<>();
        for (Conocido c : CONOCIDOS) {
            grupos.put(c.clave, new GrupoEstructura(c.nombre, icono(c.icono), c.profunda, new LinkedHashSet<>()));
        }
        for (Holder<StructureSet> set : nivel.getChunkSource().getGeneratorState().possibleStructureSets()) {
            for (StructureSet.StructureSelectionEntry entrada : set.value().structures()) {
                Holder<Structure> e = entrada.structure();
                Identifier id = e.unwrapKey().map(k -> k.identifier()).orElse(null);
                if (id == null || e.value().biomes().stream().noneMatch(biomas::contains)) continue;
                Conocido c = conocido(id);
                if (bloqueada(id, c)) continue;
                if (c != null) grupos.get(c.clave).estructuras.add(e);
                else grupos.computeIfAbsent(id.toString(),
                    k -> new GrupoEstructura(bonito(id), Items.FILLED_MAP, false, new LinkedHashSet<>())).estructuras.add(e);
            }
        }
        List<GrupoEstructura> lista = new ArrayList<>(grupos.values());
        lista.removeIf(g -> g.estructuras.isEmpty());
        return lista;
    }

    private static Conocido conocido(Identifier id) {
        if (!id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) return null;
        for (Conocido c : CONOCIDOS) {
            if (id.getPath().equals(c.clave) || id.getPath().startsWith(c.clave + "_")) return c;
        }
        return null;
    }

    private static boolean bloqueada(Identifier id, Conocido c) {
        List<String> bloqueadas = DiesIraeArmas.config().brujulaExplorador.estructurasBloqueadas;
        if (bloqueadas == null) return false;
        for (String b : bloqueadas) {
            if (b == null) continue;
            String clave = b.trim();
            if (clave.equals(id.toString())) return true;
            if (clave.startsWith("minecraft:")) clave = clave.substring("minecraft:".length());
            if (id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) && clave.equals(id.getPath())) return true;
            if (c != null && clave.equals(c.clave)) return true;
        }
        return false;
    }

    private static Item icono(String id) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id)).orElse(Items.FILLED_MAP);
    }

    /** "otromod:torre_del_mago" -> "Torre del mago". */
    private static String bonito(Identifier id) {
        String s = id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' ');
        return s.isEmpty() ? id.toString() : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
