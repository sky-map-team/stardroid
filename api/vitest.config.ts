import { cloudflareTest } from "@cloudflare/vitest-plugin";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [
    cloudflareTest({
      wrangler: { configPath: "./wrangler.jsonc" },
      miniflare: {
        // Tests mock fetch. Anything that slips past the mock fails here, not at Open-Meteo.
        outboundService: () => {
          throw new Error("Tests must not use the network");
        },
      },
    }),
  ],
});
