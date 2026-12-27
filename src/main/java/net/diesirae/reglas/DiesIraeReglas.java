package net.diesirae.reglas;

import net.diesirae.reglas.clanes.ClanComandos;
import net.diesirae.reglas.clanes.Clanes;
import net.diesirae.reglas.config.ReglasConfig;
import net.diesirae.reglas.mixin.EntityAccessor;
import net.diesirae.reglas.pvp.PvpGlow;
import net.diesirae.reglas.reglas.CabezaAlMorir;
import net.diesirae.reglas.reglas.CombatLog;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.slf4j.LoggerFactory;

public class DiesIraeReglas implements ModInitializer {
    public static final String MOD_ID = "dies-irae-reglas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ReglasConfig config;

    public static ReglasConfig config() {
        return config;
    }

    public static void recargarConfig() {
        config = ReglasConfig.load();
    }

    @Override
    public void onInitialize() {
        config = ReglasConfig.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Reglas activas");
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
        CombatLog.register();
        Clanes.register();
        ClanComandos.register();
        PvpGlow.register();
        net.diesirae.reglas.clanes.Etiquetas.register();
        CabezaAlMorir.register();
        net.diesirae.reglas.reglas.CartelMuerte.register();
        net.diesirae.reglas.afk.Afk.register();
        net.diesirae.reglas.afk.AfkComandos.register();
        compartir();
    }

    /**
     * Para otros mods de Dies Irae (p. ej. dies-irae-afk) sin depender de este jar, con el ObjectShare de Fabric Loader:
     * dies-irae:en_combate (Predicate&lt;Entity&gt;, true si es un jugador con la marca de combate PvP) y
     * dies-irae:son_aliados (BiPredicate&lt;UUID, UUID&gt;, mismo jugador o mismo clan) y
     * dies-irae:clan_de (Function&lt;UUID, String[]&gt;, {id fijo, nombre} del clan o null).
     */
    private static void compartir() {
        var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
        share.put("dies-irae:en_combate", (java.util.function.Predicate<net.minecraft.world.entity.Entity>)
            e -> e instanceof net.minecraft.server.level.ServerPlayer p && CombatLog.estaEnCombate(p));
        share.put("dies-irae:son_aliados", (java.util.function.BiPredicate<java.util.UUID, java.util.UUID>) Clanes::sonAliados);
        share.put("dies-irae:clan_de", (java.util.function.Function<java.util.UUID, String[]>) u -> {
            var c = Clanes.clanDe(u);
            return c == null ? null : new String[]{c.id, c.nombre};
        });
    }

    /** Solo en CI: fuerza a aplicar todos los mixins para detectar errores y cierra el servidor. */
    private static void auditarYSalir(net.minecraft.server.MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            int id = EntityAccessor.diesirae$sharedFlags().id();
            boolean inyectado = java.util.Arrays.stream(
                    net.minecraft.server.network.ServerCommonPacketListenerImpl.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("brilloPvp"));
            if (!inyectado) throw new IllegalStateException("el mixin de paquetes no se aplico");
            boolean nombre = java.util.Arrays.stream(net.minecraft.world.entity.player.Player.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("etiquetaClan"));
            if (!nombre) throw new IllegalStateException("el mixin del nombre (etiqueta de clan) no se aplico");
            var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            if (!(share.get("dies-irae:en_combate") instanceof java.util.function.Predicate<?>)
                || !(share.get("dies-irae:son_aliados") instanceof java.util.function.BiPredicate<?, ?>))
                throw new IllegalStateException("ObjectShare en_combate / son_aliados");
            var nivel = server.overworld();
            if (!net.diesirae.reglas.afk.Afk.atraviesa(nivel.damageSources().outOfBorder())) throw new IllegalStateException("AFK: la tormenta deberia atravesar");
            if (!net.diesirae.reglas.afk.Afk.atraviesa(nivel.damageSources().genericKill())) throw new IllegalStateException("AFK: /kill deberia atravesar");
            if (net.diesirae.reglas.afk.Afk.atraviesa(nivel.damageSources().generic())) throw new IllegalStateException("AFK: el dano normal no deberia atravesar");
            if (net.diesirae.reglas.afk.Afk.atraviesa(nivel.damageSources().lava())) throw new IllegalStateException("AFK: la lava no deberia atravesar");
            if (!(share.get("dies-irae:afk") instanceof java.util.function.Predicate<?>)) throw new IllegalStateException("ObjectShare dies-irae:afk");
            if (net.diesirae.reglas.afk.Afk.sonAliados(java.util.UUID.randomUUID(), java.util.UUID.randomUUID()))
                throw new IllegalStateException("AFK: dos jugadores sin clan no deberian ser aliados");
            if (!net.diesirae.reglas.afk.AfkComandos.registrado)
                throw new IllegalStateException("no se registro /afk");
            net.diesirae.reglas.reglas.CartelMuerte.auditar();
            LOGGER.info("DIESIRAE_AUDIT OK (shared flags id {}, afk)", id);
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
