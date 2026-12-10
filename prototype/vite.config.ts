import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { viteSingleFile } from "vite-plugin-singlefile";

// Builds one self-contained index.html so the prototype can be opened
// from a file, a USB stick or any static host for a demo.
export default defineConfig({
  plugins: [react(), viteSingleFile()],
  base: "./",
});
