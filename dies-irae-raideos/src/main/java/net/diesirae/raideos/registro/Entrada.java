package net.diesirae.raideos.registro;

import java.util.List;

/**
 * Una linea del registro de propiedad. Guarda claves de traduccion (no textos) para que cada cliente vea los nombres
 * de bloques, objetos y animales en su idioma. Los nombres cortos de los campos son a proposito: viaja en JSON.
 */
public final class Entrada {
    public enum Categoria { RAIDEO, CONSTRUCCION, COFRES, MIEMBROS, ANIMALES }

    public enum Tipo {
        ATAQUE(Categoria.RAIDEO), DESTRUIDO(Categoria.RAIDEO), NUCLEO_DESTRUIDO(Categoria.RAIDEO), AUTORIZADO(Categoria.RAIDEO),
        NUCLEO_PUESTO(Categoria.CONSTRUCCION), NUCLEO_QUITADO(Categoria.CONSTRUCCION), AUTORIZACIONES_BORRADAS(Categoria.CONSTRUCCION),
        COLOCADO(Categoria.CONSTRUCCION), DEMOLIDO(Categoria.CONSTRUCCION),
        COFRE_ABIERTO(Categoria.COFRES), COFRE_MOVIDO(Categoria.COFRES),
        MUERTE(Categoria.MIEMBROS), MATO(Categoria.MIEMBROS),
        CLAN_CREADO(Categoria.MIEMBROS), CLAN_ENTRA(Categoria.MIEMBROS), CLAN_SALE(Categoria.MIEMBROS),
        CLAN_EXPULSADO(Categoria.MIEMBROS), CLAN_LIDER(Categoria.MIEMBROS),
        DOMADO(Categoria.ANIMALES), ANIMAL_MUERTO(Categoria.ANIMALES);

        public final Categoria categoria;

        Tipo(Categoria categoria) {
            this.categoria = categoria;
        }
    }

    /** Objetos que entraron (n &gt; 0) o salieron (n &lt; 0) de un cofre. */
    public static final class Cosa {
        public String k;
        public int n;

        public Cosa() {}

        public Cosa(String k, int n) {
            this.k = k;
            this.n = n;
        }
    }

    public Tipo tipo;
    /** Hora real (ms). */
    public long t;
    /** Hora del mundo principal en ticks, para el "Día 12, 14:32:10" de ARK. */
    public long reloj;
    /** Quien lo hizo (null = no se sabe) y su clan. */
    public String actor;
    public String clan;
    /** true si quien lo hizo no es de la base. */
    public boolean ajeno;
    /** Clave de traduccion del bloque, animal o asesino. */
    public String objeto;
    /** Nombre propio: el miembro muerto, la victima, el animal con nombre, el dueno del nucleo... */
    public String nombre;
    public int n = 1;
    public List<Cosa> cosas;
    public String dim;
    public int x, y, z;

    /** Si es la misma accion repetida (se juntan en una linea con x4). */
    boolean igual(Entrada o) {
        return tipo == o.tipo && cosas == null && o.cosas == null && ajeno == o.ajeno
            && java.util.Objects.equals(actor, o.actor) && java.util.Objects.equals(objeto, o.objeto)
            && java.util.Objects.equals(nombre, o.nombre) && java.util.Objects.equals(dim, o.dim)
            // Misma base: las bases no se pueden solapar y su radio por defecto es 16.
            && Math.abs(x - o.x) <= 48 && Math.abs(z - o.z) <= 48;
    }

    boolean seJunta() {
        return switch (tipo) {
            case ATAQUE, DESTRUIDO, COLOCADO, DEMOLIDO, COFRE_ABIERTO -> true;
            default -> false;
        };
    }

    /** Lo que mas importa: no se borra para hacer sitio a lineas de construccion. */
    boolean esConstruccion() {
        return tipo == Tipo.COLOCADO || tipo == Tipo.DEMOLIDO;
    }
}
