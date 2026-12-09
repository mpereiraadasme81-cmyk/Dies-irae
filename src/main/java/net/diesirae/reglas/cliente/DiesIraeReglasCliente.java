package net.diesirae.reglas.cliente;

import net.diesirae.reglas.DiesIraeReglas;
import net.fabricmc.api.ClientModInitializer;

/**
 * Parte de cliente del mod de reglas (solo se ejecuta en el juego, no en el servidor dedicado).
 * Aqui van las cosas visuales o de interfaz de las reglas (HUD, teclas, pantallas...).
 * Las reglas en si se ejecutan en DiesIraeReglas, que corre tanto en el servidor como en un mundo local.
 */
public class DiesIraeReglasCliente implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        DiesIraeReglas.LOGGER.info("Dies Irae - Reglas: cliente cargado");
    }
}
