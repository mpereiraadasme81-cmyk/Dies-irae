package net.diesirae.reglas.reglas;

import net.diesirae.reglas.DiesIraeReglas;
import net.diesirae.reglas.config.ReglasConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuando muere un jugador, todos los conectados ven en pantalla el cartel "Dies irae" con el nombre del muerto
 * debajo, y suena la melodia gregoriana del Dies irae con el piano del juego (sonido de bloque musical "harp")
 * y un bajo. Todo con paquetes vanilla: no hace falta mod en el cliente.
 */
public final class CartelMuerte {
    private static final Holder<SoundEvent> PIANO =
        Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.note_block.harp")));
    private static final Holder<SoundEvent> BAJO =
        Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.note_block.bass")));

    /** Una nota: cuando empieza (en medias silabas), semitonos respecto a Fa#4 (piano) o Fa#2 (bajo), y si es bajo. */
    private record Nota(int medios, int semitonos, boolean bajo) {}

    // Semitonos respecto a Fa# (tono 1.0 del bloque musical). El bajo usa los mismos valores dos octavas abajo.
    private static final int LA_GRAVE = -9, DO = -6, RE = -4, MI = -2, FA = -1, SOL = 1;

    /**
     * Primeras dos lineas del canto gregoriano (modo de re), una silaba por grupo; las silabas de dos notas
     * (neumas) van el doble de rapido. Fuente: Cantus Database, chant 1002980 (volpiano
     * "f-e-f-d-e-c-d-d / f-fg-fe-dc-e-f-e-d").
     * "Di-es i-rae, di-es il-la / Sol-vet sae-clum in fa-vil-la"
     */
    private static final int[][][] LINEAS = {
        {{FA}, {MI}, {FA}, {RE}, {MI}, {DO}, {RE}, {RE}},
        {{FA}, {FA, SOL}, {FA, MI}, {RE, DO}, {MI}, {FA}, {MI}, {RE}},
    };

    public static final List<Nota> MELODIA = melodia();

    private static List<Nota> melodia() {
        List<Nota> n = new ArrayList<>();
        int t = 0; // en medias silabas
        for (int[][] linea : LINEAS) {
            for (int s = 0; s < linea.length; s++) {
                int[] silaba = linea[s];
                // Bajo: la primera nota de cada silaba, dos octavas abajo (como la mano izquierda en octavas)
                n.add(new Nota(t, silaba[0], true));
                if (silaba.length == 1) {
                    n.add(new Nota(t, silaba[0], false));
                } else {
                    for (int k = 0; k < silaba.length; k++) n.add(new Nota(t + k, silaba[k], false));
                }
                t += 2;
            }
            t += 4; // la ultima nota de cada linea se sostiene
        }
        return List.copyOf(n);
    }

    /** Notas pendientes: tick del servidor en que suena cada una. */
    private static final List<long[]> COLA = new ArrayList<>();
    private static long tick;

    private CartelMuerte() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(CartelMuerte::alMorir);
        ServerTickEvents.END_SERVER_TICK.register(CartelMuerte::sonar);
    }

    private static ReglasConfig.CartelMuerte cfg() {
        return DiesIraeReglas.config().cartelMuerte;
    }

    private static void alMorir(LivingEntity entity, DamageSource source) {
        if (!cfg().activado || !(entity instanceof ServerPlayer muerto)) return;
        ServerPlayer asesino = asesino(muerto, source);
        if (cfg().soloPvp && asesino == null) return;
        MinecraftServer server = ((net.minecraft.server.level.ServerLevel) muerto.level()).getServer();
        if (server == null) return;

        Component titulo = Component.literal(cfg().titulo).withStyle(color(cfg().colorTitulo, ChatFormatting.DARK_RED))
            .withStyle(s -> s.withBold(cfg().tituloNegrita));
        Component subtitulo = subtitulo(muerto.getName().getString(), asesino == null ? null : asesino.getName().getString());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(cfg().ticksEntrada, cfg().ticksEnPantalla, cfg().ticksSalida));
            p.connection.send(new ClientboundSetSubtitleTextPacket(subtitulo));
            p.connection.send(new ClientboundSetTitleTextPacket(titulo));
        }
        if (cfg().musica) {
            // Si ya estaba sonando por otra muerte, empieza de nuevo (no se pisan dos melodias)
            COLA.clear();
            int paso = Math.max(2, cfg().ticksPorSilaba);
            for (int i = 0; i < MELODIA.size(); i++) COLA.add(new long[]{tick + (long) MELODIA.get(i).medios() * paso / 2, i});
        }
    }

    public static Component subtitulo(String muerto, String asesino) {
        String plantilla = asesino != null && !cfg().subtituloPvp.isBlank() ? cfg().subtituloPvp : cfg().subtitulo;
        String texto = plantilla.replace("{jugador}", muerto).replace("{asesino}", asesino == null ? "?" : asesino);
        MutableComponent c = Component.literal(texto);
        return c.withStyle(color(cfg().colorSubtitulo, ChatFormatting.GRAY));
    }

    private static ServerPlayer asesino(ServerPlayer muerto, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer a && a != muerto) return a;
        if (muerto.getKillCredit() instanceof ServerPlayer a && a != muerto) return a;
        return null;
    }

    private static ChatFormatting color(String nombre, ChatFormatting porDefecto) {
        if (nombre == null) return porDefecto;
        for (ChatFormatting f : ChatFormatting.values()) {
            if (f.ordinal() < 16 && f.name().equalsIgnoreCase(nombre.trim())) return f; // los 16 primeros son colores
        }
        return porDefecto;
    }

    private static void sonar(MinecraftServer server) {
        tick++;
        if (COLA.isEmpty()) return;
        float volumen = (float) cfg().volumen;
        var it = COLA.iterator();
        while (it.hasNext()) {
            long[] e = it.next();
            if (e[0] > tick) continue;
            it.remove();
            Nota n = MELODIA.get((int) e[1]);
            float tono = (float) Math.pow(2, n.semitonos() / 12.0);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.connection.send(new ClientboundSoundPacket(n.bajo() ? BAJO : PIANO, SoundSource.MASTER,
                    p.getX(), p.getEyeY(), p.getZ(), n.bajo() ? volumen * 0.6f : volumen, tono, p.getRandom().nextLong()));
            }
        }
    }

    /** Solo en CI: comprueba que la melodia y los textos se construyen bien. */
    public static void auditar() {
        if (MELODIA.stream().filter(n -> !n.bajo()).count() != 19) throw new IllegalStateException("melodia: faltan notas");
        for (Nota n : MELODIA) {
            float tono = (float) Math.pow(2, n.semitonos() / 12.0);
            if (tono < 0.5f || tono > 2f) throw new IllegalStateException("nota fuera de rango: " + n);
        }
        String s = subtitulo("Alex", "Steve").getString();
        if (!s.contains("Alex") || !s.contains("Steve")) throw new IllegalStateException("subtitulo PvP: " + s);
        if (!subtitulo("Alex", null).getString().contains("Alex")) throw new IllegalStateException("subtitulo");
    }
}
