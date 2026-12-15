package net.diesirae.practica;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * La IA del bot de práctica. Pelea como un jugador: pega con el cooldown lleno, salta para el crítico,
 * se mueve de lado, retrocede después de pegar, se cubre con el escudo, saca el hacha si te cubres,
 * come manzanas doradas con poca vida y, con el mazo, salta para caerte encima.
 */
public class BotCombateGoal extends Goal {
    private static final Identifier CRITICO = Identifier.fromNamespaceAndPath("diesirae", "critico_bot");
    private static final double RANGO_BUSQUEDA = 40;

    final Zombie bot;
    final Estilo estilo;
    final Nivel nivel;

    private LivingEntity objetivo;
    /** Ticks que faltan para poder pegar otra vez. */
    private int cooldown = 20;
    private boolean critPendiente;
    private int ladoTicks;
    private float lado = 1;
    private int retroceso;
    /** Ticks que le quedan con el escudo roto (por un hacha). */
    int escudoRoto;
    private int cubriendose;
    private int manzanasRestantes;
    private int comiendo;
    private ItemStack armaGuardada = ItemStack.EMPTY;
    private int cambioArma;
    private boolean enSalto;
    private int ticksSalto;

    public BotCombateGoal(Zombie bot, Estilo estilo, Nivel nivel) {
        this.bot = bot;
        this.estilo = estilo;
        this.nivel = nivel;
        this.manzanasRestantes = nivel.manzanas();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return buscarObjetivo() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return valido(objetivo) || buscarObjetivo() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        bot.getNavigation().stop();
        bot.setAggressive(false);
        if (bot.isUsingItem()) bot.stopUsingItem();
        objetivo = null;
    }

    private static boolean valido(LivingEntity e) {
        if (e == null || !e.isAlive() || e.isRemoved()) return false;
        return !(e instanceof Player p) || (!p.isCreative() && !p.isSpectator());
    }

    private LivingEntity buscarObjetivo() {
        LivingEntity t = bot.getTarget();
        if (!valido(t)) {
            t = null;
            double mejor = RANGO_BUSQUEDA * RANGO_BUSQUEDA;
            for (Player p : bot.level().players()) {
                if (!valido(p)) continue;
                double d = p.distanceToSqr(bot);
                if (d < mejor) { mejor = d; t = p; }
            }
            bot.setTarget(t);
        }
        objetivo = t;
        return t;
    }

