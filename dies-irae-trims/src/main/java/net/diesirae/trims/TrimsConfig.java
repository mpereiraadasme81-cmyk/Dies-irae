package net.diesirae.trims;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/dies-irae-trims.json. Todos los valores son POR PIEZA de armadura con ese patron o material
 * (con las 4 piezas iguales el efecto se multiplica por 4). 0 = efecto desactivado.
 */
public class TrimsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("dies-irae-trims.json");

    /** false = los trims vuelven a ser solo decorativos. */
    public boolean activado = true;
    /** Tope de reduccion de dano que pueden dar los trims juntos (0.75 = como mucho -75%). */
    public double reduccionMaxima = 0.75;

    // ---------- Patrones ----------
    /** Centinela: reduccion del dano de proyectiles (0.05 = -5% por pieza). */
    public double centinelaProyectiles = 0.05;
    /** Duna (Arenas movedizas): probabilidad de que tu golpe cuerpo a cuerpo ralentice al objetivo. */
    public double dunaProbabilidadLentitud = 0.06;
    /** Duna: segundos de Lentitud. */
    public double dunaSegundosLentitud = 2.0;
    /** Duna: nivel de la Lentitud (2 = Lentitud II). */
    public int dunaNivelLentitud = 2;
    /** Costa: velocidad nadando (eficiencia de movimiento en agua, 1.0 = como en tierra). */
    public double costaNado = 0.08;
    /** Salvaje: reduccion del dano que hacen los mobs (no jugadores). */
    public double salvajeMobs = 0.05;
    /** Guardian (Onda sonica): probabilidad de devolver una onda sonica a quien te golpea cuerpo a cuerpo. */
    public double guardianProbabilidadOnda = 0.04;
    /** Guardian: dano de la onda (ignora la armadura, como la del warden). */
    public double guardianDanoOnda = 3.0;
    /** Guardian: fuerza con la que la onda empuja al atacante. */
    public double guardianEmpuje = 1.0;
    /** Ojo (Vision): reduccion de la duracion de Ceguera, Oscuridad y Nausea (0.25 por pieza = inmune con 4). */
    public double ojoReduccionCeguera = 0.25;
    /** Ojo: radio en bloques por pieza en el que los jugadores invisibles brillan. */
    public double ojoRadioRevelar = 4.0;
    /** Vex: probabilidad de esquivar por completo un golpe cuerpo a cuerpo (0.025 = 2,5% por pieza). */
    public double vexEsquivar = 0.025;
    /** Marea: bonus de oxigeno bajo el agua (como Respiracion: 1 = un nivel). */
    public double mareaOxigeno = 1.0;
    /** Hocico: dano extra cuerpo a cuerpo contra jugadores. */
    public double hocicoDanoJugadores = 0.03;
    /** Costilla: segundos de Wither I para quien te golpea cuerpo a cuerpo. */
    public double costillaSegundosWither = 1.0;
    /** Aguja: reduccion del dano de las perlas de ender. */
    public double agujaPerlas = 0.15;
    /** Guia: velocidad extra cuando no estas en combate. */
    public double guiaVelocidad = 0.03;
    /** Guia: segundos sin pegar ni recibir golpes de jugadores para dejar de estar en combate. */
    public int guiaSegundosCombate = 10;
    /** Modelador: reduccion del gasto de hambre. */
    public double modeladorHambre = 0.10;
    /** Silencio: dano extra al golpear por la espalda. */
    public double silencioEspalda = 0.04;
    /** Criador: curacion extra recibida (regeneracion, comida, pociones...). */
    public double criadorCuracion = 0.05;
    /** Anfitrion: al matar a un jugador, segundos de Absorcion (el nivel es el numero de piezas). */
    public double anfitrionSegundosAbsorcion = 10.0;
    /** Flujo: reduccion del dano de caida. */
    public double flujoCaida = 0.10;
    /** Rayo: probabilidad de que un golpe cuerpo a cuerpo suelte una chispa. */
    public double rayoProbabilidad = 0.04;
    /** Rayo: dano extra de la chispa (2 = un corazon). */
    public double rayoDano = 3.0;

    // ---------- Materiales ----------
    /** Hierro: puntos de armadura. */
    public double hierroArmadura = 0.5;
    /** Cobre: reduccion del tiempo que pasas ardiendo. */
    public double cobreArdiendo = 0.10;
    /** Oro: segundos extra de Regeneracion al comer manzanas doradas (normales o encantadas). */
    public double oroSegundosRegeneracion = 2.0;
    /** Esmeralda: vida maxima extra (1 = medio corazon). */
    public double esmeraldaVida = 1.0;
    /** Diamante: probabilidad de que la PROPIA pieza con trim de diamante no pierda durabilidad (como Irrompibilidad). */
    public double diamanteDurabilidad = 0.25;
    /** Lapislazuli: eficiencia de minado (como Eficiencia, en puntos). */
    public double lapisMinado = 1.0;
    /** Amatista: bloques extra de caida sin dano. */
    public double amatistaCaida = 1.0;
    /** Redstone: velocidad de movimiento extra. */
    public double redstoneVelocidad = 0.015;
    /** Cuarzo: dano de ataque extra. */
    public double cuarzoDano = 0.02;
    /** Netherita (Furia): dano extra por cada golpe seguido al mismo rival (0.015 = +1,5% por golpe y pieza). */
    public double netheritaDanoPorGolpe = 0.015;
    /** Netherita: maximo de golpes que cuentan para la racha. */
    public int netheritaGolpesMaximos = 5;
    /** Netherita: segundos sin golpear (o cambiar de rival) para que se pierda la racha. */
    public double netheritaSegundosRacha = 3.0;
    /** Resina: velocidad agachado extra. */
    public double resinaAgachado = 0.03;

    public static TrimsConfig load() {
        TrimsConfig config = new TrimsConfig();
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    TrimsConfig leida = GSON.fromJson(r, TrimsConfig.class);
                    if (leida != null) config = leida;
                }
            }
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, w);
            }
        } catch (Exception e) {
            DiesIraeTrims.LOGGER.error("No se pudo leer {}, uso los valores por defecto", PATH, e);
        }
        return config;
    }
}
