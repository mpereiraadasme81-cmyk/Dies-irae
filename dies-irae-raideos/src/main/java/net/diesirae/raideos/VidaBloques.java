package net.diesirae.raideos;

import net.diesirae.raideos.registro.Autor;
import net.diesirae.raideos.registro.Entrada;
import net.diesirae.raideos.registro.Registro;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Vida de los bloques al estilo Rust/ARK: los explosivos les restan vida segun su tier y se rompen al llegar a 0.
 * El dano se guarda solo en memoria y se regenera solo tras unos minutos sin golpes.
 */
public final class VidaBloques {
    public enum Tier {
        MADERA("Madera"), PIEDRA("Piedra"), METAL("Metal"), BLINDADO("Blindado"), NUCLEO("Núcleo");

        public final String nombre;

        Tier(String nombre) {
            this.nombre = nombre;
        }
    }

    private record Clave(String dim, long pos) {}

    private static final class Dano {
        double dano;
        long ultimoGolpe;
        int idGrieta;
    }

    private static final Map<Clave, Dano> DANOS = new HashMap<>();
    private static int siguienteId = 0x5A1D0000;

    private VidaBloques() {}

    /** null = indestructible (bedrock, aire, liquidos...). */
    public static Tier tier(BlockState state) {
        if (state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return null;
        if (state.getBlock().defaultDestroyTime() < 0) return null;
        if (state.is(RaideosRegistro.NUCLEO)) return Tier.NUCLEO;
        if (state.getBlock().getExplosionResistance() >= 600) return Tier.BLINDADO;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.contains("iron") || id.contains("copper") || id.equals("gold_block") || id.equals("diamond_block")
            || id.equals("emerald_block") || id.equals("heavy_core")) return Tier.METAL;
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return Tier.PIEDRA;
        return Tier.MADERA;
    }

    public static int vidaMaxima(Tier t) {
        RaideosConfig.Vidas v = DiesIraeRaideos.config().vida;
        return Math.max(1, switch (t) {
            case MADERA -> v.madera;
            case PIEDRA -> v.piedra;
            case METAL -> v.metal;
            case BLINDADO -> v.blindado;
            case NUCLEO -> v.nucleo;
        });
    }

    /** Vida que le queda (0..max). */
    public static int vidaActual(ServerLevel level, BlockPos pos, Tier t) {
        Dano d = DANOS.get(new Clave(Nucleos.dim(level), pos.asLong()));
        int max = vidaMaxima(t);
        return d == null ? max : (int) Math.max(0, Math.ceil(max - d.dano));
    }

