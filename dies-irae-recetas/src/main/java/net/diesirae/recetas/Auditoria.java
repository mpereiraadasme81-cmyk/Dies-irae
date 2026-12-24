package net.diesirae.recetas;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.BooleanSupplier;

/** Solo en CI (DIESIRAE_AUDIT): cambia, desactiva, restaura y crea recetas de verdad, esperando a cada /reload. */
final class Auditoria {
    private Auditoria() {}

    private static MinecraftServer server;
    private static int paso = -1;
    private static int espera;
    private static BooleanSupplier hasta;

    private static final Identifier ANTORCHA = Identifier.withDefaultNamespace("torch");
    private static final Identifier EDITOR = Identifier.fromNamespaceAndPath("diesirae", "prueba_editor");
    private static final Identifier NUEVA = Identifier.fromNamespaceAndPath("diesirae", "prueba_recetas");

    static void empezar(MinecraftServer s) {
        server = s;
        try {
            JsonObject orig = Recetas.original(s, ANTORCHA);
            if (orig == null || !Modelo.editable(orig)) throw new IllegalStateException("no se lee la receta de la antorcha");
            Modelo m = Modelo.desdeJson(s, orig);
            int n = 0;
            for (ItemStack st : m.cuadricula) if (!st.isEmpty()) n++;
            if (n != 2 || m.resultado.getItem() != Items.TORCH || m.resultado.getCount() != 4)
                throw new IllegalStateException("modelo de la antorcha: " + m.resumen() + " -> " + m.resultado);
            // El carbon es una etiqueta/lista: tiene que volver a salir igual al guardar.
            JsonObject vuelta = m.aJson();
            DiesIraeRecetas.LOGGER.info("Antorcha original {} -> modelo {}", orig, vuelta);
            if (!vuelta.getAsJsonObject("key").toString().contains("coal"))
                throw new IllegalStateException("se perdio el ingrediente de carbon: " + vuelta);
            m.resultado.setCount(8);
            if (DiesIraeRecetas.guardar(s.createCommandSourceStack(), ANTORCHA, m) != 1) throw new IllegalStateException("guardar");
            esperar(1, () -> s.getPackRepository().getSelectedIds().contains("file/" + Recetas.PACK)
                && s.getResourceManager().getResource(Identifier.withDefaultNamespace("recipe/torch.json"))
                    .map(r -> r.sourcePackId().endsWith(Recetas.PACK)).orElse(false)
                && DiesIraeRecetas.existeEnJuego(s, ANTORCHA));
        } catch (Throwable t) {
            fallo(t);
        }
    }

    private static void esperar(int siguiente, BooleanSupplier condicion) {
        paso = siguiente;
        espera = 0;
        hasta = condicion;
    }

