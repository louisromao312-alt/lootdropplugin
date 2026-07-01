package com.lootdropbridge.command;

import com.lootdropbridge.LootDropBridge;
import com.lootdropbridge.api.SupabaseClient;
import com.lootdropbridge.economy.EconomyManager;
import com.lootdropbridge.task.TaskManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * /lootdrop status | /lootdrop add-budget &lt;token&gt;
 */
public final class LootDropCommand implements CommandExecutor, TabCompleter {

    private final LootDropBridge plugin;
    private final EconomyManager economyManager;
    private final TaskManager taskManager;
    private final SupabaseClient supabaseClient;

    public LootDropCommand(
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

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!sender.hasPermission("lootdrop.admin")) {
            sender.sendMessage(Component.text("Keine Berechtigung.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        return switch (args[0].toLowerCase()) {
            case "status" -> handleStatus(sender);
            case "add-budget" -> handleAddBudget(sender, args);
            default -> {
                sendUsage(sender);
                yield true;
            }
        };
    }

    private boolean handleStatus(CommandSender sender) {
        long budget = economyManager.getBudget();
        long consumed = economyManager.getConsumed();
        int taskCount = taskManager.getConfiguredTaskCount();

        sender.sendMessage(Component.text("── LootDrop Status ──", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Aktuelles Budget: ", NamedTextColor.GRAY)
                .append(Component.text(budget + " LootCoins", NamedTextColor.GREEN)));
        sender.sendMessage(Component.text("Verbrauchte Coins: ", NamedTextColor.GRAY)
                .append(Component.text(consumed + " LootCoins", NamedTextColor.YELLOW)));
        sender.sendMessage(Component.text("Verbleibende Tasks: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(taskCount), NamedTextColor.AQUA)));

        if (supabaseClient.isCircuitOpen()) {
            long secondsLeft = Duration.between(Instant.now(), supabaseClient.getCircuitOpenUntil()).getSeconds();
            sender.sendMessage(Component.text("API Fail-Safe: ", NamedTextColor.RED)
                    .append(Component.text("AKTIV (" + Math.max(0, secondsLeft) + "s verbleibend)", NamedTextColor.RED)));
        } else {
            sender.sendMessage(Component.text("API Status: ", NamedTextColor.GRAY)
                    .append(Component.text("Bereit", NamedTextColor.GREEN)));
        }

        if (!supabaseClient.isConfigured()) {
            sender.sendMessage(Component.text("Warnung: API nicht vollständig konfiguriert!", NamedTextColor.RED));
        }

        return true;
    }

    private boolean handleAddBudget(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Verwendung: /lootdrop add-budget <token>", NamedTextColor.RED));
            return true;
        }

        String token = args[1].trim();
        if (token.isEmpty()) {
            sender.sendMessage(Component.text("Token darf nicht leer sein.", NamedTextColor.RED));
            return true;
        }

        if (!supabaseClient.isConfigured()) {
            sender.sendMessage(Component.text("API nicht konfiguriert.", NamedTextColor.RED));
            return true;
        }

        sender.sendMessage(Component.text("Token wird validiert...", NamedTextColor.GRAY));

        supabaseClient.redeemBudgetToken(token)
                .thenAccept(result -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!result.success()) {
                        sender.sendMessage(Component.text(
                                "Token ungültig: " + result.message(),
                                NamedTextColor.RED));
                        return;
                    }

                    economyManager.addBudget(result.amount());
                    sender.sendMessage(Component.text(
                            "Budget um " + result.amount() + " LootCoins aufgeladen!",
                            NamedTextColor.GREEN));
                    sender.sendMessage(Component.text(
                            "Neues Budget: " + economyManager.getBudget() + " LootCoins",
                            NamedTextColor.GRAY));
                }));

        return true;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Verwendung:", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("  /lootdrop status", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /lootdrop add-budget <token>", NamedTextColor.YELLOW));
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (!sender.hasPermission("lootdrop.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("status", "add-budget").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
