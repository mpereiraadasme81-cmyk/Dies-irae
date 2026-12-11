package net.diesirae.aldeanos;

import net.diesirae.aldeanos.config.AldeanosConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

public class DiesIraeAldeanos implements ModInitializer {
    public static final String MOD_ID = "dies-irae-aldeanos";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static AldeanosConfig config = new AldeanosConfig();

    public static AldeanosConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(CambiarTradeosPayload.TYPE, CambiarTradeosPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CambiarTradeosPayload.TYPE,
            (payload, context) -> CambiarTradeos.alPulsar(context.player()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CambiarTradeos.olvidar(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> config = AldeanosConfig.load());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: aplica los mixins, cambia los tradeos de un bibliotecario de prueba y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            ServerLevel nivel = server.overworld();
            // 26.4 movio las constantes de EntityType: se busca en el registro.
            var tipo = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace("villager"));
            if (!(tipo.create(nivel, EntitySpawnReason.COMMAND) instanceof Villager aldeano))
                throw new IllegalStateException("no se creo el aldeano");
            aldeano.setPos(0.5, 100, 0.5);
            aldeano.setVillagerData(aldeano.getVillagerData().withProfession(nivel.registryAccess(), VillagerProfession.LIBRARIAN));
            nivel.addFreshEntity(aldeano);

            String antes = resumen(aldeano.getOffers());
            if (aldeano.getOffers().isEmpty()) throw new IllegalStateException("el bibliotecario no tiene tradeos");
            if (CambiarTradeos.motivoParaNoCambiar(aldeano, config) != null)
                throw new IllegalStateException("deberia poder cambiar: " + CambiarTradeos.motivoParaNoCambiar(aldeano, config));

            boolean distinto = false;
            String despues = antes;
            for (int i = 0; i < 20 && !distinto; i++) {
                MerchantOffers nuevas = CambiarTradeos.regenerar(aldeano, nivel, false);
                if (nuevas.isEmpty()) throw new IllegalStateException("tradeos vacios al regenerar");
                despues = resumen(nuevas);
                distinto = !despues.equals(antes);
            }
            if (!distinto) throw new IllegalStateException("20 cambios y los tradeos no cambiaron: " + antes);
            LOGGER.info("Tradeos antes: {} | despues: {}", antes, despues);

            aldeano.getOffers().get(0).increaseUses();
            if (CambiarTradeos.motivoParaNoCambiar(aldeano, config) == null)
                throw new IllegalStateException("con un tradeo usado deberian estar fijos");

            aldeano.discard();
            LOGGER.info("DIESIRAE_AUDIT OK (aldeanos)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    private static String resumen(MerchantOffers ofertas) {
        StringBuilder sb = new StringBuilder();
        for (MerchantOffer o : ofertas) {
            sb.append(o.getCostA()).append(" -> ").append(o.getResult()).append(o.getResult().getComponentsPatch()).append("; ");
        }
        return sb.toString();
    }
}
