# LootDrop – Architektur

B2B Gaming-Loyalty-Plattform. **Supabase ist die Single Source of Truth** für Kontostände, Transaktionen und Rewards.

## Komponenten

```
┌─────────────────┐     Events      ┌──────────────────┐
│  Minecraft      │ ──────────────► │  Supabase        │
│  Plugin         │  award_loot_    │  (PostgreSQL)    │
│  (PaperMC)      │  coins RPC      │                  │
│                 │                 │  wallets ◄── SSOT│
│  economy.yml    │                 │  vault           │
│  (lokales       │                 │  coin_transactions│
│   Budget only)  │                 └────────┬─────────┘
└─────────────────┘                          │
                                             │ read/write
                    ┌────────────────────────┼────────────────────────┐
                    ▼                        ▼                        ▼
            ┌──────────────┐        ┌──────────────┐        ┌──────────────┐
            │ Discord-Bot  │        │ Next.js Web  │        │ B2B Dashboard│
            │ /link        │        │ Dashboard    │        │ (zukünftig)  │
            │ /balance     │        │ Shop / Vault │        │ Budget-Token │
            │ /vault       │        │ /link        │        │ generieren   │
            │ /redeem      │        └──────────────┘        └──────────────┘
            └──────────────┘
```

## Währung: LootCoins

| Ort | Rolle |
|-----|-------|
| `wallets.balance` (Supabase) | **Kontostand des Spielers** – einzige Wahrheit |
| `economy.yml` (Plugin) | **Server-Budget** – wie viele Coins der B2B-Kunde noch verteilen darf |
| `coin_transactions` | Immutable Ledger aller Bewegungen |

## User-Flow

1. **Registrierung** – User erstellt Konto auf lootdrop.app (Supabase Auth, optional Discord OAuth)
2. **Verknüpfung** – `/link` im Spiel → Code auf Web (`/link`) oder Discord (`/link <code>`) eingeben
3. **Sammeln** – Spiel-Events triggern `award_loot_coins` → Wallet wird erhöht, Plugin-Budget sinkt
4. **Shop** – User kauft Reward → `purchase_reward` → Coins abgebucht, Eintrag in `vault`
5. **Einlösen** – `/redeem` (Discord) oder Web → `mark_vault_used` → `is_used = true`

## Anti-Inflation (Plugin)

Das Plugin darf nur Coins vergeben, wenn:

1. Lokales Budget (`economy.yml`) ≥ Event-Coins
2. Spieler-Task-Limit nicht erreicht
3. Supabase-API erreichbar (Fail-Safe / Circuit Breaker)
4. Minecraft-Account verknüpft (`minecraft_links`)

Budget wird **erst nach erfolgreichem API-Response** lokal abgebucht.

## Datenbank-Tabellen

| Tabelle | Zweck |
|---------|-------|
| `servers` | B2B-Spieleserver |
| `profiles` | User (Auth + Discord-ID) |
| `wallets` | LootCoin-Kontostand |
| `coin_transactions` | Ledger |
| `link_codes` | Pending `/link`-Codes vom Plugin |
| `minecraft_links` | Verknüpfte MC-Accounts |
| `rewards_catalog` | Shop-Katalog |
| `vault` | Gekaufte Rewards (`is_used`) |
| `budget_tokens` | Auflade-Tokens für Plugin-Budget |

Schema: [`supabase/schema.sql`](supabase/schema.sql)

## RPC-Funktionen

| RPC | Aufgerufen von |
|-----|----------------|
| `register_link_code` | Minecraft-Plugin |
| `redeem_link_code` | Web, Discord |
| `award_loot_coins` | Minecraft-Plugin |
| `redeem_budget_token` | Minecraft-Plugin (Admin) |
| `purchase_reward` | Web |
| `mark_vault_used` | Web, Discord |

## Projektstruktur

```
lootdropbot/
├── src/                    # Minecraft-Plugin (PaperMC)
├── discord-bot/            # Discord.js Bot
├── web/                    # Next.js Dashboard
└── supabase/schema.sql     # Single Source of Truth Schema
```
