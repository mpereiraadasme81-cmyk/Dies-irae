package net.diesirae.armas.explorador;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Busca la estructura mas cercana poco a poco: cada tick avanza solo unos milisegundos, para no congelar el servidor como
 * hace /locate cuando la estructura esta lejos. Mira solo los chunks donde el generador podria ponerla, en anillos cada vez
 * mas lejanos, y para cuando ya no puede haber otra mas cerca.
 */
final class Busqueda {
    record Hallazgo(BlockPos pos, ChunkPos chunk) {}

    final GrupoEstructura grupo;
    final ServerLevel nivel;
    int ticks;

    private final BlockPos origen;
    private final ChunkPos chunkOrigen;
    private final double radioMaximo;
    private final Set<Long> excluidas;
    private final ChunkGeneratorStructureState estado;
    private final Iterator<Map.Entry<StructurePlacement, List<Holder<Structure>>>> pendientes;

    private Map.Entry<StructurePlacement, List<Holder<Structure>>> actual;
    private Iterator<ChunkPos> candidatos;
    private int anillo;
    /** Chunk cuyas estructuras se estan calculando en los hilos de generacion (null si ninguno). */
    private CompletableFuture<ChunkResult<ChunkAccess>> calculo;
    private ChunkPos esperado;
    private Hallazgo mejor;
    private double mejorDistancia = Double.MAX_VALUE;

    /** excluidas: chunks (ChunkPos.pack) de estructuras que no valen porque ya se encontraron antes. */
    Busqueda(GrupoEstructura grupo, ServerLevel nivel, BlockPos origen, double radioMaximo, Set<Long> excluidas) {
        this.grupo = grupo;
        this.nivel = nivel;
        this.origen = origen;
        this.chunkOrigen = ChunkPos.containing(origen);
        this.radioMaximo = radioMaximo;
        this.excluidas = excluidas;
        this.estado = nivel.getChunkSource().getGeneratorState();
        Map<StructurePlacement, List<Holder<Structure>>> sitios = new LinkedHashMap<>();
        for (Holder<Structure> e : grupo.estructuras()) {
            for (StructurePlacement sitio : estado.getPlacementsForStructure(e))
                sitios.computeIfAbsent(sitio, k -> new ArrayList<>()).add(e);
        }
        this.pendientes = sitios.entrySet().iterator();
    }

    /** Avanza hasta esa hora (System.nanoTime). true si ha terminado: el resultado esta en {@link #resultado()}. */
    boolean avanzar(long hasta) {
        do {
            if (!resolver()) return false;
            if (candidatos == null || !candidatos.hasNext()) {
                if (!siguienteTanda()) return true;
                continue;
            }
            mirar(candidatos.next());
        } while (System.nanoTime() - hasta < 0);
        return false;
    }

    /** La mas cercana encontrada hasta ahora (null si ninguna). */
    Hallazgo resultado() {
        return mejor;
    }

    /** Hasta que distancia (bloques) se ha mirado ya. */
    int distanciaMirada() {
        return actual != null && actual.getKey() instanceof RandomSpreadStructurePlacement r
            ? (int) Math.min(radioMaximo, minimaDelAnillo(r, anillo)) : 0;
    }

    /** Prepara el siguiente anillo, o el siguiente tipo de colocacion. false = no queda nada por mirar. */
    private boolean siguienteTanda() {
        if (actual != null && actual.getKey() instanceof RandomSpreadStructurePlacement r
            && minimaDelAnillo(r, anillo + 1) <= Math.min(radioMaximo, mejorDistancia)) {
            candidatos = anillo(r, ++anillo);
            return true;
        }
        if (!pendientes.hasNext()) return false;
        actual = pendientes.next();
        anillo = 0;
        if (actual.getKey() instanceof RandomSpreadStructurePlacement r) candidatos = anillo(r, 0);
        else if (actual.getKey() instanceof ConcentricRingsStructurePlacement c) {
            List<ChunkPos> todos = estado.getRingPositionsFor(c);
            candidatos = todos == null ? null : todos.iterator();
        } else candidatos = null;
        return true;
    }

