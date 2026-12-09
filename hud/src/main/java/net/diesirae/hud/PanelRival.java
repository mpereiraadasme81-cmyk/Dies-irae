package net.diesirae.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Panel arriba a la izquierda con las stats del rival. */
public final class PanelRival {
    private static final int ANCHO = 150;
    private static final long CADUCA_MS = 1500;

    private static volatile StatsRivalPayload stats = StatsRivalPayload.oculto();
    private static volatile long recibido = 0;

    private PanelRival() {}

    static void actualizar(StatsRivalPayload p) {
        stats = p;
        recibido = System.currentTimeMillis();
    }

    static void dibujar(GuiGraphicsExtractor g, DeltaTracker delta) {
        StatsRivalPayload s = stats;
        if (!s.visible() || System.currentTimeMillis() - recibido > CADUCA_MS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Font font = mc.font;

        int x = 4, y = 4;
        int filasEfectos = s.efectos().size();
        int alto = 4 + 10 + 9 + 11 + 10 + 18 + filasEfectos * 10 + 3;
        g.fill(x, y, x + ANCHO, y + alto, 0xA0000000);
        g.outline(x, y, ANCHO, alto, s.aliado() ? 0xFF2E8B2E : 0xFF8B1E1E);

        int cx = x + 4, cy = y + 4;
        // Nombre y distancia
        g.text(font, s.nombre(), cx, cy, s.aliado() ? 0xFF55FF55 : 0xFFFF5555, true);
        String dist = Math.round(s.distancia()) + " m";
        g.text(font, dist, x + ANCHO - 4 - font.width(dist), cy, 0xFFAAAAAA, true);
        cy += 10;

        // Barra de vida (rojo) + absorcion (dorado)
        float max = Math.max(1f, s.vidaMax());
        float total = max + Math.max(0f, s.absorcion());
        int anchoBarra = ANCHO - 8;
        int vidaPx = Math.round(anchoBarra * Math.min(s.vida(), max) / total);
        int absPx = Math.round(anchoBarra * Math.max(0f, s.absorcion()) / total);
        g.fill(cx, cy, cx + anchoBarra, cy + 6, 0xFF3A0A0A);
        g.fill(cx, cy, cx + vidaPx, cy + 6, colorVida(s.vida() / max));
        if (absPx > 0) g.fill(cx + vidaPx, cy, cx + vidaPx + absPx, cy + 6, 0xFFFFC93C);
        cy += 9;

        String vida = "❤ " + num(s.vida()) + " / " + num(s.vidaMax());
        g.text(font, vida, cx, cy, 0xFFFF6B6B, true);
        if (s.absorcion() > 0) {
            g.text(font, "+" + num(s.absorcion()), cx + font.width(vida) + 4, cy, 0xFFFFC93C, true);
        }
        cy += 11;

        String armadura = "Armadura " + s.armadura() + (s.dureza() > 0 ? "  Dureza " + num(s.dureza()) : "");
        g.text(font, armadura, cx, cy, 0xFF7FD4FF, true);
        cy += 10;

        // Equipo: casco, peto, pantalones, botas, mano, otra mano (con barra de durabilidad)
        int ix = cx;
        for (ItemStack item : s.equipo()) {
            if (!item.isEmpty()) {
                g.item(item, ix, cy);
                g.itemDecorations(font, item, ix, cy);
            }
            ix += 18;
            if (ix == cx + 18 * 4) ix += 6; // separar la armadura de las manos
        }
        cy += 18;

        // Efectos
        for (StatsRivalPayload.Efecto e : s.efectos()) {
            int color = 0xFF000000 | e.efecto().value().getColor();
            g.fill(cx, cy + 1, cx + 6, cy + 7, color);
            MutableComponent nombre = e.efecto().value().getDisplayName().copy();
            if (e.amplificador() > 0) nombre.append(" ").append(Component.translatable("enchantment.level." + (e.amplificador() + 1)));
            g.text(font, nombre, cx + 9, cy, e.efecto().value().isBeneficial() ? 0xFFE0C8FF : 0xFFFF9C9C, true);
            String tiempo = e.duracion() < 0 ? "∞" : tiempo(e.duracion());
            g.text(font, tiempo, x + ANCHO - 4 - font.width(tiempo), cy, 0xFFAAAAAA, true);
            cy += 10;
        }
    }

    private static int colorVida(float f) {
        if (f > 0.5f) return 0xFF3FD13F;
        if (f > 0.25f) return 0xFFE8C21E;
        return 0xFFE03030;
    }

    private static String tiempo(int ticks) {
        int seg = ticks / 20;
        return String.format(Locale.ROOT, "%d:%02d", seg / 60, seg % 60);
    }

    private static String num(float f) {
        return f == Math.floor(f) ? String.valueOf((int) f) : String.format(Locale.ROOT, "%.1f", f);
    }
}
