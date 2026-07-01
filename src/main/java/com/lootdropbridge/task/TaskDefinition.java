package com.lootdropbridge.task;

/**
 * Eine Task-Definition aus der config.yml.
 * Vergibt LootCoins pro Event (begrenzt durch lokales Server-Budget).
 */
public final class TaskDefinition {

    private final GameEvent event;
    private final int coins;
    private final int limit;

    public TaskDefinition(GameEvent event, int coins, int limit) {
        this.event = event;
        this.coins = coins;
        this.limit = limit;
    }

    public GameEvent getEvent() {
        return event;
    }

    public int getCoins() {
        return coins;
    }

    public int getLimit() {
        return limit;
    }
}
