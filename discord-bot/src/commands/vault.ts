import {
  ChatInputCommandInteraction,
  SlashCommandBuilder,
} from "discord.js";
import {
  createSupabase,
  getProfileByDiscordId,
  getVaultItems,
  markVaultUsed,
} from "../lib/supabase.js";

const supabase = createSupabase();

export const vaultCommand = {
  data: new SlashCommandBuilder()
    .setName("vault")
    .setDescription("Zeigt deine gekauften Rewards aus dem Vault"),

  async execute(interaction: ChatInputCommandInteraction) {
    await interaction.deferReply({ ephemeral: true });

    const profile = await getProfileByDiscordId(supabase, interaction.user.id);
    if (!profile) {
      await interaction.editReply("Kein LootDrop-Konto gefunden.");
      return;
    }

    const items = await getVaultItems(supabase, profile.id);
    const available = items.filter((i) => !i.is_used);

    if (available.length === 0) {
      await interaction.editReply("Dein Vault ist leer. Kaufe Rewards auf lootdrop.app/shop.");
      return;
    }

    const lines = available.map(
      (item) => `• \`${item.id.slice(0, 8)}\` **${item.title}** (${item.cost_paid} Coins)`
    );

    await interaction.editReply(
      `🎁 **Dein Vault** (${available.length} verfügbar):\n${lines.join("\n")}\n\nEinlösen mit \`/redeem <id>\``
    );
  },
};

export const redeemCommand = {
  data: new SlashCommandBuilder()
    .setName("redeem")
    .setDescription("Löse einen Vault-Reward ein (setzt is_used=true)")
    .addStringOption((opt) =>
      opt
        .setName("vault_id")
        .setDescription("Vault-ID (erste 8 Zeichen reichen zur Suche)")
        .setRequired(true)
    ),

  async execute(interaction: ChatInputCommandInteraction) {
    await interaction.deferReply({ ephemeral: true });

    const profile = await getProfileByDiscordId(supabase, interaction.user.id);
    if (!profile) {
      await interaction.editReply("Kein LootDrop-Konto gefunden.");
      return;
    }

    const input = interaction.options.getString("vault_id", true).toLowerCase();
    const items = await getVaultItems(supabase, profile.id);
    const item = items.find((i) => i.id.startsWith(input) && !i.is_used);

    if (!item) {
      await interaction.editReply("Reward nicht gefunden oder bereits eingelöst.");
      return;
    }

    const result = await markVaultUsed(supabase, profile.id, item.id);

    if (!result.success) {
      await interaction.editReply(`❌ ${result.message ?? "Einlösung fehlgeschlagen."}`);
      return;
    }

    await interaction.editReply(`✅ **${item.title}** wurde eingelöst! Ein Admin wird deinen Reward ausliefern.`);
  },
};
