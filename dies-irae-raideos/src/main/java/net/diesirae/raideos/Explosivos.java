package net.diesirae.raideos;

import com.mojang.math.Transformation;
import net.diesirae.raideos.mixin.ItemDisplayAccessor;
import net.diesirae.raideos.registro.Autor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Cargas plantadas (C4 y polvora), cohetes en vuelo y la explosion de raideo. */
public final class Explosivos {
    public enum Tipo { C4, POLVORA, COHETE }

    private static final class Carga {
        Tipo tipo;
        ServerLevel level;
        BlockPos bloque;
        Direction cara;
        int ticksRestantes;
        int ticksTotales;
        UUID colocador;
        Autor autor;
        Display.ItemDisplay visual;
        ItemStack objeto;
    }

    private static final class Cohete {
        Entity entidad;
        UUID tirador;
        Autor autor;
        int vida;
    }

    private static final List<Carga> CARGAS = new ArrayList<>();
    private static final List<Cohete> COHETES = new ArrayList<>();
    public static final String TAG_COHETE = "diesirae_cohete";

    private Explosivos() {}

    /** true si se pueden usar explosivos ahora; si no, avisa al jugador. */
    public static boolean puedeUsar(ServerPlayer jugador) {
        if (DiesIraeRaideos.config().soloConPvp && !DiesIraeRaideos.pvpActivo()) {
            jugador.sendOverlayMessage(Component.literal("Los explosivos solo funcionan cuando el PvP está activo.").withStyle(ChatFormatting.RED));
            return false;
        }
        return true;
    }

    public static void plantar(ServerPlayer jugador, Tipo tipo, BlockPos bloque, Direction cara, ItemStack objeto) {
        plantar((ServerLevel) jugador.level(), jugador.getUUID(), tipo, bloque, cara, objeto);
    }

