package net.diesirae.raideos;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Mando de C4 (detonador remoto de ARK): clic derecho detona todos tus C4 a su alcance. */
public class MandoItem extends Item {
    public MandoItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player jugador, InteractionHand mano) {
        if (!(level instanceof ServerLevel sl) || !(jugador instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        ItemStack stack = jugador.getItemInHand(mano);
        level.playSound(null, jugador.getX(), jugador.getY(), jugador.getZ(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.PLAYERS, 1f, 1.6f);
        jugador.getCooldowns().addCooldown(stack, 20);
        if (!Explosivos.puedeUsar(sp)) return InteractionResult.FAIL;
        int n = Explosivos.detonar(sl, sp.getUUID(), jugador.position());
        if (n == 0) {
            int lejos = Explosivos.c4Armados(sp.getUUID());
            sp.sendOverlayMessage(Component.literal(lejos > 0 ? "Tus C4 están fuera del alcance del mando (" + (int) DiesIraeRaideos.config().alcanceMando + " bloques)."
                : "No tienes C4 colocados.").withStyle(ChatFormatting.YELLOW));
            return InteractionResult.SUCCESS;
        }
        sp.sendOverlayMessage(Component.literal("💥 Detonando " + n + " C4...").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        return InteractionResult.SUCCESS;
    }
}
