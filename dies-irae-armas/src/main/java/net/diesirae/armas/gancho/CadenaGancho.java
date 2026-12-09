package net.diesirae.armas.gancho;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * La punta de las cadenas del gancho. Vuela recta (sin gravedad) desde los ojos del jugador; si toca un bloque
 * se clava, y si llega al final de su alcance se queda flotando. Con el segundo clic derecho se para donde este
 * (aunque sea en el aire) y el servidor arrastra al duenio hacia ella. El cliente la dibuja con
 * {@code CadenaRenderer}: una cadena desde la mano hasta la punta.
 */
public class CadenaGancho extends Projectile {
    private static final EntityDataAccessor<Boolean> CLAVADA =
        SynchedEntityData.defineId(CadenaGancho.class, EntityDataSerializers.BOOLEAN);

    /** Cadena activa de cada jugador (solo servidor). */
    private static final Map<UUID, CadenaGancho> ACTIVAS = new HashMap<>();

    private Vec3 origen = Vec3.ZERO;
    private InteractionHand mano = InteractionHand.MAIN_HAND;
    private int ticksTirando;
    /** true desde el segundo clic derecho: la cadena se queda quieta y arrastra al duenio. */
    private boolean tirando;
    /** Ticks que lleva quieta (clavada o al final de su alcance) esperando el segundo clic. */
    private int ticksEsperando;

    public CadenaGancho(EntityType<? extends CadenaGancho> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public CadenaGancho(ServerLevel level, Player duenio, InteractionHand mano) {
        this(ArmasRegistro.CADENA, level);
        this.setOwner(duenio);
        this.mano = mano;
        Vec3 ojos = duenio.getEyePosition();
        this.origen = ojos;
        this.snapTo(ojos.x, ojos.y - 0.1, ojos.z, duenio.getYRot(), duenio.getXRot());
        this.setDeltaMovement(duenio.getViewVector(1.0f).scale(Math.max(0.5, cfg().velocidadCadena)));
        CadenaGancho vieja = ACTIVAS.put(duenio.getUUID(), this);
        if (vieja != null && vieja != this) vieja.discard();
    }

    private static ArmasConfig.Gancho cfg() {
        return DiesIraeArmas.config().gancho;
    }

    /** La cadena que tiene lanzada este jugador, o null. */
    public static CadenaGancho activa(Player jugador) {
        CadenaGancho c = ACTIVAS.get(jugador.getUUID());
        if (c != null && c.isRemoved()) {
            ACTIVAS.remove(jugador.getUUID());
            return null;
        }
        return c;
    }

    public boolean clavada() {
        return this.entityData.get(CLAVADA);
    }

    public Player duenio() {
        return this.getOwner() instanceof Player p ? p : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CLAVADA, false);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distancia) {
        return distancia < 128 * 128;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;

        Player duenio = duenio();
        if (duenio == null || !duenio.isAlive() || duenio.isSpectator() || duenio.level() != this.level()
            || !(duenio.getItemInHand(mano).getItem() instanceof GanchoItem) || !ArmasRegistro.itemsCustomActivos()) {
            terminar(false);
            return;
        }

        if (tirando && duenio.isShiftKeyDown()) {
            terminar(true);
        } else if (tirando) {
            tirar(duenio);
        } else if (!clavada()) {
            volar(duenio);
        } else if (++ticksEsperando > cfg().ticksEsperaMaxima) {
            terminar(true);
        }
    }

    private void volar(Player duenio) {
        Vec3 pos = this.position();
        Vec3 siguiente = pos.add(this.getDeltaMovement());
        BlockHitResult golpe = this.level().clip(new ClipContext(pos, siguiente, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (golpe.getType() == HitResult.Type.BLOCK) {
            Vec3 punto = golpe.getLocation();
            this.setPos(punto.x, punto.y, punto.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.entityData.set(CLAVADA, true);
            ServerLevel nivel = (ServerLevel) this.level();
            nivel.playSound(null, punto.x, punto.y, punto.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
            nivel.playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.8f, 0.8f);
            nivel.sendParticles(ParticleTypes.CRIT, punto.x, punto.y, punto.z, 8, 0.15, 0.15, 0.15, 0.1);
            return;
        }
        this.setPos(siguiente.x, siguiente.y, siguiente.z);
        if (siguiente.distanceTo(origen) > cfg().alcance) {
            // Al final de su alcance se queda flotando, esperando el segundo clic.
            this.setDeltaMovement(Vec3.ZERO);
            this.entityData.set(CLAVADA, true);
        }
    }

    /**
     * Segundo clic derecho: la cadena se queda donde este (clavada, flotando o aun volando)
     * y empieza a arrastrar al duenio hacia ese punto.
     */
    public void empezarTiron(Player duenio) {
        if (tirando) {
            terminar(true);
            return;
        }
        tirando = true;
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(CLAVADA, true);
        ServerLevel nivel = (ServerLevel) this.level();
        nivel.playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.6f);
        if (cfg().durabilidadPorUso > 0 && !duenio.getAbilities().instabuild) {
            duenio.getItemInHand(mano).hurtAndBreak(cfg().durabilidadPorUso, duenio, mano);
        }
        if (duenio.onGround()) {
            duenio.setDeltaMovement(duenio.getDeltaMovement().add(0, cfg().impulsoVertical, 0));
            enviarVelocidad(duenio);
        }
    }

    private void tirar(Player duenio) {
        ArmasConfig.Gancho cfg = cfg();
        Vec3 hacia = this.position().subtract(duenio.position().add(0, duenio.getBbHeight() * 0.5, 0));
        double dist = hacia.length();
        if (dist < cfg.distanciaSoltar || ++ticksTirando > cfg.ticksMaximos) {
            terminar(true);
            return;
        }
        // Frena al acercarse para no estamparse; conserva un poco de la inercia que llevaba.
        double rapidez = Math.min(cfg.fuerzaTiron, dist * 0.35 + 0.3);
        Vec3 deseada = hacia.normalize().scale(rapidez);
        duenio.setDeltaMovement(duenio.getDeltaMovement().scale(0.25).add(deseada.scale(0.75)));
        enviarVelocidad(duenio);
        if (cfg.anularCaidaAlTirar) duenio.resetFallDistance();
    }

    private static void enviarVelocidad(Player jugador) {
        if (jugador instanceof ServerPlayer sp) sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
    }

    /** Suelta las cadenas. Con cooldown = true el gancho queda en espera unos segundos. */
    public void terminar(boolean cooldown) {
        if (this.isRemoved()) return;
        Player duenio = duenio();
        if (duenio != null) {
            ACTIVAS.remove(duenio.getUUID(), this);
            if (cooldown) {
                this.level().playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6f, 1.4f);
                int ticks = (int) Math.round(cfg().segundosCooldown * 20);
                if (ticks > 0) duenio.getCooldowns().addCooldown(new ItemStack(ArmasRegistro.GANCHO), ticks);
            }
        }
        this.discard();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        Player duenio = duenio();
        if (duenio != null) ACTIVAS.remove(duenio.getUUID(), this);
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }
}
