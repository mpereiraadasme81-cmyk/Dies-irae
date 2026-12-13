package net.diesirae.encantamientos.mesa;

import net.diesirae.encantamientos.DiesIraeEncantamientos;
import net.diesirae.encantamientos.config.EncantamientosConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Logica de la mesa tipo catalogo: que encantamientos admite un objeto, cuanto cuesta cada nivel
 * y el cobro (niveles de experiencia + lapislazuli). No depende de la interfaz.
 */
public final class Catalogo {
    private Catalogo() {}

    /** Estado de un encantamiento para el objeto que se esta encantando. */
    public enum Estado { DISPONIBLE, MAXIMO, INCOMPATIBLE }

    public record Opcion(Holder<Enchantment> encantamiento, int nivelActual, Estado estado, Holder<Enchantment> conflicto) {
        public int nivelMaximo() { return encantamiento.value().getMaxLevel(); }
    }

    public record Coste(int niveles, int lapis) {}

    /**
     * Precios y reglas de la mesa. En el servidor salen de la config; el cliente los recibe del menu
     * (asi la pantalla muestra los precios del servidor aunque la config local sea otra).
     */
    public record Precios(int comun, int pocoComun, int raro, int muyRaro, int lapisPorNivel, boolean encantarLibros, boolean incluirTesoro) {
        public static Precios desdeConfig() {
            var c = cfg();
            return new Precios(c.nivelesPorNivel.comun, c.nivelesPorNivel.pocoComun, c.nivelesPorNivel.raro,
                c.nivelesPorNivel.muyRaro, c.lapisPorNivel, c.encantarLibros, c.incluirTesoro);
        }
    }

    static EncantamientosConfig.Mesa cfg() {
        return DiesIraeEncantamientos.config().mesa;
    }

    public static boolean esLibro(ItemStack objeto) {
        return objeto.is(Items.BOOK) || objeto.is(Items.ENCHANTED_BOOK);
    }

    /** Todos los encantamientos de la mesa (vanilla + custom) que admite el objeto, ordenados por nombre. */
    public static List<Opcion> opciones(RegistryAccess registros, ItemStack objeto) {
        return opciones(registros, objeto, Precios.desdeConfig());
    }

    public static List<Opcion> opciones(RegistryAccess registros, ItemStack objeto, Precios precios) {
        List<Opcion> lista = new ArrayList<>();
        if (objeto.isEmpty()) return lista;
        if (esLibro(objeto) && !precios.encantarLibros()) return lista;
        HolderLookup.RegistryLookup<Enchantment> registro = registros.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments actuales = EnchantmentHelper.getEnchantmentsForCrafting(objeto);
        boolean libro = esLibro(objeto);
        registro.listElements()
            .filter(h -> h.is(EnchantmentTags.IN_ENCHANTING_TABLE) || (precios.incluirTesoro() && !h.is(EnchantmentTags.CURSE)))
            .filter(h -> libro || h.value().canEnchant(objeto))
            .forEach(h -> {
                int nivel = actuales.getLevel(h);
                Holder<Enchantment> conflicto = null;
                for (Holder<Enchantment> otro : actuales.keySet()) {
                    if (!otro.equals(h) && !Enchantment.areCompatible(otro, h)) { conflicto = otro; break; }
                }
                Estado estado = conflicto != null ? Estado.INCOMPATIBLE
                    : nivel >= h.value().getMaxLevel() ? Estado.MAXIMO : Estado.DISPONIBLE;
                lista.add(new Opcion(h, nivel, estado, conflicto));
            });
        lista.sort(Comparator.comparing(o -> o.encantamiento().value().description().getString()));
        return lista;
    }

    /** Niveles de experiencia por cada nivel del encantamiento, segun su rareza (peso). */
    public static int nivelesPorNivel(Enchantment e, Precios p) {
        int peso = e.getWeight();
        if (peso >= 10) return p.comun();
        if (peso >= 5) return p.pocoComun();
        if (peso >= 2) return p.raro();
        return p.muyRaro();
    }

    public static String rareza(Enchantment e) {
        int peso = e.getWeight();
        if (peso >= 10) return "Común";
        if (peso >= 5) return "Poco común";
        if (peso >= 2) return "Raro";
        return "Muy raro";
    }

    /** Coste de subir de (desde) a (hasta), sumando cada nivel intermedio. */
    public static Coste coste(Enchantment e, int desde, int hasta) {
        return coste(e, desde, hasta, Precios.desdeConfig());
    }

    public static Coste coste(Enchantment e, int desde, int hasta, Precios p) {
        int niveles = 0, lapis = 0;
        for (int n = desde + 1; n <= hasta; n++) {
            niveles += nivelesPorNivel(e, p) * n;
            lapis += p.lapisPorNivel() * n;
        }
        return new Coste(niveles, lapis);
    }

    public static int lapisDe(Player jugador) {
        var inv = jugador.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.LAPIS_LAZULI)) total += s.getCount();
        }
        return total;
    }

    public static boolean puedePagar(Player jugador, Coste coste) {
        if (jugador.hasInfiniteMaterials()) return true;
        return jugador.experienceLevel >= coste.niveles() && lapisDe(jugador) >= coste.lapis();
    }

    public static void cobrar(Player jugador, Coste coste) {
        if (jugador.hasInfiniteMaterials()) return;
        jugador.giveExperienceLevels(-coste.niveles());
        int falta = coste.lapis();
        var inv = jugador.getInventory();
        for (int i = 0; i < inv.getContainerSize() && falta > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(Items.LAPIS_LAZULI)) continue;
            int quito = Math.min(falta, s.getCount());
            s.shrink(quito);
            falta -= quito;
        }
        inv.setChanged();
    }

    /**
     * Pone el encantamiento al nivel indicado. Un libro normal se convierte en libro encantado
     * (devuelve el nuevo objeto, que hay que poner en la mano); en el resto se modifica el mismo objeto.
     */
    public static ItemStack aplicar(ItemStack objeto, Holder<Enchantment> encantamiento, int nivel) {
        ItemStack resultado = objeto;
        if (objeto.is(Items.BOOK)) resultado = objeto.transmuteCopy(Items.ENCHANTED_BOOK, 1);
        EnchantmentHelper.updateEnchantments(resultado, m -> m.set(encantamiento, nivel));
        return resultado;
    }
}
