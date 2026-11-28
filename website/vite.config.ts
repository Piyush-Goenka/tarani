import react from "@vitejs/plugin-react";
import type { Plugin } from "vite";
import { defineConfig } from "vitest/config";
import { site } from "./src/content";

// Set SITE_URL when deploying (for example SITE_URL=https://cohelper.example.app npm run build)
// so social cards get absolute image and page URLs. Without it, the image path stays relative.
const SITE_URL = (process.env.SITE_URL ?? "").replace(/\/$/, "");

const escape = (s: string) => s.replace(/&/g, "&amp;").replace(/"/g, "&quot;").replace(/</g, "&lt;");

/** Writes the title, description and social tags from content.ts, so copy lives in one place. */
function headFromContent(): Plugin {
  return {
    name: "cohelper-head-from-content",
    transformIndexHtml(html) {
      const title = `${site.name}: ${site.tagline.replace(/[.\s]+$/, "")}`;
      const image = `${SITE_URL}/og-image.png`;
      const tags = [
        `<title>${escape(title)}</title>`,
        `<meta name="description" content="${escape(site.description)}" />`,
        `<meta property="og:type" content="website" />`,
        `<meta property="og:site_name" content="${escape(site.name)}" />`,
        `<meta property="og:title" content="${escape(title)}" />`,
        `<meta property="og:description" content="${escape(site.description)}" />`,
        `<meta property="og:image" content="${image}" />`,
        `<meta property="og:image:width" content="1200" />`,
        `<meta property="og:image:height" content="630" />`,
        `<meta property="og:image:alt" content="${escape(`${site.name}. ${site.tagline} ${site.taglineMeaning}`)}" />`,
        `<meta name="twitter:card" content="summary_large_image" />`,
        ...(SITE_URL ? [`<meta property="og:url" content="${SITE_URL}/" />`, `<link rel="canonical" href="${SITE_URL}/" />`] : []),
      ];
      return html.replace("<!-- head-from-content -->", tags.join("\n    "));
    },
  };
}

export default defineConfig({
  plugins: [react(), headFromContent()],
  test: {
    environment: "jsdom",
    include: ["src/**/*.test.{ts,tsx}"],
  },
});
