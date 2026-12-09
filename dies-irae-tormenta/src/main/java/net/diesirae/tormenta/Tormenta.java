package net.diesirae.tormenta;

import net.diesirae.tormenta.Estado.Paso;
import net.diesirae.tormenta.config.TormentaConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ObjectShare;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Nucleo: radio de la zona segura, oleadas, plan por episodio, daño, radiacion y efectos visuales.
 *
 * Para otros mods (ObjectShare de Fabric Loader, sin depender de este jar):
 * dies-irae:tormenta_radio (DoubleSupplier, -1 = sin tormenta), dies-irae:en_tormenta y dies-irae:irradiado
 * (Predicate&lt;Entity&gt;).
 */
public final class Tormenta {
    private static final String ARCHIVO_ESTADO = "dies-irae-tormenta.json";

    private static MinecraftServer servidor;
    private static Estado estado = new Estado();
    private static Path rutaEstado;
    private static Set<ResourceKey<Level>> dimensiones = Set.of(Level.OVERWORLD);
    private static List<MobEffectInstanceFactory> efectos = List.of();
    private static int colorBorde = 0x8A2BE2;

    /** Jugadores que estaban en la tormenta el segundo anterior. */
    private static final Set<UUID> DENTRO = new HashSet<>();
    private static final Map<UUID, ServerBossEvent> BARRAS = new HashMap<>();
    /** Avisos ya dados en el paso actual (0 = "empieza a cerrarse"). */
    private static final Set<Integer> AVISADOS = new HashSet<>();

    private record MobEffectInstanceFactory(Holder<MobEffect> efecto, int amplificador) {
        MobEffectInstance crear() {
            return new MobEffectInstance(efecto, 60, amplificador, true, true, true);
        }
    }

    private Tormenta() {}

