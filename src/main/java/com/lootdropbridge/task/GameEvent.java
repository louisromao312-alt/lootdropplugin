package com.lootdropbridge.task;

/**
 * Unterstützte Spiel-Events, für die LootCoins vergeben werden können.
 * Externe Plugins können WIN_BEDWARS etc. über {@link com.lootdropbridge.api.LootDropBridgeAPI} auslösen.
 */
public enum GameEvent {
    PLAYER_KILL,
    WIN_BEDWARS;

    public static GameEvent fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return GameEvent.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
