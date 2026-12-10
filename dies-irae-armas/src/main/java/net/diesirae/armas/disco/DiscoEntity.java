package net.diesirae.armas.disco;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Disco en vuelo. Ida: recto (sin gravedad), atraviesa a los enemigos y rebota en los bloques.
 * Al llegar a su alcance, tras varios rebotes o al pasar el tiempo, vuelve hacia el duenio atravesando
 * bloques y vuelve a golpear a quien encuentre. El duenio lo atrapa al tocarlo.
 * Si el duenio no esta, el disco cae al suelo como objeto: nunca se pierde.
 */
public class DiscoEntity extends Projectile implements ItemSupplier {
    private static final EntityDataAccessor<ItemStack> ITEM =
        SynchedEntityData.defineId(DiscoEntity.class, EntityDataSerializers.ITEM_STACK);

    private Vec3 origen = Vec3.ZERO;
    private InteractionHand mano = InteractionHand.MAIN_HAND;
    private boolean volviendo;
    private boolean entregado;
    private int rebotes;
    private int ticksVuelo;
    /** Disco extra del encantamiento Abanico: no gasta, no se devuelve y desaparece al empezar a volver. */
    private boolean copia;
    private final Set<Integer> golpeadosIda = new HashSet<>();
    private final Set<Integer> golpeadosVuelta = new HashSet<>();
    /** Encantamiento Rebote: el disco rebota en el objetivo y vuelve a pegarle una vez extra por nivel. */
    private static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> REBOTE =
        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "rebote"));
    /** Ticks que el disco se aleja del objetivo tras cada golpe antes de volver a por el. */
    private static final int TICKS_ALEJARSE = 3;
    private LivingEntity objetivoRebote;
    private int rebotesRestantes;
    private int ticksRebote;
    private Vec3 velGuardada = Vec3.ZERO;

    public DiscoEntity(EntityType<? extends DiscoEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public DiscoEntity(ServerLevel level, Player duenio, ItemStack disco, InteractionHand mano) {
        this(ArmasRegistro.DISCO, level);
        this.setOwner(duenio);
        this.mano = mano;
        this.entityData.set(ITEM, disco);
        Vec3 ojos = duenio.getEyePosition();
        this.origen = ojos;
        this.snapTo(ojos.x, ojos.y - 0.2, ojos.z, duenio.getYRot(), 0);
        this.setDeltaMovement(duenio.getViewVector(1.0f).scale(cfg().velocidad));
    }

    /** Disco extra (Abanico): misma salida pero girado {@code grados} en horizontal. */
    public static DiscoEntity copia(ServerLevel level, Player duenio, ItemStack disco, InteractionHand mano, float grados) {
        DiscoEntity d = new DiscoEntity(level, duenio, disco.copy(), mano);
        d.copia = true;
        d.setDeltaMovement(d.getDeltaMovement().yRot((float) Math.toRadians(grados)));
        return d;
    }

    private static ArmasConfig.Disco cfg() {
        return DiesIraeArmas.config().disco;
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
        return distancia < 96 * 96;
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
        if (objetivoRebote != null) {
            rebotar(nivel, duenio);
            return;
        }
        ticksVuelo++;
        if (!volviendo && (ticksVuelo > cfg().ticksIda || this.position().distanceTo(origen) > cfg().alcance)) volver();
        if (this.isRemoved()) return;

        Vec3 pos = this.position();
        Vec3 vel;
        if (volviendo) {
            Vec3 hacia = duenio.getEyePosition().add(0, -0.4, 0).subtract(pos);
            if (hacia.length() < 1.6) {
                entregar(duenio);
                return;
            }
            vel = hacia.normalize().scale(cfg().velocidad * 1.2);
            if (ticksVuelo > cfg().ticksIda * 4) {
                entregar(duenio); // por si se queda atascado: vuelve a la mano igual
                return;
            }
        } else {
            vel = this.getDeltaMovement();
            BlockHitResult golpe = nivel.clip(new ClipContext(pos, pos.add(vel), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (golpe.getType() == HitResult.Type.BLOCK) {
                // Rebote: refleja la velocidad en la cara del bloque.
                Direction cara = golpe.getDirection();
                Vec3 n = new Vec3(cara.getStepX(), cara.getStepY(), cara.getStepZ());
                vel = vel.subtract(n.scale(2 * vel.dot(n)));
                Vec3 p = golpe.getLocation().add(n.scale(0.05));
                this.setPos(p.x, p.y, p.z);
                this.setDeltaMovement(vel);
                nivel.playSound(null, p.x, p.y, p.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.6f, 1.8f);
                if (++rebotes > cfg().rebotesMaximos) volver();
                if (this.isRemoved()) return;
                golpear(nivel, duenio, pos, p);
                return;
            }
        }
        Vec3 siguiente = pos.add(vel);
        golpear(nivel, duenio, pos, siguiente);
        if (this.isRemoved()) return;
        this.setDeltaMovement(vel);
        this.setPos(siguiente.x, siguiente.y, siguiente.z);
    }

    private void volver() {
        if (volviendo) return;
        if (copia) {
            entregado = true;
            this.discard();
            return;
        }
        volviendo = true;
        this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    /** Golpea a los seres vivos en el tramo recorrido este tick (cada uno una vez a la ida y otra a la vuelta). */
    private void golpear(ServerLevel nivel, Player duenio, Vec3 desde, Vec3 hasta) {
        ItemStack disco = getItem();
        if (!(disco.getItem() instanceof DiscoItem tipo)) return;
        AABB zona = new AABB(desde, hasta).inflate(0.45);
        Set<Integer> golpeados = volviendo ? golpeadosVuelta : golpeadosIda;
        for (Entity e : nivel.getEntities(this, zona, x -> x instanceof LivingEntity v && v.isAlive() && x != duenio && !x.isSpectator())) {
            if (!golpeados.add(e.getId())) continue;
            Vec3 velActual = volviendo ? hasta.subtract(desde) : this.getDeltaMovement();
            if (danar(nivel, duenio, (LivingEntity) e, velActual)) {
                if (this.isRemoved()) return;
                int nivelRebote = nivel.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(REBOTE)
                    .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, getItem())).orElse(0);
                if (nivelRebote > 0) {
                    // Rebote: se separa del objetivo y vuelve a por el una vez por nivel; luego sigue su camino.
                    objetivoRebote = (LivingEntity) e;
                    rebotesRestantes = nivelRebote;
                    ticksRebote = 0;
                    velGuardada = velActual;
                    return;
                }
            }
            if (this.isRemoved()) return;
        }
    }

    /** Aplica el dano del disco. true si le hizo dano. Si el disco se rompe, la entidad se quita. */
    private boolean danar(ServerLevel nivel, Player duenio, LivingEntity e, Vec3 direccion) {
        ItemStack disco = getItem();
        if (!(disco.getItem() instanceof DiscoItem tipo)) return false;
        DamageSource fuente = nivel.damageSources().thrown(this, duenio);
        float dano = EnchantmentHelper.modifyDamage(nivel, disco, e, fuente, tipo.dano);
        if (!e.hurtServer(nivel, fuente, dano)) return false;
        Vec3 empuje = direccion.lengthSqr() > 1.0E-6 ? direccion.normalize().scale(0.3) : Vec3.ZERO;
        e.push(empuje.x, 0.1, empuje.z);
        nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.8f, 1.4f);
        if (!copia && !duenio.getAbilities().instabuild) {
            disco.hurtAndBreak(1, nivel, duenio instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null, roto -> {});
            if (disco.isEmpty()) {
                nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, 0.8f, 1.0f);
                entregado = true;
                this.discard();
                return true;
            }
            this.entityData.set(ITEM, disco.copy());
        }
        return true;
    }

    /** Encantamiento Rebote: se aleja unos ticks del objetivo, vuelve a por el y le pega otra vez. */
    private void rebotar(ServerLevel nivel, Player duenio) {
        LivingEntity obj = objetivoRebote;
        if (!obj.isAlive() || obj.isRemoved() || obj.level() != nivel || ++ticksRebote > 30) {
            terminarRebote();
            return;
        }
        Vec3 pos = this.position();
        Vec3 centro = obj.position().add(0, obj.getBbHeight() * 0.5, 0);
        Vec3 vel;
        if (ticksRebote <= TICKS_ALEJARSE) {
            Vec3 fuera = pos.subtract(centro);
            if (fuera.lengthSqr() < 1.0E-4) fuera = velGuardada.scale(-1);
            vel = fuera.normalize().scale(0.45).add(0, 0.05, 0);
        } else {
            Vec3 hacia = centro.subtract(pos);
            if (hacia.length() < 0.9) {
                ((net.diesirae.armas.mixin.EntityInvulnerabilidadAccessor) obj).diesirae$setInvulnerableTime(0); // si no, el golpe extra se lo comeria la invulnerabilidad tras el anterior
                if (danar(nivel, duenio, obj, hacia) && this.isRemoved()) return;
                ((ServerLevel) nivel).sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                    centro.x, centro.y, centro.z, 6, 0.2, 0.2, 0.2, 0.1);
                if (--rebotesRestantes > 0) ticksRebote = 0;
                else terminarRebote();
                return;
            }
            vel = hacia.normalize().scale(Math.min(cfg().velocidad, hacia.length()));
        }
        this.setDeltaMovement(vel);
        Vec3 sig = pos.add(vel);
        this.setPos(sig.x, sig.y, sig.z);
    }

    private void terminarRebote() {
        objetivoRebote = null;
        // Sigue su camino como iba (a la vuelta el tick ya lo redirige al duenio).
        this.setDeltaMovement(velGuardada.lengthSqr() > 1.0E-6 ? velGuardada.normalize().scale(cfg().velocidad) : Vec3.ZERO);
    }

    /** El duenio atrapa el disco: a la misma mano si esta libre, si no al inventario, si no al suelo. */
    private void entregar(Player duenio) {
        if (entregado) return;
        entregado = true;
        if (copia) {
            if (!this.isRemoved()) this.discard();
            return;
        }
        ItemStack disco = getItem().copy();
        if (!disco.isEmpty()) {
            if (duenio.getItemInHand(mano).isEmpty()) duenio.setItemInHand(mano, disco);
            else if (!duenio.getInventory().add(disco)) this.level().addFreshEntity(new ItemEntity(this.level(), duenio.getX(), duenio.getY(), duenio.getZ(), disco));
            this.level().playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.4f);
        }
        if (!this.isRemoved()) this.discard();
    }

    /** Sin duenio: el disco cae como objeto donde este. */
    private void soltar() {
        if (entregado) return;
        entregado = true;
        if (copia) {
            if (!this.isRemoved()) this.discard();
            return;
        }
        ItemStack disco = getItem().copy();
        if (!disco.isEmpty()) this.level().addFreshEntity(new ItemEntity(this.level(), getX(), getY(), getZ(), disco));
        if (!this.isRemoved()) this.discard();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        // Si se descarga el chunk o se cierra el servidor en pleno vuelo, el disco vuelve al duenio o cae al suelo.
        if (!entregado && !this.level().isClientSide()) {
            super.remove(reason); // primero se marca como quitada: entregar/soltar ya no la vuelven a quitar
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
