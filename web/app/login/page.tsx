"use client";

import { createClient } from "@/lib/supabase/client";
import { FormEvent, useState } from "react";
import { useRouter } from "next/navigation";

export default function LoginPage() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [isSignUp, setIsSignUp] = useState(false);
  const [error, setError] = useState("");
  const router = useRouter();
  const supabase = createClient();

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError("");

    if (isSignUp) {
      const { error } = await supabase.auth.signUp({ email, password });
      if (error) {
        setError(error.message);
        return;
      }
      setError("Bestätige deine E-Mail, dann kannst du dich einloggen.");
      return;
    }

    const { error } = await supabase.auth.signInWithPassword({ email, password });
    if (error) {
      setError(error.message);
      return;
    }

    router.push("/");
    router.refresh();
  }

  return (
    <div style={{ maxWidth: 400 }}>
      <h1>{isSignUp ? "Registrieren" : "Anmelden"}</h1>
      <form onSubmit={handleSubmit}>
        <input
          type="email"
          placeholder="E-Mail"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          required
          style={inputStyle}
        />
        <input
          type="password"
          placeholder="Passwort"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
          style={{ ...inputStyle, marginTop: 8 }}
        />
        <button type="submit" style={buttonStyle}>
          {isSignUp ? "Konto erstellen" : "Einloggen"}
        </button>
      </form>
      {error && <p style={{ color: "#f87171" }}>{error}</p>}
      <button
        onClick={() => setIsSignUp(!isSignUp)}
        style={{ background: "none", border: "none", color: "#7c6cff", cursor: "pointer", marginTop: 12 }}
      >
        {isSignUp ? "Bereits ein Konto? Anmelden" : "Neu hier? Registrieren"}
      </button>
    </div>
  );
}

const inputStyle: React.CSSProperties = {
  display: "block",
  width: "100%",
  background: "#1a1d26",
  border: "1px solid #2a2d35",
  borderRadius: 8,
  padding: "0.75rem 1rem",
  color: "#e8eaed",
  boxSizing: "border-box",
};

const buttonStyle: React.CSSProperties = {
  marginTop: 12,
  width: "100%",
  background: "#7c6cff",
  color: "#fff",
  border: "none",
  borderRadius: 8,
  padding: "0.75rem",
  cursor: "pointer",
  fontWeight: 600,
};
