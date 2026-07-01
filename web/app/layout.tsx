export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="de">
      <body style={{ margin: 0, fontFamily: "system-ui, sans-serif", background: "#0f1117", color: "#e8eaed" }}>
        <header style={{ borderBottom: "1px solid #2a2d35", padding: "1rem 2rem" }}>
          <nav style={{ display: "flex", gap: "1.5rem", alignItems: "center" }}>
            <strong style={{ color: "#7c6cff" }}>LootDrop</strong>
            <a href="/" style={{ color: "#aab0bc", textDecoration: "none" }}>Dashboard</a>
            <a href="/shop" style={{ color: "#aab0bc", textDecoration: "none" }}>Shop</a>
            <a href="/vault" style={{ color: "#aab0bc", textDecoration: "none" }}>Vault</a>
            <a href="/link" style={{ color: "#aab0bc", textDecoration: "none" }}>Minecraft verknüpfen</a>
          </nav>
        </header>
        <main style={{ maxWidth: 960, margin: "0 auto", padding: "2rem" }}>{children}</main>
      </body>
    </html>
  );
}
