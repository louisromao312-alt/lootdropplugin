import {
  ChatInputCommandInteraction,
  SlashCommandBuilder,
} from "discord.js";
import {
  createSupabase,
  getProfileByDiscordId,
  getWallet,
  redeemLinkCode,
} from "../lib/supabase.js";

const supabase = createSupabase();

export const linkCommand = {
  data: new SlashCommandBuilder()
    .setName("link")
    .setDescription("Verknüpfe deinen Minecraft-Account mit LootDrop")
    .addStringOption((opt) =>
      opt
        .setName("code")
        .setDescription("8-stelliger Code aus dem Spiel (/link)")
        .setRequired(true)
        .setMinLength(8)
        .setMaxLength(8)
    ),

  async execute(interaction: ChatInputCommandInteraction) {
    await interaction.deferReply({ ephemeral: true });

    const code = interaction.options.getString("code", true);
    const profile = await getProfileByDiscordId(supabase, interaction.user.id);

    if (!profile) {
      await interaction.editReply(
        "Du hast noch kein LootDrop-Konto. Registriere dich zuerst auf **lootdrop.app** und verknüpfe dein Discord-Konto im Profil."
      );
      return;
    }

    const result = await redeemLinkCode(supabase, profile.id, code);

    if (!result.success) {
      await interaction.editReply(`❌ ${result.message ?? "Verknüpfung fehlgeschlagen."}`);
      return;
    }

    await interaction.editReply(
      `✅ Minecraft-Account **${result.minecraft_name}** erfolgreich verknüpft! Du kannst jetzt im Spiel LootCoins sammeln.`
    );
  },
};

export const balanceCommand = {
  data: new SlashCommandBuilder()
    .setName("balance")
    .setDescription("Zeigt deinen aktuellen LootCoin-Kontostand"),

  async execute(interaction: ChatInputCommandInteraction) {
    await interaction.deferReply({ ephemeral: true });

    const profile = await getProfileByDiscordId(supabase, interaction.user.id);
    if (!profile) {
      await interaction.editReply("Kein LootDrop-Konto gefunden. Registriere dich auf lootdrop.app.");
      return;
    }

    const wallet = await getWallet(supabase, profile.id);
    const balance = wallet?.balance ?? 0;

    await interaction.editReply(`💰 Dein Kontostand: **${balance.toLocaleString("de-DE")} LootCoins**`);
  },
};
