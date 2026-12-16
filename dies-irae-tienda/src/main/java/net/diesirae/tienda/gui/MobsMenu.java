package net.diesirae.tienda.gui;

import net.diesirae.tienda.DiesIraeTienda;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.Map;

/** Que mobs dan Esencia y cuanta (se reparte entera a todos los que les pegaron). */
public class MobsMenu extends Pantalla {
    public MobsMenu(int id, Inventory inv, ServerPlayer jugador) {
        super(id, inv, jugador);
        refrescar();
    }

    public static void abrir(ServerPlayer p) {
        if (!DiesIraeTienda.esAdmin(p)) return;
        Pantalla.abrir(p, Component.literal("Esencia por mob"), (id, inv) -> new MobsMenu(id, inv, p));
    }

    @Override
    protected void rellenar() {
        Map<String, Integer> mobs = DiesIraeTienda.config().esenciaPorMob;
        poner(0, icono("minecraft:arrow", linea("Volver", ChatFormatting.YELLOW)), c -> AdminMenu.abrir(jugador));
        poner(4, icono("minecraft:writable_book", linea("Cómo se usa", ChatFormatting.GOLD, ChatFormatting.BOLD),
            linea("Clic izq/der: +1 / -1 Esencia", ChatFormatting.GRAY),
            linea("Shift+clic izq/der: +10 / -10", ChatFormatting.GRAY),
            linea("Q: quitar el mob de la lista", ChatFormatting.GRAY),
            linea("Los mobs que no están aquí dan lo de", ChatFormatting.DARK_GRAY),
            linea("\"Esencia por mob normal\" (admin).", ChatFormatting.DARK_GRAY)), null);
        poner(8, icono("minecraft:lime_dye", linea("Añadir mob", ChatFormatting.GREEN, ChatFormatting.BOLD),
            linea("Clic y escribe su id (ej. warden, minecraft:ravager)", ChatFormatting.GRAY)), c ->
            Entrada.pedir(jugador, "Id del mob:", v -> {
                if (v != null) {
                    String id = v.contains(":") ? v.trim() : "minecraft:" + v.trim();
                    Identifier rl = Identifier.tryParse(id);
                    if (rl == null || BuiltInRegistries.ENTITY_TYPE.getOptional(rl).isEmpty()) {
                        mensaje("No existe el mob " + id + ".", ChatFormatting.RED);
                    } else {
                        mobs.putIfAbsent(id, 10);
                        DiesIraeTienda.config().save();
                        mensaje(id + " añadido con 10 Esencia. Ajústalo con clics.", ChatFormatting.GREEN);
                    }
                }
                abrir(jugador);
            }));
        filaRelleno(0);

        int slot = 9;
        for (String id : new ArrayList<>(mobs.keySet())) {
            if (slot >= SLOTS) break;
            int valor = mobs.get(id);
            Identifier rl = Identifier.tryParse(id);
            String huevo = rl == null ? "minecraft:name_tag" : rl.getNamespace() + ":" + rl.getPath() + "_spawn_egg";
            if (crearObjeto(reg(), huevo, 1).isEmpty()) huevo = switch (id) {
                case "minecraft:wither" -> "minecraft:nether_star";
                case "minecraft:ender_dragon" -> "minecraft:dragon_head";
                default -> "minecraft:name_tag";
            };
            poner(slot++, icono(huevo, linea(id, ChatFormatting.YELLOW, ChatFormatting.BOLD),
                linea("Da " + valor + " Esencia", ChatFormatting.AQUA)), c -> {
                if (c.tirar()) mobs.remove(id);
                else if (c.delta() != 0) mobs.put(id, Math.max(0, valor + c.delta()));
                else return;
                DiesIraeTienda.config().save();
                refrescar();
            });
        }
    }
}