    private static TormentaConfig cfg() {
        return DiesIraeTormenta.config();
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Tormenta::alArrancar);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            sumarTiempo();
            guardar();
            for (ServerBossEvent b : BARRAS.values()) b.removeAllPlayers();
            BARRAS.clear();
            DENTRO.clear();
            servidor = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(Tormenta::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            DENTRO.remove(id);
            ServerBossEvent b = BARRAS.remove(id);
            if (b != null) b.removeAllPlayers();
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, fuente) -> {
            if (entidad instanceof ServerPlayer p) curar(p.getUUID());
        });

        ObjectShare share = FabricLoader.getInstance().getObjectShare();
        share.put("dies-irae:tormenta_radio", (DoubleSupplier) Tormenta::radio);
        share.put("dies-irae:en_tormenta", (Predicate<Entity>) Tormenta::enTormenta);
        share.put("dies-irae:irradiado", (Predicate<Entity>) e -> irradiado(e.getUUID()));
    }

    /** Lo que depende de la config: se llama al cargarla. */
    static void alCargarConfig(TormentaConfig c) {
        Set<ResourceKey<Level>> dims = new HashSet<>();
        for (String s : c.dimensiones) {
            Identifier id = Identifier.tryParse(s);
            if (id != null) dims.add(ResourceKey.create(Registries.DIMENSION, id));
        }
        dimensiones = dims;
        List<MobEffectInstanceFactory> lista = new ArrayList<>();
        for (TormentaConfig.Efecto e : c.radiacion.efectos) {
            Identifier id = e == null ? null : Identifier.tryParse(e.efecto);
            var h = id == null ? java.util.Optional.<Holder.Reference<MobEffect>>empty() : BuiltInRegistries.MOB_EFFECT.get(id);
            if (h.isPresent()) lista.add(new MobEffectInstanceFactory(h.get(), Math.max(0, e.nivel - 1)));
            else DiesIraeTormenta.LOGGER.warn("Efecto desconocido en la radiacion: {}", e == null ? null : e.efecto);
        }
        efectos = lista;
        try {
            colorBorde = Integer.parseInt(c.visual.colorBorde.replace("#", ""), 16);
        } catch (Exception ex) {
            colorBorde = 0x8A2BE2;
        }
    }

    // ---------------------------------------------------------------- consultas

    public static Estado estado() {
        return estado;
    }

    /** Radio actual de la zona segura, o -1 si no hay tormenta. */
    public static double radio() {
        if (!estado.activa) return -1;
        Paso p = estado.pasos.isEmpty() ? null : estado.pasos.get(0);
        return Math.max(cfg().radioMinimo, radioEn(estado.radio, p, estado.msEnPaso));
    }

    /** Radio a los ms de empezar el paso p, empezando desde "desde". */
    public static double radioEn(double desde, Paso p, long ms) {
        if (p == null || ms <= p.esperaMs) return desde;
        if (p.cierreMs <= 0) return p.radio;
        double t = Math.min(1.0, (ms - p.esperaMs) / (double) p.cierreMs);
        return desde + (p.radio - desde) * t;
    }

    public static boolean dimensionConTormenta(Level nivel) {
        return dimensiones.contains(nivel.dimension());
    }

    public static boolean enTormenta(Level nivel, double x, double z) {
        if (!estado.activa || !dimensionConTormenta(nivel)) return false;
        return distanciaAlCentro(x, z) > radio();
    }

    public static boolean enTormenta(Entity e) {
        return e != null && enTormenta(e.level(), e.getX(), e.getZ());
    }

    public static double distanciaAlCentro(double x, double z) {
        return Math.hypot(x - cfg().centroX, z - cfg().centroZ);
    }

    public static boolean irradiado(UUID id) {
        return estado.radiacion.containsKey(id.toString());
    }

    /**
     * Proteccion contra la radiacion (0-1) que da otro mod, p. ej. el traje de dies-irae-armas, con la clave
     * dies-irae:proteccion_radiacion (ToDoubleFunction&lt;Entity&gt;). Reduce el daño de la tormenta; con 1 no irradia.
     */
    @SuppressWarnings("unchecked")
    public static double proteccionRadiacion(Entity e) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:proteccion_radiacion");
        if (!(o instanceof ToDoubleFunction<?> f)) return 0;
        try {
            double v = ((ToDoubleFunction<Entity>) f).applyAsDouble(e);
            return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    /** Lo usa el mixin de curacion. */
    public static float factorCuracion(ServerPlayer p) {
        return irradiado(p.getUUID()) ? Math.max(0f, cfg().radiacion.multiplicadorCuracion) : 1f;
    }

    /** ms de radiacion que le quedan (-1 = infinita, esta dentro; 0 = nada). */
    public static long radiacionRestante(UUID id) {
        Long r = estado.radiacion.get(id.toString());
        if (r == null) return 0;
        return DENTRO.contains(id) && r >= TormentaConfig.ms(cfg().radiacion.duracionAlSalir) ? -1 : r;
    }

    /** Texto del siguiente movimiento de la tormenta, o null. */
    public static String siguienteMovimiento() {
        if (!estado.activa || estado.pasos.isEmpty()) return null;
        Paso p = estado.pasos.get(0);
        if (estado.msEnPaso < p.esperaMs) {
            return "se cerrará hasta " + (int) p.radio + " en " + formatear(p.esperaMs - estado.msEnPaso)
                + " (tarda " + formatear(p.cierreMs) + ")";
        }
        return "cerrándose hasta " + (int) p.radio + ", acaba en " + formatear(p.esperaMs + p.cierreMs - estado.msEnPaso);
    }

    // ---------------------------------------------------------------- acciones

    public static void activar(double radioInicial) {
        estado.activa = true;
        estado.radio = radioInicial > 0 ? radioInicial : cfg().radioInicial;
        estado.pasos.clear();
        estado.msEnPaso = 0;
        estado.ultimaMarca = System.currentTimeMillis();
        AVISADOS.clear();
        guardar();
        difundir(Component.literal("☢ La tormenta ha llegado. Zona segura: radio " + (int) estado.radio
            + " alrededor de " + (int) cfg().centroX + ", " + (int) cfg().centroZ + ".").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
    }

    public static void desactivar() {
        boolean estaba = estado.activa;
        estado.activa = false;
        estado.pasos.clear();
        estado.msEnPaso = 0;
        AVISADOS.clear();
        guardar();
        if (estaba) difundir(Component.literal("La tormenta se ha disipado.").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** Cierra (o abre) hasta radio en ms milisegundos, desde el radio actual. Sustituye los pasos pendientes. */
    public static void moverA(double radio, long ms) {
        if (!estado.activa) {
            estado.activa = true;
            estado.radio = cfg().radioInicial;
        } else {
            estado.radio = radio();
        }
        estado.pasos.clear();
        estado.pasos.add(new Paso(0, radio, ms));
        estado.msEnPaso = 0;
        estado.ultimaMarca = System.currentTimeMillis();
        AVISADOS.clear();
        avanzar();
        guardar();
    }

    /** Aplica el plan de un episodio (lo llama el tick al cambiar de episodio, o /tormenta episodio). */
    public static boolean aplicarEpisodio(int episodio) {
        TormentaConfig.PlanEpisodio plan = cfg().plan(episodio);
        if (plan == null) {
            guardar();
            return false;
        }
        if (!plan.activa) {
            desactivar();
            return true;
        }
        double desde;
        if (plan.radioInicial > 0) desde = plan.radioInicial;
        else if (estado.activa) desde = radio();
        else desde = cfg().radioInicial;
        boolean nueva = !estado.activa;
        estado.activa = true;
        estado.pausada = false;
        estado.radio = desde;
        estado.pasos.clear();
        for (TormentaConfig.Oleada o : plan.oleadas) {
            if (o != null) estado.pasos.add(new Paso(TormentaConfig.ms(o.espera), o.radio, TormentaConfig.ms(o.cierre)));
        }
        estado.msEnPaso = 0;
        estado.ultimaMarca = System.currentTimeMillis();
        AVISADOS.clear();
        guardar();
        difundir(Component.literal(nueva ? "☢ La tormenta ha llegado." : "☢ La tormenta cambia.")
            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        difundir(Component.literal("Zona segura: radio " + (int) desde + " alrededor de " + (int) cfg().centroX + ", "
            + (int) cfg().centroZ + (siguienteMovimiento() == null ? "." : "; " + siguienteMovimiento() + "."))
            .withStyle(ChatFormatting.LIGHT_PURPLE));
        return true;
    }

    public static void pausar(boolean pausa) {
        sumarTiempo();
        estado.pausada = pausa;
        estado.ultimaMarca = System.currentTimeMillis();
        guardar();
    }

    public static void curar(UUID id) {
        estado.radiacion.remove(id.toString());
        ServerBossEvent b = BARRAS.remove(id);
        if (b != null) b.removeAllPlayers();
    }

    public static void recargar() {
        DiesIraeTormenta.recargarConfig();
    }

    // ---------------------------------------------------------------- funcionamiento

    private static void alArrancar(MinecraftServer server) {
        servidor = server;
        rutaEstado = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO_ESTADO);
        estado = Estado.cargar(rutaEstado);
        if (estado.radio <= 0) estado.radio = cfg().radioInicial;
        long ahora = System.currentTimeMillis();
        if (estado.activa && !estado.pausada && cfg().contarTiempoConServidorApagado && estado.ultimaMarca > 0) {
            estado.msEnPaso += Math.max(0, ahora - estado.ultimaMarca);
        }
        estado.ultimaMarca = ahora;
        AVISADOS.clear();
        avanzar();
        marcarAvisosPasados();
        guardar();
        DiesIraeTormenta.LOGGER.info("Tormenta: {}", estado.activa ? "radio " + (int) radio() : "inactiva");
    }

    private static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 10 == 0 && estado.activa && cfg().visual.particulasBorde) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) particulasBorde(p);
        }
        if (t % 20 != 0) return;

        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:episodio");
        if (o instanceof IntSupplier ep) {
            int n = ep.getAsInt();
            if (n != estado.episodioAplicado) {
                // Solo los cambios de episodio de verdad; /tormenta episodio n no toca esto.
                estado.episodioAplicado = n;
                aplicarEpisodio(n);
            }
        }
        sumarTiempo();
        avanzar();

        int segundo = t / 20;
        boolean tocaEngendro = segundo % Math.max(1, cfg().engendros.cadaSegundos) == 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) segundoJugador(p, tocaEngendro);

        if (segundo % 30 == 0) {
            for (ServerLevel l : server.getAllLevels()) Engendros.limpiar(l);
        }
        if (segundo % 60 == 0) guardar();
    }

    private static void sumarTiempo() {
        long ahora = System.currentTimeMillis();
        if (estado.activa && !estado.pausada && !estado.pasos.isEmpty() && estado.ultimaMarca > 0) {
            estado.msEnPaso += Math.max(0, ahora - estado.ultimaMarca);
        }
        estado.ultimaMarca = ahora;
    }

    /** Termina los pasos acabados y da los avisos. */
    private static void avanzar() {
        if (!estado.activa) return;
        while (!estado.pasos.isEmpty()) {
            Paso p = estado.pasos.get(0);
            long total = p.esperaMs + p.cierreMs;
            if (estado.msEnPaso < total) break;
            estado.radio = p.radio;
            estado.msEnPaso -= total;
            estado.pasos.remove(0);
            AVISADOS.clear();
            if (servidor != null) {
                difundir(Component.literal("La tormenta se detiene. Zona segura: radio " + (int) radio() + ".")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        if (estado.pasos.isEmpty()) {
            estado.msEnPaso = 0;
            return;
        }
        Paso p = estado.pasos.get(0);
        long hasta = p.esperaMs - estado.msEnPaso;
        if (hasta <= 0) {
            if (AVISADOS.add(0) && servidor != null) {
                difundir(Component.literal("☢ ¡La tormenta avanza! Zona segura de " + (int) estado.radio + " a "
                    + (int) p.radio + " en " + formatear(p.cierreMs) + ".").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
            }
            return;
        }
        for (int min : cfg().avisarMinutosAntes) {
            if (hasta <= min * 60_000L && AVISADOS.add(min) && servidor != null) {
                difundir(Component.literal("La tormenta empezará a cerrarse en " + (min == 1 ? "1 minuto" : min + " minutos")
                    + " (radio " + (int) estado.radio + " → " + (int) p.radio + ").").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
    }

    /** Al arrancar, no repetir avisos que ya tocaron. */
    private static void marcarAvisosPasados() {
        if (!estado.activa || estado.pasos.isEmpty()) return;
        Paso p = estado.pasos.get(0);
        long hasta = p.esperaMs - estado.msEnPaso;
        if (hasta <= 0) AVISADOS.add(0);
        for (int min : cfg().avisarMinutosAntes) if (hasta < min * 60_000L) AVISADOS.add(min);
    }

    private static void segundoJugador(ServerPlayer p, boolean tocaEngendro) {
        UUID id = p.getUUID();
        String clave = id.toString();
        ServerLevel nivel = (ServerLevel) p.level();
        TormentaConfig c = cfg();
        // En creativo se ve la tormenta pero no hace daño, no irradia y no saca engendros.
        boolean dentro = !p.isSpectator() && enTormenta(p);
        boolean vulnerable = dentro && !p.isCreative();
        long durRad = TormentaConfig.ms(c.radiacion.duracionAlSalir);

        double proteccion = vulnerable ? proteccionRadiacion(p) : 0;
        boolean seIrradia = vulnerable && proteccion < 1;

        if (dentro) {
            if (DENTRO.add(id)) {
                p.sendSystemMessage(Component.literal("☢ Has entrado en la tormenta").withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            if (seIrradia) estado.radiacion.put(clave, durRad);
            double fuera = distanciaAlCentro(p.getX(), p.getZ()) - radio();
            float dano = Math.min(c.dano.maximoPorSegundo, c.dano.porSegundo + c.dano.extraCada100Bloques * (float) (fuera / 100.0));
            dano *= (float) (1 - proteccion);
            if (vulnerable && dano > 0) p.hurtServer(nivel, nivel.damageSources().outOfBorder(), dano);
            efectosDentro(p, nivel);
            if (vulnerable && tocaEngendro && p.isAlive()) Engendros.intentar(p, nivel);
        } else if (DENTRO.remove(id)) {
            restaurarTiempo(p, nivel);
            if (durRad > 0 && irradiado(id)) {
                p.sendSystemMessage(Component.literal("Has salido de la tormenta. La radiación durará " + formatear(durRad))
                    .withStyle(ChatFormatting.GREEN), true);
            }
        }
        if (!seIrradia) {
            Long r = estado.radiacion.get(clave);
            if (r != null) {
                r -= 1000;
                if (r <= 0) {
                    curar(id);
                    p.sendSystemMessage(Component.literal("La radiación ha desaparecido.").withStyle(ChatFormatting.GREEN), true);
                } else {
                    estado.radiacion.put(clave, r);
                }
            }
        }

        if (irradiado(id) && p.isAlive()) {
            for (MobEffectInstanceFactory f : efectos) p.addEffect(f.crear());
            barraRadiacion(p, seIrradia, durRad);
        }
    }

    private static void barraRadiacion(ServerPlayer p, boolean dentro, long durRad) {
        if (!cfg().radiacion.barraDeJefe) return;
        UUID id = p.getUUID();
        ServerBossEvent b = BARRAS.get(id);
        if (b == null) {
            b = new ServerBossEvent(UUID.randomUUID(), Component.literal("☢ Radiación"), BossEvent.BossBarColor.GREEN,
                BossEvent.BossBarOverlay.NOTCHED_10);
            b.addPlayer(p);
            BARRAS.put(id, b);
        }
        if (dentro) {
            int borde = (int) Math.ceil(distanciaAlCentro(p.getX(), p.getZ()) - radio());
            b.setName(Component.literal("☢ Radiación · en la tormenta · zona segura a " + borde + " bloques")
                .withStyle(ChatFormatting.GREEN));
            b.setProgress(1f);
        } else {
            long r = radiacionRestante(id);
            b.setName(Component.literal("☢ Radiación · " + formatear(r)).withStyle(ChatFormatting.GREEN));
            b.setProgress(durRad <= 0 ? 0f : Math.max(0f, Math.min(1f, r / (float) durRad)));
        }
    }

    // ---------------------------------------------------------------- visual (todo con paquetes: no hace falta mod en el cliente)

    private static void efectosDentro(ServerPlayer p, ServerLevel nivel) {
        TormentaConfig.Visual v = cfg().visual;
        if (v.lluviaYCieloOscuro) {
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0f));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 1f));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 1f));
        }
        if (v.ceniza) {
            nivel.sendParticles(p, ParticleTypes.ASH, false, false, p.getX(), p.getY() + 2, p.getZ(), 60, 8, 4, 8, 0);
        }
        if (v.truenos && p.getRandom().nextInt(12) == 0) {
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            p.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.LIGHTNING_BOLT_THUNDER), SoundSource.WEATHER,
                p.getX() + Math.cos(a) * 40, p.getY() + 10, p.getZ() + Math.sin(a) * 40, 3f,
                0.7f + p.getRandom().nextFloat() * 0.4f, p.getRandom().nextLong()));
        }
    }

    /** Devuelve al jugador el tiempo real del mundo al salir de la tormenta. */
    private static void restaurarTiempo(ServerPlayer p, ServerLevel nivel) {
        if (!cfg().visual.lluviaYCieloOscuro) return;
        if (!nivel.isRaining()) p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.STOP_RAINING, 0f));
        p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, nivel.getRainLevel(1f)));
        p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, nivel.getThunderLevel(1f)));
    }

    /** Muro de particulas en el borde, solo cerca del jugador y solo para el. */
    private static void particulasBorde(ServerPlayer p) {
        ServerLevel nivel = (ServerLevel) p.level();
        if (!dimensionConTormenta(nivel)) return;
        double r = radio();
        double cx = cfg().centroX, cz = cfg().centroZ;
        double dist = distanciaAlCentro(p.getX(), p.getZ());
        if (Math.abs(dist - r) > 48) return;
        DustParticleOptions polvo = new DustParticleOptions(colorBorde, 2.5f);
        double ang = Math.atan2(p.getZ() - cz, p.getX() - cx);
        double paso = Math.min(Math.PI / 8, 3.0 / Math.max(1, r));
        for (int k = -10; k <= 10; k++) {
            double a = ang + k * paso;
            double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r;
            for (int h = 0; h < 5; h++) {
                nivel.sendParticles(p, polvo, true, false, x, p.getY() - 3 + h * 4, z, 2, 0.4, 1.5, 0.4, 0);
            }
        }
    }

    // ---------------------------------------------------------------- utilidades

    static void difundir(Component c) {
        if (servidor != null) servidor.getPlayerList().broadcastSystemMessage(c, false);
    }

    /** 1d 4:05:09, 4:05:09 o 5:09. */
    public static String formatear(long ms) {
        if (ms < 0) return "∞";
        long s = (ms + 999) / 1000;
        long d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60, seg = s % 60;
        if (d > 0) return String.format("%dd %d:%02d:%02d", d, h, m, seg);
        if (h > 0) return String.format("%d:%02d:%02d", h, m, seg);
        return String.format("%d:%02d", m, seg);
    }

    static void guardar() {
        if (rutaEstado != null) estado.guardar(rutaEstado);
    }

    static MinecraftServer servidor() {
        return servidor;
    }
}
