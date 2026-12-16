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
    public static final Modo ESPADA = new Modo("espada", "Espada", "minecraft:netherite_sword", Estilo.ESPADA, false, "Estilo NoDebuff: espada, pociones de curación y velocidad.");
    public static final Modo HACHA = new Modo("hacha", "Hacha", "minecraft:netherite_axe", Estilo.HACHA, true, "Hacha, espada, escudo y arco: rompe el escudo y castiga.");
    public static final Modo MAZO = new Modo("mazo", "Mazo", "minecraft:mace", Estilo.MAZO, true, "Dos mazos (Densidad y Brecha), cargas de viento y escudo.");
    public static final Modo DIESIRAE = new Modo("diesirae", "Dies Irae", "minecraft:nether_star", Estilo.ESPADA, true, "El kit del servidor real, con los objetos de Dies Irae.");
    public static final Modo DISCOS = new Modo("discos", "Discos", "diesirae:disco_netherita", Estilo.ESPADA, true, "Los 5 discos con Rebote, Escarcha, Abanico, Imán y Aspecto ígneo.");
    public static final Modo GANCHO = new Modo("gancho", "Gancho", "diesirae:gancho", Estilo.MAZO, true, "Gancho y mazo: engancha y cáele encima.");
    public static final Modo CONSTRUCCION = new Modo("construccion", "Construcción", "minecraft:cobblestone", Estilo.ESPADA, false, "Bloques, cubos y telarañas: clutches y defensa.");

    public static final List<Modo> DE_SERIE = List.of(ESPADA, HACHA, MAZO, DIESIRAE, DISCOS, GANCHO, CONSTRUCCION);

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
