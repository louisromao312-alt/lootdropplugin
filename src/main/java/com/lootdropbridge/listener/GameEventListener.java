package com.lootdropbridge.listener;

import com.lootdropbridge.service.CoinAwardService;
import com.lootdropbridge.task.GameEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

public final class GameEventListener implements Listener {

    private final CoinAwardService coinAwardService;

    public GameEventListener(CoinAwardService coinAwardService) {
        this.coinAwardService = coinAwardService;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            return;
        }

        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        coinAwardService.tryAward(killer, GameEvent.PLAYER_KILL);
    }
}
