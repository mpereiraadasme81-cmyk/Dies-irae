package net.diesirae.episodios;

import net.diesirae.episodios.config.EpisodiosConfig;
import net.diesirae.episodios.config.EpisodiosConfig.Episodio;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ObjectShare;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Nucleo del mod: lleva la cuenta del episodio actual, cambia de episodio cuando se acaba el tiempo,
 * lo anuncia y responde a "que reglas hay ahora".
 *
 * Otros mods de Dies Irae pueden preguntar sin depender de este jar, con el ObjectShare de Fabric Loader:
 * <pre>
 *   Object o = FabricLoader.getInstance().getObjectShare().get("dies-irae:items_custom_activos");
 *   boolean activos = !(o instanceof BooleanSupplier s) || s.getAsBoolean();
 * </pre>
 * Claves: dies-irae:items_custom_activos, dies-irae:pvp_activo, dies-irae:hardcore_activo (BooleanSupplier),
 * dies-irae:episodio (IntSupplier, empieza en 1; 0 = no ha empezado), dies-irae:es_item_custom (Predicate&lt;ItemStack&gt;),
 * dies-irae:caidos (Supplier&lt;Map&lt;UUID, String&gt;&gt;, muertos en hardcore) y dies-irae:quitar_caido (Predicate&lt;UUID&gt;:
 * lo saca de la lista, sin moverlo ni cambiarle el modo de juego; false si no estaba).
 */
public final class Episodios {
    private static final String ARCHIVO_ESTADO = "dies-irae-episodios.json";

    private static final Episodio REGLAS_MUNDO_LIBRE = EpisodiosConfig.sinEpisodiosPorDefecto();

    private static MinecraftServer servidor;
    private static Estado estado = new Estado();
    private static Path rutaEstado;
    private static ServerBossEvent barra;
    /** Avisos de "quedan X minutos" ya enviados en este episodio. */
    private static final Set<Integer> AVISADOS = new HashSet<>();

    private Episodios() {}

    private static EpisodiosConfig cfg() {
        return DiesIraeEpisodios.config();
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Episodios::alArrancar);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            sumarTiempo();
            guardar();
            if (barra != null) barra.removeAllPlayers();
            barra = null;
            servidor = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(Episodios::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> alEntrarJugador(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (barra != null) barra.removePlayer(handler.player);
        });

