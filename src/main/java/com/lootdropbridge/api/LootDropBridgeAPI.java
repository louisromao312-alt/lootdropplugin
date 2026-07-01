package com.lootdropbridge.api;

import com.lootdropbridge.LootDropBridge;
import com.lootdropbridge.service.CoinAwardService;
import com.lootdropbridge.task.GameEvent;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Öffentliche API für andere Plugins (z. B. BedWars).
 */
public final class LootDropBridgeAPI {

    private static LootDropBridgeAPI instance;

    private final CoinAwardService coinAwardService;

    public LootDropBridgeAPI(LootDropBridge plugin) {
        this.coinAwardService = plugin.getCoinAwardService();
        instance = this;
    }

    public static LootDropBridgeAPI get() {
        if (instance == null) {
            throw new IllegalStateException("LootDropBridge ist nicht geladen.");
        }
        return instance;
    }

    public void fireEvent(Player player, GameEvent event) {
        coinAwardService.tryAward(player, event);
    }

    public void fireEvent(UUID playerId, String playerName, GameEvent event) {
        coinAwardService.tryAward(playerId, playerName, event);
    }
}
