package net.diesirae.aldeanos;

import net.diesirae.aldeanos.config.AldeanosConfig;
import net.diesirae.aldeanos.mixin.AbstractVillagerAccessor;
import net.diesirae.aldeanos.mixin.MerchantMenuAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Regenera los tradeos de un aldeano sin tener que romper y volver a poner su bloque de trabajo. */
public final class CambiarTradeos {
    private static final Map<UUID, Long> ULTIMO_CAMBIO = new HashMap<>();

    private CambiarTradeos() {}

    /** El jugador pulso el boton con la pantalla de comercio abierta. */
    public static void alPulsar(ServerPlayer jugador) {
        if (!(jugador.containerMenu instanceof MerchantMenu menu)) return;
        if (!(((MerchantMenuAccessor) menu).diesirae$getTrader() instanceof Villager aldeano)) {
            aviso(jugador, "Solo se pueden cambiar los tradeos de los aldeanos.");
            return;
        }
        if (aldeano.getTradingPlayer() != jugador || !aldeano.isAlive()) return;

        AldeanosConfig config = DiesIraeAldeanos.config();
        if (!config.activo) {
            aviso(jugador, "Cambiar tradeos esta desactivado en este servidor.");
            return;
        }
        String motivo = motivoParaNoCambiar(aldeano, config);
        if (motivo != null) {
            aviso(jugador, motivo);
            return;
        }

        ServerLevel nivel = (ServerLevel) aldeano.level();
        long ahora = nivel.getGameTime();
        Long ultimo = ULTIMO_CAMBIO.get(jugador.getUUID());
        if (ultimo != null && ahora - ultimo < config.esperaTicks) return;

        Item coste = objetoCoste(config);
        boolean paga = coste != null && !(config.creativoGratis && jugador.isCreative());
        if (paga && contar(jugador.getInventory(), coste) < config.costeCantidad) {
            aviso(jugador, "Necesitas " + config.costeCantidad + " x " + coste.getDefaultInstance().getHoverName().getString() + " para cambiar los tradeos.");
            return;
        }
        if (paga) quitar(jugador.getInventory(), coste, config.costeCantidad);
        ULTIMO_CAMBIO.put(jugador.getUUID(), ahora);

        MerchantOffers nuevas = regenerar(aldeano, nivel, !config.soloSinComerciar);

        // Refrescar la pantalla abierta: el resultado de las casillas de pago y la lista de tradeos.
        menu.slotsChanged(menu.getSlot(0).container);
        jugador.sendMerchantOffers(menu.containerId, nuevas, aldeano.getVillagerData().level(),
            aldeano.getVillagerXp(), aldeano.showProgressBar(), aldeano.canRestock());

        aldeano.playSound(SoundEvents.VILLAGER_YES, 1.0f, 1.0f);
        nivel.sendParticles(ParticleTypes.HAPPY_VILLAGER, aldeano.getX(), aldeano.getY() + 1.2, aldeano.getZ(),
            8, 0.4, 0.5, 0.4, 0.0);
    }

    /** null si se puede cambiar; si no, el mensaje para el jugador. */
    public static String motivoParaNoCambiar(Villager aldeano, AldeanosConfig config) {
        var profesion = aldeano.getVillagerData().profession();
        if (profesion.is(VillagerProfession.NONE) || profesion.is(VillagerProfession.NITWIT))
            return "Este aldeano no tiene profesion.";
        if (config.soloSinComerciar && yaComercio(aldeano))
            return "Alguien ya comercio con este aldeano: sus tradeos estan fijos.";
        return null;
    }

    /** Misma regla que vanilla para fijar la profesion: tiene experiencia o algun tradeo usado. */
    public static boolean yaComercio(Villager aldeano) {
        if (aldeano.getVillagerXp() > 0) return true;
        for (MerchantOffer oferta : aldeano.getOffers()) {
            if (oferta.getUses() > 0) return true;
        }
        return false;
    }

    /** Borra los tradeos y deja que el aldeano genere unos nuevos de nivel Novato. */
    public static MerchantOffers regenerar(Villager aldeano, ServerLevel nivel, boolean reiniciarNivel) {
        if (reiniciarNivel) {
            aldeano.setVillagerXp(0);
            aldeano.setVillagerData(aldeano.getVillagerData().withLevel(1));
        }
        ((AbstractVillagerAccessor) aldeano).diesirae$setOffers(null);
        return aldeano.getOffers();
    }

    private static Item objetoCoste(AldeanosConfig config) {
        if (config.costeCantidad <= 0 || config.costeObjeto == null || config.costeObjeto.isBlank()) return null;
        Identifier id = Identifier.tryParse(config.costeObjeto);
        if (id == null) return null;
        return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    private static int contar(Inventory inv, Item item) {
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) total += s.getCount();
        }
        return total;
    }

    private static void quitar(Inventory inv, Item item, int cantidad) {
        for (int i = 0; i < inv.getContainerSize() && cantidad > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int n = Math.min(cantidad, s.getCount());
            s.shrink(n);
            cantidad -= n;
        }
        inv.setChanged();
    }

    private static void aviso(ServerPlayer jugador, String texto) {
        jugador.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.RED), true);
    }

    static void olvidar(UUID jugador) {
        ULTIMO_CAMBIO.remove(jugador);
    }
}
