"use client";

import { createClient } from "@/lib/supabase/client";
import { useRouter } from "next/navigation";
import { useState } from "react";

export function PurchaseButton({ rewardId }: { rewardId: string }) {
  const [loading, setLoading] = useState(false);
  const router = useRouter();
  const supabase = createClient();

  async function handlePurchase() {
    setLoading(true);

    const { data: { user } } = await supabase.auth.getUser();
    if (!user) {
      router.push("/login");
      return;
    }

    const { data, error } = await supabase.rpc("purchase_reward", {
      p_profile_id: user.id,
      p_reward_id: rewardId,
    });

    setLoading(false);

    if (error || !data?.success) {
      alert(data?.message ?? error?.message ?? "Kauf fehlgeschlagen");
      return;
    }

    alert("Reward gekauft! Finde ihn in deinem Vault.");
    router.refresh();
  }

  return (
    <button
      onClick={handlePurchase}
      disabled={loading}
      style={{
        background: "#7c6cff",
        color: "#fff",
        border: "none",
        borderRadius: 8,
        padding: "0.6rem 1.2rem",
        cursor: loading ? "wait" : "pointer",
        fontWeight: 600,
      }}
    >
      {loading ? "..." : "Kaufen"}
    </button>
  );
}
