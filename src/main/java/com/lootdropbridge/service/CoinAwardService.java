package com.lootdropbridge.service;

import com.lootdropbridge.LootDropBridge;
import com.lootdropbridge.api.SupabaseClient;
import com.lootdropbridge.economy.EconomyManager;
import com.lootdropbridge.task.GameEvent;
import com.lootdropbridge.task.TaskDefinition;
import com.lootdropbridge.task.TaskManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Zentrale Auszahlungslogik mit Fail-Safe:
 * LootCoins werden NUR nach erfolgreichem Supabase-Response lokal vom Budget abgebucht.
 * Supabase-Wallet ist die Single Source of Truth für den Spieler-Kontostand.
 */
public final class CoinAwardService {

    private final LootDropBridge plugin;
    private final EconomyManager economyManager;
    private final TaskManager taskManager;
    private final SupabaseClient supabaseClient;

    public CoinAwardService(
            LootDropBridge plugin,
            EconomyManager economyManager,
            TaskManager taskManager,
            SupabaseClient supabaseClient
    ) {
        this.plugin = plugin;
        this.economyManager = economyManager;
        this.taskManager = taskManager;
        this.supabaseClient = supabaseClient;
    }

    public void tryAward(Player player, GameEvent event) {
        if (player == null || event == null) {
            return;
        }
        tryAward(player.getUniqueId(), player.getName(), event);
    }

    public void tryAward(UUID playerId, String playerName, GameEvent event) {
        Optional<TaskDefinition> taskOpt = taskManager.getTask(event);
        if (taskOpt.isEmpty()) {
            return;
        }

        TaskDefinition task = taskOpt.get();
        int coins = task.getCoins();

        if (!economyManager.hasBudget(coins)) {
            plugin.getLogger().fine("Budget erschöpft – keine LootCoins für " + event);
            return;
        }

        if (!taskManager.canAward(playerId, task)) {
            plugin.getLogger().fine("Spieler-Limit erreicht für " + playerName + " / " + event);
            return;
        }

        if (supabaseClient.isCircuitOpen()) {
            plugin.getLogger().warning("Fail-Safe aktiv – Auszahlung für " + playerName + " blockiert.");
            return;
        }

        supabaseClient.awardCoins(playerId, playerName, event.name(), coins)
                .thenAccept(result -> Bukkit.getScheduler().runTask(plugin, () -> finalizeAward(
                        playerId, playerName, event, task, coins, result
                )));
    }

    private void finalizeAward(
            UUID playerId,
            String playerName,
            GameEvent event,
            TaskDefinition task,
            int coins,
            SupabaseClient.ApiResult result
    ) {
        if (!result.success()) {
            plugin.getLogger().warning(
                    "Auszahlung fehlgeschlagen für " + playerName + " (" + event + "): " + result.message());
            return;
        }

        if (!economyManager.hasBudget(coins)) {
            plugin.getLogger().severe(
                    "Budget reichte nach API-Erfolg nicht mehr – manuelle Prüfung empfohlen für " + playerName);
            return;
        }

        if (!taskManager.canAward(playerId, task)) {
            plugin.getLogger().warning(
                    "Spieler-Limit wurde zwischenzeitlich erreicht für " + playerName + " – keine Abbuchung.");
            return;
        }

        if (!economyManager.deductBudget(coins)) {
            plugin.getLogger().log(Level.SEVERE,
                    "Budget-Abzug fehlgeschlagen trotz API-Erfolg für " + playerName);
            return;
        }

        taskManager.recordAward(playerId, event, coins);
        plugin.getLogger().info("+" + coins + " LootCoins an " + playerName + " (" + event + ")");
    }
}
