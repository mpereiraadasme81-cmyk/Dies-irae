package net.diesirae.raideos;

import net.diesirae.raideos.registro.Autor;
import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.Registro;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.UUID;

/**
 * Nucleo de base. Al ponerlo protege la zona. Clic derecho: info y, si no estas autorizado, te autorizas
 * (como el armario de Rust: quien llega al nucleo se queda con la base). Agachado + clic: deja solo tu autorizacion.
 */
public class NucleoBlock extends Block {
    public NucleoBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (ctx.getPlayer() instanceof ServerPlayer jugador) {
            String motivo = Nucleos.motivoNoPoner(jugador, ctx.getClickedPos());
            if (motivo != null) {
                jugador.sendOverlayMessage(Component.literal(motivo).withStyle(ChatFormatting.RED));
                return null;
            }
        }
        return super.getStateForPlacement(ctx);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer jugador && Nucleos.exacto(level, pos) == null) {
            Nucleos.Nucleo nuevo = Nucleos.crear(jugador, pos);
            Registro.enBase(Entrada.Tipo.NUCLEO_PUESTO, nuevo, level, pos, Autor.de(jugador), null);
            int r = DiesIraeRaideos.config().radioNucleo;
            jugador.sendSystemMessage(Component.literal("Base protegida: " + r + " bloques alrededor del núcleo. Tu clan también puede construir aquí.")
                .withStyle(ChatFormatting.GREEN));
            level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1f, 1.2f);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player jugador, BlockHitResult hit) {
        if (!(level instanceof ServerLevel sl) || !(jugador instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        Nucleos.Nucleo n = Nucleos.exacto(level, pos);
        if (n == null) {
            // Nucleo sin registrar (por ejemplo puesto con comandos): lo reclama quien lo toca.
            n = Nucleos.crear(sp, pos);
        }
        UUID yo = sp.getUUID();
        if (jugador.isShiftKeyDown() && n.autorizado(yo)) {
            n.autorizados.clear();
            if (!yo.equals(n.dueno)) n.autorizados.add(yo);
            Nucleos.guardar();
            Registro.enBase(Entrada.Tipo.AUTORIZACIONES_BORRADAS, n, level, pos, Autor.de(sp), null);
            sp.sendSystemMessage(Component.literal("Autorizaciones borradas: quedan el dueño, su clan y tú.").withStyle(ChatFormatting.YELLOW));
            return InteractionResult.SUCCESS;
        }
        if (!n.autorizado(yo)) {
            n.autorizados.add(yo);
            Nucleos.guardar();
            Registro.enBase(Entrada.Tipo.AUTORIZADO, n, level, pos, Autor.de(sp), null);
            sp.sendSystemMessage(Component.literal("Te autorizaste en el núcleo de " + n.nombreDueno + ": ahora puedes construir aquí.")
                .withStyle(ChatFormatting.GOLD));
            VidaBloques.avisarBase(sl.getServer(), n, Component.literal("⚠ " + sp.getName().getString() + " se autorizó en el núcleo de tu base.")
                .withStyle(ChatFormatting.RED));
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1f, 0.8f);
            return InteractionResult.SUCCESS;
        }
        StringBuilder nombres = new StringBuilder();
        for (UUID u : n.autorizados) {
            ServerPlayer p = sl.getServer().getPlayerList().getPlayer(u);
            if (nombres.length() > 0) nombres.append(", ");
            nombres.append(p != null ? p.getName().getString() : u.toString().substring(0, 8));
        }
        int r = DiesIraeRaideos.config().radioNucleo;
        sp.sendSystemMessage(Component.literal("── Núcleo de " + n.nombreDueno + " ──").withStyle(ChatFormatting.GOLD));
        sp.sendSystemMessage(Component.literal("Protege " + r + " bloques alrededor. Vida: ").withStyle(ChatFormatting.GRAY)
            .append(VidaBloques.descripcion(sl, pos, state)));
        sp.sendSystemMessage(Component.literal("Autorizados extra: " + (nombres.length() == 0 ? "nadie" : nombres) + " (más el clan del dueño)")
            .withStyle(ChatFormatting.GRAY));
        sp.sendSystemMessage(Component.literal("Agáchate y haz clic para borrar las autorizaciones extra. ").withStyle(ChatFormatting.DARK_GRAY)
            .append(net.diesirae.raideos.registro.RegistroEventos.boton()));
        return InteractionResult.SUCCESS;
    }
}
