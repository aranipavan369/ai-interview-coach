import type { Config } from "tailwindcss";

const config: Config = {
  content: ["./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        paper: "#F1F3F7",
        sheet: "#FBFBFD",
        ink: "#0F1B2D",
        mute: "#5B6678",
        rule: "#D3D9E4",
        signal: "#2148D8",
        pass: "#167A50",
        fail: "#B3261E",
      },
      fontFamily: {
        serif: ["Newsreader", "Georgia", "serif"],
        sans: ['"IBM Plex Sans"', "system-ui", "sans-serif"],
        mono: ['"IBM Plex Mono"', "ui-monospace", "monospace"],
      },
    },
  },
  plugins: [],
};

export default config;
