package net.diesirae.raideos;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * /raideos practica &lt;x y z&gt; (admins y datapacks): pone ahi un nucleo de una base de entrenamiento sin dueno real y sin
 * proteccion offline, y deja la zona reparada. Volver a usarlo reinicia la base (autorizaciones, danos y cargas).
 */
final class RaideosComandos {
    private static final String NOMBRE = "la base de práctica";
    private static final UUID DUENO = UUID.nameUUIDFromBytes("diesirae:base_de_practica".getBytes(StandardCharsets.UTF_8));

    private RaideosComandos() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((d, ctx, entorno) -> d.register(Commands.literal("raideos")
            .requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
            .then(Commands.literal("practica").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> {
                BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                ServerLevel level = c.getSource().getLevel();
                Nucleos.Nucleo cerca = Nucleos.en(level, pos);
                if (cerca != null && !cerca.practica) {
                    c.getSource().sendFailure(Component.literal("Ahí ya hay una base de " + cerca.nombreDueno + "."));
                    return 0;
                }
                practica(level, pos);
                c.getSource().sendSuccess(() -> Component.literal("Base de práctica lista en " + pos.toShortString() + ".")
                    .withStyle(ChatFormatting.GREEN), true);
                return 1;
            })))));
    }

    static void practica(ServerLevel level, BlockPos pos) {
        int r = DiesIraeRaideos.config().radioNucleo;
        for (Nucleos.Nucleo n : java.util.List.copyOf(Nucleos.todos()))
            if (n.practica && n.contiene(Nucleos.dim(level), pos)) Nucleos.quitar(n);
        Explosivos.quitarCerca(level, pos, r);
        VidaBloques.reparar(level, pos, r);
        level.setBlockAndUpdate(pos, RaideosRegistro.NUCLEO.defaultBlockState());
        Nucleos.crear(level, pos, DUENO, NOMBRE).practica = true;
        Nucleos.guardar();
    }
}
