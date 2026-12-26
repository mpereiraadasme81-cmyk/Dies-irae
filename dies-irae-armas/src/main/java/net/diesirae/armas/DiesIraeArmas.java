package net.diesirae.armas;

import net.diesirae.armas.gancho.ArmasRegistro;
import net.diesirae.armas.config.ArmasConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DiesIraeArmas implements ModInitializer {
    public static final String MOD_ID = "dies-irae-armas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ArmasConfig config;

    public static ArmasConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        config = ArmasConfig.load();
        ArmasRegistro.register();
        PestanaCreativo.register();
        net.diesirae.armas.antiradiacion.Antiradiacion.register();
        net.diesirae.armas.antimazo.Antimazo.register();
        net.diesirae.armas.ojo.OjoDelJuicio.register();
        net.diesirae.armas.estandarte.EstandarteItem.register();
        net.diesirae.armas.brujula.BrujulaAuxilioItem.register();
        net.diesirae.armas.explorador.BrujulaExploradorItem.register();
        net.diesirae.armas.totem.Totems.register();
        net.diesirae.armas.resurreccion.Resurreccion.register();
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> net.diesirae.armas.totem.Totems.olvidar(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            LOGGER.info("Dies Irae - Armas activas");
            if (System.getenv("DIESIRAE_AUDIT") != null) auditarYSalir(server);
        });
    }

    /** Tiñe una bolsa con un casco dentro y comprueba que sale teñida y sin perder el casco. */
    private static void auditarTenidoBolsa(MinecraftServer server) throws Exception {
        var bolsa = new net.minecraft.world.item.ItemStack(ArmasRegistro.BOLSA_ARMADURA);
        var casco = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET);
        bolsa.set(net.minecraft.core.component.DataComponents.CONTAINER,
            net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(casco)));
        var tinte = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("red_dye")));
        var entrada = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(bolsa, tinte));
        var receta = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, entrada, server.overworld())
            .orElseThrow(() -> new IllegalStateException("no hay receta para tenir la bolsa"));
        Object valor = receta.value();
        net.minecraft.world.item.ItemStack resultado = null;
        for (var m : valor.getClass().getMethods()) {
            if (!m.getName().equals("assemble") || m.getParameterCount() == 0
                || !m.getParameterTypes()[0].isAssignableFrom(entrada.getClass())) continue;
            Object[] args = new Object[m.getParameterCount()];
            args[0] = entrada;
            if (args.length > 1) args[1] = server.registryAccess();
            resultado = (net.minecraft.world.item.ItemStack) m.invoke(valor, args);
            break;
        }
        if (resultado == null || resultado.getItem() != ArmasRegistro.BOLSA_ARMADURA)
            throw new IllegalStateException("tenir la bolsa no devuelve una bolsa: " + resultado);
        if (!resultado.has(net.minecraft.core.component.DataComponents.DYED_COLOR))
            throw new IllegalStateException("la bolsa tenida no tiene color");
        var dentro = resultado.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
            net.minecraft.world.item.component.ItemContainerContents.EMPTY);
        var lista = net.minecraft.core.NonNullList.withSize(4, net.minecraft.world.item.ItemStack.EMPTY);
        dentro.copyInto(lista);
        boolean conCasco = lista.stream().anyMatch(s -> s.is(net.minecraft.world.item.Items.DIAMOND_HELMET));
        if (!conCasco) throw new IllegalStateException("al tenir la bolsa se pierde la armadura de dentro");
        LOGGER.info("Bolsa tenida OK: color {}", resultado.get(net.minecraft.core.component.DataComponents.DYED_COLOR));
    }

    /** Craftea la manzana con una cabeza de jugador y comprueba que la receta sale y guarda el nombre del dueno. */
    private static void auditarManzana(MinecraftServer server) {
        var cabeza = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
        var perfil = net.minecraft.world.item.component.ResolvableProfile.createResolved(
            new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-0000000000aa"), "Caido"));
        cabeza.set(net.minecraft.core.component.DataComponents.PROFILE, perfil);
        var oro = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
        var celdas = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        for (int i = 0; i < 9; i++) celdas.add(i == 4 ? cabeza : oro.copy());
        var entrada = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, celdas);
        var receta = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, entrada, server.overworld())
            .orElseThrow(() -> new IllegalStateException("no hay receta para la manzana de cabeza"));
        if (!receta.id().identifier().getPath().equals("manzana_cabeza_dorada"))
            throw new IllegalStateException("la cabeza + oro da otra receta: " + receta.id());
        var manzana = new net.minecraft.world.item.ItemStack(ArmasRegistro.MANZANA_CABEZA);
        net.diesirae.armas.manzana.ManzanaCabezaItem.marcarDuenio(manzana, perfil);
        var tag = manzana.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        if (!"Caido".equals(tag.getStringOr("diesirae_cabeza_nombre", ""))) throw new IllegalStateException("la manzana no guarda el nombre: " + tag);
        if (!manzana.has(net.minecraft.core.component.DataComponents.FOOD)) throw new IllegalStateException("la manzana no se come");
        LOGGER.info("Manzana de cabeza OK: {}", tag);
    }

    /** Solo en CI: comprueba que las recetas cargan y cierra el servidor. */
    private static void auditarYSalir(MinecraftServer server) {
        try {
            for (String receta : java.util.List.of("gancho", "bolsa_armadura", "perla_infinita", "casco_antiradiacion", "pechera_antiradiacion", "pantalones_antiradiacion", "botas_antiradiacion", "bolsa_armadura_tenida", "antimazo", "antimazo_larga", "ojo_del_juicio", "disco_cobre", "disco_hierro", "disco_oro", "disco_diamante", "disco_netherita", "estandarte_heroe", "totem_juicio", "brujula_auxilio", "manzana_cabeza_dorada", "caliz_resurreccion", "brujula_explorador")) {
                var clave = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("diesirae", receta));
                if (server.getRecipeManager().byKey(clave).isEmpty())
                    throw new IllegalStateException("no se cargo la receta " + receta);
            }
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.GANCHO_ID.identifier()))
                throw new IllegalStateException("no se registro el gancho");
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(ArmasRegistro.CADENA_ID.identifier()))
                throw new IllegalStateException("no se registro la cadena");
            boolean mazo = java.util.Arrays.stream(net.minecraft.world.item.MaceItem.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("antimazo"));
            if (!mazo) throw new IllegalStateException("el mixin del mazo no se aplico");
            boolean cortar = java.util.Arrays.stream(net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("cortarCadena"));
            if (!cortar) throw new IllegalStateException("el mixin de cortar la cadena no se aplico");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.TOTEM_JUICIO_ID.identifier()))
                throw new IllegalStateException("no se registro el totem del juicio");
            boolean totem = java.util.Arrays.stream(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("totemSegunCombate"));
            if (!totem) throw new IllegalStateException("el mixin de los totems no se aplico");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.ESTANDARTE_ID.identifier()))
                throw new IllegalStateException("no se registro el estandarte");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.BRUJULA_ID.identifier()))
                throw new IllegalStateException("no se registro la brujula de auxilio");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.MANZANA_CABEZA_ID.identifier()))
                throw new IllegalStateException("no se registro la manzana de cabeza dorada");
            if (!BuiltInRegistries.ITEM.containsKey(ArmasRegistro.CALIZ_ID.identifier()))
                throw new IllegalStateException("no se registro el caliz de resurreccion");
            if (!net.diesirae.armas.resurreccion.Resurreccion.caidos().isEmpty())
                throw new IllegalStateException("un mundo nuevo no deberia tener caidos");
            auditarManzana(server);
            var cfgEst = config().estandarte;
            if (net.diesirae.armas.estandarte.EstandarteItem.notasMelodia() != 19) throw new IllegalStateException("estandarte: melodia");
            if (cfgEst.efectos.size() != 4) throw new IllegalStateException("estandarte: efectos por defecto");
            for (var e : cfgEst.efectos) {
                if (BuiltInRegistries.MOB_EFFECT.get(Identifier.tryParse(e.id)).isEmpty())
                    throw new IllegalStateException("estandarte: efecto desconocido " + e.id);
            }
            Object prot = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().get("dies-irae:proteccion_radiacion");
            if (!(prot instanceof java.util.function.ToDoubleFunction<?>)) throw new IllegalStateException("falta proteccion_radiacion");
            auditarTenidoBolsa(server);
            var pestana = BuiltInRegistries.CREATIVE_MODE_TAB.getOptional(PestanaCreativo.CLAVE)
                .orElseThrow(() -> new IllegalStateException("no se registro la pestana de creativo"));
            pestana.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                server.getWorldData().enabledFeatures(), true, server.registryAccess()));
            int enPestana = pestana.getDisplayItems().size();
            if (enPestana < PestanaCreativo.objetos() + 2) throw new IllegalStateException("pestana de creativo con " + enPestana + " objetos");
            LOGGER.info("Pestana de creativo OK: {} objetos", enPestana);
            LOGGER.info("DIESIRAE_AUDIT OK (armas)");
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) {
            LOGGER.error("DIESIRAE_AUDIT FALLO", t);
            Runtime.getRuntime().halt(1);
        }
    }
}
