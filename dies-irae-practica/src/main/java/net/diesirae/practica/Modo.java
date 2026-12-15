package net.diesirae.practica;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Modos de juego del servidor de práctica (cada uno con su kit, su ELO, sus colas y su estilo de bot).
 * Los de serie están aquí; los kits custom que crean los admins (/practica kit crear) se añaden como modos más.
 */
public final class Modo {
    public static final Modo ESPADA = new Modo("espada", "Espada", "minecraft:netherite_sword", Estilo.ESPADA, false, "Solo espada y armadura: combos, críticos y w-tap.");
    public static final Modo HACHA = new Modo("hacha", "Hacha", "minecraft:netherite_axe", Estilo.HACHA, true, "Hacha, espada y escudo: rompe el escudo y castiga.");
    public static final Modo MAZO = new Modo("mazo", "Mazo", "minecraft:mace", Estilo.MAZO, true, "Mazo, cargas de viento, hacha y escudo.");
    public static final Modo DIESIRAE = new Modo("diesirae", "Dies Irae", "minecraft:nether_star", Estilo.ESPADA, true, "El kit del servidor real, con los objetos de Dies Irae.");
    public static final Modo DISCOS = new Modo("discos", "Discos", "diesirae:disco_netherita", Estilo.ESPADA, true, "Discos con Rebote, Escarcha, Imán y Abanico.");
    public static final Modo GANCHO = new Modo("gancho", "Gancho", "diesirae:gancho", Estilo.MAZO, true, "Gancho con Alcance, Retracción y Doble cadena.");
    public static final Modo TRIDENTE = new Modo("tridente", "Lanza y tridente", "minecraft:trident", Estilo.ESPADA, true, "Lanza con Jabalina y Sangría, tridentes con Diluvio y Ancla.");

    public static final List<Modo> DE_SERIE = List.of(ESPADA, HACHA, MAZO, DIESIRAE, DISCOS, GANCHO, TRIDENTE);

    private final String id;
    public final String nombre;
    private final String iconoId;
    public final Estilo estiloBot;
    public final boolean escudo;
    public final String descripcion;
    /** Kit guardado por un admin (si es null se usa el kit de serie). */
    final KitsCustom.Kit custom;

    Modo(String id, String nombre, String iconoId, Estilo estiloBot, boolean escudo, String descripcion) {
        this(id, nombre, iconoId, estiloBot, escudo, descripcion, null);
    }

    Modo(String id, String nombre, String iconoId, Estilo estiloBot, boolean escudo, String descripcion, KitsCustom.Kit custom) {
        this.id = id;
        this.nombre = nombre;
        this.iconoId = iconoId;
        this.estiloBot = estiloBot;
        this.escudo = escudo;
        this.descripcion = descripcion;
        this.custom = custom;
    }

    public String id() {
        return id;
    }

    public boolean esCustom() {
        return custom != null;
    }

    /** El icono se busca al usarlo porque los objetos de otros mods (discos, gancho) se registran después. */
    public Item icono() {
        Identifier i = Identifier.tryParse(iconoId);
        Item it = i == null ? null : BuiltInRegistries.ITEM.getOptional(i).orElse(null);
        if (it == null || it == Items.AIR) return id.equals("discos") ? Items.HEART_OF_THE_SEA : id.equals("gancho") ? Items.TRIPWIRE_HOOK : Items.CHEST;
        return it;
    }

    /** Los de serie y después los kits custom. */
    public static Modo[] values() {
        List<Modo> l = new ArrayList<>(DE_SERIE);
        l.addAll(KitsCustom.modos());
        return l.toArray(new Modo[0]);
    }

    public static Modo deId(String id) {
        if (id == null) return null;
        String b = id.toLowerCase(Locale.ROOT);
        for (Modo m : values()) if (m.id.equals(b)) return m;
        return null;
    }

    @Override
    public String toString() {
        return id;
    }
}
