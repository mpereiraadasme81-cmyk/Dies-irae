package net.diesirae.practica;

/**
 * Lo bueno que es el bot. Los números están pensados para que el 1 sea un jugador que recién empieza
 * y el 4 uno que hace críticos, w-tap, strafe, se cubre y come manzanas.
 */
public record Nivel(
    int numero,
    String nombre,
    /** Ticks extra (al azar, de 0 a esto) que tarda en volver a pegar: reacción lenta. */
    int retrasoMaximo,
    /** Probabilidad de intentar el golpe crítico saltando. */
    double probCritico,
    /** Probabilidad de fallar el golpe (solo mueve el brazo). */
    double probFallo,
    /** Alcance en bloques (un jugador tiene 3). */
    double alcance,
    /** Si se mueve de lado mientras pelea, y cada cuánto cambia de lado. */
    boolean strafe,
    int ticksCambioLado,
    /** Retrocede un poco justo después de pegar (w-tap / s-tap). */
    boolean wtap,
    /** Lleva escudo y se cubre (espada y hacha). */
    boolean escudo,
    /** Manzanas doradas que se come cuando le queda poca vida. */
    int manzanas,
    /** Velocidad base (el zombi normal tiene 0,23). */
    double velocidad,
    /** Empuje base extra de todos sus golpes (el del golpe corriendo va aparte). */
    double empuje,
    /** Armadura: 0 hierro, 1 diamante, 2 netherite, 3 netherite con Protección IV. */
    int armadura,
    /** Nivel de Filo del arma. */
    int filo,
    /** Velocidad vertical del salto con el mazo. */
    double saltoMazo,
    /** Probabilidad de que cada golpe sea "corriendo" (reinicia el sprint con w-tap): empuje extra para encadenar. */
    double probSprint,
    /** Probabilidad de saltar justo al recibir un golpe para comerse menos empuje (jump reset). */
    double probJumpReset,
    /** Si encadena: corre detrás del empuje y salta para el crítico mientras sigues en el aire. */
    boolean combos
) {
    public static final Nivel[] NIVELES = {
        new Nivel(1, "Novato",  12, 0.00, 0.30, 2.5, false, 0,  false, false, 0, 0.27, 0.0, 0, 0, 0.85, 0.25, 0.00, false),
        new Nivel(2, "Normal",   6, 0.35, 0.15, 2.8, true,  40, false, false, 1, 0.30, 0.0, 1, 2, 1.05, 0.55, 0.30, true),
        new Nivel(3, "Difícil",  2, 0.65, 0.05, 3.0, true,  25, true,  true,  2, 0.32, 0.0, 2, 3, 1.25, 0.85, 0.60, true),
        new Nivel(4, "Experto",  0, 0.90, 0.00, 3.0, true,  14, true,  true,  4, 0.34, 0.0, 3, 5, 1.40, 1.00, 0.85, true),
    };

    public static Nivel de(int n) {
        return NIVELES[Math.max(1, Math.min(4, n)) - 1];
    }

    public String romano() {
        return switch (numero) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; default -> "IV"; };
    }
}