    static void plantar(ServerLevel level, UUID colocador, Tipo tipo, BlockPos bloque, Direction cara, ItemStack objeto) {
        Carga c = new Carga();
        c.tipo = tipo;
        c.level = level;
        c.bloque = bloque.immutable();
        c.cara = cara;
        // El C4 (como en ARK) no tiene mecha: espera armado hasta que su dueno aprieta el mando.
        c.ticksTotales = c.ticksRestantes = tipo == Tipo.C4 ? -1 : 20 * Math.max(1, DiesIraeRaideos.config().segundosPolvora);
        c.colocador = colocador;
        c.autor = Autor.de(level.getServer().getPlayerList().getPlayer(colocador));
        c.objeto = objeto.copyWithCount(1);

        // Se ve la carga pegada a la cara del bloque (un item display vanilla, no hace falta renderer propio).
        Display.ItemDisplay d = new Display.ItemDisplay(net.minecraft.world.entity.EntityTypes.ITEM_DISPLAY, level);
        Vec3 centro = Vec3.atCenterOf(bloque).add(cara.getStepX() * 0.53, cara.getStepY() * 0.53, cara.getStepZ() * 0.53);
        d.setPos(centro.x, centro.y, centro.z);
        ((ItemDisplayAccessor) d).diesirae$setItemStack(c.objeto.copy());
        Quaternionf rot = cara.getRotation().mul(new Quaternionf().rotationX((float) (-Math.PI / 2)));
        ((net.diesirae.raideos.mixin.DisplayAccessor) d).diesirae$setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(0.55f, 0.55f, 0.55f), new Quaternionf()));
        d.addTag("diesirae_carga");
        level.addFreshEntity(d);
        c.visual = d;
        CARGAS.add(c);
        level.playSound(null, centro.x, centro.y, centro.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 0.8f, tipo == Tipo.C4 ? 1.4f : 1.0f);
    }

    /** Mando de C4: detona todos los C4 de ese jugador a su alcance. Devuelve cuantos. */
    public static int detonar(ServerLevel level, UUID dueno, Vec3 desde) {
        double alcance = DiesIraeRaideos.config().alcanceMando;
        int n = 0;
        for (Carga c : CARGAS) {
            if (c.tipo != Tipo.C4 || c.ticksRestantes >= 0 || c.level != level || !c.colocador.equals(dueno)) continue;
            if (c.visual == null || c.visual.position().distanceTo(desde) > alcance) continue;
            c.ticksRestantes = Math.max(1, DiesIraeRaideos.config().ticksDetonacion) + 2 * n++;
        }
        return n;
    }

    /** C4 armados de ese jugador (en cualquier sitio). */
    public static int c4Armados(UUID dueno) {
        int n = 0;
        for (Carga c : CARGAS) if (c.tipo == Tipo.C4 && c.ticksRestantes < 0 && c.colocador.equals(dueno)) n++;
        return n;
    }

    public static void registrarCohete(Entity entidad, ServerPlayer tirador) {
        Cohete c = new Cohete();
        c.entidad = entidad;
        c.tirador = tirador.getUUID();
        c.autor = Autor.de(tirador);
        COHETES.add(c);
    }

    /** Llamado por el mixin de Projectile cuando un cohete choca. */
    public static void impactoCohete(Entity entidad, Vec3 donde, BlockPos bloque) {
        Iterator<Cohete> it = COHETES.iterator();
        UUID tirador = null;
        Autor autor = null;
        while (it.hasNext()) {
            Cohete c = it.next();
            if (c.entidad == entidad) {
                tirador = c.tirador;
                autor = c.autor;
                it.remove();
            }
        }
        if (entidad.level() instanceof ServerLevel level) {
            ServerPlayer p = tirador == null ? null : level.getServer().getPlayerList().getPlayer(tirador);
            explotar(level, donde, bloque, Tipo.COHETE, p, autor);
        }
        entidad.discard();
    }

    static void tick(MinecraftServer server) {
        Iterator<Carga> it = CARGAS.iterator();
        while (it.hasNext()) {
            Carga c = it.next();
            if (c.visual == null || c.visual.isRemoved() || c.level.getBlockState(c.bloque).isAir()) {
                // El bloque ya no esta (o alguien quito la carga): cae como objeto.
                quitarVisual(c);
                soltar(c);
                it.remove();
                continue;
            }
            Vec3 pos = c.visual.position();
            if (c.ticksRestantes < 0) {
                // C4 armado: luz roja que parpadea cada segundo.
                if (c.level.getGameTime() % 20 == 0) {
                    c.level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF2020, 1.0f), pos.x, pos.y, pos.z, 2, 0.02, 0.02, 0.02, 0);
                    c.level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.4f, 2.0f);
                }
                continue;
            }
            c.ticksRestantes--;
            // Pitido cada vez mas rapido (el C4 detonado pita muy rapido hasta explotar).
            int intervalo = c.tipo == Tipo.C4 ? 3 : c.ticksRestantes > c.ticksTotales / 2 ? 20 : c.ticksRestantes > 40 ? 10 : 4;
            if (c.ticksRestantes % intervalo == 0) {
                c.level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 1.2f, c.tipo == Tipo.C4 ? 2.0f : 1.5f);
                c.level.sendParticles(c.tipo == Tipo.C4 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 4, 0.05, 0.05, 0.05, 0.01);
            }
            if (c.ticksRestantes > 0) continue;
            it.remove();
            quitarVisual(c);
            ServerPlayer p = server.getPlayerList().getPlayer(c.colocador);
            if (c.tipo == Tipo.POLVORA && c.level.getRandom().nextDouble() < DiesIraeRaideos.config().probabilidadFalloPolvora) {
                c.level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
                c.level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y, pos.z, 10, 0.1, 0.1, 0.1, 0.02);
                soltar(c);
                if (p != null) p.sendOverlayMessage(Component.literal("La carga de pólvora falló. Recógela y vuelve a ponerla.").withStyle(ChatFormatting.YELLOW));
                continue;
            }
            explotar(c.level, pos, c.bloque, c.tipo, p, c.autor);
        }

        Iterator<Cohete> ic = COHETES.iterator();
        while (ic.hasNext()) {
            Cohete c = ic.next();
            if (c.entidad.isRemoved()) {
                ic.remove();
                continue;
            }
            if (++c.vida > 100) { // 5 s sin chocar: se pierde
                c.entidad.discard();
                ic.remove();
                continue;
            }
            if (c.entidad.level() instanceof ServerLevel l) {
                Vec3 p = c.entidad.position();
                l.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                l.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0);
            }
        }
    }

    private static void quitarVisual(Carga c) {
        if (c.visual != null && !c.visual.isRemoved()) c.visual.discard();
    }

    private static void soltar(Carga c) {
        Vec3 p = Vec3.atCenterOf(c.bloque).add(c.cara.getStepX() * 0.8, c.cara.getStepY() * 0.8, c.cara.getStepZ() * 0.8);
        ItemEntity e = new ItemEntity(c.level, p.x, p.y, p.z, c.objeto.copy());
        c.level.addFreshEntity(e);
    }

    /**
     * Explosion de raideo: dana a entidades como una explosion normal (sin romper nada) y resta vida a los bloques
     * de alrededor: 100% al del centro, 50% a 1 bloque, 25% a 2 bloques (solo el C4 llega a 2).
     */
    public static void explotar(ServerLevel level, Vec3 donde, BlockPos centro, Tipo tipo, ServerPlayer causante) {
        explotar(level, donde, centro, tipo, causante, Autor.de(causante));
    }

    static void explotar(ServerLevel level, Vec3 donde, BlockPos centro, Tipo tipo, ServerPlayer causante, Autor autor) {
        RaideosConfig.Danos d = DiesIraeRaideos.config().dano;
        double base = switch (tipo) {
            case C4 -> d.c4;
            case COHETE -> d.cohete;
            case POLVORA -> d.polvora;
        };
        int alcance = tipo == Tipo.C4 ? 2 : 1;
        float potencia = tipo == Tipo.C4 ? 3f : tipo == Tipo.COHETE ? 2f : 1.5f;
        level.explode(causante, donde.x, donde.y, donde.z, potencia, false, Level.ExplosionInteraction.NONE);
        for (BlockPos p : BlockPos.betweenClosed(centro.offset(-alcance, -alcance, -alcance), centro.offset(alcance, alcance, alcance))) {
            int dist = Math.max(Math.abs(p.getX() - centro.getX()), Math.max(Math.abs(p.getY() - centro.getY()), Math.abs(p.getZ() - centro.getZ())));
            double mult = dist == 0 ? 1.0 : dist == 1 ? 0.5 : 0.25;
            VidaBloques.danar(level, p.immutable(), base * mult, causante, autor);
        }
        if (causante != null) {
            Nucleos.Nucleo n = Nucleos.en(level, centro);
            if (n != null && n.protegidoOffline())
                causante.sendOverlayMessage(Component.literal("Base con protección offline: el daño se reduce mucho.").withStyle(ChatFormatting.AQUA));
            else if (!level.getBlockState(centro).isAir())
                causante.sendOverlayMessage(VidaBloques.descripcion(level, centro, level.getBlockState(centro)));
        }
    }

    /** Quita (sin soltar nada) las cargas puestas a esa distancia. */
    static void quitarCerca(ServerLevel level, BlockPos centro, int radio) {
        CARGAS.removeIf(c -> {
            if (c.level != level || centro.distChessboard(c.bloque) > radio) return false;
            quitarVisual(c);
            return true;
        });
    }

    static int cargasActivas() {
        return CARGAS.size();
    }

    static void limpiar() {
        for (Carga c : CARGAS) {
            quitarVisual(c);
            soltar(c);
        }
        CARGAS.clear();
        COHETES.clear();
    }
}
