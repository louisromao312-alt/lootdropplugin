import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";
import { RedeemButton } from "./redeem-button";

export default async function VaultPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();

  if (!user) redirect("/login");

  const { data: items } = await supabase
    .from("vault")
    .select("id, title, description, cost_paid, is_used, purchased_at")
    .eq("profile_id", user.id)
    .order("purchased_at", { ascending: false });

  return (
    <div>
      <h1>Dein Vault</h1>
      <p style={{ color: "#aab0bc" }}>
        Gekaufte Rewards. Einlösen setzt <code>is_used=true</code> – danach liefert der Server-Admin aus.
      </p>

      <div style={{ display: "grid", gap: "1rem", marginTop: "1.5rem" }}>
        {!items?.length && <p style={{ color: "#6b7280" }}>Vault ist leer.</p>}
        {items?.map((item) => (
          <article
            key={item.id}
            style={{
              background: "#1a1d26",
              borderRadius: 12,
              padding: "1.25rem",
              opacity: item.is_used ? 0.5 : 1,
            }}
          >
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
              <div>
                <h3 style={{ margin: 0 }}>
                  {item.title} {item.is_used && <span style={{ color: "#6b7280" }}>(eingelöst)</span>}
                </h3>
                <p style={{ margin: "0.25rem 0 0", color: "#6b7280" }}>
                  {item.cost_paid} LootCoins · {new Date(item.purchased_at).toLocaleDateString("de-DE")}
                </p>
              </div>
              {!item.is_used && <RedeemButton vaultId={item.id} />}
            </div>
          </article>
        ))}
      </div>
    </div>
  );
}
