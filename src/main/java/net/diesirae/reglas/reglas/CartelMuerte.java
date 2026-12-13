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

    /** Una nota: en que pulso empieza, semitonos respecto a Fa#4 (piano) o Fa#2 (bajo), y si es bajo. */
    private record Nota(int pulso, int semitonos, boolean bajo) {}

    // Semitonos respecto a Fa# (tono 1.0 del bloque musical)
    private static final int DO = -6, RE = -4, MI = -2, FA = -1, SOL = 1;

    /** "Di-es i-rae, di-es il-la / Sol-vet sae-clum in fa-vil-la" (canto gregoriano, modo de re). */
    public static final List<Nota> MELODIA = melodia();

    private static List<Nota> melodia() {
        List<Nota> n = new ArrayList<>();
        int[] frase1 = {FA, MI, FA, RE, MI, DO, RE, RE};
        int[] frase2 = {FA, FA, SOL, FA, MI, RE, DO, MI, RE};
        int pulso = 0;
        n.add(new Nota(pulso, RE, true));
        for (int i = 0; i < frase1.length; i++) {
            if (i == 3) n.add(new Nota(pulso, RE, true));
            if (i == 5) n.add(new Nota(pulso, DO, true));
            if (i == 6) n.add(new Nota(pulso, RE, true));
            n.add(new Nota(pulso, frase1[i], false));
            pulso += i == frase1.length - 1 ? 3 : 1; // la ultima nota de la frase se alarga
        }
        n.add(new Nota(pulso, RE, true));
        for (int i = 0; i < frase2.length; i++) {
            if (i == 4) n.add(new Nota(pulso, RE + 7 - 12, true)); // La grave
            if (i == 6) n.add(new Nota(pulso, DO, true));
            if (i == 8) n.add(new Nota(pulso, RE, true));
            n.add(new Nota(pulso, frase2[i], false));
            pulso += 1;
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
            int paso = Math.max(1, cfg().ticksPorNota);
            for (int i = 0; i < MELODIA.size(); i++) COLA.add(new long[]{tick + (long) MELODIA.get(i).pulso() * paso, i});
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
                    p.getX(), p.getEyeY(), p.getZ(), n.bajo() ? volumen * 0.8f : volumen, tono, p.getRandom().nextLong()));
            }
        }
    }

    /** Solo en CI: comprueba que la melodia y los textos se construyen bien. */
    public static void auditar() {
        if (MELODIA.stream().filter(n -> !n.bajo()).count() != 17) throw new IllegalStateException("melodia: faltan notas");
        for (Nota n : MELODIA) {
            float tono = (float) Math.pow(2, n.semitonos() / 12.0);
            if (tono < 0.5f || tono > 2f) throw new IllegalStateException("nota fuera de rango: " + n);
        }
        String s = subtitulo("Alex", "Steve").getString();
        if (!s.contains("Alex") || !s.contains("Steve")) throw new IllegalStateException("subtitulo PvP: " + s);
        if (!subtitulo("Alex", null).getString().contains("Alex")) throw new IllegalStateException("subtitulo");
    }
}
