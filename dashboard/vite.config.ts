import { fileURLToPath } from "node:url";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

// The frozen contracts (hash chain and shared types) live outside this package,
// in ../contracts/ts. Import them as "@contracts/hash.ts" and "@contracts/types.ts".
const contracts = fileURLToPath(new URL("../contracts/ts", import.meta.url));

export default defineConfig({
  // Relative asset URLs, so dist/ works at a domain root or under a subpath.
  base: "./",
  plugins: [react()],
  resolve: { alias: { "@contracts": contracts } },
  // Lets the dev server read ../contracts (the hash chain and the demo fixture).
  server: { fs: { allow: [".."] } },
  test: {
    // verifyChain needs globalThis.crypto.subtle, which Node provides, and the
    // component tests render to static markup, so no DOM environment is needed.
    environment: "node",
    include: ["src/**/*.test.{ts,tsx}"],
  },
});