    @Override
    public void tick() {
        if (!(bot.level() instanceof ServerLevel nivelMundo)) return;
        if (!valido(objetivo) && buscarObjetivo() == null) return;
        LivingEntity t = objetivo;
        bot.setAggressive(true);
        bot.getLookControl().setLookAt(t, 40, 40);
        double d = bot.distanceTo(t);

        if (cooldown > 0) cooldown--;
        if (escudoRoto > 0) escudoRoto--;
        if (retroceso > 0) retroceso--;

        // 1) Comiendo una manzana: se aleja y no hace nada más.
        if (comiendo > 0) {
            comiendo--;
            if (!bot.isUsingItem() || comiendo == 0) terminarDeComer();
            else { alejarse(t, 0.9f); return; }
        }
        if (manzanasRestantes > 0 && bot.getHealth() < bot.getMaxHealth() * 0.4f && !enSalto) {
            empezarAComer();
            return;
        }

        // 2) Mazo en el aire: guiarse hacia el objetivo y pegar al caer.
        if (enSalto) {
            ticksSalto++;
            Vec3 haciaEl = new Vec3(t.getX() - bot.getX(), 0, t.getZ() - bot.getZ());
            if (haciaEl.lengthSqr() > 0.01) {
                Vec3 v = bot.getDeltaMovement().add(haciaEl.normalize().scale(0.025));
                bot.setDeltaMovement(v);
            }
            if (bot.getDeltaMovement().y < 0 && bot.fallDistance > 1.5 && d <= nivel.alcance() + 0.5) {
                atacar(nivelMundo, t, false);
                enSalto = false;
            } else if ((bot.onGround() && ticksSalto > 5) || ticksSalto > 80) {
                enSalto = false;
            }
            return;
        }

        // 3) Escudo.
        boolean puedeEscudo = nivel.escudo() && estilo != Estilo.MAZO && escudoRoto == 0
            && bot.getOffhandItem().is(Items.SHIELD);
        if (cubriendose > 0) {
            cubriendose--;
            if (cubriendose == 0 || !puedeEscudo || cooldown <= 3) dejarDeCubrirse();
        } else if (puedeEscudo && d < 4.5 && cooldown > 8 && bot.getRandom().nextFloat() < 0.12f) {
            bot.startUsingItem(InteractionHand.OFF_HAND);
            cubriendose = 6 + bot.getRandom().nextInt(10);
        }

        // 4) Moverse.
        if (d > nivel.alcance() + 0.6 || !bot.getSensing().hasLineOfSight(t)) {
            bot.getNavigation().moveTo(t, 1.25);
            bot.setSprinting(true);
        } else {
            bot.getNavigation().stop();
            bot.setSprinting(false);
            float adelante;
            if (retroceso > 0) adelante = -0.6f;
            else if (d > nivel.alcance() - 0.3) adelante = 0.7f;
            else if (d < 1.6) adelante = -0.4f;
            else adelante = 0.15f;
            float costado = 0;
            if (nivel.strafe()) {
                if (--ladoTicks <= 0) {
                    ladoTicks = nivel.ticksCambioLado() / 2 + bot.getRandom().nextInt(Math.max(1, nivel.ticksCambioLado()));
                    if (bot.getRandom().nextFloat() < 0.6f) lado = -lado;
                }
                costado = 0.55f * lado;
            }
            bot.getMoveControl().strafe(adelante, costado);
        }

        // 5) Mazo: saltar para caerle encima.
        if (estilo == Estilo.MAZO && cooldown == 0 && bot.onGround() && d > 2.5 && d < 8
            && bot.getSensing().hasLineOfSight(t) && bot.getRandom().nextFloat() < 0.25f) {
            saltarConMazo(t, d);
            return;
        }

        // 6) Cambiar al hacha si se cubre (espada desde el nivel 3).
        if (cambioArma > 0) {
            cambioArma--;
            if (cambioArma == 0 && !armaGuardada.isEmpty() && cooldown > 0) volverAlArma();
        }
        if (estilo == Estilo.ESPADA && nivel.escudo() && t.isBlocking() && armaGuardada.isEmpty() && cooldown <= 2) {
            armaGuardada = bot.getMainHandItem().copy();
            bot.setItemSlot(EquipmentSlot.MAINHAND, Bots.arma(nivelMundo, Estilo.HACHA, nivel));
            cooldown = Math.max(cooldown, 2);
            cambioArma = 12;
        }

        // 7) Pegar.
        if (cooldown > 0 || d > nivel.alcance() + 1.5) return;
        if (bot.isUsingItem()) dejarDeCubrirse();
        boolean quiereCritico = bot.getRandom().nextDouble() < nivel.probCritico();
        if (quiereCritico && !critPendiente && bot.onGround() && d <= nivel.alcance() + 1.2) {
            bot.getJumpControl().jump();
            critPendiente = true;
            return;
        }
        if (critPendiente) {
            // Pega cuando va cayendo (como un crítico de verdad); si aterriza sin llegar, pega normal.
            if (!bot.onGround() && bot.getDeltaMovement().y < 0 && d <= nivel.alcance()) {
                atacar(nivelMundo, t, true);
            } else if (bot.onGround() && bot.getDeltaMovement().y <= 0 && d <= nivel.alcance()) {
                atacar(nivelMundo, t, false);
            }
            return;
        }
        if (d <= nivel.alcance()) atacar(nivelMundo, t, false);
    }

