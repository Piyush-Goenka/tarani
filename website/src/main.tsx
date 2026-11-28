import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
// Anek, subset to this page's text by scripts/subset-fonts.py (run `npm run fonts` after copy changes).
import "./styles/fonts.css";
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
