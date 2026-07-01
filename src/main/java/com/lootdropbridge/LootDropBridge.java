package com.lootdropbridge;

import com.lootdropbridge.api.LootDropBridgeAPI;
import com.lootdropbridge.api.SupabaseClient;
import com.lootdropbridge.command.LinkCommand;
import com.lootdropbridge.command.LootDropCommand;
import com.lootdropbridge.economy.EconomyManager;
import com.lootdropbridge.listener.GameEventListener;
import com.lootdropbridge.service.CoinAwardService;
import com.lootdropbridge.task.TaskManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class LootDropBridge extends JavaPlugin {

    private EconomyManager economyManager;
    private TaskManager taskManager;
    private SupabaseClient supabaseClient;
    private CoinAwardService coinAwardService;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        economyManager = new EconomyManager(this);
        economyManager.load();

        taskManager = new TaskManager(this);
        taskManager.loadTasks();
        taskManager.loadPlayerData();

        supabaseClient = new SupabaseClient(this);
        coinAwardService = new CoinAwardService(this, economyManager, taskManager, supabaseClient);

        new LootDropBridgeAPI(this);

        registerCommands();
        registerListeners();

        if (!supabaseClient.isConfigured()) {
            getLogger().warning("API-Konfiguration unvollständig – bitte config.yml ausfüllen!");
        }

        getLogger().info("LootDropBridge aktiviert. Budget: " + economyManager.getBudget() + " LootCoins");
    }

    @Override
    public void onDisable() {
        getLogger().info("LootDropBridge deaktiviert.");
    }

    public void reloadPluginConfig() {
        reloadConfig();
        taskManager.loadTasks();
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public TaskManager getTaskManager() {
        return taskManager;
    }

    public SupabaseClient getSupabaseClient() {
        return supabaseClient;
    }

    public CoinAwardService getCoinAwardService() {
        return coinAwardService;
    }

    private void registerCommands() {
        LinkCommand linkCommand = new LinkCommand(this, supabaseClient);
        getCommand("link").setExecutor(linkCommand);

        LootDropCommand lootDropCommand = new LootDropCommand(
                this, economyManager, taskManager, supabaseClient);
        getCommand("lootdrop").setExecutor(lootDropCommand);
        getCommand("lootdrop").setTabCompleter(lootDropCommand);
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(
                new GameEventListener(coinAwardService), this);
    }
}