    private void atacar(ServerLevel nivelMundo, LivingEntity t, boolean critico) {
        critPendiente = false;
        cooldown = estilo.ticksEntreGolpes + (nivel.retrasoMaximo() > 0 ? bot.getRandom().nextInt(nivel.retrasoMaximo() + 1) : 0);
        bot.swingForAttack(InteractionHand.MAIN_HAND);
        if (bot.getRandom().nextDouble() < nivel.probFallo()) return;

        AttributeInstance dano = bot.getAttribute(Attributes.ATTACK_DAMAGE);
        if (critico && dano != null) {
            dano.addOrReplacePermanentModifier(new AttributeModifier(CRITICO, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        boolean pego;
        try {
            pego = bot.doHurtTarget(nivelMundo, t);
        } finally {
            if (dano != null) dano.removeModifier(CRITICO);
        }
        if (pego) {
            Bots.registrarGolpeDelBot(bot, t);
            if (critico) {
                nivelMundo.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY(0.5), t.getZ(), 12, 0.3, 0.4, 0.3, 0.2);
                nivelMundo.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1f, 1f);
            }
            if (nivel.wtap()) retroceso = 4 + bot.getRandom().nextInt(4);
        }
        if (!armaGuardada.isEmpty()) cambioArma = 4;
    }

    private void saltarConMazo(LivingEntity t, double d) {
        Vec3 haciaEl = new Vec3(t.getX() - bot.getX(), 0, t.getZ() - bot.getZ());
        double vh = Mth.clamp(d / 11.0, 0.15, 0.7);
        Vec3 h = haciaEl.lengthSqr() > 0.01 ? haciaEl.normalize().scale(vh) : Vec3.ZERO;
        bot.getNavigation().stop();
        bot.setDeltaMovement(h.x, nivel.saltoMazo(), h.z);
        bot.needsSync = true;
        enSalto = true;
        ticksSalto = 0;
        if (bot.level() instanceof ServerLevel s) {
            s.playSound(null, bot.getX(), bot.getY(), bot.getZ(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 0.8f, 1.2f);
            s.sendParticles(ParticleTypes.GUST, bot.getX(), bot.getY(), bot.getZ(), 1, 0, 0, 0, 0);
        }
    }

    private void alejarse(LivingEntity t, float velocidad) {
        bot.getNavigation().stop();
        bot.getMoveControl().strafe(-velocidad, nivel.strafe() ? 0.4f * lado : 0f);
    }

    private void empezarAComer() {
        dejarDeCubrirse();
        if (armaGuardada.isEmpty()) armaGuardada = bot.getMainHandItem().copy();
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
        bot.startUsingItem(InteractionHand.MAIN_HAND);
        comiendo = 45;
        manzanasRestantes--;
    }

    private void terminarDeComer() {
        comiendo = 0;
        if (bot.isUsingItem()) bot.stopUsingItem();
        volverAlArma();
        cooldown = Math.max(cooldown, 6);
    }

    private void volverAlArma() {
        if (!armaGuardada.isEmpty()) {
            bot.setItemSlot(EquipmentSlot.MAINHAND, armaGuardada);
            armaGuardada = ItemStack.EMPTY;
        }
    }

    private void dejarDeCubrirse() {
        cubriendose = 0;
        if (bot.isUsingItem() && bot.getUseItem().is(Items.SHIELD)) bot.stopUsingItem();
    }

    /** Un jugador le pegó con un hacha mientras se cubría: escudo fuera 5 s, como a un jugador. */
    boolean romperEscudo(ItemStack armaAtacante) {
        if (!bot.isBlocking() || !armaAtacante.is(ItemTags.AXES)) return false;
        dejarDeCubrirse();
        escudoRoto = 100;
        bot.level().playSound(null, bot.getX(), bot.getY(), bot.getZ(), SoundEvents.SHIELD_BREAK.value(), SoundSource.HOSTILE, 1f, 0.9f);
        return true;
    }
}
