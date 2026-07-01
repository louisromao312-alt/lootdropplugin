package com.lootdropbridge.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lootdropbridge.LootDropBridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Asynchroner HTTP-Client für die Supabase REST API.
 * Enthält einen Circuit Breaker: Bei wiederholten Fehlern werden Auszahlungen pausiert (Fail-Safe).
 */
public final class SupabaseClient {

    private final LootDropBridge plugin;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final String apiKey;
    private final String serverId;
    private final int timeoutMs;
    private final int circuitBreakerThreshold;
    private final long circuitBreakerCooldownMs;

    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private volatile Instant circuitOpenUntil = Instant.EPOCH;

    public SupabaseClient(LootDropBridge plugin) {
        this.plugin = plugin;
        this.baseUrl = stripTrailingSlash(plugin.getConfig().getString("api.base-url", ""));
        this.apiKey = plugin.getConfig().getString("api.api-key", "");
        this.serverId = plugin.getConfig().getString("api.server-id", "");
        this.timeoutMs = plugin.getConfig().getInt("api.timeout-ms", 10000);
        this.circuitBreakerThreshold = plugin.getConfig().getInt("api.circuit-breaker-threshold", 5);
        this.circuitBreakerCooldownMs = plugin.getConfig().getLong("api.circuit-breaker-cooldown-seconds", 120) * 1000L;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .build();
    }

    public boolean isConfigured() {
        return !baseUrl.isBlank() && !apiKey.isBlank() && !serverId.isBlank();
    }

    public boolean isCircuitOpen() {
        return Instant.now().isBefore(circuitOpenUntil);
    }

    public Instant getCircuitOpenUntil() {
        return circuitOpenUntil;
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures.get();
    }

    /**
     * Verknüpfungs-Code bei Supabase registrieren.
     */
    public CompletableFuture<ApiResult> registerLinkCode(UUID playerId, String playerName, String code) {
        JsonObject body = new JsonObject();
        body.addProperty("p_server_id", serverId);
        body.addProperty("p_minecraft_uuid", playerId.toString());
        body.addProperty("p_minecraft_name", playerName);
        body.addProperty("p_link_code", code);

        return post("/rest/v1/rpc/register_link_code", body);
    }

    /**
     * LootCoins an einen verknüpften Spieler senden (nach lokaler Budget-Validierung).
     */
    public CompletableFuture<ApiResult> awardCoins(UUID playerId, String playerName, String event, int coins) {
        JsonObject body = new JsonObject();
        body.addProperty("p_server_id", serverId);
        body.addProperty("p_minecraft_uuid", playerId.toString());
        body.addProperty("p_minecraft_name", playerName);
        body.addProperty("p_event", event);
        body.addProperty("p_coins", coins);

        return post("/rest/v1/rpc/award_loot_coins", body);
    }

    /**
     * Budget-Token validieren und Menge zurückgeben.
     */
    public CompletableFuture<BudgetTokenResult> redeemBudgetToken(String token) {
        JsonObject body = new JsonObject();
        body.addProperty("p_server_id", serverId);
        body.addProperty("p_token", token);

        return post("/rest/v1/rpc/redeem_budget_token", body)
                .thenApply(result -> {
                    if (!result.success()) {
                        return BudgetTokenResult.failure(result.message());
                    }
                    try {
                        JsonObject json = JsonParser.parseString(result.rawBody()).getAsJsonObject();
                        long amount = json.has("amount") ? json.get("amount").getAsLong() : 0;
                        if (amount <= 0) {
                            return BudgetTokenResult.failure("Token ungültig oder bereits eingelöst.");
                        }
                        return BudgetTokenResult.success(amount);
                    } catch (Exception e) {
                        return BudgetTokenResult.failure("Ungültige API-Antwort beim Token-Einlösen.");
                    }
                });
    }

    private CompletableFuture<ApiResult> post(String path, JsonObject body) {
        if (!isConfigured()) {
            return CompletableFuture.completedFuture(
                    ApiResult.failure("API nicht konfiguriert. Bitte config.yml prüfen."));
        }

        if (isCircuitOpen()) {
            return CompletableFuture.completedFuture(
                    ApiResult.failure("API Fail-Safe aktiv – Auszahlungen pausiert."));
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("apikey", apiKey)
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    int status = response.statusCode();
                    String responseBody = response.body() != null ? response.body() : "";

                    if (status >= 200 && status < 300) {
                        recordSuccess();
                        return ApiResult.ok(responseBody);
                    }

                    recordFailure();
                    String message = extractErrorMessage(responseBody, status);
                    plugin.getLogger().warning("API-Fehler (" + status + "): " + message);
                    return ApiResult.failure(message);
                })
                .exceptionally(ex -> {
                    recordFailure();
                    plugin.getLogger().log(Level.WARNING, "API nicht erreichbar: " + ex.getMessage(), ex);
                    return ApiResult.failure("API nicht erreichbar – Auszahlung abgebrochen (Fail-Safe).");
                });
    }

    private void recordSuccess() {
        consecutiveFailures.set(0);
        circuitOpenUntil = Instant.EPOCH;
    }

    private void recordFailure() {
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= circuitBreakerThreshold) {
            circuitOpenUntil = Instant.now().plusMillis(circuitBreakerCooldownMs);
            plugin.getLogger().severe(
                    "Circuit Breaker AKTIVIERT nach " + failures
                            + " Fehlern. Auszahlungen pausiert für "
                            + (circuitBreakerCooldownMs / 1000) + " Sekunden.");
        }
    }

    private static String extractErrorMessage(String body, int status) {
        try {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            if (json.has("message")) {
                return json.get("message").getAsString();
            }
            if (json.has("error")) {
                return json.get("error").getAsString();
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "HTTP " + status;
    }

    private static String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public record ApiResult(boolean success, String rawBody, String message) {
        public static ApiResult ok(String body) {
            return new ApiResult(true, body, null);
        }

        public static ApiResult failure(String message) {
            return new ApiResult(false, "", message);
        }
    }

    public record BudgetTokenResult(boolean success, long amount, String message) {
        public static BudgetTokenResult success(long amount) {
            return new BudgetTokenResult(true, amount, null);
        }

        public static BudgetTokenResult failure(String message) {
            return new BudgetTokenResult(false, 0, message);
        }
    }
}
