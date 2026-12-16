package net.diesirae.practica;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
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
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * La IA del bot de práctica. Pelea como un jugador de PvP 1.9+:
 * - Combos: el primer golpe va corriendo (empuje extra), suelta W un par de ticks (w-tap) y vuelve a correr
 *   detrás de ti; mientras sigues en el aire salta para caer pegando crítico, y así encadena.
 * - Jump reset: salta justo al recibir un golpe para comerse menos empuje y salir del combo.
 * - Escudos: si te cubres saca el hacha, te lo rompe y cambia rápido al arma de daño (espada o mazo).
 * - Mazo: salta, cae encima y, desde el nivel 3, rebota (como Wind Burst) para encadenar caídas.
 * - Come manzanas doradas con poca vida, se cubre con su escudo y se mueve de lado.
 */
public class BotCombateGoal extends Goal {
    private static final Identifier CRITICO = Identifier.fromNamespaceAndPath("diesirae", "critico_bot");
    private static final Identifier CORRIENDO = Identifier.fromNamespaceAndPath("diesirae", "golpe_corriendo_bot");
    private static final double RANGO_BUSQUEDA = 40;

    final Zombie bot;
    final Estilo estilo;
    final Nivel nivel;

    private LivingEntity objetivo;
    private int cooldown = 20;
    private boolean critPendiente;
    private int ticksCrit;
    private int ladoTicks;
    private float lado = 1;
    /** Ticks con W suelta después de pegar (w-tap). */
    private int wtap;
    /** Ticks seguidos corriendo hacia delante (el golpe corriendo necesita al menos 2). */
    private int corriendo;
    int escudoRoto;
    private int cubriendose;
    private int manzanasRestantes;
    private int comiendo;
    private ItemStack armaPrincipal = ItemStack.EMPTY;
    private boolean conHachaAuxiliar;
    private boolean enSalto;
    private int ticksSalto;
    /** Golpes seguidos que dio sin recibir uno. */
    int comboBot;
    /** Ticks hasta recalcular el camino. */
    private int ticksRuta;
    private double rutaX, rutaY, rutaZ;
    /** Ticks seguidos chocando contra algo. */
    private int atascado;
    /** Mientras sea > 0 va por camino (pathfinding) aunque te vea, para rodear lo que lo bloquea. */
    private int rutaForzada;
    private boolean sinCamino;

    public BotCombateGoal(Zombie bot, Estilo estilo, Nivel nivel) {
        this.bot = bot;
        this.estilo = estilo;
        this.nivel = nivel;
        this.manzanasRestantes = nivel.manzanas();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return !bot.isNoAi() && buscarObjetivo() != null;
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
        bot.setSprinting(false);
        if (bot.isUsingItem()) bot.stopUsingItem();
        objetivo = null;
    }

    static boolean valido(LivingEntity e) {
        if (e == null || !e.isAlive() || e.isRemoved()) return false;
        return !(e instanceof Player p) || (!p.isCreative() && !p.isSpectator());
    }

    private LivingEntity buscarObjetivo() {
        LivingEntity t = bot.getTarget();
        if (!valido(t) || (t instanceof Player p && Practica.protegido(p))) {
            t = Practica.objetivoPara(bot);
            if (t == null && !Practica.botDePartida(bot)) {
                double mejor = RANGO_BUSQUEDA * RANGO_BUSQUEDA;
                for (Player p : bot.level().players()) {
                    if (!valido(p) || Practica.protegido(p)) continue;
                    double d = p.distanceToSqr(bot);
                    if (d < mejor) { mejor = d; t = p; }
                }
            }
            bot.setTarget(t);
        }
        objetivo = t;
        return t;
    }

