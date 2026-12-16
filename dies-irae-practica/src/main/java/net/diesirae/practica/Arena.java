package net.diesirae.practica;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Locale;
import java.util.Random;

/**
 * Arenas de práctica. Cada una es un terreno con relieve parecido a un bioma natural
 * (Llanura, Badlands, Desierto, Sabana, Montaña) o la arena plana de entrenamiento,
 * encerrado por paredes y techo invisibles.
 */
public final class Arena {
    private Arena() {}

    /** Aire libre por encima del punto más alto del terreno. */
    public static final int ALTO = 16;
    /** Bloques de suelo por debajo del nivel base. */
    private static final int FONDO = 5;
    /** Lo más alto que puede llegar una arena (para limpiar lo que dejó otra más alta en el mismo sitio). */
    public static final int ALTO_MAXIMO = 11 + ALTO + 1;

    public enum Bioma {
        PLANO("Entrenamiento", 0),
        LLANURA("Llanura", 3),
        BADLANDS("Badlands", 9),
        DESIERTO("Desierto", 4),
        SABANA("Sabana", 3),
        MONTANA("Montaña", 11);

        public final String nombre;
        /** Altura máxima del relieve sobre la base. */
        public final int relieve;

        Bioma(String nombre, int relieve) {
            this.nombre = nombre;
            this.relieve = relieve;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Bioma deId(String id) {
            for (Bioma b : values()) if (b.id().equalsIgnoreCase(id)) return b;
            return null;
        }

        /** Los biomas naturales (los que salen al azar en las partidas). */
        public static final Bioma[] NATURALES = {LLANURA, BADLANDS, DESIERTO, SABANA, MONTANA};
    }

    // ---------- Bloques (por id: en 26.4 algunos colores ya no tienen campo en Blocks) ----------

    static BlockState b(String id, Block porDefecto) {
        Block bl = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).orElse(porDefecto);
        return bl.defaultBlockState();
    }

    private static BlockState hojas(String id) {
        BlockState h = b(id, Blocks.OAK_LEAVES);
        return h.hasProperty(LeavesBlock.PERSISTENT) ? h.setValue(LeavesBlock.PERSISTENT, true) : h;
    }

    private static final String[] BANDAS = {"terracotta", "orange_terracotta", "yellow_terracotta", "terracotta", "red_terracotta",
        "white_terracotta", "orange_terracotta", "brown_terracotta", "light_gray_terracotta", "orange_terracotta", "terracotta", "red_terracotta"};

    // ---------- Ruido (value noise fractal, sin depender de clases de Minecraft) ----------

    private static final class Ruido {
        private final long semilla;

        Ruido(long semilla) {
            this.semilla = semilla;
        }

        private double valor(int x, int z) {
            long h = semilla ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
            h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
            h = (h ^ (h >>> 29)) * 0x94D049BB133111EBL;
            h ^= h >>> 32;
            return (h & 0xFFFFFF) / (double) 0xFFFFFF * 2 - 1;
        }

        private static double suave(double t) {
            return t * t * (3 - 2 * t);
        }

        double en(double x, double z) {
            int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
            double fx = suave(x - x0), fz = suave(z - z0);
            double a = valor(x0, z0), b = valor(x0 + 1, z0), c = valor(x0, z0 + 1), d = valor(x0 + 1, z0 + 1);
            double arriba = a + (b - a) * fx, abajo = c + (d - c) * fx;
            return arriba + (abajo - arriba) * fz;
        }

        /** Entre -1 y 1 aproximadamente. */
        double fbm(double x, double z, int octavas) {
            double total = 0, amp = 1, frec = 1, norma = 0;
            for (int i = 0; i < octavas; i++) {
                total += en(x * frec, z * frec) * amp;
                norma += amp;
                amp *= 0.5;
                frec *= 2;
            }
            return total / norma;
        }
    }

    // ---------- Construcción ----------

    /** Arena plana de entrenamiento (con piscina). */
    public static int construir(ServerLevel s, BlockPos centro, int radio) {
        return construir(s, centro, radio, Bioma.PLANO, 0);
    }

