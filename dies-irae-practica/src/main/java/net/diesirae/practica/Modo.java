package net.diesirae.practica;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Locale;

/** Modos de juego del servidor de práctica (cada uno con su kit, su ELO y su estilo de bot). */
public enum Modo {
    ESPADA("Espada", Items.NETHERITE_SWORD, Estilo.ESPADA, false, "Solo espada y armadura: combos, críticos y w-tap."),
    HACHA("Hacha", Items.NETHERITE_AXE, Estilo.HACHA, true, "Hacha, espada y escudo: rompe el escudo y castiga."),
    MAZO("Mazo", Items.MACE, Estilo.MAZO, true, "Mazo, cargas de viento, hacha y escudo."),
    DIESIRAE("Dies Irae", Items.NETHER_STAR, Estilo.ESPADA, true, "El kit del servidor real, con los objetos de Dies Irae.");

    public final String nombre;
    public final Item icono;
    public final Estilo estiloBot;
    public final boolean escudo;
    public final String descripcion;

    Modo(String nombre, Item icono, Estilo estiloBot, boolean escudo, String descripcion) {
        this.nombre = nombre;
        this.icono = icono;
        this.estiloBot = estiloBot;
        this.escudo = escudo;
        this.descripcion = descripcion;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Modo deId(String id) {
        for (Modo m : values()) if (m.id().equalsIgnoreCase(id)) return m;
        return null;
    }
}