    @Override
    public void tick() {
        if (!(bot.level() instanceof ServerLevel mundo)) return;
        if (!valido(objetivo) && buscarObjetivo() == null) return;
        LivingEntity t = objetivo;
        bot.setAggressive(true);
        bot.getLookControl().setLookAt(t, 60, 60);
        double d = bot.distanceTo(t);
        boolean loVe = bot.getSensing().hasLineOfSight(t);

        if (cooldown > 0) cooldown--;
        if (escudoRoto > 0) escudoRoto--;

        // 1) Comiendo una manzana: se aleja y no hace nada más.
        if (comiendo > 0) {
            comiendo--;
            if (!bot.isUsingItem() || comiendo == 0) terminarDeComer();
            else { retroceder(0.9f); return; }
        }
        if (manzanasRestantes > 0 && bot.getHealth() < bot.getMaxHealth() * 0.4f && !enSalto && comboBot == 0) {
            empezarAComer();
            return;
        }

        // 2) Mazo en el aire: guiarse hacia el objetivo y pegar al caer.
        if (enSalto) {
            tickSalto(mundo, t, d);
            return;
        }

        // 3) Escudo propio.
        boolean puedeEscudo = nivel.escudo() && escudoRoto == 0 && bot.getOffhandItem().is(Items.SHIELD);
        if (cubriendose > 0) {
            cubriendose--;
            if (cubriendose == 0 || !puedeEscudo || cooldown <= 3) dejarDeCubrirse();
        } else if (puedeEscudo && d < 4.5 && cooldown > 8 && comboBot == 0 && bot.getRandom().nextFloat() < 0.10f) {
            bot.startUsingItem(InteractionHand.OFF_HAND);
            cubriendose = 6 + bot.getRandom().nextInt(10);
        }

        // 4) Si te cubres, sacar el hacha (si tiene).
        if (t.isBlocking() && !conHachaAuxiliar && tieneHacha() && !bot.getMainHandItem().is(ItemTags.AXES) && cooldown <= 4) {
            sacarHacha(mundo);
        }

        // 5) Moverse.
        moverse(t, d, loVe);

        // 6) Mazo: saltar para caerle encima (si se cubre, primero el hachazo).
        if (estilo == Estilo.MAZO && cooldown == 0 && bot.onGround() && d > 2.2 && d < 8 && loVe
            && !t.isBlocking() && bot.getMainHandItem().is(Items.MACE) && bot.getRandom().nextFloat() < 0.3f) {
            saltarConMazo(t, d, nivel.saltoMazo());
            return;
        }

        // 7) Preparar el crítico: saltar un poco antes de tener el golpe listo para pegar cayendo.
        if (!critPendiente && nivel.probCritico() > 0 && bot.onGround() && cooldown > 0 && cooldown <= 6
            && d <= nivel.alcance() + 1.5 && loVe) {
            boolean enCombo = nivel.combos() && !t.onGround();
            double prob = enCombo ? Math.min(1, nivel.probCritico() + 0.25) : nivel.probCritico() * 0.6;
            if (bot.getRandom().nextDouble() < prob) {
                bot.getJumpControl().jump();
                critPendiente = true;
                ticksCrit = 0;
            }
        }
        if (critPendiente && ++ticksCrit > 14) critPendiente = false;

        // 8) Pegar.
        if (cooldown > 0 || d > nivel.alcance() || !loVe) return;
        if (critPendiente && !bot.onGround() && bot.getDeltaMovement().y >= 0) return; // todavía subiendo
        boolean critico = critPendiente && !bot.onGround() && bot.getDeltaMovement().y < 0;
        atacar(mundo, t, critico);
    }

