package net.diesirae.armas.armas;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Gancho: un mazo vanilla con nombre, modelo de gancho y la marca custom_data {"diesirae_arma": "gancho"}.
 *  - Golpe: como es un mazo, hace el dano extra por caida de siempre (y le afectan Densidad, Brecha, la pocion Antimazo...).
 *  - Clic derecho: lanza unas cadenas hasta {@code alcance} bloques. Si enganchan un bloque, te arrastran hacia el
 *    durante un momento. Agacharte las suelta. Si no enganchan nada, vuelven sin hacer nada.
 * Las cadenas se dibujan con particulas de bloque de cadena y el tiron es velocidad enviada al cliente:
 * todo vanilla, no hace falta mod en el cliente.
 */
public final class Gancho {
    public static final String MARCA = "diesirae_arma";
    public static final String ID = "gancho";

    /** Estado de las cadenas de cada jugador que tiene una lanzada. */
    private static final class Cadena {
        final ServerLevel nivel;
        final Vec3 ancla;
        /** Ticks que le faltan a la cadena para llegar al ancla (vuela antes de tirar). */
        final int totalVuelo;
        int ticksVuelo;
        int ticksTirando;
        boolean engancho;

        Cadena(ServerLevel nivel, Vec3 ancla, int ticksVuelo, boolean engancho) {
            this.nivel = nivel;
            this.ancla = ancla;
            this.totalVuelo = Math.max(1, ticksVuelo);
            this.ticksVuelo = this.totalVuelo;
            this.engancho = engancho;
        }
    }

    private static final Map<UUID, Cadena> CADENAS = new HashMap<>();

    private Gancho() {}

    private static ArmasConfig.Gancho cfg() {
        return DiesIraeArmas.config().gancho;
    }

    public static void register() {
        UseItemCallback.EVENT.register((jugador, nivel, mano) -> {
            if (nivel.isClientSide() || !(jugador instanceof ServerPlayer sp)) return InteractionResult.PASS;
            ItemStack stack = jugador.getItemInHand(mano);
            if (!esGancho(stack) || !cfg().activado) return InteractionResult.PASS;
            // UseItemCallback salta antes de que vanilla mire el cooldown: lo comprobamos aqui.
            if (jugador.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
            lanzar(sp, stack, mano);
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(Gancho::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CADENAS.remove(handler.player.getUUID()));
    }

    public static boolean esGancho(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        return datos != null && ID.equals(datos.copyTag().getStringOr(MARCA, ""));
    }

    private static void lanzar(ServerPlayer jugador, ItemStack stack, InteractionHand mano) {
        ServerLevel nivel = (ServerLevel) jugador.level();
        Vec3 ojos = jugador.getEyePosition();
        Vec3 fin = ojos.add(jugador.getViewVector(1.0f).scale(cfg().alcance));
        BlockHitResult golpe = nivel.clip(new ClipContext(ojos, fin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, jugador));
        boolean engancho = golpe.getType() == HitResult.Type.BLOCK;
        Vec3 ancla = engancho ? golpe.getLocation() : fin;

        int vuelo = (int) Math.ceil(ojos.distanceTo(ancla) / Math.max(0.5, cfg().velocidadCadena));
        CADENAS.put(jugador.getUUID(), new Cadena(nivel, ancla, vuelo, engancho));

        jugador.getCooldowns().addCooldown(stack, (int) Math.round(cfg().segundosCooldown * 20));
        nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
            SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0f, 0.6f);
        nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(),
            SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        if (engancho && cfg().durabilidadPorUso > 0) {
            stack.hurtAndBreak(cfg().durabilidadPorUso, jugador, mano);
        }
    }

    private static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Cadena>> it = CADENAS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Cadena> e = it.next();
            ServerPlayer jugador = server.getPlayerList().getPlayer(e.getKey());
            Cadena c = e.getValue();
            if (jugador == null || !jugador.isAlive() || jugador.isSpectator() || jugador.level() != c.nivel) {
                it.remove();
                continue;
            }
            if (!seguir(jugador, c)) it.remove();
        }
    }

    /** Avanza un tick las cadenas de un jugador. Devuelve false cuando se sueltan. */
    private static boolean seguir(ServerPlayer jugador, Cadena c) {
        ArmasConfig.Gancho cfg = cfg();
        Vec3 mano = jugador.getEyePosition().add(0, -0.4, 0);

        // 1) La cadena vuela hacia el punto de enganche.
        if (c.ticksVuelo > 0) {
            c.ticksVuelo--;
            double hecho = (double) (c.totalVuelo - c.ticksVuelo) / c.totalVuelo;
            dibujar(c.nivel, mano, mano.lerp(c.ancla, hecho));
            if (c.ticksVuelo > 0) return true;
            if (!c.engancho) {
                c.nivel.playSound(null, c.ancla.x, c.ancla.y, c.ancla.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6f, 1.2f);
                return false;
            }
            // Engancha: sonido y un empujon inicial hacia arriba para despegar.
            c.nivel.playSound(null, c.ancla.x, c.ancla.y, c.ancla.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
            c.nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
            c.nivel.sendParticles(ParticleTypes.CRIT, c.ancla.x, c.ancla.y, c.ancla.z, 8, 0.2, 0.2, 0.2, 0.1);
            if (jugador.onGround()) {
                jugador.setDeltaMovement(jugador.getDeltaMovement().add(0, cfg.impulsoVertical, 0));
            }
        }

        // 2) Tira del jugador hacia el ancla.
        Vec3 hacia = c.ancla.subtract(jugador.position().add(0, jugador.getBbHeight() * 0.5, 0));
        double dist = hacia.length();
        if (jugador.isShiftKeyDown() || dist < cfg.distanciaSoltar || ++c.ticksTirando > cfg.ticksMaximos) {
            c.nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6f, 1.4f);
            return false;
        }
        // Frena al acercarse para no estamparse; conserva un poco de la inercia que llevaba.
        double rapidez = Math.min(cfg.fuerzaTiron, dist * 0.35 + 0.3);
        Vec3 deseada = hacia.normalize().scale(rapidez);
        Vec3 vel = jugador.getDeltaMovement().scale(0.25).add(deseada.scale(0.75));
        jugador.setDeltaMovement(vel);
        jugador.connection.send(new ClientboundSetEntityMotionPacket(jugador));
        if (cfg.anularCaidaAlTirar) jugador.resetFallDistance();
        if (c.ticksTirando % 2 == 0) dibujar(c.nivel, mano, c.ancla);
        return true;
    }

    /** Dibuja la cadena entre dos puntos con trocitos de bloque de cadena. */
    private static void dibujar(ServerLevel nivel, Vec3 desde, Vec3 hasta) {
        BlockParticleOption cadena = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_CHAIN.defaultBlockState());
        double largo = desde.distanceTo(hasta);
        int pasos = Math.max(2, (int) Math.min(80, largo * 2.5));
        for (int i = 0; i <= pasos; i++) {
            Vec3 p = desde.lerp(hasta, (double) i / pasos);
            nivel.sendParticles(cadena, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }
}
