import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
// Anek, subset to this page's text by scripts/subset-fonts.py (run `npm run fonts` after copy changes).
import "./styles/fonts.css";
import "./styles/base.css";
import "./styles/tokens.css";
import "./styles/flow.css";
import "./styles/sections.css";
import "./styles/chrome.css";
import App from "./App";
import { pageForPath } from "./content";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App page={pageForPath(`/${window.location.pathname.slice(import.meta.env.BASE_URL.length)}`)} />
  </StrictMode>,
);
