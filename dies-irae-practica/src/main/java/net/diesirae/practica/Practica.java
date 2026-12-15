package net.diesirae.practica;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * El servidor de práctica: lobby, colas (1v1 a 5v5, con y sin ranking), partidas en arenas que se
 * construyen y se limpian solas, partidas contra bots, duelos por invitación, espectadores y ELO.
 */
public final class Practica {
    private Practica() {}

    public static final ResourceKey<Level> DIM_ARENAS = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("diesirae", "arenas"));
    public static final String CLAVE_OBJETO = "diesirae_practica";
    public static final int TAMANO_MAX = 5;

    static PracticaConfig config = PracticaConfig.load();
    static MinecraftServer servidor;

    // ---------- Estado ----------

    static final Map<String, Partida> PARTIDAS = new LinkedHashMap<>();
    /** Jugador o bot -> su partida. */
    static final Map<UUID, Partida> PARTIDA_DE = new HashMap<>();
    /** Clave de cola -> jugadores en orden de llegada. */
    static final Map<String, List<UUID>> COLAS = new LinkedHashMap<>();
    static final Map<UUID, String> COLA_DE = new HashMap<>();
    static final Map<UUID, Partida> ESPECTANDO = new HashMap<>();
    static final Map<UUID, Invitacion> INVITACIONES = new HashMap<>();
    /** Golpes seguidos de cada entidad sin recibir uno (para el contador de combos). */
    static final Map<UUID, Integer> COMBO = new HashMap<>();
    private static final boolean[] ARENAS_OCUPADAS = new boolean[256];
    /** Radio de la última arena construida en cada sitio (para borrarla si la nueva es más chica). */
    private static final int[] RADIO_ANTERIOR = new int[256];
    static final int RADIO_BASE = 25;
    private static int siguienteId = 1;

    record Invitacion(UUID de, String nombre, Modo modo, long momento) {}

    public static void alArrancar(MinecraftServer server) {
        servidor = server;
        config = PracticaConfig.load();
        // Mundo "Práctica Dies Irae (vacío)": el lobby se construye solo y se activa el servidor de práctica.
        if (config.lobbyDimension.isEmpty() && mundoVacio(server.overworld())) {
            config.modoServidor = true;
            config.save();
            asegurarLobby();
            DiesIraePractica.LOGGER.info("Mundo vacío: lobby construido y servidor de práctica activado");
        }
    }

    static boolean mundoVacio(ServerLevel ow) {
        ow.getChunk(0, 0);
        return ow.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0) <= ow.getMinY() + 1;
    }

    public static void alParar() {
        for (Partida p : new ArrayList<>(PARTIDAS.values())) p.cerrar();
        Estadisticas.guardar();
        servidor = null;
    }

    static String claveCola(Modo m, boolean ranked, int tamano) {
        return m.id() + ":" + (ranked ? "ranked" : "normal") + ":" + tamano;
    }

    public static boolean libre(UUID id) {
        return !PARTIDA_DE.containsKey(id);
    }

    /** En el servidor de práctica nadie recibe daño fuera de una partida (lobby, colas, espectando). */
    public static boolean protegido(Player p) {
        if (ESPECTANDO.containsKey(p.getUUID())) return true;
        Partida pa = PARTIDA_DE.get(p.getUUID());
        if (pa != null) return pa.estado != Partida.Estado.PELEA || !pa.vivo(p.getUUID());
        return config.modoServidor && !p.isCreative();
    }

    public static boolean botDePartida(Zombie bot) {
        return Bots.partida(bot) != null;
    }

    /** Rival vivo más cercano para un bot de partida. */
    public static LivingEntity objetivoPara(Zombie bot) {
        Partida pa = PARTIDA_DE.get(bot.getUUID());
        if (pa == null || pa.estado != Partida.Estado.PELEA) return null;
        Partida.Part yo = pa.part(bot.getUUID());
        LivingEntity mejor = null;
        double dMejor = Double.MAX_VALUE;
        for (Partida.Part o : pa.parts) {
            if (!o.vivo || o.equipo == yo.equipo) continue;
            LivingEntity e = pa.entidad(o);
            if (e == null) continue;
            double d = e.distanceToSqr(bot);
            if (d < dMejor) { dMejor = d; mejor = e; }
        }
        return mejor;
    }

    // ---------- Tick ----------

    public static void tick(MinecraftServer server) {
        servidor = server;
        for (Partida p : new ArrayList<>(PARTIDAS.values())) p.tick();
        if (server.getTickCount() % 20 == 0) {
            emparejar();
            if (config.modoServidor) mantenerLobby(server);
            long ahora = server.overworld().getGameTime();
            INVITACIONES.values().removeIf(i -> ahora - i.momento() > 1200);
        }
    }

    private static void mantenerLobby(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!libre(p.getUUID()) || ESPECTANDO.containsKey(p.getUUID()) || p.isCreative() || p.isSpectator()
                || KitsCustom.editando(p.getUUID())) continue;
            p.getFoodData().setFoodLevel(20);
            // Si alguien se cae del lobby (el mundo es vacío), vuelve arriba.
            if (p.level() == nivelLobby() && p.getY() < config.lobbyY - 20) { irALobby(p); continue; }
            if (p.gameMode() != GameType.ADVENTURE) p.setGameMode(GameType.ADVENTURE);
            if (!esObjeto(p.getInventory().getItem(0), "jugar")) darBarraLobby(p);
        }
    }

    // ---------- Lobby ----------

    public static void irALobby(ServerPlayer p) {
        asegurarLobby();
        ESPECTANDO.remove(p.getUUID());
        if (p.isPassenger()) p.stopRiding();
        p.closeContainer();
        PracticaComandos.curar(p);
        p.setGameMode(config.modoServidor ? GameType.ADVENTURE : GameType.SURVIVAL);
        if (config.modoServidor) darBarraLobby(p);
        ServerLevel nivel = nivelLobby();
        Vec3 pos = posLobby(nivel);
        p.teleportTo(nivel, pos.x, pos.y, pos.z, Set.of(), config.lobbyYaw, config.lobbyPitch, false);
    }

    static ServerLevel nivelLobby() {
        if (!config.lobbyDimension.isEmpty()) {
            Identifier id = Identifier.tryParse(config.lobbyDimension);
            if (id != null) {
                ServerLevel s = servidor.getLevel(ResourceKey.create(Registries.DIMENSION, id));
                if (s != null) return s;
            }
        }
        return servidor.overworld();
    }

    static Vec3 posLobby(ServerLevel nivel) {
        if (!config.lobbyDimension.isEmpty()) return new Vec3(config.lobbyX, config.lobbyY, config.lobbyZ);
        nivel.getChunk(0, 0); // si el chunk no está cargado la altura sale en el fondo del mundo (vacío)
        int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        if (y <= nivel.getMinY() + 1) y = 100;
        return new Vec3(0.5, y, 0.5);
    }

    /**
     * Si no hay lobby (o donde está guardado no hay suelo), lo construye solo: en el spawn del mundo normal,
     * encima del suelo (pensado para superplano; en un mundo vacío lo hace a y=100).
     */
    static void asegurarLobby() {
        if (servidor == null) return;
        ServerLevel nivel = nivelLobby();
        if (!config.lobbyDimension.isEmpty()) {
            BlockPos pie = BlockPos.containing(config.lobbyX, config.lobbyY, config.lobbyZ);
            nivel.getChunk(pie.getX() >> 4, pie.getZ() >> 4);
            boolean haySuelo = false;
            for (int i = 1; i <= 4 && !haySuelo; i++) haySuelo = !nivel.getBlockState(pie.below(i)).isAir();
            if (haySuelo) return;
            DiesIraePractica.LOGGER.warn("El lobby guardado no tiene suelo: se construye uno ahí");
            Vec3 sp = Lobby.construir(nivel, pie);
            fijarLobby(nivel, sp, 180f);
            return;
        }
        ServerLevel ow = servidor.overworld();
        for (int cx = -3; cx <= 2; cx++) for (int cz = -3; cz <= 2; cz++) ow.getChunk(cx, cz);
        int y = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        if (y <= ow.getMinY() + 1) y = 100;
        Vec3 sp = Lobby.construir(ow, new BlockPos(0, y, 0));
        fijarLobby(ow, sp, 180f);
        DiesIraePractica.LOGGER.info("Lobby construido automáticamente en 0 {} 0", y);
    }

    public static void fijarLobby(ServerLevel nivel, Vec3 pos, float yaw) {
        config.lobbyDimension = nivel.dimension().identifier().toString();
        config.lobbyX = pos.x;
        config.lobbyY = pos.y;
        config.lobbyZ = pos.z;
        config.lobbyYaw = yaw;
        config.lobbyPitch = 0;
        config.save();
    }

    public static void fijarLobby(ServerPlayer p) {
        config.lobbyDimension = p.level().dimension().identifier().toString();
        config.lobbyX = p.getX();
        config.lobbyY = p.getY();
        config.lobbyZ = p.getZ();
        config.lobbyYaw = p.getYRot();
        config.lobbyPitch = p.getXRot();
        config.save();
    }

    static void darBarraLobby(ServerPlayer p) {
        var inv = p.getInventory();
        inv.clearContent();
        inv.setItem(0, objeto(Items.IRON_SWORD, "jugar", "Jugar (sin ranking)", ChatFormatting.GREEN, "Clic derecho: elige modo y 1v1 a 5v5"));
        inv.setItem(1, objeto(Items.DIAMOND_SWORD, "ranked", "Ranked", ChatFormatting.AQUA, "Clic derecho: cola con ELO"));
        inv.setItem(2, objeto(Items.ZOMBIE_HEAD, "bots", "Contra bots", ChatFormatting.GOLD, "Clic derecho: pelea contra un bot (nivel 1-4)"));
        inv.setItem(4, objeto(Items.BOOK, "stats", "Tus estadísticas", ChatFormatting.YELLOW, "ELO, victorias y mejor combo"));
        inv.setItem(5, objeto(Items.CHEST, "kits", "Editar kits", ChatFormatting.GOLD, "Clic derecho: ordena tus kits a tu gusto"));
        inv.setItem(6, objeto(Items.ENDER_EYE, "espectar", "Ver partidas", ChatFormatting.LIGHT_PURPLE, "Mira una partida en curso"));
        if (COLA_DE.containsKey(p.getUUID()))
            inv.setItem(8, objeto(Items.BARRIER, "salir_cola", "Salir de la cola", ChatFormatting.RED, "Clic derecho para salir"));
        inv.setSelectedSlot(0);
        p.inventoryMenu.broadcastChanges();
    }

    static ItemStack objeto(Item item, String accion, String nombre, ChatFormatting color, String... lore) {
        ItemStack st = new ItemStack(item);
        st.set(DataComponents.CUSTOM_NAME, Component.literal(nombre).withStyle(s -> s.withItalic(false).withColor(color).withBold(true)));
        List<Component> lineas = new ArrayList<>();
        for (String l : lore) lineas.add(Component.literal(l).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        st.set(DataComponents.LORE, new ItemLore(lineas));
        CompoundTag tag = new CompoundTag();
        tag.putString(CLAVE_OBJETO, accion);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return st;
    }

    static String accion(ItemStack st) {
        CustomData d = st.get(DataComponents.CUSTOM_DATA);
        if (d == null) return null;
        CompoundTag t = d.copyTag();
        return t.contains(CLAVE_OBJETO) ? t.getStringOr(CLAVE_OBJETO, "") : null;
    }

    static boolean esObjeto(ItemStack st, String accion) {
        return accion.equals(accion(st));
    }

    /** Clic derecho con un objeto del lobby. */
    public static boolean usarObjeto(ServerPlayer p, ItemStack st) {
        String a = accion(st);
        if (a == null) return false;
        switch (a) {
            case "jugar" -> Menus.colas(p, false);
            case "ranked" -> Menus.colas(p, true);
            case "bots" -> Menus.bots(p);
            case "stats" -> Menus.estadisticas(p, p.getUUID(), p.getGameProfile().name());
            case "espectar" -> Menus.partidas(p);
            case "salir_cola" -> salirCola(p, true);
            case "kits" -> Menus.kits(p);
            default -> { return false; }
        }
        return true;
    }

    // ---------- Colas ----------

    public static void entrarCola(ServerPlayer p, Modo m, boolean ranked, int tamano) {
        if (!libre(p.getUUID())) { aviso(p, "Ya estás en una partida."); return; }
        salirCola(p, false);
        ESPECTANDO.remove(p.getUUID());
        String clave = claveCola(m, ranked, tamano);
        COLAS.computeIfAbsent(clave, k -> new ArrayList<>()).add(p.getUUID());
        COLA_DE.put(p.getUUID(), clave);
        int en = COLAS.get(clave).size();
        p.sendSystemMessage(Component.literal("En cola: " + m.nombre + " " + tamano + "v" + tamano + (ranked ? " ranked" : "")
            + " (" + en + "/" + (tamano * 2) + "). ").withStyle(ChatFormatting.GREEN)
            .append(Component.literal("[Salir]").withStyle(s -> s.withColor(ChatFormatting.RED).withClickEvent(new ClickEvent.RunCommand("/salircola")))));
        if (config.modoServidor) darBarraLobby(p);
        emparejar();
    }

    public static void salirCola(ServerPlayer p, boolean avisar) {
        String clave = COLA_DE.remove(p.getUUID());
        if (clave != null) {
            List<UUID> cola = COLAS.get(clave);
            if (cola != null) cola.remove(p.getUUID());
            if (avisar) p.sendSystemMessage(Component.literal("Saliste de la cola.").withStyle(ChatFormatting.YELLOW));
            if (config.modoServidor && libre(p.getUUID())) darBarraLobby(p);
        } else if (avisar) {
            aviso(p, "No estás en ninguna cola.");
        }
    }

    public static int enCola(Modo m, boolean ranked, int tamano) {
        List<UUID> c = COLAS.get(claveCola(m, ranked, tamano));
        return c == null ? 0 : c.size();
    }

    private static void emparejar() {
        if (servidor == null) return;
        for (Map.Entry<String, List<UUID>> e : COLAS.entrySet()) {
            List<UUID> cola = e.getValue();
            cola.removeIf(id -> servidor.getPlayerList().getPlayer(id) == null || !libre(id));
            String[] partes = e.getKey().split(":");
            Modo m = Modo.deId(partes[0]);
            boolean ranked = partes[1].equals("ranked");
            int t = Integer.parseInt(partes[2]);
            if (m == null) {
                // El kit custom se borró: se vacía su cola.
                for (UUID id : cola) COLA_DE.remove(id);
                cola.clear();
                continue;
            }
            while (cola.size() >= t * 2) {
                int slot = arenaLibre();
                if (slot < 0) return;
                List<UUID> elegidos = new ArrayList<>(cola.subList(0, t * 2));
                cola.removeAll(elegidos);
                for (UUID id : elegidos) COLA_DE.remove(id);
                List<List<UUID>> equipos = repartir(elegidos, m, ranked);
                Partida.nueva(slot, m, ranked, t, equipos, null, 0);
            }
        }
    }

    /** Ranked: equipos parejos por ELO (reparto en serpiente). Sin ranking: al azar. */
    private static List<List<UUID>> repartir(List<UUID> jugadores, Modo m, boolean ranked) {
        List<UUID> orden = new ArrayList<>(jugadores);
        if (ranked) orden.sort(Comparator.comparingInt((UUID id) -> Estadisticas.de(id, null).de(m).elo).reversed());
        else Collections.shuffle(orden);
        List<List<UUID>> equipos = List.of(new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < orden.size(); i++) {
            int ronda = i / 2, pos = i % 2;
            int equipo = ranked ? ((ronda % 2 == 0) ? pos : 1 - pos) : pos;
            equipos.get(equipo).add(orden.get(i));
        }
        return equipos;
    }

    static int arenaLibre() {
        for (int i = 0; i < Math.min(config.maxArenas, ARENAS_OCUPADAS.length); i++) if (!ARENAS_OCUPADAS[i]) return i;
        return -1;
    }

    // ---------- Bots y duelos ----------

    public static void contraBot(ServerPlayer p, Modo m, int nivel, int cantidad) {
        if (!libre(p.getUUID())) { aviso(p, "Ya estás en una partida."); return; }
        int slot = arenaLibre();
        if (slot < 0) { aviso(p, "No hay arenas libres, prueba en un momento."); return; }
        salirCola(p, false);
        ESPECTANDO.remove(p.getUUID());
        List<List<UUID>> equipos = List.of(new ArrayList<>(List.of(p.getUUID())), new ArrayList<>());
        Partida.nueva(slot, m, false, Math.max(1, cantidad), equipos, Nivel.de(nivel), cantidad);
    }

    /** Bots contra bots, para mirar (y para la prueba en CI). */
    public static Partida exhibicion(Modo m, int tamano, int nivel) {
        int slot = arenaLibre();
        if (slot < 0) return null;
        List<List<UUID>> equipos = List.of(new ArrayList<>(), new ArrayList<>());
        return Partida.nueva(slot, m, false, tamano, equipos, Nivel.de(nivel), -tamano);
    }

    public static void invitar(ServerPlayer de, ServerPlayer a, Modo m) {
        if (de == a) { aviso(de, "No puedes retarte a ti mismo."); return; }
        if (!libre(de.getUUID()) || !libre(a.getUUID())) { aviso(de, "Uno de los dos está en una partida."); return; }
        INVITACIONES.put(a.getUUID(), new Invitacion(de.getUUID(), de.getGameProfile().name(), m, de.level().getGameTime()));
        String nombre = de.getGameProfile().name();
        a.sendSystemMessage(Component.literal(nombre + " te reta a un duelo de " + m.nombre + ". ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal("[Aceptar]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand("/duelo aceptar " + nombre)))));
        de.sendSystemMessage(Component.literal("Reto enviado a " + a.getGameProfile().name() + " (1 minuto para aceptar).").withStyle(ChatFormatting.GREEN));
    }

    public static void aceptar(ServerPlayer p, ServerPlayer de) {
        Invitacion inv = INVITACIONES.get(p.getUUID());
        if (inv == null || !inv.de().equals(de.getUUID())) { aviso(p, "No tienes un reto de " + de.getGameProfile().name() + "."); return; }
        INVITACIONES.remove(p.getUUID());
        if (!libre(p.getUUID()) || !libre(de.getUUID())) { aviso(p, "Uno de los dos está en una partida."); return; }
        int slot = arenaLibre();
        if (slot < 0) { aviso(p, "No hay arenas libres, prueba en un momento."); return; }
        salirCola(p, false);
        salirCola(de, false);
        Partida.nueva(slot, inv.modo(), false, 1, List.of(new ArrayList<>(List.of(de.getUUID())), new ArrayList<>(List.of(p.getUUID()))), null, 0);
    }

    public static void espectar(ServerPlayer p, Partida pa) {
        if (!libre(p.getUUID())) { aviso(p, "Estás en una partida."); return; }
        salirCola(p, false);
        ESPECTANDO.put(p.getUUID(), pa);
        p.closeContainer();
        p.getInventory().clearContent();
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(pa.mundo, pa.centro.getX() + 0.5, pa.centro.getY() + pa.bioma.relieve + 8, pa.centro.getZ() - pa.radio + 2, Set.of(), 0, 30, false);
        p.sendSystemMessage(Component.literal("Mirando la partida. Escribe /lobby para volver.").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ---------- Eventos ----------

    /** Devuelve false para cancelar el daño. */
    public static boolean permitirDano(LivingEntity victima, Entity atacante) {
        if (victima instanceof Player p && protegido(p)) return false;
        Partida pv = PARTIDA_DE.get(victima.getUUID());
        if (pv != null && pv.estado != Partida.Estado.PELEA) return false;
        if (pv != null && atacante != null) {
            Partida pa = PARTIDA_DE.get(atacante.getUUID());
            if (pa == pv) {
                Partida.Part a = pv.part(atacante.getUUID()), v = pv.part(victima.getUUID());
                if (a != null && v != null && (a.equipo == v.equipo || !a.vivo)) return false;
            }
        }
        // Atacante de partida contra alguien de fuera (o al revés): no.
        if (atacante != null && pv != PARTIDA_DE.get(atacante.getUUID()) && (pv != null || PARTIDA_DE.containsKey(atacante.getUUID()))) return false;
        return true;
    }

    public static void alRecibirDano(LivingEntity victima, Entity atacante, float dano) {
        COMBO.put(victima.getUUID(), 0);
        if (atacante == null || atacante == victima) return;
        int combo = COMBO.merge(atacante.getUUID(), 1, Integer::sum);
        Partida pa = PARTIDA_DE.get(victima.getUUID());
        if (pa != null && pa == PARTIDA_DE.get(atacante.getUUID())) {
            Partida.Part a = pa.part(atacante.getUUID());
            if (a != null) {
                a.golpes++;
                a.dano += dano;
                a.comboMax = Math.max(a.comboMax, combo);
            }
        }
        if (atacante instanceof ServerPlayer sp && combo >= 2) {
            ChatFormatting c = combo >= 6 ? ChatFormatting.DARK_RED : combo >= 4 ? ChatFormatting.RED : ChatFormatting.GOLD;
            sp.sendSystemMessage(Component.literal("Combo ×" + combo).withStyle(c, ChatFormatting.BOLD), true);
        }
    }

    /** true si la muerte la manejó la práctica (no hay que morir de verdad). */
    public static boolean alMorir(LivingEntity e, Entity asesino) {
        Partida pa = PARTIDA_DE.get(e.getUUID());
        if (pa == null) return false;
        pa.eliminar(pa.part(e.getUUID()), asesino);
        return true;
    }

    public static void alDesconectar(ServerPlayer p) {
        KitsCustom.olvidar(p);
        salirCola(p, false);
        ESPECTANDO.remove(p.getUUID());
        INVITACIONES.remove(p.getUUID());
        COMBO.remove(p.getUUID());
        Partida pa = PARTIDA_DE.get(p.getUUID());
        if (pa != null) {
            Partida.Part yo = pa.part(p.getUUID());
            if (yo != null && yo.vivo && pa.estado != Partida.Estado.FIN) {
                pa.difundir(Component.literal(yo.nombre + " se desconectó.").withStyle(ChatFormatting.GRAY));
                pa.eliminar(yo, null);
            }
            PARTIDA_DE.remove(p.getUUID());
        }
    }

    public static void alEntrar(ServerPlayer p) {
        if (config.modoServidor || p.level().dimension() == DIM_ARENAS) irALobby(p);
    }

    // ---------- Utilidades ----------

    static void aviso(ServerPlayer p, String texto) {
        p.sendSystemMessage(Component.literal(texto).withStyle(ChatFormatting.RED));
    }

    static void titulo(ServerPlayer p, Component titulo, Component sub, int entra, int queda, int sale) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(entra, queda, sale));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(titulo));
    }

    // =====================================================================
    // Partida
    // =====================================================================

    public static final class Partida {
        enum Estado { CUENTA, PELEA, FIN }

        static final class Part {
            final UUID id;
            final String nombre;
            final boolean bot;
            final int equipo;
            boolean vivo = true;
            int golpes, comboMax, kills;
            float dano;
            Vec3 spawn;
            float yaw;
            /** Dónde estaba antes de la partida (si no es el servidor de práctica, vuelve ahí). */
            ResourceKey<Level> origenDim;
            Vec3 origen;

            Part(UUID id, String nombre, boolean bot, int equipo) {
                this.id = id;
                this.nombre = nombre;
                this.bot = bot;
                this.equipo = equipo;
            }
        }

        final String id;
        final int slot;
        final Modo modo;
        final boolean ranked;
        final int tamano;
        final ServerLevel mundo;
        final BlockPos centro;
        final int radio;
        final List<Part> parts = new ArrayList<>();
        final Nivel nivelBots;
        final Arena.Bioma bioma;
        Estado estado = Estado.CUENTA;
        int ticks;
        int ganador = -2;
        private final List<PlayerTeam> equiposMarcador = new ArrayList<>();

        private Partida(int slot, Modo modo, boolean ranked, int tamano, ServerLevel mundo, Nivel nivelBots) {
            this.id = Integer.toString(siguienteId++);
            this.slot = slot;
            this.modo = modo;
            this.ranked = ranked;
            this.tamano = tamano;
            this.mundo = mundo;
            // 1v1: 51x51 (pedido 50x50); cada jugador más por equipo suma 2 bloques de radio.
            this.radio = RADIO_BASE + 2 * (tamano - 1);
            this.centro = new BlockPos(slot * 256, 100, 0);
            this.nivelBots = nivelBots;
            Arena.Bioma[] b = Arena.Bioma.NATURALES;
            this.bioma = b[mundo.getRandom().nextInt(b.length)];
        }

        /**
         * @param bots >0: bots que se suman al equipo 1; <0: exhibición con -bots en cada equipo.
         */
        static Partida nueva(int slot, Modo modo, boolean ranked, int tamano, List<List<UUID>> equipos, Nivel nivelBots, int bots) {
            ServerLevel mundo = servidor.getLevel(DIM_ARENAS);
            if (mundo == null) mundo = servidor.overworld();
            Partida pa = new Partida(slot, modo, ranked, tamano, mundo, nivelBots);
            ARENAS_OCUPADAS[slot] = true;
            PARTIDAS.put(pa.id, pa);
            pa.forzarChunks(true);
            Arena.limpiar(mundo, pa.centro, Math.max(pa.radio, RADIO_ANTERIOR[slot]));
            if (RADIO_ANTERIOR[slot] > pa.radio) Arena.vaciar(mundo, pa.centro, RADIO_ANTERIOR[slot]);
            Arena.construir(mundo, pa.centro, pa.radio, pa.bioma, servidor.overworld().getRandom().nextLong());
            RADIO_ANTERIOR[slot] = pa.radio;
            for (int e = 0; e < 2; e++) {
                for (UUID u : equipos.get(e)) {
                    ServerPlayer p = servidor.getPlayerList().getPlayer(u);
                    if (p != null) {
                        Part part = new Part(u, p.getGameProfile().name(), false, e);
                        part.origenDim = p.level().dimension();
                        part.origen = p.position();
                        pa.parts.add(part);
                    }
                }
            }
            int botsPorEquipo1 = bots > 0 ? bots : 0;
            int botsExhibicion = bots < 0 ? -bots : 0;
            for (int e = 0; e < 2; e++) {
                int n = e == 1 ? botsPorEquipo1 + botsExhibicion : botsExhibicion;
                for (int i = 0; i < n; i++) pa.parts.add(new Part(null, null, true, e));
            }
            pa.colocar();
            return pa;
        }

        private void colocar() {
            Scoreboard sb = servidor.getScoreboard();
            net.minecraft.world.scores.TeamColor[] colores = {net.minecraft.world.scores.TeamColor.RED, net.minecraft.world.scores.TeamColor.BLUE};
            for (int e = 0; e < 2; e++) {
                String nombre = "dip" + id + (e == 0 ? "r" : "a");
                PlayerTeam viejo = sb.getPlayerTeam(nombre);
                if (viejo != null) sb.removePlayerTeam(viejo);
                PlayerTeam t = sb.addPlayerTeam(nombre);
                t.setColor(java.util.Optional.of(colores[e]));
                t.setAllowFriendlyFire(false);
                t.setSeeFriendlyInvisibles(true);
                equiposMarcador.add(t);
            }
            int[] indice = {0, 0};
            int[] total = {0, 0};
            for (Part p : parts) total[p.equipo]++;
            List<Part> nuevos = new ArrayList<>();
            for (Part p : new ArrayList<>(parts)) {
                int i = indice[p.equipo]++;
                double dz = (i - (total[p.equipo] - 1) / 2.0) * 2.5;
                double x = centro.getX() + 0.5 + (p.equipo == 0 ? -(radio - 4) : (radio - 4));
                float yaw = p.equipo == 0 ? -90f : 90f;
                int bx = (int) Math.floor(x), bz = (int) Math.floor(centro.getZ() + 0.5 + dz);
                Vec3 pos = new Vec3(x, Arena.suelo(mundo, bx, bz, centro, bioma), centro.getZ() + 0.5 + dz);
                if (p.bot) {
                    Zombie z = Bots.crear(mundo, pos, yaw, modo.estiloBot, nivelBots == null ? Nivel.de(2) : nivelBots, null, modo.escudo, id);
                    z.setNoAi(true);
                    Part real = new Part(z.getUUID(), z.getCustomName() == null ? "Bot" : z.getCustomName().getString(), true, p.equipo);
                    real.spawn = pos;
                    real.yaw = yaw;
                    parts.remove(p);
                    nuevos.add(real);
                    PARTIDA_DE.put(z.getUUID(), this);
                    sb.addPlayerToTeam(z.getScoreboardName(), equiposMarcador.get(p.equipo));
                } else {
                    p.spawn = pos;
                    p.yaw = yaw;
                    ServerPlayer sp = servidor.getPlayerList().getPlayer(p.id);
                    if (sp == null) { p.vivo = false; continue; }
                    PARTIDA_DE.put(p.id, this);
                    ESPECTANDO.remove(p.id);
                    sp.closeContainer();
                    if (sp.isPassenger()) sp.stopRiding();
                    sp.setGameMode(GameType.SURVIVAL);
                    PracticaComandos.curar(sp);
                    KitsCustom.EDITANDO.remove(sp.getUUID());
                    List<String> faltan = Kits.dar(sp, modo);
                    sp.teleportTo(mundo, pos.x, pos.y, pos.z, Set.of(), yaw, 0, false);
                    sb.addPlayerToTeam(sp.getScoreboardName(), equiposMarcador.get(p.equipo));
                    if (!faltan.isEmpty())
                        sp.sendSystemMessage(Component.literal("Este servidor no tiene: " + String.join(", ", faltan) + ".").withStyle(ChatFormatting.GRAY));
                }
            }
            parts.addAll(nuevos);
            difundir(descripcion());
        }

        private Component descripcion() {
            MutableComponent c = Component.literal(modo.nombre + " " + tamano + "v" + tamano + (ranked ? " ranked" : "") + " · " + bioma.nombre + ": ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            for (int e = 0; e < 2; e++) {
                if (e == 1) c.append(Component.literal(" vs ").withStyle(ChatFormatting.WHITE));
                List<String> nombres = new ArrayList<>();
                for (Part p : parts) if (p.equipo == e) {
                    String n = p.nombre;
                    if (ranked && !p.bot) n += " (" + Estadisticas.de(p.id, null).de(modo).elo + ")";
                    nombres.add(n);
                }
                c.append(Component.literal(String.join(", ", nombres)).withStyle(e == 0 ? ChatFormatting.RED : ChatFormatting.BLUE));
            }
            return c;
        }

        /** Mantiene cargada la arena aunque no haya jugadores cerca (exhibiciones de bots). */
        void forzarChunks(boolean si) {
            int r = radio + 2;
            for (int cx = (centro.getX() - r) >> 4; cx <= (centro.getX() + r) >> 4; cx++)
                for (int cz = (centro.getZ() - r) >> 4; cz <= (centro.getZ() + r) >> 4; cz++)
                    mundo.setChunkForced(cx, cz, si);
        }

        Part part(UUID u) {
            for (Part p : parts) if (u.equals(p.id)) return p;
            return null;
        }

        boolean vivo(UUID u) {
            Part p = part(u);
            return p != null && p.vivo;
        }

        LivingEntity entidad(Part p) {
            if (p.bot) return mundo.getEntity(p.id) instanceof LivingEntity l ? l : null;
            return servidor.getPlayerList().getPlayer(p.id);
        }

        List<ServerPlayer> jugadores() {
            List<ServerPlayer> l = new ArrayList<>();
            for (Part p : parts) {
                if (p.bot || PARTIDA_DE.get(p.id) != this) continue;
                ServerPlayer sp = servidor.getPlayerList().getPlayer(p.id);
                if (sp != null) l.add(sp);
            }
            for (Map.Entry<UUID, Partida> e : ESPECTANDO.entrySet()) {
                if (e.getValue() != this) continue;
                ServerPlayer sp = servidor.getPlayerList().getPlayer(e.getKey());
                if (sp != null) l.add(sp);
            }
            return l;
        }

        void difundir(Component c) {
            for (ServerPlayer p : jugadores()) p.sendSystemMessage(c);
        }

        void tick() {
            ticks++;
            switch (estado) {
                case CUENTA -> tickCuenta();
                case PELEA -> tickPelea();
                case FIN -> { if (ticks >= 80) cerrar(); }
            }
        }

        private void tickCuenta() {
            int total = Math.max(1, config.cuentaAtras) * 20;
            // Quietos en su sitio durante la cuenta atrás.
            for (Part p : parts) {
                LivingEntity e = entidad(p);
                if (e instanceof ServerPlayer sp && sp.position().distanceToSqr(p.spawn) > 0.25)
                    sp.teleportTo(mundo, p.spawn.x, p.spawn.y, p.spawn.z, Set.of(), sp.getYRot(), sp.getXRot(), false);
            }
            if ((ticks - 1) % 20 == 0) {
                int seg = (total - ticks + 1) / 20 + 1;
                for (ServerPlayer sp : jugadores()) {
                    titulo(sp, Component.literal(Integer.toString(seg)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        Component.literal(modo.nombre + " " + tamano + "v" + tamano + " · " + bioma.nombre).withStyle(ChatFormatting.GRAY), 0, 25, 0);
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 1f, 1f);
                }
            }
            if (ticks >= total) {
                estado = Estado.PELEA;
                ticks = 0;
                for (Part p : parts) if (p.bot && entidad(p) instanceof Zombie z) z.setNoAi(false);
                for (ServerPlayer sp : jugadores()) {
                    titulo(sp, Component.literal("¡Pelea!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.empty(), 0, 20, 10);
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 0.6f, 1.2f);
                }
            }
        }

        private void tickPelea() {
            for (Part p : parts) {
                if (!p.vivo) continue;
                LivingEntity e = entidad(p);
                if (e == null || !e.isAlive()) eliminar(p, null);
            }
            if (estado != Estado.PELEA) return;
            if (ticks >= config.duracionMaxima * 20) {
                // Se acabó el tiempo: gana el equipo con más vida total.
                float[] vida = {0, 0};
                for (Part p : parts) if (p.vivo && entidad(p) != null) vida[p.equipo] += entidad(p).getHealth();
                difundir(Component.literal("¡Se acabó el tiempo!").withStyle(ChatFormatting.YELLOW));
                terminar(vida[0] == vida[1] ? -1 : vida[0] > vida[1] ? 0 : 1);
            }
        }

        void eliminar(Part p, Entity asesino) {
            if (p == null || !p.vivo) return;
            p.vivo = false;
            Part k = asesino == null ? null : part(asesino.getUUID());
            if (k != null && k != p) k.kills++;
            difundir(Component.literal(p.nombre).withStyle(p.equipo == 0 ? ChatFormatting.RED : ChatFormatting.BLUE)
                .append(Component.literal(k != null ? " fue eliminado por " : " fue eliminado.").withStyle(ChatFormatting.GRAY))
                .append(k != null ? Component.literal(k.nombre).withStyle(k.equipo == 0 ? ChatFormatting.RED : ChatFormatting.BLUE) : Component.empty()));
            LivingEntity e = entidad(p);
            if (p.bot) {
                if (e instanceof Zombie z) Bots.despawn(z);
            } else if (e instanceof ServerPlayer sp) {
                PracticaComandos.curar(sp);
                sp.getInventory().clearContent();
                sp.setGameMode(GameType.SPECTATOR);
                titulo(sp, Component.literal("Eliminado").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    Component.literal("Escribe /lobby para salir").withStyle(ChatFormatting.GRAY), 5, 40, 10);
            }
            boolean[] quedan = {false, false};
            for (Part o : parts) if (o.vivo) quedan[o.equipo] = true;
            if (!quedan[0] || !quedan[1]) terminar(quedan[0] ? 0 : quedan[1] ? 1 : -1);
        }

        void terminar(int ganador) {
            if (estado == Estado.FIN) return;
            estado = Estado.FIN;
            ticks = 0;
            this.ganador = ganador;
            boolean conBots = false;
            for (Part p : parts) if (p.bot) conBots = true;

            // ELO y estadísticas (las partidas con bots no cuentan).
            Map<UUID, Integer> cambios = new HashMap<>();
            if (!conBots) {
                double[] media = {0, 0};
                int[] n = {0, 0};
                for (Part p : parts) { media[p.equipo] += Estadisticas.de(p.id, p.nombre).de(modo).elo; n[p.equipo]++; }
                for (int e = 0; e < 2; e++) media[e] = n[e] == 0 ? Estadisticas.ELO_INICIAL : media[e] / n[e];
                for (Part p : parts) {
                    Estadisticas.DeModo st = Estadisticas.de(p.id, p.nombre).de(modo);
                    double resultado = ganador == -1 ? 0.5 : ganador == p.equipo ? 1 : 0;
                    if (ranked) {
                        int cambio = Estadisticas.cambioElo(media[p.equipo], media[1 - p.equipo], resultado, config.factorK);
                        st.elo = Math.max(0, st.elo + cambio);
                        cambios.put(p.id, cambio);
                    }
                    if (ganador == -1) st.empates++;
                    else if (ganador == p.equipo) {
                        st.victorias++;
                        if (tamano > 1) st.victoriasEquipo++;
                        st.racha++;
                        st.mejorRacha = Math.max(st.mejorRacha, st.racha);
                    } else {
                        st.derrotas++;
                        if (tamano > 1) st.derrotasEquipo++;
                        st.racha = 0;
                    }
                    st.kills += p.kills;
                    if (!p.vivo) st.muertes++;
                    st.mejorCombo = Math.max(st.mejorCombo, p.comboMax);
                }
                Estadisticas.guardar();
            }

            // Resumen.
            difundir(Component.literal("──────── Resultado ────────").withStyle(ChatFormatting.DARK_GRAY));
            difundir(ganador == -1 ? Component.literal("Empate").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                : Component.literal("Gana el equipo " + (ganador == 0 ? "rojo" : "azul")).withStyle(ganador == 0 ? ChatFormatting.RED : ChatFormatting.BLUE, ChatFormatting.BOLD));
            for (Part p : parts) {
                LivingEntity e = entidad(p);
                String vida = p.vivo && e != null ? String.format("%.1f❤", e.getHealth() / 2f) : "muerto";
                MutableComponent linea = Component.literal(" " + p.nombre).withStyle(p.equipo == 0 ? ChatFormatting.RED : ChatFormatting.BLUE)
                    .append(Component.literal(String.format("  %s · %d golpes · %.0f daño · combo máx %d · %d kills",
                        vida, p.golpes, p.dano, p.comboMax, p.kills)).withStyle(ChatFormatting.GRAY));
                Integer cambio = cambios.get(p.id);
                if (cambio != null) {
                    int elo = Estadisticas.de(p.id, null).de(modo).elo;
                    linea.append(Component.literal(String.format("  ELO %d (%s%d)", elo, cambio >= 0 ? "+" : "", cambio))
                        .withStyle(cambio >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
                }
                difundir(linea);
            }
            for (Part p : parts) {
                if (p.bot) continue;
                ServerPlayer sp = servidor.getPlayerList().getPlayer(p.id);
                if (sp == null || PARTIDA_DE.get(p.id) != this) continue;
                boolean gano = ganador == p.equipo;
                titulo(sp, Component.literal(ganador == -1 ? "Empate" : gano ? "¡Victoria!" : "Derrota")
                        .withStyle(gano ? ChatFormatting.GOLD : ChatFormatting.RED, ChatFormatting.BOLD),
                    Component.literal("Combo máximo: " + p.comboMax).withStyle(ChatFormatting.GRAY), 5, 50, 15);
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), gano ? SoundEvents.PLAYER_LEVELUP : SoundEvents.WITHER_SPAWN,
                    SoundSource.MASTER, gano ? 1f : 0.4f, 1f);
                if (conBots && nivelBots != null) {
                    String cmd = "/bots " + modo.id() + " " + nivelBots.numero();
                    MutableComponent botones = Component.literal("[Revancha]").withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand(cmd)));
                    if (nivelBots.numero() < 4) {
                        String sube = "/bots " + modo.id() + " " + (nivelBots.numero() + 1);
                        botones.append(Component.literal("  [Subir de nivel]").withStyle(s -> s.withColor(ChatFormatting.RED).withBold(true)
                            .withClickEvent(new ClickEvent.RunCommand(sube))));
                    }
                    sp.sendSystemMessage(botones);
                }
                // Que no se muera ni pierda vida mientras espera a salir.
                PracticaComandos.curar(sp);
            }
            for (Part p : parts) if (p.bot && entidad(p) instanceof Zombie z) z.setNoAi(true);
        }

        /** Saca a todos, limpia la arena y la deja libre. */
        void cerrar() {
            if (estado != Estado.FIN) terminar(-1);
            for (Part p : parts) {
                if (p.bot) {
                    if (entidad(p) instanceof Zombie z) Bots.despawn(z);
                    PARTIDA_DE.remove(p.id);
                    continue;
                }
                if (PARTIDA_DE.get(p.id) != this) continue;
                PARTIDA_DE.remove(p.id);
                COMBO.remove(p.id);
                ServerPlayer sp = servidor.getPlayerList().getPlayer(p.id);
                if (sp != null) volver(sp, p);
            }
            for (Map.Entry<UUID, Partida> e : new ArrayList<>(ESPECTANDO.entrySet())) {
                if (e.getValue() != this) continue;
                ServerPlayer sp = servidor.getPlayerList().getPlayer(e.getKey());
                ESPECTANDO.remove(e.getKey());
                if (sp != null) irALobby(sp);
            }
            Scoreboard sb = servidor.getScoreboard();
            for (PlayerTeam t : equiposMarcador) if (sb.getPlayerTeam(t.getName()) != null) sb.removePlayerTeam(t);
            Arena.limpiar(mundo, centro, radio);
            forzarChunks(false);
            ARENAS_OCUPADAS[slot] = false;
            PARTIDAS.remove(id);
        }

        private void volver(ServerPlayer sp, Part p) {
            if (config.modoServidor || p.origen == null) {
                irALobby(sp);
                return;
            }
            PracticaComandos.curar(sp);
            sp.getInventory().clearContent();
            sp.setGameMode(GameType.SURVIVAL);
            ServerLevel s = servidor.getLevel(p.origenDim);
            if (s == null) s = servidor.overworld();
            sp.teleportTo(s, p.origen.x, p.origen.y, p.origen.z, Set.of(), sp.getYRot(), sp.getXRot(), false);
        }
    }

    /** Lo que se ve en los menús de espectar. */
    static List<Partida> partidasEnCurso() {
        List<Partida> l = new ArrayList<>();
        for (Partida p : PARTIDAS.values()) if (p.estado != Partida.Estado.FIN) l.add(p);
        return l;
    }
}
