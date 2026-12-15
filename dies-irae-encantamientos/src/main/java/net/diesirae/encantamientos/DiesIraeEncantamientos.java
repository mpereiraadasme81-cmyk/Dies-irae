package net.diesirae.encantamientos;

import net.diesirae.encantamientos.config.EncantamientosConfig;
import net.diesirae.encantamientos.efectos.Desangrado;
import net.diesirae.encantamientos.efectos.Discos;
import net.diesirae.encantamientos.efectos.Vampirismo;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.EnchantmentTags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DiesIraeEncantamientos implements ModInitializer {
    public static final String MOD_ID = "dies-irae-encantamientos";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static EncantamientosConfig config;

    public static EncantamientosConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = EncantamientosConfig.load();
        Vampirismo.register();
        Desangrado.register();
        Discos.register();
        net.diesirae.encantamientos.efectos.Ancla.register();
        net.diesirae.encantamientos.mesa.MesaEncantamientos.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> LOGGER.info("Dies Irae - Encantamientos activos"));
        // La auditoria va en SERVER_STARTING (registros y tags ya cargados) para correr antes que la de otros
        // mods Dies Irae instalados en la misma prueba, que cierran el servidor en SERVER_STARTED.
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
        var temprana = net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "auditoria_temprana");
        ServerLifecycleEvents.SERVER_STARTED.addPhaseOrdering(temprana, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STARTED.register(temprana, server -> {
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarEstrella(server);
        });
    }

    /** Solo en CI: coloca una Mesa arcana y comprueba que le sale la estrella del Nether encima; luego cierra el servidor. */
    private static void auditarEstrella(MinecraftServer server) {
        try {
            var mundo = server.overworld();
            var pos = new net.minecraft.core.BlockPos(0, 100, 0);
            mundo.getChunk(0, 0);
            mundo.setBlockAndUpdate(pos, net.diesirae.encantamientos.mesa.MesaEncantamientos.MESA.defaultBlockState());
            net.diesirae.encantamientos.mesa.EstrellaMesa.asegurar(mundo, pos);
            if (net.diesirae.encantamientos.mesa.EstrellaMesa.estrellas(mundo, pos).size() != 1)
                throw new IllegalStateException("no aparecio la estrella del Nether sobre la mesa arcana");
            net.diesirae.encantamientos.mesa.EstrellaMesa.asegurar(mundo, pos);
            if (net.diesirae.encantamientos.mesa.EstrellaMesa.estrellas(mundo, pos).size() != 1)
                throw new IllegalStateException("la mesa arcana duplico la estrella");
            net.diesirae.encantamientos.mesa.EstrellaMesa.quitar(mundo, pos);
            if (!net.diesirae.encantamientos.mesa.EstrellaMesa.estrellas(mundo, pos).isEmpty())
                throw new IllegalStateException("la estrella no se quito");
            LOGGER.info("Estrella de la mesa OK");
            LOGGER.info("DIESIRAE_AUDIT OK (encantamientos)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }

    /** Solo en CI: comprueba que cada encantamiento cargo del datapack y sale en la mesa, y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            var registro = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            for (var clave : Encantamientos.TODOS) {
                var holder = registro.get(clave)
                    .orElseThrow(() -> new IllegalStateException("no se cargo el encantamiento " + clave.identifier()));
                if (!holder.is(EnchantmentTags.IN_ENCHANTING_TABLE))
                    throw new IllegalStateException(clave.identifier() + " no sale en la mesa de encantamientos");
                if ((clave == Encantamientos.VAMPIRISMO || clave == Encantamientos.DESANGRADO)
                    && (!holder.value().exclusiveSet().stream().anyMatch(h -> h.is(Encantamientos.VAMPIRISMO))
                    || !holder.value().exclusiveSet().stream().anyMatch(h -> h.is(Encantamientos.DESANGRADO))))
                    throw new IllegalStateException(clave.identifier() + " no es incompatible con el otro encantamiento de sangre");
                LOGGER.info("Encantamiento {} OK (nivel max {})", clave.identifier(), holder.value().getMaxLevel());
            }
            for (var clave : Encantamientos.TESORO) {
                var holder = registro.get(clave)
                    .orElseThrow(() -> new IllegalStateException("no se cargo el encantamiento " + clave.identifier()));
                if (holder.is(EnchantmentTags.IN_ENCHANTING_TABLE))
                    throw new IllegalStateException(clave.identifier() + " es de tesoro y no deberia salir en la mesa vanilla");
            }
            // Tridente: acepta Afilado, Vampirismo, Desangrado, Ancla y Diluvio, y todos son compatibles con Riptide.
            var tridente = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT);
            var riptide = registro.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.RIPTIDE);
            for (var c : java.util.List.of(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, Encantamientos.VAMPIRISMO,
                    Encantamientos.DESANGRADO, Encantamientos.ANCLA, Encantamientos.DILUVIO)) {
                var h = registro.getOrThrow(c);
                if (!h.value().canEnchant(tridente)) throw new IllegalStateException("el tridente no acepta " + c.identifier());
                if (!net.minecraft.world.item.enchantment.Enchantment.areCompatible(h, riptide))
                    throw new IllegalStateException(c.identifier() + " no es compatible con Riptide");
            }
            if (net.diesirae.encantamientos.efectos.Ancla.ANCLADO == null
                    || !net.diesirae.encantamientos.efectos.Ancla.ANCLADO.is(net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "anclado")))
                throw new IllegalStateException("el efecto Anclado no esta registrado");
            if (!new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL).is(net.diesirae.encantamientos.efectos.Ancla.BLOQUEADOS))
                throw new IllegalStateException("la perla de ender no esta en el tag bloqueado_por_ancla");
            boolean mixinTridente = java.util.Arrays.stream(net.minecraft.world.item.TridentItem.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("riptideAlSoltar"));
            boolean mixinElitros = java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("anclaSinElitros"));
            if (!mixinTridente || !mixinElitros) throw new IllegalStateException("no se aplicaron los mixins de Ancla/Diluvio");
            LOGGER.info("Tridente OK: Afilado, Vampirismo, Desangrado, Ancla y Diluvio, compatibles con Riptide");
            // Si el mod de armas esta instalado, los discos aceptan los encantamientos de disco y Afilado.
            var disco = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "disco_hierro"));
            if (disco.isPresent()) {
                var stack = new net.minecraft.world.item.ItemStack(disco.get());
                for (var c : java.util.List.of(Encantamientos.ESCARCHA, Encantamientos.IMAN, Encantamientos.ABANICO, Encantamientos.REBOTE,
                        net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, net.minecraft.world.item.enchantment.Enchantments.FIRE_ASPECT,
                        net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, net.minecraft.world.item.enchantment.Enchantments.MENDING))
                    if (!registro.getOrThrow(c).value().canEnchant(stack))
                        throw new IllegalStateException("el disco no acepta " + c.identifier());
                if (registro.getOrThrow(Encantamientos.REBOTE).value().exclusiveSet().stream().noneMatch(h -> h.is(Encantamientos.ABANICO)))
                    throw new IllegalStateException("Rebote deberia ser incompatible con Abanico");
                LOGGER.info("Discos encantables OK");
            } else LOGGER.info("Mod de armas no instalado: no compruebo los discos");
            var gancho = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("diesirae", "gancho"));
            if (gancho.isPresent()) {
                var stack = new net.minecraft.world.item.ItemStack(gancho.get());
                for (var c : java.util.List.of(Encantamientos.ALCANCE, Encantamientos.RETRACCION, Encantamientos.DOBLE_CADENA,
                        net.minecraft.world.item.enchantment.Enchantments.DENSITY, net.minecraft.world.item.enchantment.Enchantments.BREACH,
                        net.minecraft.world.item.enchantment.Enchantments.WIND_BURST,
                        net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, net.minecraft.world.item.enchantment.Enchantments.MENDING))
                    if (!registro.getOrThrow(c).value().canEnchant(stack))
                        throw new IllegalStateException("el gancho no acepta " + c.identifier());
                LOGGER.info("Gancho encantable OK");
            }
            boolean mixin = java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("desangrado"));
            if (!mixin) throw new IllegalStateException("el mixin de curacion no se aplico");
            if (net.diesirae.encantamientos.mesa.MesaEncantamientos.MESA.asItem() != net.diesirae.encantamientos.mesa.MesaEncantamientos.MESA_ITEM)
                throw new IllegalStateException("la mesa arcana no tiene su objeto");
            if (net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(net.diesirae.encantamientos.mesa.MesaEncantamientos.MENU) == null)
                throw new IllegalStateException("el menu de la mesa arcana no esta registrado");
            // Mesa tipo catalogo: una espada de diamante ve Afilado y Vampirismo, con su coste.
            var espada = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
            var opciones = net.diesirae.encantamientos.mesa.Catalogo.opciones(server.registryAccess(), espada);
            for (var c : java.util.List.of(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, Encantamientos.VAMPIRISMO,
                    net.minecraft.world.item.enchantment.Enchantments.MENDING))
                if (opciones.stream().noneMatch(o -> o.encantamiento().is(c)))
                    throw new IllegalStateException("la mesa no ofrece " + c.identifier() + " para la espada");
            var afilado = registro.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
            var coste = net.diesirae.encantamientos.mesa.Catalogo.coste(afilado.value(), 0, 5);
            var conVamp = net.diesirae.encantamientos.mesa.Catalogo.aplicar(espada, registro.getOrThrow(Encantamientos.VAMPIRISMO), 1);
            if (net.diesirae.encantamientos.mesa.Catalogo.opciones(server.registryAccess(), conVamp).stream()
                    .noneMatch(o -> o.encantamiento().is(Encantamientos.DESANGRADO) && o.estado() == net.diesirae.encantamientos.mesa.Catalogo.Estado.INCOMPATIBLE))
                throw new IllegalStateException("la mesa deberia marcar Desangrado como incompatible con Vampirismo");
            var libro = net.diesirae.encantamientos.mesa.Catalogo.aplicar(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK),
                afilado, 3);
            if (!libro.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || net.minecraft.world.item.enchantment.EnchantmentHelper
                    .getEnchantmentsForCrafting(libro).getLevel(afilado) != 3)
                throw new IllegalStateException("la mesa no convierte el libro en libro encantado");
            LOGGER.info("Mesa catalogo OK: {} opciones para espada, Afilado I-V cuesta {} niveles + {} lapislazuli",
                opciones.size(), coste.niveles(), coste.lapis());
            // Sigue en SERVER_STARTED (fase temprana, antes que la auditoria de armas): ahi ya hay mundos.
            LOGGER.info("Auditoria de registros OK; falta la estrella de la mesa");
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
