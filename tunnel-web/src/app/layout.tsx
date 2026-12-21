import type { Metadata } from "next";
import "./globals.css";

const SITE_URL = "https://naptunnel.codingnap.com";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: {
    default: "NapTunnel — Expose Localhost to the World Over Instant HTTPS",
    template: "%s | NapTunnel by CodingNap",
  },
  description:
    "Expose local web apps, APIs, and webhooks to the internet over automatic wildcard HTTPS (*.tunnel.codingnap.com) with a single zero-dependency CLI command. Free self-hosted ngrok alternative by CodingNap.",
  keywords: [
    "NapTunnel",
    "localhost tunnel",
    "ngrok alternative",
    "self-hosted ngrok",
    "reverse proxy tunnel",
    "expose localhost",
    "HTTPS tunnel",
    "webhook testing",
    "CodingNap",
    "developer tools",
  ],
  authors: [{ name: "CodingNap", url: "https://codingnap.com" }],
  creator: "CodingNap",
  publisher: "CodingNap",
  alternates: {
    canonical: "/",
  },
  openGraph: {
    type: "website",
    locale: "en_US",
    url: SITE_URL,
    siteName: "NapTunnel",
    title: "NapTunnel — Expose Localhost to the World Over Instant HTTPS",
    description:
      "Instant wildcard HTTPS tunnels for local servers, webhooks, and APIs. Standalone native CLI for macOS, Linux, and Windows — no Java required.",
  },
  twitter: {
    card: "summary_large_image",
    title: "NapTunnel — Instant HTTPS Tunnels for Localhost",
    description:
      "Expose any local port over automatic HTTPS in one command. Built by CodingNap.",
  },
  robots: {
    index: true,
    follow: true,
    googleBot: {
      index: true,
      follow: true,
      "max-snippet": -1,
      "max-image-preview": "large",
      "max-video-preview": -1,
    },
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className="dark">
      <body className="min-h-screen bg-zinc-950 text-zinc-100 antialiased selection:bg-indigo-500/30 selection:text-indigo-200">
        {children}
      </body>
    </html>
  );
}