    static void tick(MinecraftServer s) {
        if (paso < 0 || s != server) return;
        try {
            if (!hasta.getAsBoolean()) {
                if (++espera > 600) throw new IllegalStateException("tiempo agotado en el paso " + paso);
                return;
            }
            switch (paso) {
                case 1 -> {
                    if (Recetas.actual(s, ANTORCHA).getAsJsonObject("result").get("count").getAsInt() != 8)
                        throw new IllegalStateException("la antorcha no da 8");
                    DiesIraeRecetas.LOGGER.info("Cambiar receta OK");
                    DiesIraeRecetas.desactivar(s.createCommandSourceStack(), ANTORCHA);
                    esperar(2, () -> DiesIraeRecetas.existeEnJuego(s, ANTORCHA) && s.getResourceManager()
                        .getResource(Identifier.withDefaultNamespace("recipe/torch.json")).map(r -> {
                            try { return r.readAllAsString().contains(Recetas.GRUPO_DESACTIVADA); } catch (Exception e) { return false; }
                        }).orElse(false));
                }
                case 2 -> {
                    if (!Recetas.estaDesactivada(Recetas.actual(s, ANTORCHA))) throw new IllegalStateException("no figura desactivada");
                    DiesIraeRecetas.LOGGER.info("Desactivar receta OK");
                    DiesIraeRecetas.restaurar(s.createCommandSourceStack(), ANTORCHA);
                    esperar(3, () -> DiesIraeRecetas.existeEnJuego(s, ANTORCHA) && !Recetas.tieneCambio(s, ANTORCHA));
                }
                case 3 -> {
                    DiesIraeRecetas.LOGGER.info("Restaurar receta OK");
                    Modelo m = new Modelo();
                    m.conForma = false;
                    m.cuadricula[4] = new ItemStack(Items.DIRT);
                    m.resultado = new ItemStack(Items.DIAMOND, 2);
                    DiesIraeRecetas.guardar(s.createCommandSourceStack(), NUEVA, m);
                    esperar(4, () -> DiesIraeRecetas.existeEnJuego(s, NUEVA));
                }
                case 4 -> {
                    if (!Recetas.cambiadas(s).contains(NUEVA)) throw new IllegalStateException("lista de cambiadas");
                    DiesIraeRecetas.LOGGER.info("Receta nueva OK ({})", BuiltInRegistries.ITEM.getKey(Items.DIAMOND));
                    DiesIraeRecetas.restaurar(s.createCommandSourceStack(), NUEVA);
                    esperar(5, () -> !DiesIraeRecetas.existeEnJuego(s, NUEVA));
                }
                case 5 -> {
                    // El editor de verdad, con un jugador falso: copiar objetos, cantidad del resultado y guardar.
                    var falso = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld());
                    var menu = new Editor.Menu(1, falso.getInventory(), new net.minecraft.world.SimpleContainer(54), EDITOR, new Modelo());
                    menu.setCarried(new ItemStack(Items.DIRT, 5));
                    menu.clicked(Editor.CUADRICULA[0], 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    menu.clicked(Editor.CUADRICULA[4], 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    if (menu.getCarried().getCount() != 5) throw new IllegalStateException("el editor gasto el objeto del cursor");
                    menu.setCarried(new ItemStack(Items.DIAMOND, 3));
                    menu.clicked(Editor.RESULTADO, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    menu.setCarried(ItemStack.EMPTY);
                    menu.clicked(Editor.RESULTADO, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    menu.clicked(Editor.CUADRICULA[4], 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    menu.clicked(Editor.CUADRICULA[1], 0, net.minecraft.world.inventory.ContainerInput.QUICK_CRAFT, falso);
                    if (menu.getSlot(Editor.RESULTADO).getItem().getCount() != 4 || !menu.getSlot(Editor.CUADRICULA[4]).getItem().isEmpty())
                        throw new IllegalStateException("clics del editor");
                    menu.clicked(Editor.GUARDAR, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, falso);
                    esperar(6, () -> DiesIraeRecetas.existeEnJuego(s, EDITOR));
                }
                case 6 -> {
                    JsonObject r = Recetas.actual(s, EDITOR);
                    if (!r.toString().contains("minecraft:dirt") || r.getAsJsonObject("result").get("count").getAsInt() != 4)
                        throw new IllegalStateException("receta del editor: " + r);
                    DiesIraeRecetas.LOGGER.info("Editor OK: {}", r);
                    DiesIraeRecetas.restaurar(s.createCommandSourceStack(), EDITOR);
                    esperar(7, () -> !DiesIraeRecetas.existeEnJuego(s, EDITOR));
                }
                case 7 -> {
                    DiesIraeRecetas.LOGGER.info("DIESIRAE_AUDIT OK (recetas)");
                    Runtime.getRuntime().halt(0);
                }
                default -> throw new IllegalStateException("paso " + paso);
            }
        } catch (Throwable t) {
            fallo(t);
        }
    }

    private static void fallo(Throwable t) {
        DiesIraeRecetas.LOGGER.error("DIESIRAE_AUDIT FALLO", t);
        Runtime.getRuntime().halt(1);
    }
}
