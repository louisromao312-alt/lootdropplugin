"use client";

import { createClient } from "@/lib/supabase/client";
import { useRouter } from "next/navigation";
import { useState } from "react";

export function RedeemButton({ vaultId }: { vaultId: string }) {
  const [loading, setLoading] = useState(false);
  const router = useRouter();
  const supabase = createClient();

  async function handleRedeem() {
    setLoading(true);

    const { data: { user } } = await supabase.auth.getUser();
    if (!user) {
      router.push("/login");
      return;
    }

    const { data, error } = await supabase.rpc("mark_vault_used", {
      p_profile_id: user.id,
      p_vault_id: vaultId,
    });

    setLoading(false);

    if (error || !data?.success) {
      alert(data?.message ?? error?.message ?? "Einlösung fehlgeschlagen");
      return;
    }

    router.refresh();
  }

  return (
    <button
      onClick={handleRedeem}
      disabled={loading}
      style={{
        background: "#34d399",
        color: "#0f1117",
        border: "none",
        borderRadius: 8,
        padding: "0.6rem 1.2rem",
        cursor: loading ? "wait" : "pointer",
        fontWeight: 600,
      }}
    >
      {loading ? "..." : "Einlösen"}
    </button>
  );
}
