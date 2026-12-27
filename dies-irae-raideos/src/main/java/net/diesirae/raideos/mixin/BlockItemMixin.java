package net.diesirae.raideos.mixin;

import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.RaideosRegistro;
import net.diesirae.raideos.registro.RegistroEventos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nadie de fuera puede poner bloques dentro de una base. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void diesirae$proteccionBase(BlockPlaceContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (!(ctx.getPlayer() instanceof ServerPlayer jugador)) return;
        Nucleos.Nucleo n = Nucleos.en(ctx.getLevel(), ctx.getClickedPos());
        if (n == null || Nucleos.puede(jugador, n)) return;
        jugador.sendOverlayMessage(Component.literal("No puedes construir en la base de " + n.nombreDueno + ".")
            .withStyle(net.minecraft.ChatFormatting.RED));
        cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void diesirae$registroPuesto(BlockPlaceContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (!(ctx.getPlayer() instanceof ServerPlayer jugador) || !cir.getReturnValue().consumesAction()) return;
        Block bloque = ((BlockItem) (Object) this).getBlock();
        if (bloque != RaideosRegistro.NUCLEO) RegistroEventos.puesto(jugador, ctx.getClickedPos(), bloque.getDescriptionId());
    }
}
