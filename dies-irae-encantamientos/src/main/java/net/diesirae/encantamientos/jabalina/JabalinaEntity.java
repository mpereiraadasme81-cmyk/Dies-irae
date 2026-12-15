package net.diesirae.encantamientos.jabalina;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Lanza lanzada con Jabalina. Vuela como un tridente (con gravedad), se clava en los bloques y al golpear a alguien
 * rebota y cae. A los pocos segundos de lanzarla vuelve sola a la mano del duenio atravesando bloques, como Lealtad.
 * Si el duenio no esta (desconectado, muerto, otra dimension) la lanza cae al suelo como objeto: nunca se pierde.
 */
public class JabalinaEntity extends Projectile implements ItemSupplier {
    private static final EntityDataAccessor<ItemStack> ITEM =
        SynchedEntityData.defineId(JabalinaEntity.class, EntityDataSerializers.ITEM_STACK);

    private InteractionHand mano = InteractionHand.MAIN_HAND;
    private int ticksVuelo;
    private boolean clavada;
    private boolean yaGolpeo;
    private boolean volviendo;
    private boolean entregado;
    /** Lanzada en creativo: la lanza se queda en la mano, esta no se devuelve. */
    private boolean copia;
    /** Direccion con la que se clavo: para sacar al jugador del bloque al teletransportarse. */
    private Vec3 direccionClavada = Vec3.ZERO;

    /** Lanza en vuelo (o clavada) de cada jugador, para teletransportarse con shift + clic izquierdo. */
    private static final java.util.Map<java.util.UUID, JabalinaEntity> ACTIVAS = new java.util.HashMap<>();

    public static JabalinaEntity activa(Player jugador) {
        JabalinaEntity j = ACTIVAS.get(jugador.getUUID());
        if (j != null && (j.isRemoved() || j.entregado)) {
            ACTIVAS.remove(jugador.getUUID());
            return null;
        }
        return j;
    }

    public JabalinaEntity(EntityType<? extends JabalinaEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public JabalinaEntity(ServerLevel level, Player duenio, ItemStack lanza, InteractionHand mano, boolean copia) {
        this(Jabalina.TIPO, level);
        this.setOwner(duenio);
        this.mano = mano;
        this.copia = copia;
        this.entityData.set(ITEM, lanza);
        Vec3 ojos = duenio.getEyePosition();
        this.snapTo(ojos.x, ojos.y - 0.1, ojos.z, duenio.getYRot(), duenio.getXRot());
        Vec3 vel = duenio.getViewVector(1.0f).scale(DiesIraeEncantamientos.config().jabalina.velocidad);
        this.setDeltaMovement(vel);
        orientar(vel);
        ACTIVAS.put(duenio.getUUID(), this);
    }

    /**
     * Shift + clic izquierdo: el duenio aparece donde esta la lanza y la recupera en la mano.
     * Si esta clavada en un bloque, aparece justo delante del bloque; si ahi no cabe, sube hasta 2 bloques.
     */
    public boolean teletransportar(ServerPlayer jugador) {
        if (entregado || this.isRemoved() || jugador.level() != this.level() || jugador != duenio()) return false;
        ServerLevel nivel = (ServerLevel) this.level();
        Vec3 destino = this.position();
        if (clavada && direccionClavada.lengthSqr() > 1.0E-6) destino = destino.subtract(direccionClavada.normalize().scale(0.6));
        destino = destino.add(0, -jugador.getBbHeight() * 0.4, 0);
        Vec3 elegido = null;
        for (double dy = 0; dy <= 2.0 && elegido == null; dy += 0.25) {
            Vec3 prueba = destino.add(0, dy, 0);
            if (nivel.noCollision(jugador, jugador.getBoundingBox().move(prueba.subtract(jugador.position())))) elegido = prueba;
        }
        if (elegido == null) elegido = this.position().add(0, 0.5, 0);
        Vec3 desde = jugador.position();
        nivel.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, desde.x, desde.y + 1, desde.z, 30, 0.3, 0.6, 0.3, 0.2);
        nivel.playSound(null, desde.x, desde.y, desde.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
        jugador.teleportTo(elegido.x, elegido.y, elegido.z);
        jugador.resetFallDistance();
        nivel.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, elegido.x, elegido.y + 1, elegido.z, 30, 0.3, 0.6, 0.3, 0.2);
        nivel.playSound(null, elegido.x, elegido.y, elegido.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
        entregar(jugador);
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ITEM, ItemStack.EMPTY);
    }

