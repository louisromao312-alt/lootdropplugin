import { createClient, SupabaseClient } from "@supabase/supabase-js";

export type Profile = {
  id: string;
  discord_id: string | null;
  display_name: string | null;
};

export type Wallet = {
  profile_id: string;
  balance: number;
};

export type VaultItem = {
  id: string;
  title: string;
  description: string | null;
  cost_paid: number;
  is_used: boolean;
  purchased_at: string;
};

export function createSupabase(): SupabaseClient {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;

  if (!url || !key) {
    throw new Error("SUPABASE_URL und SUPABASE_SERVICE_ROLE_KEY müssen gesetzt sein.");
  }

  return createClient(url, key);
}

export async function getProfileByDiscordId(
  supabase: SupabaseClient,
  discordId: string
): Promise<Profile | null> {
  const { data, error } = await supabase
    .from("profiles")
    .select("id, discord_id, display_name")
    .eq("discord_id", discordId)
    .maybeSingle();

  if (error) throw error;
  return data;
}

export async function getWallet(
  supabase: SupabaseClient,
  profileId: string
): Promise<Wallet | null> {
  const { data, error } = await supabase
    .from("wallets")
    .select("profile_id, balance")
    .eq("profile_id", profileId)
    .maybeSingle();

  if (error) throw error;
  return data;
}

export async function redeemLinkCode(
  supabase: SupabaseClient,
  profileId: string,
  code: string
): Promise<{ success: boolean; message?: string; minecraft_name?: string }> {
  const { data, error } = await supabase.rpc("redeem_link_code", {
    p_profile_id: profileId,
    p_code: code.toUpperCase().trim(),
  });

  if (error) throw error;
  return data as { success: boolean; message?: string; minecraft_name?: string };
}

export async function getVaultItems(
  supabase: SupabaseClient,
  profileId: string
): Promise<VaultItem[]> {
  const { data, error } = await supabase
    .from("vault")
    .select("id, title, description, cost_paid, is_used, purchased_at")
    .eq("profile_id", profileId)
    .order("purchased_at", { ascending: false });

  if (error) throw error;
  return data ?? [];
}

export async function markVaultUsed(
  supabase: SupabaseClient,
  profileId: string,
  vaultId: string
): Promise<{ success: boolean; message?: string }> {
  const { data, error } = await supabase.rpc("mark_vault_used", {
    p_profile_id: profileId,
    p_vault_id: vaultId,
  });

  if (error) throw error;
  return data as { success: boolean; message?: string };
}
