package net.diesirae.practica;

import net.diesirae.practica.mixin.MobAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Los bots son zombis con otra IA, equipo de jugador y nombre visible. Todo lo que hace falta
 * para reconstruirlos al cargar el mundo va en sus etiquetas (/tag), así siguen funcionando
 * aunque cierres y vuelvas a abrir el mundo.
 */
public final class Bots {
    public static final String TAG = "diesirae_bot";
    private static final String TAG_ESTILO = "diesirae_bot_estilo_";
    private static final String TAG_NIVEL = "diesirae_bot_nivel_";
    private static final String TAG_DUENO = "diesirae_bot_dueno_";
    static final String TAG_PARTIDA = "diesirae_bot_partida_";

    /** Bot vivo -> su IA. */
    static final Map<UUID, BotCombateGoal> IA = new HashMap<>();
    /** Bot -> estadísticas del duelo. */
    static final Map<UUID, Duelo> DUELOS = new HashMap<>();

    private Bots() {}

    /** Estadísticas de una pelea contra un bot. */
    static final class Duelo {
        final long inicio;
        final UUID dueno;
        int golpesJugador, golpesBot;
        float danoJugador, danoBot;

        Duelo(long inicio, UUID dueno) {
            this.inicio = inicio;
            this.dueno = dueno;
        }
    }

    public static boolean esBot(Entity e) {
        return e instanceof Zombie && e.entityTags().contains(TAG);
    }

    public static Zombie crear(ServerLevel nivelMundo, Vec3 pos, float yaw, Estilo estilo, Nivel nivel, UUID dueno) {
        return crear(nivelMundo, pos, yaw, estilo, nivel, dueno, true, null);
    }

