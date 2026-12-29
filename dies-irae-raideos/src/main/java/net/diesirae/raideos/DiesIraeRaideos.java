package net.diesirae.raideos;

import net.diesirae.raideos.registro.Autor;
import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.Registro;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.BooleanSupplier;

/**
 * Sistema de raideos inspirado en Rust y ARK: nucleos de base que protegen la zona, bloques con vida por tier,
 * explosivos de raideo (C4, polvora, cohete), alarma al clan y proteccion offline.
 */
public class DiesIraeRaideos implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("dies-irae-raideos");
    private static RaideosConfig config = new RaideosConfig();

    public static RaideosConfig config() {
        return config;
    }

    /** Llamado por el menu /diesirae al guardar. */
    public static void recargar() {
        config = RaideosConfig.load();
    }

    /** PvP activo segun el mod de episodios (sin ese mod, siempre). */
    public static boolean pvpActivo() {
        Object v = FabricLoader.getInstance().getObjectShare().get("dies-irae:pvp_activo");
        return !(v instanceof BooleanSupplier s) || s.getAsBoolean();
    }

    static void avisar(Player jugador, String texto) {
        if (jugador instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.literal(texto).withStyle(ChatFormatting.RED));
    }

    @Override
    public void onInitialize() {
        config = RaideosConfig.load();
        RaideosRegistro.register();
        net.diesirae.raideos.registro.RegistroEventos.register();
        RaideosComandos.register();

        ServerLifecycleEvents.SERVER_STARTING.register(s -> config = RaideosConfig.load());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Nucleos.cargar(server);
            if (System.getenv("DIESIRAE_AUDIT") != null) Auditoria.empezar();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            Explosivos.limpiar();
            VidaBloques.limpiar();
            Nucleos.parar();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Explosivos.tick(server);
            Auditoria.tick(server);
            int t = server.getTickCount();
            if (t % 20 == 0) Nucleos.tickSegundo(server);
            if (t % 100 == 0) VidaBloques.tick(server);
        });

        // Romper a mano dentro de una base ajena: no. Hay que usar explosivos.
        PlayerBlockBreakEvents.BEFORE.register((level, jugador, pos, state, be) -> {
            if (level.isClientSide() || Nucleos.puede(jugador, pos)) return true;
            if (jugador instanceof ServerPlayer sp)
                sp.sendOverlayMessage(Component.literal("Base protegida · ").withStyle(ChatFormatting.RED)
                    .append(VidaBloques.descripcion((ServerLevel) level, pos, state)));
            return false;
        });
        PlayerBlockBreakEvents.AFTER.register((level, jugador, pos, state, be) -> {
            if (!level.isClientSide() && state.is(RaideosRegistro.NUCLEO)) {
                Nucleos.Nucleo n = Nucleos.exacto(level, pos);
                if (n != null) {
                    Nucleos.quitar(n);
                    Registro.enBase(Entrada.Tipo.NUCLEO_QUITADO, n, level, pos, Autor.de((ServerPlayer) jugador), null);
                    jugador.sendSystemMessage(Component.literal("Quitaste el núcleo: la base ya no está protegida.").withStyle(ChatFormatting.YELLOW));
                }
            }
        });

        // Al golpear un bloque de una base ajena se ve cuanta vida tiene.
        AttackBlockCallback.EVENT.register((jugador, level, mano, pos, cara) -> {
            if (level instanceof ServerLevel sl && jugador instanceof ServerPlayer sp && !Nucleos.puede(jugador, pos))
                sp.sendOverlayMessage(Component.literal("Base protegida · ").withStyle(ChatFormatting.RED)
                    .append(VidaBloques.descripcion(sl, pos, level.getBlockState(pos))));
            return InteractionResult.PASS;
        });

        // Puertas cerradas para los de fuera; nada de fuego dentro de bases ajenas.
        UseBlockCallback.EVENT.register((jugador, level, mano, hit) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            Nucleos.Nucleo n = Nucleos.en(level, pos);
            if (n == null || Nucleos.puede(jugador, n)) return InteractionResult.PASS;
            Block b = level.getBlockState(pos).getBlock();
            if (config.protegerPuertas && (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock
                || b instanceof ButtonBlock || b instanceof LeverBlock)) {
                avisar(jugador, "Está cerrado: es de la base de " + n.nombreDueno + ".");
                return InteractionResult.FAIL;
            }
            Item item = jugador.getItemInHand(mano).getItem();
            if (item instanceof FlintAndSteelItem || item instanceof FireChargeItem) {
                avisar(jugador, "No puedes prender fuego en una base ajena.");
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // Cubos (lava, agua) dentro o apuntando a una base ajena: no.
        UseItemCallback.EVENT.register((jugador, level, mano) -> {
            if (level.isClientSide() || !(jugador.getItemInHand(mano).getItem() instanceof BucketItem)) return InteractionResult.PASS;
            boolean bloqueado = !Nucleos.puede(jugador, jugador.blockPosition());
            HitResult hit = jugador.pick(jugador.blockInteractionRange(), 0f, true);
            if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK)
                bloqueado |= !Nucleos.puede(jugador, bh.getBlockPos()) || !Nucleos.puede(jugador, bh.getBlockPos().relative(bh.getDirection()));
            if (!bloqueado) return InteractionResult.PASS;
            avisar(jugador, "No puedes usar cubos en una base ajena.");
            return InteractionResult.FAIL;
        });

        LOGGER.info("Dies Irae - Raideos cargado");
    }
}
