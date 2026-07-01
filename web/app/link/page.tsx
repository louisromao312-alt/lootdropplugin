"use client";

import { createClient } from "@/lib/supabase/client";
import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";

export default function LinkPage() {
  const [code, setCode] = useState("");
  const [message, setMessage] = useState("");
  const [loading, setLoading] = useState(false);
  const router = useRouter();
  const supabase = createClient();

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setLoading(true);
    setMessage("");

    const { data: { user } } = await supabase.auth.getUser();
    if (!user) {
      router.push("/login");
      return;
    }

    const { data, error } = await supabase.rpc("redeem_link_code", {
      p_profile_id: user.id,
      p_code: code.toUpperCase().trim(),
    });

    setLoading(false);

    if (error || !data?.success) {
      setMessage(data?.message ?? error?.message ?? "Verknüpfung fehlgeschlagen");
      return;
    }

    setMessage(`✅ Minecraft-Account "${data.minecraft_name}" verknüpft!`);
    setCode("");
  }

  return (
    <div>
      <h1>Minecraft verknüpfen</h1>
      <p style={{ color: "#aab0bc" }}>
        Führe <code>/link</code> auf deinem Spieleserver aus und gib den 8-stelligen Code hier ein.
      </p>

      <form onSubmit={handleSubmit} style={{ marginTop: "1.5rem" }}>
        <input
          type="text"
          value={code}
          onChange={(e) => setCode(e.target.value.toUpperCase())}
          placeholder="ABCD1234"
          maxLength={8}
          required
          style={{
            background: "#1a1d26",
            border: "1px solid #2a2d35",
            borderRadius: 8,
            padding: "0.75rem 1rem",
            color: "#e8eaed",
            fontSize: "1.25rem",
            letterSpacing: "0.2em",
            width: 200,
          }}
        />
        <button
          type="submit"
          disabled={loading || code.length < 8}
          style={{
            marginLeft: 12,
            background: "#7c6cff",
            color: "#fff",
            border: "none",
            borderRadius: 8,
            padding: "0.75rem 1.25rem",
            cursor: "pointer",
            fontWeight: 600,
          }}
        >
          {loading ? "..." : "Verknüpfen"}
        </button>
      </form>

      {message && <p style={{ marginTop: "1rem", color: message.startsWith("✅") ? "#34d399" : "#f87171" }}>{message}</p>}
    </div>
  );
}
