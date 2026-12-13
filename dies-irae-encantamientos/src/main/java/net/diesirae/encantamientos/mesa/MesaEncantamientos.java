package net.diesirae.encantamientos.mesa;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Mesa arcana: bloque propio (la mesa vanilla sigue igual). Clic derecho con el objeto en la mano
 * principal y se abre la lista de todos sus encantamientos posibles.
 */
public final class MesaEncantamientos {
    private MesaEncantamientos() {}

    public static final Identifier ID = Identifier.fromNamespaceAndPath("diesirae", "mesa_arcana");
    public static Block MESA;
    public static Item MESA_ITEM;

    public static void register() {
        ResourceKey<Block> claveBloque = ResourceKey.create(Registries.BLOCK, ID);
        MESA = Registry.register(BuiltInRegistries.BLOCK, claveBloque, new MesaArcanaBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_RED)
            .instrument(NoteBlockInstrument.BASEDRUM)
            .requiresCorrectToolForDrops()
            .lightLevel(estado -> 7)
            .strength(5.0f, 1200.0f)
            .noOcclusion()
            .pushReaction(PushReaction.IMMOVEABLE)
            .setId(claveBloque)));
        ResourceKey<Item> claveItem = ResourceKey.create(Registries.ITEM, ID);
        MESA_ITEM = Registry.register(BuiltInRegistries.ITEM, claveItem, new BlockItem(MESA, new Item.Properties()
            .rarity(Rarity.EPIC)
            .useBlockDescriptionPrefix()
            .setId(claveItem)));
        EstrellaMesa.register();
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> e.accept(MESA_ITEM));

        UseBlockCallback.EVENT.register((jugador, nivel, mano, golpe) -> {
            if (jugador.isSpectator()) return InteractionResult.PASS;
            BlockPos pos = golpe.getBlockPos();
            if (!nivel.getBlockState(pos).is(MESA)) return InteractionResult.PASS;
            // Con shift y un bloque en la mano se coloca el bloque, como en vanilla.
            if (jugador.isSecondaryUseActive() && !jugador.getItemInHand(mano).isEmpty()) return InteractionResult.PASS;
            if (mano != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
            // En el cliente no se hace nada: la interfaz la abre el servidor.
            if (!(jugador instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

            EstrellaMesa.asegurar(nivel, pos);
            var objeto = sp.getMainHandItem();
            if (objeto.isEmpty()) {
                aviso(sp, "Sostén en la mano el objeto que quieres encantar.");
                return InteractionResult.SUCCESS;
            }
            if (Catalogo.opciones(sp.level().registryAccess(), objeto).isEmpty()) {
                aviso(sp, "Este objeto no se puede encantar.");
                return InteractionResult.SUCCESS;
            }
            sp.openMenu(new SimpleMenuProvider((id, inventario, p) -> new MesaMenu(id, inventario, sp, pos),
                Component.literal("Mesa arcana")));
            return InteractionResult.SUCCESS;
        });
    }

    private static void aviso(ServerPlayer p, String texto) {
        p.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.YELLOW), true);
    }
}