        ObjectShare share = FabricLoader.getInstance().getObjectShare();
        share.put("dies-irae:items_custom_activos", (BooleanSupplier) () -> actual().itemsCustom);
        share.put("dies-irae:pvp_activo", (BooleanSupplier) () -> actual().pvp);
        share.put("dies-irae:hardcore_activo", (BooleanSupplier) () -> actual().hardcore);
        share.put("dies-irae:episodio", (IntSupplier) () -> activos() && estado.iniciado ? estado.indice + 1 : 0);
        share.put("dies-irae:es_item_custom", (Predicate<ItemStack>) Episodios::esItemCustom);
        share.put("dies-irae:caidos", (Supplier<Map<UUID, String>>) Episodios::caidos);
        share.put("dies-irae:quitar_caido", (Predicate<UUID>) Episodios::quitarCaido);
    }

    // ---------------------------------------------------------------- consultas

    /** false = se juega sin episodios (config episodiosActivados, o este mundo en concreto con mundoSinEpisodios). */
    public static boolean activos() {
        return cfg().episodiosActivados && !estado.mundoSinEpisodios;
    }

    /**
     * Reglas que se aplican ahora. Antes de /episodio iniciar se usan las del primer episodio.
     * Con los episodios desactivados, siempre las de reglasSinEpisodios.
     */
    public static Episodio actual() {
        if (estado.mundoSinEpisodios) return REGLAS_MUNDO_LIBRE;
        if (!activos()) return cfg().reglasSinEpisodios;
        var lista = cfg().episodios;
        int i = Math.max(0, Math.min(estado.indice, lista.size() - 1));
        return lista.get(i);
    }

    public static Estado estado() {
        return estado;
    }

    /** Copia de la lista de muertos en hardcore. */
    public static Map<UUID, String> caidos() {
        Map<UUID, String> copia = new LinkedHashMap<>();
        estado.muertos.forEach((uuid, nombre) -> copia.put(UUID.fromString(uuid), nombre));
        return copia;
    }

    public static boolean quitarCaido(UUID uuid) {
        if (estado.muertos.remove(uuid.toString()) == null) return false;
        guardar();
        return true;
    }

    public static boolean pvp() {
        return actual().pvp;
    }

    public static boolean hardcore() {
        return actual().hardcore;
    }

    public static boolean itemsCustom() {
        return actual().itemsCustom;
    }

    public static boolean netherAbierto() {
        return actual().nether;
    }

    public static boolean endAbierto() {
        return actual().end;
    }

    /** Un objeto es custom si su custom_data tiene una clave con alguno de los prefijos de la config (diesirae_...). */
    public static boolean esItemCustom(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData datos = stack.get(DataComponents.CUSTOM_DATA);
        if (datos == null || datos.isEmpty()) return false;
        for (String clave : datos.copyTag().keySet()) {
            for (String prefijo : cfg().prefijosItemsCustom) {
                if (!prefijo.isEmpty() && clave.startsWith(prefijo)) return true;
            }
        }
        return false;
    }

    /** Milisegundos que le quedan al episodio actual, o -1 si no tiene limite. */
    public static long msRestantes() {
        long dur = actual().duracionMs();
        if (!activos() || !estado.iniciado || dur <= 0 || estado.esperandoSiguiente) return -1;
        return Math.max(0, dur - estado.msTranscurridos);
    }

    // ---------------------------------------------------------------- acciones (comandos)

    public static void iniciar() {
        estado.iniciado = true;
        estado.pausado = false;
        entrar(0, true, true);
    }

    /** Pasa al siguiente episodio habilitado. Devuelve false si no hay ninguno. */
    public static boolean siguiente() {
        int sig = siguienteHabilitado(estado.indice);
        if (sig < 0) return false;
        entrar(sig, true);
        return true;
    }

    /** Salta a un episodio concreto (aunque este pendiente). indice desde 0. */
    public static void irA(int indice) {
        estado.iniciado = true;
        entrar(indice, true);
    }

    public static void pausar(boolean pausa) {
        sumarTiempo();
        estado.pausado = pausa;
        estado.ultimaMarca = System.currentTimeMillis();
        guardar();
        actualizarBarra();
    }

    /** Fija el tiempo que le queda al episodio actual. */
    public static void fijarRestante(long ms) {
        sumarTiempo();
        long dur = actual().duracionMs();
        estado.msTranscurridos = Math.max(0, dur - ms);
        estado.esperandoSiguiente = false;
        AVISADOS.clear();
        for (int min : cfg().avisarMinutosAntes) if (ms <= min * 60_000L) AVISADOS.add(min);
        guardar();
        actualizarBarra();
    }

    public static void recargar() {
        sumarTiempo();
        boolean antes = activos();
        DiesIraeEpisodios.recargarConfig();
        cambioDeModo(antes);
        if (estado.indice >= cfg().episodios.size()) estado.indice = cfg().episodios.size() - 1;
        crearBarra();
        Reglas.alCambiarEpisodio(servidor);
    }

    /** /episodio activar | desactivar: cambia la opcion, la guarda en la config y la aplica al momento. */
    public static void fijarActivos(boolean activar) {
        sumarTiempo();
        boolean antes = activos();
        if (activar) estado.mundoSinEpisodios = false;
        cfg().episodiosActivados = activar;
        cfg().save();
        cambioDeModo(antes);
        crearBarra();
        Reglas.alCambiarEpisodio(servidor);
    }

    /** Al pasar de con episodios a sin ellos (o al reves): el reloj no cuenta el tiempo desactivado y se avisa. */
    private static void cambioDeModo(boolean antes) {
        if (antes == activos()) return;
        estado.ultimaMarca = System.currentTimeMillis();
        guardar();
        if (activos()) {
            difundir(Component.literal("Los episodios vuelven a estar activados.").withStyle(ChatFormatting.GOLD));
            if (estado.iniciado) for (Component linea : resumen(actual(), null)) difundir(linea);
        } else {
            difundir(Component.literal("Los episodios están desactivados: las reglas ya no cambian por fases.")
                .withStyle(ChatFormatting.GOLD));
            for (Component linea : resumen(actual(), null)) difundir(linea);
        }
    }

    // ---------------------------------------------------------------- funcionamiento

    private static void alArrancar(MinecraftServer server) {
        servidor = server;
        rutaEstado = server.getWorldPath(LevelResource.ROOT).resolve(ARCHIVO_ESTADO);
        estado = Estado.cargar(rutaEstado);
        if (estado.indice >= cfg().episodios.size()) estado.indice = cfg().episodios.size() - 1;
        long ahora = System.currentTimeMillis();
        if (activos() && estado.iniciado && !estado.pausado && cfg().contarTiempoConServidorApagado && estado.ultimaMarca > 0) {
            estado.msTranscurridos += Math.max(0, ahora - estado.ultimaMarca);
        }
        estado.ultimaMarca = ahora;
        AVISADOS.clear();
        long restante = msRestantes();
        if (restante >= 0) {
            for (int min : cfg().avisarMinutosAntes) if (restante <= min * 60_000L) AVISADOS.add(min);
        }
        crearBarra();
        guardar();
        if (!activos()) DiesIraeEpisodios.LOGGER.info("Episodios desactivados (episodiosActivados=false)");
        else DiesIraeEpisodios.LOGGER.info("Episodios: {} ({})", estado.iniciado ? actual().nombre : "sin empezar",
            estado.iniciado ? formatear(msRestantes()) : "usa /episodio iniciar");
    }

    private static void tick(MinecraftServer server) {
        mostrarPendientes(server);
        if (server.getTickCount() % 20 != 0) return;
        sumarTiempo();
        if (activos() && estado.iniciado && !estado.pausado && !estado.esperandoSiguiente) {
            long restante = msRestantes();
            if (restante == 0) {
                int sig = siguienteHabilitado(estado.indice);
                if (sig >= 0) {
                    entrar(sig, true);
                } else {
                    estado.esperandoSiguiente = true;
                    difundir(Component.literal("Se acabó el tiempo de " + actual().nombre
                        + ". El siguiente episodio aún no está disponible: seguimos así.").withStyle(ChatFormatting.GOLD));
                    guardar();
                }
            } else if (restante > 0) {
                avisos(restante);
            }
        }
        actualizarBarra();
        if (server.getTickCount() % 1200 == 0) guardar(); // cada minuto
    }

    private static void sumarTiempo() {
        long ahora = System.currentTimeMillis();
        if (activos() && estado.iniciado && !estado.pausado && !estado.esperandoSiguiente && estado.ultimaMarca > 0) {
            estado.msTranscurridos += Math.max(0, ahora - estado.ultimaMarca);
        }
        estado.ultimaMarca = ahora;
    }

    private static int siguienteHabilitado(int desde) {
        var lista = cfg().episodios;
        for (int i = desde + 1; i < lista.size(); i++) {
            if (lista.get(i).habilitado) return i;
        }
        return -1;
    }

    private static void entrar(int indice, boolean anunciar) {
        entrar(indice, anunciar, false);
    }

    /** desdeCero: al empezar la partida se anuncian todas las reglas, no solo lo que cambia. */
    private static void entrar(int indice, boolean anunciar, boolean desdeCero) {
        Episodio antes = desdeCero ? null : actual();
        estado.indice = Math.max(0, Math.min(indice, cfg().episodios.size() - 1));
        estado.msTranscurridos = 0;
        estado.ultimaMarca = System.currentTimeMillis();
        estado.esperandoSiguiente = false;
        AVISADOS.clear();
        guardar();
        crearBarra();
        Reglas.alCambiarEpisodio(servidor);
        if (anunciar) anunciar(antes, actual());
        DiesIraeEpisodios.LOGGER.info("Empieza {}", actual().nombre);
    }

    private static void avisos(long restante) {
        for (int min : cfg().avisarMinutosAntes) {
            if (restante <= min * 60_000L && AVISADOS.add(min)) {
                int sig = siguienteHabilitado(estado.indice);
                String que = sig >= 0 ? cfg().episodios.get(sig).nombre : "el final de " + actual().nombre;
                difundir(Component.literal("Quedan " + (min == 1 ? "1 minuto" : min + " minutos") + " para " + que + ".")
                    .withStyle(ChatFormatting.GOLD));
            }
        }
    }

    private static void anunciar(Episodio antes, Episodio ahora) {
        if (servidor == null) return;
        for (ServerPlayer p : servidor.getPlayerList().getPlayers()) mostrarEnPantalla(p, antes, ahora);
        difundir(Component.literal("══ Empieza " + ahora.nombre + " ══").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        for (Component linea : resumen(ahora, antes)) difundir(linea);
        guardar();
    }

    /**
     * Titulo grande + subtitulo + sonido + lo que cambia en la barra de accion. Lo ve todo el que esta conectado
     * al cambiar, y quien entra despues lo ve al conectarse (una vez por episodio).
     */
    private static void mostrarEnPantalla(ServerPlayer p, Episodio antes, Episodio ahora) {
        estado.vistos.put(p.getUUID().toString(), estado.indice);
        MutableComponent titulo = Component.literal(ahora.nombre).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        Component subtitulo = Component.literal(ahora.descripcion == null ? "" : ahora.descripcion).withStyle(ChatFormatting.GRAY);
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 20));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitulo));
        p.connection.send(new ClientboundSetTitleTextPacket(titulo));
        p.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.WITHER_SPAWN), SoundSource.MASTER,
            p.getX(), p.getY(), p.getZ(), 0.6f, 1.0f, p.getRandom().nextLong()));
        String cambios = cambios(antes, ahora);
        if (!cambios.isEmpty()) p.sendSystemMessage(Component.literal(cambios).withStyle(ChatFormatting.GOLD), true);
    }

    /** "PvP activado · End abierto · ..." con lo que cambia de un episodio a otro (todo si antes es null). */
    private static String cambios(Episodio antes, Episodio e) {
        java.util.List<String> l = new java.util.ArrayList<>();
        if (antes == null || antes.pvp != e.pvp) l.add(e.pvp ? "PvP activado" : "Sin PvP");
        if (antes == null || antes.hardcore != e.hardcore) l.add(e.hardcore ? "Hardcore activado" : "Sin hardcore");
        if (antes == null || antes.nether != e.nether) l.add(e.nether ? "Nether abierto" : "Nether cerrado");
        if (antes == null || antes.end != e.end) l.add(e.end ? "End abierto" : "End cerrado");
        if (antes == null || antes.itemsCustom != e.itemsCustom)
            l.add(e.itemsCustom ? "Objetos custom activados" : "Objetos custom desactivados");
        return String.join(" · ", l);
    }

    private static void alEntrarJugador(ServerPlayer p) {
        if (barra != null && cfg().barraDeJefe) barra.addPlayer(p);
        if (!activos() || !estado.iniciado) return;
        Integer visto = estado.vistos.get(p.getUUID().toString());
        if (visto != null && visto == estado.indice) return;
        Episodio antes = visto == null || visto < 0 || visto >= cfg().episodios.size() ? null : cfg().episodios.get(visto);
        Episodio ahora = actual();
        // Un poco despues de entrar, para que el cliente ya haya cargado el mundo y vea el titulo.
        PENDIENTES.put(p.getUUID(), servidor.getTickCount() + 60);
        p.sendSystemMessage(Component.literal("══ Estamos en " + ahora.nombre + " ══").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        for (Component linea : resumen(ahora, antes)) p.sendSystemMessage(linea);
        estado.vistos.put(p.getUUID().toString(), estado.indice);
        ANTES_PENDIENTE.put(p.getUUID(), antes);
    }

    /** Jugadores que acaban de entrar y aun tienen que ver el titulo: UUID -> tick en que mostrarlo. */
    private static final java.util.Map<UUID, Integer> PENDIENTES = new java.util.HashMap<>();
    private static final java.util.Map<UUID, Episodio> ANTES_PENDIENTE = new java.util.HashMap<>();

    private static void mostrarPendientes(MinecraftServer server) {
        if (PENDIENTES.isEmpty()) return;
        if (!activos()) {
            PENDIENTES.clear();
            ANTES_PENDIENTE.clear();
            return;
        }
        var it = PENDIENTES.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (server.getTickCount() < e.getValue()) continue;
            it.remove();
            Episodio antes = ANTES_PENDIENTE.remove(e.getKey());
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) mostrarEnPantalla(p, antes, actual());
        }
    }

    /** Lineas con las reglas del episodio. Si se pasa el anterior, marca lo que cambia. */
    public static java.util.List<Component> resumen(Episodio e, Episodio antes) {
        java.util.List<Component> l = new java.util.ArrayList<>();
        l.add(regla("PvP", e.pvp, antes == null ? null : antes.pvp));
        l.add(regla("Hardcore (si mueres, quedas de espectador)", e.hardcore, antes == null ? null : antes.hardcore));
        l.add(regla("Nether", e.nether, antes == null ? null : antes.nether));
        l.add(regla("End", e.end, antes == null ? null : antes.end));
        l.add(regla("Objetos custom", e.itemsCustom, antes == null ? null : antes.itemsCustom));
        return l;
    }

    private static Component regla(String nombre, boolean activo, Boolean antes) {
        boolean cambia = antes != null && antes != activo;
        MutableComponent c = Component.literal((cambia ? " ► " : " • ") + nombre + ": ")
            .withStyle(cambia ? ChatFormatting.WHITE : ChatFormatting.GRAY);
        c.append(Component.literal(activo ? "sí" : "no").withStyle(activo ? ChatFormatting.GREEN : ChatFormatting.RED));
        return c;
    }

    private static void difundir(Component c) {
        if (servidor != null) servidor.getPlayerList().broadcastSystemMessage(c, false);
    }

    // ---------------------------------------------------------------- barra de jefe

    private static void crearBarra() {
        if (barra != null) barra.removeAllPlayers();
        barra = null;
        if (servidor == null || !cfg().barraDeJefe || !activos()) return;
        barra = new ServerBossEvent(UUID.randomUUID(), textoBarra(), color(actual().colorBarra),
            BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer p : servidor.getPlayerList().getPlayers()) barra.addPlayer(p);
        actualizarBarra();
    }

    private static void actualizarBarra() {
        if (barra == null) return;
        barra.setName(textoBarra());
        long dur = actual().duracionMs();
        long restante = msRestantes();
        barra.setProgress(restante < 0 || dur <= 0 ? 1f : Math.max(0f, Math.min(1f, restante / (float) dur)));
    }

    private static Component textoBarra() {
        if (!estado.iniciado) return Component.literal("Dies Irae · esperando el inicio");
        String t = actual().nombre;
        long restante = msRestantes();
        if (estado.pausado) t += " · en pausa";
        else if (restante >= 0) t += " · " + formatear(restante);
        return Component.literal(t);
    }

    private static BossEvent.BossBarColor color(String nombre) {
        for (BossEvent.BossBarColor c : BossEvent.BossBarColor.values()) {
            if (c.name().equalsIgnoreCase(nombre)) return c;
        }
        return BossEvent.BossBarColor.WHITE;
    }

    /** 1d 4:05:09, 4:05:09 o 5:09. -1 -> "sin límite". */
    public static String formatear(long ms) {
        if (ms < 0) return "sin límite";
        long s = ms / 1000;
        long d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60, seg = s % 60;
        if (d > 0) return String.format("%dd %d:%02d:%02d", d, h, m, seg);
        if (h > 0) return String.format("%d:%02d:%02d", h, m, seg);
        return String.format("%d:%02d", m, seg);
    }

    static void guardar() {
        if (rutaEstado != null) estado.guardar(rutaEstado);
    }

    static MinecraftServer servidor() {
        return servidor;
    }
}
