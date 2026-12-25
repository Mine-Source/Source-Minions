package com.minesource.sourceminions.storage;

import java.util.UUID;

/**
 * Signals that a player file belongs to a newer plugin data format.
 * The plugin must fail closed instead of loading a partial snapshot and overwriting newer fields.
 */
public final class UnsupportedPlayerDataVersionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnsupportedPlayerDataVersionException(UUID playerId, int found, int supported) {
        super("Player " + playerId + " uses data format " + found
                + ", but this build only supports up to " + supported + ".");
    }
}
