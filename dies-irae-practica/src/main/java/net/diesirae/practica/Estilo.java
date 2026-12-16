package net.diesirae.practica;

import java.util.Locale;

/** Cómo pelea el bot. */
public enum Estilo {
    /** Espada (1,6 golpes/s). Desde el nivel 3 lleva escudo y saca el hacha si te cubres. */
    ESPADA("Espada", 13),
    /** Hacha (1 golpe/s): pega más fuerte y siempre te rompe el escudo. */
    HACHA("Hacha", 20),
    /** Mazo: salta alto y cae encima tuyo (para practicar esquivar y el Antimazo). */
    MAZO("Mazo", 33);

    public final String nombre;
    /** Ticks entre golpes con el cooldown lleno, como un jugador. */
    public final int ticksEntreGolpes;

    Estilo(String nombre, int ticksEntreGolpes) {
        this.nombre = nombre;
        this.ticksEntreGolpes = ticksEntreGolpes;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Estilo deId(String id) {
        for (Estilo e : values()) if (e.id().equalsIgnoreCase(id)) return e;
        return null;
    }
}
