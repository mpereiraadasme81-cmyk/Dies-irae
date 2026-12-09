package net.diesirae.comun;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Stats del rival que el servidor manda al mod de cliente dies-irae-hud.
 * OJO: este archivo esta copiado IGUAL (mismo paquete y nombre) en el mod de reglas y en el de HUD.
 * Si cambias algo, cambia los dos. En un mundo local cargan los dos mods y Java usa una sola de las copias,
 * asi que el servidor integrado y el HUD comparten la misma clase.
 */
public record StatsRivalPayload(boolean visible, String nombre, boolean aliado, float vida, float vidaMax,
                                float absorcion, int armadura, float dureza, float distancia,
                                List<ItemStack> equipo, List<Efecto> efectos) implements CustomPacketPayload {

    public record Efecto(Holder<MobEffect> efecto, int amplificador, int duracion) {}

    public static final CustomPacketPayload.Type<StatsRivalPayload> TYPE =
        new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("diesirae", "stats_rival"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Holder<MobEffect>> EFECTO_CODEC =
        ByteBufCodecs.holderRegistry(Registries.MOB_EFFECT);

    public static final StreamCodec<RegistryFriendlyByteBuf, StatsRivalPayload> CODEC =
        CustomPacketPayload.codec(StatsRivalPayload::escribir, StatsRivalPayload::leer);

    /** Registra el tipo una sola vez aunque esten los dos mods (en un mundo local). */
    public static void registrarTipo() {
        var registro = net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay();
        try {
            registro.register(TYPE, CODEC);
        } catch (IllegalArgumentException yaRegistrado) {
            // El otro mod ya lo registro.
        }
    }

    public static StatsRivalPayload oculto() {
        return new StatsRivalPayload(false, "", false, 0, 0, 0, 0, 0, 0, List.of(), List.of());
    }

    private void escribir(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(visible);
        if (!visible) return;
        buf.writeUtf(nombre, 64);
        buf.writeBoolean(aliado);
        buf.writeFloat(vida);
        buf.writeFloat(vidaMax);
        buf.writeFloat(absorcion);
        buf.writeVarInt(armadura);
        buf.writeFloat(dureza);
        buf.writeFloat(distancia);
        buf.writeVarInt(equipo.size());
        for (ItemStack s : equipo) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s);
        buf.writeVarInt(efectos.size());
        for (Efecto e : efectos) {
            EFECTO_CODEC.encode(buf, e.efecto());
            buf.writeVarInt(e.amplificador());
            buf.writeVarInt(e.duracion());
        }
    }

    private static StatsRivalPayload leer(RegistryFriendlyByteBuf buf) {
        if (!buf.readBoolean()) return oculto();
        String nombre = buf.readUtf(64);
        boolean aliado = buf.readBoolean();
        float vida = buf.readFloat(), vidaMax = buf.readFloat(), absorcion = buf.readFloat();
        int armadura = buf.readVarInt();
        float dureza = buf.readFloat(), distancia = buf.readFloat();
        int n = Math.min(buf.readVarInt(), 16);
        List<ItemStack> equipo = new ArrayList<>(n);
        for (int i = 0; i < n; i++) equipo.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        int m = Math.min(buf.readVarInt(), 64);
        List<Efecto> efectos = new ArrayList<>(m);
        for (int i = 0; i < m; i++) efectos.add(new Efecto(EFECTO_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt()));
        return new StatsRivalPayload(true, nombre, aliado, vida, vidaMax, absorcion, armadura, dureza, distancia, equipo, efectos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
