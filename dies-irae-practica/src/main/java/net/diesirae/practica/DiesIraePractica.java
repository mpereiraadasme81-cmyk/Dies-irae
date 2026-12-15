package net.diesirae.practica;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mundo de práctica PvP: bots que pelean como jugadores, arena y kits del servidor.
 * Todo es lado servidor (va con "environment": "*" para el mundo local de Martín).
 */
public class DiesIraePractica implements ModInitializer {
    public static final String MOD_ID = "dies-irae-practica";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PracticaComandos.registrar();

        // Al cargar el mundo los zombis vuelven con su IA vanilla: se la cambiamos otra vez.
        ServerEntityEvents.ENTITY_LOAD.register((entidad, mundo) -> {
            if (Bots.esBot(entidad) && !Bots.IA.containsKey(entidad.getUUID())) {
                Zombie bot = (Zombie) entidad;
                Bots.instalarIA(bot);
                Bots.DUELOS.putIfAbsent(bot.getUUID(), new Bots.Duelo(mundo.getGameTime(), Bots.dueno(bot)));
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entidad, mundo) -> {
            if (Bots.esBot(entidad)) Bots.IA.remove(entidad.getUUID());
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (Bots.esBot(entidad)) {
                // Los bots no se hacen daño al caer (el salto del mazo).
                if (fuente.is(DamageTypeTags.IS_FALL)) return false;
                BotCombateGoal ia = Bots.IA.get(entidad.getUUID());
                if (ia != null && fuente.getEntity() instanceof LivingEntity atacante && fuente.getDirectEntity() == atacante
                    && ia.romperEscudo(atacante.getMainHandItem())) return false;
            }
            return true;
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entidad, fuente, base, dano, bloqueado) -> {
            Bots.alRecibirDano(entidad, fuente.getEntity(), dano);
            if (AUDITORIA != null && entidad.entityTags().contains("diesirae_muneco")) AUDITORIA.merge(entidad.getUUID(), dano, Float::sum);
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entidad, fuente, cantidad) -> {
            if (Bots.esBot(entidad)) {
                ServerPlayer ganador = fuente.getEntity() instanceof ServerPlayer sp ? sp : null;
                if (ganador == null && entidad.level() instanceof ServerLevel s) {
                    UUID d = Bots.dueno(entidad);
                    if (d != null && s.getPlayerByUUID(d) instanceof ServerPlayer sp) ganador = sp;
                }
                Bots.botDerrotado((Zombie) entidad, ganador);
                return false;
            }
            if (entidad instanceof ServerPlayer p && p.level() instanceof ServerLevel s) {
                // Mientras tengas bots fuera no mueres de verdad: no pierdes el inventario.
                Zombie asesino = fuente.getEntity() != null && Bots.esBot(fuente.getEntity()) ? (Zombie) fuente.getEntity() : null;
                List<Zombie> mios = Bots.delDueno(s, p.getUUID());
                if (asesino == null && mios.isEmpty()) return true;
                if (asesino == null) asesino = mios.get(0);
                PracticaComandos.curar(p);
                Bots.jugadorDerrotado(p, asesino);
                for (Zombie z : mios) Bots.despawn(z);
                if (!mios.contains(asesino)) Bots.despawn(asesino);
                return false;
            }
            return true;
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) empezarAuditoria(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (AUDITORIA != null && ++ticksAuditoria == 400) terminarAuditoria(server);
        });
    }

    // ---------- Auditoría en CI ----------

    private static Map<UUID, Float> AUDITORIA;
    private static final List<Zombie> BOTS_AUDITORIA = new ArrayList<>();
    private static final List<Husk> MUNECOS = new ArrayList<>();
    private static int ticksAuditoria;

    /** Arena + un bot de cada estilo contra un muñeco quieto; a los 20 s se comprueba que les pegaron. */
    private static void empezarAuditoria(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            ServerLevel s = server.overworld();
            int y = -60;
            for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) s.setChunkForced(cx, cz, true);
            int bloques = Arena.construir(s, new BlockPos(0, y, 0), 14);
            LOGGER.info("arena: {} bloques", bloques);
            if (!s.getBlockState(new BlockPos(15, y + 3, 0)).is(net.minecraft.world.level.block.Blocks.BARRIER))
                throw new IllegalStateException("falta la pared de barrera");
            int i = 0;
            for (Estilo e : Estilo.values()) {
                double x = -9 + i * 9;
                Husk muneco = new Husk(net.minecraft.world.entity.EntityType.HUSK, s);
                muneco.snapTo(x, y, 6, 0, 0);
                muneco.setNoAi(true);
                muneco.setPersistenceRequired();
                muneco.addTag("diesirae_muneco");
                muneco.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                muneco.setHealth(1000);
                s.addFreshEntity(muneco);
                Zombie bot = Bots.crear(s, new Vec3(x, y, 0), 0, e, Nivel.de(4), null);
                bot.setTarget(muneco);
                if (!Bots.IA.containsKey(bot.getUUID())) throw new IllegalStateException("sin IA: " + e);
                if (bot.getMainHandItem().isEmpty()) throw new IllegalStateException("sin arma: " + e);
                BOTS_AUDITORIA.add(bot);
                MUNECOS.add(muneco);
                i++;
            }
            AUDITORIA = new HashMap<>();
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    private static void terminarAuditoria(MinecraftServer server) {
        try {
            for (int i = 0; i < MUNECOS.size(); i++) {
                Husk m = MUNECOS.get(i);
                Zombie b = BOTS_AUDITORIA.get(i);
                float dano = AUDITORIA.getOrDefault(m.getUUID(), 0f);
                LOGGER.info("bot {}: vivo={} pos={} dano al muneco={} vida muneco={}", b.getCustomName().getString(), b.isAlive(),
                    b.position(), dano, m.getHealth());
                if (!b.isAlive()) throw new IllegalStateException("el bot murió solo");
                if (dano <= 0) throw new IllegalStateException("el bot " + b.getCustomName().getString() + " no pegó");
            }
            LOGGER.info("DIESIRAE_AUDIT OK (practica)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
