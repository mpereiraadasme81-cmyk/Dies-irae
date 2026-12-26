package net.diesirae.armas.explorador;

import net.diesirae.armas.DiesIraeArmas;
import net.diesirae.armas.config.ArmasConfig;
import net.diesirae.armas.gancho.ArmasRegistro;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Brujula del explorador: clic derecho abre la lista de estructuras de la dimension; al elegir una, la aguja apunta a la
 * mas cercana y, con la brujula en la mano, se ve la distancia. En el menu, clic derecho busca otra distinta de las que
 * esta brujula ya encontro.
 * El destino va en el componente lodestone_tracker (como la brujula de magnetita), asi la aguja la mueve el cliente.
 */
public class BrujulaExploradorItem extends Item {
    private static final String NOMBRE = "diesirae_estructura";
    private static final String PROFUNDA = "diesirae_estructura_profunda";
    private static final String ENCONTRADAS = "diesirae_encontradas";
    private static final int MAX_ENCONTRADAS = 64;
    /** A menos bloques que esto se considera que has llegado. */
    private static final int LLEGADA = 16;

    private static final Map<UUID, Busqueda> BUSQUEDAS = new HashMap<>();

    public BrujulaExploradorItem(Properties properties) {
        super(properties);
    }

    private static ArmasConfig.BrujulaExplorador cfg() {
        return DiesIraeArmas.config().brujulaExplorador;
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (jugador instanceof ServerPlayer sp) abrirMenu(sp, mano);
        return InteractionResult.SUCCESS;
    }

    /** "Brújula del explorador (Aldea)" cuando ya apunta a algo. */
    @Override
    public Component getName(ItemStack stack) {
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        String estructura = datos == null ? "" : datos.copyTag().getStringOr(NOMBRE, "");
        return estructura.isEmpty() ? super.getName(stack) : super.getName(stack).copy().append(" (" + estructura + ")");
    }

    // ---------------------------------------------------------------- elegir

    private static String motivoBloqueo(ServerPlayer p, ItemStack stack) {
        if (!cfg().activado) return "La brújula del explorador está desactivada";
        if (!ArmasRegistro.itemsCustomActivos()) return "Los objetos custom están desactivados en este episodio";
        if (BUSQUEDAS.containsKey(p.getUUID())) return "Ya estás buscando una estructura";
        if (!p.isCreative() && cfg().durabilidadPorUso > 0 && stack.getMaxDamage() - stack.getDamageValue() <= cfg().durabilidadPorUso)
            return "Está gastada: repárala con amatista en un yunque";
        return null;
    }

    private static void abrirMenu(ServerPlayer p, InteractionHand mano) {
        String error = motivoBloqueo(p, p.getItemInHand(mano));
        List<GrupoEstructura> grupos = error == null ? GrupoEstructura.disponibles(p.level()) : List.of();
        if (error == null && grupos.isEmpty()) error = "Aquí no hay estructuras que buscar";
        if (error != null) {
            aviso(p, error, ChatFormatting.RED);
            return;
        }
        p.openMenu(new SimpleMenuProvider((id, inv, j) -> new ListaEstructurasMenu(id, inv, p, mano, grupos),
            Component.literal("¿Qué quieres buscar?")));
    }

    static void empezar(ServerPlayer p, InteractionHand mano, GrupoEstructura grupo, boolean otra) {
        ItemStack stack = p.getItemInHand(mano);
        if (!stack.is(ArmasRegistro.BRUJULA_EXPLORADOR) || p.getCooldowns().isOnCooldown(stack)) return;
        String error = motivoBloqueo(p, stack);
        if (error != null) {
            aviso(p, error, ChatFormatting.RED);
            return;
        }
        Set<Long> excluidas = new HashSet<>();
        if (otra) for (long c : encontradas(stack)) excluidas.add(c);
        BUSQUEDAS.put(p.getUUID(), new Busqueda(grupo, p.level(), p.blockPosition(), cfg().radioMaximo, excluidas));
        sonido(p, SoundEvents.SPYGLASS_USE, 0.8f);
    }