    @Override
    public ItemStack getItem() {
        return this.entityData.get(ITEM);
    }

    private Player duenio() {
        return this.getOwner() instanceof Player p ? p : null;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distancia) {
        return distancia < 128 * 128;
    }

    /** Apunta la lanza hacia donde va (los angulos se sincronizan con el cliente, que la dibuja asi). */
    private void orientar(Vec3 vel) {
        if (vel.lengthSqr() < 1.0E-6) return;
        double horizontal = vel.horizontalDistance();
        this.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
        this.setXRot((float) (Mth.atan2(vel.y, horizontal) * Mth.RAD_TO_DEG));
    }

    private static int ticksVuelta() {
        return Math.max(1, DiesIraeEncantamientos.config().jabalina.segundosVuelta) * 20;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        ServerLevel nivel = (ServerLevel) this.level();
        Player duenio = duenio();
        if (duenio == null || !duenio.isAlive() || duenio.level() != nivel) {
            soltar();
            return;
        }
        ticksVuelo++;
        if (!volviendo && (ticksVuelo >= ticksVuelta() || this.getY() < nivel.getMinY() - 32)) {
            volviendo = true;
            clavada = false;
            nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        Vec3 pos = this.position();
        if (volviendo) {
            Vec3 hacia = duenio.getEyePosition().add(0, -0.3, 0).subtract(pos);
            if (hacia.length() < 1.5 || ticksVuelo > ticksVuelta() + 200) {
                entregar(duenio);
                return;
            }
            Vec3 vel = hacia.normalize().scale(Math.min(hacia.length(), 1.2 + (ticksVuelo - ticksVuelta()) * 0.05));
            mover(pos.add(vel), vel.scale(-1)); // de vuelta va con el mango por delante, como el tridente
            return;
        }
        if (clavada) return;

        Vec3 vel = this.getDeltaMovement();
        Vec3 destino = pos.add(vel);
        BlockHitResult bloque = nivel.clip(new ClipContext(pos, destino, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (bloque.getType() == HitResult.Type.BLOCK) destino = bloque.getLocation();

        if (!yaGolpeo) {
            LivingEntity objetivo = primerObjetivo(nivel, duenio, pos, destino);
            if (objetivo != null) {
                golpear(nivel, duenio, objetivo, vel);
                if (this.isRemoved()) return;
                // Como el tridente: rebota hacia atras y cae.
                Vec3 rebote = vel.multiply(-0.01, -0.1, -0.01);
                this.setDeltaMovement(rebote);
                return;
            }
        }
        if (bloque.getType() == HitResult.Type.BLOCK) {
            Vec3 dentro = bloque.getLocation().subtract(vel.normalize().scale(0.05));
            this.setPos(dentro.x, dentro.y, dentro.z);
            this.setDeltaMovement(Vec3.ZERO);
            direccionClavada = vel;
            clavada = true;
            nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1.0f, 1.0f);
            return;
        }
        Vec3 siguienteVel = vel.scale(0.99).add(0, -0.05, 0);
        this.setDeltaMovement(siguienteVel);
        mover(destino, vel);
    }

    private void mover(Vec3 a, Vec3 direccion) {
        this.setPos(a.x, a.y, a.z);
        orientar(direccion);
    }

    private LivingEntity primerObjetivo(ServerLevel nivel, Player duenio, Vec3 desde, Vec3 hasta) {
        AABB zona = new AABB(desde, hasta).inflate(0.4);
        LivingEntity mejor = null;
        double mejorDist = Double.MAX_VALUE;
        for (Entity e : nivel.getEntities(this, zona,
                x -> x instanceof LivingEntity v && v.isAlive() && x != duenio && !x.isSpectator())) {
            AABB caja = e.getBoundingBox().inflate(0.3);
            if (caja.clip(desde, hasta).isEmpty() && !caja.contains(desde)) continue;
            double d = e.distanceToSqr(desde);
            if (d < mejorDist) {
                mejorDist = d;
                mejor = (LivingEntity) e;
            }
        }
        return mejor;
    }

    /** Dano del impacto: (1 + ataque de la lanza) x multiplicador, mas encantamientos de dano (Afilado...). */
    private void golpear(ServerLevel nivel, Player duenio, LivingEntity objetivo, Vec3 vel) {
        yaGolpeo = true;
        ItemStack lanza = getItem();
        DamageSource fuente = nivel.damageSources().trident(this, duenio);
        float base = (float) ((1.0 + ataque(lanza)) * DiesIraeEncantamientos.config().jabalina.multiplicadorDano);
        float dano = EnchantmentHelper.modifyDamage(nivel, lanza, objetivo, fuente, base);
        if (objetivo.hurtServer(nivel, fuente, dano)) {
            Vec3 empuje = vel.lengthSqr() > 1.0E-6 ? vel.normalize().scale(0.4) : Vec3.ZERO;
            objetivo.push(empuje.x, 0.1, empuje.z);
            EnchantmentHelper.doPostAttackEffectsWithItemSource(nivel, objetivo, fuente, lanza);
        }
        nivel.playSound(null, objetivo.getX(), objetivo.getY(), objetivo.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.0f);
        if (!copia && !duenio.getAbilities().instabuild) {
            lanza.hurtAndBreak(1, nivel, duenio instanceof ServerPlayer sp ? sp : null, roto -> {});
            if (lanza.isEmpty()) {
                nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, 0.8f, 1.0f);
                entregado = true;
                this.discard();
                return;
            }
            this.entityData.set(ITEM, lanza.copy());
        }
    }

    /** Suma de los modificadores de dano de ataque de la lanza en la mano principal (lo que sale en su descripcion). */
    private static double ataque(ItemStack lanza) {
        double[] total = {0};
        lanza.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).forEach(EquipmentSlot.MAINHAND, (atributo, mod) -> {
            if (atributo.value() == Attributes.ATTACK_DAMAGE.value() && mod.operation() == AttributeModifier.Operation.ADD_VALUE) total[0] += mod.amount();
        });
        return total[0] > 0 ? total[0] : 3.0;
    }

