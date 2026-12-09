package net.diesirae.reglas.afk;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Estado AFK: /afk -> unos segundos quieto (preparacion) -> inmortal hasta que te mueves o haces algo.
 *
 * Para entrar: no estar en combate (mod de reglas), ningun enemigo a radioEnemigos bloques, no estar en la tormenta,
 * estar en el suelo (o en el agua), no ir montado ni planeando.
 * Mientras estas AFK: no recibes dano (salvo danosQueAtraviesan), no te pueden empujar y no puedes pegar, usar
 * objetos, abrir cofres, romper ni poner bloques: cualquier tecla de movimiento o accion te saca del AFK
 * (y esa accion se cancela).
 */
public final class Afk {
    private static final Identifier ANTES = Identifier.fromNamespaceAndPath("diesirae", "afk");

    /** Jugador en AFK o preparandose. */
    private static final class Estado {
        double x, y, z;
        /** Tick en que se vuelve inmortal (durante la preparacion) o en que entro (ya activo). */
        long tick;
        boolean activo;
    }

    private static final Map<UUID, Estado> ESTADOS = new HashMap<>();
    /** UUID -> tick a partir del cual puede volver a usar /afk. */
    private static final Map<UUID, Long> ESPERA = new HashMap<>();
    private static List<ResourceKey<DamageType>> atraviesan = List.of();
    private static MinecraftServer servidor;

    private Afk() {}

    static ReglasConfig.Afk cfg() {
        return DiesIraeReglas.config().afk;
    }

