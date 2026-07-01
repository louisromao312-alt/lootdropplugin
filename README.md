# LootDrop

B2B Gaming-Loyalty-Plattform – Spieler sammeln **LootCoins** im Spiel, sehen ihren Kontostand auf Web/Discord und lösen Rewards aus dem **Vault** ein.

**Supabase = Single Source of Truth** für Kontostände, Transaktionen und Rewards.

## Monorepo-Struktur

| Verzeichnis | Beschreibung |
|-------------|--------------|
| `src/` | PaperMC-Plugin (LootDropBridge) – Events, lokales Budget, API-Bridge |
| `discord-bot/` | Discord-Bot – `/link`, `/balance`, `/vault`, `/redeem` |
| `web/` | Next.js Dashboard – Kontostand, Shop, Vault, Minecraft-Verknüpfung |
| `supabase/` | PostgreSQL-Schema + RPC-Funktionen |

Details: [ARCHITECTURE.md](ARCHITECTURE.md)

## Setup

### 1. Supabase

```bash
# schema.sql in der Supabase SQL-Konsole ausführen
cat supabase/schema.sql
```

Server anlegen, Budget-Token generieren, Rewards in `rewards_catalog` eintragen.

### 2. Minecraft-Plugin

```bash
mvn clean package
# → target/LootDropBridge.jar in plugins/
```

`config.yml`: `api.base-url`, `api.api-key` (Service Role), `api.server-id` (UUID aus `servers`-Tabelle).

### 3. Discord-Bot

```bash
cd discord-bot
cp .env.example .env
npm install
npm run dev
```

### 4. Web-Frontend

```bash
cd web
cp .env.example .env.local
npm install
npm run dev
```

## User-Journey

1. Registrierung auf lootdrop.app
2. `/link` im Spiel → Code auf Web oder Discord eingeben
3. LootCoins durch Gameplay sammeln
4. Rewards im Shop kaufen → Vault
5. Reward einlösen (`is_used=true`) via Web oder Discord

## Sicherheit

- Plugin-Budget verhindert Inflation (B2B-Kunde kauft Budget-Tokens)
- Auszahlung nur bei erreichbarer API (Fail-Safe)
- Spieler-Limits pro Task-Typ (Anti-Farm)
- RLS auf Supabase-Tabellen für Web-Clients
