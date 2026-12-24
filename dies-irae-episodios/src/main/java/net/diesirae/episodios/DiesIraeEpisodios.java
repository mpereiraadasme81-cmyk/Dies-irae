package net.diesirae.episodios;

import net.diesirae.episodios.config.EpisodiosConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.Arrays;

public class DiesIraeEpisodios implements ModInitializer {
    public static final String MOD_ID = "dies-irae-episodios";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static EpisodiosConfig config;

    public static EpisodiosConfig config() {
        return config;
    }

    static void recargarConfig() {
        config = EpisodiosConfig.load();
    }

    @Override
    public void onInitialize() {
        config = EpisodiosConfig.load();
        Episodios.register();
        Reglas.register();
        EpisodioComandos.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Solo en CI: aplica los mixins, prueba el ciclo de episodios y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            MixinEnvironment.getCurrentEnvironment().audit();
            for (Class<?> c : new Class<?>[] {net.minecraft.world.level.block.NetherPortalBlock.class,
                    net.minecraft.world.level.block.EndPortalBlock.class}) {
                if (Arrays.stream(c.getDeclaredMethods()).noneMatch(m -> m.getName().contains("episodio")))
                    throw new IllegalStateException("no se aplico el mixin de " + c.getSimpleName());
            }
            if (EpisodiosConfig.parsearDuracion("1d12h") != 129_600_000L) throw new IllegalStateException("duracion");
            if (EpisodiosConfig.parsearDuracion("2h") != 7_200_000L) throw new IllegalStateException("duracion 2h");
            Episodios.iniciar();
            if (Episodios.pvp() || Episodios.endAbierto() || !Episodios.netherAbierto() || Episodios.itemsCustom())
                throw new IllegalStateException("reglas del episodio 1");
            Episodios.fijarRestante(0);
            Episodios.siguiente();
            if (!Episodios.pvp() || !Episodios.hardcore() || !Episodios.endAbierto() || Episodios.itemsCustom())
                throw new IllegalStateException("reglas del episodio 2");
            if (!Episodios.siguiente() || Episodios.actual().duracionMs() != 172_800_000L)
                throw new IllegalStateException("el episodio 3 deberia durar 2 dias");
            if (!Episodios.itemsCustom()) throw new IllegalStateException("el episodio 3 deberia permitir objetos custom");
            if (!Episodios.siguiente() || Episodios.actual().duracionMs() != 172_800_000L)
                throw new IllegalStateException("el episodio 4 deberia durar 2 dias");
            if (Episodios.siguiente()) throw new IllegalStateException("no deberia haber episodio 5");
            if (!Episodios.itemsCustom()) throw new IllegalStateException("el episodio 4 deberia permitir objetos custom");
            if (config.versionConfig != 2) throw new IllegalStateException("la config no se actualizo");
            Object o = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
            if (!(o instanceof java.util.function.BooleanSupplier s) || !s.getAsBoolean())
                throw new IllegalStateException("ObjectShare items_custom_activos");
            var pocion = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POTION);
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("diesirae_pocion", "antimazo");
            net.minecraft.world.item.component.CustomData.set(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, pocion, tag);
            if (!Episodios.esItemCustom(pocion)) throw new IllegalStateException("no detecta la Antimazo como custom");
            if (Episodios.esItemCustom(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MACE)))
                throw new IllegalStateException("un mazo normal no es custom");
            // Caidos: lo usa el caliz de resurreccion (mod de armas).
            var share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            var id = java.util.UUID.randomUUID();
            Episodios.estado().muertos.put(id.toString(), "Caido");
            if (!(share.get("dies-irae:caidos") instanceof java.util.function.Supplier<?> caidos)
                    || !(caidos.get() instanceof java.util.Map<?, ?> m) || !"Caido".equals(m.get(id)))
                throw new IllegalStateException("ObjectShare caidos");
            if (!Episodios.quitarCaido(id) || Episodios.quitarCaido(id) || !Episodios.caidos().isEmpty())
                throw new IllegalStateException("quitar_caido");
            // Opcion para jugar sin episodios.
            Object ep = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:episodio");
            if (!(ep instanceof java.util.function.IntSupplier n) || n.getAsInt() != 4) throw new IllegalStateException("ObjectShare episodio");
            Episodios.fijarActivos(false);
            if (Episodios.activos() || !Episodios.pvp() || Episodios.hardcore() || !Episodios.endAbierto()
                    || !Episodios.netherAbierto() || !Episodios.itemsCustom() || Episodios.msRestantes() != -1 || n.getAsInt() != 0)
                throw new IllegalStateException("reglas sin episodios");
            if (EpisodiosConfig.load().episodiosActivados) throw new IllegalStateException("desactivar no se guardo en la config");
            Episodios.fijarActivos(true);
            if (!Episodios.activos() || n.getAsInt() != 4) throw new IllegalStateException("volver a activar los episodios");
            LOGGER.info("Sin episodios OK");
            LOGGER.info("DIESIRAE_AUDIT OK (episodios)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
