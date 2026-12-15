package net.diesirae.armas.estandarte;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Estandarte del heroe: arma de apoyo a dos manos.
 *  - Mientras lo llevas en la mano principal la otra mano tiene que ir vacia (lo que haya se guarda en el inventario).
 *    No se puede llevar en la mano secundaria.
 *  - Manten clic derecho para alzarlo; al terminar, tus aliados (tu clan, del mod de reglas) que esten cerca
 *    reciben los buffos de la config. Despues tiene cooldown.
 */
public class EstandarteItem extends Item {
    public EstandarteItem(Properties properties) {
        super(properties);
    }

    private static ArmasConfig.Estandarte cfg() {
        return DiesIraeArmas.config().estandarte;
    }

    public static boolean activo() {
        return cfg().activado && ArmasRegistro.itemsCustomActivos();
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (mano != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
        if (!level.isClientSide() && !activo()) return InteractionResult.FAIL;
        jugador.startUsingItem(mano);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entidad) {
        return Math.max(1, (int) Math.round(cfg().segundosAlzar * 20));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        // Sin animacion de brazo: el estandarte 3D se queda en alto, como al llevarlo.
        return ItemUseAnimation.NONE;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entidad) {
        if (level instanceof ServerLevel nivel && entidad instanceof ServerPlayer portador && activo()) {
            alzar(nivel, portador, stack);
        }
        return stack;
    }

    private static void alzar(ServerLevel nivel, ServerPlayer portador, ItemStack stack) {
        ArmasConfig.Estandarte c = cfg();
        List<MobEffectInstance> efectos = efectos(c);
        double r2 = c.radio * c.radio;
        int afectados = 0;
        for (ServerPlayer p : nivel.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            if (p.distanceToSqr(portador) > r2) continue;
            boolean esPortador = p == portador;
            if (esPortador ? !c.incluirPortador : !sonAliados(portador.getUUID(), p.getUUID())) continue;
            for (MobEffectInstance e : efectos) p.addEffect(new MobEffectInstance(e), portador);
            nivel.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY(1.0), p.getZ(), 12, 0.4, 0.6, 0.4, 0.0);
            if (!esPortador) {
                afectados++;
                p.sendSystemMessage(Component.literal("⚑ " + portador.getName().getString() + " alzó el Estandarte del héroe")
                    .withStyle(ChatFormatting.GOLD), true);
            }
        }
        // Anillo de particulas que marca el area.
        int puntos = Math.max(24, (int) (c.radio * 6));
        for (int i = 0; i < puntos; i++) {
            double a = 2 * Math.PI * i / puntos;
            nivel.sendParticles(ParticleTypes.END_ROD, portador.getX() + Math.cos(a) * c.radio, portador.getY() + 0.2,
                portador.getZ() + Math.sin(a) * c.radio, 1, 0, 0.05, 0, 0.0);
        }
        nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, portador.getX(), portador.getY(2.2), portador.getZ(), 40, 0.3, 0.6, 0.3, 0.3);
        tocarDiesIrae(nivel, portador);
        portador.sendSystemMessage(Component.literal("⚑ Estandarte alzado: " + afectados + (afectados == 1 ? " aliado" : " aliados"))
            .withStyle(ChatFormatting.GOLD), true);
        if (c.durabilidadPorUso > 0) stack.hurtAndBreak(c.durabilidadPorUso, portador, EquipmentSlot.MAINHAND);
        int ticks = (int) Math.round(c.segundosCooldown * 20);
        if (ticks > 0) portador.getCooldowns().addCooldown(stack, ticks);
    }

    private static List<MobEffectInstance> efectos(ArmasConfig.Estandarte c) {
        List<MobEffectInstance> lista = new ArrayList<>();
        if (c.efectos == null) return lista;
        for (ArmasConfig.Estandarte.Efecto e : c.efectos) {
            if (e == null || e.id == null) continue;
            Identifier id = Identifier.tryParse(e.id);
            if (id == null) continue;
            Holder<MobEffect> efecto = BuiltInRegistries.MOB_EFFECT.get(id).orElse(null);
            if (efecto == null) {
                DiesIraeArmas.LOGGER.warn("Estandarte: efecto desconocido {}", e.id);
                continue;
            }
            lista.add(new MobEffectInstance(efecto, (int) Math.round(e.segundos * 20), Math.max(0, e.nivel - 1), false, true, true));
        }
        return lista;
    }

    /** Clanes del mod de reglas (ObjectShare). Sin ese mod nadie es aliado de nadie. */
    @SuppressWarnings("unchecked")
    private static boolean sonAliados(UUID a, UUID b) {
        Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:son_aliados");
        return o instanceof BiPredicate<?, ?> p && ((BiPredicate<UUID, UUID>) p).test(a, b);
    }

    // ---------------------------------------------------------------- cuerno: Dies irae

    /** Una nota: cuando empieza (en medias silabas), semitonos respecto a Fa# (tono 1.0 del bloque musical) y si es la voz grave. */
    private record Nota(int medios, int semitonos, boolean grave) {}

    private static final int LA_GRAVE = -9, DO = -6, RE = -4, MI = -2, FA = -1, SOL = 1;

    /**
     * Las dos primeras lineas del canto gregoriano Dies irae (Cantus Database, chant 1002980), las mismas que suenan
     * con el cartel de muerte del mod de reglas, pero tocadas con la trompeta del bloque musical (cuerno) y un bajo
     * dos octavas abajo. "Di-es i-rae, di-es il-la / Sol-vet sae-clum in fa-vil-la"
     */
    private static final int[][][] LINEAS = {
        {{FA}, {MI}, {FA}, {RE}, {MI}, {DO}, {RE}, {RE}},
        {{FA}, {FA, SOL}, {FA, MI}, {RE, DO}, {MI}, {FA}, {MI}, {RE}},
    };

    static final List<Nota> MELODIA = melodia();

    /** Para la auditoria de CI: notas de la voz aguda. */
    public static long notasMelodia() {
        return MELODIA.stream().filter(n -> !n.grave()).count();
    }

    private static List<Nota> melodia() {
        List<Nota> n = new ArrayList<>();
        int t = 0;
        for (int[][] linea : LINEAS) {
            for (int[] silaba : linea) {
                n.add(new Nota(t, silaba[0], true));
                for (int k = 0; k < silaba.length; k++) n.add(new Nota(t + (silaba.length == 1 ? 0 : k), silaba[k], false));
                t += 2;
            }
            t += 4; // la ultima nota de cada linea se sostiene
        }
        return List.copyOf(n);
    }

    private record Pendiente(long tick, Nota nota, ServerPlayer portador) {}

    private static final List<Pendiente> COLA = new ArrayList<>();
    private static long tickActual;

    private static void tocarDiesIrae(ServerLevel nivel, ServerPlayer portador) {
        ArmasConfig.Estandarte c = cfg();
        if (!c.musica) return;
        COLA.removeIf(p -> p.portador() == portador);
        int paso = Math.max(2, c.ticksPorSilaba);
        for (Nota n : MELODIA) COLA.add(new Pendiente(tickActual + (long) n.medios() * paso / 2, n, portador));
        sonarPendientes();
    }

    private static void sonarPendientes() {
        if (COLA.isEmpty()) return;
        float volumen = (float) cfg().volumen;
        var it = COLA.iterator();
        while (it.hasNext()) {
            Pendiente p = it.next();
            if (p.tick() > tickActual) continue;
            it.remove();
            ServerPlayer portador = p.portador();
            if (portador.isRemoved()) continue;
            float tono = (float) Math.pow(2, p.nota().semitonos() / 12.0);
            portador.level().playSound(null, portador.getX(), portador.getEyeY(), portador.getZ(),
                (p.nota().grave() ? SoundEvents.NOTE_BLOCK_BASS : SoundEvents.NOTE_BLOCK_TRUMPET).value(),
                SoundSource.PLAYERS, p.nota().grave() ? volumen * 0.8f : volumen, tono);
        }
    }

    // ---------------------------------------------------------------- dos manos

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(EstandarteItem::tick);
    }

    /** Dibujo del estandarte 3D (sobre fondo rojo): borde dorado y una flor dorada en el centro. */
    private static BannerPatternLayers dibujo(MinecraftServer server) {
        HolderGetter<BannerPattern> patrones = server.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        return new BannerPatternLayers.Builder()
            .addIfRegistered(patrones, BannerPatterns.BORDER, DyeColor.YELLOW)
            .addIfRegistered(patrones, BannerPatterns.FLOWER, DyeColor.YELLOW)
            .build();
    }

    private static void tick(MinecraftServer server) {
        tickActual++;
        sonarPendientes();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            ItemStack principal = p.getMainHandItem();
            if (principal.is(ArmasRegistro.ESTANDARTE) && !principal.has(DataComponents.BANNER_PATTERNS)) {
                principal.set(DataComponents.BANNER_PATTERNS, dibujo(server));
            }
            if (!cfg().dosManos) continue;
            ItemStack secundaria = p.getOffhandItem();
            if (secundaria.isEmpty()) continue;
            boolean estandarteEnSecundaria = secundaria.is(ArmasRegistro.ESTANDARTE);
            if (!estandarteEnSecundaria && !p.getMainHandItem().is(ArmasRegistro.ESTANDARTE)) continue;
            // Saca lo de la mano secundaria al inventario (o al suelo si no cabe).
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            p.getInventory().add(secundaria);
            if (!secundaria.isEmpty()) p.spawnAtLocation(p.level(), secundaria);
            p.sendSystemMessage(Component.literal(estandarteEnSecundaria
                    ? "El Estandarte del héroe se lleva en la mano principal"
                    : "El Estandarte del héroe ocupa las dos manos")
                .withStyle(ChatFormatting.YELLOW), true);
        }
    }
}
