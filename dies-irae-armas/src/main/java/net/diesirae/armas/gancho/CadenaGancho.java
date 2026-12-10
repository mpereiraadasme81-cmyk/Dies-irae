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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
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
    /** Ser vivo enganchado por la cadena: se le arrastra hacia el duenio. */
    private LivingEntity enganchado;
    private int ticksArrastrando;
    /** Con Doble cadena: la cadena anterior, que sigue tirando de ti mientras esta vuela. Se suelta al clavarse esta. */
    private CadenaGancho anterior;
    /** Alcance y cooldown de esta cadena, ya con Alcance y Retraccion aplicados. */
    private double alcance = 30.0;
    private double segundosCooldown = 2.0;

    public CadenaGancho(EntityType<? extends CadenaGancho> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> ALCANCE = encantamiento("alcance");
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> RETRACCION = encantamiento("retraccion");
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> DOBLE_CADENA = encantamiento("doble_cadena");

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> encantamiento(String id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", id));
    }

    /** Nivel de un encantamiento del mod de encantamientos; 0 si ese mod no esta o el gancho no lo tiene. */
    public static int nivel(Level level, ItemStack gancho,
                            net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> clave) {
        return level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(clave)
            .map(h -> net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(h, gancho)).orElse(0);
    }

    public CadenaGancho(ServerLevel level, Player duenio, InteractionHand mano) {
        this(level, duenio, mano, null);
    }

    public CadenaGancho(ServerLevel level, Player duenio, InteractionHand mano, CadenaGancho anterior) {
        this(ArmasRegistro.CADENA, level);
        this.anterior = anterior;
        ItemStack gancho = duenio.getItemInHand(mano);
        this.alcance = cfg().alcance + 8.0 * nivel(level, gancho, ALCANCE);
        this.segundosCooldown = Math.max(0, cfg().segundosCooldown * (1.0 - 0.25 * nivel(level, gancho, RETRACCION)));
        this.setOwner(duenio);
        this.mano = mano;
        Vec3 ojos = duenio.getEyePosition();
        this.origen = ojos;
        this.snapTo(ojos.x, ojos.y - 0.1, ojos.z, duenio.getYRot(), duenio.getXRot());
        this.setDeltaMovement(duenio.getViewVector(1.0f).scale(Math.max(0.5, cfg().velocidadCadena)));
        CadenaGancho vieja = ACTIVAS.put(duenio.getUUID(), this);
        if (vieja != null && vieja != this && vieja != anterior) vieja.discard();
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

        if (anterior != null && anterior.isRemoved()) anterior = null;
        if ((tirando || enganchado != null) && duenio.isShiftKeyDown()) {
            // Agacharse suelta todas las cadenas (tambien la segunda si va volando).
            CadenaGancho ultima = ACTIVAS.get(duenio.getUUID());
            if (ultima != null && ultima != this) ultima.terminar(true);
            terminar(true);
        } else if (enganchado != null) {
            arrastrar(duenio);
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
        // Si en el camino (antes que el bloque) hay un jugador o un mob, lo engancha.
        Vec3 hastaBloque = golpe.getType() == HitResult.Type.BLOCK ? golpe.getLocation() : siguiente;
        if (cfg().engancharJugadores) {
            LivingEntity objetivo = null;
            double mejor = Double.MAX_VALUE;
            for (Entity e : this.level().getEntities(this, new AABB(pos, hastaBloque).inflate(0.4),
                    x -> x instanceof LivingEntity v && v.isAlive() && x != duenio && !x.isSpectator()
                        && (cfg().engancharMobs || x instanceof Player))) {
                java.util.Optional<Vec3> toque = e.getBoundingBox().inflate(0.3).clip(pos, hastaBloque);
                double d = toque.map(pos::distanceToSqr).orElse(e.getBoundingBox().inflate(0.3).contains(pos) ? 0.0 : Double.MAX_VALUE);
                if (d < mejor) {
                    mejor = d;
                    objetivo = (LivingEntity) e;
                }
            }
            if (objetivo != null) {
                soltarAnterior();
                enganchar(duenio, objetivo);
                return;
            }
        }
        if (golpe.getType() == HitResult.Type.BLOCK) {
            Vec3 punto = golpe.getLocation();
            this.setPos(punto.x, punto.y, punto.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.entityData.set(CLAVADA, true);
            ServerLevel nivel = (ServerLevel) this.level();
            nivel.playSound(null, punto.x, punto.y, punto.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
            nivel.playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.8f, 0.8f);
            nivel.sendParticles(ParticleTypes.CRIT, punto.x, punto.y, punto.z, 8, 0.15, 0.15, 0.15, 0.1);
            encadenar(duenio);
            return;
        }
        this.setPos(siguiente.x, siguiente.y, siguiente.z);
        if (siguiente.distanceTo(origen) > alcance) {
            // Al final de su alcance se queda flotando, esperando el segundo clic.
            this.setDeltaMovement(Vec3.ZERO);
            this.entityData.set(CLAVADA, true);
            encadenar(duenio);
        }
    }

    /** Doble cadena: al clavarse la segunda se suelta la primera y el tiron sigue hacia esta, sin parar. */
    private void encadenar(Player duenio) {
        if (anterior == null) return;
        soltarAnterior();
        empezarTiron(duenio);
    }

    private void soltarAnterior() {
        if (anterior != null) {
            CadenaGancho a = anterior;
            anterior = null;
            a.terminar(false);
        }
    }

    /** true si esta cadena es la segunda y aun va volando (la primera sigue tirando). */
    public boolean esSegundaEnVuelo() {
        return anterior != null && !anterior.isRemoved();
    }

    /** true si se puede lanzar una segunda cadena ahora: la primera esta tirando de ti y el gancho tiene Doble cadena. */
    public boolean admiteSegunda(Player duenio) {
        return tirando && enganchado == null && anterior == null
            && nivel(this.level(), duenio.getItemInHand(mano), DOBLE_CADENA) > 0;
    }

    private void enganchar(Player duenio, LivingEntity objetivo) {
        enganchado = objetivo;
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(CLAVADA, true);
        this.setPos(objetivo.getX(), objetivo.getY(objetivo.getBbHeight() > 1 ? 0.6 : 0.5), objetivo.getZ());
        ServerLevel nivel = (ServerLevel) this.level();
        nivel.playSound(null, objetivo.getX(), objetivo.getY(), objetivo.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 0.7f);
        nivel.sendParticles(ParticleTypes.CRIT, objetivo.getX(), objetivo.getY(0.6), objetivo.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
        if (objetivo instanceof ServerPlayer p) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("⛓ " + duenio.getName().getString() + " te ha enganchado")
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        }
        if (cfg().durabilidadPorUso > 0 && !duenio.getAbilities().instabuild) {
            duenio.getItemInHand(mano).hurtAndBreak(cfg().durabilidadPorUso, duenio, mano);
        }
    }

    /** Arrastra al enganchado hacia el duenio hasta tenerlo delante. */
    private void arrastrar(Player duenio) {
        LivingEntity obj = enganchado;
        if (!obj.isAlive() || obj.isRemoved() || obj.level() != this.level() || obj.isSpectator()
            || ++ticksArrastrando > cfg().ticksMaximos) {
            terminar(true);
            return;
        }
        this.setPos(obj.getX(), obj.getY(obj.getBbHeight() > 1 ? 0.6 : 0.5), obj.getZ());
        Vec3 hacia = duenio.position().subtract(obj.position());
        double dist = hacia.length();
        if (dist < cfg().distanciaSoltarEnganchado) {
            terminar(true);
            return;
        }
        double rapidez = Math.min(cfg().fuerzaArrastre, dist * 0.3 + 0.3);
        Vec3 vel = hacia.normalize().scale(rapidez).add(0, 0.08, 0);
        obj.setDeltaMovement(obj.getDeltaMovement().scale(0.2).add(vel.scale(0.8)));
        obj.needsSync = true;
        if (obj instanceof ServerPlayer sp) sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
        obj.resetFallDistance();
    }

    /**
     * Segundo clic derecho: la cadena se queda donde este (clavada, flotando o aun volando)
     * y empieza a arrastrar al duenio hacia ese punto.
     */
    public void empezarTiron(Player duenio) {
        if (tirando || enganchado != null) {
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

    /**
     * El jugador enganchado da un golpe (clic izquierdo, aunque sea al aire): si lleva un arma con filo en la mano
     * principal (espada, hacha, lanza, la hoz del gancho... el tag vanilla de armas afiladas) corta la cadena.
     * El duenio del gancho se queda con el cooldown.
     */
    public static void intentarCortar(ServerPlayer jugador) {
        if (!cfg().cortarConArmaConFilo || ACTIVAS.isEmpty()) return;
        ItemStack arma = jugador.getMainHandItem();
        if (arma.isEmpty() || !arma.is(net.minecraft.tags.ItemTags.SHARP_WEAPON_ENCHANTABLE)) return;
        CadenaGancho cortada = null;
        for (CadenaGancho c : ACTIVAS.values()) {
            if (c.enganchado == jugador && !c.isRemoved()) { cortada = c; break; }
        }
        if (cortada == null) return;
        ServerLevel nivel = (ServerLevel) cortada.level();
        nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.0f, 0.8f);
        nivel.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.2f);
        nivel.sendParticles(ParticleTypes.CRIT, cortada.getX(), cortada.getY(), cortada.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        if (cfg().durabilidadAlCortar > 0 && !jugador.getAbilities().instabuild) {
            arma.hurtAndBreak(cfg().durabilidadAlCortar, jugador, InteractionHand.MAIN_HAND);
        }
        jugador.sendSystemMessage(net.minecraft.network.chat.Component.literal("⛓ Has cortado la cadena")
            .withStyle(net.minecraft.ChatFormatting.GREEN), true);
        if (cortada.duenio() instanceof ServerPlayer d) {
            d.sendSystemMessage(net.minecraft.network.chat.Component.literal("⛓ " + jugador.getName().getString() + " ha cortado tu cadena")
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        }
        cortada.terminar(true);
    }

    /** Suelta las cadenas. Con cooldown = true el gancho queda en espera unos segundos. */
    public void terminar(boolean cooldown) {
        if (this.isRemoved()) return;
        Player duenio = duenio();
        if (duenio != null) {
            ACTIVAS.remove(duenio.getUUID(), this);
            // Si queda otra cadena del mismo jugador (Doble cadena), el cooldown espera a que se suelten todas.
            CadenaGancho otra = ACTIVAS.get(duenio.getUUID());
            if (otra != null && !otra.isRemoved()) cooldown = false;
            if (cooldown) {
                this.level().playSound(null, duenio.getX(), duenio.getY(), duenio.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6f, 1.4f);
                int ticks = (int) Math.round(segundosCooldown * 20);
                if (ticks > 0) duenio.getCooldowns().addCooldown(new ItemStack(ArmasRegistro.GANCHO), ticks);
            }
        }
        CadenaGancho a = anterior;
        anterior = null;
        this.discard();
        if (a != null) a.terminar(false);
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