    /** {@code partida}: id de la partida si el bot es de una (no busca otros jugadores ni da estadísticas de duelo libre). */
    public static Zombie crear(ServerLevel nivelMundo, Vec3 pos, float yaw, Estilo estilo, Nivel nivel, UUID dueno, boolean escudo, String partida) {
        Zombie bot = new Zombie(nivelMundo);
        bot.snapTo(pos.x, pos.y, pos.z, yaw, 0);
        bot.addTag(TAG);
        bot.addTag(TAG_ESTILO + estilo.id());
        bot.addTag(TAG_NIVEL + nivel.numero());
        if (dueno != null) bot.addTag(TAG_DUENO + dueno);
        if (partida != null) bot.addTag(TAG_PARTIDA + partida);
        bot.setBaby(false);
        bot.setCanPickUpLoot(false);
        bot.setPersistenceRequired();
        bot.setCustomName(Component.literal("Bot " + estilo.nombre + " " + nivel.romano()).withStyle(color(nivel)));
        bot.setCustomNameVisible(true);
        equipar(nivelMundo, bot, estilo, nivel, escudo);
        atributos(bot, nivel);
        bot.setHealth(bot.getMaxHealth());
        instalarIA(bot);
        nivelMundo.addFreshEntity(bot);
        nivelMundo.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 1, pos.z, 15, 0.3, 0.6, 0.3, 0.02);
        if (partida == null) DUELOS.put(bot.getUUID(), new Duelo(nivelMundo.getGameTime(), dueno));
        return bot;
    }

    private static ChatFormatting color(Nivel n) {
        return switch (n.numero()) {
            case 1 -> ChatFormatting.GREEN;
            case 2 -> ChatFormatting.YELLOW;
            case 3 -> ChatFormatting.GOLD;
            default -> ChatFormatting.RED;
        };
    }

    private static void atributos(Zombie bot, Nivel nivel) {
        poner(bot, Attributes.MAX_HEALTH, 20);
        poner(bot, Attributes.MOVEMENT_SPEED, nivel.velocidad());
        // Base 1 como un jugador: el daño viene del arma.
        poner(bot, Attributes.ATTACK_DAMAGE, 1);
        poner(bot, Attributes.ATTACK_KNOCKBACK, nivel.empuje());
        poner(bot, Attributes.FOLLOW_RANGE, 48);
        poner(bot, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
        poner(bot, Attributes.KNOCKBACK_RESISTANCE, 0);
        poner(bot, Attributes.ARMOR, 0);
    }

    private static void poner(Zombie bot, Holder<net.minecraft.world.entity.ai.attributes.Attribute> atributo, double valor) {
        AttributeInstance a = bot.getAttribute(atributo);
        if (a != null) a.setBaseValue(valor);
    }

    /** Quita la IA de zombi y pone la de práctica. Se llama al crearlo y al cargar el mundo. */
    public static void instalarIA(Zombie bot) {
        Estilo estilo = Estilo.ESPADA;
        Nivel nivel = Nivel.de(2);
        for (String t : bot.entityTags()) {
            if (t.startsWith(TAG_ESTILO)) { Estilo e = Estilo.deId(t.substring(TAG_ESTILO.length())); if (e != null) estilo = e; }
            else if (t.startsWith(TAG_NIVEL)) {
                try { nivel = Nivel.de(Integer.parseInt(t.substring(TAG_NIVEL.length()))); } catch (NumberFormatException ignored) {}
            }
        }
        MobAccessor acc = (MobAccessor) bot;
        acc.diesirae$goalSelector().removeAllGoals(g -> true);
        acc.diesirae$targetSelector().removeAllGoals(g -> true);
        BotCombateGoal ia = new BotCombateGoal(bot, estilo, nivel);
        acc.diesirae$goalSelector().addGoal(0, new FloatGoal(bot));
        acc.diesirae$goalSelector().addGoal(1, ia);
        bot.setCanBreakDoors(false);
        IA.put(bot.getUUID(), ia);
    }

    public static String partida(Entity bot) {
        for (String t : bot.entityTags()) if (t.startsWith(TAG_PARTIDA)) return t.substring(TAG_PARTIDA.length());
        return null;
    }

    public static UUID dueno(Entity bot) {
        for (String t : bot.entityTags()) {
            if (t.startsWith(TAG_DUENO)) {
                try { return UUID.fromString(t.substring(TAG_DUENO.length())); } catch (IllegalArgumentException ignored) {}
            }
        }
        return null;
    }

    // ---------- Equipo ----------

    private static void equipar(ServerLevel s, Zombie bot, Estilo estilo, Nivel nivel, boolean escudo) {
        Item[][] piezas = {
            {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
            {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS},
            {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS},
        };
        EquipmentSlot[] huecos = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        int prot = switch (nivel.armadura()) { case 0 -> 0; case 1 -> 2; case 2 -> 3; default -> 4; };
        for (int i = 0; i < 4; i++) {
            ItemStack pieza = new ItemStack(piezas[nivel.armadura()][i]);
            encantar(s, pieza, Enchantments.PROTECTION, prot);
            bot.setItemSlot(huecos[i], pieza);
            bot.setDropChance(huecos[i], 0f);
        }
        bot.setItemSlot(EquipmentSlot.MAINHAND, arma(s, estilo, nivel));
        bot.setDropChance(EquipmentSlot.MAINHAND, 0f);
        if (nivel.escudo() && escudo) bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        bot.setDropChance(EquipmentSlot.OFFHAND, 0f);
    }

    static ItemStack arma(ServerLevel s, Estilo estilo, Nivel nivel) {
        boolean bueno = nivel.armadura() >= 2;
        ItemStack arma = switch (estilo) {
            case ESPADA -> new ItemStack(bueno ? Items.NETHERITE_SWORD : nivel.armadura() == 1 ? Items.DIAMOND_SWORD : Items.IRON_SWORD);
            case HACHA -> new ItemStack(bueno ? Items.NETHERITE_AXE : nivel.armadura() == 1 ? Items.DIAMOND_AXE : Items.IRON_AXE);
            case MAZO -> new ItemStack(Items.MACE);
        };
        if (estilo == Estilo.MAZO) encantar(s, arma, Enchantments.DENSITY, Math.min(5, nivel.numero() + 1));
        else encantar(s, arma, Enchantments.SHARPNESS, nivel.filo());
        return arma;
    }

    static void encantar(ServerLevel s, ItemStack item, ResourceKey<Enchantment> clave, int lvl) {
        if (lvl <= 0) return;
        s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(clave).ifPresent(h -> item.enchant(h, lvl));
    }

    // ---------- Quitar ----------

    public static List<Zombie> delDueno(ServerLevel s, UUID dueno) {
        List<Zombie> lista = new ArrayList<>();
        for (Entity e : s.getAllEntities()) {
            if (esBot(e) && (dueno == null || dueno.equals(dueno(e)))) lista.add((Zombie) e);
        }
        return lista;
    }

    public static int quitar(ServerLevel s, UUID dueno) {
        List<Zombie> lista = delDueno(s, dueno);
        for (Zombie z : lista) despawn(z);
        return lista.size();
    }

    static void despawn(Zombie z) {
        if (z.level() instanceof ServerLevel s)
            s.sendParticles(ParticleTypes.POOF, z.getX(), z.getY() + 1, z.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        IA.remove(z.getUUID());
        DUELOS.remove(z.getUUID());
        z.discard();
    }

    // ---------- Estadísticas ----------

    static void alRecibirDano(LivingEntity victima, Entity atacante, float dano) {
        if (esBot(victima) && atacante instanceof ServerPlayer) {
            Duelo d = DUELOS.get(victima.getUUID());
            if (d != null) { d.golpesJugador++; d.danoJugador += dano; }
        } else if (victima instanceof ServerPlayer && atacante != null && esBot(atacante)) {
            Duelo d = DUELOS.get(atacante.getUUID());
            if (d != null) { d.golpesBot++; d.danoBot += dano; }
        }
    }

    /** El jugador ganó: el bot desaparece y se muestran las estadísticas. */
    static void botDerrotado(Zombie bot, ServerPlayer jugador) {
        Duelo d = DUELOS.get(bot.getUUID());
        BotCombateGoal ia = IA.get(bot.getUUID());
        if (jugador != null && d != null) {
            float vida = jugador.getHealth() / 2f;
            jugador.sendSystemMessage(Component.literal("¡Ganaste! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .append(resumen(bot, d, jugador.level().getGameTime()))
                .append(Component.literal(String.format(" Te quedaron %.1f corazones.", vida)).withStyle(ChatFormatting.GRAY)));
            if (ia != null) jugador.sendSystemMessage(revancha(ia));
            jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        }
        despawn(bot);
    }

    /** El jugador perdió (no muere de verdad: se cura y no pierde nada). */
    static void jugadorDerrotado(ServerPlayer jugador, Zombie bot) {
        Duelo d = bot == null ? null : DUELOS.get(bot.getUUID());
        MutableComponent msg = Component.literal("Perdiste. ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        if (bot != null && d != null) {
            msg.append(resumen(bot, d, jugador.level().getGameTime()))
                .append(Component.literal(String.format(" Al bot le quedaban %.1f corazones.", bot.getHealth() / 2f)).withStyle(ChatFormatting.GRAY));
        }
        jugador.sendSystemMessage(msg);
        BotCombateGoal ia = bot == null ? null : IA.get(bot.getUUID());
        if (ia != null) jugador.sendSystemMessage(revancha(ia));
        jugador.level().playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 0.8f);
    }

    private static MutableComponent resumen(Zombie bot, Duelo d, long ahora) {
        long seg = Math.max(0, (ahora - d.inicio) / 20);
        return Component.literal(String.format("Contra %s: %d s. Golpes: tú %d (%.0f de daño), el bot %d (%.0f de daño).",
                bot.getCustomName() == null ? "el bot" : bot.getCustomName().getString(), seg,
                d.golpesJugador, d.danoJugador, d.golpesBot, d.danoBot))
            .withStyle(ChatFormatting.WHITE);
    }

    private static Component revancha(BotCombateGoal ia) {
        String cmd = "/practica duelo " + ia.estilo.id() + " " + ia.nivel.numero();
        MutableComponent texto = Component.literal("[Revancha]").withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(true)
            .withClickEvent(new ClickEvent.RunCommand(cmd)));
        if (ia.nivel.numero() < 4) {
            String sube = "/practica duelo " + ia.estilo.id() + " " + (ia.nivel.numero() + 1);
            texto.append(Component.literal("  ")).append(Component.literal("[Subir de nivel]")
                .withStyle(s -> s.withColor(ChatFormatting.RED).withBold(true).withClickEvent(new ClickEvent.RunCommand(sube))));
        }
        return texto;
    }
}
