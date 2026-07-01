import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";
import { PurchaseButton } from "./purchase-button";

export default async function ShopPage() {
  const supabase = await createClient();
  const { data: { user } } = await supabase.auth.getUser();

  if (!user) redirect("/login");

  const { data: rewards } = await supabase
    .from("rewards_catalog")
    .select("id, title, description, price, image_url, stock")
    .eq("active", true)
    .order("price", { ascending: true });

  return (
    <div>
      <h1>Reward-Shop</h1>
      <p style={{ color: "#aab0bc" }}>Kaufe Rewards mit deinen LootCoins. Sie landen in deinem Vault.</p>

      <div style={{ display: "grid", gap: "1rem", marginTop: "1.5rem" }}>
        {!rewards?.length && <p style={{ color: "#6b7280" }}>Keine Rewards verfügbar.</p>}
        {rewards?.map((reward) => (
          <article
            key={reward.id}
            style={{
              background: "#1a1d26",
              borderRadius: 12,
              padding: "1.25rem",
              display: "flex",
              justifyContent: "space-between",
              alignItems: "center",
            }}
          >
            <div>
              <h3 style={{ margin: "0 0 0.25rem" }}>{reward.title}</h3>
              <p style={{ margin: 0, color: "#6b7280" }}>{reward.description}</p>
              <p style={{ margin: "0.5rem 0 0", color: "#7c6cff", fontWeight: 600 }}>
                {reward.price} LootCoins
                {reward.stock != null && ` · ${reward.stock} verfügbar`}
              </p>
            </div>
            <PurchaseButton rewardId={reward.id} />
          </article>
        ))}
      </div>
    </div>
  );
}