    private void moverse(LivingEntity t, double d, boolean loVe) {
        // Contra una pared: primero intenta subir saltando; si sigue atascado, rodea por camino.
        if (bot.horizontalCollision) atascado++;
        else if (atascado > 0) atascado--;
        if (atascado > 6) {
            rutaForzada = 25 + bot.getRandom().nextInt(15);
            atascado = 0;
            lado = -lado;
            ticksRuta = 0;
        }
        if (rutaForzada > 0) rutaForzada--;

        // Lejos, sin verte, o algo en medio: pathfinding.
        if (!loVe || d > 6.5 || rutaForzada > 0 || Math.abs(t.getY() - bot.getY()) > 2.5) {
            seguirRuta(t);
            return;
        }
        bot.getNavigation().stop();
        ticksRuta = 0;
        float adelante;
        if (wtap > 0) {
            // W suelta: deja de correr para que el siguiente golpe vuelva a ser "corriendo".
            wtap--;
            bot.setSprinting(false);
            corriendo = 0;
            adelante = nivel.numero() >= 4 && d < 2.2 ? -0.3f : 0f;
        } else if (d > nivel.alcance() - 0.4) {
            // Fuera de su distancia: corre detrás (aquí sigue el combo tras el empuje).
            bot.setSprinting(true);
            corriendo++;
            adelante = 1f;
            if (nivel.combos() && d > 3.5 && bot.onGround() && !critPendiente && cooldown > 6) bot.getJumpControl().jump();
        } else if (d < 1.7) {
            bot.setSprinting(false);
            corriendo = 0;
            adelante = -0.4f;
        } else {
            bot.setSprinting(true);
            corriendo++;
            adelante = 0.35f;
        }
        float costado = 0;
        if (nivel.strafe()) {
            if (--ladoTicks <= 0) {
                ladoTicks = nivel.ticksCambioLado() / 2 + bot.getRandom().nextInt(Math.max(1, nivel.ticksCambioLado()));
                if (bot.getRandom().nextFloat() < 0.6f) lado = -lado;
            }
            costado = (comboBot > 0 ? 0.25f : 0.55f) * lado;
            // Si de lado choca con algo, cambia de lado en vez de quedarse pegado.
            if (bot.horizontalCollision) { lado = -lado; costado = -costado; ladoTicks = nivel.ticksCambioLado(); }
        }
        encarar(t);
        if (bot.horizontalCollision && bot.onGround() && adelante > 0) bot.getJumpControl().jump();
        bot.getMoveControl().strafe(adelante, costado);
    }

    /**
     * El strafe mueve al bot según hacia dónde mira su cuerpo (no su cabeza), así que hay que girarlo hacia ti
     * cada tick; si no, sigue recto en la dirección vieja y se queda contra la pared.
     */
    private void encarar(LivingEntity t) {
        double dx = t.getX() - bot.getX(), dz = t.getZ() - bot.getZ();
        if (dx * dx + dz * dz < 1.0E-4) return;
        float deseado = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90f;
        float giro = 25f + 15f * nivel.numero();
        float dif = Math.clamp(Mth.wrapDegrees(deseado - bot.getYRot()), -giro, giro);
        float yaw = bot.getYRot() + dif;
        bot.setYRot(yaw);
        bot.setYBodyRot(yaw);
    }

    /** Sigue el camino hacia el objetivo, recalculándolo a menudo porque el objetivo se mueve. */
    private void seguirRuta(LivingEntity t) {
        bot.setSprinting(true);
        corriendo++;
        boolean seMovio = t.distanceToSqr(rutaX, rutaY, rutaZ) > 1.5;
        if (--ticksRuta <= 0 || seMovio || bot.getNavigation().isDone()) {
            boolean hay = bot.getNavigation().moveTo(t, 1.3);
            rutaX = t.getX(); rutaY = t.getY(); rutaZ = t.getZ();
            ticksRuta = hay ? 6 + bot.getRandom().nextInt(4) : 3;
            sinCamino = !hay;
        }
        if (sinCamino) {
            // Sin camino: al menos ir directo hacia él saltando lo que se cruce.
            encarar(t);
            if (bot.horizontalCollision && bot.onGround()) bot.getJumpControl().jump();
            bot.getMoveControl().strafe(1f, 0f);
        }
        if (bot.getNavigation().isDone() && bot.horizontalCollision && bot.onGround()) bot.getJumpControl().jump();
    }