    /** Ninguna estructura de ese anillo puede estar mas cerca que esto. */
    private static double minimaDelAnillo(RandomSpreadStructurePlacement r, int anillo) {
        return Math.max(0, anillo - 1) * 16.0 * r.spacing();
    }

    /** El borde de un cuadrado de casillas alrededor del jugador; en cada casilla solo hay un chunk posible. */
    private Iterator<ChunkPos> anillo(RandomSpreadStructurePlacement r, int radio) {
        int lado = radio * 2;
        int total = radio == 0 ? 1 : lado * 4;
        return new Iterator<>() {
            private int i;

            @Override
            public boolean hasNext() {
                return i < total;
            }

            @Override
            public ChunkPos next() {
                int x = 0, z = 0;
                if (radio > 0) {
                    int k = i % lado;
                    switch (i / lado) {
                        case 0 -> { x = -radio + k; z = -radio; }
                        case 1 -> { x = radio; z = -radio + k; }
                        case 2 -> { x = radio - k; z = radio; }
                        default -> { x = -radio; z = radio - k; }
                    }
                }
                i++;
                return r.getPotentialStructureChunk(estado.getLevelSeed(),
                    chunkOrigen.x() + r.spacing() * x, chunkOrigen.z() + r.spacing() * z);
            }
        };
    }

    /** Descarta lo que se puede descartar con cuentas; lo que queda se calcula en {@link #resolver()}. */
    private void mirar(ChunkPos chunk) {
        StructurePlacement sitio = actual.getKey();
        double d = distancia(sitio.getLocatePos(chunk));
        if (d >= mejorDistancia || d > radioMaximo || excluidas.contains(chunk.pack())) return;
        if (!sitio.isStructureChunk(estado, chunk.x(), chunk.z()) || !nivel.getWorldBorder().isWithinBounds(chunk)) return;
        for (Holder<Structure> e : actual.getValue()) {
            if (nivel.structureManager().checkStructurePresence(chunk, e.value(), sitio, false) == StructureCheckResult.START_NOT_PRESENT) continue;
            // Falta calcular las estructuras de ese chunk (sin generar el terreno). Se pide desde otro hilo porque desde el
            // del servidor getChunkFuture espera a que acabe.
            esperado = chunk;
            ServerChunkCache chunks = nivel.getChunkSource();
            calculo = CompletableFuture.supplyAsync(
                    () -> chunks.getChunkFuture(chunk.x(), chunk.z(), ChunkStatus.STRUCTURE_STARTS, true), Util.backgroundExecutor())
                .thenCompose(f -> f);
            return;
        }
    }

    /** true si ya no hay ningun chunk calculandose. */
    private boolean resolver() {
        if (calculo == null) return true;
        if (!calculo.isDone()) {
            // El ticket dura 1 tick: hay que renovarlo o el chunk se descarga antes de estar listo.
            nivel.getChunkSource().addTicket(new Ticket(TicketType.UNKNOWN, ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS)), esperado);
            return false;
        }
        ChunkAccess chunk = calculo.isCompletedExceptionally() ? null : calculo.join().orElse(null);
        if (chunk == null) chunk = nivel.getChunk(esperado.x(), esperado.z(), ChunkStatus.STRUCTURE_STARTS);
        calculo = null;
        for (Holder<Structure> e : actual.getValue()) {
            StructureStart inicio = nivel.structureManager().getStartForStructure(e.value(), chunk);
            if (inicio == null || inicio.getPieces().isEmpty()) continue;
            // La primera pieza es el centro de la aldea, la entrada de la fortaleza...
            mejor = new Hallazgo(inicio.getPieces().get(0).getBoundingBox().getCenter(), esperado);
            mejorDistancia = distancia(actual.getKey().getLocatePos(esperado));
            break;
        }
        return true;
    }

    private double distancia(BlockPos p) {
        return Math.hypot(p.getX() - origen.getX(), p.getZ() - origen.getZ());
    }
}
