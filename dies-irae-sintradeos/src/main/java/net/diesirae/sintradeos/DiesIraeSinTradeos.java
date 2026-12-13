package net.diesirae.sintradeos;

import net.diesirae.sintradeos.mixin.MerchantMenuAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Deshabilita el comercio con aldeanos.
 * 1) Al hacer clic derecho en un aldeano se cancela la interaccion (salvo con etiqueta o rienda en la mano).
 * 2) Red de seguridad: si por cualquier otra via se abre una pantalla de comercio con un aldeano, se cierra al tick.
 */
public class DiesIraeSinTradeos implements ModInitializer {
    public static final String MOD_ID = "dies-irae-sintradeos";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static SinTradeosConfig config = new SinTradeosConfig();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> config = SinTradeosConfig.load());
        UseEntityCallback.EVENT.register((jugador, nivel, mano, entidad, golpe) -> {
            if (!bloquea(entidad, jugador)) return InteractionResult.PASS;
            ItemStack enMano = jugador.getItemInHand(mano);
            // Poner nombre o atar con rienda sigue funcionando: eso no abre el comercio.
            if (enMano.is(Items.NAME_TAG) || enMano.is(Items.LEAD)) return InteractionResult.PASS;
            if (jugador instanceof ServerPlayer sp) avisar(sp);
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(DiesIraeSinTradeos::cerrarComerciosAbiertos);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** true si este jugador no puede comerciar con esta entidad. */
    public static boolean bloquea(Object comerciante, Player jugador) {
        if (!config.activo) return false;
        if (config.creativoPuedeComerciar && jugador != null && jugador.isCreative()) return false;
        if (comerciante instanceof Villager) return true;
        return config.bloquearComercianteErrante && comerciante instanceof AbstractVillager;
    }

    private static void avisar(ServerPlayer p) {
        if (config.mensaje != null && !config.mensaje.isBlank())
            p.sendSystemMessage(Component.literal(config.mensaje).withStyle(ChatFormatting.RED), true);
    }

    private static void cerrarComerciosAbiertos(MinecraftServer server) {
        if (!config.activo) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof MerchantMenu menu
                && bloquea(((MerchantMenuAccessor) menu).diesirae$getTrader(), p)) {
                p.closeContainer();
                avisar(p);
            }
        }
    }

    /** Solo en CI: aplica los mixins, comprueba que un aldeano queda bloqueado y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            ServerLevel nivel = server.overworld();
            Entity aldeano = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("villager"))
                .create(nivel, EntitySpawnReason.COMMAND);
            Entity errante = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("wandering_trader"))
                .create(nivel, EntitySpawnReason.COMMAND);
            if (!(aldeano instanceof Villager)) throw new IllegalStateException("no se creo el aldeano");
            if (!(errante instanceof AbstractVillager)) throw new IllegalStateException("no se creo el comerciante errante");
            if (!bloquea(aldeano, null)) throw new IllegalStateException("el aldeano deberia estar bloqueado");
            if (bloquea(errante, null)) throw new IllegalStateException("el comerciante errante no deberia estar bloqueado por defecto");
            config.bloquearComercianteErrante = true;
            if (!bloquea(errante, null)) throw new IllegalStateException("con la opcion activa el errante deberia estar bloqueado");
            LOGGER.info("DIESIRAE_AUDIT OK (sintradeos)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
