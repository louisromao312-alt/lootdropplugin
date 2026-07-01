import "dotenv/config";
import { Client, Events, GatewayIntentBits, REST, Routes } from "discord.js";
import { balanceCommand, linkCommand } from "./commands/account.js";
import { redeemCommand, vaultCommand } from "./commands/vault.js";

const token = process.env.DISCORD_TOKEN;
const clientId = process.env.DISCORD_CLIENT_ID;

if (!token || !clientId) {
  throw new Error("DISCORD_TOKEN und DISCORD_CLIENT_ID müssen gesetzt sein.");
}

const commands = [linkCommand, balanceCommand, vaultCommand, redeemCommand];

async function registerCommands() {
  const rest = new REST({ version: "10" }).setToken(token);
  await rest.put(Routes.applicationCommands(clientId), {
    body: commands.map((c) => c.data.toJSON()),
  });
  console.log("Slash-Commands registriert.");
}

const client = new Client({ intents: [GatewayIntentBits.Guilds] });

client.once(Events.ClientReady, (c) => {
  console.log(`LootDrop Discord-Bot online als ${c.user.tag}`);
});

client.on(Events.InteractionCreate, async (interaction) => {
  if (!interaction.isChatInputCommand()) return;

  const command = commands.find((c) => c.data.name === interaction.commandName);
  if (!command) return;

  try {
    await command.execute(interaction);
  } catch (error) {
    console.error(error);
    const msg = "Ein Fehler ist aufgetreten. Bitte später erneut versuchen.";
    if (interaction.replied || interaction.deferred) {
      await interaction.editReply(msg);
    } else {
      await interaction.reply({ content: msg, ephemeral: true });
    }
  }
});

await registerCommands();
await client.login(token);
