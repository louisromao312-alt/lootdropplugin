package com.lootdropbridge.task;

import com.lootdropbridge.LootDropBridge;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Lädt Task-Definitionen und trackt pro Spieler die bereits verdienten LootCoins pro Event.
 */
public final class TaskManager {

    private final LootDropBridge plugin;
    private final File playerDataFile;

    /** event -> TaskDefinition */
    private final Map<GameEvent, TaskDefinition> tasksByEvent = new EnumMap<>(GameEvent.class);

    /** player UUID -> (event -> earned coins) */
    private final Map<UUID, Map<GameEvent, Integer>> playerProgress = new ConcurrentHashMap<>();

    public TaskManager(LootDropBridge plugin) {
        this.plugin = plugin;
        this.playerDataFile = new File(plugin.getDataFolder(), "player-tasks.yml");
    }

    public void loadTasks() {
        tasksByEvent.clear();
        List<Map<?, ?>> taskList = plugin.getConfig().getMapList("tasks");

        for (Map<?, ?> raw : taskList) {
            String eventName = String.valueOf(raw.get("event"));
            GameEvent event = GameEvent.fromString(eventName);
            if (event == null) {
                plugin.getLogger().warning("Unbekanntes Event in config.yml ignoriert: " + eventName);
                continue;
            }

            int coins = toInt(raw.get("coins"), toInt(raw.get("points"), 0));
            int limit = toInt(raw.get("limit"), 0);

            if (coins <= 0) {
                plugin.getLogger().warning("Task " + event + " hat ungültige Coins (" + coins + ") – übersprungen.");
                continue;
            }

            tasksByEvent.put(event, new TaskDefinition(event, coins, limit));
            plugin.getLogger().info("Task geladen: " + event + " -> " + coins + " LootCoins (Limit: " + limit + ")");
        }
    }

    public void loadPlayerData() {
        playerProgress.clear();
        if (!playerDataFile.exists()) {
            return;
        }

        FileConfiguration config = YamlConfiguration.loadConfiguration(playerDataFile);
        ConfigurationSection players = config.getConfigurationSection("players");
        if (players == null) {
            return;
        }

        for (String uuidStr : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                ConfigurationSection events = players.getConfigurationSection(uuidStr);
                if (events == null) {
                    continue;
                }
                Map<GameEvent, Integer> progress = new EnumMap<>(GameEvent.class);
                for (String eventKey : events.getKeys(false)) {
                    GameEvent event = GameEvent.fromString(eventKey);
                    if (event != null) {
                        progress.put(event, events.getInt(eventKey, 0));
                    }
                }
                playerProgress.put(uuid, progress);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Ungültige UUID in player-tasks.yml: " + uuidStr);
            }
        }
    }

    public Optional<TaskDefinition> getTask(GameEvent event) {
        return Optional.ofNullable(tasksByEvent.get(event));
    }

    public Collection<TaskDefinition> getAllTasks() {
        return Collections.unmodifiableCollection(tasksByEvent.values());
    }

    public int getConfiguredTaskCount() {
        return tasksByEvent.size();
    }

    public int getPlayerEarned(UUID playerId, GameEvent event) {
        Map<GameEvent, Integer> progress = playerProgress.get(playerId);
        if (progress == null) {
            return 0;
        }
        return progress.getOrDefault(event, 0);
    }

    /**
     * Prüft, ob der Spieler für diesen Task noch Punkte erhalten kann.
     */
    public boolean canAward(UUID playerId, TaskDefinition task) {
        if (task.getLimit() <= 0) {
            return true;
        }
        return getPlayerEarned(playerId, task.getEvent()) + task.getCoins() <= task.getLimit();
    }

    /**
     * Erhöht den Spieler-Fortschritt nach erfolgreicher Auszahlung.
     */
    public void recordAward(UUID playerId, GameEvent event, int coins) {
        playerProgress
                .computeIfAbsent(playerId, id -> new EnumMap<>(GameEvent.class))
                .merge(event, coins, Integer::sum);
        savePlayerDataAsync();
    }

    private void savePlayerDataAsync() {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::savePlayerData);
    }

    private void savePlayerData() {
        FileConfiguration config = new YamlConfiguration();
        ConfigurationSection players = config.createSection("players");

        for (Map.Entry<UUID, Map<GameEvent, Integer>> entry : playerProgress.entrySet()) {
            ConfigurationSection events = players.createSection(entry.getKey().toString());
            for (Map.Entry<GameEvent, Integer> eventEntry : entry.getValue().entrySet()) {
                events.set(eventEntry.getKey().name(), eventEntry.getValue());
            }
        }

        try {
            config.save(playerDataFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Konnte player-tasks.yml nicht speichern!", e);
        }
    }

    private static int toInt(Object value, int defaultValue) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return defaultValue;
    }
}
