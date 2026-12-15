package net.diesirae.trims;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleFunction;

/** Todo lo que hacen los trims. Solo se ejecuta en el servidor. */
public final class Efectos {
    private Efectos() {}

    private static final SoundEvent SONIDO_CHISPA = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.lightning_bolt.impact"));
    private static final SoundEvent SONIDO_ESQUIVAR = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.player.attack.nodamage"));

    /** Un atributo que da un material o patron: valor por pieza * piezas. */
    private record Bono(String id, boolean esPatron, Holder<Attribute> atributo, AttributeModifier.Operation op, ToDoubleFunction<TrimsConfig> porPieza) {
        Identifier modificador() { return Identifier.fromNamespaceAndPath("diesirae", "trim_" + id); }
    }

    private static final List<Bono> BONOS = List.of(
        new Bono("iron", false, Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, c -> c.hierroArmadura),
        new Bono("copper", false, Attributes.BURNING_TIME, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, c -> -c.cobreArdiendo),
        new Bono("gold", false, Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, c -> c.oroVelocidadAtaque),
        new Bono("emerald", false, Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, c -> c.esmeraldaVida),
        new Bono("diamond", false, Attributes.ARMOR_TOUGHNESS, AttributeModifier.Operation.ADD_VALUE, c -> c.diamanteDureza),
        new Bono("lapis", false, Attributes.MINING_EFFICIENCY, AttributeModifier.Operation.ADD_VALUE, c -> c.lapisMinado),
        new Bono("amethyst", false, Attributes.SAFE_FALL_DISTANCE, AttributeModifier.Operation.ADD_VALUE, c -> c.amatistaCaida),
        new Bono("redstone", false, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, c -> c.redstoneVelocidad),
        new Bono("quartz", false, Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, c -> c.cuarzoDano),
        new Bono("netherite", false, Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE, c -> c.netheritaEmpuje),
        new Bono("resin", false, Attributes.SNEAKING_SPEED, AttributeModifier.Operation.ADD_VALUE, c -> c.resinaAgachado),
        new Bono("coast", true, Attributes.WATER_MOVEMENT_EFFICIENCY, AttributeModifier.Operation.ADD_VALUE, c -> c.costaNado),
        new Bono("tide", true, Attributes.OXYGEN_BONUS, AttributeModifier.Operation.ADD_VALUE, c -> c.mareaOxigeno),
        new Bono("wayfinder", true, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, c -> c.guiaVelocidad)
    );

    /** Ultimo tick en el que cada jugador pego o recibio un golpe de otro jugador (para Guia). */
    private static final Map<UUID, Integer> ULTIMO_COMBATE = new HashMap<>();
    private static int reloj;

