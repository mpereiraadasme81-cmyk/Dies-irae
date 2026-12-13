package net.diesirae.config.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.diesirae.config.Archivos;
import net.diesirae.config.Paquetes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Menu de configuracion. A la izquierda los mods, a la derecha sus opciones (leidas del JSON que manda el servidor):
 * Si/No para los interruptores, cajas de texto para numeros y textos, listas separadas por comas, y secciones que se
 * abren y cierran. "Guardar y aplicar" manda los cambios al servidor, que los comprueba, los guarda y recarga el mod.
 */
public class PantallaConfig extends Screen {
    private static final int FILA = 22;
    private static final int IZQ = 130;
    private static final int COLOR_ERROR = 0xFFFF5555;

    /** El estado de un mod dentro del menu. */
    private static final class ModMenu {
        String id;
        String nombre;
        String nota;
        Set<String> mapas = new HashSet<>();
        JsonObject ayuda = new JsonObject();
        JsonObject original;
        JsonObject editado;
        /** Texto que no se pudo interpretar (numero mal escrito...), por ruta. */
        final Map<String, String> pendientes = new HashMap<>();
        final Set<String> abiertos = new HashSet<>();
        int scroll;

        boolean cambiado() {
            return !original.equals(editado) || !pendientes.isEmpty();
        }
    }

    private enum Tipo { SECCION, LISTA, ELEMENTO, SINO, NUMERO, TEXTO, LISTA_SIMPLE, MAPA, CRUDO }

    /** Una fila de la derecha. */
    private record Fila(Tipo tipo, int prof, String etiqueta, String ruta, String rutaAyuda, JsonElement valor,
                        Consumer<JsonElement> poner, JsonArray padreLista, int indice, boolean entero) {}

    private final Map<String, ModMenu> mods = new LinkedHashMap<>();
    private String actual;
    private Component mensaje = Component.empty();
    private boolean confirmarSalir;
    private List<Fila> filas = new ArrayList<>();
    private int visibles;
    private boolean iniciada;

    public PantallaConfig(JsonObject datos) {
        super(Component.literal("Dies Irae · Configuración"));
        recibir(datos);
    }

    // ------------------------------------------------------------------ datos

