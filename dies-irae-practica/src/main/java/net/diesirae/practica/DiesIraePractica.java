package net.diesirae.practica;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
 * Servidor de práctica PvP de Dies Irae: lobby con menús, colas 1v1 a 5v5 (con y sin ELO),
 * arenas automáticas, bots que hacen combos, duelos, espectadores y estadísticas.
 * Funciona solo con instalarlo en el servidor (menús de cofre, clientes vanilla).
 */
public class DiesIraePractica implements ModInitializer {
    public static final String MOD_ID = "dies-irae-practica";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PracticaComandos.registrar();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Practica.alArrancar(server);
            if (System.getenv("DIESIRAE_AUDIT") != null) empezarAuditoria(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Practica.alParar());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Practica.tick(server);
            if (AUDITORIA != null) tickAuditoria(server);
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Practica.alEntrar(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Practica.alDesconectar(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((viejo, nuevo, vivo) -> {
            if (Practica.config.modoServidor) Practica.irALobby(nuevo);
        });

        UseItemCallback.EVENT.register((jugador, nivel, mano) -> {
            if (Practica.accion(jugador.getItemInHand(mano)) == null) return InteractionResult.PASS;
            if (jugador instanceof ServerPlayer sp) Practica.usarObjeto(sp, jugador.getItemInHand(mano));
            return InteractionResult.SUCCESS;
        });

        // Al cargar el mundo los zombis vuelven con su IA vanilla: se la cambiamos otra vez.
        ServerEntityEvents.ENTITY_LOAD.register((entidad, mundo) -> {
            if (!Bots.esBot(entidad) || Bots.IA.containsKey(entidad.getUUID())) return;
            Zombie bot = (Zombie) entidad;
            if (Bots.partida(bot) != null && !Practica.PARTIDA_DE.containsKey(bot.getUUID())) {
                // Bot de una partida que ya no existe (se cerró el servidor a mitad).
                bot.discard();
                return;
            }
            Bots.instalarIA(bot);
            Bots.DUELOS.putIfAbsent(bot.getUUID(), new Bots.Duelo(mundo.getGameTime(), Bots.dueno(bot)));
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entidad, mundo) -> {
            if (Bots.esBot(entidad)) Bots.IA.remove(entidad.getUUID());
        });

        // Las armaduras de los pabellones del lobby no se rompen ni se les quita nada.
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((jugador, nivel, mano, entidad, golpe) ->
            entidad.entityTags().contains(Lobby.TAG) && !jugador.isCreative() ? InteractionResult.FAIL : InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((jugador, nivel, mano, entidad, golpe) ->
            entidad.entityTags().contains(Lobby.TAG) && !jugador.isCreative() ? InteractionResult.FAIL : InteractionResult.PASS);

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (entidad.entityTags().contains(Lobby.TAG) && !(fuente.getEntity() instanceof net.minecraft.world.entity.player.Player pl && pl.isCreative())) return false;
            if (!Practica.permitirDano(entidad, fuente.getEntity())) return false;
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
            Entity atacante = fuente.getEntity();
            Practica.alRecibirDano(entidad, atacante, dano);
            Bots.alRecibirDano(entidad, atacante, dano);
            if (atacante != null && fuente.getDirectEntity() == atacante) {
                BotCombateGoal victima = Bots.IA.get(entidad.getUUID());
                if (victima != null) victima.alRecibirGolpe();
                BotCombateGoal pegador = Bots.IA.get(atacante.getUUID());
                if (pegador != null) pegador.alPegar();
            }
            if (AUDITORIA != null && entidad.entityTags().contains("diesirae_muneco")) AUDITORIA.merge(entidad.getUUID(), dano, Float::sum);
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entidad, fuente, cantidad) -> {
            if (Practica.alMorir(entidad, fuente.getEntity())) {
                if (!Bots.esBot(entidad)) entidad.setHealth(entidad.getMaxHealth());
                return false;
            }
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
                // Mientras tengas bots libres fuera no mueres de verdad: no pierdes el inventario.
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
    }

    // ---------- Auditoría en CI ----------

    private static Map<UUID, Float> AUDITORIA;
    private static final List<Zombie> BOTS_AUDITORIA = new ArrayList<>();
    private static final List<Zombie> MUNECOS = new ArrayList<>();
    private static final List<Practica.Partida> EXHIBICIONES = new ArrayList<>();
    private static final Map<String, Integer> COMBOS_EXHIBICION = new HashMap<>();
    private static int ticksAuditoria;
    private static Zombie PRESA, PERSEGUIDOR;
    private static int ticksCerca, ticksMedidos;

    /**
     * 1) Un bot de cada estilo contra un muñeco quieto: tienen que pegarle.
     * 2) Exhibiciones de bots (1v1 espada, 2v2 mazo, 5v5 hacha) en la dimensión de arenas: tienen que terminar
     *    solas, con combos, y dejar las arenas libres.
     */
    private static void empezarAuditoria(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            if (server.getLevel(Practica.DIM_ARENAS) == null) throw new IllegalStateException("no existe la dimensión de arenas");
            Practica.config.cuentaAtras = 2;
            Practica.config.duracionMaxima = 150;
            ServerLevel s = server.overworld();
            int y = -60;
            for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) s.setChunkForced(cx, cz, true);
            Arena.construir(s, new BlockPos(0, y, 0), 14);
            if (!s.getBlockState(new BlockPos(15, y + 3, 0)).is(net.minecraft.world.level.block.Blocks.BARRIER))
                throw new IllegalStateException("falta la pared de barrera");
            int i = 0;
            for (Estilo e : Estilo.values()) {
                double x = -9 + i * 9;
                Zombie muneco = new Zombie(s);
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
                BOTS_AUDITORIA.add(bot);
                MUNECOS.add(muneco);
                i++;
            }
            // Persecución: el bot empieza mirando hacia el otro lado, con una pared en medio, y el objetivo se mueve en círculo.
            for (int cx = 17; cx <= 20; cx++) for (int cz = -2; cz <= 1; cz++) s.setChunkForced(cx, cz, true);
            for (int x = 293; x <= 307; x++) for (int dy = 0; dy < 3; dy++)
                s.setBlockAndUpdate(new BlockPos(x, y + dy, -3), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            PRESA = new Zombie(s);
            PRESA.snapTo(304, y, 3, 0, 0);
            PRESA.setNoAi(true);
            PRESA.setPersistenceRequired();
            PRESA.addTag("diesirae_muneco");
            PRESA.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            PRESA.setHealth(1000);
            s.addFreshEntity(PRESA);
            PERSEGUIDOR = Bots.crear(s, new Vec3(300.5, y, -9.5), 180, Estilo.ESPADA, Nivel.de(3), null);
            PERSEGUIDOR.setTarget(PRESA);
            // Lobby y un terreno de cada bioma (en la dimensión de arenas, lejos de las partidas).
            ServerLevel arenas = server.getLevel(Practica.DIM_ARENAS);
            for (int cx = -3; cx <= 2; cx++) for (int cz = 30; cz <= 34; cz++) arenas.setChunkForced(cx, cz, true);
            net.minecraft.world.phys.Vec3 lobby = Lobby.construir(arenas, new BlockPos(0, 100, 500));
            if (!arenas.getBlockState(BlockPos.containing(lobby).below()).isSolid()) throw new IllegalStateException("el lobby no tiene suelo donde se aparece");
            int bx = -40000;
            for (Arena.Bioma b : Arena.Bioma.NATURALES) {
                for (int cx = (bx - 20) >> 4; cx <= (bx + 20) >> 4; cx++) for (int cz = -2; cz <= 1; cz++) arenas.setChunkForced(cx, cz, true);
                BlockPos c = new BlockPos(bx, 100, 0);
                int n = Arena.construir(arenas, c, 17, b, 12345L);
                int ys = Arena.suelo(arenas, bx + 13, 0, c, b);
                LOGGER.info("bioma {}: {} bloques, suelo en la aparición y={}", b.nombre, n, ys);
                if (ys < 100 || ys > 100 + b.relieve + 1) throw new IllegalStateException("aparición rara en " + b.nombre + ": y=" + ys);
                bx += 100;
            }
            auditarKits(s);
            var presets = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET);
            if (presets.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_PRESET,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "practica"))).isEmpty())
                throw new IllegalStateException("falta el tipo de mundo diesirae:practica");
            if (Practica.mundoVacio(s) || !Practica.mundoVacio(server.getLevel(Practica.DIM_ARENAS)))
                throw new IllegalStateException("la detección de mundo vacío falla");
            LOGGER.info("tipo de mundo diesirae:practica registrado");
            EXHIBICIONES.add(Practica.exhibicion(Modo.ESPADA, 1, 4));
            EXHIBICIONES.add(Practica.exhibicion(Modo.MAZO, 2, 3));
            EXHIBICIONES.add(Practica.exhibicion(Modo.HACHA, 5, 2));
            for (Practica.Partida pa : EXHIBICIONES) {
                if (pa == null) throw new IllegalStateException("no se pudo crear la exhibición");
                if (pa.parts.size() != pa.tamano * 2) throw new IllegalStateException("faltan bots en la exhibición " + pa.modo);
            }
            AUDITORIA = new HashMap<>();
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    /** Kits de serie, kit custom de un admin y orden propio de un jugador (con un jugador falso). */
    private static void auditarKits(ServerLevel s) {
        var fp = net.fabricmc.fabric.api.entity.FakePlayer.get(s);
        var inv = fp.getInventory();
        for (Modo m : Modo.DE_SERIE) {
            List<String> faltan = Kits.dar(fp, m);
            int n = 0, pociones = 0;
            for (int i = 0; i < 41; i++) {
                var st = inv.getItem(i);
                if (st.isEmpty()) continue;
                n++;
                var cont = st.get(net.minecraft.core.component.DataComponents.CONTAINER);
                if (cont != null) pociones += (int) cont.nonEmptyItemCopyStream().filter(x -> x.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS)).count();
            }
            LOGGER.info("kit {}: {} objetos, {} pociones en shulkers, faltan (mods no cargados en CI): {}", m.id(), n, pociones, faltan);
            if (n < 4) throw new IllegalStateException("kit " + m.id() + " casi vacío");
            boolean conExtras = m == Modo.DIESIRAE || m == Modo.DISCOS || m == Modo.GANCHO || m == Modo.TRIDENTE;
            if (conExtras && pociones != 54) throw new IllegalStateException("kit " + m.id() + ": los shulkers tienen " + pociones + " pociones");
        }
        // Kit custom de un admin.
        inv.clearContent();
        inv.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
        var manzanas = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 3);
        inv.setItem(5, manzanas);
        if (KitsCustom.crear(fp, "auditoria_kit", "Kit de prueba") == null) throw new IllegalStateException("no se pudo crear el kit custom");
        Modo custom = Modo.deId("auditoria_kit");
        if (custom == null || !custom.esCustom()) throw new IllegalStateException("el kit custom no es un modo");
        Kits.dar(fp, custom);
        if (inv.getItem(5).getCount() != 3 || !inv.getItem(0).is(net.minecraft.world.item.Items.DIAMOND_SWORD))
            throw new IllegalStateException("el kit custom no se dio bien");
        // Orden propio: la espada al hueco 8 y la carne al 0.
        KitsCustom.empezarEdicion(fp, Modo.ESPADA);
        var espada = inv.getItem(0);
        inv.setItem(0, inv.getItem(8));
        inv.setItem(8, espada);
        KitsCustom.guardarEdicion(fp);
        Kits.dar(fp, Modo.ESPADA);
        if (!inv.getItem(8).is(net.minecraft.world.item.Items.NETHERITE_SWORD) || !inv.getItem(0).is(net.minecraft.world.item.Items.COOKED_BEEF))
            throw new IllegalStateException("el orden del kit no se aplicó");
        int total = 0;
        for (int i = 0; i < 41; i++) if (inv.getItem(i).is(net.minecraft.world.item.Items.NETHERITE_SWORD)) total++;
        if (total != 1) throw new IllegalStateException("el orden duplicó objetos");
        KitsCustom.restablecer(fp, Modo.ESPADA);
        KitsCustom.borrar("auditoria_kit");
        if (Modo.deId("auditoria_kit") != null) throw new IllegalStateException("el kit custom no se borró");
        LOGGER.info("kits custom y orden propio OK");
    }

    private static void tickAuditoria(MinecraftServer server) {
        ticksAuditoria++;
        try {
            for (Practica.Partida pa : EXHIBICIONES) {
                if (pa.estado == Practica.Partida.Estado.FIN && !COMBOS_EXHIBICION.containsKey(pa.id)) {
                    int combo = 0, golpes = 0;
                    for (Practica.Partida.Part p : pa.parts) { combo = Math.max(combo, p.comboMax); golpes += p.golpes; }
                    COMBOS_EXHIBICION.put(pa.id, combo);
                    LOGGER.info("exhibición {} {}v{}: ganador {}, golpes {}, combo máximo {}",
                        pa.modo, pa.tamano, pa.tamano, pa.ganador, golpes, combo);
                }
            }
            if (ticksAuditoria <= 400 && PRESA != null && PRESA.isAlive()) {
                double a = ticksAuditoria * 0.05;
                PRESA.teleportTo(300.5 + 4 * Math.cos(a), PRESA.getY(), 3.5 + 4 * Math.sin(a));
                if (ticksAuditoria > 120) {
                    ticksMedidos++;
                    if (PERSEGUIDOR.distanceTo(PRESA) < 4) ticksCerca++;
                }
            }
            if (ticksAuditoria == 400) {
                float danoPresa = AUDITORIA.getOrDefault(PRESA.getUUID(), 0f);
                LOGGER.info("persecución: daño={} cerca {}/{} ticks", danoPresa, ticksCerca, ticksMedidos);
                if (danoPresa <= 0) throw new IllegalStateException("el bot no alcanzó al objetivo que se mueve detrás de la pared");
                if (ticksCerca < ticksMedidos / 2) throw new IllegalStateException("el bot no sigue bien al objetivo (" + ticksCerca + "/" + ticksMedidos + ")");
                for (int i = 0; i < MUNECOS.size(); i++) {
                    Zombie m = MUNECOS.get(i);
                    Zombie b = BOTS_AUDITORIA.get(i);
                    float dano = AUDITORIA.getOrDefault(m.getUUID(), 0f);
                    LOGGER.info("bot {}: vivo={} daño al muñeco={}", b.getCustomName().getString(), b.isAlive(), dano);
                    if (dano <= 0) throw new IllegalStateException("el bot " + b.getCustomName().getString() + " no pegó");
                }
            }
            boolean cerradas = true;
            for (Practica.Partida pa : EXHIBICIONES) if (Practica.PARTIDAS.containsKey(pa.id)) cerradas = false;
            if (cerradas && ticksAuditoria > 400) {
                for (Practica.Partida pa : EXHIBICIONES)
                    if (!COMBOS_EXHIBICION.containsKey(pa.id)) throw new IllegalStateException("la exhibición " + pa.modo + " no terminó bien");
                int mejor = COMBOS_EXHIBICION.values().stream().mapToInt(Integer::intValue).max().orElse(0);
                if (mejor < 2) throw new IllegalStateException("ningún bot hizo combos (máximo " + mejor + ")");
                if (Practica.arenaLibre() != 0) throw new IllegalStateException("las arenas no quedaron libres");
                // Lobby automático: sin lobby guardado se construye solo en el spawn y hay suelo donde apareces.
                Practica.config.lobbyDimension = "";
                Practica.asegurarLobby();
                ServerLevel ln = Practica.nivelLobby();
                Vec3 lp = Practica.posLobby(ln);
                if (Practica.config.lobbyDimension.isEmpty() || ln.getBlockState(BlockPos.containing(lp).below()).isAir())
                    throw new IllegalStateException("el lobby automático no quedó bien");
                LOGGER.info("lobby automático en {} {}", Practica.config.lobbyDimension, lp);
                LOGGER.info("DIESIRAE_AUDIT OK (practica)");
                Runtime.getRuntime().halt(0);
            }
            if (ticksAuditoria > 20 * 200) throw new IllegalStateException("las exhibiciones no terminaron a tiempo");
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