    /** El duenio recupera la lanza: a la misma mano si esta libre, si no al inventario, si no al suelo. */
    private void entregar(Player duenio) {
        if (entregado) return;
        entregado = true;
        if (!copia) {
            ItemStack lanza = getItem().copy();
            if (!lanza.isEmpty()) {
                if (duenio.getItemInHand(mano).isEmpty()) duenio.setItemInHand(mano, lanza);
                else if (!duenio.getInventory().add(lanza))
                    this.level().addFreshEntity(new ItemEntity(this.level(), duenio.getX(), duenio.getY(), duenio.getZ(), lanza));
                this.level().playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.2f);
            }
        }
        if (!this.isRemoved()) this.discard();
    }

    /** Sin duenio: la lanza cae como objeto donde este. */
    private void soltar() {
        if (entregado) return;
        entregado = true;
        if (!copia) {
            ItemStack lanza = getItem().copy();
            if (!lanza.isEmpty()) this.level().addFreshEntity(new ItemEntity(this.level(), getX(), getY(), getZ(), lanza));
        }
        if (!this.isRemoved()) this.discard();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        Player d = duenio();
        if (d != null) ACTIVAS.remove(d.getUUID(), this);
        // Si se descarga el chunk o se cierra el servidor en pleno vuelo, la lanza vuelve al duenio o cae al suelo.
        if (!entregado && !this.level().isClientSide()) {
            super.remove(reason);
            Player duenio = duenio();
            if (duenio != null && duenio.isAlive()) entregar(duenio);
            else soltar();
            return;
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }
}
