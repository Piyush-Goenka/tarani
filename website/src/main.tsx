import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
// Anek: Latin and Devanagari with both axes (weight and width), Bangla and Tamil with weight only.
import "@fontsource-variable/anek-latin/standard.css";
import "@fontsource-variable/anek-devanagari/standard.css";
import "@fontsource-variable/anek-bangla/wght.css";
import "@fontsource-variable/anek-tamil/wght.css";
import "./styles/base.css";
import "./styles/tokens.css";
import "./styles/flow.css";
import "./styles/sections.css";
import App from "./App";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