    // ---------------------------------------------------------------- buscar

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BrujulaExploradorItem::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> BUSQUEDAS.remove(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> BUSQUEDAS.clear());
    }

    private static void tick(MinecraftServer server) {
        if (BUSQUEDAS.isEmpty()) return;
        // El tiempo por tick se reparte entre todos los que estan buscando.
        long turno = Math.max(100_000L, (long) (cfg().milisegundosPorTick * 1_000_000) / BUSQUEDAS.size());
        for (UUID id : List.copyOf(BUSQUEDAS.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            Busqueda b = BUSQUEDAS.get(id);
            ItemStack stack = p == null ? ItemStack.EMPTY : enMano(p);
            if (stack.isEmpty() || p.level() != b.nivel) {
                BUSQUEDAS.remove(id);
                if (p != null) aviso(p, "Búsqueda cortada: " + (stack.isEmpty() ? "soltaste la brújula" : "cambiaste de dimensión"), ChatFormatting.RED);
                continue;
            }
            boolean fin = b.avanzar(System.nanoTime() + turno) || ++b.ticks >= cfg().segundosMaximos * 20;
            if (fin) {
                BUSQUEDAS.remove(id);
                terminar(p, stack, b);
            } else if (b.ticks % 5 == 0) {
                aviso(p, "Buscando: " + b.grupo.nombre() + "... " + b.distanciaMirada() + " m", ChatFormatting.AQUA);
            }
        }
    }

    private static void terminar(ServerPlayer p, ItemStack stack, Busqueda b) {
        Busqueda.Hallazgo h = b.resultado();
        if (h == null) {
            aviso(p, "No hay ninguna a menos de " + (int) cfg().radioMaximo + " bloques: " + b.grupo.nombre(), ChatFormatting.RED);
            sonido(p, SoundEvents.SPYGLASS_STOP_USING, 0.7f);
            // No gasta nada, pero una espera corta evita repetir la busqueda larga sin parar.
            enfriar(p, stack, Math.min(cfg().segundosCooldown, 10));
            return;
        }
        stack.set(DataComponents.LODESTONE_TRACKER,
            new LodestoneTracker(Optional.of(GlobalPos.of(b.nivel.dimension(), h.pos())), false));
        long[] antes = encontradas(stack);
        long chunk = h.chunk().pack();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString(NOMBRE, b.grupo.nombre());
            tag.putBoolean(PROFUNDA, b.grupo.profunda());
            if (Arrays.stream(antes).noneMatch(c -> c == chunk)) {
                long[] nuevas = Arrays.copyOfRange(antes, Math.max(0, antes.length + 1 - MAX_ENCONTRADAS), antes.length + 1);
                nuevas[nuevas.length - 1] = chunk;
                tag.putLongArray(ENCONTRADAS, nuevas);
            }
        });
        aviso(p, texto(p, b.grupo.nombre(), b.grupo.profunda(), h.pos()), ChatFormatting.GREEN);
        sonido(p, SoundEvents.LODESTONE_COMPASS_LOCK, 1f);
        if (cfg().durabilidadPorUso > 0) stack.hurtAndBreak(cfg().durabilidadPorUso, p,
            p.getMainHandItem() == stack ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        enfriar(p, stack, cfg().segundosCooldown);
    }

    // ---------------------------------------------------------------- seguir la aguja

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel nivel, Entity dueno, EquipmentSlot hueco) {
        if (hueco != EquipmentSlot.MAINHAND && hueco != EquipmentSlot.OFFHAND) return;
        if (!(dueno instanceof ServerPlayer p) || p.tickCount % 10 != 0 || BUSQUEDAS.containsKey(p.getUUID())) return;
        LodestoneTracker destino = stack.get(DataComponents.LODESTONE_TRACKER);
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        if (destino == null || destino.target().isEmpty() || datos == null) return;
        CompoundTag tag = datos.copyTag();
        String nombre = tag.getStringOr(NOMBRE, "Estructura");
        GlobalPos pos = destino.target().get();
        if (pos.dimension() != nivel.dimension()) aviso(p, nombre + " · está en otra dimensión", ChatFormatting.GRAY);
        else aviso(p, texto(p, nombre, tag.getBooleanOr(PROFUNDA, false), pos.pos()), ChatFormatting.AQUA);
    }

    /** "Ciudad antigua · 812 m · 90 m más abajo". La altura solo se dice en las que estan bajo tierra o en el Nether. */
    private static String texto(ServerPlayer p, String nombre, boolean profunda, BlockPos pos) {
        int d = (int) Math.round(Math.hypot(pos.getX() + 0.5 - p.getX(), pos.getZ() + 0.5 - p.getZ()));
        String s = nombre + " · " + (d < LLEGADA ? "estás en el sitio" : d + " m");
        int dy = pos.getY() - p.getBlockY();
        if (profunda && Math.abs(dy) >= 8) s += " · " + Math.abs(dy) + " m más " + (dy < 0 ? "abajo" : "arriba");
        return s;
    }

    // ---------------------------------------------------------------- utilidades

    private static ItemStack enMano(ServerPlayer p) {
        for (InteractionHand m : InteractionHand.values())
            if (p.getItemInHand(m).is(ArmasRegistro.BRUJULA_EXPLORADOR)) return p.getItemInHand(m);
        return ItemStack.EMPTY;
    }

    private static long[] encontradas(ItemStack stack) {
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        return datos == null ? new long[0] : datos.copyTag().getLongArray(ENCONTRADAS).orElse(new long[0]);
    }

    private static void enfriar(ServerPlayer p, ItemStack stack, double segundos) {
        int ticks = (int) Math.round(segundos * 20);
        if (ticks > 0 && !p.isCreative() && !stack.isEmpty()) p.getCooldowns().addCooldown(stack, ticks);
    }

    private static void sonido(ServerPlayer p, SoundEvent s, float tono) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, 0.8f, tono);
    }

    private static void aviso(ServerPlayer p, String texto, ChatFormatting color) {
        p.sendOverlayMessage(Component.literal("✦ " + texto).withStyle(color));
    }
}
