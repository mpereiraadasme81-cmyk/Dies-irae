package net.diesirae.encantamientos.mesa;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;

/**
 * Estrella del Nether flotando sobre la Mesa arcana (en lugar del libro de la mesa vanilla).
 * Es un item_display del servidor: no necesita codigo de cliente. Se crea al colocar la mesa (y al usarla,
 * por si falta) y se borra al romperla. La mesa no se puede empujar con pistones ni explota.
 */
public final class EstrellaMesa {
    public static final String TAG = "diesirae_mesa_estrella";

    private EstrellaMesa() {}

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((nivel, jugador, pos, estado, be) -> {
            if (estado.is(MesaEncantamientos.MESA) && nivel instanceof ServerLevel sl) quitar(sl, pos);
        });
    }

    public static List<Display.ItemDisplay> estrellas(ServerLevel nivel, BlockPos pos) {
        return nivel.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(pos.above()).inflate(0.25),
            e -> e.entityTags().contains(TAG));
    }

    public static void asegurar(Level nivel, BlockPos pos) {
        if (!(nivel instanceof ServerLevel sl) || !estrellas(sl, pos).isEmpty()) return;
        String cmd = String.format(Locale.ROOT,
            "summon minecraft:item_display %.2f %.2f %.2f {Tags:[\"%s\"],billboard:\"vertical\",item:{id:\"minecraft:nether_star\",count:1},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.6f,0.6f,0.6f]},"
                + "brightness:{sky:15,block:15}}",
            pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, TAG);
        var server = sl.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(sl).withSuppressedOutput(), cmd);
    }

    public static void quitar(ServerLevel nivel, BlockPos pos) {
        estrellas(nivel, pos).forEach(e -> e.discard());
        // discard() la saca del mundo al momento; getEntitiesOfClass ya no la devuelve.
    }
}
