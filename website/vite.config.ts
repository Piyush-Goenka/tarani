import react from "@vitejs/plugin-react";
import { fileURLToPath } from "node:url";
import type { Plugin } from "vite";
import { defineConfig } from "vitest/config";
import { hero, pageForPath, pages, site } from "./src/content.ts";

const productionOrigin = "https://tarani.io";

const escape = (s: string) => s.replace(/&/g, "&amp;").replace(/"/g, "&quot;").replace(/</g, "&lt;");

/** Writes the title, description and social tags from content.ts, so copy lives in one place. */
function headFromContent(origin: string): Plugin {
  return {
    name: "site-head-from-content",
    transformIndexHtml(html, context) {
      const page = pageForPath(context.path);
      const { title: pageTitle, description, path } = pages[page];
      const title = page === "home" ? `${site.name} | ${pageTitle}` : `${pageTitle} | ${site.name}`;
      const image = `${origin}/og-image.png`;
      const canonical = escape(`${origin}${path}`);
      const tags = [
        `<title>${escape(title)}</title>`,
        `<meta name="description" content="${escape(description)}" />`,
        `<meta property="og:type" content="website" />`,
        `<meta property="og:site_name" content="${escape(site.name)}" />`,
        `<meta property="og:title" content="${escape(title)}" />`,
        `<meta property="og:description" content="${escape(description)}" />`,
        `<meta property="og:image" content="${escape(image)}" />`,
        `<meta property="og:image:width" content="1200" />`,
        `<meta property="og:image:height" content="630" />`,
        `<meta property="og:image:alt" content="${escape(`${site.name}. ${hero.headline} ${hero.accent}`)}" />`,
        `<meta name="twitter:card" content="summary_large_image" />`,
        ...(origin ? [`<meta property="og:url" content="${canonical}" />`, `<link rel="canonical" href="${canonical}" />`] : []),
      ];
      return html.replace("<!-- head-from-content -->", tags.join("\n    "));
    },
  };
}

export default defineConfig(({ command }) => {
  const defaultOrigin = command === "build" ? productionOrigin : "";
  const origin = (process.env.SITE_URL ?? defaultOrigin).replace(/\/+$/, "");

  return {
    plugins: [react(), headFromContent(origin)],
    build: {
      rolldownOptions: {
        input: Object.values(pages).map(({ path }) => fileURLToPath(new URL(`.${path}index.html`, import.meta.url))),
      },
    },
    test: {
      environment: "jsdom",
      include: ["src/**/*.test.{ts,tsx}"],
    },
  };
});