    private static TrimsConfig cfg() {
        return DiesIraeTrims.config();
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Efectos::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(Efectos::despuesDeDano);
        ServerLivingEntityEvents.AFTER_DEATH.register((muerto, fuente) -> {
            if (!cfg().activado || !(muerto instanceof Player) || !(fuente.getEntity() instanceof ServerPlayer asesino) || asesino == muerto) return;
            int n = Recuento.de(asesino).patron("host");
            int ticks = (int) Math.round(cfg().anfitrionSegundosAbsorcion * 20);
            if (n > 0 && ticks > 0) asesino.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ticks, n - 1));
        });
    }

    // ---------------- Atributos (cada medio segundo) ----------------

    private static void tick(MinecraftServer server) {
        reloj++;
        if (reloj % 10 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) aplicarAtributos(p);
    }

    public static void aplicarAtributos(LivingEntity e) {
        TrimsConfig c = cfg();
        Recuento r = c.activado ? Recuento.de(e) : Recuento.VACIO;
        boolean enCombate = enCombate(e);
        for (Bono b : BONOS) {
            int piezas = b.esPatron() ? r.patron(b.id()) : r.material(b.id());
            if (b.id().equals("wayfinder") && enCombate) piezas = 0;
            poner(e, b, piezas * b.porPieza().applyAsDouble(c));
        }
        if (e.getHealth() > e.getMaxHealth()) e.setHealth(e.getMaxHealth());
    }

    private static void poner(LivingEntity e, Bono b, double valor) {
        AttributeInstance inst = e.getAttribute(b.atributo());
        if (inst == null) return;
        Identifier id = b.modificador();
        AttributeModifier actual = inst.getModifier(id);
        if (valor == 0) {
            if (actual != null) inst.removeModifier(id);
            return;
        }
        if (actual != null && actual.amount() == valor) return;
        if (actual != null) inst.removeModifier(id);
        inst.addTransientModifier(new AttributeModifier(id, valor, b.op()));
    }

    private static boolean enCombate(LivingEntity e) {
        Integer t = ULTIMO_COMBATE.get(e.getUUID());
        return t != null && reloj - t < cfg().guiaSegundosCombate * 20;
    }

    // ---------------- Dano ----------------

    /** Golpe cuerpo a cuerpo de un ser vivo (no proyectiles, ni espinas). */
    private static LivingEntity atacanteCuerpoACuerpo(DamageSource fuente) {
        if (!fuente.isDirect() || fuente.is(DamageTypes.THORNS) || fuente.is(DamageTypeTags.IS_PROJECTILE)) return null;
        return fuente.getEntity() instanceof LivingEntity a ? a : null;
    }

    /**
     * Llamado desde el mixin al principio de LivingEntity.hurtServer.
     * Devuelve el dano modificado, o -1 si el golpe se esquiva (Vex).
     */
    public static float danoEntrante(LivingEntity victima, ServerLevel nivel, DamageSource fuente, float dano) {
        TrimsConfig c = cfg();
        if (!c.activado || dano <= 0) return dano;
        LivingEntity atacante = atacanteCuerpoACuerpo(fuente);
        Recuento rv = Recuento.de(victima);

        // Vex: esquivar (solo si el golpe de verdad iba a entrar, no durante la invulnerabilidad)
        if (atacante != null && atacante != victima && ((net.diesirae.trims.mixin.EntityAccessor) victima).diesirae$getInvulnerableTime() <= 10) {
            int n = rv.patron("vex");
            if (n > 0 && ThreadLocalRandom.current().nextDouble() < n * c.vexEsquivar) {
                nivel.sendParticles(ParticleTypes.CLOUD, victima.getX(), victima.getY() + victima.getBbHeight() * 0.5, victima.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
                nivel.playSound(null, victima.getX(), victima.getY(), victima.getZ(), SONIDO_ESQUIVAR, SoundSource.PLAYERS, 1f, 1.4f);
                return -1;
            }
        }

        double d = dano;

        // Bonos del atacante
        if (atacante != null && atacante != victima) {
            Recuento ra = Recuento.de(atacante);
            if (victima instanceof Player) d *= 1 + ra.patron("snout") * c.hocicoDanoJugadores;
            if (porLaEspalda(atacante, victima)) d *= 1 + ra.patron("silence") * c.silencioEspalda;
            int rayo = ra.patron("bolt");
            if (rayo > 0 && ThreadLocalRandom.current().nextDouble() < rayo * c.rayoProbabilidad) {
                d += c.rayoDano;
                double y = victima.getY() + victima.getBbHeight() * 0.6;
                nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, victima.getX(), y, victima.getZ(), 25, 0.3, 0.5, 0.3, 0.3);
                nivel.playSound(null, victima.getX(), y, victima.getZ(), SONIDO_CHISPA, SoundSource.PLAYERS, 0.6f, 1.6f);
            }
        }

        // Reducciones de la victima
        if (!rv.vacio()) {
            double reduccion = 0;
            if (fuente.is(DamageTypeTags.IS_PROJECTILE)) reduccion += rv.patron("sentry") * c.centinelaProyectiles;
            if (fuente.is(DamageTypeTags.IS_FIRE)) reduccion += rv.patron("dune") * c.dunaFuego;
            if (fuente.is(DamageTypeTags.IS_EXPLOSION)) reduccion += rv.patron("ward") * c.guardianExplosiones;
            if (fuente.is(DamageTypes.ENDER_PEARL)) reduccion += rv.patron("spire") * c.agujaPerlas;
            else if (fuente.is(DamageTypeTags.IS_FALL)) reduccion += rv.patron("flow") * c.flujoCaida;
            if (fuente.getEntity() instanceof LivingEntity origen && !(origen instanceof Player))
                reduccion += rv.patron("wild") * c.salvajeMobs;
            reduccion = Math.min(Math.max(reduccion, 0), c.reduccionMaxima);
            d *= 1 - reduccion;
        }
        return (float) d;
    }

    private static boolean porLaEspalda(LivingEntity atacante, LivingEntity victima) {
        Vec3 mirada = victima.getViewVector(1f).multiply(1, 0, 1);
        Vec3 hacia = atacante.position().subtract(victima.position()).multiply(1, 0, 1);
        if (mirada.lengthSqr() < 1e-6 || hacia.lengthSqr() < 1e-6) return false;
        return mirada.normalize().dot(hacia.normalize()) < -0.5;
    }

    private static void despuesDeDano(LivingEntity victima, DamageSource fuente, float base, float dano, boolean bloqueado) {
        TrimsConfig c = cfg();
        if (!c.activado || bloqueado || dano <= 0) return;
        if (victima instanceof ServerPlayer && fuente.getEntity() instanceof ServerPlayer atacanteJugador && atacanteJugador != victima) {
            ULTIMO_COMBATE.put(victima.getUUID(), reloj);
            ULTIMO_COMBATE.put(atacanteJugador.getUUID(), reloj);
        }
        LivingEntity atacante = atacanteCuerpoACuerpo(fuente);
        if (atacante == null || atacante == victima) return;
        Recuento rv = Recuento.de(victima);
        int ojo = rv.patron("eye");
        int ticksBrillo = (int) Math.round(ojo * c.ojoSegundosBrillo * 20);
        if (ticksBrillo > 0) atacante.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticksBrillo, 0), victima);
        int costilla = rv.patron("rib");
        int ticksWither = (int) Math.round(costilla * c.costillaSegundosWither * 20);
        // Wither hace dano cada 2 s con nivel I: se da al menos 2 s + lo que toque para que haga algo.
        if (ticksWither > 0) atacante.addEffect(new MobEffectInstance(MobEffects.WITHER, ticksWither + 20, 0), victima);
    }

    // ---------------- Curacion y hambre ----------------

    public static float curacion(LivingEntity e, float cantidad) {
        if (cantidad <= 0 || e.level().isClientSide() || !cfg().activado) return cantidad;
        int n = Recuento.de(e).patron("raiser");
        return n == 0 ? cantidad : (float) (cantidad * (1 + n * cfg().criadorCuracion));
    }

    public static float hambre(Player p, float cantidad) {
        if (cantidad <= 0 || p.level().isClientSide() || !cfg().activado) return cantidad;
        int n = Recuento.de(p).patron("shaper");
        return n == 0 ? cantidad : (float) (cantidad * Math.max(0, 1 - n * cfg().modeladorHambre));
    }
}
