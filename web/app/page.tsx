import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";

export default async function DashboardPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();

  if (!user) {
    redirect("/login");
  }

  const { data: wallet } = await supabase
    .from("wallets")
    .select("balance")
    .eq("profile_id", user.id)
    .maybeSingle();

  const { data: transactions } = await supabase
    .from("coin_transactions")
    .select("amount, transaction_type, event_name, created_at")
    .eq("profile_id", user.id)
    .order("created_at", { ascending: false })
    .limit(10);

  const balance = wallet?.balance ?? 0;

  return (
    <div>
      <h1>Dashboard</h1>
      <p style={{ color: "#aab0bc" }}>Willkommen bei LootDrop – deine Gaming-Loyalty-Plattform.</p>

      <section style={{ background: "#1a1d26", borderRadius: 12, padding: "1.5rem", marginTop: "1.5rem" }}>
        <h2 style={{ marginTop: 0 }}>LootCoin-Kontostand</h2>
        <p style={{ fontSize: "2.5rem", fontWeight: 700, color: "#7c6cff", margin: 0 }}>
          {balance.toLocaleString("de-DE")}
        </p>
        <p style={{ color: "#6b7280", marginBottom: 0 }}>LootCoins</p>
      </section>

      <section style={{ marginTop: "2rem" }}>
        <h2>Letzte Transaktionen</h2>
        {!transactions?.length ? (
          <p style={{ color: "#6b7280" }}>Noch keine Transaktionen. Spiele auf einem verknüpften Server!</p>
        ) : (
          <ul style={{ listStyle: "none", padding: 0 }}>
            {transactions.map((tx, i) => (
              <li
                key={i}
                style={{
                  background: "#1a1d26",
                  borderRadius: 8,
                  padding: "0.75rem 1rem",
                  marginBottom: 8,
                  display: "flex",
                  justifyContent: "space-between",
                }}
              >
                <span>
                  {tx.transaction_type === "GAME_EVENT" ? `🎮 ${tx.event_name}` : `🎁 ${tx.transaction_type}`}
                </span>
                <span style={{ color: tx.amount >= 0 ? "#34d399" : "#f87171" }}>
                  {tx.amount >= 0 ? "+" : ""}{tx.amount}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
