package com.lootdropbridge.economy;

import com.lootdropbridge.LootDropBridge;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.logging.Level;

/**
 * Verwaltet das lokale LootCoin-Budget (Anti-Inflation pro B2B-Server).
 * Alle Schreibzugriffe sind thread-safe und werden sofort persistiert.
 */
public final class EconomyManager {

    private final LootDropBridge plugin;
    private final File economyFile;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    private long budget;
    private long consumed;

    public EconomyManager(LootDropBridge plugin) {
        this.plugin = plugin;
        this.economyFile = new File(plugin.getDataFolder(), "economy.yml");
    }

    public void load() {
        lock.writeLock().lock();
        try {
            if (!economyFile.exists()) {
                plugin.saveResource("economy.yml", false);
            }
            FileConfiguration config = YamlConfiguration.loadConfiguration(economyFile);
            budget = Math.max(0, config.getLong("budget", 0));
            consumed = Math.max(0, config.getLong("consumed", 0));
        } finally {
            lock.writeLock().unlock();
        }
    }

    public long getBudget() {
        lock.readLock().lock();
        try {
            return budget;
        } finally {
            lock.readLock().unlock();
        }
    }

    public long getConsumed() {
        lock.readLock().lock();
        try {
            return consumed;
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean hasBudget(long amount) {
        if (amount <= 0) {
            return false;
        }
        lock.readLock().lock();
        try {
            return budget >= amount;
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Reduziert das Budget nach erfolgreicher API-Auszahlung.
     *
     * @return true wenn genug Budget vorhanden war
     */
    public boolean deductBudget(long amount) {
        if (amount <= 0) {
            return false;
        }

        lock.writeLock().lock();
        try {
            if (budget < amount) {
                return false;
            }
            budget -= amount;
            consumed += amount;
            saveLocked();
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Erhöht das Budget (z. B. nach Token-Validierung).
     */
    public void addBudget(long amount) {
        if (amount <= 0) {
            return;
        }

        lock.writeLock().lock();
        try {
            budget += amount;
            saveLocked();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void saveLocked() {
        FileConfiguration config = new YamlConfiguration();
        config.set("budget", budget);
        config.set("consumed", consumed);
        try {
            config.save(economyFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Konnte economy.yml nicht speichern!", e);
        }
    }
}