    public static void register() {
        recargarDanos();
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            servidor = s;
            ESTADOS.clear();
            ESPERA.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> servidor = null);
        ServerTickEvents.END_SERVER_TICK.register(Afk::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ESTADOS.remove(handler.player.getUUID());
        });

        // Inmortalidad.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entidad, fuente, cantidad) -> {
            if (!(entidad instanceof ServerPlayer p) || !estaAfk(p)) return true;
            return atraviesa(fuente);
        });
        // Cualquier dano durante la preparacion la cancela.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entidad, fuente, base, dano, bloqueado) -> {
            if (!(entidad instanceof ServerPlayer p)) return;
            Estado e = ESTADOS.get(p.getUUID());
            if (e != null && !e.activo) cancelarPreparacion(p, "Te han hecho daño.");
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> ESTADOS.remove(entidad.getUUID()));

        // Acciones: te sacan del AFK y no se hacen (nada de pegar o saquear siendo inmortal).
        UseItemCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(ANTES, (jugador, nivel, mano) -> accion(jugador));
        UseBlockCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(ANTES, (jugador, nivel, mano, golpe) -> accion(jugador));
        UseEntityCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(ANTES, (jugador, nivel, mano, entidad, golpe) -> accion(jugador));
        AttackEntityCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(ANTES, (jugador, nivel, mano, entidad, golpe) -> accion(jugador));
        AttackBlockCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
        AttackBlockCallback.EVENT.register(ANTES, (jugador, nivel, mano, pos, cara) -> accion(jugador));

        FabricLoader.getInstance().getObjectShare().put("dies-irae:afk",
            (Predicate<Entity>) e -> e instanceof ServerPlayer p && estaAfk(p));
    }

    public static void recargarDanos() {
        List<ResourceKey<DamageType>> lista = new ArrayList<>();
        for (String s : cfg().danosQueAtraviesan) {
            Identifier id = s == null ? null : Identifier.tryParse(s);
            if (id == null) {
                DiesIraeReglas.LOGGER.error("Tipo de daño no válido en danosQueAtraviesan: {}", s);
                continue;
            }
            lista.add(ResourceKey.create(Registries.DAMAGE_TYPE, id));
        }
        atraviesan = lista;
    }

    public static boolean atraviesa(DamageSource fuente) {
        for (ResourceKey<DamageType> k : atraviesan) if (fuente.is(k)) return true;
        return false;
    }

    /** true solo cuando ya es inmortal (no durante la preparacion). */
    public static boolean estaAfk(ServerPlayer p) {
        Estado e = ESTADOS.get(p.getUUID());
        return e != null && e.activo;
    }

    public static boolean preparando(ServerPlayer p) {
        Estado e = ESTADOS.get(p.getUUID());
        return e != null && !e.activo;
    }

    // ---------------------------------------------------------------- comando

    /** /afk: entra (o sale si ya estaba). Devuelve el mensaje de error, o null si fue bien. */
    public static String alternar(ServerPlayer p) {
        if (ESTADOS.containsKey(p.getUUID())) {
            if (preparando(p)) cancelarPreparacion(p, null);
            else salir(p, "Has salido del modo AFK.");
            return null;
        }
        if (!cfg().activado) return "El modo AFK está desactivado en este servidor.";
        String motivo = motivoNoPuede(p);
        if (motivo != null) return motivo;
        long ahora = p.level().getServer().getTickCount();
        Long libre = ESPERA.get(p.getUUID());
        if (libre != null && libre > ahora) {
            return "Espera " + ((libre - ahora + 19) / 20) + " s para volver a usar /afk.";
        }

        Estado e = new Estado();
        e.x = p.getX();
        e.y = p.getY();
        e.z = p.getZ();
        ESTADOS.put(p.getUUID(), e);
        if (cfg().segundosPreparacion <= 0) {
            activar(p, e, ahora);
        } else {
            e.tick = ahora + cfg().segundosPreparacion * 20L;
            p.sendSystemMessage(Component.literal("No te muevas: en " + cfg().segundosPreparacion
                + " s entras en modo AFK.").withStyle(ChatFormatting.YELLOW));
        }
        return null;
    }

    /** Por que no puede entrar (o seguir preparandose) en AFK, o null si puede. */
    private static String motivoNoPuede(ServerPlayer p) {
        if (p.isSpectator()) return "No puedes usar /afk en espectador.";
        if (enCombate(p)) return "No puedes usar /afk en combate.";
        ServerPlayer enemigo = enemigoCerca(p);
        if (enemigo != null) {
            return "Hay un jugador enemigo a menos de " + (int) cfg().radioEnemigos + " bloques.";
        }
        if (cfg().prohibidoEnTormenta && enTormenta(p)) return "No puedes usar /afk dentro de la tormenta.";
        if (p.isPassenger()) return "Bájate de la montura primero.";
        if (p.isFallFlying()) return "No puedes usar /afk planeando.";
        if (p.isInLava()) return "No puedes usar /afk en la lava.";
        if (!p.onGround() && !p.isInWater()) return "Tienes que estar en el suelo.";
        return null;
    }

    private static void activar(ServerPlayer p, Estado e, long ahora) {
        e.activo = true;
        e.tick = ahora;
        e.x = p.getX();
        e.y = p.getY();
        e.z = p.getZ();
        p.resetFallDistance();
        p.sendSystemMessage(Component.literal("Estás en modo AFK: eres inmortal. Muévete o haz cualquier cosa para salir.")
            .withStyle(ChatFormatting.GREEN));
        anunciar(p.getScoreboardName() + " está AFK.");
    }

    private static void cancelarPreparacion(ServerPlayer p, String motivo) {
        ESTADOS.remove(p.getUUID());
        p.sendSystemMessage(Component.literal("AFK cancelado" + (motivo == null ? "." : ": " + motivo))
            .withStyle(ChatFormatting.RED));
    }

    private static void salir(ServerPlayer p, String texto) {
        ESTADOS.remove(p.getUUID());
        long ahora = p.level().getServer().getTickCount();
        if (cfg().segundosEsperaEntreUsos > 0) ESPERA.put(p.getUUID(), ahora + cfg().segundosEsperaEntreUsos * 20L);
        p.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.YELLOW));
        p.sendSystemMessage(Component.literal("Ya no eres inmortal.").withStyle(ChatFormatting.RED), true);
        anunciar(p.getScoreboardName() + " ya no está AFK.");
    }

    private static InteractionResult accion(Player jugador) {
        if (!(jugador instanceof ServerPlayer p) || !ESTADOS.containsKey(p.getUUID())) return InteractionResult.PASS;
        if (preparando(p)) {
            cancelarPreparacion(p, "has hecho una acción.");
        } else {
            salir(p, "Has salido del modo AFK.");
        }
        return InteractionResult.FAIL;
    }

    // ---------------------------------------------------------------- tick

    private static void tick(MinecraftServer server) {
        if (ESTADOS.isEmpty()) return;
        long ahora = server.getTickCount();
        Iterator<Map.Entry<UUID, Estado>> it = ESTADOS.entrySet().iterator();
        List<Runnable> despues = new ArrayList<>();
        while (it.hasNext()) {
            Map.Entry<UUID, Estado> en = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            Estado e = en.getValue();
            if (p == null || !p.isAlive()) {
                it.remove();
                continue;
            }
            boolean pulsa = pulsaTeclas(p);
            if (!e.activo) {
                // Preparacion: quieto, sin combate y sin enemigos cerca hasta el final.
                String motivo = pulsa || p.distanceToSqr(e.x, e.y, e.z) > 0.25 ? "te has movido." : null;
                if (motivo == null && ahora % 5 == 0) motivo = motivoNoPuede(p);
                if (motivo != null) {
                    String m = motivo;
                    despues.add(() -> cancelarPreparacion(p, m));
                } else if (ahora >= e.tick) {
                    activar(p, e, ahora);
                } else if (ahora % 10 == 0) {
                    p.sendSystemMessage(Component.literal("AFK en " + ((e.tick - ahora + 19) / 20) + " s… no te muevas")
                        .withStyle(ChatFormatting.YELLOW), true);
                }
                continue;
            }
            // Activo.
            if (pulsa) {
                despues.add(() -> salir(p, "Has salido del modo AFK."));
                continue;
            }
            if (cfg().minutosMaximos > 0 && ahora - e.tick >= cfg().minutosMaximos * 1200L) {
                despues.add(() -> salir(p, "Llevas " + cfg().minutosMaximos + " min en AFK: se acabó la inmortalidad."));
                continue;
            }
            if (p.distanceToSqr(e.x, e.y, e.z) > 0.01) {
                if (cfg().congelarPosicion) {
                    p.teleportTo(e.x, e.y, e.z);
                    p.setDeltaMovement(0, 0, 0);
                    p.resetFallDistance();
                } else {
                    despues.add(() -> salir(p, "Te han movido: has salido del modo AFK."));
                    continue;
                }
            }
            if (ahora % 40 == 0) {
                p.sendSystemMessage(Component.literal("AFK · inmortal").withStyle(ChatFormatting.GREEN), true);
            }
        }
        for (Runnable r : despues) r.run();
        ESPERA.values().removeIf(t -> t <= ahora);
    }

    /**
     * Teclas de movimiento o salto (lo que manda el cliente). Correr y agacharse no cuentan: con "correr/agacharse
     * por alternancia" activado en las opciones el cliente las manda siempre pulsadas aunque estes quieto.
     */
    private static boolean pulsaTeclas(ServerPlayer p) {
        Input in = p.getLastClientInput();
        return in.forward() || in.backward() || in.left() || in.right() || in.jump();
    }

    // ---------------------------------------------------------------- otros mods (ObjectShare)

    private static boolean enCombate(ServerPlayer p) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:en_combate");
        return o instanceof Predicate<?> pr && probar(pr, p);
    }

    private static boolean enTormenta(ServerPlayer p) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:en_tormenta");
        return o instanceof Predicate<?> pr && probar(pr, p);
    }

    @SuppressWarnings("unchecked")
    private static boolean probar(Predicate<?> pr, Entity e) {
        try {
            return ((Predicate<Entity>) pr).test(e);
        } catch (ClassCastException ex) {
            return false;
        }
    }

    /** Mismo jugador o mismo clan. Sin el mod de reglas, nadie es aliado. */
    @SuppressWarnings("unchecked")
    public static boolean sonAliados(UUID a, UUID b) {
        if (a.equals(b)) return true;
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        if (!(o instanceof BiPredicate<?, ?> bp)) return false;
        try {
            return ((BiPredicate<UUID, UUID>) bp).test(a, b);
        } catch (ClassCastException ex) {
            return false;
        }
    }

    /** El enemigo mas cercano dentro del radio (misma dimension, en supervivencia o aventura), o null. */
    public static ServerPlayer enemigoCerca(ServerPlayer p) {
        double r2 = cfg().radioEnemigos * cfg().radioEnemigos;
        ServerPlayer mejor = null;
        double mejorD = Double.MAX_VALUE;
        for (ServerPlayer otro : p.level().getServer().getPlayerList().getPlayers()) {
            if (otro == p || otro.level() != p.level() || otro.isSpectator() || otro.isCreative()) continue;
            if (sonAliados(p.getUUID(), otro.getUUID())) continue;
            double d = otro.distanceToSqr(p);
            if (d <= r2 && d < mejorD) {
                mejor = otro;
                mejorD = d;
            }
        }
        return mejor;
    }

    private static void anunciar(String texto) {
        if (!cfg().anunciar || servidor == null) return;
        servidor.getPlayerList().broadcastSystemMessage(Component.literal(texto).withStyle(ChatFormatting.GRAY), false);
    }
}
