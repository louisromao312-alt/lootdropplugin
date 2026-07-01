package com.lootdropbridge.command;

import com.lootdropbridge.LootDropBridge;
import com.lootdropbridge.api.SupabaseClient;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /link – Generiert einen Verknüpfungscode für das LootDrop-Webkonto.
 */
public final class LinkCommand implements CommandExecutor {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;

    private final LootDropBridge plugin;
    private final SupabaseClient supabaseClient;
    private final SecureRandom random = new SecureRandom();

    /** playerId -> expiry timestamp */
    private final Map<UUID, Instant> pendingCodes = new ConcurrentHashMap<>();

    public LinkCommand(LootDropBridge plugin, SupabaseClient supabaseClient) {
        this.plugin = plugin;
        this.supabaseClient = supabaseClient;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Nur Spieler können diesen Befehl nutzen.", NamedTextColor.RED));
            return true;
        }

        if (!player.hasPermission("lootdrop.link")) {
            player.sendMessage(Component.text("Du hast keine Berechtigung für /link.", NamedTextColor.RED));
            return true;
        }

        if (!supabaseClient.isConfigured()) {
            player.sendMessage(Component.text("LootDrop ist auf diesem Server nicht konfiguriert.", NamedTextColor.RED));
            return true;
        }

        if (supabaseClient.isCircuitOpen()) {
            player.sendMessage(Component.text(
                    "LootDrop ist vorübergehend nicht erreichbar. Bitte später erneut versuchen.",
                    NamedTextColor.RED));
            return true;
        }

        String code = generateCode();
        int expiryMinutes = plugin.getConfig().getInt("link.code-expiry-minutes", 15);
        pendingCodes.put(player.getUniqueId(), Instant.now().plusSeconds(expiryMinutes * 60L));

        player.sendMessage(Component.text("Verknüpfungscode wird generiert...", NamedTextColor.GRAY));

        supabaseClient.registerLinkCode(player.getUniqueId(), player.getName(), code)
                .thenAccept(result -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) {
                        return;
                    }

                    if (!result.success()) {
                        pendingCodes.remove(player.getUniqueId());
                        player.sendMessage(Component.text(
                                "Fehler beim Generieren des Codes: " + result.message(),
                                NamedTextColor.RED));
                        return;
                    }

                    player.sendMessage(Component.empty());
                    player.sendMessage(Component.text("Dein Verknüpfungscode:", NamedTextColor.GOLD));
                    player.sendMessage(Component.text(code, NamedTextColor.GREEN));
                    player.sendMessage(Component.text(
                            "Gib diesen Code auf lootdrop.app/link oder via Discord /link ein (gültig für "
                                    + expiryMinutes + " Minuten).",
                            NamedTextColor.GRAY));
                }));

        return true;
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
