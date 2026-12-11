package net.diesirae.tormenta;

import net.diesirae.tormenta.config.TormentaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Mobs reforzados que salen alrededor de los jugadores que estan en la tormenta. */
public final class Engendros {
    /** Etiqueta de entidad (/tag) que llevan los engendros. */
    public static final String ETIQUETA = "diesirae_tormenta";
    private static final Identifier MODIFICADOR = Identifier.fromNamespaceAndPath("diesirae", "tormenta");

    private Engendros() {}

    private static TormentaConfig.Engendros cfg() {
        return DiesIraeTormenta.config().engendros;
    }

    /** Un intento de sacar un engendro cerca de p (que ya esta en la tormenta). */
    static void intentar(ServerPlayer p, ServerLevel nivel) {
        TormentaConfig.Engendros c = cfg();
        if (!c.activos || c.tipos.isEmpty() || nivel.getDifficulty() == Difficulty.PEACEFUL) return;
        RandomSource r = p.getRandom();
        if (r.nextDouble() >= c.probabilidad) return;
        int cerca = nivel.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64),
            m -> m.isAlive() && m.entityTags().contains(ETIQUETA)).size();
        if (cerca >= c.maximoPorJugador) return;

        String tipo = c.tipos.get(r.nextInt(c.tipos.size()));
        int min = Math.max(1, c.distanciaMinima);
        int max = Math.max(min + 1, c.distanciaMaxima);
        for (int intento = 0; intento < 10; intento++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double d = min + r.nextDouble() * (max - min);
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * d);
            int z = (int) Math.floor(p.getZ() + Math.sin(ang) * d);
            if (!Tormenta.enTormenta(nivel, x + 0.5, z + 0.5)) continue;
            BlockPos pos = buscarSuelo(nivel, x, (int) Math.floor(p.getY()), z);
            if (pos == null || !nivel.isPositionEntityTicking(pos)) continue;
            Mob m = preparar(nivel, tipo, pos, r);
            if (m == null) return;
            if (!nivel.noCollision(m)) continue;
            nivel.addFreshEntityWithPassengers(m);
            m.setTarget(p);
            return;
        }
    }

    /** Un hueco de 2 bloques con suelo solido, cerca de la altura y0 (sirve en cuevas y en superficie). */
    static BlockPos buscarSuelo(ServerLevel nivel, int x, int y0, int z) {
        for (int y = y0 + 6; y >= y0 - 10; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockPos abajo = pos.below();
            if (!nivel.getBlockState(abajo).isFaceSturdy(nivel, abajo, Direction.UP)) continue;
            if (!nivel.getBlockState(pos).getCollisionShape(nivel, pos).isEmpty()) continue;
            if (!nivel.getBlockState(pos.above()).getCollisionShape(nivel, pos.above()).isEmpty()) continue;
            if (!nivel.getFluidState(pos).isEmpty()) continue;
            return pos;
        }
        return null;
    }

    /** Crea el mob reforzado (sin meterlo en el mundo). null si el tipo no existe o no es un mob. */
    public static Mob preparar(ServerLevel nivel, String tipo, BlockPos pos, RandomSource r) {
        Identifier id = Identifier.tryParse(tipo);
        EntityType<?> t = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (t == null) {
            DiesIraeTormenta.LOGGER.warn("Tipo de engendro desconocido: {}", tipo);
            return null;
        }
        Entity e = t.create(nivel, EntitySpawnReason.EVENT);
        if (!(e instanceof Mob m)) {
            DiesIraeTormenta.LOGGER.warn("{} no es un mob", tipo);
            return null;
        }
        m.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, r.nextFloat() * 360f, 0f);
        m.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);

        TormentaConfig.Engendros c = cfg();
        multiplicar(m, Attributes.MAX_HEALTH, c.multiplicadorVida);
        multiplicar(m, Attributes.ATTACK_DAMAGE, c.multiplicadorDano);
        multiplicar(m, Attributes.MOVEMENT_SPEED, c.multiplicadorVelocidad);
        AttributeInstance empuje = m.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (empuje != null && c.resistenciaEmpuje > 0) {
            empuje.addPermanentModifier(new AttributeModifier(MODIFICADOR, c.resistenciaEmpuje,
                AttributeModifier.Operation.ADD_VALUE));
        }
        AttributeInstance rango = m.getAttribute(Attributes.FOLLOW_RANGE);
        if (rango != null && rango.getBaseValue() < c.rangoSeguimiento) rango.setBaseValue(c.rangoSeguimiento);
        m.setHealth(m.getMaxHealth());

        Identifier casco = c.casco == null || c.casco.isBlank() ? null : Identifier.tryParse(c.casco);
        Item item = casco == null ? null : BuiltInRegistries.ITEM.getOptional(casco).orElse(null);
        if (item != null) {
            m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(item));
            m.setDropChance(EquipmentSlot.HEAD, 0f);
        }
        if (c.nombre != null && !c.nombre.isBlank()) {
            m.setCustomName(Component.literal(c.nombre).withStyle(ChatFormatting.DARK_PURPLE));
            m.setCustomNameVisible(false);
        }
        m.addTag(ETIQUETA);
        return m;
    }

    private static void multiplicar(Mob m, Holder<Attribute> atributo, double factor) {
        AttributeInstance a = m.getAttribute(atributo);
        if (a == null || factor == 1.0 || factor <= 0) return;
        a.addPermanentModifier(new AttributeModifier(MODIFICADOR, factor - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** Quita los engendros que no tienen a ningun jugador cerca (con nombre no desaparecerian solos). */
    static void limpiar(ServerLevel nivel) {
        List<Entity> quitar = new ArrayList<>();
        for (Entity e : nivel.getAllEntities()) {
            if (e instanceof Mob m && m.entityTags().contains(ETIQUETA) && nivel.getNearestPlayer(m, 64) == null) quitar.add(m);
        }
        for (Entity e : quitar) e.discard();
    }
}