    /** Construye la arena centrada en {@code centro} (la base del terreno queda justo debajo). */
    public static int construir(ServerLevel s, BlockPos centro, int radio, Bioma bioma, long semilla) {
        if (bioma == Bioma.PLANO) return construirPlana(s, centro, radio);
        int flags = Block.UPDATE_CLIENTS;
        int y0 = centro.getY();
        int lado = radio * 2 + 1;
        int[][] alt = new int[lado][lado];
        Ruido ruido = new Ruido(semilla);
        Ruido ruido2 = new Ruido(semilla * 31 + 7);
        Random rnd = new Random(semilla);
        int relieve = bioma.relieve;

        // 1) Mapa de alturas.
        for (int dx = -radio; dx <= radio; dx++) {
            for (int dz = -radio; dz <= radio; dz++) {
                double x = centro.getX() + dx, z = centro.getZ() + dz;
                double n;
                switch (bioma) {
                    case DESIERTO -> n = (ruido.fbm(x / 18.0, z / 9.0, 2) + 1) / 2; // dunas alargadas
                    case BADLANDS -> {
                        double m = (ruido.fbm(x / 22.0, z / 22.0, 3) + 1) / 2;
                        n = Math.floor(Math.pow(m, 1.6) * 4) / 4.0; // mesetas en escalones
                    }
                    case MONTANA -> {
                        double m = (ruido.fbm(x / 16.0, z / 16.0, 4) + 1) / 2;
                        double borde = Math.min(1, Math.sqrt(dx * dx + dz * dz) / radio);
                        n = Math.pow(m, 1.3) * (0.35 + 0.65 * borde); // picos hacia los bordes, centro jugable
                    }
                    default -> n = (ruido.fbm(x / 20.0, z / 20.0, 3) + 1) / 2;
                }
                int h = (int) Math.round(Math.clamp(n, 0.0, 1.0) * relieve);
                // Zonas de aparición (los dos lados) más bajas para que nadie empiece en un pico.
                if (Math.abs(Math.abs(dx) - (radio - 4)) <= 2) h = Math.min(h, Math.max(1, relieve / 3));
                alt[dx + radio][dz + radio] = Math.max(1, h);
            }
        }

        int techo = y0 + relieve + ALTO + 1;
        BlockState barrera = Blocks.BARRIER.defaultBlockState();
        BlockState aire = Blocks.AIR.defaultBlockState();
        BlockState piedra = Blocks.STONE.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int puestos = 0;

        // 2) Terreno, aire, paredes y techo.
        for (int dx = -radio - 1; dx <= radio + 1; dx++) {
            for (int dz = -radio - 1; dz <= radio + 1; dz++) {
                int x = centro.getX() + dx, z = centro.getZ() + dz;
                boolean exterior = Math.abs(dx) == radio + 1 || Math.abs(dz) == radio + 1;
                if (exterior) {
                    for (int y = y0 - FONDO; y <= y0 + ALTO_MAXIMO; y++) {
                        s.setBlock(p.set(x, y, z), y < y0 ? piedra : y <= techo ? barrera : aire, flags);
                        puestos++;
                    }
                    continue;
                }
                int top = y0 + alt[dx + radio][dz + radio] - 1; // bloque de superficie
                double mancha = ruido2.fbm(x / 7.0, z / 7.0, 2);
                for (int y = y0 - FONDO; y <= y0 + ALTO_MAXIMO; y++) {
                    BlockState st;
                    if (y == techo) st = barrera;
                    else if (y > top) st = aire; // también borra lo que sobre por encima del techo
                    else st = capa(bioma, y, top, y0, mancha, rnd);
                    s.setBlock(p.set(x, y, z), st, flags);
                    puestos++;
                }
            }
        }

        // 3) Decoración: plantas, cactus y árboles (no en las zonas de aparición).
        for (int dx = -radio + 1; dx <= radio - 1; dx++) {
            for (int dz = -radio + 1; dz <= radio - 1; dz++) {
                if (Math.abs(Math.abs(dx) - (radio - 4)) <= 3) continue;
                int x = centro.getX() + dx, z = centro.getZ() + dz;
                int top = y0 + alt[dx + radio][dz + radio] - 1;
                BlockState suelo = s.getBlockState(p.set(x, top, z));
                puestos += decorar(s, bioma, x, top + 1, z, suelo, rnd.nextDouble(), rnd, techo - 2);
            }
        }
        return puestos;
    }

