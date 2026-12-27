package net.diesirae.raideos.registro;

import net.diesirae.raideos.Nucleos;
import net.diesirae.raideos.RaideosRegistro;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** De donde salen las lineas del registro, el comando /registro y el envio a los clientes. */
public final class RegistroEventos {
    /** Registro ajeno que esta mirando un admin con /registro ver (los demas ven siempre el suyo). */
    private static final Map<UUID, UUID> MIRANDO = new HashMap<>();
    private static final Map<UUID, String> NOMBRE_MIRADO = new HashMap<>();
    private static final Map<UUID, Integer> ULTIMO_PEDIDO = new HashMap<>();
    private static final PermissionProviderCheck<CommandSourceStack> ADMIN =
        Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private RegistroEventos() {}

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(RegistroPaquetes.Pedir.TYPE, RegistroPaquetes.Pedir.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RegistroPaquetes.Ver.TYPE, RegistroPaquetes.Ver.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RegistroPaquetes.Pedir.TYPE, (p, ctx) -> pedido(ctx.player(), p.revision()));

        ServerLifecycleEvents.SERVER_STARTED.register(Registro::cargar);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) salir(p);
            Cofres.limpiar();
            Registro.parar();
            MIRANDO.clear();
            NOMBRE_MIRADO.clear();
            ULTIMO_PEDIDO.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (s.getTickCount() % 600 == 0) Registro.guardar();
        });

        PlayerBlockBreakEvents.AFTER.register((level, jugador, pos, state, be) -> {
            if (jugador instanceof ServerPlayer p && !state.is(RaideosRegistro.NUCLEO)) roto(p, pos, state);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, fuente) -> murio(e));
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> resumen(h.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> salir(h.getPlayer()));

        CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(Commands.literal("registro")
            .executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                MIRANDO.remove(p.getUUID());
                return abrir(p);
            })
            .then(Commands.literal("ver").requires(ADMIN)
                .then(Commands.argument("jugador", GameProfileArgument.gameProfile()).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var quien = GameProfileArgument.getGameProfiles(ctx, "jugador").iterator().next();
                    MIRANDO.put(p.getUUID(), quien.id());
                    NOMBRE_MIRADO.put(p.getUUID(), quien.name());
                    return abrir(p);
                })))));

        // El mod de reglas (clanes) apunta aqui sus eventos: accept(id del clan, {tipo, actor, nombre}) y mover(de, a).
        var share = FabricLoader.getInstance().getObjectShare();
        share.put("dies-irae:registro_clan", (BiConsumer<String, String[]>) RegistroEventos::clan);
        share.put("dies-irae:registro_mover", (BiConsumer<String, String>) Registro::mover);
    }

    // ------------------------------------------------------------------ que se apunta

    private static void clan(String clan, String[] datos) {
        Entrada e = new Entrada();
        e.tipo = Entrada.Tipo.valueOf(datos[0]);
        e.actor = datos[1];
        e.nombre = datos.length > 2 ? datos[2] : null;
        Registro.apuntar(Registro.idClan(clan), e);
    }

    /** Un bloque puesto dentro de una base (mixin de BlockItem). */
    public static void puesto(ServerPlayer p, BlockPos pos, String bloque) {
        Registro.enBase(Entrada.Tipo.COLOCADO, Registro.baseEn(p.level(), pos), p.level(), pos, Autor.de(p), bloque);
    }

    private static void roto(ServerPlayer p, BlockPos pos, BlockState state) {
        Nucleos.Nucleo base = Registro.baseEn(p.level(), pos);
        if (base == null) return;
        boolean suyo = Registro.idDe(p.getUUID()).equals(Registro.idDe(base.dueno));
        // Minar o limpiar hierba en tu propia base no es demoler.
        if (suyo && (state.getBlock().defaultDestroyTime() <= 0 || state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND)
            || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.ORES))) return;
        Registro.enBase(suyo ? Entrada.Tipo.DEMOLIDO : Entrada.Tipo.DESTRUIDO, base, p.level(), pos, Autor.de(p), state.getBlock().getDescriptionId());
    }

    /** Animal domado (mixins de TamableAnimal y AbstractHorse). */
    public static void domado(LivingEntity animal, ServerPlayer p) {
        String id = Registro.idDe(p.getUUID());
        Entrada e = Registro.nueva(Entrada.Tipo.DOMADO, Autor.de(p), id);
        e.objeto = animal.getType().getDescriptionId();
        Registro.lugar(e, animal.level(), animal.blockPosition());
        Registro.apuntar(id, e);
    }

    private static UUID duenoDe(LivingEntity e) {
        EntityReference<LivingEntity> ref = e instanceof TamableAnimal a && a.isTame() ? a.getOwnerReference()
            : e instanceof AbstractHorse h && h.isTamed() ? h.getOwnerReference() : null;
        return ref == null ? null : ref.getUUID();
    }

    private static void murio(LivingEntity e) {
        if (e.level().isClientSide()) return;
        LivingEntity asesino = e.getKillCredit();
        if (asesino == e) asesino = null;
        Autor autor = asesino instanceof ServerPlayer ap ? Autor.de(ap) : null;
        String criatura = asesino != null && autor == null ? asesino.getType().getDescriptionId() : null;

        if (e instanceof ServerPlayer p) {
            String id = Registro.idDe(p.getUUID());
            Entrada m = Registro.nueva(Entrada.Tipo.MUERTE, autor, id);
            m.nombre = p.getScoreboardName();
            m.objeto = criatura;
            Registro.lugar(m, p.level(), p.blockPosition());
            Registro.apuntar(id, m);
            if (autor == null) return;
            String idAsesino = Registro.idDe(autor.id());
            if (idAsesino.equals(id)) return;
            Entrada k = Registro.nueva(Entrada.Tipo.MATO, autor, idAsesino);
            k.nombre = p.getScoreboardName();
            String[] c = Registro.clan(p.getUUID());
            k.clan = c == null ? null : c[1];
            Registro.lugar(k, p.level(), p.blockPosition());
            Registro.apuntar(idAsesino, k);
            return;
        }
        UUID dueno = duenoDe(e);
        if (dueno == null) return;
        String id = Registro.idDe(dueno);
        Entrada a = Registro.nueva(Entrada.Tipo.ANIMAL_MUERTO, autor, id);
        // Para el animal: objeto = que animal es, nombre = su nombre propio; si lo mato una criatura va en cosas.
        a.objeto = e.getType().getDescriptionId();
        a.nombre = e.hasCustomName() ? e.getCustomName().getString() : null;
        if (criatura != null) a.cosas = List.of(new Entrada.Cosa(criatura, 1));
        Registro.lugar(a, e.level(), e.blockPosition());
        Registro.apuntar(id, a);
    }

    // ------------------------------------------------------------------ enviarlo

    /** Boton de chat que abre el registro. */
    public static MutableComponent boton() {
        return Component.literal("[Ver registro]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withBold(true)
            .withClickEvent(new ClickEvent.RunCommand("/registro")));
    }

    private static void salir(ServerPlayer p) {
        Cofres.cerrado(p, null);
        Registro.marcarVisto(p.getUUID());
        MIRANDO.remove(p.getUUID());
        NOMBRE_MIRADO.remove(p.getUUID());
        ULTIMO_PEDIDO.remove(p.getUUID());
    }

    /** Al entrar: cuantas cosas pasaron mientras no estaba. */
    private static void resumen(ServerPlayer p) {
        Long visto = Registro.vistoPor(p.getUUID());
        Registro.marcarVisto(p.getUUID());
        if (visto == null || !Registro.config().activado || !Registro.config().avisarAlEntrar) return;
        int total = 0, raideo = 0;
        for (Entrada e : Registro.entradas(Registro.idDe(p.getUUID()))) {
            if (e.t <= visto || p.getScoreboardName().equals(e.actor)) continue;
            total++;
            if (e.ajeno && e.tipo.categoria == Entrada.Categoria.RAIDEO) raideo++;
        }
        if (total == 0) return;
        MutableComponent m = Component.literal("Mientras no estabas hubo " + total + (total == 1 ? " novedad" : " novedades") + " en tu registro")
            .withStyle(ChatFormatting.YELLOW);
        if (raideo > 0) m.append(Component.literal(" (" + raideo + " de raideo)").withStyle(ChatFormatting.RED));
        p.sendSystemMessage(m.append(Component.literal(". ")).append(boton()));
    }

    private static int abrir(ServerPlayer p) {
        if (!Registro.config().activado) {
            p.sendSystemMessage(Component.literal("El registro de propiedad está desactivado.").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (!ServerPlayNetworking.canSend(p, RegistroPaquetes.Ver.TYPE)) {
            p.sendSystemMessage(Component.literal("Necesitas el mod de Dies Irae en tu cliente para ver el registro.").withStyle(ChatFormatting.RED));
            return 0;
        }
        enviar(p, true);
        return 1;
    }

    private static void pedido(ServerPlayer p, int revision) {
        int tick = p.level().getServer().getTickCount();
        Integer ultimo = ULTIMO_PEDIDO.put(p.getUUID(), tick);
        if (ultimo != null && tick - ultimo < 5) return;
        if (revision < 0) {
            MIRANDO.remove(p.getUUID());
            abrir(p);
        } else if (Registro.config().activado && Registro.revision(idVisible(p)) != revision) {
            enviar(p, false);
        }
    }

    private static String idVisible(ServerPlayer p) {
        return Registro.idDe(MIRANDO.getOrDefault(p.getUUID(), p.getUUID()));
    }

    private static void enviar(ServerPlayer p, boolean abrir) {
        UUID quien = MIRANDO.getOrDefault(p.getUUID(), p.getUUID());
        String id = Registro.idDe(quien);
        String[] clan = Registro.clan(quien);
        RegistroPaquetes.Datos d = new RegistroPaquetes.Datos();
        d.titulo = clan != null ? "Clan " + clan[1] : quien.equals(p.getUUID()) ? p.getScoreboardName() : NOMBRE_MIRADO.get(p.getUUID());
        d.revision = Registro.revision(id);
        d.ahora = System.currentTimeMillis();
        d.entradas = Registro.entradas(id);
        ServerPlayNetworking.send(p, new RegistroPaquetes.Ver(abrir, d.comprimir()));
        if (quien.equals(p.getUUID())) Registro.marcarVisto(p.getUUID());
    }
}
