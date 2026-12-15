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
        p("dune", "Duna", c -> menos(c.dunaFuego) + " daño de fuego y lava");
        p("coast", "Costa", c -> mas(c.costaNado) + " velocidad nadando");
        p("wild", "Salvaje", c -> menos(c.salvajeMobs) + " daño de mobs");
        p("ward", "Guardián", c -> menos(c.guardianExplosiones) + " daño de explosiones");
        p("eye", "Ojo", c -> "quien te golpea brilla " + num(c.ojoSegundosBrillo) + " s");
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
        m("gold", "Oro", c -> mas(c.oroVelocidadAtaque) + " velocidad de ataque");
        m("emerald", "Esmeralda", c -> "+" + num(c.esmeraldaVida) + " vida máxima");
        m("diamond", "Diamante", c -> "+" + num(c.diamanteDureza) + " dureza");
        m("lapis", "Lapislázuli", c -> "+" + num(c.lapisMinado) + " eficiencia de minado");
        m("amethyst", "Amatista", c -> "+" + num(c.amatistaCaida) + " bloques de caída segura");
        m("redstone", "Redstone", c -> mas(c.redstoneVelocidad) + " velocidad");
        m("quartz", "Cuarzo", c -> mas(c.cuarzoDano) + " daño de ataque");
        m("netherite", "Netherita", c -> mas(c.netheritaEmpuje) + " resistencia al empuje");
        m("resin", "Resina", c -> "+" + num(c.resinaAgachado) + " velocidad agachado");
    }

    private static void p(String id, String nombre, Function<TrimsConfig, String> d) { PATRONES.put(id, new Texto(nombre, d)); }
    private static void m(String id, String nombre, Function<TrimsConfig, String> d) { MATERIALES.put(id, new Texto(nombre, d)); }

    static String num(double v) {
        String s = v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
        return s.replace('.', ',');
    }

    static String pct(double v) { return num(v * 100) + "%"; }
    static String mas(double v) { return "+" + pct(v); }
    static String menos(double v) { return "-" + pct(v); }
}