    public static Component descripcion(ServerLevel level, BlockPos pos, BlockState state) {
        Tier t = tier(state);
        if (t == null) return Component.literal("Indestructible").withStyle(ChatFormatting.GRAY);
        int max = vidaMaxima(t);
        int vida = vidaActual(level, pos, t);
        return Component.literal(t.nombre + ": ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(vida + "/" + max + " ❤").withStyle(vida < max ? ChatFormatting.RED : ChatFormatting.GREEN));
    }

    /**
     * Resta vida a un bloque. Dentro de una base: nada si el PvP esta apagado, y el dano se reduce con la proteccion
     * offline. Devuelve true si el bloque se rompio.
     */
    public static boolean danar(ServerLevel level, BlockPos pos, double dano, ServerPlayer causante) {
        return danar(level, pos, dano, causante, Autor.de(causante));
    }

    /** autor: quien puso la carga, aunque ya no este conectado (causante es null en ese caso). */
    public static boolean danar(ServerLevel level, BlockPos pos, double dano, ServerPlayer causante, Autor autor) {
        if (dano <= 0) return false;
        BlockState state = level.getBlockState(pos);
        Tier t = tier(state);
        if (t == null) return false;
        Nucleos.Nucleo n = Nucleos.en(level, pos);
        if (n != null) {
            if (!DiesIraeRaideos.pvpActivo()) return false;
            if (n.protegidoOffline()) dano *= DiesIraeRaideos.config().offline.multiplicadorDano;
            alarma(level.getServer(), n, causante, autor);
        }
        Clave k = new Clave(Nucleos.dim(level), pos.asLong());
        Dano d = DANOS.computeIfAbsent(k, x -> {
            Dano nd = new Dano();
            nd.idGrieta = siguienteId++;
            return nd;
        });
        d.dano += dano;
        d.ultimoGolpe = System.currentTimeMillis();
        int max = vidaMaxima(t);
        if (d.dano >= max) {
            DANOS.remove(k);
            level.destroyBlockProgress(d.idGrieta, pos, -1);
            romper(level, pos, state, t, n, causante, autor);
            return true;
        }
        level.destroyBlockProgress(d.idGrieta, pos, Math.min(9, (int) (10 * d.dano / max)));
        return false;
    }

    private static void romper(ServerLevel level, BlockPos pos, BlockState state, Tier t, Nucleos.Nucleo base, ServerPlayer causante, Autor autor) {
        // La tierra que se lleva la explosion no es propiedad de nadie: llenaria el registro.
        if (t != Tier.NUCLEO && !state.is(BlockTags.SUBSTRATE_OVERWORLD)) Registro.enBase(Entrada.Tipo.DESTRUIDO, base, level, pos, autor, state.getBlock().getDescriptionId());
        boolean soltar = DiesIraeRaideos.config().soltarBloquesDestruidos;
        if (t == Tier.NUCLEO) {
            Nucleos.Nucleo exacto = Nucleos.exacto(level, pos);
            if (exacto != null) {
                Nucleos.quitar(exacto);
                Registro.ruina(exacto);
                Registro.enBase(Entrada.Tipo.NUCLEO_DESTRUIDO, exacto, level, pos, autor, null);
                avisarBase(level.getServer(), exacto, Component.literal("☠ ¡Destruyeron el núcleo de tu base! Ya no está protegida.")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
                if (causante != null) causante.sendSystemMessage(Component.literal("Destruiste el núcleo de la base de " + exacto.nombreDueno + ".")
                    .withStyle(ChatFormatting.GOLD));
            }
            soltar = true;
        }
        level.destroyBlock(pos, soltar, causante);
    }

    private static void alarma(MinecraftServer server, Nucleos.Nucleo n, ServerPlayer causante, Autor autor) {
        long ahora = System.currentTimeMillis();
        if (ahora - n.ultimaAlarma < DiesIraeRaideos.config().segundosEntreAlarmas * 1000L) return;
        n.ultimaAlarma = ahora;
        ServerLevel nivel = Nucleos.nivel(server, n.dimension);
        if (nivel != null) Registro.enBase(Entrada.Tipo.ATAQUE, n, nivel, n.pos(), autor, null);
        String quien = causante != null ? " (" + causante.getName().getString() + ")" : "";
        avisarBase(server, n, Component.literal("⚠ ¡Están raideando tu base en " + n.x + " " + n.y + " " + n.z + "!" + quien)
            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    static void avisarBase(MinecraftServer server, Nucleos.Nucleo n, Component mensaje) {
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!n.autorizado(p.getUUID())) continue;
            p.sendSystemMessage(mensaje);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_BLOCK, SoundSource.MASTER, 1f, 0.7f);
        }
    }

    /** Cada pocos segundos: regenera lo que lleva rato sin golpes y refresca las grietas (el cliente las borra solas). */
    static void tick(MinecraftServer server) {
        long ahora = System.currentTimeMillis();
        long regen = DiesIraeRaideos.config().minutosRegeneracion * 60_000L;
        Iterator<Map.Entry<Clave, Dano>> it = DANOS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Clave, Dano> e = it.next();
            ServerLevel level = Nucleos.nivel(server, e.getKey().dim());
            BlockPos pos = BlockPos.of(e.getKey().pos());
            if (level == null) {
                it.remove();
                continue;
            }
            BlockState state = level.getBlockState(pos);
            Tier t = tier(state);
            if (t == null || ahora - e.getValue().ultimoGolpe >= regen) {
                level.destroyBlockProgress(e.getValue().idGrieta, pos, -1);
                it.remove();
                continue;
            }
            level.destroyBlockProgress(e.getValue().idGrieta, pos, Math.min(9, (int) (10 * e.getValue().dano / vidaMaxima(t))));
        }
    }

    /** Repara de golpe todos los bloques a esa distancia (cubo). */
    static void reparar(ServerLevel level, BlockPos centro, int radio) {
        String dim = Nucleos.dim(level);
        DANOS.entrySet().removeIf(e -> {
            BlockPos p = BlockPos.of(e.getKey().pos());
            if (!e.getKey().dim().equals(dim) || centro.distChessboard(p) > radio) return false;
            level.destroyBlockProgress(e.getValue().idGrieta, p, -1);
            return true;
        });
    }

    static void limpiar() {
        DANOS.clear();
    }
}
