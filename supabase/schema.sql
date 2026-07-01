-- =============================================================================
-- LootDrop – Supabase Schema (Single Source of Truth)
-- B2B Gaming Loyalty Platform
-- =============================================================================

-- Extensions
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- -----------------------------------------------------------------------------
-- CORE ENTITIES
-- -----------------------------------------------------------------------------

-- B2B-Spieleserver (Kunden)
CREATE TABLE IF NOT EXISTS servers (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        TEXT NOT NULL,
    slug        TEXT UNIQUE NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- User-Profile (verknüpft mit Supabase Auth + Discord)
CREATE TABLE IF NOT EXISTS profiles (
    id            UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    discord_id    TEXT UNIQUE,
    display_name  TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Wallet: Kontostand ist die einzige Wahrheit für LootCoins
CREATE TABLE IF NOT EXISTS wallets (
    profile_id  UUID PRIMARY KEY REFERENCES profiles(id) ON DELETE CASCADE,
    balance     BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Immutable Ledger aller Coin-Bewegungen
CREATE TABLE IF NOT EXISTS coin_transactions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id        UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    server_id         UUID REFERENCES servers(id),
    amount            BIGINT NOT NULL,
    transaction_type  TEXT NOT NULL CHECK (transaction_type IN (
                          'GAME_EVENT', 'REWARD_PURCHASE', 'ADMIN_ADJUSTMENT', 'REFUND'
                      )),
    event_name        TEXT,
    metadata          JSONB DEFAULT '{}',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- -----------------------------------------------------------------------------
-- ACCOUNT LINKING (Minecraft UUID ↔ Profile/Discord)
-- -----------------------------------------------------------------------------

-- Pending Codes (vom Plugin via /link generiert)
CREATE TABLE IF NOT EXISTS link_codes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    server_id       UUID NOT NULL REFERENCES servers(id) ON DELETE CASCADE,
    minecraft_uuid  TEXT NOT NULL,
    minecraft_name  TEXT NOT NULL,
    code            TEXT NOT NULL UNIQUE,
    expires_at      TIMESTAMPTZ NOT NULL,
    redeemed_at     TIMESTAMPTZ,
    redeemed_by     UUID REFERENCES profiles(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Bestätigte Verknüpfungen
CREATE TABLE IF NOT EXISTS minecraft_links (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id      UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    server_id       UUID NOT NULL REFERENCES servers(id) ON DELETE CASCADE,
    minecraft_uuid  TEXT NOT NULL,
    minecraft_name  TEXT NOT NULL,
    linked_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (server_id, minecraft_uuid),
    UNIQUE (profile_id, server_id)
);

CREATE INDEX IF NOT EXISTS idx_minecraft_links_lookup
    ON minecraft_links (server_id, minecraft_uuid);

-- -----------------------------------------------------------------------------
-- REWARDS & VAULT
-- -----------------------------------------------------------------------------

-- Shop-Katalog (vom B2B-Kunden oder plattformweit)
CREATE TABLE IF NOT EXISTS rewards_catalog (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    server_id   UUID REFERENCES servers(id) ON DELETE CASCADE,
    title       TEXT NOT NULL,
    description TEXT,
    price       BIGINT NOT NULL CHECK (price > 0),
    image_url   TEXT,
    stock       INTEGER,
    active      BOOLEAN NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Vault: gekaufte Rewards pro User (is_used = eingelöst)
CREATE TABLE IF NOT EXISTS vault (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id    UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    reward_id     UUID NOT NULL REFERENCES rewards_catalog(id),
    title         TEXT NOT NULL,
    description   TEXT,
    cost_paid     BIGINT NOT NULL,
    is_used       BOOLEAN NOT NULL DEFAULT false,
    used_at       TIMESTAMPTZ,
    purchased_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_vault_profile ON vault (profile_id, is_used);

-- -----------------------------------------------------------------------------
-- PLUGIN BUDGET (Anti-Inflation – lokal gespiegelt in economy.yml)
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS budget_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    server_id   UUID NOT NULL REFERENCES servers(id) ON DELETE CASCADE,
    token       TEXT NOT NULL UNIQUE,
    amount      BIGINT NOT NULL CHECK (amount > 0),
    redeemed_at TIMESTAMPTZ,
    expires_at  TIMESTAMPTZ NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- -----------------------------------------------------------------------------
-- RPC: Plugin – Link-Code registrieren
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION register_link_code(
    p_server_id       UUID,
    p_minecraft_uuid  TEXT,
    p_minecraft_name  TEXT,
    p_link_code       TEXT
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO link_codes (server_id, minecraft_uuid, minecraft_name, code, expires_at)
    VALUES (p_server_id, p_minecraft_uuid, p_minecraft_name, p_link_code, now() + interval '15 minutes');

    RETURN json_build_object('success', true);
END;
$$;

-- -----------------------------------------------------------------------------
-- RPC: Discord/Web – Link-Code einlösen
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION redeem_link_code(
    p_profile_id  UUID,
    p_code        TEXT
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_row link_codes%ROWTYPE;
BEGIN
    SELECT * INTO v_row
    FROM link_codes
    WHERE code = upper(trim(p_code))
      AND redeemed_at IS NULL
      AND expires_at > now()
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN json_build_object('success', false, 'message', 'Code ungültig oder abgelaufen');
    END IF;

    -- Bestehende Verknüpfung auf diesem Server ersetzen
    DELETE FROM minecraft_links
    WHERE profile_id = p_profile_id AND server_id = v_row.server_id;

    INSERT INTO minecraft_links (profile_id, server_id, minecraft_uuid, minecraft_name)
    VALUES (p_profile_id, v_row.server_id, v_row.minecraft_uuid, v_row.minecraft_name);

    UPDATE link_codes
    SET redeemed_at = now(), redeemed_by = p_profile_id
    WHERE id = v_row.id;

    -- Wallet anlegen falls noch nicht vorhanden
    INSERT INTO wallets (profile_id) VALUES (p_profile_id)
    ON CONFLICT (profile_id) DO NOTHING;

    RETURN json_build_object(
        'success', true,
        'minecraft_name', v_row.minecraft_name,
        'server_id', v_row.server_id
    );
END;
$$;

-- -----------------------------------------------------------------------------
-- RPC: Plugin – LootCoins vergeben (nur bei verknüpftem Account)
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION award_loot_coins(
    p_server_id       UUID,
    p_minecraft_uuid  TEXT,
    p_minecraft_name  TEXT,
    p_event           TEXT,
    p_coins           INTEGER
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_profile_id UUID;
BEGIN
    IF p_coins <= 0 THEN
        RETURN json_build_object('success', false, 'message', 'Ungültiger Betrag');
    END IF;

    SELECT profile_id INTO v_profile_id
    FROM minecraft_links
    WHERE server_id = p_server_id AND minecraft_uuid = p_minecraft_uuid;

    IF v_profile_id IS NULL THEN
        RETURN json_build_object(
            'success', false,
            'message', 'Account nicht verknüpft. Nutze /link im Spiel.'
        );
    END IF;

    INSERT INTO wallets (profile_id, balance)
    VALUES (v_profile_id, p_coins)
    ON CONFLICT (profile_id) DO UPDATE
        SET balance = wallets.balance + p_coins,
            updated_at = now();

    INSERT INTO coin_transactions (profile_id, server_id, amount, transaction_type, event_name, metadata)
    VALUES (
        v_profile_id, p_server_id, p_coins, 'GAME_EVENT', p_event,
        jsonb_build_object('minecraft_name', p_minecraft_name)
    );

    RETURN json_build_object('success', true, 'profile_id', v_profile_id);
END;
$$;

-- -----------------------------------------------------------------------------
-- RPC: Plugin – Budget-Token einlösen
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION redeem_budget_token(
    p_server_id UUID,
    p_token     TEXT
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_row budget_tokens%ROWTYPE;
BEGIN
    SELECT * INTO v_row
    FROM budget_tokens
    WHERE token = p_token
      AND server_id = p_server_id
      AND redeemed_at IS NULL
      AND expires_at > now()
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN json_build_object('success', false, 'message', 'Token ungültig oder abgelaufen');
    END IF;

    UPDATE budget_tokens SET redeemed_at = now() WHERE id = v_row.id;

    RETURN json_build_object('success', true, 'amount', v_row.amount);
END;
$$;

-- -----------------------------------------------------------------------------
-- RPC: Web/Discord – Reward kaufen → Vault-Eintrag
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION purchase_reward(
    p_profile_id UUID,
    p_reward_id  UUID
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_reward rewards_catalog%ROWTYPE;
    v_balance BIGINT;
    v_vault_id UUID;
BEGIN
    SELECT * INTO v_reward
    FROM rewards_catalog
    WHERE id = p_reward_id AND active = true
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN json_build_object('success', false, 'message', 'Reward nicht verfügbar');
    END IF;

    IF v_reward.stock IS NOT NULL AND v_reward.stock <= 0 THEN
        RETURN json_build_object('success', false, 'message', 'Ausverkauft');
    END IF;

    SELECT balance INTO v_balance FROM wallets WHERE profile_id = p_profile_id FOR UPDATE;

    IF v_balance IS NULL OR v_balance < v_reward.price THEN
        RETURN json_build_object('success', false, 'message', 'Nicht genug LootCoins');
    END IF;

    UPDATE wallets
    SET balance = balance - v_reward.price, updated_at = now()
    WHERE profile_id = p_profile_id;

    IF v_reward.stock IS NOT NULL THEN
        UPDATE rewards_catalog SET stock = stock - 1 WHERE id = p_reward_id;
    END IF;

    INSERT INTO vault (profile_id, reward_id, title, description, cost_paid)
    VALUES (v_profile_id, p_reward_id, v_reward.title, v_reward.description, v_reward.price)
    RETURNING id INTO v_vault_id;

    INSERT INTO coin_transactions (profile_id, server_id, amount, transaction_type, metadata)
    VALUES (
        p_profile_id, v_reward.server_id, -v_reward.price, 'REWARD_PURCHASE',
        jsonb_build_object('reward_id', p_reward_id, 'vault_id', v_vault_id)
    );

    RETURN json_build_object('success', true, 'vault_id', v_vault_id);
END;
$$;

-- -----------------------------------------------------------------------------
-- RPC: Discord – Vault-Reward als eingelöst markieren
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION mark_vault_used(
    p_profile_id UUID,
    p_vault_id   UUID
) RETURNS JSON
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_row vault%ROWTYPE;
BEGIN
    SELECT * INTO v_row
    FROM vault
    WHERE id = p_vault_id AND profile_id = p_profile_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN json_build_object('success', false, 'message', 'Reward nicht gefunden');
    END IF;

    IF v_row.is_used THEN
        RETURN json_build_object('success', false, 'message', 'Bereits eingelöst');
    END IF;

    UPDATE vault SET is_used = true, used_at = now() WHERE id = p_vault_id;

    RETURN json_build_object('success', true);
END;
$$;

-- -----------------------------------------------------------------------------
-- Auto-Profile bei Auth-Signup
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO profiles (id, display_name, discord_id)
    VALUES (
        NEW.id,
        COALESCE(NEW.raw_user_meta_data->>'full_name', NEW.raw_user_meta_data->>'name', NEW.email),
        COALESCE(NEW.raw_user_meta_data->>'provider_id', NEW.raw_user_meta_data->>'sub')
    );

    INSERT INTO wallets (profile_id) VALUES (NEW.id);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW
    EXECUTE FUNCTION handle_new_user();

-- -----------------------------------------------------------------------------
-- Row Level Security (Web-Frontend mit Anon-Key)
-- -----------------------------------------------------------------------------

ALTER TABLE profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE vault ENABLE ROW LEVEL SECURITY;
ALTER TABLE coin_transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE rewards_catalog ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users read own profile"
    ON profiles FOR SELECT USING (auth.uid() = id);

CREATE POLICY "Users read own wallet"
    ON wallets FOR SELECT USING (auth.uid() = profile_id);

CREATE POLICY "Users read own vault"
    ON vault FOR SELECT USING (auth.uid() = profile_id);

CREATE POLICY "Users read own transactions"
    ON coin_transactions FOR SELECT USING (auth.uid() = profile_id);

CREATE POLICY "Anyone reads active rewards"
    ON rewards_catalog FOR SELECT USING (active = true);