    private void atacar(ServerLevel mundo, LivingEntity t, boolean critico) {
        critPendiente = false;
        if (bot.isUsingItem()) dejarDeCubrirse();
        cooldown = ticksArma() + (nivel.retrasoMaximo() > 0 ? bot.getRandom().nextInt(nivel.retrasoMaximo() + 1) : 0);
        bot.swingForAttack(InteractionHand.MAIN_HAND);
        if (bot.getRandom().nextDouble() < nivel.probFallo()) return;

        // Un golpe corriendo no puede ser crítico (igual que en vanilla).
        boolean corriendoGolpe = !critico && bot.isSprinting() && corriendo >= 2 && bot.getRandom().nextDouble() < nivel.probSprint();
        boolean seCubria = t.isBlocking();
        boolean conHacha = bot.getMainHandItem().is(ItemTags.AXES);

        AttributeInstance dano = bot.getAttribute(Attributes.ATTACK_DAMAGE);
        AttributeInstance empuje = bot.getAttribute(Attributes.ATTACK_KNOCKBACK);
        if (critico && dano != null)
            dano.addOrReplacePermanentModifier(new AttributeModifier(CRITICO, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        if (corriendoGolpe && empuje != null)
            empuje.addOrReplacePermanentModifier(new AttributeModifier(CORRIENDO, 1.0, AttributeModifier.Operation.ADD_VALUE));
        boolean pego;
        try {
            pego = bot.doHurtTarget(mundo, t);
        } finally {
            if (dano != null) dano.removeModifier(CRITICO);
            if (empuje != null) empuje.removeModifier(CORRIENDO);
        }

        boolean rompioEscudo = seCubria && conHacha && romperEscudoDe(mundo, t);

        if (pego) {
            if (critico) {
                mundo.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY(0.5), t.getZ(), 12, 0.3, 0.4, 0.3, 0.2);
                mundo.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1f, 1f);
            } else if (corriendoGolpe) {
                mundo.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 1f, 1f);
            } else {
                mundo.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 0.8f, 1f);
            }
            if (nivel.combos() || nivel.wtap()) wtap = 2 + bot.getRandom().nextInt(2);
            // Caída con el mazo: rebota (Wind Burst) para encadenar otra.
            if (critico && bot.getMainHandItem().is(Items.MACE) && nivel.numero() >= 3) {
                saltarConMazo(t, bot.distanceTo(t), nivel.saltoMazo() * 0.85);
            }
        }

        if (rompioEscudo) {
            // Escudo roto: cambia rápido al arma de daño y pega enseguida.
            volverAlArma();
            cooldown = 3 + (nivel.numero() <= 2 ? 3 : 0);
            if (estilo == Estilo.MAZO && bot.getMainHandItem().is(Items.MACE) && nivel.numero() >= 2) {
                saltarConMazo(t, bot.distanceTo(t), nivel.saltoMazo());
            }
        } else if (conHachaAuxiliar && !t.isBlocking()) {
            volverAlArma();
        }
    }

    private int ticksArma() {
        ItemStack mano = bot.getMainHandItem();
        if (mano.is(Items.MACE)) return 33;
        if (mano.is(ItemTags.AXES)) return 20;
        return 13;
    }

    /** Si el hachazo no le desactivó el escudo (vanilla a veces no lo hace con mobs), se lo desactivamos. */
    private boolean romperEscudoDe(ServerLevel mundo, LivingEntity t) {
        if (!t.isBlocking()) return true;
        ItemStack escudo = t.getUseItem();
        BlocksAttacks ba = escudo.get(DataComponents.BLOCKS_ATTACKS);
        if (ba == null) return false;
        ba.disable(mundo, t, 5f, escudo);
        if (t.isUsingItem()) t.stopUsingItem();
        return true;
    }

    private void tickSalto(ServerLevel mundo, LivingEntity t, double d) {
        ticksSalto++;
        Vec3 haciaEl = new Vec3(t.getX() - bot.getX(), 0, t.getZ() - bot.getZ());
        if (haciaEl.lengthSqr() > 0.01) bot.setDeltaMovement(bot.getDeltaMovement().add(haciaEl.normalize().scale(0.025)));
        if (bot.getDeltaMovement().y < 0 && bot.fallDistance > 1.5 && d <= nivel.alcance() + 0.5) {
            enSalto = false;
            cooldown = 0;
            critPendiente = true;
            atacar(mundo, t, true);
        } else if ((bot.onGround() && ticksSalto > 5) || ticksSalto > 80) {
            enSalto = false;
        }
    }

    private void saltarConMazo(LivingEntity t, double d, double vy) {
        Vec3 haciaEl = new Vec3(t.getX() - bot.getX(), 0, t.getZ() - bot.getZ());
        double vh = Math.clamp(d / 11.0, 0.05, 0.7);
        Vec3 h = haciaEl.lengthSqr() > 0.01 ? haciaEl.normalize().scale(vh) : Vec3.ZERO;
        bot.getNavigation().stop();
        bot.setDeltaMovement(h.x, vy, h.z);
        bot.needsSync = true;
        bot.resetFallDistance();
        enSalto = true;
        ticksSalto = 0;
        if (bot.level() instanceof ServerLevel s) {
            s.playSound(null, bot.getX(), bot.getY(), bot.getZ(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 0.8f, 1.2f);
            s.sendParticles(ParticleTypes.GUST, bot.getX(), bot.getY(), bot.getZ(), 1, 0, 0, 0, 0);
        }
    }

    private boolean tieneHacha() {
        return switch (estilo) {
            case ESPADA -> nivel.escudo();
            case HACHA, MAZO -> true;
        };
    }

    private void sacarHacha(ServerLevel mundo) {
        if (armaPrincipal.isEmpty()) armaPrincipal = bot.getMainHandItem().copy();
        bot.setItemSlot(EquipmentSlot.MAINHAND, Bots.arma(mundo, Estilo.HACHA, nivel));
        conHachaAuxiliar = true;
        cooldown = Math.max(cooldown, 2);
    }

    private void volverAlArma() {
        if (!(bot.level() instanceof ServerLevel s)) return;
        if (estilo == Estilo.HACHA) {
            // El de hacha, tras romper el escudo, sigue con la espada hasta que te vuelvas a cubrir.
            bot.setItemSlot(EquipmentSlot.MAINHAND, Bots.arma(s, Estilo.ESPADA, nivel));
            armaPrincipal = ItemStack.EMPTY;
        } else if (!armaPrincipal.isEmpty()) {
            bot.setItemSlot(EquipmentSlot.MAINHAND, armaPrincipal);
            armaPrincipal = ItemStack.EMPTY;
        }
        conHachaAuxiliar = false;
    }

    private void retroceder(float velocidad) {
        bot.getNavigation().stop();
        bot.setSprinting(false);
        if (objetivo != null) encarar(objetivo);
        if (bot.horizontalCollision) lado = -lado;
        bot.getMoveControl().strafe(-velocidad, nivel.strafe() ? 0.4f * lado : 0f);
    }

    private void empezarAComer() {
        dejarDeCubrirse();
        if (armaPrincipal.isEmpty()) armaPrincipal = bot.getMainHandItem().copy();
        conHachaAuxiliar = false;
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
        bot.startUsingItem(InteractionHand.MAIN_HAND);
        comiendo = 45;
        manzanasRestantes--;
    }

    private void terminarDeComer() {
        comiendo = 0;
        if (bot.isUsingItem()) bot.stopUsingItem();
        if (!armaPrincipal.isEmpty()) {
            bot.setItemSlot(EquipmentSlot.MAINHAND, armaPrincipal);
            armaPrincipal = ItemStack.EMPTY;
        }
        cooldown = Math.max(cooldown, 6);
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

    /** El bot recibió un golpe cuerpo a cuerpo (después del empuje). */
    void alRecibirGolpe() {
        comboBot = 0;
        critPendiente = false;
        if (bot.onGround() && bot.getRandom().nextDouble() < nivel.probJumpReset()) {
            // Jump reset: salta en el mismo tick del golpe y se come menos empuje.
            Vec3 v = bot.getDeltaMovement();
            bot.setDeltaMovement(v.x * 0.55, Math.max(v.y, 0.42), v.z * 0.55);
            bot.needsSync = true;
        }
    }

    void alPegar() {
        comboBot++;
    }
}
