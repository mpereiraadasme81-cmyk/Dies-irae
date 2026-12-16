package net.diesirae.trims;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Nombre y descripcion (por pieza) de cada patron y material. Lo usa el tooltip del cliente y la auditoria. */
public final class Textos {
    private Textos() {}

    public record Texto(String nombre, Function<TrimsConfig, String> descripcion) {}

    public static final Map<String, Texto> PATRONES = new LinkedHashMap<>();
    public static final Map<String, Texto> MATERIALES = new LinkedHashMap<>();

    static {
        p("sentry", "Centinela", c -> menos(c.centinelaProyectiles) + " daño de proyectiles");
        p("dune", "Duna", c -> pct(c.dunaProbabilidadLentitud) + " de ralentizar al que golpeas (Lentitud " + romano(c.dunaNivelLentitud) + ", " + num(c.dunaSegundosLentitud) + " s)");
        p("coast", "Costa", c -> mas(c.costaNado) + " velocidad nadando");
        p("wild", "Salvaje", c -> menos(c.salvajeMobs) + " daño de mobs");
        p("ward", "Guardián", c -> pct(c.guardianProbabilidadOnda) + " de devolver una onda sónica al que te golpea (" + num(c.guardianDanoOnda) + " daño)");
        p("eye", "Ojo", c -> menos(c.ojoReduccionCeguera) + " Ceguera/Oscuridad/Náusea, ves invisibles a " + num(c.ojoRadioRevelar) + " bloques");
        p("vex", "Vex", c -> pct(c.vexEsquivar) + " de esquivar un golpe cuerpo a cuerpo");
        p("tide", "Marea", c -> "+" + num(c.mareaOxigeno) + " de respiración bajo el agua");
        p("snout", "Hocico", c -> mas(c.hocicoDanoJugadores) + " daño cuerpo a cuerpo a jugadores");
        p("rib", "Costilla", c -> "quien te golpea recibe Wither " + num(c.costillaSegundosWither) + " s");
        p("spire", "Aguja", c -> menos(c.agujaPerlas) + " daño de perlas de ender");
        p("wayfinder", "Guía", c -> mas(c.guiaVelocidad) + " velocidad fuera de combate");
        p("shaper", "Modelador", c -> menos(c.modeladorHambre) + " gasto de hambre");
        p("silence", "Silencio", c -> mas(c.silencioEspalda) + " daño por la espalda");
        p("raiser", "Criador", c -> mas(c.criadorCuracion) + " curación recibida");
        p("host", "Anfitrión", c -> "al matar a un jugador: Absorción " + num(c.anfitrionSegundosAbsorcion) + " s (nivel = piezas)");
        p("flow", "Flujo", c -> menos(c.flujoCaida) + " daño de caída");
        p("bolt", "Rayo", c -> pct(c.rayoProbabilidad) + " de chispa al golpear (+" + num(c.rayoDano) + " daño)");

        m("iron", "Hierro", c -> "+" + num(c.hierroArmadura) + " armadura");
        m("copper", "Cobre", c -> menos(c.cobreArdiendo) + " tiempo ardiendo");
        m("gold", "Oro", c -> "+" + num(c.oroSegundosRegeneracion) + " s de Regeneración al comer manzanas doradas");
        m("emerald", "Esmeralda", c -> "+" + num(c.esmeraldaVida) + " vida máxima");
        m("diamond", "Diamante", c -> "esta pieza pierde un " + pct(c.diamanteDurabilidad) + " menos de durabilidad");
        m("lapis", "Lapislázuli", c -> "+" + num(c.lapisMinado) + " eficiencia de minado");
        m("amethyst", "Amatista", c -> "+" + num(c.amatistaCaida) + " bloques de caída segura");
        m("redstone", "Redstone", c -> mas(c.redstoneVelocidad) + " velocidad");
        m("quartz", "Cuarzo", c -> mas(c.cuarzoDano) + " daño de ataque");
        m("netherite", "Netherita", c -> mas(c.netheritaDanoPorGolpe) + " daño por golpe seguido al mismo rival (hasta " + c.netheritaGolpesMaximos + ")");
        m("resin", "Resina", c -> "+" + num(c.resinaAgachado) + " velocidad agachado");
    }

    private static void p(String id, String nombre, Function<TrimsConfig, String> d) { PATRONES.put(id, new Texto(nombre, d)); }
    private static void m(String id, String nombre, Function<TrimsConfig, String> d) { MATERIALES.put(id, new Texto(nombre, d)); }

    static String num(double v) {
        String s = v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
        return s.replace('.', ',');
    }

    static String romano(int n) {
        return switch (n) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V"; default -> String.valueOf(n); };
    }

    static String pct(double v) { return num(v * 100) + "%"; }
    static String mas(double v) { return "+" + pct(v); }
    static String menos(double v) { return "-" + pct(v); }
}
