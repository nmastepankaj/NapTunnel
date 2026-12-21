import { ImageResponse } from "next/og";

export const alt = "NapTunnel — Expose Localhost to the World Over Instant HTTPS";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default function OpenGraphImage() {
  return new ImageResponse(
    (
      <div
        style={{
          width: "100%",
          height: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          padding: "64px 72px",
          background:
            "radial-gradient(circle at top right, #1e1b4b 0%, #09090b 65%)",
          color: "#f4f4f5",
          fontFamily: "sans-serif",
        }}
      >
        <div style={{ display: "flex", alignItems: "center", gap: 16 }}>
          <div
            style={{
              width: 52,
              height: 52,
              borderRadius: 12,
              background: "#4f46e5",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              fontSize: 28,
              fontWeight: 800,
              color: "#ffffff",
            }}
          >
            N
          </div>
          <div
            style={{
              display: "flex",
              fontSize: 32,
              fontWeight: 700,
              letterSpacing: -0.5,
            }}
          >
            Nap<span style={{ color: "#818cf8" }}>Tunnel</span>
          </div>
          <div
            style={{
              marginLeft: 12,
              fontSize: 18,
              color: "#a1a1aa",
              border: "1px solid #27272a",
              borderRadius: 999,
              padding: "4px 14px",
            }}
          >
            by CodingNap
          </div>
        </div>

        <div style={{ display: "flex", flexDirection: "column", gap: 20 }}>
          <div
            style={{
              fontSize: 64,
              fontWeight: 800,
              lineHeight: 1.08,
              letterSpacing: -1.5,
            }}
          >
            Take your localhost global in seconds
          </div>
          <div style={{ fontSize: 26, color: "#a1a1aa", maxWidth: 920 }}>
            Instant wildcard HTTPS tunnels (*.tunnel.codingnap.com) with a
            standalone native CLI for macOS, Linux, and Windows.
          </div>
        </div>

        <div
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            borderTop: "1px solid #27272a",
            paddingTop: 24,
            fontSize: 22,
            color: "#34d399",
            fontFamily: "monospace",
          }}
        >
          <span>$ naptunnel http 3000 --subdomain myapp</span>
          <span style={{ color: "#818cf8" }}>naptunnel.codingnap.com</span>
        </div>
      </div>
    ),
    { ...size }
  );
}
