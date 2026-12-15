package net.diesirae.encantamientos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.diesirae.encantamientos.efectos.Ancla;
import net.diesirae.encantamientos.efectos.Diluvio;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Riptide solo funciona si isInWaterOrRain(): aqui Diluvio lo permite en seco (con enfriamiento) y Ancla lo prohibe.
 * La comprobacion solo se evalua con tridentes con Riptide, asi que los lanzamientos normales no pasan por aqui.
 */
@Mixin(TridentItem.class)
public abstract class TridentItemMixin {
    @ModifyExpressionValue(method = "use",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private boolean diesirae$riptideAlEmpezar(boolean mojado, Level nivel, Player jugador, InteractionHand mano) {
        if (Ancla.bloqueaRiptide(jugador)) return false;
        return mojado || Diluvio.puedeEmpezar(jugador, jugador.getItemInHand(mano));
    }

    @ModifyExpressionValue(method = "releaseUsing",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private boolean diesirae$riptideAlSoltar(boolean mojado, ItemStack tridente, Level nivel, LivingEntity entidad, int restante) {
        if (Ancla.bloqueaRiptide(entidad)) return false;
        return mojado || (entidad instanceof Player jugador && Diluvio.usar(jugador, tridente));
    }
}