    private static BlockState capa(Bioma bioma, int y, int top, int y0, double mancha, Random rnd) {
        int prof = top - y; // 0 = superficie
        int sobreBase = y - y0;
        return switch (bioma) {
            case LLANURA -> prof == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : prof <= 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
            case SABANA -> {
                if (prof == 0) yield mancha > 0.35 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
                yield prof <= 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
            }
            case DESIERTO -> prof <= 3 ? Blocks.SAND.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
            case BADLANDS -> {
                if (prof == 0 && sobreBase <= 1) yield Blocks.RED_SAND.defaultBlockState();
                if (prof <= 1 && sobreBase <= 1) yield b("red_sandstone", Blocks.SANDSTONE);
                yield b(BANDAS[Math.floorMod(y, BANDAS.length)], Blocks.TERRACOTTA);
            }
            case MONTANA -> {
                if (prof == 0) {
                    if (sobreBase >= 8) yield Blocks.SNOW_BLOCK.defaultBlockState();
                    if (sobreBase >= 6) yield mancha > 0 ? Blocks.STONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
                    if (sobreBase >= 4 && mancha > 0.2) yield Blocks.STONE.defaultBlockState();
                    yield Blocks.GRASS_BLOCK.defaultBlockState();
                }
                if (prof <= 2 && sobreBase < 4) yield Blocks.DIRT.defaultBlockState();
                yield (mancha < -0.4 && rnd.nextInt(6) == 0) ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            }
            default -> Blocks.STONE.defaultBlockState();
        };
    }

    private static int decorar(ServerLevel s, Bioma bioma, int x, int y, int z, BlockState suelo, double r, Random rnd, int maxY) {
        int flags = Block.UPDATE_CLIENTS;
        boolean pasto = suelo.is(Blocks.GRASS_BLOCK);
        boolean arena = suelo.is(Blocks.SAND) || suelo.is(Blocks.RED_SAND);
        boolean terracota = BuiltInRegistries.BLOCK.getKey(suelo.getBlock()).getPath().contains("terracotta");
        BlockPos pos = new BlockPos(x, y, z);
        switch (bioma) {
            case LLANURA -> {
                if (!pasto) return 0;
                if (r < 0.005) return arbolRoble(s, pos, rnd, maxY);
                if (r < 0.035) { s.setBlock(pos, flor(rnd), flags); return 1; }
                if (r < 0.22) { s.setBlock(pos, b("short_grass", Blocks.AIR), flags); return 1; }
            }
            case SABANA -> {
                if (!pasto && !suelo.is(Blocks.COARSE_DIRT)) return 0;
                if (r < 0.006) return arbolAcacia(s, pos, rnd, maxY);
                if (pasto && r < 0.25) { s.setBlock(pos, b("short_grass", Blocks.AIR), flags); return 1; }
            }
            case DESIERTO -> {
                if (!arena) return 0;
                if (r < 0.008) return cactus(s, pos, rnd);
                if (r < 0.022) { s.setBlock(pos, b("dead_bush", Blocks.AIR), flags); return 1; }
            }
            case BADLANDS -> {
                if (arena && r < 0.006) return cactus(s, pos, rnd);
                if ((arena || terracota) && r < 0.02) { s.setBlock(pos, b("dead_bush", Blocks.AIR), flags); return 1; }
            }
            case MONTANA -> {
                if (!pasto) return 0;
                if (r < 0.008) return arbolAbeto(s, pos, rnd, maxY);
                if (r < 0.08) { s.setBlock(pos, b("short_grass", Blocks.AIR), flags); return 1; }
            }
            default -> {}
        }
        return 0;
    }

