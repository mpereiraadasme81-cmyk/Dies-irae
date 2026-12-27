package net.diesirae.raideos.registro;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Quien hizo algo, aunque ya se haya desconectado (p. ej. puso una carga y salio del servidor). */
public record Autor(UUID id, String nombre) {
    public static Autor de(ServerPlayer p) {
        return p == null ? null : new Autor(p.getUUID(), p.getScoreboardName());
    }
}