    /** Llega el menu (al abrir o tras guardar). Los cambios sin guardar de otros mods se conservan. */
    public void recibir(JsonObject datos) {
        String guardado = datos.has("guardado") ? datos.get("guardado").getAsString() : null;
        boolean ok = !datos.has("ok") || datos.get("ok").getAsBoolean();
        for (JsonElement el : datos.getAsJsonArray("entradas")) {
            JsonObject e = el.getAsJsonObject();
            String id = e.get("id").getAsString();
            ModMenu m = mods.get(id);
            boolean nuevo = m == null;
            if (nuevo) {
                m = new ModMenu();
                m.id = id;
                mods.put(id, m);
            }
            m.nombre = e.get("nombre").getAsString();
            m.nota = e.has("nota") ? e.get("nota").getAsString() : "";
            m.mapas.clear();
            for (JsonElement x : e.getAsJsonArray("mapas")) m.mapas.add(x.getAsString());
            m.ayuda = e.getAsJsonObject("ayuda");
            JsonObject json = e.getAsJsonObject("json");
            if (nuevo || (ok && id.equals(guardado))) {
                m.original = json;
                m.editado = json.deepCopy();
                m.pendientes.clear();
            } else {
                m.original = json;
            }
        }
        if (actual == null || !mods.containsKey(actual)) actual = mods.isEmpty() ? null : mods.keySet().iterator().next();
        if (datos.has("mensaje")) {
            mensaje = Component.literal(datos.get("mensaje").getAsString())
                .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED);
        }
        if (iniciada) rebuildWidgets();
    }

    /** El aviso de arriba (para la prueba automatica). */
    public String mensaje() {
        return mensaje.getString();
    }

    private ModMenu mod() {
        return actual == null ? null : mods.get(actual);
    }

    // ------------------------------------------------------------------ filas

    private List<Fila> construirFilas(ModMenu m) {
        List<Fila> res = new ArrayList<>();
        if (m != null) objeto(m, m.editado, "", "", 0, res);
        return res;
    }

    private void objeto(ModMenu m, JsonObject o, String ruta, String rutaAyuda, int prof, List<Fila> res) {
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            String k = e.getKey();
            String r = ruta.isEmpty() ? k : ruta + "." + k;
            String ra = rutaAyuda.isEmpty() ? k : rutaAyuda + "." + k;
            valor(m, e.getValue(), bonito(k), r, ra, prof, v -> o.add(k, v), null, -1, res);
        }
    }

    private void valor(ModMenu m, JsonElement v, String etiqueta, String r, String ra, int prof,
                       Consumer<JsonElement> poner, JsonArray lista, int indice, List<Fila> res) {
        if (lista != null) {
            // Elemento de una lista de objetos: cabecera con botones.
            res.add(new Fila(Tipo.ELEMENTO, prof, etiqueta, r, ra, v, poner, lista, indice, false));
            if (m.abiertos.contains(r) && v.isJsonObject()) objeto(m, v.getAsJsonObject(), r, ra, prof + 1, res);
            return;
        }
        if (m.mapas.contains(r) && v.isJsonObject()) {
            res.add(new Fila(Tipo.MAPA, prof, etiqueta, r, ra, v, poner, null, -1, false));
        } else if (v.isJsonObject()) {
            res.add(new Fila(Tipo.SECCION, prof, etiqueta, r, ra, v, poner, null, -1, false));
            if (m.abiertos.contains(r)) objeto(m, v.getAsJsonObject(), r, ra, prof + 1, res);
        } else if (v.isJsonArray()) {
            JsonArray a = v.getAsJsonArray();
            if (esListaDeObjetos(a)) {
                res.add(new Fila(Tipo.LISTA, prof, etiqueta, r, ra, v, poner, null, -1, false));
                if (m.abiertos.contains(r)) {
                    for (int i = 0; i < a.size(); i++) {
                        final int idx = i;
                        valor(m, a.get(i), nombreElemento(a.get(i), i), r + "." + i, ra + "[]", prof + 1,
                            x -> a.set(idx, x), a, i, res);
                    }
                }
            } else if (esListaSimple(a)) {
                res.add(new Fila(Tipo.LISTA_SIMPLE, prof, etiqueta, r, ra, v, poner, null, -1, false));
            } else {
                res.add(new Fila(Tipo.CRUDO, prof, etiqueta, r, ra, v, poner, null, -1, false));
            }
        } else if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean()) {
            res.add(new Fila(Tipo.SINO, prof, etiqueta, r, ra, v, poner, null, -1, false));
        } else if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
            res.add(new Fila(Tipo.NUMERO, prof, etiqueta, r, ra, v, poner, null, -1, esEntero(v.getAsString())));
        } else {
            res.add(new Fila(Tipo.TEXTO, prof, etiqueta, r, ra, v, poner, null, -1, false));
        }
    }

    private static boolean esListaDeObjetos(JsonArray a) {
        if (a.isEmpty()) return false;
        for (JsonElement e : a) if (!e.isJsonObject()) return false;
        return true;
    }

    private static boolean esListaSimple(JsonArray a) {
        for (JsonElement e : a) {
            if (!e.isJsonPrimitive()) return false;
            if (e.getAsJsonPrimitive().isString() && e.getAsString().contains(",")) return false;
        }
        return true;
    }

    private static boolean esEntero(String numero) {
        return !numero.contains(".") && !numero.contains("e") && !numero.contains("E");
    }

    private static String nombreElemento(JsonElement e, int i) {
        String n = "#" + (i + 1);
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : List.of("nombre", "item", "efecto", "episodio")) {
                if (o.has(k) && o.get(k).isJsonPrimitive()) {
                    String v = o.get(k).getAsString();
                    if (k.equals("episodio")) v = "episodio " + v;
                    return n + "  " + v;
                }
            }
        }
        return n;
    }

    /** "segundosEnCombate" -> "Segundos en combate". */
    static String bonito(String clave) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clave.length(); i++) {
            char c = clave.charAt(i);
            if (Character.isUpperCase(c) && i > 0) sb.append(' ').append(Character.toLowerCase(c));
            else if (Character.isDigit(c) && i > 0 && !Character.isDigit(clave.charAt(i - 1))) sb.append(' ').append(c);
            else sb.append(i == 0 ? Character.toUpperCase(c) : c);
        }
        return sb.toString()
            .replace("Pvp", "PvP").replace(" pvp", " PvP").replace("Afk", "AFK")
            .replace("Dano", "Daño").replace("dano", "daño").replace("Anos", "Años");
    }

    private Tooltip ayuda(ModMenu m, Fila f) {
        JsonElement t = m.ayuda.get(f.rutaAyuda());
        String clave = f.rutaAyuda();
        MutableComponent c = Component.literal(f.etiqueta()).withStyle(ChatFormatting.YELLOW);
        if (t != null) c.append(Component.literal("\n" + t.getAsString()).withStyle(ChatFormatting.WHITE));
        c.append(Component.literal("\n" + clave).withStyle(ChatFormatting.DARK_GRAY));
        return Tooltip.create(c);
    }

    // ------------------------------------------------------------------ pantalla

    @Override
    protected void init() {
        iniciada = true;
        ModMenu m = mod();


        // Mods
        int y = 36;
        for (ModMenu x : mods.values()) {
            String texto = x.nombre + (x.cambiado() ? " *" : "");
            Button b = Button.builder(Component.literal(texto), btn -> {
                actual = x.id;
                confirmarSalir = false;
                rebuildWidgets();
            }).bounds(8, y, IZQ, 20).build();
            b.active = !x.id.equals(actual);
            if (x.nota != null && !x.nota.isEmpty()) b.setTooltip(Tooltip.create(Component.literal(x.nota)));
            addRenderableWidget(b);
            y += 22;
        }
        if (mods.isEmpty()) {
            addRenderableWidget(new StringWidget(8, 40, IZQ + 200, 10,
                Component.literal("No hay mods Dies Irae con configuración en este servidor.").withStyle(ChatFormatting.GRAY), this.font));
        }

        int x0 = 8 + IZQ + 10;
        int x1 = this.width - 14;
        int arriba = 36;
        if (m != null && m.nota != null && !m.nota.isEmpty()) {
            StringWidget nota = new StringWidget(x0, arriba + 4, x1 - x0, 10,
                Component.literal(m.nota).withStyle(ChatFormatting.GRAY), this.font);
            nota.setMaxWidth(x1 - x0, StringWidget.TextOverflow.SCROLLING);
            nota.setTooltip(Tooltip.create(Component.literal(m.nota)));
            addRenderableWidget(nota);
            arriba += 18;
        }
        int abajo = this.height - 32;
        visibles = Math.max(1, (abajo - arriba) / FILA);
        filas = construirFilas(m);
        if (m != null) {
            m.scroll = Math.max(0, Math.min(m.scroll, filas.size() - visibles));
            for (int i = 0; i < visibles && m.scroll + i < filas.size(); i++) {
                fila(m, filas.get(m.scroll + i), x0, arriba + i * FILA, x1);
            }
        }

        // Botones de abajo
        boolean hayCambios = mods.values().stream().anyMatch(ModMenu::cambiado);
        int ancho = Math.min(150, (this.width - 40) / 3);
        int bx = this.width / 2 - (ancho * 3 + 8) / 2;
        Button guardar = Button.builder(Component.literal("Guardar y aplicar"), b -> guardar())
            .bounds(bx, this.height - 26, ancho, 20).build();
        guardar.active = hayCambios;
        addRenderableWidget(guardar);
        Button descartar = Button.builder(Component.literal("Descartar cambios"), b -> {
            if (m == null) return;
            m.editado = m.original.deepCopy();
            m.pendientes.clear();
            mensaje = Component.literal("Cambios de " + m.nombre + " descartados.").withStyle(ChatFormatting.GRAY);
            rebuildWidgets();
        }).bounds(bx + ancho + 4, this.height - 26, ancho, 20).build();
        descartar.active = m != null && m.cambiado();
        addRenderableWidget(descartar);
        addRenderableWidget(Button.builder(Component.literal(confirmarSalir ? "¿Salir sin guardar?" : "Cerrar"), b -> onClose())
            .bounds(bx + 2 * (ancho + 4), this.height - 26, ancho, 20).build());
    }

    private void fila(ModMenu m, Fila f, int x0, int y, int x1) {
        int x = x0 + f.prof() * 12;
        int ancho = x1 - x;
        Tooltip tip = ayuda(m, f);
        switch (f.tipo()) {
            case SECCION, LISTA, ELEMENTO -> {
                boolean abierto = m.abiertos.contains(f.ruta());
                String flecha = abierto ? "▼ " : "▶ ";
                String texto = flecha + f.etiqueta();
                if (f.tipo() == Tipo.LISTA) texto += "  (" + f.valor().getAsJsonArray().size() + ")";
                int botones = f.tipo() == Tipo.ELEMENTO ? 3 : f.tipo() == Tipo.LISTA ? 1 : 0;
                Button b = Button.builder(Component.literal(texto).withStyle(f.tipo() == Tipo.ELEMENTO ? ChatFormatting.AQUA : ChatFormatting.YELLOW), btn -> {
                    if (!m.abiertos.remove(f.ruta())) m.abiertos.add(f.ruta());
                    rebuildWidgets();
                }).bounds(x, y, ancho - botones * 22, 20).build();
                b.setTooltip(tip);
                addRenderableWidget(b);
                if (f.tipo() == Tipo.LISTA) {
                    JsonArray a = f.valor().getAsJsonArray();
                    addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
                        a.add(a.isEmpty() ? new JsonObject() : a.get(a.size() - 1).deepCopy());
                        m.abiertos.add(f.ruta());
                        rebuildWidgets();
                    }).bounds(x1 - 20, y, 20, 20).tooltip(Tooltip.create(Component.literal("Añadir uno (copia del último)"))).build());
                }
                if (f.tipo() == Tipo.ELEMENTO) {
                    JsonArray a = f.padreLista();
                    int i = f.indice();
                    Button subir = Button.builder(Component.literal("▲"), btn -> {
                        JsonElement e = a.get(i);
                        a.set(i, a.get(i - 1));
                        a.set(i - 1, e);
                        cerrarHijos(m, f.ruta());
                        rebuildWidgets();
                    }).bounds(x1 - 64, y, 20, 20).tooltip(Tooltip.create(Component.literal("Subir"))).build();
                    subir.active = i > 0;
                    addRenderableWidget(subir);
                    addRenderableWidget(Button.builder(Component.literal("⧉"), btn -> {
                        a.add(a.get(i).deepCopy());
                        rebuildWidgets();
                    }).bounds(x1 - 42, y, 20, 20).tooltip(Tooltip.create(Component.literal("Duplicar (se añade al final)"))).build());
                    Button quitar = Button.builder(Component.literal("✕").withStyle(ChatFormatting.RED), btn -> {
                        a.remove(i);
                        cerrarHijos(m, f.ruta());
                        rebuildWidgets();
                    }).bounds(x1 - 20, y, 20, 20).tooltip(Tooltip.create(Component.literal("Quitar"))).build();
                    quitar.active = a.size() > 1;
                    addRenderableWidget(quitar);
                }
            }
            default -> {
                int anchoEtiqueta = Math.max(60, ancho / 2 - 4);
                StringWidget etiqueta = new StringWidget(x, y + 6, anchoEtiqueta, 10, Component.literal(f.etiqueta()), this.font);
                etiqueta.setMaxWidth(anchoEtiqueta, StringWidget.TextOverflow.CLAMPED);
                etiqueta.setTooltip(tip);
                addRenderableWidget(etiqueta);
                int ex = x + anchoEtiqueta + 4;
                int ew = x1 - ex;
                if (f.tipo() == Tipo.SINO) {
                    addRenderableWidget(Button.builder(sino(f.valor().getAsBoolean()), btn -> {
                        boolean nuevo = !btn.getMessage().getString().equals("Sí");
                        f.poner().accept(new JsonPrimitive(nuevo));
                        btn.setMessage(sino(nuevo));
                        refrescarMarcas();
                    }).bounds(ex, y, Math.min(ew, 80), 20).tooltip(tip).build());
                } else {
                    caja(m, f, ex, y, ew, tip);
                }
            }
        }
    }

    private static Component sino(boolean v) {
        return Component.literal(v ? "Sí" : "No").withStyle(v ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private void caja(ModMenu m, Fila f, int x, int y, int ancho, Tooltip tip) {
        EditBox caja = new EditBox(this.font, x, y, ancho, 20, Component.literal(f.etiqueta()));
        caja.setMaxLength(10000);
        String pendiente = m.pendientes.get(f.ruta());
        caja.setValue(pendiente != null ? pendiente : texto(f));
        caja.moveCursorToStart(false);
        if (pendiente != null) caja.setTextColor(COLOR_ERROR);
        caja.setTooltip(tip);
        if (f.tipo() == Tipo.LISTA_SIMPLE || f.tipo() == Tipo.MAPA) caja.setHint(Component.literal(
            f.tipo() == Tipo.MAPA ? "clave=valor, clave=valor" : "separado por comas").withStyle(ChatFormatting.DARK_GRAY));
        caja.setResponder(s -> {
            JsonElement nuevo = interpretar(f, s);
            if (nuevo == null) {
                m.pendientes.put(f.ruta(), s);
                caja.setTextColor(COLOR_ERROR);
            } else {
                m.pendientes.remove(f.ruta());
                caja.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
                f.poner().accept(nuevo);
            }
            refrescarMarcas();
        });
        addRenderableWidget(caja);
    }

    private static String texto(Fila f) {
        JsonElement v = f.valor();
        return switch (f.tipo()) {
            case NUMERO -> numero(v.getAsJsonPrimitive());
            case TEXTO -> v.isJsonNull() ? "" : v.getAsString();
            case LISTA_SIMPLE -> {
                List<String> partes = new ArrayList<>();
                for (JsonElement e : v.getAsJsonArray()) partes.add(e.getAsJsonPrimitive().isNumber() ? numero(e.getAsJsonPrimitive()) : e.getAsString());
                yield String.join(", ", partes);
            }
            case MAPA -> {
                List<String> partes = new ArrayList<>();
                for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().entrySet()) {
                    JsonElement x = e.getValue();
                    partes.add(e.getKey() + "=" + (x.isJsonPrimitive() && x.getAsJsonPrimitive().isNumber() ? numero(x.getAsJsonPrimitive()) : x.isJsonPrimitive() ? x.getAsString() : x.toString()));
                }
                yield String.join(", ", partes);
            }
            default -> v.toString();
        };
    }

    private static String numero(JsonPrimitive p) {
        String s = p.getAsString();
        if (s.endsWith(".0")) return s.substring(0, s.length() - 2);
        return s;
    }

    /** Texto de la caja -> JSON, o null si no vale. */
    private static JsonElement interpretar(Fila f, String s) {
        String t = s.trim();
        try {
            return switch (f.tipo()) {
                case NUMERO -> numeroDe(t, f.entero());
                case TEXTO -> f.valor().isJsonNull() && t.isEmpty() ? JsonNull.INSTANCE : new JsonPrimitive(s);
                case LISTA_SIMPLE -> {
                    JsonArray original = f.valor().getAsJsonArray();
                    boolean numeros = !original.isEmpty() && original.get(0).getAsJsonPrimitive().isNumber();
                    boolean enteros = numeros && esEntero(original.get(0).getAsString());
                    boolean booleanos = !original.isEmpty() && original.get(0).getAsJsonPrimitive().isBoolean();
                    JsonArray a = new JsonArray();
                    if (!t.isEmpty()) {
                        for (String parte : t.split(",")) {
                            String p = parte.trim();
                            if (p.isEmpty()) continue;
                            if (numeros) {
                                JsonPrimitive n = numeroDe(p, enteros);
                                if (n == null) yield null;
                                a.add(n);
                            } else if (booleanos) {
                                if (!p.equalsIgnoreCase("true") && !p.equalsIgnoreCase("false")) yield null;
                                a.add(Boolean.parseBoolean(p.toLowerCase(Locale.ROOT)));
                            } else if (original.isEmpty() && p.matches("-?\\d+")) {
                                a.add(Long.parseLong(p));
                            } else {
                                a.add(p);
                            }
                        }
                    }
                    yield a;
                }
                case MAPA -> {
                    JsonObject o = new JsonObject();
                    if (!t.isEmpty()) {
                        for (String parte : t.split(",")) {
                            String p = parte.trim();
                            if (p.isEmpty()) continue;
                            int igual = p.lastIndexOf('=');
                            if (igual <= 0) yield null;
                            String k = p.substring(0, igual).trim();
                            String v = p.substring(igual + 1).trim();
                            if (v.matches("-?\\d+")) o.addProperty(k, Long.parseLong(v));
                            else if (v.matches("-?\\d*[.,]\\d+")) o.addProperty(k, Double.parseDouble(v.replace(',', '.')));
                            else if (v.equalsIgnoreCase("true") || v.equalsIgnoreCase("false")) o.addProperty(k, Boolean.parseBoolean(v.toLowerCase(Locale.ROOT)));
                            else o.addProperty(k, v);
                        }
                    }
                    yield o;
                }
                default -> JsonParser.parseString(t);
            };
        } catch (Exception e) {
            return null;
        }
    }

    private static JsonPrimitive numeroDe(String t, boolean entero) {
        String n = t.replace(',', '.');
        if (n.isEmpty()) return null;
        try {
            if (entero) return new JsonPrimitive(Long.parseLong(n));
            double d = Double.parseDouble(n);
            if (Double.isNaN(d) || Double.isInfinite(d)) return null;
            return new JsonPrimitive(d);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void cerrarHijos(ModMenu m, String ruta) {
        // Al mover o quitar elementos cambian los indices: se cierran para no abrir el que no toca.
        String padre = ruta.substring(0, ruta.lastIndexOf('.'));
        m.abiertos.removeIf(r -> r.startsWith(padre + "."));
    }

    /** Actualiza los "*" y los botones de abajo sin reconstruir (para no perder el foco de la caja). */
    private void refrescarMarcas() {
        confirmarSalir = false;
        boolean hayCambios = mods.values().stream().anyMatch(ModMenu::cambiado);
        ModMenu m = mod();
        for (var w : this.children()) {
            if (!(w instanceof Button b)) continue;
            String s = b.getMessage().getString();
            if (s.equals("Guardar y aplicar")) b.active = hayCambios;
            else if (s.equals("Descartar cambios")) b.active = m != null && m.cambiado();
            else if (s.equals("¿Salir sin guardar?")) b.setMessage(Component.literal("Cerrar"));
            else {
                for (ModMenu x : mods.values()) {
                    if (s.equals(x.nombre) || s.equals(x.nombre + " *")) {
                        b.setMessage(Component.literal(x.nombre + (x.cambiado() ? " *" : "")));
                    }
                }
            }
        }
    }

    private void guardar() {
        List<String> conErrores = new ArrayList<>();
        int enviados = 0;
        for (ModMenu m : mods.values()) {
            if (!m.cambiado()) continue;
            if (!m.pendientes.isEmpty()) {
                conErrores.add(m.nombre);
                continue;
            }
            JsonObject pedido = new JsonObject();
            pedido.addProperty("id", m.id);
            pedido.add("json", m.editado);
            ClientPlayNetworking.send(new Paquetes.Guardar(Archivos.comprimir(pedido)));
            enviados++;
        }
        if (!conErrores.isEmpty()) {
            mensaje = Component.literal("Corrige los valores en rojo de: " + String.join(", ", conErrores)).withStyle(ChatFormatting.RED);
        } else if (enviados > 0) {
            mensaje = Component.literal("Guardando...").withStyle(ChatFormatting.GRAY);
        }
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        ModMenu m = mod();
        if (m != null && x > 8 + IZQ && filas.size() > visibles) {
            int antes = m.scroll;
            m.scroll = Math.max(0, Math.min(filas.size() - visibles, m.scroll - (int) Math.signum(dy) * 2));
            if (m.scroll != antes) rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.GOLD), this.width / 2, 8, 0xFFFFFFFF);
        g.centeredText(this.font, mensaje, this.width / 2, 20, 0xFFFFFFFF);
        ModMenu m = mod();
        int x0 = 8 + IZQ + 4;
        g.verticalLine(x0, 34, this.height - 32, 0x60FFFFFF);
        // Barra de desplazamiento
        if (m != null && filas.size() > visibles) {
            int arriba = 36 + (m.nota != null && !m.nota.isEmpty() ? 18 : 0);
            int alto = visibles * FILA;
            int x = this.width - 10;
            g.fill(x, arriba, x + 4, arriba + alto, 0x40FFFFFF);
            int barra = Math.max(10, alto * visibles / filas.size());
            int pos = (alto - barra) * m.scroll / Math.max(1, filas.size() - visibles);
            g.fill(x, arriba + pos, x + 4, arriba + pos + barra, 0xC0FFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        // En un mundo local, pausar pararia el servidor y no se aplicaria nada hasta cerrar el menu.
        return false;
    }

    @Override
    public void onClose() {
        if (!confirmarSalir && mods.values().stream().anyMatch(ModMenu::cambiado)) {
            confirmarSalir = true;
            mensaje = Component.literal("Hay cambios sin guardar. Pulsa otra vez para salir sin guardarlos.").withStyle(ChatFormatting.YELLOW);
            rebuildWidgets();
            return;
        }
        super.onClose();
    }
}
