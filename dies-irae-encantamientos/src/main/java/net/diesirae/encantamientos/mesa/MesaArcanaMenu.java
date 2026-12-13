package net.diesirae.encantamientos.mesa;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Menu de la Mesa arcana: una casilla para el objeto + el inventario del jugador.
 * El cliente pide encantar con clickMenuButton(id), id = idDelEncantamientoEnElRegistro * 16 + nivel.
 * El servidor lo valida todo (compatibilidad, nivel maximo, coste) antes de cobrar.
 */
public class MesaArcanaMenu extends AbstractContainerMenu {
    /** Tamano de la pantalla y posicion de las casillas (la pantalla del cliente usa los mismos valores). */
    public static final int ANCHO = 460, ALTO = 248;
    public static final int CASILLA_X = 83, CASILLA_Y = 36;
    public static final int INV_X = 10, INV_Y = 166, HOTBAR_Y = 224;

    private final Container entrada;
    private final ContainerLevelAccess acceso;
    private final ContainerData datos;

    /** Cliente. */
    public MesaArcanaMenu(int id, Inventory inventario) {
        this(id, inventario, ContainerLevelAccess.NULL, new SimpleContainerData(4));
    }

    /** Servidor. */
    public MesaArcanaMenu(int id, Inventory inventario, ContainerLevelAccess acceso) {
        this(id, inventario, acceso, datosDesdeConfig());
    }

    private MesaArcanaMenu(int id, Inventory inventario, ContainerLevelAccess acceso, ContainerData datos) {
        super(MesaEncantamientos.MENU, id);
        this.acceso = acceso;
        this.datos = datos;
        this.entrada = new SimpleContainer(1) {
            @Override
            public void setChanged() {
                super.setChanged();
                MesaArcanaMenu.this.slotsChanged(this);
            }
        };
        addSlot(new Slot(entrada, 0, CASILLA_X, CASILLA_Y, seccionEntrada()) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addStandardInventorySlots(inventario, INV_X, INV_Y);
        addDataSlots(datos);
    }

    /** La seccion de la casilla del objeto (la que no es del inventario del jugador). */
    private static Slot.Section seccionEntrada() {
        for (Slot.Section s : Slot.Section.values()) {
            String n = s.name();
            if (!n.contains("PLAYER") && !n.contains("HOTBAR") && !n.contains("INVENTORY")) return s;
        }
        return Slot.Section.values()[0];
    }

    private static ContainerData datosDesdeConfig() {
        Catalogo.Precios p = Catalogo.Precios.desdeConfig();
        SimpleContainerData d = new SimpleContainerData(4);
        d.set(0, p.niveles());
        d.set(1, p.lapis());
        d.set(2, p.encantarLibros() ? 1 : 0);
        d.set(3, p.incluirTesoro() ? 1 : 0);
        return d;
    }

    /** Precios del servidor (en el cliente llegan sincronizados). */
    public Catalogo.Precios precios() {
        return new Catalogo.Precios(datos.get(0), datos.get(1), datos.get(2) != 0, datos.get(3) != 0);
    }

    public ItemStack objeto() {
        return entrada.getItem(0);
    }

    public static int idBoton(int idEncantamiento, int nivel) {
        return idEncantamiento * 16 + nivel;
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        int nivel = id & 15;
        int idEnc = id >> 4;
        var registro = p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Enchantment enc = registro.byId(idEnc);
        if (enc == null) return false;
        Holder<Enchantment> holder = registro.wrapAsHolder(enc);
        ItemStack objeto = objeto();
        Catalogo.Precios precios = precios();
        var opcion = Catalogo.opciones(p.level().registryAccess(), objeto, precios).stream()
            .filter(o -> o.encantamiento().equals(holder)).findFirst().orElse(null);
        if (opcion == null || opcion.estado() == Catalogo.Estado.INCOMPATIBLE) return false;
        if (nivel <= opcion.nivelActual() || nivel > enc.getMaxLevel()) return false;
        Catalogo.Coste coste = Catalogo.coste(enc, opcion.nivelActual(), nivel, precios);
        if (!Catalogo.puedePagar(p, coste)) return false;
        Catalogo.cobrar(p, coste);
        entrada.setItem(0, Catalogo.aplicar(objeto, holder, nivel));
        p.awardStat(Stats.ENCHANT_ITEM);
        acceso.execute((mundo, pos) -> mundo.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1f,
            mundo.getRandom().nextFloat() * 0.1f + 0.9f));
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int indice) {
        Slot slot = slots.get(indice);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack copia = original.copy();
        if (indice == 0) {
            if (!moveItemStackTo(original, 1, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (slots.get(0).hasItem()) return ItemStack.EMPTY;
            slots.get(0).setByPlayer(original.split(1));
        }
        if (original.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copia;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        acceso.execute((mundo, pos) -> clearContainer(p, entrada));
    }

    @Override
    public boolean stillValid(Player p) {
        return stillValid(acceso, p, MesaEncantamientos.MESA);
    }
}
