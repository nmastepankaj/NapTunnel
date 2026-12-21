import type { MetadataRoute } from "next";

export default function robots(): MetadataRoute.Robots {
  return {
    rules: [
      {
        userAgent: "*",
        allow: ["/", "/docs", "/login", "/register", "/forgot-password"],
        disallow: ["/dashboard"],
      },
    ],
    sitemap: "https://naptunnel.codingnap.com/sitemap.xml",
  };
}
