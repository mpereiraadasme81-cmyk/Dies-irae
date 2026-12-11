package net.diesirae.armas.gancho;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** 26.4 quito de SoundEvents los sonidos de bloque (ahora van en BlockSoundSets); los pedimos por su id. */
public final class SonidosCadena {
    public static final SoundEvent HIT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain.hit"));
    public static final SoundEvent BREAK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain.break"));
    public static final SoundEvent PLACE = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain.place"));

    private SonidosCadena() {}
}