    private static BlockState flor(Random rnd) {
        String[] flores = {"dandelion", "poppy", "cornflower", "oxeye_daisy", "azure_bluet"};
        return b(flores[rnd.nextInt(flores.length)], Blocks.AIR);
    }

    private static int cactus(ServerLevel s, BlockPos pos, Random rnd) {
        int alto = 1 + rnd.nextInt(3);
        for (int i = 0; i < alto; i++) s.setBlock(pos.above(i), Blocks.CACTUS.defaultBlockState(), Block.UPDATE_CLIENTS);
        return alto;
    }

    private static int arbolRoble(ServerLevel s, BlockPos base, Random rnd, int maxY) {
        int alto = 4 + rnd.nextInt(2);
        if (base.getY() + alto + 2 >= maxY) return 0;
        BlockState tronco = b("oak_log", Blocks.OAK_LOG), hoja = hojas("oak_leaves");
        int n = 0;
        for (int dy = alto - 2; dy <= alto + 1; dy++) {
            int r = dy >= alto ? 1 : 2;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.abs(dx) == r && Math.abs(dz) == r && (dy == alto + 1 || rnd.nextBoolean())) continue;
                s.setBlock(base.offset(dx, dy, dz), hoja, Block.UPDATE_CLIENTS);
                n++;
            }
        }
        for (int i = 0; i < alto; i++) { s.setBlock(base.above(i), tronco, Block.UPDATE_CLIENTS); n++; }
        return n;
    }

    private static int arbolAcacia(ServerLevel s, BlockPos base, Random rnd, int maxY) {
        if (base.getY() + 7 >= maxY) return 0;
        BlockState tronco = b("acacia_log", Blocks.OAK_LOG), hoja = hojas("acacia_leaves");
        int n = 0;
        int dxDir = rnd.nextBoolean() ? 1 : -1, dzDir = rnd.nextBoolean() ? 1 : -1;
        BlockPos p = base;
        for (int i = 0; i < 3; i++) { s.setBlock(p, tronco, Block.UPDATE_CLIENTS); p = p.above(); n++; }
        for (int i = 0; i < 2; i++) { p = p.offset(dxDir, 0, dzDir); s.setBlock(p, tronco, Block.UPDATE_CLIENTS); p = p.above(); n++; }
        // Copa plana y ancha.
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (Math.abs(dx) + Math.abs(dz) > 4) continue;
            s.setBlock(p.offset(dx, 0, dz), hoja, Block.UPDATE_CLIENTS);
            n++;
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) { s.setBlock(p.offset(dx, 1, dz), hoja, Block.UPDATE_CLIENTS); n++; }
        return n;
    }

    private static int arbolAbeto(ServerLevel s, BlockPos base, Random rnd, int maxY) {
        int alto = 6 + rnd.nextInt(3);
        if (base.getY() + alto + 1 >= maxY) return 0;
        BlockState tronco = b("spruce_log", Blocks.OAK_LOG), hoja = hojas("spruce_leaves");
        int n = 0;
        for (int dy = 2; dy <= alto; dy++) {
            int r = (alto - dy) % 3 == 2 ? 2 : (alto - dy) <= 1 ? 0 : 1;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                s.setBlock(base.offset(dx, dy, dz), hoja, Block.UPDATE_CLIENTS);
                n++;
            }
        }
        s.setBlock(base.above(alto + 1), hoja, Block.UPDATE_CLIENTS);
        for (int i = 0; i < alto; i++) { s.setBlock(base.above(i), tronco, Block.UPDATE_CLIENTS); n++; }
        return n;
    }

    /** Altura de los pies en esa columna: primer bloque sólido de arriba abajo (sin contar barreras ni hojas). */
    public static int suelo(ServerLevel s, int x, int z, BlockPos centro, Bioma bioma) {
        int techo = centro.getY() + bioma.relieve + ALTO;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = techo; y > centro.getY() - FONDO; y--) {
            BlockState st = s.getBlockState(p.set(x, y, z));
            if (st.isAir() || st.is(Blocks.BARRIER) || st.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
            if (!st.getCollisionShape(s, p).isEmpty()) return y + 1;
        }
        return centro.getY();
    }

    // ---------- Arena plana (entrenamiento) ----------

    private static int construirPlana(ServerLevel s, BlockPos centro, int radio) {
        int flags = Block.UPDATE_CLIENTS;
        int y = centro.getY();
        BlockState suelo = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState luz = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState borde = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState barrera = Blocks.BARRIER.defaultBlockState();
        BlockState aire = Blocks.AIR.defaultBlockState();
        BlockState agua = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int puestos = 0;
        int px0 = centro.getX() - radio + 2, pz0 = centro.getZ() - radio + 2;

        for (int dx = -radio - 1; dx <= radio + 1; dx++) {
            for (int dz = -radio - 1; dz <= radio + 1; dz++) {
                int x = centro.getX() + dx, z = centro.getZ() + dz;
                boolean exterior = Math.abs(dx) == radio + 1 || Math.abs(dz) == radio + 1;
                boolean enPiscina = x >= px0 && x < px0 + 5 && z >= pz0 && z < pz0 + 5;
                boolean bordePiscina = x >= px0 - 1 && x <= px0 + 5 && z >= pz0 - 1 && z <= pz0 + 5;
                s.setBlock(p.set(x, y - 2, z), bordePiscina ? borde : suelo, flags);
                if (enPiscina) {
                    s.setBlock(p.set(x, y - 4, z), borde, flags);
                    s.setBlock(p.set(x, y - 3, z), agua, flags);
                    s.setBlock(p.set(x, y - 2, z), agua, flags);
                    s.setBlock(p.set(x, y - 1, z), agua, flags);
                } else if (bordePiscina) {
                    s.setBlock(p.set(x, y - 4, z), borde, flags);
                    s.setBlock(p.set(x, y - 3, z), borde, flags);
                    s.setBlock(p.set(x, y - 1, z), borde, flags);
                } else {
                    boolean conLuz = (dx % 6 == 0) && (dz % 6 == 0) && !exterior;
                    s.setBlock(p.set(x, y - 1, z), exterior ? borde : conLuz ? luz : suelo, flags);
                }
                puestos += 2;
                for (int dy = 0; dy <= ALTO; dy++) {
                    BlockState bl = exterior ? (dy == 0 ? borde : barrera) : aire;
                    s.setBlock(p.set(x, y + dy, z), bl, flags);
                    puestos++;
                }
                s.setBlock(p.set(x, y + ALTO + 1, z), barrera, flags);
                for (int dy = ALTO + 2; dy <= ALTO_MAXIMO; dy++) s.setBlock(p.set(x, y + dy, z), aire, flags);
                s.setBlock(p.set(x, y - 5, z), aire, flags);
                puestos++;
            }
        }
        return puestos;
    }

    /** Borra (deja en aire) el sitio de una arena anterior más grande. */
    public static void vaciar(ServerLevel s, BlockPos centro, int radio) {
        BlockState aire = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -radio - 1; dx <= radio + 1; dx++)
            for (int dz = -radio - 1; dz <= radio + 1; dz++)
                for (int y = centro.getY() - FONDO; y <= centro.getY() + ALTO_MAXIMO; y++) {
                    p.set(centro.getX() + dx, y, centro.getZ() + dz);
                    if (!s.getBlockState(p).isAir()) s.setBlock(p, aire, Block.UPDATE_CLIENTS);
                }
    }

    /** Quita todo lo que no sea jugador de la arena (objetos tirados, flechas, perlas, bots que sobren). */
    public static void limpiar(ServerLevel s, BlockPos centro, int radio) {
        AABB caja = new AABB(centro.getX() - radio - 2, centro.getY() - 8, centro.getZ() - radio - 2,
            centro.getX() + radio + 3, centro.getY() + ALTO + 16, centro.getZ() + radio + 3);
        for (Entity e : s.getEntities((Entity) null, caja, e -> !(e instanceof Player))) e.discard();
    }
}
